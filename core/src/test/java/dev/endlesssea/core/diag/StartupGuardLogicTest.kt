package dev.endlesssea.core.diag

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StartupGuardLogicTest {

    private val now = 1_700_000_000_000L
    private val minute = 60_000L

    @Test
    fun `no crash and single crash start normally`() {
        assertThat(StartupGuardLogic.onLaunch(StartupGuardLogic.State(), now).safeMode).isFalse()
        val one = StartupGuardLogic.onCrash(StartupGuardLogic.State(), now - minute)
        val decision = StartupGuardLogic.onLaunch(one, now)
        assertThat(decision.safeMode).isFalse()
        assertThat(decision.recentCrashes).isEqualTo(1)
    }

    @Test
    fun `repeated crashes inside the window trigger safe mode`() {
        var state = StartupGuardLogic.State()
        state = StartupGuardLogic.onCrash(state, now - 5 * minute)
        state = StartupGuardLogic.onCrash(state, now - minute)
        val decision = StartupGuardLogic.onLaunch(state, now)
        assertThat(decision.safeMode).isTrue()
        assertThat(decision.recentCrashes).isEqualTo(2)
    }

    @Test
    fun `old crashes outside the window are pruned`() {
        var state = StartupGuardLogic.State()
        state = StartupGuardLogic.onCrash(state, now - StartupGuardLogic.WINDOW_MS - minute)
        state = StartupGuardLogic.onCrash(state, now - StartupGuardLogic.WINDOW_MS - 2 * minute)
        val decision = StartupGuardLogic.onLaunch(state, now)
        assertThat(decision.safeMode).isFalse()
        assertThat(decision.state.crashTimestamps).isEmpty()
    }

    @Test
    fun `stable session and manual clear reset the history`() {
        var state = StartupGuardLogic.State()
        state = StartupGuardLogic.onCrash(state, now - minute)
        state = StartupGuardLogic.onCrash(state, now)
        assertThat(StartupGuardLogic.onLaunch(StartupGuardLogic.onStable(), now).safeMode).isFalse()
        assertThat(StartupGuardLogic.onLaunch(StartupGuardLogic.onManualClear(), now).safeMode).isFalse()
    }

    @Test
    fun `history is capped and far future timestamps are ignored`() {
        var state = StartupGuardLogic.State()
        repeat(25) { state = StartupGuardLogic.onCrash(state, now - it * 1000L) }
        assertThat(state.crashTimestamps.size).isAtMost(StartupGuardLogic.MAX_HISTORY)

        val skewed = StartupGuardLogic.State(listOf(now + 7 * 24 * 60 * minute, now + 8 * 24 * 60 * minute))
        assertThat(StartupGuardLogic.onLaunch(skewed, now).safeMode).isFalse()
    }
}
