package dev.endlesssea.extensions.loader

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.manifest.ExtensionManifest
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.CharacterCredit
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.ExtensionInfo
import dev.endlesssea.extensions.api.model.ExtensionSetting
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
import dev.endlesssea.extensions.api.model.ServerRef
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.api.permission.ExtensionPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.nodes.Element
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Moteur JavaScript complet (QuickJS) pour les extensions `.js`.
 *
 * Expose aux scripts :
 *  - `http.get(url, headersJson?)`, `http.post(url, body?, headersJson?)`, `http.request(...)`,
 *    `http.getFull(...)`, `http.postFull(...)`, `http.cookies(host)`
 *  - `html.select(doc, css, baseUrl?)`, `html.selectFirst(...)`, `html.text(...)`, `html.attr(...)`, `html.absUrl(base, rel)`
 *  - `extractors.resolve(url, referer?)` et `extractors.hosts()` (pont natif vers les extracteurs partagés)
 *  - Boîte à outils : `dom(htmlText, baseUrl?)`, `atob`, `btoa`, `encodeUrl`, `decodeUrl`,
 *    `crypto.md5`, `crypto.sha256`, `crypto.hmacSha256`, `crypto.aesCbcDecrypt`, `crypto.aesGcmDecrypt`
 *  - Entrée complète : `categories`, `getMainPage`, `search(query, page, filters)`, `load`,
 *    `loadLinks`, `settings()`, et `extractors()` + `resolveExtractor(name, url, referer)`.
 */
class JsProviderEngine(
    private val scriptSource: String,
    private val manifest: ExtensionManifest,
    private val http: ExtensionHttpClient,
    private val settings: Map<String, String> = emptyMap(),
    private val sharedExtractorResolver: (suspend (url: String, referer: String?) -> List<VideoLink>)? = null,
    private val sharedExtractorHosts: (suspend () -> List<String>)? = null,
) : EsExtension, AutoCloseable {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private var quickJs: QuickJs? = null
    private val htmlCache = ParsedHtmlCache()
    private val cryptoBridge = JsCryptoBridge(manifest.id)

    override val info: ExtensionInfo = ExtensionInfo(
        id = manifest.id,
        name = manifest.name,
        version = manifest.version,
        apiVersion = manifest.apiVersion,
        languages = manifest.languages,
        // Un `types` vide est une declaration deliberee : le paquet n'a pas de
        // catalogue (pack d'extracteurs). On la respecte, sinon il s'affiche
        // comme une source vide dans Explorer et la recherche. En revanche, un
        // `types` renseigne mais illisible reste rattrape par un repli.
        types = if (manifest.types.isEmpty()) {
            emptySet()
        } else {
            manifest.types.mapNotNull { raw ->
                runCatching { MediaType.valueOf(raw.uppercase()) }.getOrNull()
            }.toSet().ifEmpty { setOf(MediaType.ANIME) }
        },
        permissions = manifest.permissions.mapNotNull { raw ->
            runCatching { ExtensionPermission.valueOf(raw.uppercase()) }.getOrNull()
        }.toSet(),
        nsfw = manifest.nsfw,
        iconUrl = manifest.iconUrl,
        sourceUrl = manifest.sourceUrl,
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
        val raw = evalAsyncJson(
            awaitExpr = "await getMainPage(${request.page}, $cat)",
            fallbackJson = "{}",
            requiredFunction = "getMainPage",
        )
        return parsePagedSearch(raw, request.page)
    }

    override suspend fun search(query: String, page: Int, filters: FilterSet): PagedResult<SearchItem> {
        val q = jsonQuote(query)
        val filtersJson = JsonObject(
            buildMap {
                put("query", JsonPrimitive(query))
                if (filters.types.isNotEmpty()) put("types", JsonArray(filters.types.map { JsonPrimitive(it.name) }))
                if (filters.genres.isNotEmpty()) put("genres", JsonArray(filters.genres.map(::JsonPrimitive)))
                filters.years?.let {
                    put("yearFrom", JsonPrimitive(it.first))
                    put("yearTo", JsonPrimitive(it.last))
                }
                if (filters.languages.isNotEmpty()) put("languages", JsonArray(filters.languages.map(::JsonPrimitive)))
                filters.status?.let { put("status", JsonPrimitive(it.name)) }
            },
        ).toString()
        val raw = evalAsyncJson(
            awaitExpr = "await search($q, $page, $filtersJson)",
            fallbackJson = "{}",
            requiredFunction = "search",
        )
        return parsePagedSearch(raw, page)
    }

    /**
     * Page suivante d'episodes, quand le script expose `loadEpisodes`.
     *
     * Le script peut rendre soit un tableau d'episodes, soit un objet
     * { episodes: [...], hasNextPage: bool }. Sans la fonction, on rend une
     * page vide : l'application comprend qu'il n'y a rien de plus a charger.
     */
    override suspend fun loadEpisodes(url: String, page: Int): PagedResult<Episode> {
        // Fonction facultative : les extensions qui ne paginent pas leurs
        // episodes ne la declarent pas, et on ne doit pas lever d'erreur.
        val raw = evalAsyncJson(
            awaitExpr = "typeof loadEpisodes === 'function' ? await loadEpisodes(${jsonQuote(url)}, $page) : null",
            fallbackJson = "{}",
        )
        val el = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: return PagedResult(emptyList(), page, hasNextPage = false)

        val (arr, more) = when (el) {
            is JsonArray -> el to null
            is JsonObject -> (el["episodes"] as? JsonArray) to el["hasNextPage"]?.jsonPrimitive?.booleanOrNull
            else -> null to null
        }
        val eps = arr?.let { parseEpisodesArray(it) }.orEmpty()
        // Sans indication explicite de la source, on considere qu'une page
        // pleine appelle une suite et qu'une page vide clot la liste.
        return PagedResult(eps, page, hasNextPage = more ?: eps.isNotEmpty())
    }

    override suspend fun load(url: String): MediaDetails {
        val u = jsonQuote(url)
        val raw = evalAsyncJson(
            awaitExpr = "await load($u)",
            fallbackJson = "{}",
            requiredFunction = "load",
        )
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        val explicitSeasons = obj["seasons"]?.let { sEl ->
            runCatching {
                sEl.jsonArray.mapIndexedNotNull { idx, seasonObjEl ->
                    val so = seasonObjEl.jsonObject
                    val num = so["number"]?.jsonPrimitive?.intOrNull ?: (idx + 1)
                    val sName = so["name"]?.jsonPrimitive?.contentOrNull
                    val eps = so["episodes"]?.jsonArray?.let { parseEpisodesArray(it) }.orEmpty()
                    Season(number = num, name = sName, episodes = eps.sortedBy { it.number })
                }
            }.getOrNull()
        }.orEmpty()
        val flatEpisodes = obj["episodes"]?.jsonArray?.let { parseEpisodesArray(it) }.orEmpty()
        val seasons = if (explicitSeasons.isNotEmpty()) {
            explicitSeasons
        } else {
            flatEpisodes
                .groupBy { it.season ?: 1 }
                .toSortedMap()
                .map { (number, eps) -> Season(number = number, episodes = eps.sortedBy { it.number }) }
        }
        val totalEpisodes = seasons.sumOf { it.episodes.size }
        val servers = obj["servers"]?.let { sEl ->
            runCatching {
                sEl.jsonArray.mapNotNull { srvEl ->
                    val so = srvEl.jsonObject
                    val sId = so["id"]?.jsonPrimitive?.contentOrNull ?: so["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val sName = so["name"]?.jsonPrimitive?.contentOrNull ?: sId
                    ServerRef(id = sId, name = sName)
                }
            }.getOrNull()
        }.orEmpty()
        val detailsUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: url
        val result = MediaDetails(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: detailsUrl,
            url = detailsUrl,
            title = HtmlEntities.decode(obj["title"]?.jsonPrimitive?.contentOrNull) ?: manifest.name,
            posterUrl = obj["posterUrl"]?.jsonPrimitive?.contentOrNull,
            bannerUrl = obj["bannerUrl"]?.jsonPrimitive?.contentOrNull,
            synopsis = HtmlEntities.decode(obj["synopsis"]?.jsonPrimitive?.contentOrNull),
            genres = obj["genres"]?.jsonArray?.mapNotNull { HtmlEntities.decode(it.jsonPrimitive.contentOrNull) }.orEmpty(),
            status = obj["status"]?.jsonPrimitive?.contentOrNull?.let { s ->
                runCatching { MediaStatus.valueOf(s.uppercase()) }.getOrNull()
            } ?: MediaStatus.UNKNOWN,
            type = obj["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
            } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            year = obj["year"]?.jsonPrimitive?.intOrNull,
            episodeCount = obj["episodeCount"]?.jsonPrimitive?.intOrNull ?: totalEpisodes.takeIf { it > 0 },
            seasons = seasons,
            servers = servers,
        )
        result.rating = obj["rating"]?.jsonPrimitive?.doubleOrNull
        result.ratingCount = obj["ratingCount"]?.jsonPrimitive?.intOrNull
        result.trailerUrl = obj["trailerUrl"]?.jsonPrimitive?.contentOrNull
        obj["characters"]?.let { cEl ->
            runCatching {
                result.characters = cEl.jsonArray.mapNotNull { chEl ->
                    val co = chEl.jsonObject
                    val name = co["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    CharacterCredit(
                        name = name,
                        role = co["role"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        imageUrl = co["imageUrl"]?.jsonPrimitive?.contentOrNull,
                        voiceActor = co["voiceActor"]?.jsonPrimitive?.contentOrNull,
                        voiceActorLang = co["voiceActorLang"]?.jsonPrimitive?.contentOrNull,
                    )
                }
            }
        }
        return result
    }

    override suspend fun loadLinks(data: LinkRequest): List<VideoLink> {
        val payload = JsonObject(
            mapOf(
                "episodeId" to JsonPrimitive(data.episode.id),
                "data" to JsonPrimitive(data.episode.data),
                "number" to JsonPrimitive(data.episode.number),
                "season" to JsonPrimitive(data.episode.season ?: 1),
                "mediaId" to JsonPrimitive(data.mediaId),
                "preferredServer" to JsonPrimitive(data.preferredServer?.id.orEmpty()),
            ),
        ).toString()
        val raw = evalAsyncJson(
            awaitExpr = "await loadLinks(${jsonQuote(payload)})",
            fallbackJson = "[]",
            requiredFunction = "loadLinks",
        )
        return parseVideoLinks(raw)
    }

    override suspend fun settings(): List<ExtensionSetting> {
        val raw = evalAsyncJson("typeof settings === 'function' ? await settings() : []", "[]")
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: key
            val type = obj["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                runCatching { ExtensionSetting.Type.valueOf(t.uppercase()) }.getOrNull()
            } ?: ExtensionSetting.Type.TEXT
            ExtensionSetting(
                key = key,
                title = title,
                summary = obj["summary"]?.jsonPrimitive?.contentOrNull,
                type = type,
                defaultValue = obj["defaultValue"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            ).apply {
                options = obj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            }
        }
    }

    override fun extractors(): List<ExtractorApi> {
        // Extraction déclarative synchrone via le bloc optionnel `// @extractors [...]` ou inspecté lors du chargement
        val descriptors = parseExtractorDescriptors(scriptSource)
        if (descriptors.isEmpty()) return emptyList()
        return descriptors.map { desc ->
            object : ExtractorApi() {
                override val name: String = desc.name
                override val mainUrl: String = desc.mainUrl
                override val hosts: List<String> = desc.hosts
                override val priority: Int = desc.priority
                override val requiresReferer: Boolean = desc.requiresReferer

                override suspend fun getUrl(
                    url: String,
                    referer: String?,
                    subtitleCallback: (SubtitleTrack) -> Unit,
                    callback: (VideoLink) -> Unit,
                ): List<VideoLink> {
                    val refArg = referer?.let(::jsonQuote) ?: "null"
                    val raw = evalAsyncJson(
                        "typeof resolveExtractor === 'function' ? await resolveExtractor(${jsonQuote(desc.name)}, ${jsonQuote(url)}, $refArg) : []",
                        "[]",
                    )
                    val links = parseVideoLinks(raw)
                    links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
                    links.forEach(callback)
                    return links
                }
            }
        }
    }

    private fun parseEpisodesArray(arr: JsonArray): List<Episode> =
        arr.mapIndexedNotNull { idx, epEl ->
            val e = runCatching { epEl.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val payload = e["data"]?.jsonPrimitive?.contentOrNull
                ?: e["url"]?.jsonPrimitive?.contentOrNull
                ?: return@mapIndexedNotNull null
            Episode(
                id = e["id"]?.jsonPrimitive?.contentOrNull ?: payload,
                number = e["number"]?.jsonPrimitive?.floatOrNull ?: (idx + 1).toFloat(),
                season = e["season"]?.jsonPrimitive?.intOrNull,
                title = HtmlEntities.decode(e["title"]?.jsonPrimitive?.contentOrNull),
                thumbnailUrl = e["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
                durationMs = e["durationMs"]?.jsonPrimitive?.longOrNull,
                data = payload,
            )
        }

    private fun parseVideoLinks(raw: String): List<VideoLink> {
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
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
                    Quality.fromLabel(q)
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
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.let(HtmlEntities::decodeRequired)
                ?: return@mapNotNull null
            SearchItem(
                id = o["id"]?.jsonPrimitive?.contentOrNull ?: url,
                url = url,
                title = title,
                year = o["year"]?.jsonPrimitive?.intOrNull,
                posterUrl = o["posterUrl"]?.jsonPrimitive?.contentOrNull,
                type = o["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                    runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
                } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            ).also { item ->
                item.rating = o["rating"]?.jsonPrimitive?.doubleOrNull
                item.audioLangs = o["audioLangs"]?.jsonArray?.mapNotNull { el ->
                    el.jsonPrimitive.contentOrNull?.let { code ->
                        runCatching { AudioLang.valueOf(code.uppercase()) }.getOrNull()
                    }
                }.orEmpty()
            }
        }.orEmpty()
        val hasNext = obj["hasNextPage"]?.jsonPrimitive?.booleanOrNull ?: false
        return PagedResult(items = items, page = page, hasNextPage = hasNext)
    }

    private suspend fun ensureEngine(): QuickJs {
        quickJs?.let { return it }
        val qjs = QuickJs.create(Dispatchers.IO)
        qjs.define("__runtime") {
            asyncFunction("sleep") { args ->
                val durationMs = args.getOrNull(0)?.toString()?.toLongOrNull()
                    ?.coerceIn(0L, MAX_JS_TIMER_DELAY_MS)
                    ?: 0L
                delay(durationMs)
                true
            }
            function<String>("parseUrl") { args ->
                encodeUrlParts(
                    input = args.getOrNull(0)?.toString().orEmpty(),
                    base = args.getOrNull(1)?.toString().orEmpty(),
                )
            }
            function<String>("utf8Encode") { args ->
                JsonArray(
                    args.getOrNull(0)?.toString().orEmpty().toByteArray(Charsets.UTF_8)
                        .map { JsonPrimitive(it.toInt() and 0xff) },
                ).toString()
            }
            function<String>("utf8Decode") { args ->
                val bytes = runCatching {
                    json.parseToJsonElement(args.getOrNull(0)?.toString().orEmpty())
                        .jsonArray
                        .map { (it.jsonPrimitive.intOrNull ?: 0).coerceIn(0, 255).toByte() }
                        .toByteArray()
                }.getOrDefault(byteArrayOf())
                bytes.toString(Charsets.UTF_8)
            }
        }
        qjs.define("console") {
            // Etait un corps vide : tout console.log d'une extension JS
            // disparaissait, ce qui rendait ces extensions indebuggables depuis
            // l'ecran Diagnostics. On route vers EsLog comme warn et error.
            function<Unit>("log") { args ->
                EsLog.e("JsExt", manifest.id, "journal de script", args.joinToString(" ").take(500), recoverable = true)
            }
            function<Unit>("warn") { args ->
                EsLog.e("JsExt", manifest.id, "avertissement de script", args.joinToString(" "), recoverable = true)
            }
            function<Unit>("error") { args ->
                EsLog.e("JsExt", manifest.id, "erreur de script", args.joinToString(" "), recoverable = true)
            }
        }
        qjs.define("http") {
            asyncFunction("get") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(1)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.GET, headers = hdrs))
                if (res.code == 403 || (res.code == 503 && res.body.contains("cloudflare", true))) {
                    throw SourceException.CaptchaRequired(res.finalUrl.ifBlank { reqUrl })
                }
                res.body
            }
            asyncFunction("head") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(1)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.HEAD, headers = hdrs))
                encodeResponseJson(res.code, res.finalUrl, res.headers, "")
            }
            asyncFunction("post") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val body = args.getOrNull(1)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(2)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.POST, headers = hdrs, body = body?.toByteArray()))
                if (res.code == 403 || (res.code == 503 && res.body.contains("cloudflare", true))) {
                    throw SourceException.CaptchaRequired(res.finalUrl.ifBlank { reqUrl })
                }
                res.body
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
            asyncFunction("getFull") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(1)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.GET, headers = hdrs))
                encodeResponseJson(res.code, res.finalUrl, res.headers, res.body)
            }
            asyncFunction("postFull") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val body = args.getOrNull(1)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(2)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.POST, headers = hdrs, body = body?.toByteArray()))
                encodeResponseJson(res.code, res.finalUrl, res.headers, res.body)
            }
            function<String>("cookies") { args ->
                val host = args.getOrNull(0)?.toString().orEmpty()
                JsonObject(http.dumpCookies(host).mapValues { JsonPrimitive(it.value) }).toString()
            }
            function<Boolean>("setCookies") { args ->
                val host = args.getOrNull(0)?.toString().orEmpty()
                val cookies = parseHeadersJson(args.getOrNull(1)?.toString())
                http.setCookies(host, cookies)
            }
            asyncFunction("getRendered") { args ->
                val url = args.getOrNull(0)?.toString().orEmpty()
                val headers = parseHeadersJson(args.getOrNull(1)?.toString())
                val waitMs = args.getOrNull(2)?.toString()?.toLongOrNull()
                    ?: ExtensionHttpClient.DEFAULT_RENDER_WAIT_MS
                val response = http.render(
                    EsRequest(url = url, method = EsRequest.Method.GET, headers = headers),
                    waitMs,
                )
                if (response.code == 403 || (response.code == 503 && response.body.contains("cloudflare", true))) {
                    throw SourceException.CaptchaRequired(response.finalUrl.ifBlank { url })
                }
                response.body
            }
            asyncFunction("getRenderedFull") { args ->
                val url = args.getOrNull(0)?.toString().orEmpty()
                val headers = parseHeadersJson(args.getOrNull(1)?.toString())
                val waitMs = args.getOrNull(2)?.toString()?.toLongOrNull()
                    ?: ExtensionHttpClient.DEFAULT_RENDER_WAIT_MS
                val response = http.render(
                    EsRequest(url = url, method = EsRequest.Method.GET, headers = headers),
                    waitMs,
                )
                encodeResponseJson(response.code, response.finalUrl, response.headers, response.body)
            }
        }
        qjs.define("html") {
            function<String>("parse") { args ->
                val rawHtml = args.getOrNull(0)?.toString().orEmpty()
                val base = args.getOrNull(1)?.toString().orEmpty()
                if (rawHtml.isBlank()) return@function ""
                htmlCache.registerHandle(rawHtml, base)
            }
            function<String>("selectDoc") { args ->
                val handle = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                if (handle.isBlank() || css.isBlank()) return@function "[]"
                val doc = htmlCache.getByHandle(handle) ?: return@function "[]"
                JsonArray(doc.select(css).map { elementToJson(it) }).toString()
            }
            function<String>("selectFirstDoc") { args ->
                val handle = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                if (handle.isBlank() || css.isBlank()) return@function "null"
                val doc = htmlCache.getByHandle(handle) ?: return@function "null"
                val el = doc.selectFirst(css) ?: return@function "null"
                elementToJson(el).toString()
            }
            function<String>("textDoc") { args ->
                val handle = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                if (handle.isBlank()) return@function ""
                val doc = htmlCache.getByHandle(handle) ?: return@function ""
                if (css.isBlank()) doc.text() else doc.selectFirst(css)?.text().orEmpty()
            }
            function<String>("attrDoc") { args ->
                val handle = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                val attrName = args.getOrNull(2)?.toString().orEmpty()
                if (handle.isBlank() || css.isBlank() || attrName.isBlank()) return@function ""
                val doc = htmlCache.getByHandle(handle) ?: return@function ""
                val el = doc.selectFirst(css) ?: return@function ""
                val hasBase = doc.baseUri().isNotBlank()
                if (hasBase && (attrName == "href" || attrName == "src")) {
                    el.absUrl(attrName).ifBlank { el.attr(attrName) }
                } else {
                    el.attr(attrName)
                }
            }
            function<String>("select") { args ->
                val rawHtml = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                val base = args.getOrNull(2)?.toString().orEmpty()
                if (rawHtml.isBlank() || css.isBlank()) return@function "[]"
                val doc = htmlCache.parse(rawHtml, base)
                val elements = doc.select(css)
                JsonArray(elements.map { el -> elementToJson(el) }).toString()
            }
            function<String>("selectFirst") { args ->
                val rawHtml = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                val base = args.getOrNull(2)?.toString().orEmpty()
                if (rawHtml.isBlank() || css.isBlank()) return@function "null"
                val doc = htmlCache.parse(rawHtml, base)
                val el = doc.selectFirst(css) ?: return@function "null"
                elementToJson(el).toString()
            }
            function<String>("text") { args ->
                val rawHtml = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                if (rawHtml.isBlank()) return@function ""
                val doc = htmlCache.parse(rawHtml)
                if (css.isBlank()) doc.text() else doc.selectFirst(css)?.text().orEmpty()
            }
            function<String>("attr") { args ->
                val rawHtml = args.getOrNull(0)?.toString().orEmpty()
                val css = args.getOrNull(1)?.toString().orEmpty()
                val attrName = args.getOrNull(2)?.toString().orEmpty()
                val base = args.getOrNull(3)?.toString().orEmpty()
                if (rawHtml.isBlank() || css.isBlank() || attrName.isBlank()) return@function ""
                val el = htmlCache.parse(rawHtml, base).selectFirst(css) ?: return@function ""
                if (base.isNotBlank() && (attrName == "href" || attrName == "src")) {
                    el.absUrl(attrName).ifBlank { el.attr(attrName) }
                } else {
                    el.attr(attrName)
                }
            }
            function<String>("absUrl") { args ->
                val base = args.getOrNull(0)?.toString().orEmpty()
                val rel = args.getOrNull(1)?.toString().orEmpty()
                resolveUrl(base, rel)
            }
        }
        qjs.define("crypto") {
            function<String>("btoa") { args ->
                cryptoBridge.encodeBase64(args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("atob") { args ->
                cryptoBridge.decodeBase64ToString(args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("b64UrlDecode") { args ->
                cryptoBridge.decodeBase64ToString(args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("urlEncode") { args ->
                runCatching { URLEncoder.encode(args.getOrNull(0)?.toString().orEmpty(), "UTF-8") }.getOrDefault("")
            }
            function<String>("urlDecode") { args ->
                runCatching { URLDecoder.decode(args.getOrNull(0)?.toString().orEmpty(), "UTF-8") }.getOrDefault("")
            }
            function<String>("md5") { args ->
                cryptoBridge.hashHex("MD5", args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("sha256") { args ->
                cryptoBridge.hashHex("SHA-256", args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("hmacSha256") { args ->
                val key = args.getOrNull(0)?.toString().orEmpty()
                val data = args.getOrNull(1)?.toString().orEmpty()
                cryptoBridge.hmacSha256(key, data)
            }
            function<String>("aesCbcDecrypt") { args ->
                val cipherB64 = args.getOrNull(0)?.toString().orEmpty()
                val keyStr = args.getOrNull(1)?.toString().orEmpty()
                val ivStr = args.getOrNull(2)?.toString().orEmpty()
                cryptoBridge.decryptAesCbc(cipherB64, keyStr, ivStr)
            }
            function<String>("b64UrlEncode") { args ->
                cryptoBridge.encodeBase64Url(args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("aesCbcEncrypt") { args ->
                val plain = args.getOrNull(0)?.toString().orEmpty()
                val keyStr = args.getOrNull(1)?.toString().orEmpty()
                val ivStr = args.getOrNull(2)?.toString().orEmpty()
                cryptoBridge.encryptAesCbc(plain, keyStr, ivStr)
            }
            function<String>("generateP256KeyPair") { _ -> cryptoBridge.generateP256KeyPair() }
            function<String>("ecdsaSignP256") { args ->
                cryptoBridge.ecdsaSignP256(
                    privateKey = args.getOrNull(0)?.toString().orEmpty(),
                    payload = args.getOrNull(1)?.toString().orEmpty(),
                    format = args.getOrNull(2)?.toString() ?: "raw",
                )
            }
            function<String>("publicKeyP256") { args ->
                cryptoBridge.ecdsaPublicKeyP256(args.getOrNull(0)?.toString().orEmpty())
            }
            function<String>("aesGcmDecrypt") { args ->
                val cipherB64 = args.getOrNull(0)?.toString().orEmpty()
                val keyStr = args.getOrNull(1)?.toString().orEmpty()
                val ivStr = args.getOrNull(2)?.toString().orEmpty()
                val tagBits = args.getOrNull(3)?.toString()?.toIntOrNull() ?: 128
                cryptoBridge.decryptAesGcm(cipherB64, keyStr, ivStr, tagBits)
            }
        }
        qjs.define("extractors") {
            asyncFunction("resolve") { args ->
                val targetUrl = args.getOrNull(0)?.toString().orEmpty()
                val referer = args.getOrNull(1)?.toString()?.takeIf { it.isNotBlank() }
                val resolver = sharedExtractorResolver ?: return@asyncFunction "[]"
                val links = runCatching { resolver(targetUrl, referer) }.onFailure { err ->
                    EsLog.e("JsEngine", manifest.id, "Échec resolve extracteur", "${targetUrl.take(80)}: ${err.javaClass.simpleName}", recoverable = true)
                }.getOrDefault(emptyList())
                encodeVideoLinksJson(links)
            }
            asyncFunction("hosts") { _ ->
                val hostsProvider = sharedExtractorHosts ?: return@asyncFunction "[]"
                val hosts = runCatching { hostsProvider() }.getOrDefault(emptyList())
                JsonArray(hosts.distinct().map(::JsonPrimitive)).toString()
            }
        }
        val settingsJson = JsonObject(settings.mapValues { JsonPrimitive(it.value) }).toString()
        qjs.evaluate<Any?>(
            """
            globalThis.__settings = $settingsJson;
            globalThis.setting = (k, defVal) => (globalThis.__settings && k in globalThis.__settings) ? globalThis.__settings[k] : defVal;
            globalThis.atob = (s) => crypto.atob(String(s ?? ""));
            globalThis.btoa = (s) => crypto.btoa(String(s ?? ""));
            globalThis.encodeUrl = (s) => crypto.urlEncode(String(s ?? ""));
            globalThis.decodeUrl = (s) => crypto.urlDecode(String(s ?? ""));

            // QuickJS Android ne fournit pas les API Web suivantes. Les exposer
            // ici évite à chaque créateur d'extension de maintenir son propre
            // analyseur d'URL, codec UTF-8 et ordonnanceur de délais.
            if (typeof globalThis.URLSearchParams === 'undefined') {
              globalThis.URLSearchParams = class URLSearchParams {
                constructor(init = '') {
                  this._pairs = [];
                  if (typeof init === 'string') {
                    const raw = init.charAt(0) === '?' ? init.slice(1) : init;
                    if (raw) raw.split('&').forEach((part) => {
                      const at = part.indexOf('=');
                      const k = at < 0 ? part : part.slice(0, at);
                      const v = at < 0 ? '' : part.slice(at + 1);
                      this.append(decodeURIComponent(k.replace(/\+/g, ' ')), decodeURIComponent(v.replace(/\+/g, ' ')));
                    });
                  } else if (Array.isArray(init)) {
                    init.forEach((pair) => this.append(pair[0], pair[1]));
                  } else if (init && typeof init === 'object') {
                    Object.keys(init).forEach((key) => this.append(key, init[key]));
                  }
                }
                append(k, v) { this._pairs.push([String(k), String(v)]); }
                set(k, v) { this.delete(k); this.append(k, v); }
                get(k) { const hit = this._pairs.find((p) => p[0] === String(k)); return hit ? hit[1] : null; }
                getAll(k) { return this._pairs.filter((p) => p[0] === String(k)).map((p) => p[1]); }
                has(k) { return this._pairs.some((p) => p[0] === String(k)); }
                delete(k) { const key = String(k); this._pairs = this._pairs.filter((p) => p[0] !== key); }
                forEach(fn, self) { this._pairs.forEach((p) => fn.call(self, p[1], p[0], this)); }
                entries() { return this._pairs[Symbol.iterator](); }
                keys() { return this._pairs.map((p) => p[0])[Symbol.iterator](); }
                values() { return this._pairs.map((p) => p[1])[Symbol.iterator](); }
                [Symbol.iterator]() { return this.entries(); }
                toString() {
                  return this._pairs.map((p) => encodeURIComponent(p[0]).replace(/%20/g, '+') + '=' + encodeURIComponent(p[1]).replace(/%20/g, '+')).join('&');
                }
              };
            }
            if (typeof globalThis.URL === 'undefined') {
              globalThis.URL = class URL {
                constructor(input, base = '') {
                  const p = JSON.parse(__runtime.parseUrl(String(input ?? ''), String(base ?? '')));
                  Object.assign(this, p);
                  this.searchParams = new URLSearchParams(this.search || '');
                }
                toString() { return this.href; }
                toJSON() { return this.href; }
              };
            }
            if (typeof globalThis.TextEncoder === 'undefined') {
              globalThis.TextEncoder = class TextEncoder {
                encode(value = '') { return new Uint8Array(JSON.parse(__runtime.utf8Encode(String(value)))); }
              };
            }
            if (typeof globalThis.TextDecoder === 'undefined') {
              globalThis.TextDecoder = class TextDecoder {
                decode(value = []) { return __runtime.utf8Decode(JSON.stringify(Array.from(value || []))); }
              };
            }
            if (typeof globalThis.queueMicrotask === 'undefined') {
              globalThis.queueMicrotask = (fn) => Promise.resolve().then(fn);
            }
            if (typeof globalThis.setTimeout === 'undefined') {
              globalThis.__esTimers = Object.create(null);
              globalThis.__esNextTimer = 1;
              globalThis.setTimeout = (fn, ms = 0, ...args) => {
                const id = globalThis.__esNextTimer++;
                globalThis.__esTimers[id] = true;
                Promise.resolve(__runtime.sleep(Number(ms) || 0)).then(() => {
                  if (!globalThis.__esTimers[id]) return;
                  delete globalThis.__esTimers[id];
                  if (typeof fn === 'function') fn(...args);
                });
                return id;
              };
              globalThis.clearTimeout = (id) => { delete globalThis.__esTimers[id]; };
              globalThis.setInterval = (fn, ms = 0, ...args) => {
                const id = globalThis.__esNextTimer++;
                globalThis.__esTimers[id] = true;
                const tick = () => Promise.resolve(__runtime.sleep(Number(ms) || 0)).then(() => {
                  if (!globalThis.__esTimers[id]) return;
                  if (typeof fn === 'function') fn(...args);
                  tick();
                });
                tick();
                return id;
              };
              globalThis.clearInterval = globalThis.clearTimeout;
            }
            globalThis.dom = (rawHtml, baseUrl = "") => {
              const handle = html.parse(String(rawHtml ?? ""), baseUrl);
              return {
                select: (css) => handle ? JSON.parse(html.selectDoc(handle, css)) : [],
                first: (css) => handle ? JSON.parse(html.selectFirstDoc(handle, css)) : null,
                text: (css = "") => handle ? html.textDoc(handle, css) : "",
                attr: (css, attrName) => handle ? html.attrDoc(handle, css, attrName) : "",
                absUrl: (rel) => html.absUrl(baseUrl, rel)
              };
            };
            """.trimIndent() + "\n" + scriptSource,
        )
        quickJs = qjs
        return qjs
    }

    private fun elementToJson(el: Element): JsonObject {
        val attrsMap = el.attributes().associate { it.key to JsonPrimitive(it.value) }
        val href = el.absUrl("href").ifBlank { el.attr("href") }
        val src = el.absUrl("src")
            .ifBlank { el.absUrl("data-src") }
            .ifBlank { el.absUrl("data-lazy-src") }
            .ifBlank { el.attr("src") }
            .ifBlank { el.attr("data-src") }
        return JsonObject(
            mapOf(
                "tag" to JsonPrimitive(el.tagName()),
                "text" to JsonPrimitive(el.text()),
                "ownText" to JsonPrimitive(el.ownText()),
                "html" to JsonPrimitive(el.outerHtml()),
                "innerHtml" to JsonPrimitive(el.html()),
                "href" to JsonPrimitive(href),
                "src" to JsonPrimitive(src),
                "attrs" to JsonObject(attrsMap),
            ),
        )
    }

    private fun encodeUrlParts(input: String, base: String): String = runCatching {
        val uri = if (base.isBlank()) URI(input) else URI(base).resolve(input)
        val scheme = uri.scheme.orEmpty()
        val hostName = uri.host.orEmpty()
        val port = uri.port.takeIf { it >= 0 }?.toString().orEmpty()
        val host = if (port.isBlank()) hostName else "$hostName:$port"
        val protocol = scheme.takeIf { it.isNotBlank() }?.plus(":").orEmpty()
        val origin = if (scheme.isNotBlank() && host.isNotBlank()) "$scheme://$host" else ""
        val userInfo = uri.rawUserInfo.orEmpty().split(':', limit = 2)
        JsonObject(
            mapOf(
                "href" to JsonPrimitive(uri.toString()),
                "protocol" to JsonPrimitive(protocol),
                "host" to JsonPrimitive(host),
                "hostname" to JsonPrimitive(hostName),
                "port" to JsonPrimitive(port),
                "pathname" to JsonPrimitive(uri.rawPath.orEmpty().ifBlank { "/" }),
                "search" to JsonPrimitive(uri.rawQuery?.let { "?$it" }.orEmpty()),
                "hash" to JsonPrimitive(uri.rawFragment?.let { "#$it" }.orEmpty()),
                "origin" to JsonPrimitive(origin),
                "username" to JsonPrimitive(userInfo.getOrNull(0).orEmpty()),
                "password" to JsonPrimitive(userInfo.getOrNull(1).orEmpty()),
            ),
        ).toString()
    }.getOrElse {
        JsonObject(
            mapOf(
                "href" to JsonPrimitive(input),
                "protocol" to JsonPrimitive(""),
                "host" to JsonPrimitive(""),
                "hostname" to JsonPrimitive(""),
                "port" to JsonPrimitive(""),
                "pathname" to JsonPrimitive(input),
                "search" to JsonPrimitive(""),
                "hash" to JsonPrimitive(""),
                "origin" to JsonPrimitive(""),
                "username" to JsonPrimitive(""),
                "password" to JsonPrimitive(""),
            ),
        ).toString()
    }

    private fun encodeResponseJson(code: Int, finalUrl: String, headers: Map<String, String>, body: String): String =
        JsonObject(
            mapOf(
                "code" to JsonPrimitive(code),
                "finalUrl" to JsonPrimitive(finalUrl),
                "headers" to JsonObject(headers.mapValues { JsonPrimitive(it.value) }),
                "body" to JsonPrimitive(body),
            ),
        ).toString()

    private fun resolveUrl(base: String, rel: String): String {
        if (rel.isBlank()) return ""
        if (rel.startsWith("http://", true) || rel.startsWith("https://", true)) return rel
        if (rel.startsWith("//")) return "https:$rel"
        if (base.isBlank()) return rel
        return runCatching { URI(base).resolve(rel).toString() }.getOrDefault(rel)
    }

    private fun encodeVideoLinksJson(links: List<VideoLink>): String =
        JsonArray(
            links.map { l ->
                JsonObject(
                    mapOf(
                        "url" to JsonPrimitive(l.url),
                        "server" to JsonPrimitive(l.server),
                        "quality" to JsonPrimitive(l.quality.label),
                        "audioLang" to JsonPrimitive(l.audioLang.name),
                        "streamType" to JsonPrimitive(l.streamType.name),
                        "headers" to JsonObject(l.headers.mapValues { JsonPrimitive(it.value) }),
                        "subtitles" to JsonArray(
                            l.subtitles.map { s ->
                                JsonObject(
                                    mapOf(
                                        "url" to JsonPrimitive(s.url),
                                        "lang" to JsonPrimitive(s.lang),
                                        "label" to JsonPrimitive(s.label),
                                        "format" to JsonPrimitive(s.format.name),
                                    ),
                                )
                            },
                        ),
                    ),
                )
            },
        ).toString()

    /**
     * Toute exception levee ici (erreur de script, pont HTTP en echec, delai
     * de 30 s depasse) remontait jusqu'au disjoncteur d'ExtensionRegistry, qui
     * masquait l'extension 120 s SANS RIEN JOURNALISER : l'utilisateur voyait
     * un catalogue vide et aucun message. On journalise la cause avant de
     * relancer, pour que l'ecran Diagnostics la montre.
     */
    private suspend fun evalAsyncJson(
        awaitExpr: String,
        fallbackJson: String,
        requiredFunction: String? = null,
    ): String = try {
        withTimeout(30_000L) {
            mutex.withLock {
                withContext(Dispatchers.IO) {
                    val qjs = ensureEngine()
                    val fnGuard = if (!requiredFunction.isNullOrBlank()) {
                        "if (typeof $requiredFunction !== 'function') throw new Error('__ES_MISSING_FN__:$requiredFunction');"
                    } else {
                        ""
                    }
                    qjs.evaluate<Any?>(
                        """
                        globalThis.__esOut = null; globalThis.__esErr = null;
                        (async () => {
                          try {
                            $fnGuard
                            const __r = ($awaitExpr);
                            globalThis.__esOut = JSON.stringify(__r ?? $fallbackJson);
                          } catch (e) {
                            globalThis.__esErr = String((e && e.message) || e);
                          }
                        })();
                        """.trimIndent(),
                    )
                    val scriptErr = qjs.evaluate<String?>(
                        "globalThis.__esErr === null ? '' : String(globalThis.__esErr)",
                    )
                    if (!scriptErr.isNullOrBlank()) {
                        val missingFn = MISSING_FN_MESSAGE.find(scriptErr)?.groupValues?.getOrNull(1)
                        if (missingFn != null) {
                            val msg = "Fonction globale '$missingFn()' manquante dans l'extension ${manifest.name}"
                            EsLog.e("JsExt", manifest.id, "Fonction globale manquante", msg, recoverable = true)
                            throw SourceException.ParseError(msg)
                        }
                        val challengeUrl = CAPTCHA_MESSAGE.find(scriptErr)?.groupValues?.getOrNull(1)
                        if (challengeUrl != null) {
                            throw SourceException.CaptchaRequired(challengeUrl)
                        }
                        error("erreur de script : ${scriptErr.take(300)}")
                    }
                    val out = qjs.evaluate<String?>(
                        "globalThis.__esOut === null ? '' : String(globalThis.__esOut)",
                    )
                    if (out.isNullOrBlank()) fallbackJson else out
                }
            }
        }
    } catch (t: Throwable) {
        EsLog.e(
            "JsExt",
            manifest.id,
            "echec d'execution du script",
            "${awaitExpr.take(60)} -> ${t.javaClass.simpleName}: ${t.message?.take(300).orEmpty()}",
            recoverable = true,
        )
        throw t
    }

    override fun close() {
        htmlCache.clear()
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

    private data class ExtractorDescriptor(
        val name: String,
        val mainUrl: String,
        val hosts: List<String>,
        val priority: Int,
        val requiresReferer: Boolean,
    )

    private fun parseExtractorDescriptors(jsSource: String): List<ExtractorDescriptor> {
        val m = extractorsLineRegex.find(jsSource) ?: return emptyList()
        val arr = runCatching { lenient.parseToJsonElement(m.groupValues[1]).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val mainUrl = o["mainUrl"]?.jsonPrimitive?.contentOrNull ?: o["host"]?.jsonPrimitive?.contentOrNull ?: ""
            val hosts = o["hosts"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.ifEmpty { listOfNotNull(mainUrl.takeIf { it.isNotBlank() }) }
                ?: listOfNotNull(mainUrl.takeIf { it.isNotBlank() })
            ExtractorDescriptor(
                name = name,
                mainUrl = mainUrl,
                hosts = hosts,
                priority = o["priority"]?.jsonPrimitive?.intOrNull ?: 0,
                requiresReferer = o["requiresReferer"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    companion object {
        private const val MAX_JS_TIMER_DELAY_MS = 60_000L
        private val manifestLineRegex = Regex("""^\s*//\s*@manifest\s+(\{.+\})\s*$""", RegexOption.MULTILINE)
        private val blockManifestRegex = Regex("""/\*\s*@manifest\s+""")
        private val declManifestRegex = Regex("""(?:^|\n)\s*(?:export\s+)?(?:const|let|var)\s+manifest\s*=\s*""")
        private val extractorsLineRegex = Regex("""^\s*//\s*@extractors\s+(\[.+\])\s*$""", RegexOption.MULTILINE)
        private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Message de SourceException.CaptchaRequired : « verification required: <url> ». */
        private val CAPTCHA_MESSAGE = Regex("""verification required:\s*(\S+)""")
        private val MISSING_FN_MESSAGE = Regex("""__ES_MISSING_FN__:([A-Za-z0-9_]+)""")

        private fun extractRawManifestJson(jsSource: String): String? {
            manifestLineRegex.find(jsSource)?.groupValues?.getOrNull(1)?.let { return it }
            blockManifestRegex.find(jsSource)?.let { m ->
                extractBalancedBraces(jsSource, m.range.last + 1)?.let { return it }
            }
            declManifestRegex.find(jsSource)?.let { m ->
                extractBalancedBraces(jsSource, m.range.last + 1)?.let { return it }
            }
            return null
        }

        private fun extractBalancedBraces(source: String, startOffset: Int): String? {
            var i = startOffset
            while (i < source.length && source[i].isWhitespace()) i++
            if (i >= source.length || source[i] != '{') return null
            var depth = 0
            var inString = false
            var stringQuote = '"'
            var escaped = false
            val begin = i
            while (i < source.length) {
                val c = source[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == stringQuote) {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"', '\'' -> {
                            inString = true
                            stringQuote = c
                        }
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) return source.substring(begin, i + 1)
                        }
                    }
                }
                i++
            }
            return null
        }

        private fun normalizeManifestJson(raw: String): String {
            val obj = org.json.JSONObject(raw)
            val version = obj.optInt("version", 0)
            if (!obj.has("versionName") || obj.isNull("versionName") || obj.optString("versionName").isBlank()) {
                obj.put("versionName", "${version.coerceAtLeast(1)}.0")
            }
            if (!obj.has("apiVersion") || obj.isNull("apiVersion")) {
                obj.put("apiVersion", dev.endlesssea.extensions.api.model.API_VERSION)
            }
            return obj.toString()
        }

        fun validateManifestError(jsSource: String): String? {
            val raw = extractRawManifestJson(jsSource)
                ?: return "Manifeste .js manquant : ajoutez // @manifest { \"id\": \"...\", \"name\": \"...\", \"version\": 1 } en tête du script."
            val parsed = runCatching {
                lenient.decodeFromString<ExtensionManifest>(normalizeManifestJson(raw))
            }.getOrElse { err ->
                return "Manifeste .js invalide : ${err.message?.take(160) ?: err.javaClass.simpleName}"
            }
            if (parsed.id.isBlank()) return "Manifeste .js invalide : champ 'id' vide."
            if (parsed.name.isBlank()) return "Manifeste .js invalide : champ 'name' vide."
            if (parsed.version <= 0) return "Manifeste .js invalide : champ 'version' doit être > 0."
            return null
        }

        fun parseManifest(jsSource: String): ExtensionManifest? {
            val raw = extractRawManifestJson(jsSource) ?: return null
            return runCatching {
                lenient.decodeFromString<ExtensionManifest>(normalizeManifestJson(raw))
            }.getOrNull()
        }
    }
}
