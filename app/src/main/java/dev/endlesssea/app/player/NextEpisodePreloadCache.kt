package dev.endlesssea.app.player

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.details.linksFlowCompat
import dev.endlesssea.app.net.MobileData
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.db.EpisodeDao
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.loader.ExtensionRegistry
import dev.endlesssea.extensions.loader.SharedExtractorRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cache mémoire borné des liens & sous-titres préchargés en arrière-plan pour la reprise
 * rapide et l'épisode suivant (TTL 45 min, max 16 entrées).
 */
object NextEpisodePreloadCache {

    data class CachedEpisodeLinks(
        val mediaId: String,
        val episodeId: String,
        val links: List<VideoLink>,
        val cachedAtMs: Long,
    )

    data class NextEpisodeRef(
        val afterEpisodeId: String,
        val nextEpisodeId: String,
        val nextEpisodeLabel: String,
    )

    private const val MAX_ENTRIES = 16
    private const val TTL_MS = 45L * 60_000L

    private val lock = Any()
    private val entries = object : LinkedHashMap<String, CachedEpisodeLinks>(MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEpisodeLinks>?): Boolean =
            size > MAX_ENTRIES
    }
    private val nextRefs = ConcurrentHashMap<String, NextEpisodeRef>()

    private val _preloadedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val preloadedEpisodeIds: StateFlow<Set<String>> = _preloadedEpisodeIds.asStateFlow()

    private val _nextMappings = MutableStateFlow<Map<String, NextEpisodeRef>>(emptyMap())
    val nextMappings: StateFlow<Map<String, NextEpisodeRef>> = _nextMappings.asStateFlow()

    fun put(mediaId: String, episodeId: String, links: List<VideoLink>, nowMs: Long = System.currentTimeMillis()) {
        if (episodeId.isBlank() || links.isEmpty()) return
        val snapshot = synchronized(lock) {
            entries[episodeId] = CachedEpisodeLinks(
                mediaId = mediaId,
                episodeId = episodeId,
                links = links,
                cachedAtMs = nowMs,
            )
            entries.keys.toSet()
        }
        _preloadedEpisodeIds.value = snapshot
    }

    fun get(episodeId: String, nowMs: Long = System.currentTimeMillis()): List<VideoLink>? {
        if (episodeId.isBlank()) return null
        synchronized(lock) {
            val item = entries[episodeId] ?: return null
            if (nowMs - item.cachedAtMs > TTL_MS) {
                entries.remove(episodeId)
                _preloadedEpisodeIds.value = entries.keys.toSet()
                return null
            }
            return item.links
        }
    }

    fun recordNextRef(afterEpisodeId: String, nextEpisodeId: String, nextLabel: String) {
        if (afterEpisodeId.isBlank() || nextEpisodeId.isBlank()) return
        nextRefs[afterEpisodeId] = NextEpisodeRef(afterEpisodeId, nextEpisodeId, nextLabel)
        _nextMappings.value = nextRefs.toMap()
    }

    fun isNextPreloaded(afterEpisodeId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val nextId = nextRefs[afterEpisodeId]?.nextEpisodeId ?: return false
        return get(nextId, nowMs)?.isNotEmpty() == true
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
        nextRefs.clear()
        _preloadedEpisodeIds.value = emptySet()
        _nextMappings.value = emptyMap()
    }
}

@Singleton
class NextEpisodePreloader @Inject constructor(
    private val episodeDao: EpisodeDao,
    private val registry: ExtensionRegistry,
    private val sharedExtractors: SharedExtractorRegistry,
    private val prefs: AppPrefs,
    @ApplicationContext private val context: Context,
) {
    private val mutex = Mutex()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    suspend fun preloadForResume(
        mediaId: String,
        currentEpisodeId: String,
        maxNetworkTimeoutMs: Long = 16_000L,
    ) = withContext(Dispatchers.IO) {
        if (mediaId.isBlank() || currentEpisodeId.isBlank()) return@withContext
        if (mediaId.startsWith("local:") || currentEpisodeId.startsWith("content://")) return@withContext
        if (!prefs.wifiPrefetch.value || prefs.dataSaver.value) return@withContext
        if (!MobileData.allowed(context)) return@withContext
        if (prefs.batteryOptimization.value && !MobileData.isChargingAndBatteryOk(context, minBattery = 20, requireCharging = false)) {
            return@withContext
        }

        val key = "$mediaId#$currentEpisodeId"
        if (!inFlight.add(key)) return@withContext
        try {
            val extId = mediaId.substringBefore(':').takeIf { it.isNotBlank() && it != mediaId } ?: return@withContext
            val mediaKey = mediaId.substringAfter(':')

            var episodes = runCatching { episodeDao.ofMedia(mediaId).first() }
                .getOrDefault(emptyList())
                .map { it.toApiEpisode() }

            if (episodes.isEmpty()) {
                val loaded = withTimeoutOrNull(10_000L) {
                    runCatching { registry.instance(extId).load(mediaKey) }.getOrNull()
                }
                if (loaded != null) {
                    episodes = loaded.seasons.flatMap { it.episodes }
                    if (episodes.isNotEmpty()) {
                        runCatching {
                            episodeDao.upsertAll(
                                episodes.map { ep ->
                                    EpisodeEntity(
                                        id = ep.id,
                                        mediaId = mediaId,
                                        season = ep.season,
                                        number = ep.number,
                                        title = ep.title,
                                        thumbnailUrl = ep.thumbnailUrl,
                                        durationMs = ep.durationMs,
                                        data = ep.data,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (episodes.isEmpty()) return@withContext
            val sorted = episodes.sortedWith(compareBy({ it.season ?: 0 }, { it.number }))
            val curIndex = sorted.indexOfFirst { it.id == currentEpisodeId }
            val currentEp = sorted.getOrNull(curIndex)
            val nextEp = if (curIndex >= 0) sorted.getOrNull(curIndex + 1) else null

            if (nextEp != null) {
                val label = formatEpisodeShortLabel(nextEp)
                NextEpisodePreloadCache.recordNextRef(currentEpisodeId, nextEp.id, label)
                resolveIfMissing(extId, mediaId, nextEp, maxNetworkTimeoutMs)
            }
            if (currentEp != null) {
                resolveIfMissing(extId, mediaId, currentEp, maxNetworkTimeoutMs)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            EsLog.e("Preload", mediaId, "Préchargement épisode suivant ignoré", t.message ?: t.javaClass.simpleName)
        } finally {
            inFlight.remove(key)
        }
    }

    private suspend fun resolveIfMissing(
        extId: String,
        mediaId: String,
        episode: Episode,
        timeoutMs: Long,
    ) {
        if (NextEpisodePreloadCache.get(episode.id) != null) return
        mutex.withLock {
            if (NextEpisodePreloadCache.get(episode.id) != null) return@withLock
            val allowNsfw = runCatching { registry.isNsfw(extId) }.getOrDefault(false)
            val collected = mutableListOf<VideoLink>()
            withTimeoutOrNull(timeoutMs) {
                runCatching {
                    registry.instance(extId)
                        .linksFlowCompat(
                            LinkRequest(episode = episode, mediaId = mediaId),
                            sharedExtractors = sharedExtractors,
                            allowNsfw = allowNsfw,
                        )
                        .collect { link ->
                            if (collected.none { it.url == link.url }) collected += link
                        }
                }
            }
            if (collected.isNotEmpty()) {
                NextEpisodePreloadCache.put(mediaId, episode.id, collected)
            }
        }
    }

    private fun EpisodeEntity.toApiEpisode(): Episode = Episode(
        id = id,
        number = number,
        season = season,
        title = title,
        thumbnailUrl = thumbnailUrl,
        durationMs = durationMs,
        data = data,
    )

    private fun formatEpisodeShortLabel(ep: Episode): String {
        val numStr = ep.number.let { n ->
            if (n % 1f == 0f) n.toInt().toString() else n.toString()
        }
        val seasonNum = ep.season
        return if (seasonNum != null && seasonNum > 0) "S$seasonNum E$numStr" else "Ép. $numStr"
    }
}
