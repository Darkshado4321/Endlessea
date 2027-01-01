package dev.endlesssea.app.transposable

/**
 * §chantier-G — historique groupé, série de jours, « récents » et instantané
 * widget enrichi (logique pure, non branchée).
 *
 * Idées transposées : historique groupé par jour,
 * widget avec série de jours et points d'activité sur 7 jours,
 * page « récents » mêlant ajouts, nouveaux épisodes et reprise (J2K),
 * raccourci dynamique vers le dernier épisode (J2K). Le profil protégé ne
 * laisse fuiter aucun titre, comme l'existant `WidgetSnapshot`.
 *
 * Hook parent : alimenter depuis `WatchHistoryDao` + bibliothèque ;
 * étendre `WidgetSnapshot` avec [WidgetInsights]; écran Historique et
 * section Accueil « Récents » consomment [HistoryInsights.groupByDay] et
 * [HistoryInsights.recents].
 */

data class HistoryEvent(
    val mediaId: String,
    val title: String,
    val episodeLabel: String = "",
    val watchedAtMs: Long,
    val progressPercent: Int = 0,
    val finished: Boolean = false,
)

enum class HistoryDayBucket { TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, OLDER }

data class HistoryDayGroup(
    val bucket: HistoryDayBucket,
    val label: String,
    val events: List<HistoryEvent>,
)

data class WatchStreak(
    val currentDays: Int,
    val longestDays: Int,
    /** Activité des 7 derniers jours, du plus ancien au plus récent. */
    val last7Days: List<Boolean>,
    val activeDaysTotal: Int,
)

enum class RecentKind { CONTINUE, NEW_EPISODES, NEWLY_ADDED }

data class RecentItem(
    val mediaId: String,
    val title: String,
    val kind: RecentKind,
    val detail: String,
    val atMs: Long,
    val progressPercent: Int = 0,
)

/** Extension d'instantané widget : série + activité, sans titre si protégé. */
data class WidgetInsights(
    val streakDays: Int,
    val last7Days: List<Boolean>,
    val updatesCount: Int,
    val resume: List<RecentItem>,
)

object HistoryInsights {

    private const val DAY_MS = 86_400_000L

    /** Jour calendaire local simplifié : décalage fourni par l'appelant. */
    private fun dayIndex(ms: Long, zoneOffsetMs: Long): Long =
        Math.floorDiv(ms + zoneOffsetMs, DAY_MS)

    fun groupByDay(
        events: List<HistoryEvent>,
        nowMs: Long,
        zoneOffsetMs: Long = 0L,
    ): List<HistoryDayGroup> {
        val today = dayIndex(nowMs, zoneOffsetMs)
        val buckets = events
            .sortedByDescending { it.watchedAtMs }
            .groupBy { event ->
                when (today - dayIndex(event.watchedAtMs, zoneOffsetMs)) {
                    0L -> HistoryDayBucket.TODAY
                    1L -> HistoryDayBucket.YESTERDAY
                    in 2L..6L -> HistoryDayBucket.THIS_WEEK
                    in 7L..29L -> HistoryDayBucket.THIS_MONTH
                    else -> HistoryDayBucket.OLDER
                }
            }
        return HistoryDayBucket.entries.mapNotNull { bucket ->
            val list = buckets[bucket] ?: return@mapNotNull null
            // Un même titre plusieurs fois le même jour = une seule ligne,
            // la plus récente (idée de référence : historique dédupliqué).
            val deduped = list.distinctBy { it.mediaId }
            HistoryDayGroup(bucket, label(bucket), deduped)
        }
    }

    fun label(bucket: HistoryDayBucket): String = when (bucket) {
        HistoryDayBucket.TODAY -> "Aujourd'hui"
        HistoryDayBucket.YESTERDAY -> "Hier"
        HistoryDayBucket.THIS_WEEK -> "Cette semaine"
        HistoryDayBucket.THIS_MONTH -> "Ce mois-ci"
        HistoryDayBucket.OLDER -> "Plus ancien"
    }

    /**
     * Série de jours de visionnage. La série courante survit si le dernier
     * jour actif est aujourd'hui ou hier (la journée n'est pas finie).
     */
    fun streak(
        events: List<HistoryEvent>,
        nowMs: Long,
        zoneOffsetMs: Long = 0L,
    ): WatchStreak {
        val days = events.map { dayIndex(it.watchedAtMs, zoneOffsetMs) }.toSortedSet()
        val today = dayIndex(nowMs, zoneOffsetMs)
        val last7 = (6 downTo 0).map { offset -> (today - offset) in days }
        if (days.isEmpty()) return WatchStreak(0, 0, last7, 0)

        var longest = 1
        var run = 1
        val sorted = days.toList()
        for (i in 1 until sorted.size) {
            run = if (sorted[i] == sorted[i - 1] + 1) run + 1 else 1
            if (run > longest) longest = run
        }
        var current = 0
        var cursor = when {
            today in days -> today
            (today - 1) in days -> today - 1
            else -> null
        }
        while (cursor != null && cursor in days) {
            current++
            cursor -= 1
        }
        return WatchStreak(current, longest, last7, days.size)
    }

    /**
     * Page « récents » (J2K) : reprise, nouveaux épisodes et ajouts mêlés,
     * un titre une seule fois (priorité reprise > nouveautés > ajout),
     * triés par récence.
     */
    fun recents(
        history: List<HistoryEvent>,
        newEpisodes: List<RecentItem>,
        newlyAdded: List<RecentItem>,
        limit: Int = 30,
    ): List<RecentItem> {
        val continueItems = history
            .filter { !it.finished && it.progressPercent in 1..94 }
            .sortedByDescending { it.watchedAtMs }
            .distinctBy { it.mediaId }
            .map {
                RecentItem(
                    mediaId = it.mediaId,
                    title = it.title,
                    kind = RecentKind.CONTINUE,
                    detail = it.episodeLabel,
                    atMs = it.watchedAtMs,
                    progressPercent = it.progressPercent,
                )
            }
        val priority = mapOf(
            RecentKind.CONTINUE to 0, RecentKind.NEW_EPISODES to 1, RecentKind.NEWLY_ADDED to 2,
        )
        return (continueItems + newEpisodes + newlyAdded)
            .sortedWith(compareBy({ priority[it.kind] }, { -it.atMs }))
            .distinctBy { it.mediaId }
            .sortedByDescending { it.atMs }
            .take(limit.coerceAtLeast(0))
    }

    /** Instantané widget : aucun titre si le profil est protégé. */
    fun widgetInsights(
        history: List<HistoryEvent>,
        newEpisodesCount: Int,
        protectedProfile: Boolean,
        nowMs: Long,
        zoneOffsetMs: Long = 0L,
        resumeLimit: Int = 4,
    ): WidgetInsights {
        val streak = streak(history, nowMs, zoneOffsetMs)
        if (protectedProfile) {
            return WidgetInsights(0, List(7) { false }, 0, emptyList())
        }
        val resume = recents(history, emptyList(), emptyList(), limit = resumeLimit)
        return WidgetInsights(
            streakDays = streak.currentDays,
            last7Days = streak.last7Days,
            updatesCount = newEpisodesCount.coerceAtLeast(0),
            resume = resume,
        )
    }

    /**
     * Raccourci dynamique (J2K) : le dernier épisode en cours, à publier
     * comme raccourci d'écran d'accueil. Null si rien à reprendre ou si le
     * profil est protégé (aucun titre ne doit fuiter).
     */
    fun dynamicShortcut(
        history: List<HistoryEvent>,
        protectedProfile: Boolean,
    ): RecentItem? {
        if (protectedProfile) return null
        return history
            .filter { !it.finished && it.progressPercent in 1..94 }
            .maxByOrNull { it.watchedAtMs }
            ?.let {
                RecentItem(it.mediaId, it.title, RecentKind.CONTINUE, it.episodeLabel, it.watchedAtMs, it.progressPercent)
            }
    }
}
