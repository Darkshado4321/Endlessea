package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §telechargements — la limite par hôte doit reculer vite et revenir lentement,
 * faute de quoi « 64 téléchargements simultanés » se traduit par un 429.
 */
class HostConcurrencyControllerTest {

    @Test
    fun `an unknown host starts at the full cap`() {
        val c = HostConcurrencyController()
        assertThat(c.effectiveLimit("exemple.test", 32)).isEqualTo(32)
        assertThat(c.effectiveLimit(null, 32)).isEqualTo(32)
        assertThat(c.effectiveLimit("   ", 32)).isEqualTo(32)
    }

    @Test
    fun `a failure halves the limit`() {
        val c = HostConcurrencyController()
        assertThat(c.recordFailure("exemple.test", 32)).isEqualTo(16)
        assertThat(c.recordFailure("exemple.test", 32)).isEqualTo(8)
        assertThat(c.effectiveLimit("exemple.test", 32)).isEqualTo(8)
    }

    @Test
    fun `the limit never falls below one`() {
        val c = HostConcurrencyController()
        repeat(20) { c.recordFailure("exemple.test", 32) }
        assertThat(c.effectiveLimit("exemple.test", 32)).isEqualTo(1)
    }

    @Test
    fun `recovery is slow and needs a streak of successes`() {
        val c = HostConcurrencyController(increaseStreakThreshold = 3)
        c.recordFailure("exemple.test", 8) // 4
        c.recordSuccess("exemple.test", 8)
        c.recordSuccess("exemple.test", 8)
        // Pas encore : la serie n'est pas atteinte.
        assertThat(c.effectiveLimit("exemple.test", 8)).isEqualTo(4)
        c.recordSuccess("exemple.test", 8)
        assertThat(c.effectiveLimit("exemple.test", 8)).isEqualTo(5)
    }

    @Test
    fun `hosts are independent and case insensitive`() {
        val c = HostConcurrencyController()
        c.recordFailure("Lent.test", 16)
        assertThat(c.effectiveLimit("LENT.TEST", 16)).isEqualTo(8)
        assertThat(c.effectiveLimit("rapide.test", 16)).isEqualTo(16)
    }

    @Test
    fun `a lower cap always wins over what was learned`() {
        val c = HostConcurrencyController()
        // Appris : 16. Mais le mode economie impose 2.
        assertThat(c.effectiveLimit("exemple.test", 2)).isAtMost(2)
    }

    @Test
    fun `reset forgets everything`() {
        val c = HostConcurrencyController()
        c.recordFailure("exemple.test", 32)
        c.reset()
        assertThat(c.effectiveLimit("exemple.test", 32)).isEqualTo(32)
    }
}
