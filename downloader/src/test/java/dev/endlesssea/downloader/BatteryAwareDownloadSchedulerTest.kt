package dev.endlesssea.downloader

import dev.endlesssea.core.model.DownloadProgress
import dev.endlesssea.data.db.DownloadTaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeDownloadEngine : DownloadEngine {
    var lowBatteryPauseCalls = 0
    var lowBatteryResumeCalls = 0

    override suspend fun enqueue(task: DownloadTaskEntity): String = task.id
    override suspend fun pause(taskId: String) {}
    override suspend fun resume(taskId: String) {}
    override suspend fun pauseAllForLowBattery() { lowBatteryPauseCalls++ }
    override suspend fun resumeLowBatteryTasks() { lowBatteryResumeCalls++ }
    override suspend fun cancel(taskId: String, deleteFiles: Boolean) {}
    override suspend fun recoverQueue() {}
    override suspend fun reorder(taskId: String, up: Boolean) {}

    override val progress: Flow<DownloadProgress> = emptyFlow()
    override val progressByTask: Flow<Map<String, DownloadProgress>> = MutableStateFlow(emptyMap())
    override val notifications: Flow<DownloadNotice> = emptyFlow()
    override val runningCount: Flow<Int> = MutableStateFlow(0)
}

class BatteryAwareDownloadSchedulerTest {

    @Test
    fun `pauses active downloads in power-save mode and resumes automatically when disabled`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val engine = FakeDownloadEngine()
            var snapshot = BatteryPowerSnapshot(levelPct = 65, isCharging = false, isPowerSaveMode = false)
            val scheduler = BatteryAwareDownloadScheduler(
                context = null,
                engine = engine,
                initialPolicy = BatteryAwarePolicy(enabled = true, pauseInPowerSaveMode = true, minBatteryPct = 15),
                scope = scope,
                snapshotProvider = { snapshot },
            )

            assertEquals(BatteryPauseReason.NONE, scheduler.evaluateCurrent())
            assertEquals(0, engine.lowBatteryPauseCalls)
            assertFalse(scheduler.status.value.pausedByScheduler)

            snapshot = BatteryPowerSnapshot(levelPct = 60, isCharging = false, isPowerSaveMode = true)
            assertEquals(BatteryPauseReason.POWER_SAVE_MODE, scheduler.evaluateCurrent())
            assertEquals(1, engine.lowBatteryPauseCalls)
            assertTrue(scheduler.status.value.pausedByScheduler)

            // Repeated power-save events do not re-trigger redundant pauses
            assertEquals(BatteryPauseReason.POWER_SAVE_MODE, scheduler.evaluateCurrent())
            assertEquals(1, engine.lowBatteryPauseCalls)

            // Disabling power-save resumes paused tasks
            snapshot = BatteryPowerSnapshot(levelPct = 60, isCharging = false, isPowerSaveMode = false)
            assertEquals(BatteryPauseReason.NONE, scheduler.evaluateCurrent())
            assertEquals(1, engine.lowBatteryResumeCalls)
            assertFalse(scheduler.status.value.pausedByScheduler)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `pauses on low battery while discharging and bypasses when charging`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val engine = FakeDownloadEngine()
            var snapshot = BatteryPowerSnapshot(levelPct = 11, isCharging = false, isPowerSaveMode = false)
            val scheduler = BatteryAwareDownloadScheduler(
                context = null,
                engine = engine,
                initialPolicy = BatteryAwarePolicy(enabled = true, pauseInPowerSaveMode = true, minBatteryPct = 15),
                scope = scope,
                snapshotProvider = { snapshot },
            )

            assertEquals(BatteryPauseReason.LOW_BATTERY, scheduler.evaluateCurrent())
            assertEquals(1, engine.lowBatteryPauseCalls)
            assertTrue(scheduler.status.value.pausedByScheduler)

            // Plugging in the charger clears pause even at low battery %
            snapshot = BatteryPowerSnapshot(levelPct = 11, isCharging = true, isPowerSaveMode = true)
            assertEquals(BatteryPauseReason.NONE, scheduler.evaluateCurrent())
            assertEquals(1, engine.lowBatteryResumeCalls)
            assertFalse(scheduler.status.value.pausedByScheduler)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `evaluatePauseReason respects disabled policy and charging requirement`() {
        val disabled = BatteryAwarePolicy(enabled = false)
        assertEquals(
            BatteryPauseReason.NONE,
            BatteryAwareDownloadScheduler.evaluatePauseReason(
                BatteryPowerSnapshot(levelPct = 5, isCharging = false, isPowerSaveMode = true),
                disabled,
            ),
        )

        val chargeOnly = BatteryAwarePolicy(enabled = true, requiresCharging = true)
        assertEquals(
            BatteryPauseReason.CHARGING_REQUIRED,
            BatteryAwareDownloadScheduler.evaluatePauseReason(
                BatteryPowerSnapshot(levelPct = 95, isCharging = false, isPowerSaveMode = false),
                chargeOnly,
            ),
        )
    }
}
