package dev.endlesssea.app.ui.details

import dev.endlesssea.app.downloads.PriorityConfig
import dev.endlesssea.app.downloads.PriorityCriterion
import dev.endlesssea.app.downloads.ServerRank
import dev.endlesssea.app.downloads.ServerRanks
import dev.endlesssea.app.downloads.SourcePriorityEngine
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Sélection et classement complets pour le téléchargement par lot, unifiés sur [SourcePriorityEngine].
 */
internal fun rankBatchDownloadCandidates(
    links: List<VideoLink>,
    priority: List<String>,
    excluded: Set<String> = emptySet(),
    language: AudioLang? = null,
    quality: Quality? = null,
    preferredQuality: String = "auto",
    preferredLanguage: String = "auto",
    serverRanks: Map<String, ServerRank> = emptyMap(),
    languageOrder: List<String> = emptyList(),
    downloadCriteria: List<PriorityCriterion> = PriorityCriterion.DEFAULT_DOWNLOAD,
    preferDirectDownloads: Boolean = false,
    includeEmbedsFallback: Boolean = false,
): List<VideoLink> {
    val languages = if (languageOrder.isEmpty()) ServerRanks.DEFAULT_LANGUAGES else languageOrder
    val config = PriorityConfig(
        downloadCriteria = downloadCriteria,
        serverOrder = priority,
        serverRanks = serverRanks,
        languageOrder = languages,
        preferredLanguage = preferredLanguage,
        preferredQuality = preferredQuality,
        explicitLanguage = language,
        explicitQuality = quality,
        excludedServers = excluded,
        preferDirectDownloads = preferDirectDownloads,
        includeHealthPenalty = true,
    )
    return SourcePriorityEngine.rankCandidatesForDownload(
        links = links,
        config = config,
        includeEmbedsFallback = includeEmbedsFallback,
    )
}

internal fun selectBatchDownload(
    links: List<VideoLink>,
    priority: List<String>,
    excluded: Set<String> = emptySet(),
    language: AudioLang? = null,
    quality: Quality? = null,
    preferredQuality: String = "auto",
    preferredLanguage: String = "auto",
    serverRanks: Map<String, ServerRank> = emptyMap(),
    languageOrder: List<String> = emptyList(),
    downloadCriteria: List<PriorityCriterion> = PriorityCriterion.DEFAULT_DOWNLOAD,
    preferDirectDownloads: Boolean = false,
    includeEmbedsFallback: Boolean = false,
): VideoLink? = rankBatchDownloadCandidates(
    links = links,
    priority = priority,
    excluded = excluded,
    language = language,
    quality = quality,
    preferredQuality = preferredQuality,
    preferredLanguage = preferredLanguage,
    serverRanks = serverRanks,
    languageOrder = languageOrder,
    downloadCriteria = downloadCriteria,
    preferDirectDownloads = preferDirectDownloads,
    includeEmbedsFallback = includeEmbedsFallback,
).firstOrNull()

/** Ordre utilisé quand l'extension ne classe pas les langues. */
internal fun defaultLanguageRank(lang: AudioLang) = when (lang) {
    AudioLang.VF -> 0
    AudioLang.VOSTFR -> 1
    AudioLang.MULTI -> 2
    AudioLang.VO -> 3
    AudioLang.OTHER -> 4
}
