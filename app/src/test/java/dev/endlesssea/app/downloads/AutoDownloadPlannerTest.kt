package dev.endlesssea.app.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-113/114 (tranche 4) — règles auto-téléchargement et suppression. */
class AutoDownloadPlannerTest {

    private fun candidate(
        episode: String,
        media: String = "ext:serie",
        category: String? = null,
        season: Int? = 1,
        number: Float = 1f,
        downloaded: Boolean = false,
        queued: Boolean = false,
        watched: Boolean = false,
    ) = AutoCandidate(episode, media, category, season, number, downloaded, queued, watched)

    private fun rules(
        series: Set<String> = setOf("ext:serie"),
        categories: Set<String> = emptySet(),
        excluded: Set<String> = emptySet(),
        wifiOnly: Boolean = true,
        onWifi: Boolean = true,
        cap: Int = 3,
        ahead: Int = 0,
    ) = AutoDownloadRules(series, categories, excluded, wifiOnly, onWifi, cap, ahead)

    @Test
    fun `nothing is enqueued without opt in`() {
        val plan = AutoDownloadPlanner.plan(
            listOf(candidate("e1")),
            rules(series = emptySet()),
        )
        assertThat(plan.toEnqueue).isEmpty()
        assertThat(plan.skipped["e1"]).isEqualTo(AutoSkipReason.NOT_OPTED_IN)
    }

    @Test
    fun `wifi only by default blocks mobile data`() {
        val plan = AutoDownloadPlanner.plan(
            listOf(candidate("e1")),
            rules(onWifi = false),
        )
        assertThat(plan.toEnqueue).isEmpty()
        assertThat(plan.skipped["e1"]).isEqualTo(AutoSkipReason.WIFI_REQUIRED)
        // L'utilisateur peut explicitement autoriser le mobile.
        val allowed = AutoDownloadPlanner.plan(
            listOf(candidate("e1")),
            rules(wifiOnly = false, onWifi = false),
        )
        assertThat(allowed.toEnqueue.map { it.episodeId }).containsExactly("e1")
    }

    @Test
    fun `cap is explicit and never exceeded`() {
        val candidates = (1..10).map { candidate("e$it", number = it.toFloat()) }
        val plan = AutoDownloadPlanner.plan(candidates, rules(cap = 3))
        assertThat(plan.toEnqueue.map { it.episodeId }).containsExactly("e1", "e2", "e3").inOrder()
        assertThat(plan.skipped["e4"]).isEqualTo(AutoSkipReason.CAP_REACHED)
    }

    @Test
    fun `download ahead window starts at first unwatched missing episode`() {
        val candidates = listOf(
            candidate("e1", number = 1f, downloaded = true, watched = true),
            candidate("e2", number = 2f, watched = true),
            candidate("e3", number = 3f),
            candidate("e4", number = 4f),
            candidate("e5", number = 5f),
        )
        val plan = AutoDownloadPlanner.plan(candidates, rules(cap = 10, ahead = 2))
        assertThat(plan.toEnqueue.map { it.episodeId }).containsExactly("e3", "e4").inOrder()
        assertThat(plan.skipped["e5"]).isEqualTo(AutoSkipReason.BEYOND_AHEAD_WINDOW)
        assertThat(plan.skipped["e2"]).isEqualTo(AutoSkipReason.WATCHED)
    }

    @Test
    fun `category opt in and exclusion priority`() {
        val candidates = listOf(
            candidate("a1", media = "ext:a", category = "ANIME"),
            candidate("b1", media = "ext:b", category = "ANIME"),
            candidate("c1", media = "ext:c", category = "SERIES"),
        )
        val plan = AutoDownloadPlanner.plan(
            candidates,
            rules(series = emptySet(), categories = setOf("ANIME"), excluded = setOf("ext:b")),
        )
        assertThat(plan.toEnqueue.map { it.episodeId }).containsExactly("a1")
        assertThat(plan.skipped["b1"]).isEqualTo(AutoSkipReason.EXCLUDED)
        assertThat(plan.skipped["c1"]).isEqualTo(AutoSkipReason.NOT_OPTED_IN)
    }

    @Test
    fun `already downloaded or queued are skipped`() {
        val plan = AutoDownloadPlanner.plan(
            listOf(
                candidate("e1", number = 1f, downloaded = true),
                candidate("e2", number = 2f, queued = true),
                candidate("e3", number = 3f),
            ),
            rules(),
        )
        assertThat(plan.toEnqueue.map { it.episodeId }).containsExactly("e3")
    }

    // ------------------------------------------------------------ suppression

    private fun watched(task: String, fraction: Float, at: Long) =
        WatchedDownload(task, "ep-$task", fraction, at)

    @Test
    fun `auto delete needs threshold and delay then grace`() {
        val hour = 3_600_000L
        val now = 100 * hour
        val downloads = listOf(
            watched("seen", fraction = 0.95f, at = now - 25 * hour),
            watched("half", fraction = 0.5f, at = now - 25 * hour),
            watched("recent", fraction = 1f, at = now - 2 * hour),
        )
        val rules = AutoDeleteRules(enabled = true, thresholdPct = 90, delayHours = 24, graceHours = 1)
        val plan = AutoDeletePlanner.plan(downloads, rules, scheduled = emptyMap(), nowEpochMs = now)
        // Programmée seulement, pas effacée : fenêtre d'annulation d'abord.
        assertThat(plan.deleteNow).isEmpty()
        assertThat(plan.schedule).containsExactly("seen", now + hour)
    }

    @Test
    fun `auto delete fires after grace unless cancelled`() {
        val hour = 3_600_000L
        val now = 100 * hour
        val downloads = listOf(watched("seen", 1f, now - 50 * hour))
        val scheduled = mapOf("seen" to now - hour)
        val rules = AutoDeleteRules(enabled = true, thresholdPct = 90, delayHours = 24)
        assertThat(
            AutoDeletePlanner.plan(downloads, rules, scheduled, now).deleteNow,
        ).containsExactly("seen")
        val cancelled = AutoDeletePlanner.plan(
            downloads, rules.copy(cancelledTaskIds = setOf("seen")), scheduled, now,
        )
        assertThat(cancelled.deleteNow).isEmpty()
        assertThat(cancelled.forget).containsExactly("seen")
    }

    @Test
    fun `disabling auto delete forgets scheduled deletions`() {
        val plan = AutoDeletePlanner.plan(
            downloads = listOf(watched("seen", 1f, 0L)),
            rules = AutoDeleteRules(enabled = false),
            scheduled = mapOf("seen" to 123L),
            nowEpochMs = 999L,
        )
        assertThat(plan.deleteNow).isEmpty()
        assertThat(plan.schedule).isEmpty()
        assertThat(plan.forget).containsExactly("seen")
    }

    @Test
    fun `watched fraction from history`() {
        assertThat(AutoDeletePlanner.watchedFraction(true, 0, 0)).isEqualTo(1f)
        assertThat(AutoDeletePlanner.watchedFraction(false, 900, 1_000)).isWithin(0.001f).of(0.9f)
        assertThat(AutoDeletePlanner.watchedFraction(false, 5_000, 1_000)).isEqualTo(1f)
        assertThat(AutoDeletePlanner.watchedFraction(false, 10, 0)).isEqualTo(0f)
    }
}
