package dev.endlesssea.downloader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

enum class BatteryPauseReason {
    NONE,
    POWER_SAVE_MODE,
    LOW_BATTERY,
    CHARGING_REQUIRED,
}

data class BatteryPowerSnapshot(
    val levelPct: Int = 100,
    val isCharging: Boolean = false,
    val isPowerSaveMode: Boolean = false,
)

data class BatteryAwarePolicy(
    val enabled: Boolean = true,
    val pauseInPowerSaveMode: Boolean = true,
    val minBatteryPct: Int = LowBatteryDownloadPauseWorker.DEFAULT_MIN_BATTERY_PCT,
    val requiresCharging: Boolean = false,
    val requiresUnmeteredNetwork: Boolean = true,
    val autoResumeOnRecovery: Boolean = true,
)

data class BatterySchedulerStatus(
    val snapshot: BatteryPowerSnapshot = BatteryPowerSnapshot(),
    val policy: BatteryAwarePolicy = BatteryAwarePolicy(),
    val pauseReason: BatteryPauseReason = BatteryPauseReason.NONE,
    val pausedByScheduler: Boolean = false,
)

/**
 * Battery- and power-saver-aware download scheduler for `:downloader`.
 *
 * Monitors Android low-power mode ([PowerManager.isPowerSaveMode]), battery level,
 * and charger state via both real-time system broadcasts and periodic WorkManager
 * fallback ([LowBatteryDownloadPauseWorker]). Pauses active background downloads
 * on low battery or battery-saver mode, and auto-resumes when power conditions recover.
 */
class BatteryAwareDownloadScheduler internal constructor(
    private val context: Context?,
    private val engine: DownloadEngine,
    initialPolicy: BatteryAwarePolicy = BatteryAwarePolicy(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val snapshotProvider: () -> BatteryPowerSnapshot,
) {
    constructor(
        context: Context,
        engine: DownloadEngine,
        initialPolicy: BatteryAwarePolicy = BatteryAwarePolicy(),
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    ) : this(
        context = context.applicationContext,
        engine = engine,
        initialPolicy = initialPolicy,
        scope = scope,
        snapshotProvider = { readSystemSnapshot(context.applicationContext) },
    )

    private val mutex = Mutex()

    @Volatile
    private var policy: BatteryAwarePolicy = initialPolicy

    @Volatile
    private var started: Boolean = false

    private val _status = MutableStateFlow(
        BatterySchedulerStatus(
            snapshot = runCatching { snapshotProvider() }.getOrDefault(BatteryPowerSnapshot()),
            policy = initialPolicy,
        ),
    )
    val status: StateFlow<BatterySchedulerStatus> = _status

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            scope.launch { evaluateCurrent() }
        }
    }

    fun start() {
        val appCtx = context ?: return
        if (!started) {
            started = true
            val filter = IntentFilter().apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(Intent.ACTION_BATTERY_OKAY)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            runCatching {
                ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }
        }
        syncPeriodicWorker(appCtx, policy)
        scope.launch { evaluateCurrent() }
    }

    fun stop() {
        val appCtx = context ?: return
        if (started) {
            started = false
            runCatching { appCtx.unregisterReceiver(receiver) }
        }
    }

    fun updatePolicy(nextPolicy: BatteryAwarePolicy) {
        policy = nextPolicy
        context?.let { syncPeriodicWorker(it, nextPolicy) }
        scope.launch { evaluateCurrent() }
    }

    suspend fun evaluateCurrent(): BatteryPauseReason {
        val snap = runCatching { snapshotProvider() }.getOrDefault(BatteryPowerSnapshot())
        return evaluateSnapshot(snap)
    }

    suspend fun evaluateSnapshot(snapshot: BatteryPowerSnapshot): BatteryPauseReason = mutex.withLock {
        val activePolicy = policy
        val reason = evaluatePauseReason(snapshot, activePolicy)
        val prevPaused = _status.value.pausedByScheduler

        val nextPaused = when {
            reason != BatteryPauseReason.NONE -> {
                if (!prevPaused) {
                    runCatching { engine.pauseAllForLowBattery() }
                }
                true
            }
            prevPaused && activePolicy.autoResumeOnRecovery -> {
                runCatching { engine.resumeLowBatteryTasks() }
                false
            }
            else -> false
        }

        _status.value = BatterySchedulerStatus(
            snapshot = snapshot,
            policy = activePolicy,
            pauseReason = reason,
            pausedByScheduler = nextPaused,
        )
        reason
    }

    private fun syncPeriodicWorker(appCtx: Context, activePolicy: BatteryAwarePolicy) {
        if (!activePolicy.enabled) return
        LowBatteryDownloadPauseWorker.scheduleMonitor(
            context = appCtx,
            minBatteryPct = activePolicy.minBatteryPct,
            requiresCharging = activePolicy.requiresCharging,
            requiresUnmeteredNetwork = activePolicy.requiresUnmeteredNetwork,
        )
    }

    companion object {
        fun evaluatePauseReason(
            snapshot: BatteryPowerSnapshot,
            policy: BatteryAwarePolicy,
        ): BatteryPauseReason {
            if (!policy.enabled) return BatteryPauseReason.NONE
            if (policy.requiresCharging && !snapshot.isCharging) {
                return BatteryPauseReason.CHARGING_REQUIRED
            }
            if (policy.pauseInPowerSaveMode && snapshot.isPowerSaveMode && !snapshot.isCharging) {
                return BatteryPauseReason.POWER_SAVE_MODE
            }
            if (LowBatteryDownloadPauseWorker.isBatteryLow(snapshot.levelPct, snapshot.isCharging, policy.minBatteryPct)) {
                return BatteryPauseReason.LOW_BATTERY
            }
            return BatteryPauseReason.NONE
        }

        fun readSystemSnapshot(context: Context): BatteryPowerSnapshot {
            val batteryIntent = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

            val levelPct = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
            } else {
                100
            }
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0
            val powerManager = context.getSystemService(PowerManager::class.java)
            val isPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
            return BatteryPowerSnapshot(
                levelPct = levelPct,
                isCharging = isCharging,
                isPowerSaveMode = isPowerSave,
            )
        }
    }
}
