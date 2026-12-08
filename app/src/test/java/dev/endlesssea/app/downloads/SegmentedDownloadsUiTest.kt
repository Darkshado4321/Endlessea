package dev.endlesssea.app.downloads

import dev.endlesssea.app.ui.downloads.DownloadFilter
import dev.endlesssea.app.ui.downloads.DownloadRowUi
import dev.endlesssea.app.ui.downloads.DownloadSegmentUi
import dev.endlesssea.app.ui.downloads.DownloadsViewModel
import dev.endlesssea.app.ui.downloads.downsampleSegments
import dev.endlesssea.core.download.DownloadSourceKind
import dev.endlesssea.core.model.DownloadProgress
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadSegmentEntity
import dev.endlesssea.data.db.DownloadSegmentSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentedDownloadsUiTest {

    @Test
    fun `toSegmentUiList computes byte fractions accurately and sorts by idx`() {
        val entities = listOf(
            DownloadSegmentEntity(taskId = "t1", idx = 2, startByte = 200L, endByte = 299L, downloadedBytes = 50L, done = false),
            DownloadSegmentEntity(taskId = "t1", idx = 0, startByte = 0L, endByte = 99L, downloadedBytes = 100L, done = true),
            DownloadSegmentEntity(taskId = "t1", idx = 1, startByte = 100L, endByte = 199L, downloadedBytes = 25L, done = false),
        )

        val ui = DownloadsViewModel.toSegmentUiList(entities)
        assertEquals(listOf(0, 1, 2), ui.map { it.idx })
        assertEquals(1.0f, ui[0].fraction, 0.001f)
        assertTrue(ui[0].done)
        assertEquals(0.25f, ui[1].fraction, 0.001f)
        assertFalse(ui[1].done)
        assertEquals(0.50f, ui[2].fraction, 0.001f)
    }

    @Test
    fun `buildProgressLabel handles segmented direct-file downloads without saying unknown size`() {
        val progress = DownloadProgress(
            taskId = "t1",
            status = DownloadStatus.DOWNLOADING,
            totalBytes = 100L * 1024L * 1024L,
            downloadedBytes = 25L * 1024L * 1024L,
            speedBytesPerSec = 2L * 1024L * 1024L,
            etaSeconds = 37L,
            completedSegments = 1,
            totalSegments = 4,
        )

        val label = DownloadsViewModel.buildProgressLabel(
            status = DownloadStatus.DOWNLOADING.name,
            kind = DownloadSourceKind.DIRECT,
            totalBytes = progress.totalBytes,
            live = progress,
            saved = null,
            completedSegments = 1,
            totalSegments = 4,
        )

        assertTrue(label.contains("25.0 Mo / 100.0 Mo"))
        assertTrue(label.contains("1/4 seg."))
        assertTrue(label.contains("2.0 Mo/s"))
        assertFalse(label.contains("taille finale inconnue"))
    }

    @Test
    fun `buildProgressLabel handles unknown total length HLS segments`() {
        val progress = DownloadProgress(
            taskId = "hls1",
            status = DownloadStatus.DOWNLOADING,
            totalBytes = 0L,
            downloadedBytes = 12L * 1024L * 1024L,
            speedBytesPerSec = 1024L * 1024L,
            etaSeconds = -1L,
            completedSegments = 6,
            totalSegments = 24,
        )

        val label = DownloadsViewModel.buildProgressLabel(
            status = DownloadStatus.DOWNLOADING.name,
            kind = DownloadSourceKind.HLS,
            totalBytes = 0L,
            live = progress,
            saved = DownloadSegmentSnapshot("hls1", bytes = 12L, doneCount = 6, totalCount = 24),
            completedSegments = 6,
            totalSegments = 24,
        )

        assertTrue(label.contains("12.0 Mo téléchargés"))
        assertTrue(label.contains("6/24 segments"))
    }

    @Test
    fun `computeFilterCounts tallies active paused scheduled failed and completed items`() {
        val rows = listOf(
            sampleRow("1", DownloadStatus.DOWNLOADING.name),
            sampleRow("2", DownloadStatus.QUEUED.name),
            sampleRow("3", DownloadStatus.PAUSED.name),
            sampleRow("4", DownloadStatus.PAUSED.name, scheduledAt = 1_800_000_000_000L),
            sampleRow("5", DownloadStatus.FAILED.name),
            sampleRow("6", DownloadStatus.COMPLETED.name),
            sampleRow("7", DownloadStatus.COMPLETED.name),
        )

        val counts = DownloadsViewModel.computeFilterCounts(rows)
        assertEquals(7, counts[DownloadFilter.TOUS])
        assertEquals(2, counts[DownloadFilter.EN_COURS])
        assertEquals(1, counts[DownloadFilter.PAUSE])
        assertEquals(1, counts[DownloadFilter.PLANIFIE])
        assertEquals(1, counts[DownloadFilter.ECHEC])
        assertEquals(2, counts[DownloadFilter.TERMINE])
    }

    @Test
    fun `downsampleSegments keeps bar count bounded for long HLS playlists`() {
        val segs = (0 until 64).map { idx ->
            DownloadSegmentUi(idx = idx, fraction = if (idx < 32) 1f else 0f, done = idx < 32)
        }
        val bars = downsampleSegments(segs, maxBars = 16)
        assertEquals(16, bars.size)
        assertEquals(1f, bars.first(), 0.001f)
        assertEquals(0f, bars.last(), 0.001f)
    }

    private fun sampleRow(id: String, status: String, scheduledAt: Long? = null) = DownloadRowUi(
        id = id,
        title = "Episode $id",
        detail = "Server · 1080p",
        status = status,
        fraction = 0.5f,
        progressLabel = "",
        error = null,
        scheduledAtEpochMs = scheduledAt,
    )
}
