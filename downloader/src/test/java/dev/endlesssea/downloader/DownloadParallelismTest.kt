package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DownloadParallelismTest {
    @Test
    fun `data saver and low memory use a single connection`() {
        assertThat(effectiveDownloadParallelism(3, 6, dataSaver = true, availableMemoryBytes = 2_000_000_000))
            .isEqualTo(DownloadParallelism(1, 1))
        assertThat(effectiveDownloadParallelism(3, 6, dataSaver = false, availableMemoryBytes = 80L * 1024 * 1024))
            .isEqualTo(DownloadParallelism(1, 1))
    }

    @Test
    fun `normal memory keeps the user choice`() {
        assertThat(effectiveDownloadParallelism(2, 4, dataSaver = false, availableMemoryBytes = 800L * 1024 * 1024))
            .isEqualTo(DownloadParallelism(2, 4))
    }

    @Test
    fun `a roomy device honours the 64 task request`() {
        val p = effectiveDownloadParallelism(64, 8, dataSaver = false, availableMemoryBytes = 4_000L * 1024 * 1024)
        assertThat(p.tasks).isEqualTo(64)
        // 64 taches x 8 segments depasserait le plafond de connexions : les
        // segments cedent, les taches sont preservees.
        assertThat(p.tasks * p.parts).isAtMost(MAX_TOTAL_CONNECTIONS)
        assertThat(p.parts).isAtLeast(1)
    }

    @Test
    fun `a modest device reduces the task count instead of trusting the setting`() {
        assertThat(effectiveDownloadParallelism(64, 4, dataSaver = false, availableMemoryBytes = 1_000L * 1024 * 1024).tasks)
            .isEqualTo(8)
        assertThat(effectiveDownloadParallelism(64, 4, dataSaver = false, availableMemoryBytes = 2_000L * 1024 * 1024).tasks)
            .isEqualTo(24)
    }

    @Test
    fun `requests above the ceiling are clamped not rejected`() {
        assertThat(effectiveDownloadParallelism(999, 999, dataSaver = false, availableMemoryBytes = 4_000L * 1024 * 1024).tasks)
            .isEqualTo(MAX_PARALLEL_TASKS)
    }
}
