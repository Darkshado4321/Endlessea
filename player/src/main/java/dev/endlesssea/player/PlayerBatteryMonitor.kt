package dev.endlesssea.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

const val LOW_BATTERY_PAUSE_THRESHOLD_PCT = 15

fun computeBatteryPercent(level: Int, scale: Int): Int {
    if (level < 0 || scale <= 0) return -1
    return ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
}

fun isLowBatteryThresholdReached(
    percent: Int,
    isCharging: Boolean,
    thresholdPct: Int = LOW_BATTERY_PAUSE_THRESHOLD_PCT,
): Boolean = !isCharging && percent in 0 until thresholdPct.coerceIn(1, 50)

/**
 * Monitors battery level during playback and triggers [onLowBatteryPause]
 * once when battery drops strictly below [thresholdPct] while discharging.
 */
class PlayerBatteryMonitor(
    private val context: Context,
    private val thresholdPct: Int = LOW_BATTERY_PAUSE_THRESHOLD_PCT,
    private val onLowBatteryPause: (Int) -> Unit,
) {
    private val appContext = context.applicationContext
    private val _lowBatteryWarningPercent = MutableStateFlow<Int?>(null)
    val lowBatteryWarningPercent: StateFlow<Int?> = _lowBatteryWarningPercent.asStateFlow()

    private var registered = false
    private var pausedTriggeredForDrop = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            handleBatteryIntent(intent)
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.getOrNull()
        registered = true
        handleBatteryIntent(sticky)
    }

    fun dismissWarning() {
        _lowBatteryWarningPercent.value = null
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    private fun handleBatteryIntent(intent: Intent?) {
        if (intent == null) return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
        val pct = computeBatteryPercent(level, scale)
        if (isLowBatteryThresholdReached(pct, isCharging, thresholdPct)) {
            if (!pausedTriggeredForDrop) {
                pausedTriggeredForDrop = true
                _lowBatteryWarningPercent.value = pct
                onLowBatteryPause(pct)
            }
        } else if (isCharging || pct >= thresholdPct) {
            pausedTriggeredForDrop = false
            if (isCharging) _lowBatteryWarningPercent.value = null
        }
    }
}
