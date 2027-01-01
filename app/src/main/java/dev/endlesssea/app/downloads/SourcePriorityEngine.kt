package dev.endlesssea.app.downloads

import dev.endlesssea.app.ui.details.OpenKind
import dev.endlesssea.app.ui.details.openKind
import dev.endlesssea.app.ui.details.playbackQualityRank
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.util.concurrent.ConcurrentHashMap

enum class PriorityCriterion(val id: String, val label: String) {
    STREAM_RELIABILITY("reliability", "Fiabilité & flux direct"),
    LANGUAGE("language", "Langue audio / sous-titres"),
    SERVER("server", "Serveur & source"),
    QUALITY("quality", "Qualité vidéo"),
    ;

    companion object {
        val DEFAULT_PLAYBACK = listOf(LANGUAGE, SERVER, QUALITY, STREAM_RELIABILITY)
        val DEFAULT_DOWNLOAD = listOf(STREAM_RELIABILITY, SERVER, LANGUAGE, QUALITY)

        fun decode(raw: List<String>, fallback: List<PriorityCriterion>): List<PriorityCriterion> {
            val mapped = raw.mapNotNull { token -> entries.firstOrNull { it.id.equals(token.trim(), true) } }.distinct()
            return (mapped + fallback.filter { it !in mapped }).distinct()
        }
    }
}

data class PriorityConfig(
    val playbackCriteria: List<PriorityCriterion> = PriorityCriterion.DEFAULT_PLAYBACK,
    val downloadCriteria: List<PriorityCriterion> = PriorityCriterion.DEFAULT_DOWNLOAD,
    val sourcePriority: List<String> = emptyList(),
    val serverOrder: List<String> = emptyList(),
    val serverRanks: Map<String, ServerRank> = emptyMap(),
    val languageOrder: List<String> = ServerRanks.DEFAULT_LANGUAGES,
    val preferredLanguage: String = "auto",
    val preferredQuality: String = "auto",
    val rememberedServer: String? = null,
    val rememberedAudio: String? = null,
    val explicitLanguage: AudioLang? = null,
    val explicitQuality: Quality? = null,
    val excludedServers: Set<String> = emptySet(),
    val preferDirectDownloads: Boolean = false,
    val includeHealthPenalty: Boolean = true,
)

/**
 * Moteur unifié de priorisation des sources vidéo pour la lecture et le téléchargement.
 * Combine l'ordre personnalisable des critères, les alias multilingues, les rangs par serveur
 * et la santé en temps réel des serveurs (rétrogradation automatique après échecs répétés).
 */
object SourcePriorityEngine {

    private const val HEALTH_TTL_MS = 15 * 60 * 1000L

    data class ServerHealth(
        val consecutiveFailures: Int = 0,
        val lastFailureMs: Long = 0L,
        val lastSuccessMs: Long = 0L,
    )

    private val healthByServer = ConcurrentHashMap<String, ServerHealth>()
    private val failureEvidenceByServer =
        ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

    /**
     * Enregistre une panne sans laisser les tentatives répétées du même
     * épisode condamner artificiellement un serveur. Quand [evidenceKey] est
     * fourni, une même identité média/épisode ne compte qu'une fois pendant la
     * fenêtre de santé ; des titres distincts restent des preuves distinctes.
     * Les appelants qui ne connaissent pas le contenu gardent l'ancien
     * comportement en laissant la clé à null.
     */
    fun recordServerFailure(
        server: String?,
        nowMs: Long = System.currentTimeMillis(),
        evidenceKey: String? = null,
    ) {
        val key = normalizeServerKey(server) ?: return
        val evidence = evidenceKey?.trim()?.takeIf { it.isNotBlank() }
        val shouldIncrement = if (evidence == null) {
            true
        } else {
            val seen = failureEvidenceByServer.computeIfAbsent(key) { ConcurrentHashMap() }
            seen.entries.forEach { entry ->
                if (nowMs - entry.value > HEALTH_TTL_MS) seen.remove(entry.key, entry.value)
            }
            val previous = seen.put(evidence, nowMs)
            previous == null || nowMs - previous > HEALTH_TTL_MS
        }
        healthByServer.compute(key) { _, prev ->
            val stillFresh = prev != null && nowMs - prev.lastFailureMs <= HEALTH_TTL_MS
            val failures = when {
                !stillFresh -> 1
                shouldIncrement -> prev!!.consecutiveFailures + 1
                else -> prev!!.consecutiveFailures
            }
            ServerHealth(
                consecutiveFailures = failures.coerceAtMost(8),
                lastFailureMs = nowMs,
                lastSuccessMs = prev?.lastSuccessMs ?: 0L,
            )
        }
    }

    fun recordServerSuccess(server: String?, nowMs: Long = System.currentTimeMillis()) {
        val key = normalizeServerKey(server) ?: return
        failureEvidenceByServer.remove(key)
        healthByServer[key] = ServerHealth(consecutiveFailures = 0, lastFailureMs = 0L, lastSuccessMs = nowMs)
    }

    fun clearServerHealth() {
        healthByServer.clear()
        failureEvidenceByServer.clear()
    }

    fun healthPenalty(server: String?, nowMs: Long = System.currentTimeMillis()): Int {
        val key = normalizeServerKey(server) ?: return 0
        val entry = healthByServer[key] ?: return 0
        if (entry.consecutiveFailures <= 0) return 0
        if (nowMs - entry.lastFailureMs > HEALTH_TTL_MS) return 0
        return entry.consecutiveFailures.coerceAtMost(5)
    }

    fun degradedServersSnapshot(nowMs: Long = System.currentTimeMillis()): Map<String, Int> =
        healthByServer.entries.mapNotNull { (server, entry) ->
            if (entry.consecutiveFailures > 0 && nowMs - entry.lastFailureMs <= HEALTH_TTL_MS) {
                server to entry.consecutiveFailures
            } else null
        }.toMap()

    fun rankForPlayback(links: List<VideoLink>, config: PriorityConfig): List<VideoLink> {
        if (links.size < 2) return links
        val filtered = if (config.excludedServers.isEmpty()) links else {
            links.filterNot { link -> config.excludedServers.any { it.equals(link.server, true) } }.ifEmpty { links }
        }
        return filtered.sortedWith(buildComparator(isDownload = false, config = config))
    }

    fun rankCandidatesForDownload(
        links: List<VideoLink>,
        config: PriorityConfig,
        includeEmbedsFallback: Boolean = false,
    ): List<VideoLink> {
        if (links.isEmpty()) return emptyList()
        val eligible = links.filter { link ->
            val excluded = config.excludedServers.any { it.equals(link.server, true) }
            if (excluded) return@filter false
            val downloadable = isDirectlyDownloadable(link)
            downloadable || (includeEmbedsFallback && (link.url.startsWith("http://", true) || link.url.startsWith("https://", true)))
        }
        if (eligible.isEmpty()) return emptyList()

        val strictPool = eligible.filter { link ->
            (config.explicitLanguage == null || link.audioLang == config.explicitLanguage || MultiLanguageMatcher.matches(config.explicitLanguage.iso, link)) &&
                (config.explicitQuality == null || link.quality == config.explicitQuality)
        }
        val pool = strictPool.ifEmpty { eligible }
        return pool.sortedWith(buildComparator(isDownload = true, config = config))
    }

    fun selectForDownload(
        links: List<VideoLink>,
        config: PriorityConfig,
        includeEmbedsFallback: Boolean = false,
    ): VideoLink? = rankCandidatesForDownload(links, config, includeEmbedsFallback).firstOrNull()

    fun isDirectlyDownloadable(link: VideoLink): Boolean = when (link.streamType) {
        StreamType.DIRECT_FILE, StreamType.HLS, StreamType.DASH -> true
        StreamType.EMBED, StreamType.TORRENT -> false
    }

    private fun buildComparator(isDownload: Boolean, config: PriorityConfig): Comparator<VideoLink> {
        val criteria = if (isDownload) config.downloadCriteria else config.playbackCriteria
        val combinedServers = (config.sourcePriority + config.serverOrder)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        val langOrder = config.languageOrder.ifEmpty { ServerRanks.DEFAULT_LANGUAGES }

        fun scoreFor(link: VideoLink, criterion: PriorityCriterion): Int = when (criterion) {
            PriorityCriterion.STREAM_RELIABILITY -> reliabilityScore(link, isDownload, config)
            PriorityCriterion.LANGUAGE -> languageScore(link, langOrder, config)
            PriorityCriterion.SERVER -> serverScore(link, combinedServers, config)
            PriorityCriterion.QUALITY -> qualityScore(link, config)
        }

        var cmp = compareBy<VideoLink> { scoreFor(it, criteria.first()) }
        for (idx in 1 until criteria.size) {
            val c = criteria[idx]
            cmp = cmp.thenBy { scoreFor(it, c) }
        }
        return cmp
            .thenByDescending { it.quality.pixels }
            .thenBy { streamProtocolTieBreak(it.streamType, isDownload, config.preferDirectDownloads) }
            .thenByDescending { it.subtitles.size }
    }

    private fun reliabilityScore(link: VideoLink, isDownload: Boolean, config: PriorityConfig): Int {
        val health = if (config.includeHealthPenalty) healthPenalty(link.server) * 25 else 0
        val typeScore = if (isDownload) {
            when (link.streamType) {
                StreamType.DIRECT_FILE -> 0
                StreamType.HLS -> if (config.preferDirectDownloads) 2 else 1
                StreamType.DASH -> if (config.preferDirectDownloads) 4 else 2
                StreamType.TORRENT -> 8
                StreamType.EMBED -> 12
            }
        } else {
            when (openKind(link.url, link.streamType)) {
                OpenKind.PLAYER -> 0
                OpenKind.PAGE -> 2
                OpenKind.TORRENT -> 3
                OpenKind.EXTERNAL -> 4
            }
        }
        return health + typeScore
    }

    private fun serverScore(link: VideoLink, combinedServers: List<String>, config: PriorityConfig): Int {
        val rememberedBonus = if (config.rememberedServer != null && link.server.equals(config.rememberedServer, true)) 0 else 1000
        val serverIdx = combinedServers.indexOfFirst { token ->
            link.server.equals(token, ignoreCase = true) || link.server.contains(token, ignoreCase = true)
        }
        val listRank = if (serverIdx >= 0) serverIdx else 900
        return rememberedBonus + listRank
    }

    private fun languageScore(link: VideoLink, langOrder: List<String>, config: PriorityConfig): Int {
        if (config.explicitLanguage != null) {
            if (link.audioLang == config.explicitLanguage) return 0
            if (MultiLanguageMatcher.matches(config.explicitLanguage.iso, link)) return 1
        }
        if (config.rememberedAudio != null && link.audioLang.name.equals(config.rememberedAudio, true)) {
            return 2
        }
        val pref = config.preferredLanguage
        if (!MultiLanguageMatcher.isNeutral(pref) && MultiLanguageMatcher.matches(pref, link)) {
            return 5
        }
        val perServer = serverRankEntry(config.serverRanks, link.server)
        if (perServer != null) {
            val idx = perServer.languages.indexOfFirst { token ->
                token.equals(link.audioLang.name, true) || MultiLanguageMatcher.matches(token, link)
            }
            if (idx >= 0) return 20 + idx
        }
        val globalIdx = langOrder.indexOfFirst { token ->
            token.equals(link.audioLang.name, true) || MultiLanguageMatcher.matches(token, link)
        }
        if (globalIdx >= 0) return 100 + globalIdx
        return 300 + defaultAudioEnumRank(link.audioLang)
    }

    private fun qualityScore(link: VideoLink, config: PriorityConfig): Int {
        if (config.explicitQuality != null) {
            if (link.quality == config.explicitQuality) return 0
            return 1000 + playbackQualityRank(link.quality, config.explicitQuality.pixels.toString())
        }
        val perServer = serverRankEntry(config.serverRanks, link.server)
        if (perServer != null) {
            val idx = perServer.qualities.indexOfFirst { it.equals(link.quality.name, true) }
            if (idx >= 0) return idx * 10
        }
        return 100 + playbackQualityRank(link.quality, config.preferredQuality)
    }

    private fun streamProtocolTieBreak(type: StreamType, isDownload: Boolean, preferDirect: Boolean): Int =
        if (isDownload) {
            when (type) {
                StreamType.DIRECT_FILE -> if (preferDirect) 0 else 1
                StreamType.HLS -> 1
                StreamType.DASH -> 2
                StreamType.TORRENT -> 3
                StreamType.EMBED -> 4
            }
        } else {
            when (type) {
                StreamType.HLS -> 0
                StreamType.DIRECT_FILE -> 0
                StreamType.DASH -> 1
                StreamType.EMBED -> 2
                StreamType.TORRENT -> 3
            }
        }

    private fun defaultAudioEnumRank(lang: AudioLang): Int = when (lang) {
        AudioLang.VF -> 0
        AudioLang.VOSTFR -> 1
        AudioLang.MULTI -> 2
        AudioLang.VO -> 3
        AudioLang.OTHER -> 4
    }

    private fun serverRankEntry(ranks: Map<String, ServerRank>, server: String): ServerRank? =
        ranks.entries.firstOrNull { it.key.equals(server, ignoreCase = true) }?.value

    private fun normalizeServerKey(server: String?): String? =
        server?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
}

/**
 * Détection et correspondance multilingue étendue (VF, VFQ, VOSTFR, VOSTEN, MULTI, VO, EN, JA, ES, DE, PT, IT, AR, ZH, KO, RU, PL, TR, etc. ou tout code saisi librement).
 */
object MultiLanguageMatcher {
    private val aliases = mapOf(
        "vf" to listOf("vf", "vff", "french", "français", "francais", "fr-fr", "truefrench", "vf-hd"),
        "fr" to listOf("fr", "vf", "vff", "french", "français", "francais", "vostfr"),
        "vfq" to listOf("vfq", "quebec", "québec", "fr-ca"),
        "vostfr" to listOf("vostfr", "subfr", "french sub", "vost-fr"),
        "vo" to listOf("vo", "original", "raw", "unsub"),
        "vosten" to listOf("vosten", "engsub", "eng sub", "sub-en", "english sub"),
        "en" to listOf("en", "eng", "english", "anglais", "vosten", "dub"),
        "ja" to listOf("ja", "jp", "jpn", "japanese", "japonais", "nihongo"),
        "es" to listOf("es", "spa", "esp", "spanish", "espagnol", "español", "latino", "castellano", "vostes"),
        "de" to listOf("de", "ger", "deu", "german", "allemand", "deutsch", "vostde"),
        "pt" to listOf("pt", "por", "portuguese", "portugais", "português", "pt-br", "br", "vostpt"),
        "it" to listOf("it", "ita", "italian", "italien", "italiano", "vostit"),
        "ar" to listOf("ar", "ara", "arabic", "arabe", "vosta"),
        "zh" to listOf("zh", "chi", "zho", "chinese", "chinois", "mandarin", "cantonese"),
        "ko" to listOf("ko", "kor", "korean", "coréen", "coreen"),
        "ru" to listOf("ru", "rus", "russian", "russe"),
        "pl" to listOf("pl", "pol", "polish", "polonais", "napisy"),
        "tr" to listOf("tr", "tur", "turkish", "turc", "altyazi"),
        "nl" to listOf("nl", "dut", "nld", "dutch", "néerlandais"),
        "hi" to listOf("hi", "hin", "hindi"),
        "id" to listOf("id", "ind", "indonesian", "indonésien", "indo"),
        "multi" to listOf("multi", "dual", "dual-audio", "multi-audio"),
    )

    private val separators = Regex("[^a-z0-9àâäéèêëîïôöùûüçñõã-]+")

    fun isNeutral(code: String): Boolean = code.isBlank() || code.equals("auto", true) || code.equals("all", true)

    fun matches(preferred: String, link: VideoLink): Boolean {
        val code = preferred.trim().lowercase()
        if (isNeutral(code)) return false
        if (link.audioLang.iso.equals(code, ignoreCase = true) ||
            link.audioLang.name.equals(code, ignoreCase = true)
        ) {
            return true
        }
        val keys = aliases[code] ?: listOf(code)
        val rawHay = buildString {
            append(link.server.lowercase())
            append(' ')
            append(link.audioLang.name.lowercase())
            link.subtitles.forEach { sub ->
                append(' ')
                append(sub.lang.lowercase())
                append(' ')
                append(sub.label.lowercase())
            }
        }
        val tokens = rawHay.split(separators).filter { it.isNotBlank() }.toSet()
        return keys.any { alias ->
            if (alias.length <= 3 && !alias.contains('-')) {
                alias in tokens || rawHay.contains("[$alias]") || rawHay.contains("($alias)")
            } else {
                alias in tokens || rawHay.contains(alias)
            }
        }
    }
}
