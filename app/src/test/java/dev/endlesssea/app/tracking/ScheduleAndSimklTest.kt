package dev.endlesssea.app.tracking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ScheduleAndSimklTest {
    @Test
    fun `le dub et le retard restent, le sub deja connu non`() {
        val existing = listOf(
            AiringSlot("al:1", "Example", null, 4, 1_700_000_000, false, "anime"),
        )
        val extra = parseAnimeScheduleTimetable(
            """[{"title":"Example","route":"example","episodeNumber":4,"episodeDate":"2026-10-12T15:00:00Z","airType":"sub"},
               {"english":"Example","route":"example-dub","episodeNumber":2,"episodeDate":"2026-10-13T15:00:00Z","delayedText":"Friday","delayedUntil":"2026-10-16T15:00:00Z"},
               {"english":"Other","route":"other","episodeNumber":1,"episodeDate":"2026-10-14T15:00:00Z"}]""",
            "dub",
        )
        val added = scheduleAdditions(existing, extra)
        assertThat(added.map { it.title to it.episode }).containsExactly(
            "Example" to 4,
            "Example" to 2,
            "Other" to 1,
        )
        assertThat(added.first { it.episode == 2 }.detail).contains("retard")
        assertThat(added.first { it.episode == 2 }.airingAtEpochSec).isGreaterThan(0)
        val subOnly = parseAnimeScheduleTimetable(
            """[{"title":"Example","route":"example","episodeNumber":4,"episodeDate":"2026-10-12T15:00:00Z"}]""",
            "sub",
        )
        assertThat(scheduleAdditions(existing, subOnly)).isEmpty()
    }

    @Test
    fun `une recherche Simkl garde le type dans l identifiant`() {
        val hits = parseSimklSearch("""[{"title":"Film","year":2024,"ids":{"simkl":42},"poster":"/posters/a.jpg"}]""", "movie")
        assertThat(hits).hasSize(1)
        assertThat(hits.first().remoteId).isEqualTo("movie:42")
        assertThat(hits.first().posterUrl).isEqualTo("https://simkl.in/posters/a.jpg")
    }
}
