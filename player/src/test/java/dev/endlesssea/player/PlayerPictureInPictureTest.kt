package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPictureInPictureTest {

    @Test
    fun `aspect ratio falls back to 16 by 9 for invalid dims and clamps extreme ratios`() {
        assertEquals(16 to 9, computePipAspectRatio(0, 0))
        assertEquals(16 to 9, computePipAspectRatio(1920, -1))
        assertEquals(1920 to 1080, computePipAspectRatio(1920, 1080))
        assertEquals(239 to 100, computePipAspectRatio(3840, 1080))
        assertEquals(100 to 238, computePipAspectRatio(400, 1600))
    }

    @Test
    fun `auto pip enters only when enabled playing and error-free`() {
        assertTrue(shouldAutoEnterPip(pipEnabled = true, isPlaying = true, hasError = false))
        assertFalse(shouldAutoEnterPip(pipEnabled = false, isPlaying = true, hasError = false))
        assertFalse(shouldAutoEnterPip(pipEnabled = true, isPlaying = false, hasError = false))
        assertFalse(shouldAutoEnterPip(pipEnabled = true, isPlaying = true, hasError = true))
    }

    @Test
    fun `pause on stop skips when in pip or rotating`() {
        assertFalse(shouldPausePlaybackOnStop(isInPipMode = true, isChangingConfigurations = false))
        assertFalse(shouldPausePlaybackOnStop(isInPipMode = false, isChangingConfigurations = true))
        assertTrue(shouldPausePlaybackOnStop(isInPipMode = false, isChangingConfigurations = false))
    }

    @Test
    fun `pip remote action wire values round-trip cleanly`() {
        PipRemoteActionType.entries.forEach { action ->
            assertEquals(action, PipRemoteActionType.fromWire(action.wireValue))
        }
        assertNull(PipRemoteActionType.fromWire("unknown"))
    }
}
