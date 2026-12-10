package dev.endlesssea.core.diag

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

class PerformanceTrackerTest {

    @Before
    fun setUp() {
        EsLog.clear()
        PerformanceTracker.reset()
    }

    @After
    fun tearDown() {
        EsLog.clear()
        PerformanceTracker.reset()
    }

    @Test
    fun recordAndMeasure_aggregatesMetricsAndFlagsSlowCalls() = runBlocking {
        PerformanceTracker.record(
            operation = "details_remote_load",
            component = "ext.fast",
            elapsedMs = 420L,
            slowThresholdMs = 3_000L,
            detail = "ep=12",
        )
        PerformanceTracker.record(
            operation = "details_remote_load",
            component = "ext.slow",
            elapsedMs = 3_500L,
            slowThresholdMs = 3_000L,
            detail = "ep=24",
        )
        val measured = PerformanceTracker.measure(
            operation = "search_query",
            component = "ext.search",
        ) {
            "ok"
        }
        assertThat(measured).isEqualTo("ok")

        val stats = PerformanceTracker.metrics.value
        val detailStat = stats["details_remote_load"]!!
        assertThat(detailStat.count).isEqualTo(2L)
        assertThat(detailStat.lastMs).isEqualTo(3_500L)
        assertThat(detailStat.avgMs).isEqualTo(1_960L)
        assertThat(detailStat.maxMs).isEqualTo(3_500L)
        assertThat(detailStat.slowCount).isEqualTo(1L)

        val entries = EsLog.entries()
        assertThat(entries.count { it.category == "Performance" }).isEqualTo(3)
        assertThat(entries.first { it.component == "ext.slow" }.recoverable).isFalse()
        assertThat(entries.first { it.component == "ext.fast" }.recoverable).isTrue()
    }
}
