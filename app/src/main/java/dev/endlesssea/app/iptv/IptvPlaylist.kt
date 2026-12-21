package dev.endlesssea.app.iptv

import dev.endlesssea.core.diag.EsLog
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class IptvChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val logoUrl: String = "",
    val tvgId: String = "",
)

data class EpgProgram(
    val channelId: String,
    val title: String,
    val startMs: Long,
    val stopMs: Long,
    val description: String = "",
)

data class EpgNowNext(
    val current: EpgProgram? = null,
    val next: EpgProgram? = null,
)

data class XtreamCredentials(
    val serverUrl: String,
    val username: String,
    val password: String,
)

/**
 * Analyseur de listes IPTV M3U (HTTP/HTTPS, UDP, RTP, RTSP) avec support
 * `tvg-logo`, `tvg-id`, auto-détection d'URL XMLTV (`url-tvg`) et EPG.
 */
object IptvPlaylist {
    fun parse(text: String): List<IptvChannel> {
        val out = mutableListOf<IptvChannel>()
        var name = "Chaîne"
        var group = ""
        var logo = ""
        var tvgId = ""
        text.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                group = GROUP.find(line)?.groupValues?.getOrNull(1).orEmpty()
                logo = TVG_LOGO.find(line)?.groupValues?.getOrNull(1).orEmpty()
                tvgId = TVG_ID.find(line)?.groupValues?.getOrNull(1).orEmpty()
                name = extinfName(line)
            } else if (!line.startsWith("#") && playable(line)) {
                out += IptvChannel(
                    name = name,
                    url = line,
                    group = group,
                    logoUrl = logo,
                    tvgId = tvgId,
                )
                name = "Chaîne"
                group = ""
                logo = ""
                tvgId = ""
            }
        }
        return out
    }

    /** Extrait une URL XMLTV déclarée sur l'en-tête `#EXTM3U url-tvg="..."` si présente. */
    fun extractEpgUrl(m3uText: String): String? {
        val header = m3uText.lineSequence().firstOrNull { it.trimStart().startsWith("#EXTM3U", ignoreCase = true) }
            ?: return null
        return HEADER_EPG.find(header)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    /** Protocoles pris en charge : HTTP/HTTPS (HLS, MPEG-TS) ainsi que UDP, RTP et RTSP. */
    fun playable(url: String): Boolean {
        val value = url.trim().lowercase()
        return value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("udp://") ||
            value.startsWith("rtp://") ||
            value.startsWith("rtsp://")
    }

    fun protocolTag(url: String): String {
        val value = url.trim().lowercase()
        return when {
            value.startsWith("udp://") -> "UDP"
            value.startsWith("rtp://") -> "RTP"
            value.startsWith("rtsp://") -> "RTSP"
            ".m3u8" in value -> "HLS"
            else -> "HTTP"
        }
    }

    private val GROUP = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val TVG_LOGO = Regex("""tvg-logo="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val TVG_ID = Regex("""tvg-id="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val HEADER_EPG = Regex("""(?:url-tvg|x-tvg-url)="([^"]*)"""", RegexOption.IGNORE_CASE)
}

/**
 * Parseur XMLTV léger pour le guide des programmes TV (EPG).
 */
object XmltvParser {

    fun parse(xml: String): Map<String, List<EpgProgram>> {
        if (xml.isBlank()) return emptyMap()
        val programsByChannel = linkedMapOf<String, MutableList<EpgProgram>>()
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            var activeChannel = ""
            var activeStart = 0L
            var activeStop = 0L
            var activeTitle = ""
            var activeDesc = ""
            var inProgramme = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                        "programme" -> {
                            inProgramme = true
                            activeChannel = parser.getAttributeValue(null, "channel").orEmpty().trim()
                            activeStart = parseXmltvTime(parser.getAttributeValue(null, "start").orEmpty())
                            activeStop = parseXmltvTime(parser.getAttributeValue(null, "stop").orEmpty())
                            activeTitle = ""
                            activeDesc = ""
                        }
                        "title" -> if (inProgramme && activeTitle.isBlank()) {
                            activeTitle = parser.nextText().trim()
                        }
                        "desc" -> if (inProgramme && activeDesc.isBlank()) {
                            activeDesc = parser.nextText().trim()
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name.equals("programme", ignoreCase = true) && inProgramme) {
                        inProgramme = false
                        if (activeChannel.isNotBlank() && activeTitle.isNotBlank() && activeStart > 0L) {
                            val key = normalizeKey(activeChannel)
                            programsByChannel.getOrPut(key) { mutableListOf() } += EpgProgram(
                                channelId = activeChannel,
                                title = activeTitle,
                                startMs = activeStart,
                                stopMs = if (activeStop > activeStart) activeStop else activeStart + 3_600_000L,
                                description = activeDesc,
                            )
                        }
                    }
                }
                event = parser.next()
            }
        }.onFailure { err ->
            EsLog.w("IPTV", "XmltvParser", "Analyse XMLTV partielle/échouée", err.javaClass.simpleName)
        }
        return programsByChannel.mapValues { (_, list) -> list.sortedBy { it.startMs } }
    }

    fun currentAndNext(
        epg: Map<String, List<EpgProgram>>,
        channel: IptvChannel,
        nowMs: Long = System.currentTimeMillis(),
    ): EpgNowNext {
        if (epg.isEmpty()) return EpgNowNext()
        val list = channel.tvgId.takeIf { it.isNotBlank() }?.let { epg[normalizeKey(it)] }
            ?: epg[normalizeKey(channel.name)]
            ?: return EpgNowNext()
        val current = list.firstOrNull { nowMs in it.startMs until it.stopMs }
        val next = list.firstOrNull { it.startMs >= (current?.stopMs ?: nowMs) }
        return EpgNowNext(current = current, next = next)
    }

    internal fun parseXmltvTime(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.length < 14) return 0L
        val digits = cleaned.take(14)
        val tzPart = cleaned.drop(14).trim().replace(":", "")
        val sdf = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(
                when {
                    tzPart.matches(Regex("[+-]\\d{4}")) -> "GMT$tzPart"
                    else -> "UTC"
                },
            )
        }
        return runCatching { sdf.parse(digits)?.time ?: 0L }.getOrDefault(0L)
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT)
}

/**
 * Client Xtream Codes (`player_api.php`) — récupère les chaînes live et catégories
 * sans jamais enregistrer les identifiants en clair dans les journaux.
 */
object XtreamCodesClient {

    fun fetchLiveChannels(
        http: OkHttpClient,
        creds: XtreamCredentials,
    ): Result<List<IptvChannel>> = runCatching {
        val base = creds.serverUrl.trim().trimEnd('/')
        require(base.startsWith("http://", true) || base.startsWith("https://", true)) {
            "URL serveur Xtream invalide (http:// ou https:// requis)"
        }
        require(creds.username.isNotBlank() && creds.password.isNotBlank()) {
            "Identifiant et mot de passe Xtream requis"
        }
        val userEnc = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val passEnc = URLEncoder.encode(creds.password, "UTF-8")

        // 1. Auth + catégories live (optionnel)
        val catUrl = "$base/player_api.php?username=$userEnc&password=$passEnc&action=get_live_categories"
        val categories = runCatching {
            http.newCall(Request.Builder().url(catUrl).header("User-Agent", "EndlessSea").build()).execute().use { res ->
                if (!res.isSuccessful) emptyMap()
                else parseCategoriesJson(res.body?.string().orEmpty())
            }
        }.getOrDefault(emptyMap())

        // 2. Flux live
        val streamsUrl = "$base/player_api.php?username=$userEnc&password=$passEnc&action=get_live_streams"
        val body = http.newCall(Request.Builder().url(streamsUrl).header("User-Agent", "EndlessSea").build()).execute().use { res ->
            if (!res.isSuccessful) error("Serveur Xtream HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val channels = parseLiveStreamsJson(base, creds, body, categories)
        if (channels.isEmpty()) error("Aucune chaîne live renvoyée par ce compte Xtream.")
        channels
    }.onFailure { err ->
        EsLog.w("IPTV", "XtreamCodes", "Échec connexion Xtream", err.javaClass.simpleName)
    }

    internal fun parseCategoriesJson(raw: String): Map<String, String> = runCatching {
        val arr = JSONArray(raw)
        buildMap {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("category_id").trim()
                val name = obj.optString("category_name").trim()
                if (id.isNotBlank() && name.isNotBlank()) put(id, name)
            }
        }
    }.getOrDefault(emptyMap())

    internal fun parseLiveStreamsJson(
        serverBase: String,
        creds: XtreamCredentials,
        raw: String,
        categories: Map<String, String> = emptyMap(),
    ): List<IptvChannel> {
        val trimmed = raw.trim()
        // Un serveur Xtream repond soit par un TABLEAU de chaines, soit par
        // un OBJET decrivant le compte. L'ancien code ne traitait l'objet
        // que pour en extraire un refus d'authentification, puis appelait
        // JSONArray(trimmed) dans tous les cas : un compte parfaitement
        // actif, ou une reponse sans « user_info », provoquait donc une
        // JSONException au lieu d'un message. Le plantage frappait les
        // comptes valides, ce qui rendait la cause tres difficile a deviner.
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                val authStatus = obj.optJSONObject("user_info")?.optString("status").orEmpty()
                if (authStatus.isNotBlank() && !authStatus.equals("Active", true)) {
                    error("Compte Xtream inactif ($authStatus)")
                }
                // Certains serveurs enveloppent la liste. On la cherche aux
                // emplacements connus avant d'abandonner.
                obj.optJSONArray("available_channels")
                    ?: obj.optJSONArray("streams")
                    ?: obj.optJSONArray("data")
                    ?: error(
                        "Le serveur Xtream a repondu par une description de compte, " +
                            "pas par une liste de chaines. Verifiez l'adresse et les identifiants.",
                    )
            }
            else -> error("Reponse Xtream illisible : ni liste de chaines ni description de compte.")
        }
        val cleanBase = serverBase.trim().trimEnd('/')
        val userEnc = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val passEnc = URLEncoder.encode(creds.password, "UTF-8")
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val streamId = o.optInt("stream_id", -1).takeIf { it > 0 } ?: continue
                val name = o.optString("name").trim().ifBlank { "Chaîne #$streamId" }
                val catId = o.optString("category_id").trim()
                val group = categories[catId] ?: o.optString("category_name").trim()
                val logo = o.optString("stream_icon").trim()
                val epgId = o.optString("epg_channel_id").trim()
                val url = "$cleanBase/live/$userEnc/$passEnc/$streamId.m3u8"
                add(IptvChannel(name = name, url = url, group = group, logoUrl = logo, tvgId = epgId))
            }
        }
    }
}
