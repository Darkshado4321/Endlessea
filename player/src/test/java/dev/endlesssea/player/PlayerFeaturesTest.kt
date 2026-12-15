package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerFeaturesTest {

    @Test
    fun `playback speed is clamped to 0_5x through 3_0x`() {
        assertEquals(0.5f, clampUserPlaybackSpeed(0.1f), 0.001f)
        assertEquals(1.25f, clampUserPlaybackSpeed(1.25f), 0.001f)
        assertEquals(2.5f, clampUserPlaybackSpeed(2.5f), 0.001f)
        assertEquals(3.0f, clampUserPlaybackSpeed(3.5f), 0.001f)
    }

    @Test
    fun `manual subtitle sync is clamped to plus or minus 5 seconds`() {
        assertEquals(-5_000L, clampManualSubtitleSyncMs(-12_000L))
        assertEquals(1_500L, clampManualSubtitleSyncMs(1_500L))
        assertEquals(5_000L, clampManualSubtitleSyncMs(9_000L))
    }

    @Test
    fun `abr max bitrate uses unlimited when adaptive is enabled and locked cap when disabled`() {
        assertEquals(Int.MAX_VALUE, resolveAbrMaxVideoBitrate(adaptiveEnabled = true))
        assertEquals(DEFAULT_ABR_LOCKED_MAX_BITRATE, resolveAbrMaxVideoBitrate(adaptiveEnabled = false))
    }

    @Test
    fun `low battery threshold triggers strictly below 15 percent when discharging`() {
        assertEquals(14, computeBatteryPercent(14, 100))
        assertTrue(isLowBatteryThresholdReached(14, isCharging = false))
        assertFalse(isLowBatteryThresholdReached(15, isCharging = false))
        assertFalse(isLowBatteryThresholdReached(10, isCharging = true))
        assertFalse(isLowBatteryThresholdReached(-1, isCharging = false))
    }

    @Test
    fun `player orientation resolves video auto landscape portrait and session override`() {
        assertEquals(
            PlayerOrientationMode.PORTRAIT,
            resolvePlayerOrientationMode("video", sourceAspect = 9f / 16f),
        )
        assertEquals(
            PlayerOrientationMode.LANDSCAPE,
            resolvePlayerOrientationMode("video", sourceAspect = 16f / 9f),
        )
        assertEquals(
            PlayerOrientationMode.AUTO,
            resolvePlayerOrientationMode("auto", sourceAspect = 16f / 9f),
        )
        assertEquals(
            PlayerOrientationMode.PORTRAIT,
            resolvePlayerOrientationMode("landscape", sourceAspect = 16f / 9f, sessionOverride = "portrait"),
        )
    }

    @Test
    fun `rotated display scale keeps 90 degree video inside viewport without stretching`() {
        val scale = videoDisplayScaleWithRotation(
            viewW = 1920f,
            viewH = 1080f,
            sourceAspect = 16f / 9f,
            mode = 0,
            videoRotationDegrees = 90,
        )
        assertEquals(scale.scaleX, scale.scaleY, 0.001f)
        assertEquals(1080f / 1920f, scale.scaleX, 0.01f)
    }
}
