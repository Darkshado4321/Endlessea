package dev.endlesssea.app.iptv

import dev.endlesssea.core.net.readBoundedText
import dev.endlesssea.core.diag.DiagnosticRedactor
import dev.endlesssea.core.diag.EsLog
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.TimeUnit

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
) {
    /** Fraction écoulée à [nowMs], bornée 0..1 (barre now/next). */
    fun progressAt(nowMs: Long): Float {
        val span = stopMs - startMs
        if (span <= 0L) return 0f
        return ((nowMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}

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
 * Plafonds des surfaces IPTV existantes. Une liste/un EPG viennent de
 * l'utilisateur, mais l'hôte qui les sert peut être cassé ou hostile :
 * sans borne, un corps de plusieurs centaines de Mio épuisait la
 * mémoire avant même l'analyse. Les plafonds sont larges (une vraie
 * liste de 20 000 chaînes et un XMLTV de 120 000 programmes passent).
 */
object IptvLimits {
    const val MAX_CHANNELS = 20_000
    const val MAX_PROGRAMS = 120_000
    const val MAX_PROGRAMS_PER_CHANNEL = 5_000
    const val MAX_LINE_CHARS = 16_384
    const val M3U_MAX_BYTES = 16L * 1024 * 1024
    const val EPG_MAX_BYTES = 64L * 1024 * 1024
    const val XTREAM_STREAMS_MAX_BYTES = 32L * 1024 * 1024
    const val XTREAM_CATEGORIES_MAX_BYTES = 4L * 1024 * 1024
    const val MAX_PROGRAM_DURATION_MS = 24L * 60 * 60 * 1000
}

/**
 * Analyseur de listes IPTV M3U (HTTP/HTTPS, UDP, RTP, RTSP) avec support
 * `tvg-logo`, `tvg-id`, auto-détection d'URL XMLTV (`url-tvg`) et EPG.
 */
object IptvPlaylist {

    // §optimisation-vitesse : Regex pré-compilés une fois. [normalizeKey]
    // est appelé en boucle au parsing de la playlist (une fois par chaîne).
    private val reCombiningMarksIptv = Regex("""\p{Mn}+""")
    private val reNonAlphaNumIptv = Regex("""[^a-z0-9]+""")

    fun parse(text: String): List<IptvChannel> {
        val out = mutableListOf<IptvChannel>()
        // Doublons exacts nom+URL : ils faisaient planter la LazyColumn
        // (clé dupliquée) et n'apportent rien à l'utilisateur.
        val seen = HashSet<String>()
        var name = "Chaîne"
        var group = ""
        var logo = ""
        var tvgId = ""
        var tvgName = ""
        for (raw in text.lineSequence()) {
            if (out.size >= IptvLimits.MAX_CHANNELS) break
            if (raw.length > IptvLimits.MAX_LINE_CHARS) continue
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                group = attr(GROUP, line)
                logo = attr(TVG_LOGO, line)
                tvgId = attr(TVG_ID, line)
                tvgName = attr(TVG_NAME, line)
                name = extinfName(line)
            } else if (!line.startsWith("#") && playable(line)) {
                val displayName = when {
                    name != "Chaîne" -> name
                    tvgName.isNotBlank() -> tvgName
                    else -> name
                }.take(200)
                val channel = IptvChannel(
                    name = displayName,
                    url = line,
                    group = group.take(120),
                    // Un logo non http(s) ne doit pas partir dans Coil.
                    logoUrl = logo.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                        ?.take(2_048).orEmpty(),
                    tvgId = tvgId.take(200),
                )
                if (seen.add("${channel.name}|${channel.url}")) out += channel
                name = "Chaîne"
                group = ""
                logo = ""
                tvgId = ""
                tvgName = ""
            }
        }
        return out
    }

    private fun attr(regex: Regex, line: String): String =
        regex.find(line)?.let { it.groupValues.getOrNull(1)?.takeIf { v -> v.isNotEmpty() } ?: it.groupValues.getOrNull(2) }
            .orEmpty().trim()

    /** Extrait une URL XMLTV déclarée sur l'en-tête `#EXTM3U url-tvg="..."` si présente. */
    fun extractEpgUrl(m3uText: String): String? {
        val header = m3uText.lineSequence()
            .firstOrNull { it.trimStart().removePrefix("\uFEFF").startsWith("#EXTM3U", ignoreCase = true) }
            ?: return null
        val raw = HEADER_EPG.find(header)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        // Certaines listes déclarent plusieurs URL séparées par virgule/espace.
        return raw.split(',', ' ', ';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("http://", true) || it.startsWith("https://", true) }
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
            ".m3u8" in value.substringBefore('?') -> "HLS"
            else -> "HTTP"
        }
    }

    // Attributs à guillemets doubles ou simples (les deux existent en M3U réel).
    private val GROUP = Regex("""group-title=(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val TVG_LOGO = Regex("""tvg-logo=(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val TVG_ID = Regex("""tvg-id=(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val TVG_NAME = Regex("""tvg-name=(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    private val HEADER_EPG = Regex("""(?:url-tvg|x-tvg-url)="([^"]*)"""", RegexOption.IGNORE_CASE)
}

/** Résultat XMLTV : programmes + erreur visible éventuelle (jamais silencieuse). */
data class XmltvResult(
    val programs: Map<String, List<EpgProgram>> = emptyMap(),
    val error: String? = null,
    val truncated: Boolean = false,
)

/**
 * Parseur XMLTV léger pour le guide des programmes TV (EPG).
 */
object XmltvParser {

    fun parse(xml: String): Map<String, List<EpgProgram>> = parseResult(xml).programs

    fun parseResult(xml: String): XmltvResult {
        if (xml.isBlank()) return XmltvResult(error = "Guide TV vide.")
        val programsByChannel = linkedMapOf<String, MutableList<EpgProgram>>()
        val seen = HashSet<String>()
        var total = 0
        var truncated = false
        var failure: String? = null
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            // Pas de DTD/entités externes : un XMLTV n'en a pas besoin et
            // c'est la porte d'entrée classique des XXE/billion-laughs.
            runCatching { factory.isNamespaceAware = false }
            val parser = factory.newPullParser()
            runCatching {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            }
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
                            activeChannel = parser.getAttributeValue(null, "channel").orEmpty().trim().take(200)
                            activeStart = parseXmltvTime(parser.getAttributeValue(null, "start").orEmpty())
                            activeStop = parseXmltvTime(parser.getAttributeValue(null, "stop").orEmpty())
                            activeTitle = ""
                            activeDesc = ""
                        }
                        "title" -> if (inProgramme && activeTitle.isBlank()) {
                            activeTitle = parser.nextText().trim().take(200)
                        }
                        "desc" -> if (inProgramme && activeDesc.isBlank()) {
                            activeDesc = parser.nextText().trim().take(1_000)
                        }
                    }
                    XmlPullParser.END_TAG -> if (parser.name.equals("programme", ignoreCase = true) && inProgramme) {
                        inProgramme = false
                        if (activeChannel.isNotBlank() && activeTitle.isNotBlank() && activeStart > 0L) {
                            val stop = when {
                                activeStop <= activeStart -> activeStart + 3_600_000L
                                // Une fin aberrante (ex. +30 jours) figerait
                                // ce programme en « en cours » pour toujours.
                                activeStop - activeStart > IptvLimits.MAX_PROGRAM_DURATION_MS ->
                                    activeStart + IptvLimits.MAX_PROGRAM_DURATION_MS
                                else -> activeStop
                            }
                            val key = normalizeKey(activeChannel)
                            val list = programsByChannel.getOrPut(key) { mutableListOf() }
                            when {
                                total >= IptvLimits.MAX_PROGRAMS -> truncated = true
                                list.size >= IptvLimits.MAX_PROGRAMS_PER_CHANNEL -> truncated = true
                                seen.add("$key|$activeStart|$activeTitle") -> {
                                    list += EpgProgram(
                                        channelId = activeChannel,
                                        title = activeTitle,
                                        startMs = activeStart,
                                        stopMs = stop,
                                        description = activeDesc,
                                    )
                                    total++
                                }
                            }
                        }
                    }
                }
                if (total >= IptvLimits.MAX_PROGRAMS) {
                    truncated = true
                    break
                }
                event = parser.next()
            }
        }.onFailure { err ->
            // Analyse partielle conservée, mais dite : avant, un EPG
            // illisible donnait simplement « pas de guide », sans cause.
            failure = DiagnosticRedactor.redactMessage(err.message ?: err.javaClass.simpleName)
            EsLog.w("IPTV", "XmltvParser", "Analyse XMLTV partielle/échouée", err.javaClass.simpleName)
        }
        val programs = programsByChannel.mapValues { (_, list) -> list.sortedBy { it.startMs } }
        return XmltvResult(
            programs = programs,
            error = when {
                failure != null && programs.isEmpty() -> "Guide TV illisible : $failure"
                failure != null -> "Guide TV partiellement lu : $failure"
                programs.isEmpty() -> "Guide TV sans programme reconnu."
                else -> null
            },
            truncated = truncated,
        )
    }

    private fun programsFor(
        epg: Map<String, List<EpgProgram>>,
        channel: IptvChannel,
    ): List<EpgProgram>? =
        channel.tvgId.takeIf { it.isNotBlank() }?.let { epg[normalizeKey(it)] }
            ?: epg[normalizeKey(channel.name)]

    fun currentAndNext(
        epg: Map<String, List<EpgProgram>>,
        channel: IptvChannel,
        nowMs: Long = System.currentTimeMillis(),
    ): EpgNowNext {
        if (epg.isEmpty()) return EpgNowNext()
        val list = programsFor(epg, channel) ?: return EpgNowNext()
        // Chevauchements réels dans les XMLTV : le programme « en cours »
        // est celui qui a commencé le plus récemment, et « à suivre » le
        // premier qui commence après maintenant — même s'il commence
        // avant la fin théorique du programme en cours. L'ancien code
        // exigeait start >= fin du courant et sautait ce programme.
        val current = list.filter { nowMs in it.startMs until it.stopMs }
            .maxByOrNull { it.startMs }
        val next = list.firstOrNull { it.startMs > nowMs && it !== current }
        return EpgNowNext(current = current, next = next)
    }

    /**
     * Programmes à venir d'une chaîne (liste dépliée sous la chaîne).
     * Ce n'est pas la grille EPG complète d'ES-185 (non amorcée, hors
     * périmètre) : seulement les données déjà chargées, bornées.
     */
    fun upcoming(
        epg: Map<String, List<EpgProgram>>,
        channel: IptvChannel,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 6,
    ): List<EpgProgram> {
        if (epg.isEmpty() || limit <= 0) return emptyList()
        val list = programsFor(epg, channel) ?: return emptyList()
        val nowNext = currentAndNext(epg, channel, nowMs)
        return list.filter { it.stopMs > nowMs && it !== nowNext.current }
            .take(limit.coerceAtMost(24))
    }

    private val XMLTV_TIME = Regex(
        """^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?(?:\.\d+)?\s*(Z|[+-]\d{2}:?\d{2})?$""",
    )

    /**
     * Horodatage XMLTV strict. L'ancien SimpleDateFormat indulgent
     * acceptait mois 13 / jour 40 en les « reportant », rejetait les
     * secondes fractionnaires (retombait en UTC) et les formes sans
     * secondes. Ici : date invalide = 0 (programme écarté), fuseau
     * validé (≤ 14 h), `Z` et `+01:00` acceptés.
     */
    internal fun parseXmltvTime(raw: String): Long {
        val match = XMLTV_TIME.matchEntire(raw.trim()) ?: return 0L
        val (year, month, day, hour, minute, second, zone) = match.destructured
        val offset = when {
            zone.isBlank() -> ZoneOffset.UTC
            zone.equals("Z", ignoreCase = true) -> ZoneOffset.UTC
            else -> {
                val sign = if (zone.startsWith("-")) -1 else 1
                val digits = zone.drop(1).replace(":", "")
                val offHours = digits.take(2).toIntOrNull() ?: return 0L
                val offMinutes = digits.drop(2).toIntOrNull() ?: return 0L
                if (offMinutes > 59 || offHours > 14 || (offHours == 14 && offMinutes > 0)) return 0L
                ZoneOffset.ofHoursMinutes(sign * offHours, sign * offMinutes)
            }
        }
        return runCatching {
            LocalDateTime.of(
                year.toInt(), month.toInt(), day.toInt(),
                hour.toInt(), minute.toInt(), second.ifBlank { "0" }.toInt(),
            ).toInstant(offset).toEpochMilli()
        }.getOrDefault(0L)
    }

    /**
     * Clé d'appariement chaîne ↔ EPG : casse, accents, ponctuation et
     * suffixe de qualité ignorés (« TF1 HD », « tf1.fr » et « TF1 »
     * doivent se retrouver). Appliquée des deux côtés (parse + lookup).
     */
    internal fun normalizeKey(raw: String): String {
        val stripped = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(reCombiningMarksIptv, "")
        val tokens = stripped.split(reNonAlphaNumIptv).filter { it.isNotBlank() }.toMutableList()
        if (tokens.size > 1 && tokens.last() in QUALITY_SUFFIXES) tokens.removeAt(tokens.lastIndex)
        // Suffixe pays fréquent dans les tvg-id (« tf1.fr ») quand il
        // reste un nom devant : on ne retire que les codes courts connus
        // pour ne pas fusionner deux chaînes distinctes au hasard.
        if (tokens.size > 1 && tokens.last() in COUNTRY_SUFFIXES) tokens.removeAt(tokens.lastIndex)
        return tokens.joinToString("")
    }

    private val QUALITY_SUFFIXES = setOf("hd", "fhd", "uhd", "sd", "4k", "8k", "hevc")
    private val COUNTRY_SUFFIXES = setOf("fr", "be", "ch", "ca", "uk", "us", "de", "es", "it")
}

/** Bouquet Xtream + avertissements visibles (catégories en échec, etc.). */
data class XtreamResult(
    val channels: List<IptvChannel>,
    val warnings: List<String> = emptyList(),
)

/**
 * Client Xtream Codes (`player_api.php`) — récupère les chaînes live et catégories
 * sans jamais enregistrer les identifiants en clair dans les journaux.
 * Live uniquement : VOD/séries/Stalker (ES-185) restent hors périmètre.
 */
object XtreamCodesClient {

    fun fetchLiveChannels(
        http: OkHttpClient,
        creds: XtreamCredentials,
    ): Result<List<IptvChannel>> = fetchLiveChannelsWithWarnings(http, creds).map { it.channels }

    fun fetchLiveChannelsWithWarnings(
        http: OkHttpClient,
        creds: XtreamCredentials,
    ): Result<XtreamResult> = runCatching {
        val base = creds.serverUrl.trim().trimEnd('/')
        require(base.startsWith("http://", true) || base.startsWith("https://", true)) {
            "URL serveur Xtream invalide (http:// ou https:// requis)"
        }
        val uri = runCatching { URI(base) }.getOrNull()
        require(!uri?.host.isNullOrBlank()) { "URL serveur Xtream invalide (hôte introuvable)" }
        require(uri?.userInfo.isNullOrBlank()) {
            "Ne mets pas l'identifiant dans l'URL du serveur : utilise les champs prévus."
        }
        require(creds.username.isNotBlank() && creds.password.isNotBlank()) {
            "Identifiant et mot de passe Xtream requis"
        }
        val userEnc = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val passEnc = URLEncoder.encode(creds.password, "UTF-8")
        // Délai total borné quel que soit le client fourni par l'écran.
        val bounded = http.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()
        val warnings = mutableListOf<String>()

        // 1. Auth + catégories live (optionnel, mais échec désormais visible)
        val catUrl = "$base/player_api.php?username=$userEnc&password=$passEnc&action=get_live_categories"
        val categories = runCatching {
            bounded.newCall(Request.Builder().url(catUrl).header("User-Agent", "EndlessSea").build()).execute().use { res ->
                if (!res.isSuccessful) {
                    warnings += "Catégories Xtream non chargées (HTTP ${res.code}) : chaînes sans groupe."
                    emptyMap()
                } else {
                    parseCategoriesJson(res.body?.readBoundedText(IptvLimits.XTREAM_CATEGORIES_MAX_BYTES).orEmpty())
                }
            }
        }.getOrElse { err ->
            warnings += "Catégories Xtream non chargées (${DiagnosticRedactor.redactMessage(err.message ?: err.javaClass.simpleName, 120)}) : chaînes sans groupe."
            emptyMap()
        }

        // 2. Flux live
        val streamsUrl = "$base/player_api.php?username=$userEnc&password=$passEnc&action=get_live_streams"
        val body = bounded.newCall(Request.Builder().url(streamsUrl).header("User-Agent", "EndlessSea").build()).execute().use { res ->
            if (!res.isSuccessful) error("Serveur Xtream HTTP ${res.code}")
            res.body?.readBoundedText(IptvLimits.XTREAM_STREAMS_MAX_BYTES).orEmpty()
        }
        val channels = parseLiveStreamsJson(base, creds, body, categories)
        if (channels.isEmpty()) error("Aucune chaîne live renvoyée par ce compte Xtream.")
        XtreamResult(channels, warnings)
    }.onFailure { err ->
        EsLog.w("IPTV", "XtreamCodes", "Échec connexion Xtream", err.javaClass.simpleName)
    }

    internal fun parseCategoriesJson(raw: String): Map<String, String> = runCatching {
        val arr = JSONArray(raw)
        buildMap {
            for (i in 0 until minOf(arr.length(), IptvLimits.MAX_CHANNELS)) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("category_id").trim().take(64)
                val name = obj.optString("category_name").trim().take(120)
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
                    // Statut fourni par le serveur : borné et expurgé avant affichage.
                    error("Compte Xtream inactif (${DiagnosticRedactor.redactMessage(authStatus, 60)})")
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
        val seen = HashSet<String>()
        return buildList {
            for (i in 0 until arr.length()) {
                if (size >= IptvLimits.MAX_CHANNELS) break
                val o = arr.optJSONObject(i) ?: continue
                val streamId = o.optInt("stream_id", -1).takeIf { it > 0 } ?: continue
                val name = o.optString("name").trim().take(200).ifBlank { "Chaîne #$streamId" }
                val catId = o.optString("category_id").trim()
                val group = (categories[catId] ?: o.optString("category_name").trim()).take(120)
                val logo = o.optString("stream_icon").trim()
                    .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                    ?.take(2_048).orEmpty()
                val epgId = o.optString("epg_channel_id").trim().take(200)
                val url = "$cleanBase/live/$userEnc/$passEnc/$streamId.m3u8"
                if (seen.add("$name|$url")) {
                    add(IptvChannel(name = name, url = url, group = group, logoUrl = logo, tvgId = epgId))
                }
            }
        }
    }
}
