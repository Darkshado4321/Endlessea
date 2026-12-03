package dev.endlesssea.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlslSanitizerAndEffectsTest {

    @Test
    fun sanitizesDesktopMpvShaderPragmasAndPrecisionForAndroid() {
        val desktopHook = """
            #version 300 es
            //!DESC Custom Sharpen
            //!HOOK MAIN
            //!BIND HOOKED
            vec4 hook() {
                vec3 c = vec3(0.5);
                c = max(c, 0);
                return vec4(c, 1.0);
            }
        """.trimIndent()

        val sanitized = GlslSanitizer.sanitizeForAndroid(desktopHook)
        assertTrue(sanitized.contains("precision highp float;"))
        assertTrue(!sanitized.contains("//!HOOK"))
        assertTrue(!sanitized.contains("//!DESC"))
        assertTrue(sanitized.contains("max(c, 0.0)"))
    }

    @Test
    fun enumeratesAllExpectedPresetsAndAudioEqProfiles() {
        assertEquals(7, Anime4KMode.entries.size)
        assertEquals(12, ColorFilterPreset.entries.size)
        assertEquals(15, PostProcessingFx.entries.size)
        assertEquals(6, AmbientStyle.entries.size)
        assertEquals(17, EqPreset.entries.size)
        assertEquals(7, EqPreset.BAND_LABELS.size)
        assertEquals(5, AudioVisualizerStyle.entries.size)

        val cfg = PlayerFlowConfig(enabled = true, targetFps = 120)
        assertEquals(60, cfg.effectiveTargetFps(60f))
        assertEquals(120, cfg.effectiveTargetFps(120f))

        val autoEq = AutoEqProfile.parse(
            """
            Preamp: -4.2 dB
            Filter 1: ON PK Fc 62 Hz Gain 3.5 dB Q 1.4
            Filter 2: ON PK Fc 1000 Hz Gain -1.5 dB Q 1.2
            """.trimIndent(),
            "HD600",
        )
        assertNotNull(autoEq)
        assertEquals(-4.2f, autoEq!!.preampDb, 0.01f)
        assertEquals(7, autoEq.bandsDb.size)
    }
}
