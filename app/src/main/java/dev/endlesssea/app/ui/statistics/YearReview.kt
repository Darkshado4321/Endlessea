package dev.endlesssea.app.ui.statistics

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * §p6-stats (ES-135) — bilan annuel 100 % local, exportable, effaçable.
 *
 * Calculé des seules données de l'appareil (historique du profil actif +
 * fiches locales) : aucune télémétrie, aucun envoi. Les durées sont des
 * **positions cumulées** enregistrées (l'historique ne mesure pas le temps
 * réel passé devant l'écran) et l'interface les étiquette comme telles.
 */
object YearReview {

    data class Event(
        val mediaId: String,
        val title: String,
        val type: String?,
        val genres: List<String>,
        val positionMs: Long,
        val watched: Boolean,
        val updatedAtMs: Long,
    )

    data class Review(
        val year: Int,
        val episodesFinished: Int,
        val episodesStarted: Int,
        val cumulativePositionMs: Long,
        val activeDays: Int,
        val longestStreakDays: Int,
        val titlesCount: Int,
        val topTitles: List<Pair<String, Int>>,
        val topGenres: List<Pair<String, Int>>,
        val byType: List<Pair<String, Int>>,
        /** Épisodes terminés par mois (12 valeurs, janvier → décembre). */
        val finishedByMonth: List<Int>,
        /** Heatmap : jours actifs par semaine de l'année (53 valeurs max). */
        val activeDaysByWeek: List<Int>,
    ) {
        val isEmpty: Boolean get() = episodesStarted == 0

        fun toJson(): String = JSONObject().apply {
            put("format", "endlesssea_year_review")
            put("year", year)
            put("episodesFinished", episodesFinished)
            put("episodesStarted", episodesStarted)
            put("cumulativePositionMs", cumulativePositionMs)
            put("activeDays", activeDays)
            put("longestStreakDays", longestStreakDays)
            put("titlesCount", titlesCount)
            put(
                "topTitles",
                JSONArray().apply {
                    topTitles.forEach { (title, count) ->
                        put(JSONObject().put("title", title).put("episodes", count))
                    }
                },
            )
            put(
                "topGenres",
                JSONArray().apply {
                    topGenres.forEach { (genre, count) ->
                        put(JSONObject().put("genre", genre).put("episodes", count))
                    }
                },
            )
            put("finishedByMonth", JSONArray(finishedByMonth))
            put("note", "Calculé localement sur l'appareil ; durées = positions cumulées")
        }.toString(2)

        fun toText(): String = buildString {
            appendLine("Bilan $year — EndlessSea (calculé localement)")
            appendLine("Épisodes terminés : $episodesFinished")
            appendLine("Lectures commencées : $episodesStarted")
            appendLine("Titres suivis : $titlesCount")
            appendLine("Jours actifs : $activeDays (plus longue série : $longestStreakDays j)")
            if (topTitles.isNotEmpty()) {
                appendLine("Titres les plus regardés :")
                topTitles.forEach { (title, count) -> appendLine("· $title ($count)") }
            }
            if (topGenres.isNotEmpty()) {
                appendLine("Genres dominants : " + topGenres.joinToString { it.first })
            }
        }.trim()
    }

    fun compute(
        events: List<Event>,
        year: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Review {
        val inYear = events.filter { event ->
            Instant.ofEpochMilli(event.updatedAtMs.coerceAtLeast(0L))
                .atZone(zone).year == year
        }
        val finished = inYear.filter { it.watched }
        val activeDates = inYear
            .map { Instant.ofEpochMilli(it.updatedAtMs.coerceAtLeast(0L)).atZone(zone).toLocalDate() }
            .toSortedSet()
        return Review(
            year = year,
            episodesFinished = finished.size,
            episodesStarted = inYear.size,
            cumulativePositionMs = inYear.sumOf { it.positionMs.coerceAtLeast(0L) },
            activeDays = activeDates.size,
            longestStreakDays = longestStreak(activeDates),
            titlesCount = inYear.map { it.mediaId }.distinct().size,
            topTitles = finished.groupBy { it.title }
                .mapValues { it.value.size }
                .entries.sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }
                        .thenBy { it.key.lowercase() },
                )
                .take(5).map { it.key to it.value },
            topGenres = finished.flatMap { it.genres }
                .groupingBy { it }.eachCount()
                .entries.sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }
                        .thenBy { it.key.lowercase() },
                )
                .take(5).map { it.key to it.value },
            byType = finished.mapNotNull { it.type?.takeIf { t -> t.isNotBlank() } }
                .groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }
                .map { it.key to it.value },
            finishedByMonth = (1..12).map { month ->
                finished.count { event ->
                    Instant.ofEpochMilli(event.updatedAtMs.coerceAtLeast(0L))
                        .atZone(zone).monthValue == month
                }
            },
            activeDaysByWeek = activeDaysByWeek(activeDates, year),
        )
    }

    fun longestStreak(dates: Collection<LocalDate>): Int {
        if (dates.isEmpty()) return 0
        val sorted = dates.toSortedSet()
        var best = 1
        var current = 1
        var previous: LocalDate? = null
        sorted.forEach { date ->
            current = if (previous != null && date == previous!!.plusDays(1)) {
                current + 1
            } else {
                1
            }
            best = maxOf(best, current)
            previous = date
        }
        return best
    }

    private fun activeDaysByWeek(dates: Set<LocalDate>, year: Int): List<Int> {
        val weeks = MutableList(53) { 0 }
        dates.filter { it.year == year }.forEach { date ->
            val week = ((date.dayOfYear - 1) / 7).coerceIn(0, 52)
            weeks[week]++
        }
        return weeks
    }

    /** Années présentes dans l'historique, plus récentes d'abord. */
    fun availableYears(
        timestampsMs: List<Long>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Int> = timestampsMs
        .map { Instant.ofEpochMilli(it.coerceAtLeast(0L)).atZone(zone).year }
        .distinct()
        .sortedDescending()
}
