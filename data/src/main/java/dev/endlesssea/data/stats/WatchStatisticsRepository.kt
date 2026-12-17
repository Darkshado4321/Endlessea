package dev.endlesssea.data.stats

import java.util.concurrent.ConcurrentHashMap

data class WatchEvent(
    val canonicalMediaKey: String,
    val genre: String?,
    val mediaType: String?,
    val watchedDurationMs: Long,
    val completed: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class WatchStatisticsSummary(
    val totalWatchTimeMs: Long,
    val completedEpisodes: Int,
    val topGenres: List<Pair<String, Long>>,
    val topTypes: List<Pair<String, Long>>,
)

/**
 * Suivi des statistiques de visionnage et calcul de scores de recommandation locale
 * (100 % hors ligne, aucune télémétrie).
 */
class WatchStatisticsRepository {
    private val events = mutableListOf<WatchEvent>()
    private val genreMs = ConcurrentHashMap<String, Long>()
    private val typeMs = ConcurrentHashMap<String, Long>()

    @Synchronized
    fun record(event: WatchEvent) {
        if (event.watchedDurationMs <= 0L) return
        events.add(event)
        event.genre?.takeIf { it.isNotBlank() }?.lowercase()?.let { g ->
            genreMs[g] = (genreMs[g] ?: 0L) + event.watchedDurationMs
        }
        event.mediaType?.takeIf { it.isNotBlank() }?.lowercase()?.let { t ->
            typeMs[t] = (typeMs[t] ?: 0L) + event.watchedDurationMs
        }
    }

    @Synchronized
    fun summary(): WatchStatisticsSummary {
        val total = events.sumOf { it.watchedDurationMs }
        val completed = events.count { it.completed }
        val topGenres = genreMs.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        val topTypes = typeMs.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        return WatchStatisticsSummary(
            totalWatchTimeMs = total,
            completedEpisodes = completed,
            topGenres = topGenres,
            topTypes = topTypes,
        )
    }

    /**
     * Classe des candidats selon l'affinité locale de l'utilisateur (genres & types regardés).
     */
    fun scoreAffinity(genres: List<String>, mediaType: String?): Double {
        val gScore = genres.sumOf { (genreMs[it.lowercase()] ?: 0L).toDouble() }
        val tScore = (mediaType?.lowercase()?.let { typeMs[it] } ?: 0L).toDouble()
        return gScore + tScore * 0.35
    }
}
