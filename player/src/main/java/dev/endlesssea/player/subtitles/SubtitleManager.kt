package dev.endlesssea.player.subtitles

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Dépôt central regroupant :
 * - les fournisseurs optionnels de sous-titres ([SubtitleProvider])
 * - la mémorisation de la synchronisation (ms) par vidéo
 * - la correspondance automatique avec les fichiers sidecar locaux (.srt/.ass/.ssa/.vtt)
 */
class SubtitleRepository {
    private val providers = CopyOnWriteArrayList<SubtitleProvider>()
    private val perVideoDelayMs = ConcurrentHashMap<String, Long>()

    fun registerProvider(provider: SubtitleProvider) {
        providers.removeAll { it.id == provider.id }
        providers.add(provider)
    }

    fun unregisterProvider(providerId: String) {
        providers.removeAll { it.id == providerId }
    }

    fun registeredProviders(): List<SubtitleProvider> = providers.toList()

    fun saveDelayMs(videoId: String, delayMs: Long) {
        if (videoId.isBlank()) return
        perVideoDelayMs[videoId] = delayMs.coerceIn(-10_000L, 10_000L)
    }

    fun getDelayMs(videoId: String): Long = perVideoDelayMs[videoId] ?: 0L

    /**
     * Associe automatiquement les fichiers de sous-titres locaux partageant le même nom de base
     * que la vidéo (ex. `Episode_01.mkv` -> `Episode_01.fr.ass`, `Episode_01.srt`).
     */
    fun matchLocalSidecars(
        videoFileName: String,
        candidateFileNames: List<String>,
    ): List<ExternalSubtitleCandidate> {
        val base = videoFileName.substringBeforeLast('.').lowercase()
        if (base.isBlank()) return emptyList()

        return candidateFileNames.mapNotNull { fileName ->
            val fmt = SubtitleFormat.fromFileName(fileName)
            if (fmt == SubtitleFormat.UNKNOWN) return@mapNotNull null
            val candidateBase = fileName.substringBeforeLast('.').lowercase()
            if (candidateBase == base || candidateBase.startsWith("$base.")) {
                val langHint = candidateBase.removePrefix(base).removePrefix(".").ifBlank { "auto" }
                ExternalSubtitleCandidate(
                    id = "local:$fileName",
                    providerId = "local",
                    label = fileName,
                    language = langHint.uppercase(),
                    format = fmt,
                    uriOrUrl = fileName,
                )
            } else {
                null
            }
        }
    }
}

/**
 * Orchestrateur haut niveau : `SubtitleManager -> SubtitleRepository -> SubtitleProvider -> EsPlayer`.
 */
class SubtitleManager(
    val repository: SubtitleRepository = SubtitleRepository(),
) {
    suspend fun searchAll(
        query: String,
        language: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<ExternalSubtitleCandidate> {
        val results = mutableListOf<ExternalSubtitleCandidate>()
        for (provider in repository.registeredProviders()) {
            val found = runCatching {
                provider.search(query, language, season, episode)
            }.getOrDefault(emptyList())
            results.addAll(found)
        }
        return results
    }

    fun rememberSync(videoId: String, delayMs: Long) {
        repository.saveDelayMs(videoId, delayMs)
    }

    fun recallSync(videoId: String): Long = repository.getDelayMs(videoId)

    fun autoMatchSidecars(
        videoFileName: String,
        directoryFiles: List<String>,
    ): List<ExternalSubtitleCandidate> = repository.matchLocalSidecars(videoFileName, directoryFiles)
}
