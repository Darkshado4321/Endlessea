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
import dev.endlesssea.extensions.api.model.RelatedMediaRef
import dev.endlesssea.extensions.api.model.Season
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.ServerRef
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
 *    `http.getFull(...)`, `http.postFull(...)`, `http.websocketOnce(...)`, `http.cookies(host)`
 *  - `html.select(doc, css, baseUrl?)`, `html.selectFirst(...)`, `html.text(...)`, `html.attr(...)`, `html.absUrl(base, rel)`
 *  - `extractors.resolve(url, referer?)` et `extractors.hosts` (pont natif vers les extracteurs partagés)
 *  - Boîte à outils : `dom(htmlText, baseUrl?)`, `atob`, `btoa`, `encodeUrl`, `decodeUrl`,
 *    `crypto.md5`, `crypto.sha256`, `crypto.hmacSha256`, `crypto.aesCbcDecrypt`, `crypto.aesGcmDecrypt`
 *  - Entrée complète : `categories`, `getMainPage`, `search(query, page, filters)`, `load`,
 *    `loadLinks`, `settings`, et `extractors` + `resolveExtractor(name, url, referer)`.
 */
class JsProviderEngine(
    private val scriptSource: String,
    private val manifest: ExtensionManifest,
    private val http: ExtensionHttpClient,
    private val settings: Map<String, String> = emptyMap(),
    private val sharedExtractorResolver: (suspend (url: String, referer: String?) -> List<VideoLink>)? = null,
    private val sharedExtractorHosts: (suspend () -> List<String>)? = null,
) : EsExtension, AutoCloseable, NoMissingResourcesSupport {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    @Volatile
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
        // §chantier-E : un type inconnu (ex. « MANGA », hors contrat) ne
        // devient plus « ANIME » par repli. Tous inconnus = pas de
        // catalogue, comme un pack d'extracteurs : visible, pas déguisé.
        types = manifest.types.mapNotNull { raw ->
            runCatching { MediaType.valueOf(raw.uppercase()) }.getOrNull()
        }.toSet(),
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
        return arr.take(MAX_CATEGORIES).mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.contentOrNull
                ?: obj["id"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: key
            HomeCategory(key = key.take(200), title = title.take(120))
        }.distinctBy { it.key }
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
                // §chantier-E : qualités et filtres libres étaient jetés.
                if (filters.qualities.isNotEmpty()) {
                    put("qualities", JsonArray(filters.qualities.map { JsonPrimitive(it.name) }))
                }
                if (filters.extra.isNotEmpty()) {
                    put("extra", JsonObject(filters.extra.mapValues { JsonPrimitive(it.value) }))
                }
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
     * { episodes : [...], hasNextPage : bool }. Sans la fonction, on rend une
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
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw SourceException.ParseError("fiche illisible (JSON invalide)")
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
                    val sId = (so["id"]?.jsonPrimitive?.contentOrNull
                        ?: so["url"]?.jsonPrimitive?.contentOrNull)?.take(4096)
                        ?: return@mapNotNull null
                    val sName = so["name"]?.jsonPrimitive?.contentOrNull?.take(120) ?: sId
                    ServerRef(id = sId, name = sName)
                }
            }.getOrNull()
        }.orEmpty()
        val detailsUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.take(4096) ?: url
        val parsedTitle = HtmlEntities.decode(obj["title"]?.jsonPrimitive?.contentOrNull)
            ?.trim()?.take(300)?.takeIf { it.isNotBlank() }
        if (parsedTitle == null && seasons.isEmpty() && servers.isEmpty()) {
            // Avant : titre = nom de l'extension, fiche vide silencieuse.
            throw SourceException.ParseError("fiche sans titre ni épisode")
        }
        val result = MediaDetails(
            id = obj["id"]?.jsonPrimitive?.contentOrNull?.take(4096) ?: detailsUrl,
            url = detailsUrl,
            title = parsedTitle ?: manifest.name,
            altTitles = obj["altTitles"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.take(300) }
                ?.take(16).orEmpty(),
            posterUrl = obj["posterUrl"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { EngineGuards.isHttpUrl(it) },
            bannerUrl = obj["bannerUrl"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { EngineGuards.isHttpUrl(it) },
            synopsis = HtmlEntities.decode(obj["synopsis"]?.jsonPrimitive?.contentOrNull)
                ?.take(8000),
            genres = obj["genres"]?.jsonArray
                ?.mapNotNull { HtmlEntities.decode(it.jsonPrimitive.contentOrNull)?.take(60) }
                ?.take(24).orEmpty(),
            studios = obj["studios"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.take(120) }
                ?.take(16).orEmpty(),
            status = obj["status"]?.jsonPrimitive?.contentOrNull?.let { s ->
                runCatching { MediaStatus.valueOf(s.uppercase()) }.getOrNull()
            } ?: MediaStatus.UNKNOWN,
            type = obj["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
            } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            year = obj["year"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1900..2100 },
            episodeCount = obj["episodeCount"]?.jsonPrimitive?.intOrNull
                ?.coerceAtLeast(0) ?: totalEpisodes.takeIf { it > 0 },
            durationMin = obj["durationMin"]?.jsonPrimitive?.intOrNull
                ?.takeIf { it in 1..100_000 },
            seasons = seasons.take(MAX_SEASONS),
            servers = servers.take(MAX_SERVERS),
            languages = obj["languages"]?.jsonArray?.mapNotNull { el ->
                el.jsonPrimitive.contentOrNull?.let { parseAudioLang(it) }
            }?.distinct().orEmpty(),
            externalIds = obj["externalIds"]?.let { idsEl ->
                runCatching {
                    idsEl.jsonObject.entries.take(16)
                        .mapNotNull { (k, v) ->
                            v.jsonPrimitive.contentOrNull?.take(200)?.let { k.take(40) to it }
                        }
                        .toMap()
                }.getOrDefault(emptyMap())
            }.orEmpty(),
        )
        result.rating = obj["rating"]?.jsonPrimitive?.doubleOrNull
            ?.takeIf { it.isFinite() && it in 0.0..10.0 }
        result.ratingCount = obj["ratingCount"]?.jsonPrimitive?.intOrNull?.coerceAtLeast(0)
        // Le site est la source prioritaire : les scripts peuvent exposer
        // `related` (relations) et `recommendations`, sans obligation.
        result.related = listOf("related", "recommendations").flatMap { key ->
            obj[key]?.let { value -> runCatching {
                value.jsonArray.mapNotNull { entry ->
                    val row = entry.jsonObject
                    val relatedTitle = HtmlEntities.decode(
                        row["title"]?.jsonPrimitive?.contentOrNull,
                    )?.trim()?.take(160)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    RelatedMediaRef(
                        title = relatedTitle,
                        url = row["url"]?.jsonPrimitive?.contentOrNull?.take(4096),
                        relationType = row["relationType"]?.jsonPrimitive?.contentOrNull
                            ?.uppercase()?.take(40) ?: if (key == "recommendations") "RECOMMENDATION" else "RELATED",
                        posterUrl = row["posterUrl"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf { EngineGuards.isHttpUrl(it) },
                        year = row["year"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1900..2100 },
                    )
                }
            }.getOrDefault(emptyList()) } ?: emptyList()
        }.distinctBy { it.title.lowercase() }.take(24)
        result.trailerUrl = obj["trailerUrl"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { EngineGuards.isHttpUrl(it) }
        obj["characters"]?.let { cEl ->
            runCatching {
                result.characters = cEl.jsonArray.take(64).mapNotNull { chEl ->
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
        return arr.take(MAX_CATEGORIES).mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.contentOrNull
                ?.trim()?.take(64)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.take(160) ?: key
            val type = obj["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                runCatching { ExtensionSetting.Type.valueOf(t.uppercase()) }.getOrNull()
            } ?: ExtensionSetting.Type.TEXT
            ExtensionSetting(
                key = key,
                title = title,
                summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.take(400),
                type = type,
                defaultValue = obj["defaultValue"]?.jsonPrimitive?.contentOrNull
                    ?.take(1000).orEmpty(),
            ).apply {
                options = obj["options"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.take(160) }
                    ?.distinct()?.take(64).orEmpty()
                // §tranche15-E : curseur borné + catégorie, lus du
                // manifeste de réglages JS (champs additifs).
                minValue = obj["min"]?.jsonPrimitive?.contentOrNull
                    ?.toFloatOrNull()?.coerceIn(-100000f, 100000f) ?: 0f
                maxValue = obj["max"]?.jsonPrimitive?.contentOrNull
                    ?.toFloatOrNull()?.coerceIn(-100000f, 100000f) ?: 100f
                stepValue = obj["step"]?.jsonPrimitive?.contentOrNull
                    ?.toFloatOrNull()?.takeIf { it > 0f } ?: 1f
                category = obj["category"]?.jsonPrimitive?.contentOrNull
                    ?.take(80).orEmpty()
            }
        }.distinctBy { it.key }
    }

    @Volatile
    private var cachedExtractors: List<ExtractorApi>? = null

    override fun extractors(): List<ExtractorApi> {
        // §corpus-J : les descripteurs étaient re-parsés (regex sur tout le
        // script, ~70 Kio) à chaque résolution d'embed, pour chaque
        // extension activée. Calcul unique, puis cache.
        cachedExtractors?.let { return it }
        var descriptors = parseExtractorDescriptors(scriptSource)
        if (descriptors.isEmpty() && manifest.types.isEmpty() &&
            RESOLVE_EXTRACTOR_FN.containsMatchIn(scriptSource)
        ) {
            // §corpus-J : pack d'extracteurs sans descripteur `@extractors`
            // (cas du pack du corpus réel : `types : []` + resolveExtractor,
            // mais aucun hôte revendiqué → jamais essayé, santé « en panne »).
            // On le déclare générique ("*"), priorité basse : il passe après
            // tout extracteur nommé et après le tri NSFW du registre.
            descriptors = listOf(
                ExtractorDescriptor(
                    name = manifest.name,
                    mainUrl = manifest.sourceUrl.orEmpty(),
                    hosts = listOf("*"),
                    priority = -100,
                    requiresReferer = true,
                ),
            )
        }
        val built = descriptors.map { desc ->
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
                    // §corpus-J : deux signatures coexistent dans la nature —
                    // le contrat (name, url, referer) et celle du corpus réel
                    // (url, referer). `Function.length` les distingue ; sans
                    // cela le pack recevait son propre nom comme URL.
                    val raw = evalAsyncJson(
                        """
                        typeof resolveExtractor === 'function'
                          ? await (resolveExtractor.length <= 2
                              ? resolveExtractor(${jsonQuote(url)}, $refArg)
                              : resolveExtractor(${jsonQuote(desc.name)}, ${jsonQuote(url)}, $refArg))
                          : []
                        """.trimIndent(),
                        "[]",
                    )
                    val links = parseVideoLinks(raw)
                    links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
                    links.forEach(callback)
                    return links
                }
            }
        }
        cachedExtractors = built
        return built
    }

    /** Alias audio des sources réelles (« vostfr », « vf », « fr », « ja »…). */
    private fun parseAudioLang(raw: String): AudioLang? =
        when (raw.trim().lowercase()) {
            "vostfr", "sub", "subs", "subbed" -> AudioLang.VOSTFR
            "vf", "fr", "french", "dub", "dubbed" -> AudioLang.VF
            "vo", "ja", "jp", "japanese", "en", "english" -> AudioLang.VO
            "multi" -> AudioLang.MULTI
            else -> runCatching { AudioLang.valueOf(raw.trim().uppercase()) }.getOrNull()
        }

    private fun parseEpisodesArray(arr: JsonArray): List<Episode> =
        arr.take(MAX_EPISODES).mapIndexedNotNull { idx, epEl ->
            val e = runCatching { epEl.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
            val payload = (e["data"]?.jsonPrimitive?.contentOrNull
                ?: e["url"]?.jsonPrimitive?.contentOrNull)
                ?.takeIf { it.isNotBlank() && it.length <= MAX_EPISODE_DATA_CHARS }
                ?: return@mapIndexedNotNull null
            Episode(
                id = e["id"]?.jsonPrimitive?.contentOrNull?.take(4096) ?: payload,
                number = e["number"]?.jsonPrimitive?.floatOrNull
                    ?.takeIf { it.isFinite() && it >= 0f } ?: (idx + 1).toFloat(),
                season = e["season"]?.jsonPrimitive?.intOrNull?.takeIf { it in 0..200 },
                title = HtmlEntities.decode(e["title"]?.jsonPrimitive?.contentOrNull)
                    ?.take(300),
                thumbnailUrl = e["thumbnailUrl"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { EngineGuards.isHttpUrl(it) },
                durationMs = e["durationMs"]?.jsonPrimitive?.longOrNull
                    ?.takeIf { it > 0L },
                data = payload,
            )
        }.distinctBy { it.id to it.data }

    private fun parseVideoLinks(raw: String): List<VideoLink> =
        parseVideoLinksJson(raw, fallbackServer = manifest.name)

    private fun parsePagedSearch(raw: String, page: Int): PagedResult<SearchItem> {
        // §chantier-E : une réponse illisible n'est pas « aucun résultat ».
        // La confondre rendait une source cassée indiscernable d'un catalogue
        // vide, et la santé la comptait comme saine.
        val element = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: throw SourceException.ParseError("catalogue illisible (JSON invalide)")
        val obj = when (element) {
            is JsonObject -> element
            is JsonArray -> JsonObject(mapOf("items" to element))
            else -> throw SourceException.ParseError("catalogue illisible (forme inattendue)")
        }
        val items = obj["items"]?.jsonArray?.take(MAX_CATALOG_ITEMS)?.mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val url = o["url"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() && it.length <= 4096 } ?: return@mapNotNull null
            val title = o["title"]?.jsonPrimitive?.contentOrNull?.let(HtmlEntities::decodeRequired)
                ?.trim()?.take(300)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SearchItem(
                id = o["id"]?.jsonPrimitive?.contentOrNull?.take(4096) ?: url,
                url = url,
                title = title,
                altTitles = o["altTitles"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.take(300) }
                    ?.take(16).orEmpty(),
                year = o["year"]?.jsonPrimitive?.intOrNull?.takeIf { it in 1900..2100 },
                posterUrl = o["posterUrl"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { EngineGuards.isHttpUrl(it) },
                type = o["type"]?.jsonPrimitive?.contentOrNull?.let { t ->
                    runCatching { MediaType.valueOf(t.uppercase()) }.getOrNull()
                } ?: info.types.firstOrNull() ?: MediaType.ANIME,
            ).also { item ->
                item.rating = o["rating"]?.jsonPrimitive?.doubleOrNull
                    ?.takeIf { it.isFinite() && it in 0.0..10.0 }
                item.audioLangs = o["audioLangs"]?.jsonArray?.mapNotNull { el ->
                    el.jsonPrimitive.contentOrNull?.let { parseAudioLang(it) }
                }?.distinct().orEmpty()
                // §corpus-J : champs additifs du contrat que le parseur jetait.
                item.bannerUrl = o["bannerUrl"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { EngineGuards.isHttpUrl(it) }
                item.genres = o["genres"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.take(60) }
                    ?.take(12).orEmpty()
                item.resultKind = o["resultKind"]?.jsonPrimitive?.contentOrNull?.let { kind ->
                    runCatching {
                        dev.endlesssea.extensions.api.model.SearchResultKind.valueOf(kind.uppercase())
                    }.getOrNull()
                } ?: dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA
                item.actionQuery = o["actionQuery"]?.jsonPrimitive?.contentOrNull
                    ?.trim()?.take(512)?.takeIf { it.isNotBlank() }
                if (item.resultKind != dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA &&
                    item.actionQuery == null
                ) {
                    item.resultKind = dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA
                }
            }
        }.orEmpty().distinctBy { it.url }
        // Une page vide ne peut pas annoncer une suite : le corpus déduit
        // hasNextPage d'un seuil de cartes, un site cassé bouclait la pagination.
        val hasNext = items.isNotEmpty() &&
            (obj["hasNextPage"]?.jsonPrimitive?.booleanOrNull ?: false)
        return PagedResult(items = items, page = page, hasNextPage = hasNext)
    }

    /**
     * §chantier-E — détection de défi anti-bot côté pont.
     *
     * Avant : tout 403 devenait un captcha (géo-blocage, lien expiré et
     * refus d'accès compris), et un 429 était rendu comme une page normale
     * que le script parsait en catalogue vide. Maintenant : captcha seulement
     * sur marqueurs de défi, 429 = limite de débit typée. Le transport vers
     * l'hôte passe par des marqueurs internes, pas par le message public de
     * [SourceException.CaptchaRequired] (qui ne contient plus d'URL).
     * `getFull`/`postFull` restent sans exception : le script y inspecte
     * lui-même le code (motif du corpus réel).
     */
    private fun throwIfChallenge(
        code: Int,
        body: String,
        pageUrl: String,
        headers: Map<String, String>,
    ) {
        if (code == 429) {
            val retryAfter = headers.entries
                .firstOrNull { it.key.equals("Retry-After", true) }?.value
                ?.toLongOrNull()?.coerceIn(1L, 3600L) ?: 60L
            throw IllegalStateException("__ES_RATE_LIMITED__:$retryAfter")
        }
        val challenge = (code == 403 || code == 503) && isChallengePage(body, headers)
        if (challenge) {
            throw IllegalStateException("__ES_CAPTCHA__:$pageUrl")
        }
    }

    private fun isChallengePage(body: String, headers: Map<String, String>): Boolean {
        if (headers.keys.any { it.equals("cf-mitigated", true) }) return true
        val head = body.take(20_000).lowercase()
        return "cf-chl" in head || "cloudflare" in head && "challenge" in head ||
            "turnstile" in head || "hcaptcha" in head || "recaptcha" in head ||
            "captcha" in head && ("verify" in head || "vérification" in head)
    }

    private suspend fun ensureEngine(): QuickJs {
        quickJs?.let { return it }
        val qjs = QuickJs.create(Dispatchers.IO)
        qjs.define("console") {
            // Etait un corps vide : tout console.log d'une extension JS
            // disparaissait, ce qui rendait ces extensions indebuggables depuis
            // l'ecran Diagnostics. On route vers EsLog comme warn et error.
            // §chantier-E : journaux de script bornés et expurgés d'URL
            // (une source adulte ne doit pas écrire ses adresses en clair
            // dans les diagnostics exportables).
            function<Unit>("log") { args ->
                EsLog.e("JsExt", manifest.id, "journal de script", EngineGuards.redactUrls(args.joinToString(" "), 500), recoverable = true)
            }
            function<Unit>("warn") { args ->
                EsLog.e("JsExt", manifest.id, "avertissement de script", EngineGuards.redactUrls(args.joinToString(" "), 500), recoverable = true)
            }
            function<Unit>("error") { args ->
                EsLog.e("JsExt", manifest.id, "erreur de script", EngineGuards.redactUrls(args.joinToString(" "), 500), recoverable = true)
            }
        }
        qjs.define("http") {
            asyncFunction("get") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(1)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.GET, headers = hdrs))
                throwIfChallenge(res.code, res.body, res.finalUrl.ifBlank { reqUrl }, res.headers)
                res.body
            }
            asyncFunction("post") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val body = args.getOrNull(1)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(2)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = EsRequest.Method.POST, headers = hdrs, body = body?.toByteArray()))
                throwIfChallenge(res.code, res.body, res.finalUrl.ifBlank { reqUrl }, res.headers)
                res.body
            }
            asyncFunction("request") { args ->
                val method = runCatching {
                    EsRequest.Method.valueOf(args.getOrNull(0)?.toString()?.uppercase().orEmpty())
                }.getOrDefault(EsRequest.Method.GET)
                val reqUrl = args.getOrNull(1)?.toString().orEmpty()
                val body = args.getOrNull(2)?.toString()
                val hdrs = parseHeadersJson(args.getOrNull(3)?.toString())
                val res = http.execute(EsRequest(url = reqUrl, method = method, headers = hdrs, body = body?.toByteArray()))
                throwIfChallenge(res.code, res.body, res.finalUrl.ifBlank { reqUrl }, res.headers)
                res.body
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
            asyncFunction("websocketOnce") { args ->
                val reqUrl = args.getOrNull(0)?.toString().orEmpty()
                val message = args.getOrNull(1)?.toString().orEmpty()
                val hdrs = parseHeadersJson(args.getOrNull(2)?.toString())
                val maxMessages = args.getOrNull(3)?.toString()?.toIntOrNull() ?: 1
                JsonArray(
                    http.webSocketOnce(reqUrl, message, hdrs, maxMessages)
                        .map { JsonPrimitive(it) },
                ).toString()
            }
            function<String>("cookies") { args ->
                val host = args.getOrNull(0)?.toString().orEmpty().lowercase()
                // §corpus-J : avant, un script pouvait lire les cookies de
                // N'IMPORTE quel hôte du pot WebView partagé. On borne au
                // domaine déclaré par le manifeste (et ses sous-domaines).
                val declared = manifest.sourceUrl?.let {
                    runCatching { java.net.URI(it).host }.getOrNull()
                }?.lowercase()?.removePrefix("www.")
                val allowed = declared != null &&
                    (host == declared || host.endsWith(".$declared"))
                if (!allowed) return@function "{}"
                JsonObject(http.dumpCookies(host).mapValues { JsonPrimitive(it.value) }).toString()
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
                val elements = runCatching { doc.select(css) }.getOrElse {
                    EsLog.e("JsExt", manifest.id, "sélecteur CSS invalide", css.take(120), recoverable = true)
                    return@function "[]"
                }
                JsonArray(elements.map { elementToJson(it) }).toString()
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
                val elements = runCatching { doc.select(css) }.getOrElse {
                    EsLog.e("JsExt", manifest.id, "sélecteur CSS invalide", css.take(120), recoverable = true)
                    return@function "[]"
                }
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
                    EsLog.e("JsEngine", manifest.id, "Échec resolve extracteur", "${EngineGuards.normalizedHost(targetUrl) ?: "hôte inconnu"}: ${err.javaClass.simpleName}", recoverable = true)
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
        // Borné : avant, outerHtml+innerHtml de chaque élément d'une page
        // de catalogue produisaient des Mio de JSON par appel select.
        val attrsMap = el.attributes().take(32)
            .associate { it.key to JsonPrimitive(it.value.take(2048)) }
        val href = el.absUrl("href").ifBlank { el.attr("href") }
        val src = el.absUrl("src")
            .ifBlank { el.absUrl("data-src") }
            .ifBlank { el.absUrl("data-lazy-src") }
            .ifBlank { el.attr("src") }
            .ifBlank { el.attr("data-src") }
        return JsonObject(
            mapOf(
                "tag" to JsonPrimitive(el.tagName()),
                "text" to JsonPrimitive(el.text().take(4000)),
                "ownText" to JsonPrimitive(el.ownText().take(4000)),
                "html" to JsonPrimitive(el.outerHtml().take(20_000)),
                "innerHtml" to JsonPrimitive(el.html().take(20_000)),
                "href" to JsonPrimitive(href),
                "src" to JsonPrimitive(src),
                "attrs" to JsonObject(attrsMap),
            ),
        )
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
                        "mimeType" to JsonPrimitive(l.effectiveMimeType().orEmpty()),
                        "bitrateKbps" to JsonPrimitive(l.bitrateKbps),
                        "width" to JsonPrimitive(l.width),
                        "height" to JsonPrimitive(l.height),
                        "codec" to JsonPrimitive(l.codec.orEmpty()),
                        "isLive" to JsonPrimitive(l.isLive),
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
                        val challengeUrl = CAPTCHA_MARKER.find(scriptErr)?.groupValues?.getOrNull(1)
                            ?: CAPTCHA_MESSAGE.find(scriptErr)?.groupValues?.getOrNull(1)
                        if (challengeUrl != null) {
                            throw SourceException.CaptchaRequired(challengeUrl)
                        }
                        RATE_LIMITED_MARKER.find(scriptErr)?.groupValues?.getOrNull(1)
                            ?.toIntOrNull()?.let { throw SourceException.RateLimited(it) }
                        error("erreur de script : ${EngineGuards.redactUrls(scriptErr)}")
                    }
                    val out = qjs.evaluate<String?>(
                        "globalThis.__esOut === null ? '' : String(globalThis.__esOut)",
                    )
                    if (out.isNullOrBlank()) {
                        // Fonction requise sans réponse (promesse jamais
                        // résolue, retour undefined) : erreur visible, pas
                        // un catalogue vide déguisé.
                        if (!requiredFunction.isNullOrBlank()) {
                            throw SourceException.ParseError(
                                "aucune réponse de $requiredFunction()",
                            )
                        }
                        fallbackJson
                    } else {
                        out
                    }
                }
            }
        }
    } catch (t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException) {
            // Annulation/timeout : pas une erreur de script, pas de journal
            // d'erreur (la sonde santé annulée polluait les diagnostics).
            throw t
        }
        EsLog.e(
            "JsExt",
            manifest.id,
            "echec d'execution du script",
            "${awaitExpr.take(60)} -> ${t.javaClass.simpleName}: " +
                EngineGuards.redactUrls(t.message.orEmpty()),
            recoverable = true,
        )
        throw t
    }

    /**
     * Libère VM et caches. L'instance reste utilisable (la VM se recrée à la
     * demande) : le registre évince des instances encore détenues par des
     * appelants, les fermer définitivement casserait leurs appels.
     */
    override fun close() {
        synchronized(this) {
            htmlCache.clear()
            runCatching { quickJs?.close() }
            quickJs = null
            cachedExtractors = null
        }
    }

    private fun parseHeadersJson(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.parseToJsonElement(raw).jsonObject.entries
                .filter { (k, v) ->
                    k.isNotBlank() && k.length <= 64 &&
                        v.jsonPrimitive.contentOrNull?.let {
                            it.length <= 4096 && '\n' !in it && '\r' !in it
                        } == true
                }
                .take(32)
                .associate { (k, v) -> k to v.jsonPrimitive.contentOrNull.orEmpty() }
        }.getOrDefault(emptyMap())
    }

    private fun inferStreamType(url: String): StreamType =
        StreamType.fromDeclaredOrInfer(null, url)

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
        return arr.take(MAX_CATEGORIES).mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = o["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val mainUrl = o["mainUrl"]?.jsonPrimitive?.contentOrNull ?: o["host"]?.jsonPrimitive?.contentOrNull ?: ""
            val hosts = o["hosts"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?.ifEmpty { listOfNotNull(mainUrl.takeIf { it.isNotBlank() }) }
                ?: listOfNotNull(mainUrl.takeIf { it.isNotBlank() })
            ExtractorDescriptor(
                name = name.take(120),
                mainUrl = mainUrl.take(2048),
                hosts = hosts.map { it.trim().take(253) }
                    .filter { it == "*" || EngineGuards.normalizedHost(it) != null }
                    .distinct().take(32),
                // Priorité bornée : un script ne s'arroge pas la tête de file
                // avec 999999.
                priority = (o["priority"]?.jsonPrimitive?.intOrNull ?: 0)
                    .coerceIn(-1000, 1000),
                requiresReferer = o["requiresReferer"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    companion object {
        private val RESOLVE_EXTRACTOR_FN =
            Regex("""(?:async\s+)?function\s+resolveExtractor\s*\(|resolveExtractor\s*=""")

        /** Bornes §corpus-J sur ce qu'un script peut rendre d'un coup. */
        internal const val MAX_VIDEO_LINKS: Int = 128
        internal const val MAX_SUBTITLES_PER_LINK: Int = 32
        internal const val MAX_HEADERS_PER_LINK: Int = 24
        internal const val MAX_CATALOG_ITEMS: Int = 200
        internal const val MAX_EPISODES: Int = 2000
        internal const val MAX_CATEGORIES: Int = 64
        internal const val MAX_SEASONS: Int = 100
        internal const val MAX_SERVERS: Int = 64
        internal const val MAX_EPISODE_DATA_CHARS: Int = 16_384

        private val FORBIDDEN_LINK_HEADERS = setOf(
            "host", "content-length", "transfer-encoding", "connection",
        )

        /**
         * §corpus-J — normalisation des flux rendus par un script.
         *
         * Motifs du corpus réel : `streamType : "MP4"` hors contrat, qualité
         * `Q720`, en-têtes Referer/Origin, sous-titres toujours vides, et
         * `resolveExtractor` qui rend une **chaîne** JSON (double encodage).
         * Bornes et hygiène : schémas http(s)/magnet seulement, dédoublonnage,
         * en-têtes plafonnés sans CRLF ni en-têtes de transport, format de
         * sous-titre déduit de l'URL quand il est absent (avant : VTT forcé,
         * même pour un.srt).
         */
        internal fun parseVideoLinksJson(raw: String, fallbackServer: String): List<VideoLink> {
            var element = runCatching { lenient.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
            // Double encodage : "[{...}]" rendu comme chaîne.
            (element as? JsonPrimitive)?.contentOrNull?.let { inner ->
                element = runCatching { lenient.parseToJsonElement(inner) }.getOrNull()
                    ?: return emptyList()
            }
            val arr = element as? JsonArray ?: return emptyList()
            val seen = HashSet<String>()
            val out = ArrayList<VideoLink>()
            for (el in arr) {
                if (out.size >= MAX_VIDEO_LINKS) break
                val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
                val linkUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                    ?.trim()?.takeIf { it.isNotBlank() && it.length <= 8192 } ?: continue
                if (!linkUrl.startsWith("https://", true) &&
                    !linkUrl.startsWith("http://", true) &&
                    !linkUrl.startsWith("magnet:", true)
                ) continue
                val qualityRaw = obj["quality"]?.jsonPrimitive?.let { q ->
                    q.contentOrNull ?: q.intOrNull?.toString()
                        ?: q.doubleOrNull?.toInt()?.toString()
                }
                // Hauteur déclarée explicite si la qualité est absente/illisible.
                val declaredHeight = obj["height"]?.jsonPrimitive?.intOrNull
                val quality = Quality.fromLabel(qualityRaw).let { parsed ->
                    if (parsed == Quality.UNKNOWN && declaredHeight != null) {
                        Quality.fromLabel(declaredHeight.toString())
                    } else {
                        parsed
                    }
                }
                val streamType = StreamType.fromDeclaredOrInfer(
                    obj["streamType"]?.jsonPrimitive?.contentOrNull
                        ?: obj["mimeType"]?.jsonPrimitive?.contentOrNull,
                    linkUrl,
                )
                val headers = obj["headers"]?.let { h ->
                    runCatching {
                        EngineGuards.sanitizeHeaders(
                            h.jsonObject.entries.mapNotNull { (k, v) ->
                                v.jsonPrimitive.contentOrNull?.let { k to it }
                            }.toMap(),
                            maxHeaders = MAX_HEADERS_PER_LINK,
                            maxValueLength = 2048,
                        )
                    }.getOrDefault(emptyMap())
                }.orEmpty()
                val subs = obj["subtitles"]?.let { sub ->
                    runCatching {
                        sub.jsonArray.mapNotNull { subEl ->
                            val so = runCatching { subEl.jsonObject }.getOrNull()
                                ?: return@mapNotNull null
                            val sUrl = so["url"]?.jsonPrimitive?.contentOrNull
                                ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                                ?: return@mapNotNull null
                            SubtitleTrack(
                                url = sUrl,
                                lang = so["lang"]?.jsonPrimitive?.contentOrNull
                                    ?.take(16)?.ifBlank { "und" } ?: "und",
                                label = so["label"]?.jsonPrimitive?.contentOrNull
                                    ?.take(80) ?: "Sous-titres",
                                format = so["format"]?.jsonPrimitive?.contentOrNull?.let { f ->
                                    subtitleFormatOfDeclared(f)
                                } ?: subtitleFormatOf(sUrl),
                            ).also { track ->
                                track.isForced = so["forced"]?.jsonPrimitive?.booleanOrNull
                                    ?: so["isForced"]?.jsonPrimitive?.booleanOrNull ?: false
                                track.isDefault = so["default"]?.jsonPrimitive?.booleanOrNull
                                    ?: so["isDefault"]?.jsonPrimitive?.booleanOrNull ?: false
                                track.headers = so["headers"]?.let { h ->
                                    runCatching {
                                        EngineGuards.sanitizeHeaders(
                                            h.jsonObject.entries.mapNotNull { (k, v) ->
                                                v.jsonPrimitive.contentOrNull?.let { k to it }
                                            }.toMap(),
                                            maxHeaders = MAX_HEADERS_PER_LINK,
                                            maxValueLength = 2048,
                                        )
                                    }.getOrDefault(emptyMap())
                                }.orEmpty()
                            }
                        }.distinctBy { it.url }.take(MAX_SUBTITLES_PER_LINK)
                    }.getOrDefault(emptyList())
                }.orEmpty()
                val link = VideoLink(
                    url = linkUrl,
                    server = obj["server"]?.jsonPrimitive?.contentOrNull
                        ?.take(120)?.ifBlank { fallbackServer } ?: fallbackServer,
                    quality = quality,
                    audioLang = obj["audioLang"]?.jsonPrimitive?.contentOrNull?.let { a ->
                        when (a.trim().lowercase()) {
                            "vostfr", "sub", "subs" -> AudioLang.VOSTFR
                            "vf", "fr", "dub" -> AudioLang.VF
                            "vo", "ja", "en" -> AudioLang.VO
                            "multi" -> AudioLang.MULTI
                            else -> runCatching { AudioLang.valueOf(a.uppercase()) }.getOrNull()
                        }
                    } ?: AudioLang.OTHER,
                    streamType = streamType,
                    headers = headers,
                    subtitles = subs,
                ).also { enriched ->
                    // §chantier-E : métadonnées de flux déclarées par la source,
                    // bornées, jamais inventées (0/null = non déclaré).
                    enriched.mimeType = obj["mimeType"]?.jsonPrimitive?.contentOrNull
                        ?.trim()?.lowercase()?.take(80)
                        ?.takeIf { '/' in it }
                    enriched.bitrateKbps = (obj["bitrateKbps"]?.jsonPrimitive?.intOrNull
                        ?: obj["bitrate"]?.jsonPrimitive?.intOrNull?.div(1000) ?: 0)
                        .coerceIn(0, 200_000)
                    enriched.width = (obj["width"]?.jsonPrimitive?.intOrNull ?: 0)
                        .coerceIn(0, 7680)
                    enriched.height = (declaredHeight ?: 0).coerceIn(0, 4320)
                    enriched.codec = obj["codec"]?.jsonPrimitive?.contentOrNull
                        ?.trim()?.take(40)?.takeIf { it.isNotBlank() }
                    enriched.isLive = obj["isLive"]?.jsonPrimitive?.booleanOrNull
                        ?: obj["live"]?.jsonPrimitive?.booleanOrNull ?: false
                    enriched.expiresAtMs = (obj["expiresAtMs"]?.jsonPrimitive?.longOrNull
                        ?: obj["expiresAt"]?.jsonPrimitive?.longOrNull
                            ?.let { if (it in 1..9_999_999_999L) it * 1000L else it }
                        ?: 0L).coerceAtLeast(0L)
                }
                // Les en-têtes seuls ne créent pas une variante supplémentaire,
                // mais on préserve les pistes réellement distinctes (langue,
                // qualité, serveur ou type) qui peuvent partager la même URL.
                val dedupKey = listOf(
                    link.url.trim().lowercase(),
                    link.streamType.name,
                    link.quality.name,
                    link.server.trim().lowercase(),
                    link.audioLang.name,
                ).joinToString("|")
                if (!seen.add(dedupKey)) continue
                out += link
            }
            return out
        }

        private fun subtitleFormatOfDeclared(raw: String): SubtitleFormat? =
            when (raw.trim().lowercase()) {
                "srt", "application/x-subrip", "text/srt" -> SubtitleFormat.SRT
                "ass", "text/x-ssa" -> SubtitleFormat.ASS
                "ssa" -> SubtitleFormat.SSA
                "vtt", "text/vtt", "webvtt" -> SubtitleFormat.VTT
                else -> runCatching { SubtitleFormat.valueOf(raw.trim().uppercase()) }.getOrNull()
            }

        private fun subtitleFormatOf(url: String): SubtitleFormat =
            when (url.substringBefore('?').substringBefore('#').lowercase()
                .substringAfterLast('.', "")) {
                "srt" -> SubtitleFormat.SRT
                "ass" -> SubtitleFormat.ASS
                "ssa" -> SubtitleFormat.SSA
                "vtt" -> SubtitleFormat.VTT
                else -> SubtitleFormat.UNKNOWN
            }

        private val manifestLineRegex = Regex("""^\s*//\s*@manifest\s+(\{.+\})\s*$""", RegexOption.MULTILINE)
        private val blockManifestRegex = Regex("""/\*\s*@manifest\s+""")
        private val declManifestRegex = Regex("""(?:^|\n)\s*(?:export\s+)?(?:const|let|var)\s+manifest\s*=\s*""")
        private val extractorsLineRegex = Regex("""^\s*//\s*@extractors\s+(\[.+\])\s*$""", RegexOption.MULTILINE)
        private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Ancien message captcha, conservé pour les scripts qui le lèvent eux-mêmes. */
        private val CAPTCHA_MESSAGE = Regex("""verification required:\s*(\S+)""")
        private val CAPTCHA_MARKER = Regex("""__ES_CAPTCHA__:(\S+)""")
        private val RATE_LIMITED_MARKER = Regex("""__ES_RATE_LIMITED__:(\d+)""")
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
            // Type hors contrat (manga…) : refus visible plutôt que déguisé en anime.
            val unknownTypes = parsed.types.filter {
                runCatching { MediaType.valueOf(it.uppercase()) }.isFailure
            }
            if (unknownTypes.isNotEmpty()) {
                return "Manifeste .js invalide : type hors contrat " +
                    "(anime/films/séries uniquement)"
            }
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
