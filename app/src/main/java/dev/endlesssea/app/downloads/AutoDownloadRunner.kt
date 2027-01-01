package dev.endlesssea.app.downloads

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.ui.details.linksFlowCompat
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.data.db.EpisodeDao
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.data.db.WatchHistoryDao
import dev.endlesssea.downloader.DownloadEngine
import dev.endlesssea.extensions.api.model.Episode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Résultat d'une passe automatique, pour l'écran comme pour l'arrière-plan. */
data class AutoPassResult(
    val enqueued: Int = 0,
    /** Épisodes découverts à la source pendant cette passe (inconnus de Room avant). */
    val discovered: Int = 0,
    val scheduledDeletes: Int = 0,
    val deleted: Int = 0,
    val freedBytes: Long = 0L,
    val pendingAutoDelete: Map<String, Long> = emptyMap(),
    /** Phases en échec (le worker réessaiera avec backoff). */
    val failures: Int = 0,
)

/**
 * §es-113/114 — passe automatique partagée entre l'écran Téléchargements
 * et le worker d'arrière-plan opt-in ([AutoDownloadWorker]).
 *
 * Avant : la passe ne tournait qu'à l'ouverture de l'écran et ne voyait
 * que les épisodes déjà en Room. Ici, pour les seules séries/catégories
 * en opt-in explicite, la passe **découvre** d'abord les nouveaux
 * épisodes à la source existante (`load` + pages `loadEpisodes` bornées,
 * même contrat d'extension, aucune source nouvelle), les enregistre en
 * Room comme le fait la fiche, puis applique le planificateur pur
 * (Wi-Fi par défaut, plafond par passe, download-ahead, exclusions).
 *
 * Bornes dures : au plus [MAX_SERIES_PER_PASS] séries interrogées,
 * séquentiellement, timeout par série, échéance totale de passe, pages
 * d'épisodes limitées. Hors-ligne strict (§es-117) = aucune découverte.
 * Zéro télémétrie : rien ne sort de l'appareil hors les requêtes aux
 * sources déjà installées que l'utilisateur a mises en opt-in.
 */
@Singleton
class AutoDownloadRunner @Inject constructor(
    private val dao: DownloadsDao,
    private val episodeDao: EpisodeDao,
    private val libraryDao: LibraryDao,
    private val watchHistoryDao: WatchHistoryDao,
    private val mediaDao: MediaDao,
    private val engine: DownloadEngine,
    private val registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
    private val sharedExtractors: dev.endlesssea.extensions.loader.SharedExtractorRegistry,
    @ApplicationContext private val context: Context,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
) {
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Une seule passe à la fois, quel que soit l'appelant (écran ou worker). */
    suspend fun runPass(): AutoPassResult {
        if (!running.compareAndSet(false, true)) {
            return AutoPassResult(pendingAutoDelete = prefs.net.autoDeleteScheduled.value)
        }
        return try {
            val deleteResult = runCatching { checkAutoDelete() }
            val downloadResult = runCatching { checkAutoDownload() }
            val delete = deleteResult.getOrDefault(AutoPassResult())
            val download = downloadResult.getOrDefault(AutoPassResult())
            delete.copy(
                enqueued = download.enqueued,
                discovered = download.discovered,
                failures = (if (deleteResult.isFailure) 1 else 0) +
                    (if (downloadResult.isFailure) 1 else 0),
            )
        } finally {
            running.set(false)
        }
    }

    // ------------------------------------------------------------ §es-114 suppression

    private suspend fun checkAutoDelete(): AutoPassResult {
        val profileId = prefs.activeProfileId.value
        val history = watchHistoryDao.all(profileId).associateBy { it.episodeId }
        val pinned = dev.endlesssea.app.max13d.Max13dStore.readPinnedIds(context)
        val completed = dao.observeAllOrdered().first()
            .filter {
                it.status == DownloadStatus.COMPLETED.name && it.profileId == profileId
            }
        val downloads = completed.map { task ->
            val entry = task.episodeId?.let { history[it] }
            WatchedDownload(
                taskId = task.id,
                episodeId = task.episodeId,
                watchedFraction = if (entry == null) 0f else
                    AutoDeletePlanner.watchedFraction(
                        entry.watched, entry.positionMs, entry.durationMs,
                    ),
                watchedAtEpochMs = entry?.updatedAt ?: 0L,
                pinned = task.id in pinned,
            )
        }
        val plan = AutoDeletePlanner.plan(
            downloads = downloads,
            rules = AutoDeleteRules(
                enabled = prefs.net.autoDeleteWatchedDownloads.value,
                thresholdPct = prefs.net.autoDeleteThresholdPct.value,
                delayHours = prefs.net.autoDeleteDelayHours.value,
                cancelledTaskIds = prefs.net.autoDeleteCancelled.value,
            ),
            scheduled = prefs.net.autoDeleteScheduled.value,
            nowEpochMs = System.currentTimeMillis(),
        )
        var scheduled = prefs.net.autoDeleteScheduled.value
        plan.forget.forEach { scheduled = scheduled - it }
        scheduled = scheduled + plan.schedule
        var freed = 0L
        var deleted = 0
        plan.deleteNow.forEach { taskId ->
            val task = dao.byId(taskId)
            if (task == null) {
                scheduled = scheduled - taskId
                return@forEach
            }
            // Suppression complète via le moteur (vidéo + sidecars) ;
            // l'espace n'est compté que si tout est réellement parti.
            val ok = runCatching { engine.deleteTask(taskId) }.getOrDefault(false)
            if (ok) {
                freed += task.totalBytes
                deleted++
                scheduled = scheduled - taskId
            }
            // Échec : la programmation reste, la prochaine passe réessaiera
            // au lieu d'oublier un fichier encore présent.
        }
        prefs.net.setAutoDeleteScheduled(scheduled)
        return AutoPassResult(
            scheduledDeletes = plan.schedule.size,
            deleted = deleted,
            freedBytes = freed,
            pendingAutoDelete = scheduled,
        )
    }

    // ------------------------------------------------------------ §es-113 découverte + file

    private suspend fun checkAutoDownload(): AutoPassResult {
        val rules = AutoDownloadRules(
            optInSeries = prefs.net.autoDownloadSeries.value,
            optInCategories = prefs.net.autoDownloadCategories.value,
            excludedSeries = prefs.net.autoDownloadExcludedSeries.value,
            wifiOnly = prefs.net.autoDownloadWifiOnly.value,
            onUnmeteredWifi = dev.endlesssea.app.net.MobileData.isUnmeteredWifi(context),
            cap = prefs.net.autoDownloadCap.value,
            aheadCount = prefs.net.preDownloadNextCount.value,
        )
        if (rules.optInSeries.isEmpty() && rules.optInCategories.isEmpty()) {
            return AutoPassResult()
        }
        // Wi-Fi exigé et absent : ni découverte ni mise en file (le
        // planificateur refuserait tout, autant ne pas interroger les sources).
        if (rules.wifiOnly && !rules.onUnmeteredWifi) return AutoPassResult()
        val profileId = prefs.activeProfileId.value
        val library = libraryDao.all(profileId)
        val categoryByMedia = library.associate { it.mediaId to it.category }
        val mediaIds = (rules.optInSeries +
            library.filter { it.category in rules.optInCategories }.map { it.mediaId })
            .filter { it !in rules.excludedSeries }
            .distinct()
        if (mediaIds.isEmpty()) return AutoPassResult()

        val discovered = discoverNewEpisodes(mediaIds)

        val tasks = dao.observeAllOrdered().first()
        val downloadedEpisodes = tasks
            .filter { it.status == DownloadStatus.COMPLETED.name }
            .mapNotNull { it.episodeId }.toSet()
        // Un échec existant n'est pas recréé à chaque passe : l'utilisateur
        // relance explicitement depuis la carte de l'échec.
        val queuedEpisodes = tasks
            .filter { it.status != DownloadStatus.COMPLETED.name }
            .mapNotNull { it.episodeId }.toSet()
        val watchedEpisodes = watchHistoryDao.all(profileId)
            .filter { it.watched }.map { it.episodeId }.toSet()
        val candidates = mediaIds.flatMap { mediaId ->
            episodeDao.ofMedia(mediaId).first().map { episode ->
                AutoCandidate(
                    episodeId = episode.id,
                    mediaId = mediaId,
                    category = categoryByMedia[mediaId],
                    season = episode.season,
                    number = episode.number,
                    alreadyDownloaded = episode.id in downloadedEpisodes,
                    alreadyQueued = episode.id in queuedEpisodes,
                    watched = episode.id in watchedEpisodes,
                )
            }
        }
        val plan = AutoDownloadPlanner.plan(candidates, rules)
        var enqueued = 0
        for (candidate in plan.toEnqueue) {
            if (enqueueAutoCandidate(candidate)) enqueued++
        }
        if (enqueued > 0) {
            DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = prefs.net.buildConstraintPolicy(
                    prefs.wifiOnly.value, prefs.allowMobileData.value,
                ),
            )
        }
        return AutoPassResult(enqueued = enqueued, discovered = discovered)
    }

    /**
     * Interroge la source existante de chaque série en opt-in (borné) et
     * enregistre ses épisodes en Room. Renvoie le nombre d'épisodes
     * inconnus avant la passe. Une source en échec n'empêche pas les
     * autres ; rien n'est supprimé si la source répond moins qu'avant.
     */
    private suspend fun discoverNewEpisodes(mediaIds: List<String>): Int {
        if (prefs.net.strictOffline.value) return 0
        var discovered = 0
        val deadline = System.currentTimeMillis() + PASS_DEADLINE_MS
        // Rotation persistante : au-delà de 12 séries, les suivantes
        // sont découvertes aux passes suivantes au lieu de jamais.
        val cursorPrefs = context.getSharedPreferences(
            "auto_download_cursor", Context.MODE_PRIVATE,
        )
        val cursor = cursorPrefs.getInt("discovery_cursor", 0)
            .mod(mediaIds.size.coerceAtLeast(1))
        val rotated = mediaIds.drop(cursor) + mediaIds.take(cursor)
        val batch = rotated.take(MAX_SERIES_PER_PASS)
        cursorPrefs.edit()
            .putInt("discovery_cursor", (cursor + batch.size).mod(mediaIds.size.coerceAtLeast(1)))
            .apply()
        for (mediaId in batch) {
            if (System.currentTimeMillis() > deadline) break
            val extId = mediaId.substringBefore(':', "")
            val mediaKey = mediaId.substringAfter(':', "")
            // Local/importé : pas de source à interroger, jamais deviné.
            if (extId.isBlank() || mediaKey.isBlank() ||
                extId == "local" || extId == "import"
            ) {
                continue
            }
            val knownIds = episodeDao.ofMedia(mediaId).first().map { it.id }.toSet()
            val fetched = withTimeoutOrNull(SERIES_TIMEOUT_MS) {
                runCatching {
                    val ext = registry.instance(extId)
                    val details = ext.load(mediaKey)
                    val episodes = details.seasons.flatMap { it.episodes }.toMutableList()
                    // Pages suivantes bornées (sources à défilement infini) :
                    // page 2 toujours sondée comme sur la fiche, page 3
                    // seulement si la source annonce une suite.
                    var page = 2
                    while (page <= MAX_EPISODE_PAGES) {
                        val next = runCatching { ext.loadEpisodes(mediaKey, page) }
                            .getOrNull() ?: break
                        if (next.items.isEmpty()) break
                        episodes += next.items
                        if (!next.hasNextPage) break
                        page++
                    }
                    episodes
                }.getOrNull()
            }.orEmpty()
            if (fetched.isEmpty()) continue
            val unique = fetched.distinctBy { it.id }
            episodeDao.upsertAll(unique.map { it.toEntity(mediaId) })
            discovered += unique.count { it.id !in knownIds }
        }
        return discovered
    }

    private fun Episode.toEntity(mediaId: String) = EpisodeEntity(
        id = id,
        mediaId = mediaId,
        season = season,
        number = number,
        title = title,
        thumbnailUrl = thumbnailUrl,
        durationMs = durationMs,
        data = data,
    )

    /** Résout le meilleur lien existant et met l'épisode en file, comme en manuel. */
    private suspend fun enqueueAutoCandidate(candidate: AutoCandidate): Boolean {
        val epEntity = episodeDao.byId(candidate.episodeId) ?: return false
        val mediaId = candidate.mediaId
        val extId = mediaId.substringBefore(':', "")
        if (extId.isBlank()) return false
        val episode = Episode(
            id = epEntity.id, number = epEntity.number, season = epEntity.season,
            title = epEntity.title, thumbnailUrl = epEntity.thumbnailUrl,
            durationMs = epEntity.durationMs, data = epEntity.data,
        )
        val sourceNsfw = runCatching { registry.isNsfw(extId) }.getOrDefault(false)
        val links = withTimeoutOrNull(30_000L) {
            runCatching {
                registry.instance(extId)
                    .linksFlowCompat(
                        dev.endlesssea.extensions.api.model.LinkRequest(
                            episode = episode, mediaId = mediaId,
                        ),
                        sharedExtractors = sharedExtractors,
                        allowNsfw = sourceNsfw,
                    )
                    .toList()
            }.getOrDefault(emptyList())
        }.orEmpty()
        val ranked = SourcePriorityEngine.rankCandidatesForDownload(
            links = links,
            config = prefs.buildPriorityConfig(mediaId),
            includeEmbedsFallback = true,
        )
        val link = ranked.firstOrNull() ?: return false
        val media = mediaDao.byId(mediaId)
        val seriesTitle = media?.customTitle ?: media?.title ?: mediaId
        val extension = when (link.streamType) {
            dev.endlesssea.extensions.api.model.StreamType.HLS -> "ts"
            dev.endlesssea.extensions.api.model.StreamType.DASH -> "mp4"
            else -> link.url.substringBefore('?').substringAfterLast('.', "mp4")
                .lowercase().takeIf { it in setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "ts") } ?: "mp4"
        }
        val fileName = dev.endlesssea.core.util.FileNames.videoName(
            seriesTitle,
            movie = media?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE.name,
            year = media?.year,
            season = epEntity.season,
            episode = epEntity.number,
            episodeTitle = epEntity.title,
            quality = link.quality.takeUnless {
                it == dev.endlesssea.extensions.api.model.Quality.UNKNOWN
            }?.label.orEmpty(),
            language = link.audioLang.name,
            extension = extension,
        )
        val sourceName = runCatching { registry.instance(extId).info.name }.getOrDefault(extId)
        val relDirs = listOf(
            dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR, sourceName, seriesTitle,
        )
        val dir = java.io.File(context.getExternalFilesDir(null), "EndlessSea").apply { mkdirs() }
        engine.enqueue(
            dev.endlesssea.data.db.DownloadTaskEntity(
                id = "dl-auto-${java.util.UUID.randomUUID()}",
                mediaId = mediaId,
                episodeId = candidate.episodeId,
                url = link.url,
                headersJson = if (link.headers.isEmpty()) "{}"
                    else org.json.JSONObject(link.headers).toString(),
                server = link.server,
                quality = link.quality.name,
                streamType = link.streamType.name,
                targetUri = java.io.File(dir, fileName).toURI().toString(),
                fileName = fileName,
                displayPath = (relDirs + fileName).joinToString("/"),
                subtitlesJson = dev.endlesssea.core.subtitle.encodeSidecars(
                    link.subtitles.map {
                        dev.endlesssea.core.subtitle.SidecarTrack(it.url, it.lang, it.label, it.format.name)
                    },
                ),
                status = DownloadStatus.QUEUED.name,
                profileId = prefs.activeProfileId.value,
            ),
        )
        return true
    }

    companion object {
        /** Séries interrogées au maximum par passe (découverte séquentielle). */
        const val MAX_SERIES_PER_PASS = 12

        /** Timeout par série (fiche + pages d'épisodes). */
        const val SERIES_TIMEOUT_MS = 20_000L

        /** Échéance totale de la phase découverte. */
        const val PASS_DEADLINE_MS = 4 * 60_000L

        /** Dernière page d'épisodes sondée (page 1 = fiche). */
        const val MAX_EPISODE_PAGES = 3
    }
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface AutoDownloadEntryPoint {
    fun runner(): AutoDownloadRunner
    fun prefs(): dev.endlesssea.app.di.AppPrefs
}
