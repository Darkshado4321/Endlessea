package dev.endlesssea.app.extensions

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SourceHealthFreshnessTest {
    private val now = 1_000_000_000L

    private fun report(
        status: SourceHealthStatus = SourceHealthStatus.HEALTHY,
        checkedAtMs: Long,
    ) = SourceHealthReport("pkg", "Source", status, checkedAtMs = checkedAtMs)

    @Test
    fun `recent reports keep their measured status`() {
        val recent = report(checkedAtMs = now - SOURCE_HEALTH_MAX_AGE_MS)
        assertThat(effectiveSourceHealthStatus(recent, now)).isEqualTo(SourceHealthStatus.HEALTHY)
        assertThat(isSourceHealthStale(recent, now)).isFalse()
    }

    @Test
    fun `reports older than seven days become unknown`() {
        val old = report(checkedAtMs = now - SOURCE_HEALTH_MAX_AGE_MS - 1L)
        assertThat(effectiveSourceHealthStatus(old, now)).isEqualTo(SourceHealthStatus.UNKNOWN)
        assertThat(isSourceHealthStale(old, now)).isTrue()
    }

    @Test
    fun `checking status remains visible while a new probe runs`() {
        val checking = report(SourceHealthStatus.CHECKING, checkedAtMs = 0L)
        assertThat(effectiveSourceHealthStatus(checking, now)).isEqualTo(SourceHealthStatus.CHECKING)
        assertThat(isSourceHealthStale(checking, now)).isFalse()
    }

    @Test
    fun `missing timestamp cannot certify a source`() {
        assertThat(effectiveSourceHealthStatus(report(checkedAtMs = 0L), now))
            .isEqualTo(SourceHealthStatus.UNKNOWN)
    }
}
