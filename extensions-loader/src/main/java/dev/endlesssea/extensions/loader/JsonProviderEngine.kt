package dev.endlesssea.extensions.loader

import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.HomeCategory
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaStatus
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.Season
import dev.endlesssea.extensions.api.model.ServerRef
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Interprets DECLARATIVE JSON providers — no code execution (docs/en/04 §2.2).
 * Supports fallback selector chains (`a || b`), smart lazy-image attributes,
 * multi-server link extraction, automatic Referer propagation, and optional home rows.
 */
class JsonProviderEngine(
    private val http: ExtensionHttpClient,
) {

    @Serializable
    data class Rules(
        val manifest: Manifest,
        val mainPage: SearchRule? = null,
        val categories: List<HomeCategoryRule> = emptyList(),
        val search: SearchRule? = null,
        val details: DetailsRule? = null,
        val links: LinksRule? = null,
        val extractors: List<ExtractorRule> = emptyList(),
        val catalog: List<CatalogEntry> = emptyList(),
    )

    @Serializable
    data class Manifest(
        val id: String,
        val name: String,
        val version: Int,
        @SerialName("apiVersion") val apiVersion: Int = 1,
        val languages: List<String> = emptyList(),
        val types: List<String> = emptyList(),
        val baseUrl: String = "",
        val permissions: List<String> = listOf("INTERNET"),
        val iconUrl: String? = null,
        val nsfw: Boolean = false,
        val headers: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class HomeCategoryRule(
        val key: String,
        val title: String,
        val url: String? = null,
    )

    @Serializable
    data class SearchRule(
        val url: String,
        val items: String,
        val title: String,
        val url2: String? = null,
        @SerialName("itemUrl") val itemUrl: String? = null,
        val poster: String? = null,
        val type: String? = null,
        val year: String? = null,
        val rating: String? = null,
        val nextPage: String? = null,
    )

    @Serializable
    data class DetailsRule(
        val title: String? = null,
        val synopsis: String? = null,
        val genres: String? = null,
        val poster: String? = null,
        val banner: String? = null,
        val year: String? = null,
        val rating: String? = null,
        val status: String? = null,
        val trailer: String? = null,
        val episodes: String? = null,
        val episodeUrl: String? = null,
        val episodeTitle: String? = null,
        val episodeNumber: String? = null,
        val episodeThumb: String? = null,
    )

    @Serializable
    data class LinksRule(
        val servers: String? = null,
        val serverName: String? = null,
        val serverUrl: String? = null,
        val direct: String? = null,
        val regex: String? = null,
        val quality: String? = null,
        val subtitles: String? = null,
        val headers: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class CatalogEntry(
        val id: String,
        val title: String,
        val type: String,
        val year: Int? = null,
        val posterUrl: String? = null,
        val bannerUrl: String? = null,
        val synopsis: String? = null,
        val genres: List<String> = emptyList(),
        val streams: List<StreamEntry> = emptyList(),
    )

    @Serializable
    data class StreamEntry(
        val url: String,
        val server: String = "Serveur 1",
        val quality: String? = null,
        @SerialName("streamType") val streamType: String = "DIRECT_FILE",
        val subtitles: List<SubEntry> = emptyList(),
    )

    @Serializable
    data class SubEntry(val url: String, val lang: String, val format: String = "VTT")

    @Serializable
    data class ExtractorRule(
        val name: String,
        val host: String,
        val hosts: List<String> = emptyList(),
        val priority: Int = 0,
        val requiresReferer: Boolean = false,
        val regex: String? = null,
        val direct: String? = null,
        val subtitles: String? = null,
        val quality: String? = null,
        val headers: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val regexCache = ConcurrentHashMap<String, Regex>()

    private fun compiledRegex(pattern: String): Regex {
        // Borné : un manifeste déclaratif ne doit pas faire compiler des
        // milliers de motifs ni un motif géant.
        require(pattern.length <= 2000) { "motif d'extraction trop long" }
        if (regexCache.size > 64) regexCache.clear()
        return regexCache.getOrPut(pattern) { Regex(pattern) }
    }

    /** Builds a runtime [EsExtension] from a rules JSON document. */
    fun fromJson(raw: String): EsExtension {
        val rules = json.decodeFromString<Rules>(raw)
        return DeclarativeExtension(rules, http, ::compiledRegex)
    }

    private class DeclarativeExtension(
        private val rules: Rules,
        private val http: ExtensionHttpClient,
        private val regexLookup: (String) -> Regex,
    ) : EsExtension, NoMissingResourcesSupport {

        override val info = dev.endlesssea.extensions.api.model.ExtensionInfo(
            id = rules.manifest.id,
            name = rules.manifest.name,
            version = rules.manifest.version,
            apiVersion = rules.manifest.apiVersion,
            languages = rules.manifest.languages,
            types = rules.manifest.types.mapNotNull { runCatching { MediaType.valueOf(it) }.getOrNull() }.toSet(),
            permissions = rules.manifest.permissions.mapNotNull {
                runCatching { dev.endlesssea.extensions.api.permission.ExtensionPermission.valueOf(it) }.getOrNull()
            }.toSet(),
            nsfw = rules.manifest.nsfw,
            iconUrl = rules.manifest.iconUrl,
            // Sans ce champ, la recherche par lien colle ne reconnaissait pas
            // les sources declaratives : seules les sources JS etaient
            // rattachees a leur domaine.
            sourceUrl = rules.manifest.baseUrl.takeIf { it.isNotBlank() },
        )

        override suspend fun categories(): List<HomeCategory> =
            rules.categories.map { HomeCategory(it.key, it.title) }

        override fun extractors(): List<ExtractorApi> = rules.extractors.map { rule ->
            object : ExtractorApi() {
                override val name: String = rule.name
                override val mainUrl: String = rule.host
                override val hosts: List<String> = (listOf(rule.host) + rule.hosts).distinct()
                override val priority: Int = rule.priority.coerceIn(-1000, 1000)
                override val requiresReferer: Boolean = rule.requiresReferer

                override suspend fun getUrl(
                    url: String,
                    referer: String?,
                    subtitleCallback: (SubtitleTrack) -> Unit,
                    callback: (VideoLink) -> Unit,
                ): List<VideoLink> {
                    val page = get(url, referer = referer)
                    val doc = Jsoup.parse(page.body, page.finalUrl.ifBlank { url })
                    val subs = parseSubtitles(doc, rule.subtitles)
                    subs.forEach(subtitleCallback)
                    val linksRule = LinksRule(
                        direct = rule.direct,
                        regex = rule.regex,
                        quality = rule.quality,
                        subtitles = rule.subtitles,
                        headers = rule.headers,
                    )
                    val found = extractLinksFromResponse(
                        page = page,
                        doc = doc,
                        rule = linksRule,
                        serverName = rule.name,
                        subs = subs,
                    ).distinctBy { EngineGuards.linkDedupKey(it) }
                    found.forEach(callback)
                    return found
                }
            }
        }

        override suspend fun getMainPage(request: MainPageRequest): PagedResult<SearchItem> {
            val catRule = rules.categories.firstOrNull { it.key == request.category }
            val homeRule = rules.mainPage
            if (homeRule != null || catRule?.url != null) {
                val activeRule = homeRule ?: rules.search
                val template = catRule?.url ?: homeRule?.url
                if (activeRule != null && !template.isNullOrBlank()) {
                    val url = fill(template, mapOf("category" to request.category, "page" to request.page.toString()))
                    val page = get(url, referer = rules.manifest.baseUrl.ifBlank { null })
                    val doc = Jsoup.parse(page.body, page.finalUrl.ifBlank { rules.manifest.baseUrl })
                    val items = parseSearchItems(doc, activeRule)
                    if (items.isEmpty()) {
                        EsLog.w("JsonExt", info.id, "Sélecteur mainPage vide", "items='${activeRule.items}' sur ${request.category} p.${request.page}")
                    }
                    val hasNext = activeRule.nextPage?.let { doc.selectFirstChain(it) != null } ?: items.isNotEmpty()
                    return PagedResult(items, request.page, hasNextPage = hasNext)
                }
            }
            return PagedResult(rules.catalog.map { it.toSearchItem() }, request.page, hasNextPage = false)
        }

        override suspend fun search(query: String, page: Int, filters: FilterSet): PagedResult<SearchItem> {
            val rule = rules.search ?: return PagedResult(
                rules.catalog.filter { it.title.contains(query, true) }.map { it.toSearchItem() },
                page,
                hasNextPage = false,
            )
            val template = if (page > 1 && !rule.url2.isNullOrBlank()) rule.url2 else rule.url
            val url = fill(template, mapOf("query" to query, "page" to page.toString()))
            val res = get(url, referer = rules.manifest.baseUrl.ifBlank { null })
            val doc = Jsoup.parse(res.body, res.finalUrl.ifBlank { rules.manifest.baseUrl })
            val items = parseSearchItems(doc, rule)
            if (items.isEmpty() && page == 1 && rules.catalog.isEmpty()) {
                // Pas de requête dans le journal (vie privée, sources adultes).
                EsLog.w("JsonExt", info.id, "Recherche JSON sans correspondance", "items='${rule.items}'")
                throw SourceException.NoResults
            }
            val hasNext = rule.nextPage?.let { doc.selectFirstChain(it) != null } ?: items.isNotEmpty()
            return PagedResult(items, page, hasNextPage = hasNext)
        }

        override suspend fun load(url: String): MediaDetails {
            val static = rules.catalog.firstOrNull { it.id == url || it.title == url }
            if (static != null) return static.toDetails()
            val rule = rules.details ?: run {
                EsLog.e("JsonExt", info.id, "Bloc 'details' manquant dans le manifeste JSON", "règle absente")
                throw SourceException.ParseError("Règle 'details' manquante dans ${info.name}")
            }
            val res = get(url, referer = rules.manifest.baseUrl.ifBlank { null })
            val base = res.finalUrl.ifBlank { rules.manifest.baseUrl }
            val doc = Jsoup.parse(res.body, base)

            // §entites-html : les attributs `content` et `title` ne sont PAS
            // decodes par l'analyseur, contrairement au texte d'un noeud. Un
            // titre venant d'une balise meta arrivait donc tel quel :
            // « L&#39;Attaque des Titans ». Le moteur JS decodait deja ; le
            // moteur JSON ne le faisait nulle part.
            val title = HtmlEntities.decodeRequired(
                rule.title?.let { doc.selectFirstChain(it)?.text()?.trim() }
                    ?.takeIf { it.isNotBlank() }
                    ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
                    ?: doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() }
                    ?: doc.title().ifBlank { url },
            )

            val poster = rule.poster?.let { extractImageUrl(doc, it) }
                ?: doc.selectFirst("meta[property=og:image]")?.absUrl("content")?.takeIf { it.isNotBlank() }

            val banner = rule.banner?.let { extractImageUrl(doc, it) } ?: poster

            val synopsis = HtmlEntities.decode(
                rule.synopsis?.let { doc.selectFirstChain(it)?.text()?.trim() }
                    ?.takeIf { it.isNotBlank() }
                    ?: doc.selectFirst("meta[property=og:description], meta[name=description]")
                        ?.attr("content")?.trim()?.takeIf { it.isNotBlank() },
            )

            val genres = rule.genres?.let { sel ->
                doc.selectChain(sel).map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
            } ?: emptyList()

            val year = rule.year?.let { sel ->
                doc.selectFirstChain(sel)?.text()?.let { parseYear(it) }
            }

            val parsedRating = rule.rating?.let { sel ->
                doc.selectFirstChain(sel)?.text()?.replace(',', '.')?.let {
                    Regex("""\d+(?:\.\d+)?""").find(it)?.value?.toDoubleOrNull()
                }
            }

            val parsedStatus = rule.status?.let { sel ->
                parseStatus(doc.selectFirstChain(sel)?.text().orEmpty())
            } ?: MediaStatus.UNKNOWN

            val seenEpisodeData = linkedSetOf<String>()
            val episodes = rule.episodes?.let { sel ->
                doc.selectChain(sel).take(2000).mapIndexedNotNull { i, el ->
                    val epData = el.absUrlOrAttr(rule.episodeUrl) ?: el.absUrl("href").takeIf { it.isNotBlank() }
                        ?: return@mapIndexedNotNull null
                    if (!seenEpisodeData.add(epData)) return@mapIndexedNotNull null
                    val epTitle = HtmlEntities.decode(
                        rule.episodeTitle?.let { el.selectFirstChain(it)?.text()?.trim() }
                            ?.takeIf { it.isNotBlank() }
                            ?: el.text().trim().takeIf { it.isNotBlank() },
                    )
                    val numText = rule.episodeNumber?.let { el.selectFirstChain(it)?.text() }
                        ?: el.attr("data-episode").takeIf { it.isNotBlank() }
                        ?: epTitle
                    val epNum = parseEpisodeNumber(numText, i + 1)
                    val epThumb = rule.episodeThumb?.let { extractImageUrl(el, it) }
                    Episode(
                        id = "$url#e$epNum",
                        number = epNum,
                        title = epTitle,
                        thumbnailUrl = epThumb,
                        data = epData,
                    )
                }
            } ?: emptyList()

            val servers = rules.links?.servers?.let { sel ->
                doc.selectChain(sel).take(64).mapIndexedNotNull { idx, el ->
                    val sUrl = el.absUrlOrAttr(rules.links.serverUrl)
                        ?: el.absUrl("data-url").ifBlank { el.absUrl("data-src") }.ifBlank { el.absUrl("href") }
                    val sName = rules.links.serverName?.let { el.selectFirstChain(it)?.text()?.trim() }
                        ?: el.text().trim().ifBlank { "Serveur ${idx + 1}" }
                    if (sUrl.isBlank()) null else ServerRef(id = sUrl, name = sName)
                }.distinctBy { it.id }
            } ?: emptyList()

            return MediaDetails(
                id = url,
                url = url,
                title = title,
                synopsis = synopsis,
                posterUrl = poster,
                bannerUrl = banner,
                type = info.types.firstOrNull() ?: MediaType.OTHER,
                year = year,
                status = parsedStatus,
                genres = genres,
                seasons = if (episodes.isEmpty()) emptyList() else listOf(Season(1, "Saison 1", episodes)),
                servers = servers,
            ).apply {
                rating = parsedRating?.takeIf { it.isFinite() && it in 0.0..10.0 }
                trailerUrl = rule.trailer?.let { doc.selectFirstChain(it)?.absUrlOrAttr("@src") }
            }
        }

        override suspend fun loadLinks(data: LinkRequest): List<VideoLink> {
            val static = rules.catalog.firstOrNull { it.id == data.mediaId || it.id == data.episode.data }
            if (static != null) {
                return static.streams.map { it.toVideoLink() }
            }
            val rule = rules.links ?: throw SourceException.VideoUnavailable("no links rule")
            val episodePageUrl = data.preferredServer?.id?.takeIf { it.startsWith("http") } ?: data.episode.data
            val page = get(episodePageUrl, referer = rules.manifest.baseUrl.ifBlank { null })
            val doc = Jsoup.parse(page.body, page.finalUrl)
            val subs = parseSubtitles(doc, rule.subtitles)
            val foundLinks = mutableListOf<VideoLink>()

            // 1) If servers selector exists on the page and no explicit server was forced, inspect servers
            val serverElements = if (!rule.servers.isNullOrBlank() && data.preferredServer == null) {
                doc.selectChain(rule.servers)
            } else {
                emptyList()
            }
            if (serverElements.isNotEmpty()) {
                serverElements.forEachIndexed { idx, el ->
                    val serverTitle = rule.serverName?.let { el.selectFirstChain(it)?.text()?.trim() }
                        ?.takeIf { it.isNotBlank() }
                        ?: el.text().trim().ifBlank { "${info.name} #${idx + 1}" }
                    val candidateUrl = el.absUrlOrAttr(rule.serverUrl)
                        ?: el.absUrl("data-url").ifBlank { el.absUrl("data-src") }
                            .ifBlank { el.absUrl("src") }
                            .ifBlank { el.absUrl("href") }
                    if (candidateUrl.isBlank()) return@forEachIndexed

                    if (isDirectMediaOrEmbed(candidateUrl)) {
                        foundLinks += buildVideoLink(
                            url = candidateUrl,
                            server = serverTitle,
                            referer = page.finalUrl,
                            qualityHint = rule.quality?.let { el.selectFirstChain(it)?.text() },
                            subs = subs,
                            extraHeaders = rule.headers,
                        )
                    } else {
                        runCatching {
                            val subPage = get(candidateUrl, referer = page.finalUrl)
                            val subDoc = Jsoup.parse(subPage.body, subPage.finalUrl)
                            val subTracks = (subs + parseSubtitles(subDoc, rule.subtitles)).distinctBy { it.url }
                            extractLinksFromResponse(
                                page = subPage,
                                doc = subDoc,
                                rule = rule,
                                serverName = serverTitle,
                                subs = subTracks,
                            )
                        }.getOrNull()?.let { foundLinks += it }
                    }
                }
            }

            // 2) Resolve directly from the episode page
            foundLinks += extractLinksFromResponse(
                page = page,
                doc = doc,
                rule = rule,
                serverName = data.preferredServer?.name ?: info.name,
                subs = subs,
            )

            val deduplicated = foundLinks
                .filter { EngineGuards.isHttpUrl(it.url) || it.url.startsWith("magnet:", true) }
                .distinctBy { EngineGuards.linkDedupKey(it) }
                .take(128)

            if (deduplicated.isEmpty()) {
                EsLog.w("JsonExt", info.id, "Aucun flux vidéo extrait", "aucun serveur n'a rendu de lien")
                throw SourceException.VideoUnavailable("no stream resolved")
            }
            return deduplicated
        }

        // ------------------------------------------------- parsing helpers

        private fun parseSearchItems(doc: Document, rule: SearchRule): List<SearchItem> =
            doc.selectChain(rule.items).take(200).mapNotNull { el ->
                val titleEl = el.selectFirstChain(rule.title)
                val title = HtmlEntities.decode(
                    titleEl?.text()?.trim()?.takeIf { it.isNotBlank() }
                        ?: titleEl?.attr("title")?.trim()?.takeIf { it.isNotBlank() }
                        ?: titleEl?.attr("alt")?.trim()?.takeIf { it.isNotBlank() },
                )
                    ?: return@mapNotNull null
                val itemUrl = el.absUrlOrAttr(rule.itemUrl)
                    ?: el.selectFirst("a[href]")?.absUrl("href")?.takeIf { it.isNotBlank() }
                    ?: el.absUrl("href").takeIf { it.isNotBlank() }
                    ?: ""
                val itemId = itemUrl.ifBlank { el.text().trim() }
                val year = rule.year?.let { sel -> el.selectFirstChain(sel)?.text()?.let { parseYear(it) } }
                val rating = rule.rating?.let { sel ->
                    el.selectFirstChain(sel)?.text()?.replace(',', '.')?.let {
                        Regex("""\d+(?:\.\d+)?""").find(it)?.value?.toDoubleOrNull()
                    }
                }
                SearchItem(
                    id = itemId,
                    title = title,
                    url = itemUrl,
                    posterUrl = rule.poster?.let { extractImageUrl(el, it) },
                    type = runCatching { MediaType.valueOf(rule.type ?: "OTHER") }.getOrDefault(MediaType.OTHER),
                    year = year,
                ).also {
                    it.rating = rating?.takeIf { r -> r.isFinite() && r in 0.0..10.0 }
                }
            }

        private fun extractLinksFromResponse(
            page: EsResponse,
            doc: Document,
            rule: LinksRule,
            serverName: String,
            subs: List<SubtitleTrack>,
        ): List<VideoLink> {
            val out = mutableListOf<VideoLink>()
            val qualityHint = rule.quality?.let { doc.selectFirstChain(it)?.text() }

            if (!rule.regex.isNullOrBlank()) {
                val regex = regexLookup(rule.regex)
                regex.findAll(page.body).forEach { match ->
                    val raw = match.groupValues.getOrNull(1)?.trim().orEmpty()
                    val resolved = resolveRelativeUrl(raw, page.finalUrl)
                    if (resolved.isNotBlank()) {
                        out += buildVideoLink(
                            url = resolved,
                            server = serverName,
                            referer = page.finalUrl,
                            qualityHint = qualityHint,
                            subs = subs,
                            extraHeaders = rule.headers,
                        )
                    }
                }
            }
            if (!rule.direct.isNullOrBlank()) {
                doc.selectChain(rule.direct).forEach { el ->
                    val candidate = el.absUrlOrAttr("@src")
                        ?: el.absUrl("data-src").takeIf { it.isNotBlank() }
                        ?: el.absUrl("href").takeIf { it.isNotBlank() }
                        ?: ""
                    if (candidate.isNotBlank()) {
                        val labelQuality = el.attr("label").ifBlank { el.attr("data-quality") }.ifBlank { qualityHint }
                        out += buildVideoLink(
                            url = candidate,
                            server = serverName,
                            referer = page.finalUrl,
                            qualityHint = labelQuality,
                            subs = subs,
                            extraHeaders = rule.headers,
                        )
                    }
                }
            }
            return out
        }

        private fun parseSubtitles(doc: Document, selector: String?): List<SubtitleTrack> {
            if (selector.isNullOrBlank()) return emptyList()
            return doc.selectChain(selector).mapNotNull { el ->
                val url = el.absUrl("src").ifBlank { el.absUrl("data-src") }.ifBlank { el.absUrl("href") }
                if (url.isBlank()) return@mapNotNull null
                val lang = el.attr("srclang").ifBlank { el.attr("data-lang") }.ifBlank { "und" }
                val label = el.attr("label").ifBlank { lang }
                SubtitleTrack(
                    url = url,
                    lang = lang,
                    label = label,
                    format = detectSubtitleFormat(url),
                )
            }
        }

        private fun buildVideoLink(
            url: String,
            server: String,
            referer: String,
            qualityHint: String?,
            subs: List<SubtitleTrack>,
            extraHeaders: Map<String, String>,
        ): VideoLink {
            val streamType = detectStreamType(url)
            val headers = EngineGuards.sanitizeHeaders(buildMap {
                putAll(rules.manifest.headers)
                putAll(extraHeaders)
                if (referer.isNotBlank() && keys.none { it.equals("Referer", true) }) {
                    put("Referer", referer)
                }
            })
            // Qualité : indice explicite, sinon motif dans le nom de fichier
            // (« film-720p.mp4 ») — Quality.fromLabel sur l'URL entière ne
            // trouvait jamais rien.
            val fileName = url.substringBefore('?').substringAfterLast('/')
            val quality = Quality.fromLabel(qualityHint).let { hinted ->
                if (hinted != Quality.UNKNOWN) {
                    hinted
                } else {
                    Regex("""(?i)(?:^|[-_. ])(360|480|720|1080|1440|2160)p?(?:[-_. ]|$)""")
                        .find(fileName)?.groupValues?.getOrNull(1)
                        ?.let { Quality.fromLabel(it) } ?: Quality.UNKNOWN
                }
            }
            return VideoLink(
                url = url,
                streamType = streamType,
                quality = quality,
                server = server.take(120),
                headers = headers,
                subtitles = subs.take(32),
            ).also { link ->
                link.mimeType = when {
                    fileName.endsWith(".mp4", true) -> "video/mp4"
                    fileName.endsWith(".webm", true) -> "video/webm"
                    fileName.endsWith(".mkv", true) -> "video/x-matroska"
                    else -> null
                }
            }
        }

        // ------------------------------------------------- network & DOM utils

        private suspend fun get(url: String, referer: String? = null): EsResponse {
            val headers = buildMap {
                putAll(rules.manifest.headers)
                if (!referer.isNullOrBlank() && keys.none { it.equals("Referer", true) }) {
                    put("Referer", referer)
                }
            }
            var attempt = 0
            while (true) {
                attempt++
                val res = try {
                    http.execute(EsRequest(url = url, headers = headers))
                } catch (e: IOException) {
                    if (attempt < 3) {
                        delay(300L * attempt)
                        continue
                    }
                    throw SourceException.NetworkError(e)
                }
                // §chantier-E : avant, tout 403 et tout 503 devenaient un
                // captcha (le retry 5xx ne servait jamais) et un 429 final
                // devenait « source indisponible ». Même règle que le pont JS.
                val head = res.body.take(20_000).lowercase()
                val looksLikeCaptcha = (res.code == 403 || res.code == 503) && (
                    res.headers.keys.any { it.equals("cf-mitigated", ignoreCase = true) } ||
                        "cf-chl" in head || "turnstile" in head ||
                        "hcaptcha" in head || "recaptcha" in head ||
                        ("cloudflare" in head && "challenge" in head)
                    )
                if (looksLikeCaptcha) {
                    throw SourceException.CaptchaRequired(res.finalUrl.ifBlank { url })
                }
                if ((res.code == 429 || res.code in 500..599) && attempt < 3) {
                    val retryAfter = EngineGuards.retryAfterMs(
                        res.headers.entries
                            .firstOrNull { it.key.equals("Retry-After", true) }?.value,
                        System.currentTimeMillis(),
                    )
                    delay(retryAfter?.coerceAtMost(5_000L) ?: (400L * attempt))
                    continue
                }
                if (res.code == 429) {
                    throw SourceException.RateLimited(
                        res.headers.entries
                            .firstOrNull { it.key.equals("Retry-After", true) }?.value
                            ?.toLongOrNull()?.coerceIn(1L, 3600L)?.toInt(),
                    )
                }
                if (res.code !in 200..299) {
                    throw SourceException.SourceUnavailable(res.code)
                }
                return res
            }
        }

        private fun fill(template: String, tokens: Map<String, String>): String {
            var out = template.replace("{base}", rules.manifest.baseUrl.trimEnd('/'))
            tokens.forEach { (k, v) -> out = out.replace("{$k}", URLEncoder.encode(v, "UTF-8")) }
            return out
        }

        private fun Element.selectChain(chain: String): List<Element> {
            for (part in chain.split("||")) {
                val sel = part.trim()
                if (sel.isEmpty()) continue
                // Sélecteur invalide : essayer le repli suivant plutôt que
                // faire échouer toute la page.
                val found = runCatching { select(sel) }.getOrElse {
                    EsLog.e("JsonExt", info.id, "sélecteur CSS invalide", sel.take(120), recoverable = true)
                    emptyList()
                }
                if (found.isNotEmpty()) return found
            }
            return emptyList()
        }

        private fun Element.selectFirstChain(chain: String): Element? {
            for (part in chain.split("||")) {
                val sel = part.trim()
                if (sel.isEmpty()) continue
                val found = runCatching { selectFirst(sel) }.getOrElse {
                    EsLog.e("JsonExt", info.id, "sélecteur CSS invalide", sel.take(120), recoverable = true)
                    null
                }
                if (found != null) return found
            }
            return null
        }

        private fun Element.absUrlOrAttr(rule: String?): String? {
            if (rule.isNullOrBlank()) return null
            for (part in rule.split("||")) {
                val token = part.trim()
                if (token.isEmpty()) continue
                val candidate = if (token.startsWith("@")) {
                    val attrName = token.removePrefix("@")
                    absUrl(attrName).ifBlank { attr(attrName).trim() }
                } else {
                    selectFirst(token)?.let { child ->
                        child.absUrl("href").ifBlank { child.absUrl("src") }
                            .ifBlank { child.attr("data-url").trim() }
                            .ifBlank { child.attr("href").trim() }
                    }
                }
                if (!candidate.isNullOrBlank()) return candidate
            }
            return null
        }

        private fun extractImageUrl(root: Element, chain: String): String? {
            for (part in chain.split("||")) {
                val sel = part.trim()
                if (sel.isEmpty()) continue
                if (sel.startsWith("@")) {
                    val v = extractImgAttr(root, sel.removePrefix("@"))
                    if (!v.isNullOrBlank()) return v
                    continue
                }
                val el = root.selectFirst(sel) ?: continue
                val v = extractImgAttr(el, "src")
                if (!v.isNullOrBlank()) return v
            }
            return null
        }

        private fun extractImgAttr(el: Element, primaryAttr: String): String? {
            val candidates = listOf(
                primaryAttr,
                "data-src",
                "data-lazy-src",
                "data-original",
                "data-url",
                "src",
            ).distinct()
            for (attr in candidates) {
                val abs = el.absUrl(attr).trim()
                if (abs.startsWith("http", ignoreCase = true)) return abs
                val raw = el.attr(attr).trim()
                if (raw.isNotBlank() && !raw.startsWith("data:image/gif", ignoreCase = true)) {
                    val resolved = resolveRelativeUrl(raw, el.baseUri().ifBlank { rules.manifest.baseUrl })
                    if (resolved.startsWith("http", ignoreCase = true)) return resolved
                }
            }
            val srcset = el.attr("srcset").ifBlank { el.attr("data-srcset") }
            if (srcset.isNotBlank()) {
                val first = srcset.split(',').firstOrNull()?.trim()?.substringBefore(' ')?.trim().orEmpty()
                if (first.isNotBlank()) {
                    return resolveRelativeUrl(first, el.baseUri().ifBlank { rules.manifest.baseUrl })
                }
            }
            val style = el.attr("style")
            if (style.contains("url(", ignoreCase = true)) {
                val match = Regex("""url\(['"]?([^'")]+)['"]?\)""").find(style)?.groupValues?.getOrNull(1)
                if (!match.isNullOrBlank()) {
                    return resolveRelativeUrl(match, el.baseUri().ifBlank { rules.manifest.baseUrl })
                }
            }
            return null
        }

        private fun resolveRelativeUrl(raw: String, base: String): String {
            if (raw.isBlank()) return ""
            if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) return raw
            if (raw.startsWith("//")) return "https:$raw"
            if (base.isBlank()) return raw
            return runCatching { URI(base).resolve(raw).toString() }.getOrDefault(raw)
        }

        private fun parseYear(text: String): Int? =
            Regex("""\b(19\d{2}|20\d{2})\b""").find(text)?.value?.toIntOrNull()

        private fun parseEpisodeNumber(text: String?, fallback: Int): Float {
            if (text.isNullOrBlank()) return fallback.toFloat()
            val explicit = Regex("""(?:ep(?:isode)?|e|épisode|#)\s*(\d+(?:[.,]\d+)?)""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toFloatOrNull()
            if (explicit != null) return explicit
            val standalone = Regex("""^\s*(\d+(?:[.,]\d+)?)\b""").find(text)?.groupValues?.getOrNull(1)
                ?.replace(',', '.')?.toFloatOrNull()
            return standalone ?: fallback.toFloat()
        }

        private fun parseStatus(raw: String): MediaStatus = when {
            raw.contains("ongoing", true) || raw.contains("en cours", true) || raw.contains("airing", true) -> MediaStatus.ONGOING
            raw.contains("completed", true) || raw.contains("termin", true) || raw.contains("fini", true) -> MediaStatus.COMPLETED
            raw.contains("upcoming", true) || raw.contains("annonc", true) -> MediaStatus.UPCOMING
            raw.contains("hiatus", true) || raw.contains("pause", true) -> MediaStatus.HIATUS
            raw.contains("cancel", true) || raw.contains("annul", true) -> MediaStatus.CANCELLED
            else -> MediaStatus.UNKNOWN
        }

        private fun detectStreamType(url: String): StreamType {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                clean.endsWith(".m3u8") -> StreamType.HLS
                clean.endsWith(".mpd") -> StreamType.DASH
                clean.endsWith(".mp4") || clean.endsWith(".mkv") ||
                    clean.endsWith(".webm") || clean.endsWith(".mov") ||
                    clean.endsWith(".ts") -> StreamType.DIRECT_FILE
                url.startsWith("magnet:", true) || clean.endsWith(".torrent") -> StreamType.TORRENT
                // Une page lecteur n'est pas un fichier : EMBED laisse les
                // extracteurs partagés la résoudre au lieu d'envoyer une
                // page HTML au lecteur vidéo.
                else -> StreamType.EMBED
            }
        }

        private fun isDirectMediaOrEmbed(url: String): Boolean {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return clean.endsWith(".m3u8") || clean.endsWith(".mpd") ||
                clean.endsWith(".mp4") || clean.endsWith(".mkv") || clean.endsWith(".webm")
        }

        private fun detectSubtitleFormat(url: String): SubtitleFormat {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                clean.endsWith(".srt") -> SubtitleFormat.SRT
                clean.endsWith(".ass") -> SubtitleFormat.ASS
                clean.endsWith(".ssa") -> SubtitleFormat.SSA
                clean.endsWith(".vtt") -> SubtitleFormat.VTT
                else -> SubtitleFormat.UNKNOWN
            }
        }

        private fun CatalogEntry.toSearchItem() = SearchItem(
            id = id,
            title = title,
            url = id,
            posterUrl = posterUrl,
            type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.OTHER),
            year = year,
        )

        private fun CatalogEntry.toDetails() = MediaDetails(
            id = id,
            url = id,
            title = title,
            posterUrl = posterUrl,
            bannerUrl = bannerUrl,
            synopsis = synopsis,
            genres = genres,
            year = year,
            type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.OTHER),
            seasons = listOf(Season(1, null, listOf(Episode(id = "$id:main", number = 1f, title = title, data = id)))),
        )

        private fun StreamEntry.toVideoLink() = VideoLink(
            url = url,
            server = server.take(120),
            quality = Quality.fromLabel(quality),
            streamType = StreamType.fromDeclaredOrInfer(streamType, url),
            subtitles = subtitles.take(32).map {
                SubtitleTrack(
                    it.url,
                    it.lang.take(16),
                    format = runCatching { SubtitleFormat.valueOf(it.format.uppercase()) }
                        .getOrDefault(SubtitleFormat.UNKNOWN),
                )
            },
        )
    }
}
