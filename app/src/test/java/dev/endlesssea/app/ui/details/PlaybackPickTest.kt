package dev.endlesssea.app.ui.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackPickTest {
    private val episodes = listOf(
        PlayableEpisode("e1", 1, 1f),
        PlayableEpisode("e2", 1, 2f),
        PlayableEpisode("e3", 1, 3f),
    )

    @Test fun finishedEpisodeDoesNotRestartAtTheFirst() {
        val next = nextEpisodeToPlay(episodes, listOf(WatchPoint("e1", 1_200_000, watched = true, updatedAt = 10)))
        assertEquals("e2", next?.id)
    }

    @Test fun unfinishedProgressWinsOverALaterUnwatchedEpisode() {
        val next = nextEpisodeToPlay(
            episodes,
            listOf(
                WatchPoint("e1", 1_200_000, watched = true, updatedAt = 10),
                WatchPoint("e2", 90_000, watched = false, updatedAt = 20),
            ),
        )
        assertEquals("e2", next?.id)
    }

    @Test fun allWatchedStaysOnTheLastEpisode() {
        val next = nextEpisodeToPlay(
            episodes,
            episodes.map { WatchPoint(it.id, 1, watched = true, updatedAt = 1) },
        )
        assertEquals("e3", next?.id)
    }

    @Test fun emptyCatalogHasNoTarget() {
        assertNull(nextEpisodeToPlay(emptyList(), emptyList()))
    }

    @Test fun tapBetweenTwoSelectedEpisodesFillsTheRange() {
        val shown = listOf("a", "b", "c", "d", "e")
        val filled = selectionAfterTap(shown, setOf("a", "e"), "c")
        assertEquals(setOf("a", "b", "c", "d", "e"), filled)
    }

    @Test fun tapOutsideTheRangeOnlyTogglesThatEpisode() {
        val shown = listOf("a", "b", "c", "d")
        assertEquals(setOf("a", "d"), selectionAfterTap(shown, setOf("a"), "d"))
        assertEquals(setOf("d"), selectionAfterTap(shown, setOf("a", "d"), "a"))
    }
}
