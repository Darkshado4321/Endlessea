package dev.endlesssea.extensions.loader

import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.MissingResourceRequest
import dev.endlesssea.extensions.api.model.MissingResourceResult
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates host extractors (`ExtractorApi`) and cross-extension missing resource fallback
 * across all enabled extensions:
 * - Concurrent bounded resolution (`Semaphore(4)`)
 * - In-flight coalescing so identical concurrent embed URLs resolve once
 * - Bounded 5-minute TTL cache invalidated automatically on extension changes
 * - `LinkageError` protection for legacy `.esx` extensions compiled before additive API methods
 */
class SharedExtractorRegistry(
    private val extensionsProvider: suspend () -> List<Pair<String, EsExtension>>,
    registerInvalidate: (() -> Unit) -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    constructor(registry: ExtensionRegistry) : this(
        extensionsProvider = { registry.enabledExtensions() },
        registerInvalidate = { listener -> registry.addOnChangeListener(listener) },
    )

    private data class CacheKey(val url: String, val referer: String?)
    private data class CacheEntry(val links: List<VideoLink>, val expiresAtMs: Long)

    private val cacheLock = Any()
    private val cache = Collections.synchronizedMap(
        object : LinkedHashMap<CacheKey, CacheEntry>(MAX_CACHE_ENTRIES + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, CacheEntry>?): Boolean =
                size > MAX_CACHE_ENTRIES
        },
    )
    private val inFlight = ConcurrentHashMap<CacheKey, CompletableDeferred<List<VideoLink>>>()

    init {
        registerInvalidate { invalidateCache() }
    }

    fun invalidateCache() {
        synchronized(cacheLock) { cache.clear() }
    }

    /** Resolves an embed URL using any matching extension-contributed [ExtractorApi], sorted by priority. */
    suspend fun resolveEmbed(
        url: String,
        referer: String? = null,
        collectSubtitles: MutableList<SubtitleTrack>? = null,
    ): List<VideoLink> {
        if (url.isBlank()) return emptyList()
        val key = CacheKey(url, referer)
        val now = clockMs()
        synchronized(cacheLock) {
            val cached = cache[key]
            if (cached != null) {
                if (cached.expiresAtMs > now) return cached.links
                cache.remove(key)
            }
        }

        val mine = CompletableDeferred<List<VideoLink>>()
        val existing = inFlight.putIfAbsent(key, mine)
        if (existing != null) {
            return existing.await()
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                val extractors = collectMatchingExtractors(url)
                if (extractors.isEmpty()) return@withContext emptyList()
                val discoveredSubs = mutableListOf<SubtitleTrack>()
                val resolved = mutableListOf<VideoLink>()
                for ((ownerName, extractor) in extractors) {
                    val links = try {
                        val callbackCollected = mutableListOf<VideoLink>()
                        val returned = extractor.getUrl(
                            url = url,
                            referer = referer,
                            subtitleCallback = { sub -> synchronized(discoveredSubs) { discoveredSubs += sub } },
                            callback = { link -> synchronized(callbackCollected) { callbackCollected += link } },
                        )
                        (callbackCollected + returned).distinctBy { Triple(it.url, it.quality, it.server) }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    if (links.isNotEmpty()) {
                        val attached = synchronized(discoveredSubs) { discoveredSubs.toList() }
                        links.forEach { link ->
                            val mergedSubs = (link.subtitles + attached).distinctBy { it.url }
                            val labeledServer = link.server.ifBlank { "${extractor.name} ($ownerName)" }
                            resolved += link.copy(
                                server = labeledServer,
                                subtitles = mergedSubs,
                                headers = if (link.headers.isEmpty() && !referer.isNullOrBlank()) {
                                    mapOf("Referer" to referer)
                                } else link.headers,
                            )
                        }
                        break
                    }
                }
                if (collectSubtitles != null) {
                    synchronized(discoveredSubs) { collectSubtitles += discoveredSubs }
                }
                resolved.distinctBy { Triple(it.url, it.quality, it.audioLang) }
            }
            if (result.isNotEmpty()) {
                synchronized(cacheLock) {
                    cache[key] = CacheEntry(result, clockMs() + CACHE_TTL_MS)
                }
            }
            mine.complete(result)
            result
        } catch (t: Throwable) {
            mine.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key, mine)
        }
    }

    /** Expands any [StreamType.EMBED] links concurrently while preserving direct links and fallbacks. */
    suspend fun expandLinks(
        links: List<VideoLink>,
        perLinkTimeoutMs: Long = DEFAULT_EXPAND_TIMEOUT_MS,
    ): List<VideoLink> = coroutineScope {
        if (links.isEmpty()) return@coroutineScope emptyList()
        val gate = Semaphore(EXPAND_CONCURRENCY)
        val expandedBatches = links.map { link ->
            async(Dispatchers.IO) {
                if (link.streamType != StreamType.EMBED) {
                    listOf(link)
                } else {
                    gate.withPermit {
                        expandSingleEmbed(link, perLinkTimeoutMs)
                    }
                }
            }
        }.awaitAll()
        expandedBatches.flatten().distinctBy { Triple(it.url, it.audioLang, it.quality) }
    }

    /** Streaming expansion: direct links emit immediately while embeds resolve concurrently. */
    fun expandFlow(
        upstream: Flow<VideoLink>,
        perLinkTimeoutMs: Long = DEFAULT_EXPAND_TIMEOUT_MS,
    ): Flow<VideoLink> = channelFlow {
        val gate = Semaphore(EXPAND_CONCURRENCY)
        coroutineScope {
            upstream.collect { link ->
                if (link.streamType != StreamType.EMBED) {
                    send(link)
                } else {
                    launch(Dispatchers.IO) {
                        gate.withPermit {
                            expandSingleEmbed(link, perLinkTimeoutMs).forEach { send(it) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Queries other enabled extensions for missing metadata, trailers, subtitles, or streams
     * when the active source didn't provide them.
     */
    suspend fun resolveMissingResources(
        sourceExtId: String,
        request: MissingResourceRequest,
        perExtensionTimeoutMs: Long = DEFAULT_MISSING_TIMEOUT_MS,
    ): MissingResourceResult? = withContext(Dispatchers.IO) {
        if (request.title.isBlank() || request.needed.isEmpty()) return@withContext null
        val candidates = runCatching { extensionsProvider() }.getOrDefault(emptyList())
            .filter { (_, ext) ->
                val extId = runCatching { ext.info.id }.getOrNull()
                !extId.isNullOrBlank() && extId != sourceExtId
            }
        if (candidates.isEmpty()) return@withContext null

        val mergedLinks = mutableListOf<VideoLink>()
        val mergedSubs = mutableListOf<SubtitleTrack>()
        var trailerUrl: String? = null
        var posterUrl: String? = null
        var bannerUrl: String? = null
        var synopsis: String? = null
        val mergedGenres = linkedSetOf<String>()

        val gate = Semaphore(EXPAND_CONCURRENCY)
        val partialResults = coroutineScope {
            candidates.map { (_, ext) ->
                async {
                    gate.withPermit {
                        withTimeoutOrNull(perExtensionTimeoutMs) {
                            try {
                                ext.resolveMissingResources(request)
                            } catch (c: CancellationException) {
                                throw c
                            } catch (_: Throwable) {
                                // Covers LinkageError / AbstractMethodError on older .esx plugins
                                null
                            }
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        for (res in partialResults) {
            if (res.links.isNotEmpty()) mergedLinks += res.links
            if (res.subtitles.isNotEmpty()) mergedSubs += res.subtitles
            if (trailerUrl.isNullOrBlank() && !res.trailerUrl.isNullOrBlank()) trailerUrl = res.trailerUrl
            if (posterUrl.isNullOrBlank() && !res.posterUrl.isNullOrBlank()) posterUrl = res.posterUrl
            if (bannerUrl.isNullOrBlank() && !res.bannerUrl.isNullOrBlank()) bannerUrl = res.bannerUrl
            if (synopsis.isNullOrBlank() && !res.synopsis.isNullOrBlank()) synopsis = res.synopsis
            mergedGenres += res.genres
        }

        val cleanLinks = mergedLinks.distinctBy { Triple(it.url, it.audioLang, it.quality) }
        val cleanSubs = mergedSubs.distinctBy { it.url }
        if (cleanLinks.isEmpty() && cleanSubs.isEmpty() && trailerUrl == null &&
            posterUrl == null && bannerUrl == null && synopsis == null && mergedGenres.isEmpty()
        ) {
            null
        } else {
            MissingResourceResult(
                links = cleanLinks,
                subtitles = cleanSubs,
                trailerUrl = trailerUrl,
                posterUrl = posterUrl,
                bannerUrl = bannerUrl,
                synopsis = synopsis,
                genres = mergedGenres.toList(),
            )
        }
    }

    private suspend fun expandSingleEmbed(link: VideoLink, timeoutMs: Long): List<VideoLink> {
        val referer = link.headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
        val resolved = runCatching {
            withTimeoutOrNull(timeoutMs) {
                resolveEmbed(link.url, referer = referer)
            }
        }.getOrNull().orEmpty()
        if (resolved.isEmpty()) return listOf(link)
        return resolved.map { item ->
            item.copy(
                subtitles = (item.subtitles + link.subtitles).distinctBy { it.url },
                headers = link.headers + item.headers,
                audioLang = if (item.audioLang == dev.endlesssea.extensions.api.model.AudioLang.OTHER) {
                    link.audioLang
                } else item.audioLang,
            )
        }
    }

    private suspend fun collectMatchingExtractors(url: String): List<Pair<String, ExtractorApi>> {
        val all = runCatching { extensionsProvider() }.getOrDefault(emptyList())
        return all.flatMap { (name, ext) ->
            try {
                ext.extractors().map { name to it }
            } catch (_: Throwable) {
                emptyList()
            }
        }.filter { (_, extractor) ->
            try {
                extractor.matchesUrl(url)
            } catch (_: Throwable) {
                false
            }
        }.sortedByDescending { (_, extractor) ->
            try {
                extractor.priority
            } catch (_: Throwable) {
                0
            }
        }
    }

    private companion object {
        const val MAX_CACHE_ENTRIES = 64
        const val CACHE_TTL_MS = 5 * 60 * 1_000L
        const val EXPAND_CONCURRENCY = 4
        const val DEFAULT_EXPAND_TIMEOUT_MS = 15_000L
        const val DEFAULT_MISSING_TIMEOUT_MS = 8_000L
    }
}
