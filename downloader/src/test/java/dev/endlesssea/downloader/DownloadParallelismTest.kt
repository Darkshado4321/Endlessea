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

    @Test
    fun `a low ram device caps the segments per file at eight`() {
        val p = effectiveDownloadParallelism(
            4, 64, dataSaver = false, availableMemoryBytes = 4_000L * 1024 * 1024, lowRamDevice = true,
        )
        assertThat(p.parts).isAtMost(LOW_RAM_PARTS_PER_TASK)
    }

    @Test
    fun `the per source quota defaults to three and never exceeds the total`() {
        val p = effectiveDownloadParallelism(64, 8, dataSaver = false, availableMemoryBytes = 4_000L * 1024 * 1024)
        assertThat(p.perSource).isEqualTo(DEFAULT_TASKS_PER_SOURCE)
        val tiny = effectiveDownloadParallelism(1, 2, dataSaver = false, availableMemoryBytes = 4_000L * 1024 * 1024)
        assertThat(tiny.perSource).isAtMost(tiny.tasks)
    }

    @Test
    fun `the scheduler spreads work across sources instead of flooding one`() {
        // Une file ou la source A domine largement.
        val queue = listOf(
            1 to "a", 2 to "a", 3 to "a", 4 to "a", 5 to "a",
            6 to "b", 7 to "c",
        )
        val limits = DownloadParallelism(tasks = 10, parts = 4, perSource = 2)
        val picked = selectNextDownloads(queue, activeSources = emptyMap(), activeTotal = 0, limits = limits)
        // 2 de A au plus, puis B et C.
        assertThat(picked).containsExactly(1, 2, 6, 7).inOrder()
    }

    @Test
    fun `the scheduler respects downloads already running`() {
        val queue = listOf(1 to "a", 2 to "b")
        val limits = DownloadParallelism(tasks = 3, parts = 4, perSource = 2)
        // La source A a deja 2 taches en cours : son quota est plein.
        val picked = selectNextDownloads(queue, activeSources = mapOf("a" to 2), activeTotal = 2, limits = limits)
        assertThat(picked).containsExactly(2)
    }

    @Test
    fun `the scheduler launches nothing when the global limit is reached`() {
        val queue = listOf(1 to "a")
        val limits = DownloadParallelism(tasks = 2, parts = 4, perSource = 2)
        assertThat(selectNextDownloads(queue, mapOf("b" to 2), activeTotal = 2, limits = limits)).isEmpty()
    }
}
