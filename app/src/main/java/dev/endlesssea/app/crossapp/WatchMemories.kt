package dev.endlesssea.app.crossapp

/**
 * §chantier K — « souvenirs » façon galerie photo.
 * Vérifié dans la référence (`domain/services/memory.service.dart`,
 * souvenirs par année) et la référence (`db/memories_db.dart`).
 *
 * Transposé à l'historique de visionnage : « Il y a un an, tu
 * regardais… », anniversaires de début de série, redécouverte d'une
 * série commencée puis oubliée. 100 % local, désactivable, aucun
 * contenu inventé : seuls les faits d'historique sont montrés.
 * Complète les statistiques et `HistoryInsights` (chantier G).
 * Logique pure, non branchée.
 */

data class WatchMemoryEvent(
    val titleId: String,
    val title: String,
    val episodeLabel: String? = null,
    val watchedAtMs: Long,
    val completed: Boolean = false,
)

enum class MemoryKind(val labelFr: String) {
    ON_THIS_DAY("Il y a un an"),
    ANNIVERSARY("Anniversaire de série"),
    FORGOTTEN("Commencée puis oubliée"),
    MILESTONE("Étape franchie"),
}

data class WatchMemory(
    val kind: MemoryKind,
    val titleId: String,
    val headlineFr: String,
    val detailFr: String,
    val referenceMs: Long,
)

object WatchMemories {
    private const val DAY_MS = 86_400_000L

    /**
     * [dayOfYear]/[yearOf] fournis par l'appelant (fuseau local).
     * Au plus [maxMemories] cartes, variées, jamais deux fois le même
     * titre le même jour.
     */
    fun build(
        events: List<WatchMemoryEvent>,
        nowMs: Long,
        dayOfYear: (Long) -> Int,
        yearOf: (Long) -> Int,
        maxMemories: Int = 5,
        forgottenAfterDays: Int = 90,
    ): List<WatchMemory> {
        if (events.isEmpty()) return emptyList()
        val memories = mutableListOf<WatchMemory>()
        val usedTitles = mutableSetOf<String>()
        val todayDoy = dayOfYear(nowMs)
        val thisYear = yearOf(nowMs)

        // Il y a un an (même jour, année précédente, tolérance ±2 jours).
        val oneYearAgo = events.filter { event ->
            yearOf(event.watchedAtMs) == thisYear - 1 &&
                kotlin.math.abs(dayOfYear(event.watchedAtMs) - todayDoy) <= 2
        }.sortedByDescending { it.watchedAtMs }
        for (event in oneYearAgo) {
            if (!usedTitles.add(event.titleId)) continue
            memories += WatchMemory(
                MemoryKind.ON_THIS_DAY, event.titleId,
                "Il y a un an : ${event.title}",
                listOfNotNull(event.episodeLabel, "à redécouvrir ?").joinToString(" · "),
                event.watchedAtMs,
            )
        }

        // Anniversaire : première fois qu'on a commencé ce titre, il y a N ans.
        val firstByTitle = events.groupBy { it.titleId }
            .mapValues { (_, v) -> v.minByOrNull { it.watchedAtMs }!! }
        for ((titleId, first) in firstByTitle) {
            val years = thisYear - yearOf(first.watchedAtMs)
            if (years >= 1 && kotlin.math.abs(dayOfYear(first.watchedAtMs) - todayDoy) <= 2 &&
                usedTitles.add(titleId)
            ) {
                memories += WatchMemory(
                    MemoryKind.ANNIVERSARY, titleId,
                    "${first.title} : $years an${if (years > 1) "s" else ""} déjà",
                    "Commencée ce jour-là",
                    first.watchedAtMs,
                )
            }
        }

        // Commencée puis oubliée : vu quelque chose, rien depuis longtemps,
        // pas terminée (dernier événement non « completed »).
        val lastByTitle = events.groupBy { it.titleId }
            .mapValues { (_, v) -> v.maxByOrNull { it.watchedAtMs }!! }
        val forgotten = lastByTitle.values
            .filter {
                !it.completed &&
                    nowMs - it.watchedAtMs >= forgottenAfterDays * DAY_MS
            }
            .sortedBy { it.watchedAtMs }
        for (event in forgotten) {
            if (memories.size >= maxMemories) break
            if (!usedTitles.add(event.titleId)) continue
            val months = ((nowMs - event.watchedAtMs) / (30 * DAY_MS)).toInt()
            memories += WatchMemory(
                MemoryKind.FORGOTTEN, event.titleId,
                "Reprendre ${event.title} ?",
                "En pause depuis environ $months mois" +
                    (event.episodeLabel?.let { " · dernier : $it" } ?: ""),
                event.watchedAtMs,
            )
        }

        // Étape : nombre total d'épisodes terminés franchissant un cap rond.
        val completedCount = events.count { it.completed }
        val milestone = listOf(1000, 500, 250, 100, 50).firstOrNull { completedCount >= it }
        if (milestone != null && memories.size < maxMemories) {
            memories += WatchMemory(
                MemoryKind.MILESTONE, "",
                "$completedCount épisodes terminés",
                "Cap des $milestone franchi",
                nowMs,
            )
        }

        return memories.take(maxMemories.coerceAtLeast(0))
    }
}
