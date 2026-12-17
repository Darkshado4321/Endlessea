package dev.endlesssea.player

import android.view.KeyEvent
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PlayerKeyboardAndDelayTest {

    @Test
    fun keyboardRouter_mapsDesktopDpadAndGamepadKeysCleanly() {
        assertEquals(PlayerKeyAction.TOGGLE_PLAY_PAUSE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_SPACE))
        assertEquals(PlayerKeyAction.TOGGLE_PLAY_PAUSE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_ENTER))
        assertEquals(PlayerKeyAction.TOGGLE_PLAY_PAUSE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(PlayerKeyAction.TOGGLE_PLAY_PAUSE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_BUTTON_A))

        assertEquals(PlayerKeyAction.SEEK_BACK_SHORT, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(PlayerKeyAction.SEEK_FORWARD_SHORT, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(
            PlayerKeyAction.SEEK_BACK_FINE,
            PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_LEFT, isShiftPressed = true),
        )
        assertEquals(
            PlayerKeyAction.SEEK_FORWARD_FINE,
            PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_RIGHT, isShiftPressed = true),
        )
        assertEquals(PlayerKeyAction.VOLUME_UP, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(PlayerKeyAction.VOLUME_DOWN, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(PlayerKeyAction.TOGGLE_FULLSCREEN_FIT, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_F))
        assertEquals(PlayerKeyAction.CYCLE_SUBTITLE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_S))
        assertEquals(PlayerKeyAction.CYCLE_AUDIO, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_A))
        assertEquals(PlayerKeyAction.TOGGLE_VIDEO_PANEL, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_V))
        assertEquals(PlayerKeyAction.TOGGLE_MUTE, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_M))
        assertEquals(PlayerKeyAction.TOGGLE_AB_LOOP, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_L))
        assertEquals(PlayerKeyAction.TOGGLE_LIVE_SYNC_BAR, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_Y))
        assertEquals(PlayerKeyAction.TOGGLE_LIVE_SYNC_BAR, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_G))
        assertEquals(PlayerKeyAction.TOGGLE_CONTROLS, PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_MENU))
    }

    @Test
    fun keyboardRouter_respectsModalStatesAndEscapeBack() {
        assertNull(PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_SPACE, isModalOpen = true))
        assertNull(PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_F, isModalOpen = true))
        assertEquals(
            PlayerKeyAction.DISMISS_OR_BACK,
            PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_ESCAPE, isModalOpen = true),
        )
        assertEquals(
            PlayerKeyAction.DISMISS_OR_BACK,
            PlayerKeyboardRouter.resolve(KeyEvent.KEYCODE_BACK, isModalOpen = true),
        )
    }

    @Test
    fun audioDelayProcessor_delaysPositiveFramesWithSilencePrefixThenEmitsPcm() {
        val processor = AudioDelayProcessor()
        val format = AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT) // 1 sample/ms = 2 bytes/ms
        val outFmt = processor.configure(format)
        assertEquals(format, outFmt)
        processor.flush()

        processor.setDelayMs(100L) // 100 ms @ 2 bytes/ms = 200 bytes delay

        val firstChunk = ByteBuffer.allocate(200).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 100) firstChunk.putShort(1234)
        firstChunk.flip()
        processor.queueInput(firstChunk)

        val out1 = processor.output
        assertEquals(200, out1.remaining())
        // First 200 bytes emitted are zero-PCM silence, leaving firstChunk unconsumed for the next pass.
        var allZero = true
        while (out1.hasRemaining()) {
            if (out1.get() != 0.toByte()) allZero = false
        }
        assertTrue(allZero)
        assertEquals(200, firstChunk.remaining())

        processor.queueInput(firstChunk)
        val out2 = processor.output
        assertEquals(200, out2.remaining())
        out2.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1234.toShort(), out2.short)
    }

    @Test
    fun audioDelayProcessor_negativeDelaySkipsInitialFrames() {
        val processor = AudioDelayProcessor()
        processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setDelayMs(-50L) // skip 50 ms = 100 bytes = 50 shorts

        val input = ByteBuffer.allocate(200).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 50) input.putShort(1111)
        for (i in 0 until 50) input.putShort(2222)
        input.flip()

        processor.queueInput(input)
        val out = processor.output
        assertEquals(100, out.remaining())
        out.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(2222.toShort(), out.short)
    }

    @Test
    fun audioDelayProcessor_zeroDelayIsPassThrough() {
        val processor = AudioDelayProcessor()
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setDelayMs(0L)

        val input = ByteBuffer.allocate(16)
        for (i in 0 until 16) input.put((i + 10).toByte())
        input.flip()
        processor.queueInput(input)

        val out = processor.output
        assertEquals(16, out.remaining())
        assertEquals(10.toByte(), out.get())
        assertEquals(11.toByte(), out.get())
    }
}
