package dev.endlesssea.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BatterySaverConfig(
    /** Explicit manual user override (`true` = force on, `false` = force off, `null` = automatic). */
    val userOverride: Boolean? = null,
    val autoEnableOnSystemPowerSave: Boolean = true,
    val autoEnableBelowBatteryPct: Int = 20,
    val maxVideoHeightPx: Int = 720,
    val disableGpuEffects: Boolean = true,
    val disableAmbientEffects: Boolean = true,
    val pollIntervalMs: Long = 2_500L,
)

enum class BatterySaverTrigger(val label: String) {
    OFF("Désactivé"),
    USER("Manuel"),
    SYSTEM_POWER_SAVE("Économie système"),
    LOW_BATTERY("Batterie faible"),
}

data class BatterySaverState(
    val active: Boolean = false,
    val trigger: BatterySaverTrigger = BatterySaverTrigger.OFF,
    val batteryPercent: Int = -1,
    val isCharging: Boolean = false,
    val systemPowerSave: Boolean = false,
    val capVideoHeightPx: Int? = null,
    val pollIntervalMs: Long = 1_000L,
    val suppressGpuShaders: Boolean = false,
    val suppressBackgroundNetworkLookups: Boolean = false,
)

fun evaluatePlayerBatterySaver(
    batteryPct: Int,
    isCharging: Boolean,
    isPowerSaveMode: Boolean,
    config: BatterySaverConfig,
): BatterySaverState {
    val trigger = when {
        config.userOverride == false -> BatterySaverTrigger.OFF
        config.userOverride == true -> BatterySaverTrigger.USER
        config.autoEnableOnSystemPowerSave && isPowerSaveMode -> BatterySaverTrigger.SYSTEM_POWER_SAVE
        !isCharging && batteryPct in 0 until config.autoEnableBelowBatteryPct.coerceIn(5, 50) ->
            BatterySaverTrigger.LOW_BATTERY
        else -> BatterySaverTrigger.OFF
    }
    val active = trigger != BatterySaverTrigger.OFF
    return BatterySaverState(
        active = active,
        trigger = trigger,
        batteryPercent = batteryPct,
        isCharging = isCharging,
        systemPowerSave = isPowerSaveMode,
        capVideoHeightPx = if (active) config.maxVideoHeightPx.coerceAtLeast(360) else null,
        pollIntervalMs = if (active) config.pollIntervalMs.coerceAtLeast(1_500L) else 1_000L,
        suppressGpuShaders = active && config.disableGpuEffects,
        suppressBackgroundNetworkLookups = active,
    )
}

/**
 * Monitors Android battery & PowerManager power-save state (plus manual user override)
 * to throttle player GPU effects, ABR resolution, polling cadence, and background lookups.
 */
class PlayerBatterySaverController(
    context: Context,
    initialConfig: BatterySaverConfig = BatterySaverConfig(),
) {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private var config: BatterySaverConfig = initialConfig
    private var lastBatteryPct: Int = -1
    private var lastCharging: Boolean = false
    private var registered: Boolean = false

    private val _state = MutableStateFlow(
        evaluatePlayerBatterySaver(
            batteryPct = -1,
            isCharging = false,
            isPowerSaveMode = powerManager?.isPowerSaveMode == true,
            config = initialConfig,
        ),
    )
    val state: StateFlow<BatterySaverState> = _state.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                readBatteryIntent(intent)
            }
            recompute()
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.getOrNull()
        registered = true
        if (sticky != null) readBatteryIntent(sticky)
        recompute()
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { appContext.unregisterReceiver(receiver) }
    }

    fun setUserEnabled(enabled: Boolean?) {
        config = config.copy(userOverride = enabled)
        recompute()
    }

    fun toggleUserMode() {
        val next = !_state.value.active
        setUserEnabled(next)
    }

    private fun readBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        lastCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
        val pct = computeBatteryPercent(level, scale)
        if (pct >= 0) lastBatteryPct = pct
    }

    private fun recompute() {
        val systemPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
        _state.value = evaluatePlayerBatterySaver(
            batteryPct = lastBatteryPct,
            isCharging = lastCharging,
            isPowerSaveMode = systemPowerSave,
            config = config,
        )
    }
}
