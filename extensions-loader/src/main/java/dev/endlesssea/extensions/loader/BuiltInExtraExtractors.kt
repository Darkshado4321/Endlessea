package dev.endlesssea.extensions.loader

import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * 8 extracteurs natifs complémentaires (portant le total intégré à 19 hébergeurs)
 * tout en gardant [BuiltInExtractors.FALLBACK_PRIORITY] pour laisser priorité
 * aux éventuels correctifs OTA en `.js` ou `.esx`.
 */
internal fun extraBuiltInExtractors(http: ExtensionHttpClient): List<ExtractorApi> = listOf(
    MixdropExtractor(http),
    Mp4UploadExtractor(http),
    StreamWishExtractor(http),
    FilelionsExtractor(http),
    LuluStreamExtractor(http),
    UpstreamExtractor(http),
    YourUploadExtractor(http),
    PixeldrainExtractor(http),
    AnsEmbedExtractor(http),
)

internal class MixdropExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Mixdrop"
    override val mainUrl = "https://mixdrop.ag"
    override val hosts = listOf("mixdrop.ag", "mixdrop.co", "mixdrop.to", "mixdrop.sx", "mixdrop.ch", "mixdrop.ps", "mdy48tn97.com", "mdfx9dc8n.net")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("mixdrop.") || super.matchesUrl(url)
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val embedUrl = url.replace("/f/", "/e/")
        val res = BuiltInExtractors.getWithHeaders(http, embedUrl, referer ?: embedUrl) ?: return emptyList()
        val unpacked = BuiltInExtractors.JsPacker.unpackAll(res.body)
        val wurl = WURL_REGEX.find(unpacked)?.groupValues?.getOrNull(1)
        val headers = mapOf("Referer" to (res.finalUrl.ifBlank { embedUrl }), "User-Agent" to http.userAgent)
        val links = if (!wurl.isNullOrBlank()) {
            val abs = BuiltInExtractors.resolveUrl(embedUrl, wurl)
            listOf(VideoLink(url = abs, streamType = StreamType.DIRECT_FILE, quality = Quality.UNKNOWN, server = name, headers = headers))
        } else {
            BuiltInExtractors.extractMediaLinks(unpacked, res.finalUrl.ifBlank { embedUrl }, name, headers)
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val WURL_REGEX = Regex("""(?:MDCore\.)?wurl\s*=\s*['"]((?:https?:)?//[^'"]+)['"]""")
    }
}

internal class Mp4UploadExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Mp4Upload"
    override val mainUrl = "https://www.mp4upload.com"
    override val hosts = listOf("mp4upload.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: "https://www.mp4upload.com/") ?: return emptyList()
        val unpacked = BuiltInExtractors.JsPacker.unpackAll(res.body)
        val headers = mapOf("Referer" to "https://www.mp4upload.com/", "User-Agent" to http.userAgent)
        val direct = PLAYER_SRC_REGEX.find(unpacked)?.groupValues?.getOrNull(1)
        val links = if (!direct.isNullOrBlank()) {
            listOf(VideoLink(url = BuiltInExtractors.resolveUrl(url, direct), streamType = StreamType.DIRECT_FILE, quality = Quality.UNKNOWN, server = name, headers = headers))
        } else {
            BuiltInExtractors.extractMediaLinks(unpacked, res.finalUrl.ifBlank { url }, name, headers)
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val PLAYER_SRC_REGEX = Regex("""player\.src\(\s*['"](https?://[^'"]+\.mp4[^'"]*)['"]|src\s*:\s*['"](https?://[^'"]+\.mp4[^'"]*)['"]""")
    }
}

internal class StreamWishExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "StreamWish"
    override val mainUrl = "https://streamwish.to"
    override val hosts = listOf("streamwish.to", "streamwish.com", "wishfast.top", "awish.pro", "dwish.pro", "mwish.pro", "strwish.com", "embedwish.com", "vidhide.com", "vidhidepro.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return "wish" in h || h.startsWith("vidhide.") || super.matchesUrl(url)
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
        links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
        links.forEach(callback)
        return links
    }
}

/**
 * Famille XFileSharing a lecteur jwplayer : la page d'embed porte le flux dans
 * un `sources : [{ file : '...' }]`, parfois derriere un bloc `eval(p,a,c,k,e,d)`
 * que [BuiltInExtractors.extractMediaLinks] depaquette deja.
 *
 * Utilise par Anime-Sama, dont certains episodes ne passent que par la.
 */
internal class AnsEmbedExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "AnsEmbed"
    override val mainUrl = "https://ansembed.net"
    override val hosts = listOf("ansembed.net", "ansembed.com", "anscdn.net")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("ansembed.") || super.matchesUrl(url)
    }

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: url) ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        // Le CDN refuse le flux sans Referer ET sans User-Agent identiques a
        // ceux de la page : les deux voyagent donc avec le lien.
        val headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent)
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, headers)
        links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
        links.forEach(callback)
        return links
    }
}

internal class FilelionsExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Filelions"
    override val mainUrl = "https://filelions.to"
    override val hosts = listOf("filelions.to", "filelions.online", "filelions.live", "filelions.site", "alions.pro", "dlions.pro")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return "filelions." in h || super.matchesUrl(url)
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
        links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
        links.forEach(callback)
        return links
    }
}

internal class LuluStreamExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "LuluStream"
    override val mainUrl = "https://lulustream.com"
    override val hosts = listOf("lulustream.com", "luluvdo.com", "luluvid.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override fun matchesUrl(url: String): Boolean {
        val h = BuiltInExtractors.normalizeHost(url) ?: return false
        return h.startsWith("lulu") || super.matchesUrl(url)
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

internal class UpstreamExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Upstream"
    override val mainUrl = "https://upstream.to"
    override val hosts = listOf("upstream.to")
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
        val links = BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
        links.forEach(callback)
        return links
    }
}

internal class YourUploadExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "YourUpload"
    override val mainUrl = "https://www.yourupload.com"
    override val hosts = listOf("yourupload.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val res = BuiltInExtractors.getWithHeaders(http, url, referer ?: "https://www.yourupload.com/") ?: return emptyList()
        val pageUrl = res.finalUrl.ifBlank { url }
        val headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent)
        val file = FILE_REGEX.find(res.body)?.groupValues?.getOrNull(1)
        val links = if (!file.isNullOrBlank() && "novideo" !in file) {
            val abs = BuiltInExtractors.resolveUrl(pageUrl, file)
            listOf(VideoLink(url = abs, streamType = StreamType.DIRECT_FILE, quality = Quality.UNKNOWN, server = name, headers = headers))
        } else {
            BuiltInExtractors.extractMediaLinks(res.body, pageUrl, name, headers)
        }
        links.forEach(callback)
        return links
    }

    private companion object {
        val FILE_REGEX = Regex("""file\s*:\s*['"]([^'"]+)['"]""")
    }
}

internal class PixeldrainExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
    override val name = "Pixeldrain"
    override val mainUrl = "https://pixeldrain.com"
    override val hosts = listOf("pixeldrain.com")
    override val priority = BuiltInExtractors.FALLBACK_PRIORITY
    override val requiresReferer = false

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleTrack) -> Unit,
        callback: (VideoLink) -> Unit,
    ): List<VideoLink> {
        val id = ID_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        val direct = "https://pixeldrain.com/api/file/$id?download"
        val link = VideoLink(
            url = direct,
            streamType = StreamType.DIRECT_FILE,
            quality = Quality.UNKNOWN,
            server = name,
            headers = mapOf("Referer" to "https://pixeldrain.com/", "User-Agent" to http.userAgent),
        )
        callback(link)
        return listOf(link)
    }

    private companion object {
        val ID_REGEX = Regex("""pixeldrain\.com/(?:u|l)/([A-Za-z0-9]+)""")
    }
}
