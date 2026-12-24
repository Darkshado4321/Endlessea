package dev.endlesssea.app.ui.statistics

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** §p6-stats : bilan annuel local. */
class YearReviewTest {

    private val zone: ZoneId = ZoneId.of("Europe/Paris")

    private fun at(date: LocalDate): Long =
        date.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `review counts finished streak months and genres`() {
        val events = listOf(
            YearReview.Event(
                "m1", "Alpha", "ANIME", listOf("Action"), 1000, true,
                at(LocalDate.of(2026, 1, 1)),
            ),
            YearReview.Event(
                "m1", "Alpha", "ANIME", listOf("Action"), 1000, true,
                at(LocalDate.of(2026, 1, 2)),
            ),
            YearReview.Event(
                "m2", "Bêta", "FILMS", listOf("Drame"), 500, false,
                at(LocalDate.of(2026, 1, 3)),
            ),
            YearReview.Event(
                "m2", "Bêta", "FILMS", listOf("Drame"), 500, true,
                at(LocalDate.of(2026, 3, 10)),
            ),
            // Autre année : exclue du bilan 2026.
            YearReview.Event(
                "m1", "Alpha", "ANIME", listOf("Action"), 1000, true,
                at(LocalDate.of(2025, 12, 31)),
            ),
        )
        val review = YearReview.compute(events, 2026, zone)
        assertThat(review.episodesFinished).isEqualTo(3)
        assertThat(review.episodesStarted).isEqualTo(4)
        assertThat(review.activeDays).isEqualTo(4)
        assertThat(review.longestStreakDays).isEqualTo(3)
        assertThat(review.finishedByMonth[0]).isEqualTo(2)
        assertThat(review.finishedByMonth[2]).isEqualTo(1)
        assertThat(review.topTitles.first()).isEqualTo("Alpha" to 2)
        assertThat(review.topGenres.first()).isEqualTo("Action" to 2)
        assertThat(review.toJson()).contains("endlesssea_year_review")
        assertThat(
            YearReview.availableYears(events.map { it.updatedAtMs }, zone),
        ).containsExactly(2026, 2025).inOrder()
    }

    @Test
    fun `empty year is empty not crashing`() {
        val review = YearReview.compute(emptyList(), 2026, zone)
        assertThat(review.isEmpty).isTrue()
        assertThat(review.finishedByMonth).hasSize(12)
    }
}
