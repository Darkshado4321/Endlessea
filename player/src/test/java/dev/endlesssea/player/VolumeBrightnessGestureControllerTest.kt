package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeBrightnessGestureControllerTest {

    private fun fmt(ms: Long): String = "${ms / 1000}s"

    @Test
    fun `vertical swipe on left adjusts brightness and right adjusts volume`() {
        val controller = VolumeBrightnessGestureController(
            GestureConfig(brightnessOnLeft = true, seekDeadZonePx = 20f),
        )
        controller.startDrag(
            startX = 100f,
            surfaceWidth = 1000f,
            surfaceHeight = 1000f,
            currentPositionMs = 10_000L,
            durationMs = 120_000L,
            currentBrightness = 0.5f,
            currentVolume = 7,
            maxVolume = 15,
        )
        val brightUp = controller.onDrag(deltaX = 0f, deltaY = -200f, ::fmt)
        assertEquals(PlayerDragMode.BRIGHTNESS, brightUp.mode)
        assertNotNull(brightUp.brightness)
        assertTrue(brightUp.brightness!! > 0.5f)
        assertTrue(brightUp.overlayText!!.contains("Luminosité"))
        assertNull(controller.endDrag())

        controller.startDrag(
            startX = 850f,
            surfaceWidth = 1000f,
            surfaceHeight = 1000f,
            currentPositionMs = 10_000L,
            durationMs = 120_000L,
            currentBrightness = 0.5f,
            currentVolume = 7,
            maxVolume = 15,
        )
        val volUp = controller.onDrag(deltaX = 0f, deltaY = -250f, ::fmt)
        assertEquals(PlayerDragMode.VOLUME, volUp.mode)
        assertNotNull(volUp.volume)
        assertTrue(volUp.volume!! > 7)
        assertTrue(volUp.overlayText!!.contains("Volume"))
    }

    @Test
    fun `swapped sides swap brightness and volume`() {
        val controller = VolumeBrightnessGestureController(
            GestureConfig(brightnessOnLeft = false, seekDeadZonePx = 20f),
        )
        controller.startDrag(
            startX = 100f,
            surfaceWidth = 1000f,
            surfaceHeight = 1000f,
            currentPositionMs = 0L,
            durationMs = 60_000L,
            currentBrightness = 0.5f,
            currentVolume = 8,
            maxVolume = 15,
        )
        val leftSide = controller.onDrag(deltaX = 0f, deltaY = 100f, ::fmt)
        assertEquals(PlayerDragMode.VOLUME, leftSide.mode)
    }

    @Test
    fun `horizontal drag seeks and returns target on endDrag`() {
        val controller = VolumeBrightnessGestureController(GestureConfig(seekDeadZonePx = 20f))
        controller.startDrag(
            startX = 500f,
            surfaceWidth = 1000f,
            surfaceHeight = 1000f,
            currentPositionMs = 30_000L,
            durationMs = 120_000L,
            currentBrightness = 0.5f,
            currentVolume = 5,
            maxVolume = 15,
        )
        val seekUpdate = controller.onDrag(deltaX = 100f, deltaY = 0f, ::fmt)
        assertEquals(PlayerDragMode.SEEK, seekUpdate.mode)
        assertNotNull(seekUpdate.seekTargetMs)
        assertTrue(seekUpdate.seekTargetMs!! > 30_000L)
        val finalSeek = controller.endDrag()
        assertEquals(seekUpdate.seekTargetMs, finalSeek)
        assertEquals(PlayerDragMode.NONE, controller.mode)
    }
}
