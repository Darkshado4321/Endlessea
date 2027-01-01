package dev.endlesssea.extensions.loader

import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.MissingResourceRequest
import dev.endlesssea.extensions.api.model.MissingResourceResult
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.api.model.derive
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
 * across all enabled extensions :
 * - Concurrent bounded resolution (`Semaphore(4)`)
 * - In-flight coalescing so identical concurrent embed URLs resolve once
 * - Bounded 5-minute TTL cache invalidated automatically on extension changes
 * - `LinkageError` protection for legacy `.esx` extensions compiled before additive API methods
 */
/** Moteurs qui ne savent pas répondre à resolveMissingResources (§corpus-J). */
internal interface NoMissingResourcesSupport

class SharedExtractorRegistry(
    private val extensionsProvider: suspend () -> List<Pair<String, EsExtension>>,
    registerInvalidate: (() -> Unit) -> Unit = {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val isNsfwExtension: suspend (String) -> Boolean = { false },
    private val fallbackExtractorsProvider: () -> List<Pair<String, ExtractorApi>> = { emptyList() },
) {
    constructor(
        registry: ExtensionRegistry,
        fallbackHttp: dev.endlesssea.extensions.api.ExtensionHttpClient? = null,
    ) : this(
        extensionsProvider = { registry.enabledExtensions() },
        registerInvalidate = { listener -> registry.addOnChangeListener(listener) },
        isNsfwExtension = { pkg -> registry.isNsfw(pkg) },
    ) {
        if (fallbackHttp != null) {
            registerBuiltInFallbacks(fallbackHttp)
        }
    }

    @Volatile
    private var dynamicFallbacksProvider: (() -> List<Pair<String, ExtractorApi>>)? = null

    /**
     * Dernier recours universel, branché par la couche application (renifleur WebView).
     *
     * Il n'est sollicité que lorsque AUCUN extracteur nommé — ni d'extension, ni intégré —
     * n'a su produire un lien. C'est ce qui permet de lire un hébergeur inconnu, y compris
     * un hébergeur apparu après la publication de cette version.
     *
     * Volontairement hors du module `extensions-loader`: il a besoin d'un `Context` Android
     * et d'un WebView, que seule l'application possède.
     */
    @Volatile
    var lastResortResolver: (suspend (url: String, referer: String?) -> List<VideoLink>)? = null

    /**
     * Recupere le corps d'une page d'embed, pour y detecter une redirection
     * JavaScript. Pose par l'app, qui possede le client HTTP partage.
     *
     * Pourquoi : des hebergeurs comme VOE ne servent plus la page du lecteur
     * sur un domaine stable. Ils servent 700 octets de JavaScript qui renvoie
     * vers un domaine jetable, renouvele au fil des semaines. L'extracteur VOE
     * sait traiter la page d'arrivee, mais `matchesUrl` le rejette parce que le
     * domaine de depart lui est inconnu : on tombe alors sur le renifleur, bien
     * plus lent et moins fiable. Suivre le saut AVANT d'abandonner remet
     * l'extracteur nomme dans le jeu, pour ces domaines-la comme pour ceux qui
     * n'existent pas encore.
     */
    @Volatile
    var pageFetcher: (suspend (url: String, referer: String?) -> String?)? = null

    /** Relevé d'usage du filet universel pour un hôte donné. */
    data class UnknownHostUsage(
        val host: String,
        val attempts: Long,
        val successes: Long,
        val lastMs: Long,
        val lastUsedMs: Long,
    )

    private data class MutableLastResortStat(
        var attempts: Long = 0L,
        var successes: Long = 0L,
        var lastMs: Long = 0L,
        var lastUsedMs: Long = 0L,
    )

    private val lastResortLock = Any()
    private val lastResortStats = linkedMapOf<String, MutableLastResortStat>()
    private val _unknownHostUsage = kotlinx.coroutines.flow.MutableStateFlow<List<UnknownHostUsage>>(emptyList())

    /**
     * Hébergeurs lus sans extracteur dédié, les plus fréquents d'abord.
     * Sert à décider quel extracteur écrire ensuite.
     */
    val unknownHostUsage: kotlinx.coroutines.flow.StateFlow<List<UnknownHostUsage>> = _unknownHostUsage

    fun registerBuiltInFallbacks(http: dev.endlesssea.extensions.api.ExtensionHttpClient) {
        val list = BuiltInExtractors.all(http) { url, referer -> resolveEmbed(url, referer) }
            .map { BuiltInExtractors.FALLBACK_OWNER_NAME to it }
        dynamicFallbacksProvider = { list }
        // Le meme client sert a lire les pages de renvoi (§saut-js) : il porte
        // deja le bon agent et le pot a cookies partage.
        pageFetcher = { url, referer ->
            BuiltInExtractors.getWithHeaders(http, url, referer)?.body
        }
        invalidateCache()
    }

    private data class CacheKey(val url: String, val referer: String?, val allowNsfw: Boolean)
    private data class CacheEntry(
        val links: List<VideoLink>,
        val subtitles: List<SubtitleTrack>,
        val expiresAtMs: Long,
    )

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

    data class ContributedExtractorInfo(
        val extensionName: String,
        val extractorName: String,
        val mainUrl: String,
        val hosts: List<String>,
        val priority: Int,
    )

    fun invalidateCache() {
        synchronized(cacheLock) { cache.clear() }
    }

    private suspend fun isExtNsfw(ext: EsExtension): Boolean {
        if (runCatching { ext.info.nsfw }.getOrDefault(false)) return true
        val extId = runCatching { ext.info.id }.getOrNull().orEmpty()
        return extId.isNotBlank() && runCatching { isNsfwExtension(extId) }.getOrDefault(false)
    }

    private fun activeFallbacks(): List<Pair<String, ExtractorApi>> =
        dynamicFallbacksProvider?.invoke() ?: fallbackExtractorsProvider()

    /** Lists all video host extractors currently transmitted from installed extensions or built-in fallbacks. */
    suspend fun listContributedExtractors(
        includeNsfw: Boolean = AppEnv.showNsfw,
    ): List<ContributedExtractorInfo> = withContext(Dispatchers.IO) {
        val all = runCatching { extensionsProvider() }.getOrDefault(emptyList())
        val fromExtensions = all.filter { (_, ext) -> includeNsfw || !isExtNsfw(ext) }
            .flatMap { (ownerName, ext) ->
                runCatching {
                    ext.extractors().map { extractor ->
                        ContributedExtractorInfo(
                            extensionName = ownerName,
                            extractorName = extractor.name,
                            mainUrl = extractor.mainUrl,
                            hosts = extractor.hosts.distinct(),
                            priority = extractor.priority,
                        )
                    }
                }.getOrDefault(emptyList())
            }.sortedByDescending { it.priority }
        val builtIns = activeFallbacks().map { (ownerName, extractor) ->
            ContributedExtractorInfo(
                extensionName = ownerName,
                extractorName = extractor.name,
                mainUrl = extractor.mainUrl,
                hosts = extractor.hosts.distinct(),
                priority = extractor.priority,
            )
        }
        (fromExtensions + builtIns)
    }

    /** Returns true if any extension-contributed extractor matches [url]. */
    suspend fun canResolve(
        url: String,
        allowNsfw: Boolean = AppEnv.showNsfw,
    ): Boolean = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext false
        collectMatchingExtractors(url, allowNsfw = allowNsfw).isNotEmpty()
    }

    /** Resolves an embed URL using any matching extension-contributed [ExtractorApi], sorted by priority. */
    suspend fun resolveEmbed(
        url: String,
        referer: String? = null,
        collectSubtitles: MutableList<SubtitleTrack>? = null,
        allowNsfw: Boolean = AppEnv.showNsfw,
    ): List<VideoLink> {
        if (url.isBlank()) return emptyList()
        val key = CacheKey(url, referer, allowNsfw)
        val now = clockMs()
        synchronized(cacheLock) {
            val cached = cache[key]
            if (cached != null) {
                if (cached.expiresAtMs > now) {
                    // §chantier-E : les sous-titres découverts survivent au cache
                    // (avant, un second appel les perdait).
                    collectSubtitles?.let { it += cached.subtitles }
                    return cached.links
                }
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
                val extractors = collectMatchingExtractors(url, allowNsfw = allowNsfw)
                if (extractors.isEmpty()) {
                    val hopped = followJsRedirect(url, referer, allowNsfw, collectSubtitles)
                    return@withContext hopped ?: resolveWithLastResort(url, referer)
                }
                val discoveredSubs = mutableListOf<SubtitleTrack>()
                val resolved = mutableListOf<VideoLink>()
                for ((ownerName, extractor) in extractors.take(MAX_EXTRACTORS_TRIED)) {
                    val links = try {
                        val callbackCollected = mutableListOf<VideoLink>()
                        val returned = withTimeoutOrNull(PER_EXTRACTOR_TIMEOUT_MS) {
                            extractor.getUrl(
                                url = url,
                                referer = referer,
                                subtitleCallback = { sub -> synchronized(discoveredSubs) { discoveredSubs += sub } },
                                callback = { link -> synchronized(callbackCollected) { callbackCollected += link } },
                            )
                        }.orEmpty()
                        (callbackCollected + returned).distinctBy { Triple(it.url, it.quality, it.server) }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (captcha: dev.endlesssea.extensions.api.error.SourceException.CaptchaRequired) {
                        // Un captcha n'est pas un extracteur muet : le propager
                        // pour la vérification visible, au lieu de lancer le
                        // renifleur sur une page de défi.
                        throw captcha
                    } catch (t: Throwable) {
                        dev.endlesssea.core.diag.EsLog.e(
                            "Extension",
                            "SharedExtractorRegistry",
                            "extracteur en échec : ${extractor.name.take(60)}",
                            t.javaClass.simpleName,
                            recoverable = true,
                        )
                        emptyList()
                    }
                    if (links.isNotEmpty()) {
                        val attached = synchronized(discoveredSubs) { discoveredSubs.toList() }
                        links.forEach { link ->
                            val mergedSubs = (link.subtitles + attached).distinctBy { it.url }
                            val labeledServer = link.server.ifBlank { "${extractor.name} ($ownerName)" }
                            resolved += link.derive(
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
                val named = resolved.distinctBy { EngineGuards.linkDedupKey(it) }
                // Des extracteurs correspondaient mais aucun n'a rendu de lien
                // (hébergeur qui a changé son code) : on tente quand même le renifleur.
                named.ifEmpty {
                    followJsRedirect(url, referer, allowNsfw, collectSubtitles)
                        ?: resolveWithLastResort(url, referer, matchedButSilent = true)
                }
            }
            if (result.isNotEmpty()) {
                // Un lien signé qui expire avant le TTL ne doit pas être resservi.
                val earliestExpiry = result.map { it.expiresAtMs }.filter { it > 0L }.minOrNull()
                val ttl = if (earliestExpiry != null) {
                    minOf(CACHE_TTL_MS, (earliestExpiry - clockMs()).coerceAtLeast(0L))
                } else {
                    CACHE_TTL_MS
                }
                if (ttl > 0L) {
                    synchronized(cacheLock) {
                        cache[key] = CacheEntry(
                            links = result,
                            subtitles = result.flatMap { it.subtitles }.distinctBy { it.url },
                            expiresAtMs = clockMs() + ttl,
                        )
                    }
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

    /**
     * Suit une redirection JavaScript entre pages d'embed et re-resout la
     * cible, pour rendre la main aux extracteurs nommes.
     *
     * Rend `null` quand il n'y a pas de saut a suivre ou qu'il n'a rien donne,
     * ce que l'appelant distingue d'une liste vide : seul `null` autorise le
     * repli sur le renifleur.
     *
     * Garde-fous : au plus [MAX_JS_HOPS] sauts, jamais deux fois le meme hote
     * (une paire de domaines qui se renvoient l'un a l'autre boucle sinon a
     * l'infini), et la page doit etre courte — une vraie page de lecteur fait
     * des dizaines de kilo-octets, une page de renvoi en fait moins de deux
     * mille. Sans ce plafond, un `window.location.href` cite n'importe ou dans
     * un vrai lecteur nous ferait quitter une page parfaitement exploitable.
     */
    private suspend fun followJsRedirect(
        startUrl: String,
        referer: String?,
        allowNsfw: Boolean,
        collectSubtitles: MutableList<SubtitleTrack>?,
        depth: Int = 0,
    ): List<VideoLink>? {
        val fetch = pageFetcher ?: return null
        if (depth >= MAX_JS_HOPS) return null
        val body = withTimeoutOrNull(JS_HOP_TIMEOUT_MS) {
            runCatching { fetch(startUrl, referer) }.getOrNull()
        } ?: return null
        if (body.length > MAX_JS_HOP_PAGE_CHARS) return null
        val target = JS_REDIRECT_REGEX.find(body)?.groupValues?.getOrNull(1) ?: return null
        val fromHost = BuiltInExtractors.normalizeHost(startUrl)
        val toHost = BuiltInExtractors.normalizeHost(target) ?: return null
        if (toHost == fromHost) return null

        val next = collectMatchingExtractors(target, allowNsfw = allowNsfw)
        if (next.isEmpty()) {
            // Le saut mene encore a un domaine inconnu : on continue la chaine
            // plutot que d'abandonner, certains hebergeurs en enchainent deux.
            return followJsRedirect(target, startUrl, allowNsfw, collectSubtitles, depth + 1)
        }
        // Le referer attendu par l'hebergeur est la page qui a fait le renvoi.
        val links = resolveEmbed(target, startUrl, collectSubtitles, allowNsfw)
        return links.ifEmpty { null }
    }

    /**
     * Invoque le dernier recours universel. Jamais d'exception vers l'appelant :
     * un échec du renifleur doit rester une absence de lien, pas une erreur de lecture.
     */
    private suspend fun resolveWithLastResort(
        url: String,
        referer: String?,
        /**
         * Vrai quand des extracteurs nommes correspondaient mais n'ont rien
         * rendu. L'etiquette du journal doit distinguer les deux cas : on a
         * failli conclure qu'il manquait un extracteur pour bysebuho.com
         * alors qu'il en existe un (famille Filemoon) et qu'il est seulement
         * devenu muet. Chercher un extracteur deja present fait perdre
         * l'essentiel du temps de diagnostic.
         */
        matchedButSilent: Boolean = false,
    ): List<VideoLink> {
        val resolver = lastResortResolver ?: return emptyList()
        val host = hostOf(url)
        val startedAt = clockMs()
        val links = try {
            withTimeoutOrNull(LAST_RESORT_TIMEOUT_MS) { resolver(url, referer) }.orEmpty()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            emptyList()
        }
        recordLastResortUse(
            host,
            succeeded = links.isNotEmpty(),
            elapsedMs = clockMs() - startedAt,
            matchedButSilent = matchedButSilent,
        )
        return links
    }

    /**
     * Comptabilise chaque recours au filet universel, par hôte.
     *
     * Un hôte qui revient souvent ici est un hébergeur qu'il faudrait doter d'un
     * extracteur nommé : le filet le lit, mais lentement, sans choix de qualité
     * et sans sous-titres. Ces compteurs disent donc quoi ajouter en priorité,
     * au lieu de le deviner.
     */
    private fun recordLastResortUse(
        host: String,
        succeeded: Boolean,
        elapsedMs: Long,
        matchedButSilent: Boolean = false,
    ) {
        if (host.isBlank()) return
        val stat = synchronized(lastResortLock) {
            // Borné : les domaines jetables d'hébergeurs feraient grossir la
            // table sans fin sur la durée de vie du processus.
            if (host !in lastResortStats && lastResortStats.size >= MAX_LAST_RESORT_HOSTS) {
                lastResortStats.entries.minByOrNull { it.value.lastUsedMs }
                    ?.let { lastResortStats.remove(it.key) }
            }
            val st = lastResortStats.getOrPut(host) { MutableLastResortStat() }
            st.attempts += 1L
            if (succeeded) st.successes += 1L
            st.lastMs = elapsedMs
            st.lastUsedMs = clockMs()
            UnknownHostUsage(host, st.attempts, st.successes, st.lastMs, st.lastUsedMs)
        }
        runCatching {
            dev.endlesssea.core.diag.PerformanceTracker.record(
                operation = if (matchedButSilent) "extracteur-muet:$host" else "extracteur-absent:$host",
                component = "SharedExtractorRegistry",
                elapsedMs = elapsedMs,
                detail = if (succeeded) "flux detecte" else "aucun flux",
            )
        }
        publishLastResortStats()
        if (!succeeded) return
        runCatching {
            dev.endlesssea.core.diag.EsLog.e(
                "Extension",
                "SharedExtractorRegistry",
                "Hebergeur sans extracteur dedie : $host",
                "lu par detection automatique (${stat.attempts} fois, ${elapsedMs} ms)",
                recoverable = true,
            )
        }
    }

    private fun publishLastResortStats() {
        val snapshot = synchronized(lastResortLock) {
            lastResortStats.map { (host, st) ->
                UnknownHostUsage(host, st.attempts, st.successes, st.lastMs, st.lastUsedMs)
            }.sortedByDescending { it.attempts }
        }
        _unknownHostUsage.value = snapshot
    }

    private fun hostOf(url: String): String = runCatching {
        java.net.URI(url).host.orEmpty().removePrefix("www.")
    }.getOrDefault("")

    /** Expands any [StreamType.EMBED] links concurrently while preserving direct links and fallbacks. */
    suspend fun expandLinks(
        links: List<VideoLink>,
        perLinkTimeoutMs: Long = DEFAULT_EXPAND_TIMEOUT_MS,
        allowNsfw: Boolean = AppEnv.showNsfw,
    ): List<VideoLink> = coroutineScope {
        if (links.isEmpty()) return@coroutineScope emptyList()
        val gate = Semaphore(EXPAND_CONCURRENCY)
        val expandedBatches = links.map { link ->
            async(Dispatchers.IO) {
                if (link.streamType != StreamType.EMBED) {
                    listOf(link)
                } else {
                    gate.withPermit {
                        expandSingleEmbed(link, perLinkTimeoutMs, allowNsfw = allowNsfw)
                    }
                }
            }
        }.awaitAll()
        expandedBatches.flatten().distinctBy { EngineGuards.linkDedupKey(it) }
    }

    /** Streaming expansion : direct links emit immediately while embeds resolve concurrently. */
    fun expandFlow(
        upstream: Flow<VideoLink>,
        perLinkTimeoutMs: Long = DEFAULT_EXPAND_TIMEOUT_MS,
        allowNsfw: Boolean = AppEnv.showNsfw,
    ): Flow<VideoLink> = channelFlow {
        val gate = Semaphore(EXPAND_CONCURRENCY)
        val seen = java.util.Collections.synchronizedSet(HashSet<String>())
        coroutineScope {
            upstream.collect { link ->
                if (link.streamType != StreamType.EMBED) {
                    if (seen.add(EngineGuards.linkDedupKey(link))) send(link)
                } else {
                    launch(Dispatchers.IO) {
                        gate.withPermit {
                            expandSingleEmbed(link, perLinkTimeoutMs, allowNsfw = allowNsfw)
                                .forEach {
                                    if (seen.add(EngineGuards.linkDedupKey(it))) send(it)
                                }
                        }
                    }
                }
            }
        }
    }

    /**
     * Queries other enabled extensions for missing metadata, trailers, subtitles, or streams
     * when the active source didn't provide them.
     *
     * NSFW isolation : non-NSFW sources NEVER receive fallback resources or servers from NSFW
     * extensions, even when [AppEnv.showNsfw] is enabled globally.
     */
    suspend fun resolveMissingResources(
        sourceExtId: String,
        request: MissingResourceRequest,
        perExtensionTimeoutMs: Long = DEFAULT_MISSING_TIMEOUT_MS,
        allowNsfw: Boolean? = null,
    ): MissingResourceResult? = withContext(Dispatchers.IO) {
        if (request.title.isBlank() || request.needed.isEmpty()) return@withContext null
        val allExtensions = runCatching { extensionsProvider() }.getOrDefault(emptyList())
        val sourceExtension = allExtensions.firstOrNull { (_, ext) ->
            runCatching { ext.info.id }.getOrNull() == sourceExtId
        }?.second
        val sourceIsNsfw = sourceExtension?.let { isExtNsfw(it) }
            ?: runCatching { isNsfwExtension(sourceExtId) }.getOrDefault(false)
        val effectiveAllowNsfw = (allowNsfw ?: sourceIsNsfw) && sourceIsNsfw

        val candidates = allExtensions.filter { (_, ext) ->
            val extId = runCatching { ext.info.id }.getOrNull()
            // §corpus-J : les moteurs JS/déclaratifs n'implémentent pas
            // resolveMissingResources (défaut = null) ; avec 197 sources on
            // les appelait tous, par vagues de 8 avec timeout 8 s, pour rien.
            ext !is NoMissingResourcesSupport &&
                !extId.isNullOrBlank() &&
                extId != sourceExtId &&
                (effectiveAllowNsfw || !isExtNsfw(ext))
        }
        if (candidates.isEmpty()) return@withContext null

        val mergedLinks = mutableListOf<VideoLink>()
        val mergedSubs = mutableListOf<SubtitleTrack>()
        var trailerUrl: String? = null
        var posterUrl: String? = null
        var bannerUrl: String? = null
        var synopsis: String? = null
        val mergedGenres = linkedSetOf<String>()

        val needStream = dev.endlesssea.extensions.api.model.ResourceKind.STREAM in request.needed
        val needSub = dev.endlesssea.extensions.api.model.ResourceKind.SUBTITLE in request.needed
        val needTrailer = dev.endlesssea.extensions.api.model.ResourceKind.TRAILER in request.needed
        val needMeta = dev.endlesssea.extensions.api.model.ResourceKind.METADATA in request.needed

        val gate = Semaphore(EXPAND_CONCURRENCY)
        val partialResults = coroutineScope {
            candidates.map { (ownerName, ext) ->
                async {
                    gate.withPermit {
                        withTimeoutOrNull(perExtensionTimeoutMs) {
                            try {
                                val res = ext.resolveMissingResources(request)
                                if (res != null) ownerName to res else null
                            } catch (c: CancellationException) {
                                throw c
                            } catch (_: Throwable) {
                                // Covers LinkageError / AbstractMethodError on older.esx plugins
                                null
                            }
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        for ((ownerName, res) in partialResults) {
            if (needStream && res.links.isNotEmpty()) {
                mergedLinks += res.links.map { link ->
                    if (link.server.isBlank()) link.derive(server = ownerName) else link
                }
            }
            if (needSub && res.subtitles.isNotEmpty()) mergedSubs += res.subtitles
            if (needTrailer && trailerUrl.isNullOrBlank() && !res.trailerUrl.isNullOrBlank()) trailerUrl = res.trailerUrl
            if (needMeta) {
                if (posterUrl.isNullOrBlank() && !res.posterUrl.isNullOrBlank()) posterUrl = res.posterUrl
                if (bannerUrl.isNullOrBlank() && !res.bannerUrl.isNullOrBlank()) bannerUrl = res.bannerUrl
                if (synopsis.isNullOrBlank() && !res.synopsis.isNullOrBlank()) synopsis = res.synopsis
                mergedGenres += res.genres
            }
        }

        // Bornes + hygiène : une extension compilée peut rendre n'importe
        // quoi ; seuls http(s)/magnet passent, en nombre borné.
        val cleanLinks = mergedLinks
            .filter { EngineGuards.isHttpUrl(it.url) || it.url.startsWith("magnet:", true) }
            .distinctBy { EngineGuards.linkDedupKey(it) }
            .take(MAX_MISSING_LINKS)
        val cleanSubs = mergedSubs
            .filter { EngineGuards.isHttpUrl(it.url) }
            .distinctBy { it.url }
            .take(MAX_MISSING_SUBTITLES)
        if (cleanLinks.isEmpty() && cleanSubs.isEmpty() && trailerUrl == null &&
            posterUrl == null && bannerUrl == null && synopsis == null && mergedGenres.isEmpty()
        ) {
            null
        } else {
            MissingResourceResult(
                links = cleanLinks,
                subtitles = cleanSubs,
                trailerUrl = trailerUrl?.takeIf { EngineGuards.isHttpUrl(it) },
                posterUrl = posterUrl?.takeIf { EngineGuards.isHttpUrl(it) },
                bannerUrl = bannerUrl?.takeIf { EngineGuards.isHttpUrl(it) },
                synopsis = synopsis?.take(4000),
                genres = mergedGenres.map { it.take(60) }.take(24),
            )
        }
    }

    private suspend fun expandSingleEmbed(link: VideoLink, timeoutMs: Long, allowNsfw: Boolean): List<VideoLink> {
        val referer = link.headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
        // §P2-auto-embed (plantage) : certaines extensions renvoient leur
        // propre page comme « lecteur ». Ces liens « résolus » pointent l'hôte
        // du site lui-même (pas un flux) : l'app les afficherait comme une
        // source, et la étape suivante les re-résoudrait en boucle. On écarte
        // les liens résolus dont l'hôte == l'hôte du lien (auto-référence).
        val linkHost = hostOf(link.url)
        val resolved = runCatching {
            withTimeoutOrNull(timeoutMs) {
                resolveEmbed(link.url, referer = referer, allowNsfw = allowNsfw)
            }
        }.getOrNull().orEmpty()
        // §P2-auto-embed : parmi les liens résolus, écarte ceux qui renvoient
        // à l'hôte du site lui-même (l'extension a renvoyé sa propre page comme
        // lecteur). Sans cela, l'app affiche une « source » qui n'est pas un
        // flux et l'étape suivante la re-résout en boucle.
        return resolved.filterNot { it.url.isNotBlank() && hostOf(it.url) == linkHost }
            .map { item ->
                item.derive(
                    subtitles = (item.subtitles + link.subtitles).distinctBy { it.url },
                    headers = link.headers + item.headers,
                    audioLang = if (item.audioLang == dev.endlesssea.extensions.api.model.AudioLang.OTHER) {
                        link.audioLang
                    } else item.audioLang,
                )
            }
    }

    private data class CandidateExtractor(
        val ownerName: String,
        val extractor: ExtractorApi,
        val isNsfw: Boolean,
        val isFallback: Boolean,
        val specificity: Int,
    )

    private suspend fun collectMatchingExtractors(
        url: String,
        allowNsfw: Boolean,
    ): List<Pair<String, ExtractorApi>> {
        val all = runCatching { extensionsProvider() }.getOrDefault(emptyList())
        val fromExtensions = all.mapNotNull { (name, ext) ->
            val nsfw = isExtNsfw(ext)
            if (!allowNsfw && nsfw) return@mapNotNull null
            val extractors = try {
                ext.extractors()
            } catch (_: Throwable) {
                emptyList()
            }
            extractors.mapNotNull { extractor ->
                val specificity = try {
                    extractor.matchSpecificity(url)
                } catch (_: Throwable) {
                    0
                }
                if (specificity > 0) {
                    CandidateExtractor(name, extractor, nsfw, isFallback = false, specificity)
                } else {
                    null
                }
            }
        }.flatten()

        val fromFallbacks = activeFallbacks().mapNotNull { (ownerName, extractor) ->
            val specificity = try {
                extractor.matchSpecificity(url)
            } catch (_: Throwable) {
                0
            }
            if (specificity > 0) {
                CandidateExtractor(ownerName, extractor, isNsfw = false, isFallback = true, specificity)
            } else {
                null
            }
        }

        // §chantier-E : spécificité d'hôte d'abord (exact > sous-domaine >
        // générique "*"), puis non-NSFW avant NSFW, extension avant intégré,
        // priorité déclarée en dernier départage. Avant, le pack générique
        // NSFW passait devant les extracteurs intégrés nommés.
        return (fromExtensions + fromFallbacks).sortedWith(
            compareByDescending<CandidateExtractor> { it.specificity }
                .thenBy { it.isNsfw }
                .thenBy { it.isFallback }
                .thenByDescending { candidate ->
                    try {
                        candidate.extractor.priority.coerceIn(-1000, 1000)
                    } catch (_: Throwable) {
                        0
                    }
                },
        ).map { it.ownerName to it.extractor }
    }

    private companion object {
        const val MAX_CACHE_ENTRIES = 128
        const val CACHE_TTL_MS = 5 * 60 * 1_000L
        const val EXPAND_CONCURRENCY = 8
        const val PER_EXTRACTOR_TIMEOUT_MS = 8_000L

        /**
         * Le renifleur charge une page complète dans un WebView : il lui faut
         * davantage que les 8 s d'un extracteur nommé, mais on borne l'attente
         * pour ne jamais bloquer la lecture indéfiniment.
         */
        const val LAST_RESORT_TIMEOUT_MS = 20_000L

        /** §saut-js : plafonds de la chaine de redirections entre pages d'embed. */
        const val MAX_JS_HOPS = 3
        const val JS_HOP_TIMEOUT_MS = 8_000L
        const val MAX_JS_HOP_PAGE_CHARS = 2_000
        val JS_REDIRECT_REGEX = Regex("""window\.location\.href\s*=\s*['"](https?://[^'"]+)['"]""")
        const val MAX_EXTRACTORS_TRIED = 6
        const val MAX_LAST_RESORT_HOSTS = 128
        const val MAX_MISSING_LINKS = 64
        const val MAX_MISSING_SUBTITLES = 64
        const val DEFAULT_EXPAND_TIMEOUT_MS = 15_000L
        const val DEFAULT_MISSING_TIMEOUT_MS = 8_000L
    }
}
