package dev.endlesssea.app.ui.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §balayage-I : résumé de stockage borné (pas un recalcul par tick). */
class SweepIStorageThrottleTest {

    private fun row(status: String, bytes: Long) = DownloadRowUi(
        id = status + bytes, title = "t", detail = "", status = status,
        fraction = 0.5f, progressLabel = "", error = null,
        totalBytes = bytes, seriesKey = "s", seriesTitle = "S",
    )

    @Test
    fun `same signature within interval is skipped`() {
        val sig = StorageSummaryThrottle.signature(listOf(row("DOWNLOADING", 10_000_000L)))
        assertThat(
            StorageSummaryThrottle.shouldRefresh(sig, 1_000L, sig, 2_000L),
        ).isFalse()
    }

    @Test
    fun `status change or interval or force refreshes`() {
        val a = StorageSummaryThrottle.signature(listOf(row("DOWNLOADING", 10_000_000L)))
        val b = StorageSummaryThrottle.signature(listOf(row("COMPLETED", 10_000_000L)))
        assertThat(a).isNotEqualTo(b)
        assertThat(StorageSummaryThrottle.shouldRefresh(a, 1_000L, b, 2_000L)).isTrue()
        assertThat(
            StorageSummaryThrottle.shouldRefresh(
                a, 1_000L, a, 1_000L + StorageSummaryThrottle.MIN_INTERVAL_MS,
            ),
        ).isTrue()
        assertThat(StorageSummaryThrottle.shouldRefresh(a, 1_000L, a, 2_000L, force = true))
            .isTrue()
        assertThat(StorageSummaryThrottle.shouldRefresh(null, 0L, a, 0L)).isTrue()
    }
}
