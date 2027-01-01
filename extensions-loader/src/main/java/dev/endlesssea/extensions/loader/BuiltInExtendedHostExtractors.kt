package dev.endlesssea.extensions.loader

import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder

/**
 * 21 extracteurs natifs complémentaires. Le socle couvre aussi Vtbe,
 * Streamlare, Streamhub, StreamEmbed/GXPlayer, Gofile, Krakenfiles,
 * StreamDav, Vido, StreamHide et Embed4Me,
 * sans paquet `.esx`, tout en laissant priorité aux extracteurs installés.
 */
internal fun extendedHostBuiltInExtractors(http: ExtensionHttpClient): List<ExtractorApi> = listOf(
    SuperVideoExtractor(http),
    VkVideoExtractor(http),
    VidzyExtractor(http),
    VidaraExtractor(http),
    SmoothpreExtractor(http),
    FsVidExtractor(http),
    LecteurExtractor(http),
    DailymotionExtractor(http),
    MyViExtractor(http),
    MailRuExtractor(http),
    RuTubeExtractor(http),
    CommunityEmbedExtractor(http, "Vtbe", "https://vtbe.to", listOf("vtbe.to", "vtbe.net", "vtbe.cc")),
    StreamlareExtractor(http),
    CommunityEmbedExtractor(http, "Streamhub", "https://streamhub.to", listOf("streamhub.to", "streamhub.ink", "streamhub.gg")),
    CommunityEmbedExtractor(http, "GXPlayer", "https://streamembed.net", listOf("streamembed.net", "streamembed.to", "gxplayer.com", "gxplayer.xyz")),
    GofileExtractor(http),
    CommunityEmbedExtractor(http, "Krakenfiles", "https://krakenfiles.com", listOf("krakenfiles.com")),
    CommunityEmbedExtractor(http, "StreamDav", "https://streamdav.com", listOf("streamdav.com")),
    CommunityEmbedExtractor(http, "Vido", "https://vido.lol", listOf("vido.lol", "pink.vido.lol", "vide0.net", "vidsonic.net")),
    CommunityEmbedExtractor(http, "StreamHide", "https://streamhide.to", listOf("streamhide.to", "streamhide.sx")),
    CommunityEmbedExtractor(http, "Embed4Me", "https://lpayer.embed4me.com", listOf("lpayer.embed4me.com", "embed4me.com")),
)

internal class SuperVideoExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "SuperVideo"
    override val mainUrl = "https://supervideo.cc"
    override val hosts = listOf("supervideo.cc", "supervideo.tv", "supervideo.xyz")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("supervideo.")
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class VkVideoExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "VK Video"
    override val mainUrl = "https://vk.com"
    override val hosts = listOf("vk.com", "vkvideo.ru", "vk.ru", "m.vk.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h == "vk.com" || h == "m.vk.com" || h == "vkvideo.ru" || h == "vk.ru"
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: "https://vk.com/") ?: return emptyList()
        val body = res.body.replace("""\/""", "/")
        val headers = mapOf("Referer" to "https://vk.com/", "User-Agent" to http.userAgent)
        val links = mutableListOf<VideoLink>()
        HLS_REGEX.find(body)?.groupValues?.getOrNull(1)?.let { hls ->
            links += VideoLink(url = hls, streamType = StreamType.HLS, quality = Quality.UNKNOWN, server = name, headers = headers)
        }
        val orderedQualities = listOf(
            "url1080" to Quality.Q1080,
            "url720" to Quality.Q720,
            "url480" to Quality.Q480,
            "url360" to Quality.Q360,
        )
        for ((field, q) in orderedQualities) {
            val match = Regex(""""$field"\s*:\s*"(https?://[^"]+)"""").find(body) ?: continue
            links += VideoLink(url = match.groupValues[1], streamType = StreamType.DIRECT_FILE, quality = q, server = name, headers = headers)
        }
        if (links.isEmpty()) {
            links += BuiltInExtractors.extractMediaLinks(body, res.finalUrl.ifBlank { url }, name, headers)
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val HLS_REGEX = Regex(""""hls"\s*:\s*"(https?://[^"]+\.m3u8[^"]*)"""")
    }
}

internal class VidzyExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Vidzy"
    override val mainUrl = "https://vidzy.org"
    override val hosts = listOf("vidzy.org", "vidzy.to")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("vidzy.")
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class VidaraExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Vidara"
    override val mainUrl = "https://vidara.to"
    override val hosts = listOf("vidara.to", "vidara.so")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("vidara.")
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class SmoothpreExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Smoothpre"
    override val mainUrl = "https://smoothpre.com"
    override val hosts = listOf(
        "smoothpre.com", "movearnpre.com", "premilkyway.com", "earnvids.com", "minochinos.com",
        "dingtezuni.com", "vidhigh-play.com", "callistanise.com", "dintezuvio.com",
    )
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("smoothpre.") || h.startsWith("movearnpre.") ||
            h.startsWith("premilkyway.") || h.startsWith("earnvids.") || super.matchesUrl(url)
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class FsVidExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "FSvid"
    override val mainUrl = "https://fsvid.lol"
    override val hosts = listOf("fsvid.lol", "fsvid.to", "fsvid.cc")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("fsvid.")
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class LecteurExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Lecteur"
    override val mainUrl = "https://lecteurvideo.com"
    override val hosts = listOf("lecteurvideo.com", "lecteur.video", "my.lecteurvideo.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return "lecteur" in h
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class DailymotionExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Dailymotion"
    override val mainUrl = "https://www.dailymotion.com"
    override val hosts = listOf("dailymotion.com", "dai.ly", "geo.dailymotion.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val id = ID_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        val metaUrl = "https://www.dailymotion.com/player/metadata/video/$id"
        val res = BuiltInExtractors.getWithHeaders(http, metaUrl, "https://www.dailymotion.com/") ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull() ?: return emptyList()
        val auto = root["qualities"]?.jsonObject?.get("auto")?.jsonArray ?: return emptyList()
        val links = auto.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val streamUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            VideoLink(
                url = streamUrl,
                streamType = if (".m3u8" in streamUrl) StreamType.HLS else StreamType.DIRECT_FILE,
                quality = Quality.UNKNOWN,
                server = name,
                headers = mapOf("Referer" to "https://www.dailymotion.com/", "User-Agent" to http.userAgent),
            )
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val ID_REGEX = Regex("""(?:dailymotion\.com/(?:embed/)?video/|dai\.ly/)([A-Za-z0-9]+)""")
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}

internal class MyViExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "MyVi"
    override val mainUrl = "https://myvi.ru"
    override val hosts = listOf("myvi.ru", "myvi.top", "myvi.tv", "myvi.xyz")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("myvi.")
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val rawV = PLAYER_LOADER_REGEX.find(res.body)?.groupValues?.getOrNull(1)
        val headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent)
        val links = if (!rawV.isNullOrBlank()) {
            val decoded = runCatching { URLDecoder.decode(rawV, "UTF-8") }.getOrDefault(rawV).substringBefore("""\u0026""")
            val abs = BuiltInExtractors.resolveUrl(pageUrl, decoded)
            listOf(
                VideoLink(
                    url = abs,
                    streamType = if (".m3u8" in abs) StreamType.HLS else StreamType.DIRECT_FILE,
                    quality = Quality.UNKNOWN,
                    server = name,
                    headers = headers,
                ),
            )
        } else {
            BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, headers)
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val PLAYER_LOADER_REGEX = Regex("""PlayerLoader\.Create\([^)]*?[?&]v=([^&'"\\]+)""")
    }
}

internal class MailRuExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "MailRu"
    override val mainUrl = "https://my.mail.ru"
    override val hosts = listOf("my.mail.ru", "mail.ru")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: "https://my.mail.ru/") ?: return emptyList()
        val metaUrl = META_URL_REGEX.find(res.body)?.groupValues?.getOrNull(1)?.replace("""\/""", "/")
            ?: return BuiltInExtractors.extractMediaLinks(res.body, res.finalUrl.ifBlank { url }, name)
        val absMeta = BuiltInExtractors.resolveUrl(res.finalUrl.ifBlank { url }, metaUrl)
        val metaRes = BuiltInExtractors.getWithHeaders(http, absMeta, res.finalUrl.ifBlank { url }) ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(metaRes.body).jsonObject }.getOrNull() ?: return emptyList()
        val headers = mapOf("Referer" to "https://my.mail.ru/", "User-Agent" to http.userAgent)
        val links = root["videos"]?.jsonArray?.mapNotNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val abs = BuiltInExtractors.resolveUrl(absMeta, rawUrl)
            val key = obj["key"]?.jsonPrimitive?.contentOrNull
            VideoLink(
                url = abs,
                streamType = StreamType.DIRECT_FILE,
                quality = Quality.fromLabel(key),
                server = name,
                headers = headers,
            )
        }.orEmpty()
        links.forEach(callback)
        return links
    }

    private companion object {
        val META_URL_REGEX = Regex(""""metadataUrl"\s*:\s*"([^"]+)"""")
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}

internal class RuTubeExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "RuTube"
    override val mainUrl = "https://rutube.ru"
    override val hosts = listOf("rutube.ru")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val id = ID_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        val apiUrl = "https://rutube.ru/api/play/options/$id/?format=json"
        val res = BuiltInExtractors.getWithHeaders(http, apiUrl, "https://rutube.ru/") ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(res.body).jsonObject }.getOrNull() ?: return emptyList()
        val m3u8 = root["video_balancer"]?.jsonObject?.get("m3u8")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.startsWith("http") }
            ?: return emptyList()
        val link = VideoLink(
            url = m3u8,
            streamType = StreamType.HLS,
            quality = Quality.UNKNOWN,
            server = name,
            headers = mapOf("Referer" to "https://rutube.ru/", "User-Agent" to http.userAgent),
        )
        callback(link)
        return listOf(link)
    }

    private companion object {
        val ID_REGEX = Regex("""rutube\.ru/(?:play/embed|video)/([A-Za-z0-9_-]+)""")
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}

/** Hosts frequently used by community extensions. They remain low-priority fallbacks,
 * so an extension-specific implementation always wins when one is installed. */
internal class CommunityEmbedExtractor(
    private val http: ExtensionHttpClient,
    override val name: String,
    override val mainUrl: String,
    override val hosts: List<String>,
) : ExtractorApi() {
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent)
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, headers)
        links.forEach(callback)
        return links
    }
}

internal class StreamlareExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Streamlare"
    override val mainUrl = "https://streamlare.com"
    override val hosts = listOf("streamlare.com", "streamlare.net", "slmaxed.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val id = Regex("""/e/([^/?#]+)""").find(url)?.groupValues?.getOrNull(1)
        if (id != null) {
            val origin = Regex("""^(https?://[^/]+)""").find(url)?.groupValues?.get(1) ?: mainUrl
            val response = runCatching {
                http.execute(
                    dev.endlesssea.extensions.api.EsRequest(
                        url = "$origin/api/video/stream/get",
                        method = dev.endlesssea.extensions.api.EsRequest.Method.POST,
                        headers = mapOf("Content-Type" to "application/json", "Referer" to url),
                        body = "{\"id\":\"$id\"}".toByteArray(),
                    ),
                )
            }.getOrNull()
            val body = response?.body.orEmpty().replace("""\/""", "/")
            val links = Regex(""""file"\s*:\s*"(https?://[^"]+)"""").findAll(body).map { match ->
                val media = match.groupValues[1]
                VideoLink(
                    url = media,
                    streamType = if (".m3u8" in media) StreamType.HLS else StreamType.DIRECT_FILE,
                    quality = Quality.UNKNOWN,
                    server = name,
                    headers = mapOf("Referer" to url, "User-Agent" to http.userAgent),
                )
            }.distinctBy { it.url }.toList()
            if (links.isNotEmpty()) {
                links.forEach(callback)
                return links
            }
        }
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val links = BuiltInExtractors.extractMediaLinks(
            res.body, pageUrl, name,
            mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent),
        )
        links.forEach(callback)
        return links
    }
}

internal class GofileExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Gofile"
    override val mainUrl = "https://gofile.io"
    override val hosts = listOf("gofile.io", "api.gofile.io")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val id = Regex("""/(?:d/|\?c=)([\w-]+)""").find(url)?.groupValues?.getOrNull(1)
            ?: return emptyList()
        val account = runCatching {
            http.execute(dev.endlesssea.extensions.api.EsRequest("https://api.gofile.io/accounts", dev.endlesssea.extensions.api.EsRequest.Method.POST))
        }.getOrNull()?.body.orEmpty()
        val token = Regex(""""token"\s*:\s*"([^"]+)"""").find(account)?.groupValues?.getOrNull(1)
            ?: return emptyList()
        val config = BuiltInExtractors.getWithHeaders(http, "https://gofile.io/dist/js/config.js", mainUrl)?.body.orEmpty()
        val websiteToken = Regex("""appdata\.wt\s*=\s*["']([^"']+)""").find(config)?.groupValues?.getOrNull(1)
            ?: return emptyList()
        val response = runCatching {
            http.execute(
                dev.endlesssea.extensions.api.EsRequest(
                    "https://api.gofile.io/contents/$id?contentFilter=&page=1&pageSize=1000&sortField=name&sortDirection=1",
                    headers = mapOf("Authorization" to "Bearer $token", "X-Website-Token" to websiteToken),
                ),
            )
        }.getOrNull()?.body.orEmpty().replace("""\/""", "/")
        val headers = mapOf("Cookie" to "accountToken=$token", "User-Agent" to http.userAgent)
        val links = Regex(""""link"\s*:\s*"(https?://[^"]+)"""").findAll(response).map { match ->
            val media = match.groupValues[1]
            VideoLink(media, if (".m3u8" in media) StreamType.HLS else StreamType.DIRECT_FILE, Quality.UNKNOWN, name, headers)
        }.distinctBy { it.url }.toList()
        links.forEach(callback)
        return links
    }
}
