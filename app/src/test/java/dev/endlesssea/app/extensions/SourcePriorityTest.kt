package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-076/205/223 : santé locale, circuit-breaker, ordre des sources. */
class SourcePriorityTest {

    @Test
    fun `record tracks counts latency ema and consecutive failures`() {
        var stats: SourcePriority.Stats? = null
        stats = SourcePriority.record(stats, success = true, latencyMs = 1000, nowMs = 10)
        stats = SourcePriority.record(stats, success = false, latencyMs = 2000, nowMs = 20)
        stats = SourcePriority.record(stats, success = false, latencyMs = 0, nowMs = 30)
        assertThat(stats.okCount).isEqualTo(1)
        assertThat(stats.failCount).isEqualTo(2)
        assertThat(stats.consecutiveFailures).isEqualTo(2)
        // EMA α=0,25 : 1000 → 1250, latence 0 ignorée.
        assertThat(stats.latencyEmaMs).isEqualTo(1250)
        assertThat(stats.lastOkAtMs).isEqualTo(10)
        assertThat(stats.lastFailAtMs).isEqualTo(30)
    }

    @Test
    fun `success closes the circuit immediately`() {
        var stats: SourcePriority.Stats? = null
        repeat(SourcePriority.CIRCUIT_THRESHOLD) { i ->
            stats = SourcePriority.record(stats, success = false, latencyMs = 500, nowMs = 1000L + i)
        }
        assertThat(SourcePriority.isCircuitOpen(stats, nowMs = 2000)).isTrue()
        stats = SourcePriority.record(stats, success = true, latencyMs = 400, nowMs = 2000)
        assertThat(SourcePriority.isCircuitOpen(stats, nowMs = 2000)).isFalse()
        assertThat(stats!!.consecutiveFailures).isEqualTo(0)
    }

    @Test
    fun `cooldown doubles per extra failure and is capped`() {
        val base = SourcePriority.Stats(
            failCount = 5, consecutiveFailures = 5, lastFailAtMs = 0L,
        )
        // lastFailAtMs = 0 : pas d'échéance calculable.
        assertThat(SourcePriority.circuitOpenUntil(base)).isEqualTo(0)
        val at = 1_000_000L
        val five = base.copy(lastFailAtMs = at)
        assertThat(SourcePriority.circuitOpenUntil(five) - at)
            .isEqualTo(SourcePriority.BREAKER_BASE_MS)
        val seven = base.copy(consecutiveFailures = 7, lastFailAtMs = at)
        assertThat(SourcePriority.circuitOpenUntil(seven) - at)
            .isEqualTo(SourcePriority.BREAKER_BASE_MS * 4)
        val many = base.copy(consecutiveFailures = 60, lastFailAtMs = at)
        assertThat(SourcePriority.circuitOpenUntil(many) - at)
            .isEqualTo(SourcePriority.BREAKER_MAX_MS)
        assertThat(SourcePriority.isCircuitOpen(five, at + SourcePriority.BREAKER_BASE_MS))
            .isFalse()
    }

    @Test
    fun `wilson does not crown a single success`() {
        assertThat(SourcePriority.wilsonLowerBound(1, 1))
            .isLessThan(SourcePriority.wilsonLowerBound(99, 100))
        assertThat(SourcePriority.wilsonLowerBound(0, 0)).isEqualTo(0.0)
        // Source jamais essayée : score neutre, pas punie.
        assertThat(SourcePriority.localScore(null)).isEqualTo(0.5)
    }

    @Test
    fun `order relegates paused and dead sources after healthy ones`() {
        val now = 10_000_000L
        val paused = SourcePriority.Stats(
            failCount = 6, consecutiveFailures = 6, lastFailAtMs = now,
        )
        val stats = mapOf("pause" to paused)
        val statuses = mapOf("morte" to SourceHealthStatus.DOWN)
        val ordered = SourcePriority.orderForSearch(
            sources = listOf("pause", "morte", "saine", "neuve"),
            manualOrder = listOf("pause", "morte", "saine", "neuve"),
            idOf = { it },
            nameOf = { it },
            statsOf = { stats[it] },
            monitorStatusOf = { statuses[it] },
            nowMs = now,
        )
        // L'ordre manuel ne sauve pas une source en pause/morte.
        assertThat(ordered).containsExactly("saine", "neuve", "pause", "morte").inOrder()
    }

    @Test
    fun `manual order wins among healthy sources`() {
        val ordered = SourcePriority.orderForSearch(
            sources = listOf("b", "a"),
            manualOrder = listOf("a", "b"),
            idOf = { it },
            nameOf = { it },
            statsOf = { null },
            monitorStatusOf = { null },
            nowMs = 0,
        )
        assertThat(ordered).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `diagnostic contains no url or secret`() {
        val report = SourcePriority.diagnosticReport(
            listOf(
                Triple(
                    "Source https://exemple.test/?token=secret",
                    SourceHealthStatus.DOWN,
                    SourcePriority.Stats(okCount = 2, failCount = 7, latencyEmaMs = 900),
                ),
            ),
            nowMs = 0,
        )
        assertThat(report).doesNotContain("https://")
        assertThat(report).doesNotContain("secret")
        assertThat(report).contains("en panne")
        assertThat(report).contains("2 réussite(s), 7 échec(s)")
    }
}
