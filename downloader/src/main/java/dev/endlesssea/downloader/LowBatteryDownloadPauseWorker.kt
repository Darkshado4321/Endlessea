package dev.endlesssea.downloader

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Shared weak-reference bridge so :downloader WorkManager workers can coordinate
 * with the app-injected [DownloadEngine] singleton without circular Hilt deps.
 */
object DownloadWorkerBridge {
    @Volatile
    private var engineRef: WeakReference<DownloadEngine>? = null

    fun bind(engine: DownloadEngine) {
        engineRef = WeakReference(engine)
    }

    internal fun engine(): DownloadEngine? = engineRef?.get()
}

/**
 * WorkManager worker that checks device battery state and pauses active downloads
 * when battery drops below [DEFAULT_MIN_BATTERY_PCT] while discharging, then resumes
 * them once the battery recovers or the charger is connected.
 */
class LowBatteryDownloadPauseWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val engine = DownloadWorkerBridge.engine() ?: return Result.success()
        val thresholdPct = inputData.getInt(KEY_MIN_BATTERY_PCT, DEFAULT_MIN_BATTERY_PCT)
        val requiresCharging = inputData.getBoolean(KEY_REQUIRE_CHARGING, false)
        val batteryIntent = applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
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
        val powerManager = applicationContext.getSystemService(android.os.PowerManager::class.java)
        val isPowerSaveMode = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

        if (shouldPauseForPowerState(levelPct, isCharging, thresholdPct, requiresCharging, isPowerSaveMode)) {
            engine.pauseAllForLowBattery()
        } else {
            engine.resumeLowBatteryTasks()
        }
        return Result.success()
    }

    companion object {
        const val DEFAULT_MIN_BATTERY_PCT = 15
        const val WORK_NAME_PERIODIC = "endless_sea_battery_download_guard"
        const val TAG_BATTERY_GUARD = "battery_download_guard"
        const val KEY_MIN_BATTERY_PCT = "min_battery_pct"
        const val KEY_REQUIRE_CHARGING = "require_charging"
        const val KEY_REQUIRE_UNMETERED = "require_unmetered"

        fun isBatteryLow(
            levelPct: Int,
            isCharging: Boolean,
            minBatteryPct: Int = DEFAULT_MIN_BATTERY_PCT,
        ): Boolean = !isCharging && levelPct in 0..100 && levelPct < minBatteryPct.coerceIn(5, 50)

        fun shouldPauseForPowerState(
            levelPct: Int,
            isCharging: Boolean,
            minBatteryPct: Int = DEFAULT_MIN_BATTERY_PCT,
            requiresCharging: Boolean = false,
            isPowerSaveMode: Boolean = false,
        ): Boolean = (requiresCharging && !isCharging) ||
            (isPowerSaveMode && !isCharging) ||
            isBatteryLow(levelPct, isCharging, minBatteryPct)

        fun buildPeriodicRequest(
            minBatteryPct: Int = DEFAULT_MIN_BATTERY_PCT,
            requiresCharging: Boolean = false,
            requiresUnmeteredNetwork: Boolean = true,
        ) = PeriodicWorkRequestBuilder<LowBatteryDownloadPauseWorker>(
            15L,
            TimeUnit.MINUTES,
        )
            // Keep battery-not-low false on the pause guard itself so it can detect low battery and pause.
            .setConstraints(
                androidx.work.Constraints.Builder()
                    .setRequiredNetworkType(
                        if (requiresUnmeteredNetwork) androidx.work.NetworkType.UNMETERED
                        else androidx.work.NetworkType.CONNECTED,
                    )
                    .setRequiresBatteryNotLow(false)
                    .setRequiresCharging(false)
                    .build(),
            )
            .setInputData(
                workDataOf(
                    KEY_MIN_BATTERY_PCT to minBatteryPct.coerceIn(5, 50),
                    KEY_REQUIRE_CHARGING to requiresCharging,
                    KEY_REQUIRE_UNMETERED to requiresUnmeteredNetwork,
                ),
            )
            .addTag(TAG_BATTERY_GUARD)
            .build()

        fun scheduleMonitor(
            context: Context,
            minBatteryPct: Int = DEFAULT_MIN_BATTERY_PCT,
            requiresCharging: Boolean = false,
            requiresUnmeteredNetwork: Boolean = true,
        ) {
            runCatching {
                val request = buildPeriodicRequest(
                    minBatteryPct = minBatteryPct,
                    requiresCharging = requiresCharging,
                    requiresUnmeteredNetwork = requiresUnmeteredNetwork,
                )
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        WORK_NAME_PERIODIC,
                        ExistingPeriodicWorkPolicy.UPDATE,
                        request,
                    )
            }
        }
    }
}
