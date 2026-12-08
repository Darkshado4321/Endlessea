package dev.endlesssea.app.analytics

import dev.endlesssea.app.ui.analytics.LocalAnalyticsViewModel
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadTaskEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalAnalyticsAggregationTest {

    private fun task(
        id: String,
        status: DownloadStatus,
        bytes: Long,
        atMs: Long,
    ) = DownloadTaskEntity(
        id = id,
        url = "https://example.com/$id.mp4",
        streamType = "DIRECT_FILE",
        targetUri = "file:///tmp/$id.mp4",
        fileName = "$id.mp4",
        totalBytes = bytes,
        status = status.name,
        createdAt = atMs,
        updatedAt = atMs,
    )

    @Test
    fun `computeDownloadTrendBuckets aggregates tasks per day over requested window`() {
        val now = 1_765_100_000_000L
        val oneDayMs = 24L * 60L * 60L * 1000L
        val tasks = listOf(
            task("t1", DownloadStatus.COMPLETED, 100L * 1024L * 1024L, now - 1_000L),
            task("t2", DownloadStatus.COMPLETED, 50L * 1024L * 1024L, now - 2_000L),
            task("t3", DownloadStatus.COMPLETED, 200L * 1024L * 1024L, now - 2 * oneDayMs),
            task("t4", DownloadStatus.COMPLETED, 500L * 1024L * 1024L, now - 15 * oneDayMs),
        )

        val week = LocalAnalyticsViewModel.computeDownloadTrendBuckets(tasks, windowDays = 7, nowMs = now)
        assertEquals(7, week.size)
        assertEquals(3, week.sumOf { it.count })
        assertEquals(350f, week.sumOf { it.totalMegabytes.toDouble() }.toFloat(), 1f)

        val month = LocalAnalyticsViewModel.computeDownloadTrendBuckets(tasks, windowDays = 30, nowMs = now)
        assertEquals(30, month.size)
        assertEquals(4, month.sumOf { it.count })
        assertEquals(850f, month.sumOf { it.totalMegabytes.toDouble() }.toFloat(), 1f)
    }

    @Test
    fun `computeSuccessRatePct calculates ratio across completed and failed tasks`() {
        val now = 1_765_100_000_000L
        val empty = LocalAnalyticsViewModel.computeSuccessRatePct(emptyList())
        assertEquals(100, empty)

        val tasks = listOf(
            task("1", DownloadStatus.COMPLETED, 100L, now),
            task("2", DownloadStatus.COMPLETED, 100L, now),
            task("3", DownloadStatus.COMPLETED, 100L, now),
            task("4", DownloadStatus.FAILED, 0L, now),
            task("5", DownloadStatus.PAUSED, 50L, now),
        )
        assertEquals(75, LocalAnalyticsViewModel.computeSuccessRatePct(tasks))
    }
}
