package dev.endlesssea.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSleepTimerTest {

    @Test
    fun `schedule triggers timeout after set duration and clears state`() = runBlocking {
        val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var now = 1_000L
        var timedOut = 0
        var gate = CompletableDeferred<Unit>()
        val timer = PlayerSleepTimer(
            scope = timerScope,
            nowMs = { now },
            waitMs = {
                gate.await()
                gate = CompletableDeferred()
            },
            onTimeout = { timedOut++ },
        )

        timer.schedule(15)
        assertTrue(timer.state.value.active)
        assertEquals(15, timer.state.value.durationMinutes)
        assertEquals(900_000L, timer.state.value.remainingMs)
        assertNotNull(timer.state.value.endAtMs)

        now += 899_000L
        gate.complete(Unit)
        yield()
        assertEquals(0, timedOut)
        assertTrue(timer.state.value.active)
        assertEquals(1_000L, timer.state.value.remainingMs)

        now += 1_000L
        gate.complete(Unit)
        yield()
        assertEquals(1, timedOut)
        assertFalse(timer.state.value.active)
        assertNull(timer.state.value.endAtMs)
        timerScope.cancel()
    }

    @Test
    fun `extend adjusts remaining time cleanly`() = runBlocking {
        val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var now = 0L
        var timedOut = 0
        val timer = PlayerSleepTimer(
            scope = timerScope,
            nowMs = { now },
            waitMs = { CompletableDeferred<Unit>().await() },
            onTimeout = { timedOut++ },
        )

        timer.schedule(10)
        now = 60_000L // 9 minutes left
        timer.extend(5)
        assertTrue(timer.state.value.active)
        assertEquals(14, timer.state.value.durationMinutes)
        assertEquals(14 * 60_000L, timer.state.value.remainingMs)

        timer.extend(-20)
        assertFalse(timer.state.value.active)
        assertEquals(0, timedOut)
        timerScope.cancel()
    }

    @Test
    fun `cancel and zero duration stop timer without triggering timeout`() = runBlocking {
        val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var timedOut = 0
        val timer = PlayerSleepTimer(
            scope = timerScope,
            nowMs = { 0L },
            waitMs = { CompletableDeferred<Unit>().await() },
            onTimeout = { timedOut++ },
        )

        timer.schedule(10)
        assertTrue(timer.state.value.active)
        timer.cancel()
        assertFalse(timer.state.value.active)
        assertEquals(0, timedOut)

        timer.schedule(5)
        timer.schedule(0)
        assertFalse(timer.state.value.active)
        timerScope.cancel()
    }

    @Test
    fun `end of item mode triggers on notifyItemEnded`() {
        val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var timedOut = 0
        val timer = PlayerSleepTimer(timerScope) { timedOut++ }

        assertFalse(timer.notifyItemEnded())

        timer.scheduleEndOfItem()
        assertTrue(timer.state.value.active)
        assertTrue(timer.state.value.stopAtEndOfItem)

        assertTrue(timer.notifyItemEnded())
        assertEquals(1, timedOut)
        assertFalse(timer.state.value.active)
        timerScope.cancel()
    }

    @Test
    fun `formatSleepRemaining formats minutes and hours`() {
        assertEquals("0:00", formatSleepRemaining(0L))
        assertEquals("1:05", formatSleepRemaining(65_000L))
        assertEquals("1h05", formatSleepRemaining(3_900_000L))
    }
}
