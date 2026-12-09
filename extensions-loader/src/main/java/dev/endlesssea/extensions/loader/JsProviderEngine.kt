package dev.endlesssea.extensions.loader

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.manifest.ExtensionManifest
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.ExtensionInfo
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.HomeCategory
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaStatus
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.Season
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.api.permission.ExtensionPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Moteur d'exécution JavaScript (QuickJS) pour les extensions `.js`.
 *
 * - Instance [QuickJs] conservée entre les appels (protégée par [Mutex]) pour éviter
 *   de réévaluer le script à chaque requête et préserver l'état JS en mémoire.
 * - Toutes les fonctions (`categories`, `getMainPage`, `search`, `load`, `loadLinks`)
 *   supportent aussi bien les fonctions synchrones que `async` / `await`.
 * - Pont réseau complet (`http.get`, `http.post`, `http.request`) via [ExtensionHttpClient]
 *   (HTTP, HTTPS, en-têtes personnalisés et redirections).
 */
class JsProviderEngine(
    private val scriptSource: String,
    private val manifest: ExtensionManifest,
    private val http: ExtensionHttpClient,
    private val settings: Map<String, String> = emptyMap(),
) : EsExtension, AutoCloseable {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private var quickJs: QuickJs? = null

    override val info: ExtensionInfo = ExtensionInfo(
        id = manifest.id,
        name = manifest.name,
        version = manifest.version,
        apiVersion = manifest.apiVersion,
        languages = manifest.languages,
        types = manifest.types.mapNotNull { raw ->
            runCatching { MediaType.valueOf(raw.uppercase()) }.getOrNull()
        }.toSet().ifEmpty { setOf(MediaType.ANIME) },
        permissions = manifest.permissions.mapNotNull { raw ->
            runCatching { ExtensionPermission.valueOf(raw.uppercase()) }.getOrNull()
        }.toSet(),
        nsfw = manifest.nsfw,
        iconUrl = manifest.iconUrl,
    )

    override suspend fun categories(): List<HomeCategory> {
        val raw = evalAsyncJson("typeof categories === 'function' ? await categories() : []", "[]")
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val key = obj["key"]?.jsonPrimitive?.contentOrNull
                ?: obj["id"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: key
            HomeCategory(key = key, title = title)
        }
    }

    override suspend fun getMainPage(request: MainPageRequest): PagedResult<SearchItem> {
        val cat = jsonQuote(request.category)
        val raw = evalAsyncJson("typeof getMainPage === 'function' ? await getMainPage(${request.page}, $cat) : {}", "{}")
        return parsePagedSearch(raw, request.page)
    }

    override suspend fun search(query: String, page: Int, filters: FilterSet): PagedResult<SearchItem> {
        val q = jsonQuote(query)
        val raw = evalAsyncJson("typeof search === 'function' ? await search($q, $page) : {}", "{}")
        return parsePagedSearch(raw, page)
    }

    override suspend fun load(url: String): MediaDetails {
        val u = jsonQuote(url)
        val raw = evalAsyncJson("typeof load === 'function' ? await load($u) : {}", "{}")
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val episodes = obj["episodes"]?.jsonArray?.mapIndexedNotNull { idx, epEl ->
            val e = runCatching { epEl.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val payload = e["data"]?.jsonPrimitive?.contentOrNull
                ?: e["url"]?.jsonPrimitive?.contentOrNull
                ?: return@mapIndexedNotNull null
            Episode(
                id = e["id"]?.jsonPrimitive?.contentOrNull ?: payload,
                number = e["number"]?.jsonPrimitive?.floatOrNull ?: (idx + 1).toFloat(),
                season = e["season"]?.jsonPrimitive?.intOrNull,
                title = e["title"]?.jsonPrimitive?.contentOrNull,
                thumbnailUrl = e["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
                data = payload,
            )
        }.orEmpty()
        // L'API expose les épisodes par saison : on regroupe sur le champ `season`
        // (absent = saison 1) pour que la fiche affiche un sélecteur cohérent.
        val seasons = episodes
            .groupBy { it.season ?: 1 }
            .toSortedMap()
            .map { (number, eps) -> Season(number = number, episodes = eps.sortedBy { it.number }) }
        val detailsUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: url
        return MediaDetails(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: detailsUrl,
            url = detailsUrl,
            title = obj["title"]?.jsonPrimitive?.contentOrNull ?: manifest.name,
            posterUrl = obj["posterUrl"]?.jsonPrimitive?.contentOrNull,
            bannerUrl = obj["bannerUrl"]?.jsonPrimitive?.contentOrNull,
            synopsis = obj["synopsis"]?.jsonPrimitive?.contentOrNull,
            genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            status = obj["status"]?.jsonPrimitive?.contentOrNull?.let { s ->
                runCatching { MediaStatus.valueOf(s.uppercase()) }.getOrNull()
            } ?: MediaStatus.UNKNOWN,
            type = obj["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
            } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            year = obj["year"]?.jsonPrimitive?.intOrNull,
            episodeCount = episodes.size.takeIf { it > 0 },
            seasons = seasons,
        )
    }

    override suspend fun loadLinks(data: LinkRequest): List<VideoLink> {
        val payload = JsonObject(
            mapOf(
                "episodeId" to JsonPrimitive(data.episode.id),
                "data" to JsonPrimitive(data.episode.data),
                "number" to JsonPrimitive(data.episode.number),
                "season" to JsonPrimitive(data.episode.season ?: 1),
                "mediaId" to JsonPrimitive(data.mediaId),
            ),
        ).toString()
        val raw = evalAsyncJson("typeof loadLinks === 'function' ? await loadLinks(${jsonQuote(payload)}) : []", "[]")
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val linkUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val headers = obj["headers"]?.let { h ->
                runCatching {
                    h.jsonObject.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() }
                }.getOrDefault(emptyMap())
            }.orEmpty()
            val subs = obj["subtitles"]?.let { s ->
                runCatching {
                    s.jsonArray.mapNotNull { subEl ->
                        val so = subEl.jsonObject
                        val sUrl = so["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        SubtitleTrack(
                            url = sUrl,
                            lang = so["lang"]?.jsonPrimitive?.contentOrNull ?: "und",
                            label = so["label"]?.jsonPrimitive?.contentOrNull ?: "Sous-titres",
                            format = so["format"]?.jsonPrimitive?.contentOrNull?.let { f ->
                                runCatching { SubtitleFormat.valueOf(f.uppercase()) }.getOrNull()
                            } ?: SubtitleFormat.VTT,
                        )
                    }
                }.getOrDefault(emptyList())
            }.orEmpty()
            VideoLink(
                url = linkUrl,
                server = obj["server"]?.jsonPrimitive?.contentOrNull ?: manifest.name,
                quality = obj["quality"]?.jsonPrimitive?.contentOrNull?.let { q ->
                    runCatching { Quality.valueOf(q.uppercase()) }.getOrNull()
                } ?: Quality.UNKNOWN,
                audioLang = obj["audioLang"]?.jsonPrimitive?.contentOrNull?.let { a ->
                    runCatching { AudioLang.valueOf(a.uppercase()) }.getOrNull()
                } ?: AudioLang.OTHER,
                streamType = obj["streamType"]?.jsonPrimitive?.contentOrNull?.let { st ->
                    runCatching { StreamType.valueOf(st.uppercase()) }.getOrNull()
                } ?: inferStreamType(linkUrl),
                headers = headers,
                subtitles = subs,
            )
        }
    }

    private fun parsePagedSearch(raw: String, page: Int): PagedResult<SearchItem> {
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return PagedResult(emptyList(), page, hasNextPage = false)
        val items = obj["items"]?.jsonArray?.mapNotNull { el ->
            val o = el.jsonObject
            val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            SearchItem(
                id = o["id"]?.jsonPrimitive?.contentOrNull ?: url,
                url = url,
                title = title,
                year = o["year"]?.jsonPrimitive?.intOrNull,
                posterUrl = o["posterUrl"]?.jsonPrimitive?.contentOrNull,
                type = o["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                    runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
                } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            )
        }.orEmpty()
        val hasNext = obj["hasNextPage"]?.jsonPrimitive?.booleanOrNull ?: false
        return PagedResult(items = items, page = page, hasNextPage = hasNext)
    }

    private suspend fun ensureEngine(): QuickJs {
        quickJs?.let { return it }
        val qjs = QuickJs.create(Dispatchers.IO)
        qjs.define("console") {
            // Le journal de diagnostic ne conserve que les anomalies : `log` est
            // accepte cote script mais volontairement sans effet.
            function<Unit>("log") { }
            function<Unit>("error") { args ->
                EsLog.e("JsExt", manifest.id, "erreur de script", args.joinToString(" "))
            }
        }
        qjs.define("http") {
            asyncFunction("get") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(1)?.toString())
                http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.GET, headers = hdrs)).body
            }
            asyncFunction("post") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val body = args.getOrNull(1)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(2)?.toString())
                http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.POST, headers = hdrs, body = body?.toByteArray())).body
            }
            asyncFunction("request") { args ->
                val method = runCatching {
                    EsRequest.Method.valueOf(args.getOrNull(0)?.toString()?.uppercase().orEmpty())
                }.getOrDefault(EsRequest.Method.GET)
                val reqUrl = args.getOrNull(1)?.toString().orEmpty()
                val body = args.getOrNull(2)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(3)?.toString())
                http.execute(EsRequest(url = reqUrl, method = method, headers = hdrs, body = body?.toByteArray())).body
            }
        }
        val settingsJson = JsonObject(settings.mapValues { JsonPrimitive(it.value) }).toString()
        qjs.evaluate<Any?>("globalThis.__settings = $settingsJson;\n" + scriptSource)
        quickJs = qjs
        return qjs
    }

    private suspend fun evalAsyncJson(awaitExpr: String, fallbackJson: String): String = withTimeout(30_000L) {
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val qjs = ensureEngine()
                val wrapped = "(async () => { const __r = ($awaitExpr); return JSON.stringify(__r ?? $fallbackJson); })()"
                qjs.evaluate<String?>(wrapped) ?: fallbackJson
            }
        }
    }

    override fun close() {
        quickJs?.close()
        quickJs = null
    }

    private fun parseHeadersJson(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.parseToJsonElement(raw).jsonObject.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() }
        }.getOrDefault(emptyMap())
    }

    private fun inferStreamType(url: String): StreamType = when {
        url.contains(".m3u8", ignoreCase = true) -> StreamType.HLS
        url.contains(".mpd", ignoreCase = true) -> StreamType.DASH
        url.startsWith("magnet:", ignoreCase = true) -> StreamType.TORRENT
        else -> StreamType.DIRECT_FILE
    }

    private fun jsonQuote(value: String): String = JsonPrimitive(value).toString()

    companion object {
        private val manifestLineRegex = Regex("""^\s*//\s*@manifest\s+(\{.+\})\s*$""", RegexOption.MULTILINE)
        private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseManifest(jsSource: String): ExtensionManifest? {
            val match = manifestLineRegex.find(jsSource) ?: return null
            return runCatching { lenient.decodeFromString<ExtensionManifest>(match.groupValues[1]) }.getOrNull()
        }
    }
}
