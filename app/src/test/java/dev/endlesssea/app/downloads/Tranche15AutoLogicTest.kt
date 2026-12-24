package dev.endlesssea.app.downloads

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.max13d.DlItem
import dev.endlesssea.app.max13d.KeepNextPlanner
import dev.endlesssea.app.max13d.QuotaPlanner
import org.junit.Test

class Tranche15AutoLogicTest {
    @Test
    fun `auto plan interleaves series`() {
        val candidates = (1..4).map {
            AutoCandidate("a$it", "series-a", number = it.toFloat())
        } + (1..4).map {
            AutoCandidate("b$it", "series-b", number = it.toFloat())
        }
        val plan = AutoDownloadPlanner.plan(
            candidates,
            AutoDownloadRules(
                optInSeries = setOf("series-a", "series-b"),
                wifiOnly = false, cap = 4,
            ),
        )
        assertThat(plan.toEnqueue.map { it.episodeId })
            .containsExactly("a1", "b1", "a2", "b2").inOrder()
    }

    @Test
    fun `pinned watched download is never auto deleted`() {
        val plan = AutoDeletePlanner.plan(
            listOf(
                WatchedDownload("pinned", "ep1", 1f, 0L, pinned = true),
                WatchedDownload("free", "ep2", 1f, 0L),
            ),
            AutoDeleteRules(enabled = true, delayHours = 0, graceHours = 0),
            scheduled = emptyMap(), nowEpochMs = 10_000L,
        )
        assertThat(plan.schedule.keys).containsExactly("free")
    }

    private fun item(
        id: String, createdAt: Long, watched: Float, bytes: Long = 100L,
    ) = DlItem(
        id = id, title = id, seriesKey = "s", seriesTitle = "S",
        status = "COMPLETED", totalBytes = bytes, fraction = 1f,
        createdAt = createdAt, targetUri = "file:///$id.mkv",
        episodeId = id, quality = "720p", hasLocalSubtitles = true,
        hasSha256 = true, error = null, watchedFraction = watched,
        updatedAt = createdAt,
    )

    @Test
    fun `quota proposes watched first and keep next keeps unwatched`() {
        val items = listOf(
            item("unwatched-old", 1L, 0f),
            item("watched-new", 2L, 1f),
            item("unwatched-new", 3L, 0f),
        )
        assertThat(QuotaPlanner.propose(items, 200L, emptySet()).ids)
            .containsExactly("watched-new")
        assertThat(KeepNextPlanner.propose(items, 1, emptySet()).ids)
            .containsExactly("watched-new", "unwatched-new").inOrder()
    }
}
