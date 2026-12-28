package dev.endlesssea.extensions.loader

import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URI
import java.util.Base64
import kotlin.random.Random

/**
 * Extracteurs natifs intégrés en Kotlin pur dans `:extensions-loader`.
 *
 * Avantages :
 * - Aucune dépendance circulaire : `extractors.resolve` fonctionne même si aucune extension
 *   compilée `.esx` n'est installée (toutes les sources en `.js` sont utilisables immédiatement).
 * - Exécution native ultra-rapide : déchiffrement Packer `p,a,c,k,e,d` et extraction regex/DOM
 *   compilés en bytecode ART sans démarrage de VM JS ni chargement DEX dynamique, tout en
 *   réutilisant le pool HTTP partagé de l'app.
 * - Surcharge OTA prioritaire : `priority = -10` permet à n'importe quelle extension `.js` ou `.esx`
 *   mise à jour sur un dépôt (`priority >= 0`) de remplacer immédiatement un hôte cassé sans
 *   recompiler l'application.
 */
object BuiltInExtractors {

    const val FALLBACK_OWNER_NAME = "Intégré (Endless Sea)"
    const val FALLBACK_PRIORITY = -10

    fun all(
        http: ExtensionHttpClient,
        nestedResolver: (suspend (url: String, referer: String?) -> List<VideoLink>)? = null,
    ): List<ExtractorApi> = listOf(
        UqloadExtractor(http),
        DoodStreamExtractor(http),
        VoeExtractor(http),
        FilemoonExtractor(http),
        StreamtapeExtractor(http),
        SibnetExtractor(http),
        SendVidExtractor(http),
        VidmolyExtractor(http),
        VidozaExtractor(http),
        OkRuExtractor(http),
        MultiUpExtractor(http, nestedResolver),
    ) + extraBuiltInExtractors(http) + extendedHostBuiltInExtractors(http)

    internal object JsPacker {
        private val packerHeaderRegex = Regex(
            """eval\(\s*function\(\s*p\s*,\s*a\s*,\s*c\s*,\s*k\s*,\s*e\s*,\s*[dr]\s*\)\s*\{[\s\S]*?\}\s*\(\s*(['"])((?:\\.|(?!\1).)*)\1\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*(['"])((?:\\.|(?!\5).)*)\5\.split\(\s*(['"])\|\7\s*\)""",
            RegexOption.DOT_MATCHES_ALL,
        )

        private val tokenRegex = Regex("""\b\w+\b""")
        private const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

        fun unpackAll(input: String): String {
            if (!input.contains("function(p,a,c,k,e")) return input
            val sb = StringBuilder(input)
            var guard = 0
            packerHeaderRegex.findAll(input).forEach { match ->
                if (guard++ >= 8) return@forEach
                val payload = unescapeJsString(match.groupValues[2])
                val radix = match.groupValues[3].toIntOrNull() ?: return@forEach
                val count = match.groupValues[4].toIntOrNull() ?: return@forEach
                val symtabRaw = unescapeJsString(match.groupValues[6])
                val symtab = symtabRaw.split('|')
                val unpacked = unpack(payload, radix, count, symtab) ?: return@forEach
                sb.append('\n').append(unpacked)
            }
            return sb.toString()
        }

        fun unpack(payload: String, radix: Int, count: Int, symtab: List<String>): String? {
            if (radix !in 2..62 || count < 0 || symtab.isEmpty()) return null
            return tokenRegex.replace(payload) { m ->
                val word = m.value
                val idx = decodeRadix(word, radix)
                if (idx in 0 until count && idx < symtab.size && symtab[idx].isNotEmpty()) {
                    symtab[idx]
                } else {
                    word
                }
            }
        }

        private fun decodeRadix(token: String, radix: Int): Int {
            var acc = 0
            for (ch in token) {
                val digit = ALPHABET.indexOf(ch)
                if (digit < 0 || digit >= radix) return -1
                acc = acc * radix + digit
            }
            return acc
        }

        private fun unescapeJsString(raw: String): String = raw
            .replace("""\'""", "'")
            .replace("""\"""", "\"")
            .replace("""\\""", "\\")
    }

    internal suspend fun getWithHeaders(
        http: ExtensionHttpClient,
        url: String,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): EsResponse? = try {
        val headers = buildMap {
            put("User-Agent", http.userAgent)
            if (!referer.isNullOrBlank()) put("Referer", referer)
            putAll(extraHeaders)
        }
        http.execute(EsRequest(url = url, method = EsRequest.Method.GET, headers = headers))
    } catch (c: kotlinx.coroutines.CancellationException) {
        // Ne pas avaler l'annulation : les timeouts d'extracteur doivent
        // réellement interrompre le travail.
        throw c
    } catch (err: Throwable) {
        EsLog.e(
            "BuiltInExtractor",
            EngineGuards.normalizedHost(url) ?: "hôte inconnu",
            "Requête extracteur échouée",
            err.javaClass.simpleName,
            recoverable = true,
        )
        null
    }

    internal fun normalizeHost(url: String): String? {
        val candidate = if ("://" in url) url else "https://$url"
        return runCatching { URI(candidate).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    }

    internal fun resolveUrl(base: String, rel: String): String {
        val clean = rel.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        if (clean.startsWith("//")) return "https:$clean"
        return runCatching { URI(base).resolve(clean).toString() }.getOrDefault(clean)
    }

    internal fun extractMediaLinks(
        content: String,
        pageUrl: String,
        serverName: String,
        extraHeaders: Map<String, String> = mapOf("Referer" to pageUrl),
    ): List<VideoLink> {
        val expanded = JsPacker.unpackAll(content)
        val subtitles = extractSubtitles(expanded, pageUrl)
        val seenUrls = LinkedHashSet<String>()
        val links = mutableListOf<VideoLink>()

        fun addCandidate(rawUrl: String, qualityHint: String? = null) {
            val cleaned = rawUrl
                .replace("""\/""", "/")
                .replace("&amp;", "&")
                .trim()
                .trim('"', '\'', '\\')
            if (!cleaned.startsWith("http://", true) && !cleaned.startsWith("https://", true) && !cleaned.startsWith("//")) return
            val abs = resolveUrl(pageUrl, cleaned)
            if (isLikelyNonMediaAsset(abs)) return
            if (!seenUrls.add(abs)) return
            val streamType = when {
                abs.contains(".m3u8", true) || abs.contains("/hls/", true) || abs.contains("master.txt", true) -> StreamType.HLS
                abs.contains(".mpd", true) -> StreamType.DASH
                else -> StreamType.DIRECT_FILE
            }
            val quality = inferQuality(abs, qualityHint)
            links += VideoLink(
                url = abs,
                server = serverName,
                quality = quality,
                streamType = streamType,
                headers = extraHeaders,
                subtitles = subtitles,
            )
        }

        // Priority patterns : explicit player sources first
        PLAYER_SOURCE_REGEX.findAll(expanded).forEach { m ->
            val label = m.groups[1]?.value ?: m.groups[3]?.value
            val link = m.groups[2]?.value ?: m.groups[1]?.value ?: return@forEach
            addCandidate(link, label)
        }
        // HLS & MP4 regex fallback
        HLS_URL_REGEX.findAll(expanded).forEach { addCandidate(it.value) }
        MP4_URL_REGEX.findAll(expanded).forEach { addCandidate(it.value) }

        return links
    }

    internal fun extractSubtitles(content: String, pageUrl: String): List<SubtitleTrack> {
        val subs = mutableListOf<SubtitleTrack>()
        val seen = HashSet<String>()
        SUBTITLE_REGEX.findAll(content).forEach { m ->
            val raw = m.value.replace("""\/""", "/")
            val abs = resolveUrl(pageUrl, raw)
            if (seen.add(abs)) {
                val fmt = when {
                    abs.contains(".srt", true) -> SubtitleFormat.SRT
                    abs.contains(".ass", true) || abs.contains(".ssa", true) -> SubtitleFormat.ASS
                    else -> SubtitleFormat.VTT
                }
                subs += SubtitleTrack(url = abs, lang = "und", label = "Sous-titres", format = fmt)
            }
        }
        return subs
    }

    private fun inferQuality(url: String, label: String?): Quality {
        val probe = "${label.orEmpty()} $url".lowercase()
        return when {
            "2160" in probe || "4k" in probe -> Quality.Q4K
            "1080" in probe || "fhd" in probe -> Quality.Q1080
            "720" in probe || "_h." in probe -> Quality.Q720
            "480" in probe || "_n." in probe -> Quality.Q480
            "360" in probe || "_l." in probe -> Quality.Q360
            else -> Quality.UNKNOWN
        }
    }

    private fun isLikelyNonMediaAsset(url: String): Boolean {
        val lower = url.lowercase()
        return lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".png") ||
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") ||
            lower.endsWith(".vtt") || lower.endsWith(".srt") || lower.contains("favicon")
    }

    private val PLAYER_SOURCE_REGEX = Regex(
        """(?:file|src|source|hls|mp4)\s*[:=]\s*["']((?:https?:)?//[^"'\s<>]+\.(?:m3u8|mp4|webm)[^"'\s<>]*)["']|label\s*[:=]\s*["']([^"']+)["'][^}]{0,120}(?:file|src)\s*[:=]\s*["']((?:https?:)?//[^"'\s<>]+)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val HLS_URL_REGEX = Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val MP4_URL_REGEX = Regex("""https?://[^\s"'<>\\]+\.(?:mp4|webm)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val SUBTITLE_REGEX = Regex("""https?://[^\s"'<>\\]+\.(?:vtt|srt|ass)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)

    // -------------------------------------------------------------------------
    // Host Extractors
    // -------------------------------------------------------------------------

    internal class UqloadExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Uqload"
        override val mainUrl = "https://uqload.net"
        override val hosts = listOf("uqload.net", "uqload.cx", "uqload.ws", "uqload.io", "uqload.to", "uqload.co", "uqload.com", "uqload.vc")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("uqload.") || ".uqload." in h
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val headers = mapOf("Referer" to res.finalUrl.ifBlank { url }, "User-Agent" to http.userAgent)
            val links = extractMediaLinks(res.body, res.finalUrl.ifBlank { url }, name, headers)
            links.forEach(callback)
            return links
        }
    }

    internal class DoodStreamExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "DoodStream"
        override val mainUrl = "https://dood.yt"
        override val hosts = listOf(
            "dood.yt", "dood.to", "dood.so", "dood.la", "dood.ws", "dood.re", "dood.sh", "dood.watch", "dood.wf",
            "do7go.com", "ds2play.com", "ds2video.com", "d000d.com", "d0000d.com", "doodstream.com", "myvidplay.com",
        )
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("dood.") || h.startsWith("doodstream.") || h.startsWith("doodapi.") ||
                super.matchesUrl(url)
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val pageRes = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val finalPage = pageRes.finalUrl.ifBlank { url }
            val uri = runCatching { URI(finalPage) }.getOrNull() ?: return emptyList()
            val origin = "${uri.scheme ?: "https"}://${uri.host}"

            val passMatch = PASS_MD5_REGEX.find(pageRes.body)
                ?: return extractMediaLinks(pageRes.body, finalPage, name, mapOf("Referer" to finalPage))
            val passPath = passMatch.groupValues[1]
            val token = TOKEN_REGEX.find(pageRes.body)?.groupValues?.getOrNull(1)
                ?: passPath.substringAfterLast('/')

            val md5Res = getWithHeaders(http, "$origin$passPath", finalPage) ?: return emptyList()
            val streamPrefix = md5Res.body.trim()
            if (!streamPrefix.startsWith("http")) return emptyList()

            val randomPad = buildString(10) {
                val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
                repeat(10) { append(chars[Random.nextInt(chars.length)]) }
            }
            val directUrl = "$streamPrefix$randomPad?token=$token&expiry=${System.currentTimeMillis()}"
            val link = VideoLink(
                url = directUrl,
                server = name,
                quality = Quality.UNKNOWN,
                streamType = StreamType.DIRECT_FILE,
                headers = mapOf("Referer" to origin, "User-Agent" to http.userAgent),
            )
            callback(link)
            return listOf(link)
        }

        private companion object {
            val PASS_MD5_REGEX = Regex("""['"](/pass_md5/[^'"]+)['"]""")
            val TOKEN_REGEX = Regex("""\btoken=([A-Za-z0-9_-]+)""")
        }
    }

    internal class VoeExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Voe"
        override val mainUrl = "https://voe.sx"
        override val hosts = listOf(
            "voe.sx", "voe.to", "voe.bar", "voe-unblock.net",
            "audinifer.com", "alejandro.com", "lauradaydo.com", "dianaavoidthey.com",
            // Domaines jetables releves sur Anime-Sama. Cette liste ne peut pas
            // suivre : VOE en change au fil des semaines. C'est le suivi de
            // redirection du registre (§saut-js) qui rattrape les suivants ;
            // ces entrees evitent juste un aller-retour reseau pour ceux-la.
            "jeremyparticipantanything.com", "juliaeachsomeone.com", "allisonargueworker.com",
            "teresapoliticallearn.com", "megankiddifference.com", "derricknationtop.com",
            "jamespatterncamera.com", "shanelocaldog.com", "susanexpectcare.com",
            "claireguessthousand.com", "shannoncoldalready.com",
        )
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("voe.") || super.matchesUrl(url)
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            var res = getWithHeaders(http, url, referer) ?: return emptyList()
            val redirect = REDIRECT_REGEX.find(res.body)?.groupValues?.getOrNull(1)
            if (!redirect.isNullOrBlank() && redirect.startsWith("http")) {
                res = getWithHeaders(http, redirect, res.finalUrl) ?: res
            }
            val pageUrl = res.finalUrl.ifBlank { url }
            val links = mutableListOf<VideoLink>()

            // Direct base64 sources['hls'] or prompt / atob literal
            B64_HLS_REGEX.find(res.body)?.groupValues?.getOrNull(1)?.let { b64 ->
                runCatching { String(Base64.getDecoder().decode(b64), Charsets.UTF_8) }.getOrNull()
                    ?.takeIf { it.startsWith("http") }
                    ?.let { decodedUrl ->
                        links += VideoLink(
                            url = decodedUrl,
                            server = name,
                            quality = Quality.UNKNOWN,
                            streamType = if (".m3u8" in decodedUrl) StreamType.HLS else StreamType.DIRECT_FILE,
                            headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent),
                        )
                    }
            }
            if (links.isEmpty()) {
                links += extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
            }
            links.forEach(callback)
            return links
        }

        private companion object {
            val REDIRECT_REGEX = Regex("""window\.location\.href\s*=\s*['"](https?://[^'"]+)['"]""")
            val B64_HLS_REGEX = Regex("""['"]hls['"]\s*:\s*['"]([A-Za-z0-9+/=]{24,})['"]""")
        }
    }

    internal class FilemoonExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Filemoon"
        override val mainUrl = "https://filemoon.sx"
        override val hosts = listOf("filemoon.sx", "filemoon.to", "filemoon.in", "filemoon.nl", "moonplayer.io", "kerapoxy.cc", "f16px.com", "bysebuho.com")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("filemoon.") || h.startsWith("moonplayer.") || super.matchesUrl(url)
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { url }
            var body = res.body
            // Filemoon wrapper often embeds a nested iframe
            val iframeSrc = Jsoup.parse(body, pageUrl).selectFirst("iframe[src]")?.absUrl("src")
            if (!iframeSrc.isNullOrBlank() && iframeSrc != pageUrl) {
                getWithHeaders(http, iframeSrc, pageUrl)?.body?.let { body = "$body\n$it" }
            }
            val links = extractMediaLinks(body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
            links.flatMap { it.subtitles }.distinctBy { it.url }.forEach(subtitleCallback)
            links.forEach(callback)
            return links
        }
    }

    internal class StreamtapeExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Streamtape"
        override val mainUrl = "https://streamtape.com"
        override val hosts = listOf("streamtape.com", "streamtape.to", "streamtape.net", "streamtape.xyz", "stapadblockuser.xyz", "streamta.pe")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("streamtape.") || h.startsWith("streamta.") || h.startsWith("stapadblockuser.")
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val expr = BOTLINK_REGEX.find(res.body)?.groupValues?.getOrNull(1) ?: return emptyList()
            val assembled = evaluateStringConcat(expr) ?: return emptyList()
            val clean = if (assembled.startsWith("//")) "https:$assembled"
            else if (assembled.startsWith("http")) assembled
            else "https://${assembled.trimStart('/')}"
            val finalLink = if ("&stream=1" in clean) clean else "$clean&stream=1"
            val link = VideoLink(
                url = finalLink,
                server = name,
                quality = Quality.UNKNOWN,
                streamType = StreamType.DIRECT_FILE,
                headers = mapOf("Referer" to res.finalUrl.ifBlank { url }, "User-Agent" to http.userAgent),
            )
            callback(link)
            return listOf(link)
        }

        internal fun evaluateStringConcat(expr: String): String? {
            val parts = CONCAT_PART_REGEX.findAll(expr).toList()
            if (parts.isEmpty()) return null
            val out = StringBuilder()
            for (part in parts) {
                val str = part.groups[1]?.value ?: part.groups[2]?.value ?: continue
                val sub = part.groups[3]?.value?.toIntOrNull()
                out.append(if (sub != null && sub in 0..str.length) str.substring(sub) else str)
            }
            return out.toString().takeIf { it.isNotBlank() }
        }

        private companion object {
            val BOTLINK_REGEX = Regex(
                """getElementById\(['"](?:no)?robotlink['"]\)\.innerHTML\s*=\s*([^;\n]+)""",
            )
            val CONCAT_PART_REGEX = Regex(
                """(?:\(\s*['"]([^'"]*)['"]\s*\)|['"]([^'"]*)['"])(?:\s*\.substring\(\s*(\d+)\s*\))?""",
            )
        }
    }

    internal class SibnetExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Sibnet"
        override val mainUrl = "https://video.sibnet.ru"
        override val hosts = listOf("video.sibnet.ru", "sibnet.ru")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { url }
            val src = PLAYER_SRC_REGEX.find(res.body)?.groupValues?.getOrNull(1) ?: return emptyList()
            val abs = resolveUrl(pageUrl, src)
            val link = VideoLink(
                url = abs,
                server = name,
                quality = Quality.UNKNOWN,
                streamType = if (".m3u8" in abs) StreamType.HLS else StreamType.DIRECT_FILE,
                headers = mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent),
            )
            callback(link)
            return listOf(link)
        }

        private companion object {
            val PLAYER_SRC_REGEX = Regex("""player\.src\(\s*\[\s*\{\s*src\s*:\s*['"]([^'"]+)['"]""")
        }
    }

    internal class SendVidExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "SendVid"
        override val mainUrl = "https://sendvid.com"
        override val hosts = listOf("sendvid.com")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = false

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer) ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { url }
            val src = Jsoup.parse(res.body, pageUrl).selectFirst("source#video_source[src], video source[src]")?.absUrl("src")
                ?.takeIf { it.isNotBlank() }
                ?: VAR_SOURCE_REGEX.find(res.body)?.groupValues?.getOrNull(1)
                ?: return emptyList()
            val abs = resolveUrl(pageUrl, src)
            val link = VideoLink(
                url = abs,
                server = name,
                quality = Quality.UNKNOWN,
                streamType = if (".m3u8" in abs) StreamType.HLS else StreamType.DIRECT_FILE,
                headers = mapOf("Referer" to pageUrl),
            )
            callback(link)
            return listOf(link)
        }

        private companion object {
            val VAR_SOURCE_REGEX = Regex("""video_source\s*=\s*['"]([^'"]+)['"]""")
        }
    }

    internal class VidmolyExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Vidmoly"
        override val mainUrl = "https://vidmoly.to"
        override val hosts = listOf("vidmoly.to", "vidmoly.me", "vidmoly.net")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("vidmoly.")
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val normalized = url.replace("/w/", "/embed-")
            val res = getWithHeaders(http, normalized, referer ?: "https://vidmoly.to/") ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { normalized }
            val links = extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl, "User-Agent" to http.userAgent))
            links.forEach(callback)
            return links
        }
    }

    internal class VidozaExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "Vidoza"
        override val mainUrl = "https://vidoza.net"
        override val hosts = listOf("vidoza.net", "vidoza.co", "videzz.net")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h.startsWith("vidoza.") || h.startsWith("videzz.")
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: url) ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { url }
            val links = extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl))
            links.forEach(callback)
            return links
        }
    }

    internal class OkRuExtractor(private val http: ExtensionHttpClient) : ExtractorApi() {
        override val name = "OkRu"
        override val mainUrl = "https://ok.ru"
        override val hosts = listOf("ok.ru", "odnoklassniki.ru")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer ?: "https://ok.ru/") ?: return emptyList()
            val dataOptions = Jsoup.parse(res.body, res.finalUrl.ifBlank { url })
                .selectFirst("[data-options]")?.attr("data-options")
                ?: return emptyList()
            val root = runCatching { json.parseToJsonElement(dataOptions).jsonObject }.getOrNull() ?: return emptyList()
            val metaRaw = root["flashvars"]?.jsonObject?.get("metadata")?.jsonPrimitive?.content ?: return emptyList()
            val meta = runCatching { json.parseToJsonElement(metaRaw).jsonObject }.getOrNull() ?: return emptyList()
            val hlsUrl = meta["hlsManifestUrl"]?.jsonPrimitive?.content
            val links = buildList {
                if (!hlsUrl.isNullOrBlank()) {
                    add(
                        VideoLink(
                            url = hlsUrl,
                            streamType = StreamType.HLS,
                            quality = Quality.UNKNOWN,
                            server = name,
                            headers = mapOf("Referer" to "https://ok.ru/"),
                        ),
                    )
                }
                meta["videos"]?.jsonArray?.forEach { el ->
                    val vo = runCatching { el.jsonObject }.getOrNull() ?: return@forEach
                    val vUrl = vo["url"]?.jsonPrimitive?.content ?: return@forEach
                    val qName = vo["name"]?.jsonPrimitive?.content?.lowercase().orEmpty()
                    val q = when (qName) {
                        "full", "1080" -> Quality.Q1080
                        "hd", "720" -> Quality.Q720
                        "sd", "480" -> Quality.Q480
                        "low", "360" -> Quality.Q360
                        else -> Quality.UNKNOWN
                    }
                    add(
                        VideoLink(
                            url = vUrl,
                            streamType = StreamType.DIRECT_FILE,
                            quality = q,
                            server = name,
                            headers = mapOf("Referer" to "https://ok.ru/"),
                        ),
                    )
                }
            }
            links.forEach(callback)
            return links
        }

        private companion object {
            val json = Json { ignoreUnknownKeys = true; isLenient = true }
        }
    }

    internal class MultiUpExtractor(
        private val http: ExtensionHttpClient,
        private val nestedResolver: (suspend (url: String, referer: String?) -> List<VideoLink>)?,
    ) : ExtractorApi() {
        override val name = "MultiUp"
        override val mainUrl = "https://multiup.io"
        override val hosts = listOf("multiup.io", "multiup.us", "1.multiup.us", "multiup.org")
        override val priority = FALLBACK_PRIORITY
        override val requiresReferer = true

        override fun matchesUrl(url: String): Boolean {
            val h = normalizeHost(url) ?: return false
            return h == "multiup.io" || h == "multiup.us" || h == "multiup.org" || ".multiup." in h
        }

        override suspend fun getUrl(
            url: String,
            referer: String?,
            subtitleCallback: (SubtitleTrack) -> Unit,
            callback: (VideoLink) -> Unit,
        ): List<VideoLink> {
            val res = getWithHeaders(http, url, referer) ?: return emptyList()
            val pageUrl = res.finalUrl.ifBlank { url }
            val direct = extractMediaLinks(res.body, pageUrl, name, mapOf("Referer" to pageUrl))
            if (direct.isNotEmpty()) {
                direct.forEach(callback)
                return direct
            }
            val resolver = nestedResolver ?: return emptyList()
            val doc = Jsoup.parse(res.body, pageUrl)
            val mirrors = doc.select("iframe[src], button[link], a[href]")
                .mapNotNull { el ->
                    el.attr("link").takeIf { it.startsWith("http") }
                        ?: el.absUrl("src").takeIf { it.startsWith("http") }
                        ?: el.absUrl("href").takeIf { it.startsWith("http") }
                }
                .distinct()
                .filterNot { matchesUrl(it) }
                .take(4)
            for (mirror in mirrors) {
                val resolved = runCatching { resolver(mirror, pageUrl) }.getOrDefault(emptyList())
                if (resolved.isNotEmpty()) {
                    resolved.forEach(callback)
                    return resolved
                }
            }
            return emptyList()
        }
    }
}
