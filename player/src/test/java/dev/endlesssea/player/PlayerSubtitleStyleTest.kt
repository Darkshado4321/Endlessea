package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSubtitleStyleTest {

    @Test
    fun `subtitle scale background alpha and bottom offset are clamped to safe ranges`() {
        assertEquals(MIN_SUBTITLE_SCALE, clampSubtitleScale(0.2f), 0.001f)
        assertEquals(MAX_SUBTITLE_SCALE, clampSubtitleScale(4.0f), 0.001f)
        assertEquals(1.0f, clampSubtitleScale(Float.NaN), 0.001f)
        assertEquals(0, clampSubtitleBgAlpha(-20))
        assertEquals(100, clampSubtitleBgAlpha(150))
        assertEquals(2, clampSubtitleBottomPercent(0))
        assertEquals(40, clampSubtitleBottomPercent(80))
    }

    @Test
    fun `buildSubtitleStyle packs background opacity and foreground color`() {
        val style = buildSubtitleStyle(
            textScale = 1.4f,
            foregroundColor = 0xFFFACC15.toInt(),
            backgroundAlphaPercent = 50,
        )
        assertEquals(1.4f, style.textScale, 0.001f)
        assertEquals(0xFFFACC15.toInt(), style.foregroundColor)
        val alpha = (style.backgroundColor ushr 24) and 0xFF
        assertEquals(128, alpha)
    }
}
