package dev.endlesssea.app.max13d

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.downloads.DownloadFilter
import dev.endlesssea.app.ui.downloads.DownloadRowUi
import dev.endlesssea.app.ui.downloads.DownloadsViewModel
import dev.endlesssea.app.ui.downloads.formatFriendlyDownloadError
import org.junit.Test

/** §max13d « voit tout » : régressions des corrections d'audit exhaustif. */
class Max13dAuditFixesTest {

    private fun row(
        status: String,
        scheduledAt: Long? = null,
        error: String? = null,
    ) = DownloadRowUi(
        id = "x", title = "X", detail = "", status = status, fraction = 0f,
        progressLabel = "", error = error, scheduledAtEpochMs = scheduledAt,
    )

    @Test
    fun `verifying and merging are in progress, not invisible`() {
        assertThat(
            DownloadsViewModel.matchesFilter(row("VERIFYING"), DownloadFilter.EN_COURS),
        ).isTrue()
        assertThat(
            DownloadsViewModel.matchesFilter(row("MERGING"), DownloadFilter.EN_COURS),
        ).isTrue()
        assertThat(
            DownloadsViewModel.matchesFilter(row("CANCELLED"), DownloadFilter.EN_COURS),
        ).isFalse()
    }

    @Test
    fun `completed with leftover schedule is not planned`() {
        assertThat(
            DownloadsViewModel.matchesFilter(
                row("COMPLETED", scheduledAt = 123L), DownloadFilter.PLANIFIE,
            ),
        ).isFalse()
        assertThat(
            DownloadsViewModel.matchesFilter(
                row("FAILED", error = "off_peak_wait"), DownloadFilter.PLANIFIE,
            ),
        ).isFalse()
        assertThat(
            DownloadsViewModel.matchesFilter(
                row("PAUSED", scheduledAt = 123L), DownloadFilter.PLANIFIE,
            ),
        ).isTrue()
    }

    @Test
    fun `sentinel errors are never shown raw`() {
        assertThat(formatFriendlyDownloadError("charging_wait"))
            .isEqualTo("En attente de charge")
        assertThat(formatFriendlyDownloadError("storage_wait"))
            .isEqualTo("En attente d'espace de stockage")
        assertThat(formatFriendlyDownloadError("off_peak_wait"))
            .isEqualTo("En attente des heures creuses")
        assertThat(formatFriendlyDownloadError("some_future_code"))
            .doesNotContain("some_future_code")
        // Une vraie erreur lisible reste affichée.
        assertThat(formatFriendlyDownloadError("HTTP 503 Service Unavailable"))
            .contains("503")
    }

    @Test
    fun `nan fraction does not poison remaining bytes`() {
        val item = DlItem(
            id = "n", title = "N", seriesKey = "s", seriesTitle = "S",
            status = "DOWNLOADING", totalBytes = 1_000L, fraction = Float.NaN,
            createdAt = 0L, targetUri = "", episodeId = null, quality = "720p",
            hasLocalSubtitles = false, hasSha256 = false, error = null,
        )
        assertThat(item.remainingBytes).isEqualTo(1_000L)
    }
}
