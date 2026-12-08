package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBatterySaverControllerTest {

    @Test
    fun `auto battery saver activates below 20 percent while discharging`() {
        val state = evaluatePlayerBatterySaver(
            batteryPct = 18,
            isCharging = false,
            isPowerSaveMode = false,
            config = BatterySaverConfig(),
        )
        assertTrue(state.active)
        assertEquals(BatterySaverTrigger.LOW_BATTERY, state.trigger)
        assertEquals(720, state.capVideoHeightPx)
        assertEquals(2_500L, state.pollIntervalMs)
        assertTrue(state.suppressGpuShaders)
        assertTrue(state.suppressBackgroundNetworkLookups)
    }

    @Test
    fun `auto battery saver stays inactive at low percent while charging unless power save enabled`() {
        val charging = evaluatePlayerBatterySaver(
            batteryPct = 12,
            isCharging = true,
            isPowerSaveMode = false,
            config = BatterySaverConfig(),
        )
        assertFalse(charging.active)
        assertEquals(BatterySaverTrigger.OFF, charging.trigger)
        assertNull(charging.capVideoHeightPx)
        assertEquals(1_000L, charging.pollIntervalMs)
        assertFalse(charging.suppressGpuShaders)
    }

    @Test
    fun `system power save activates saver even when battery is full`() {
        val state = evaluatePlayerBatterySaver(
            batteryPct = 90,
            isCharging = false,
            isPowerSaveMode = true,
            config = BatterySaverConfig(autoEnableOnSystemPowerSave = true),
        )
        assertTrue(state.active)
        assertEquals(BatterySaverTrigger.SYSTEM_POWER_SAVE, state.trigger)
        assertEquals(720, state.capVideoHeightPx)
    }

    @Test
    fun `user override takes priority over automatic battery triggers`() {
        val forcedOn = evaluatePlayerBatterySaver(
            batteryPct = 95,
            isCharging = true,
            isPowerSaveMode = false,
            config = BatterySaverConfig(userOverride = true, maxVideoHeightPx = 480, pollIntervalMs = 3_000L),
        )
        assertTrue(forcedOn.active)
        assertEquals(BatterySaverTrigger.USER, forcedOn.trigger)
        assertEquals(480, forcedOn.capVideoHeightPx)
        assertEquals(3_000L, forcedOn.pollIntervalMs)

        val forcedOff = evaluatePlayerBatterySaver(
            batteryPct = 5,
            isCharging = false,
            isPowerSaveMode = true,
            config = BatterySaverConfig(userOverride = false),
        )
        assertFalse(forcedOff.active)
        assertEquals(BatterySaverTrigger.OFF, forcedOff.trigger)
        assertNull(forcedOff.capVideoHeightPx)
        assertFalse(forcedOff.suppressBackgroundNetworkLookups)
    }
}
