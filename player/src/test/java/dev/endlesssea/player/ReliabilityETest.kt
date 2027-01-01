package dev.endlesssea.player

import dev.endlesssea.player.shaders.MpvShaderPlan
import dev.endlesssea.player.shaders.MpvUserShader
import dev.endlesssea.player.shaders.ShaderChainEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier E : shaders / Anime4K / image — logique pure, sans GPU. */
class ReliabilityETest {

    @Test
    fun boundedReplacesNonFiniteWithNeutral() {
        val s = LiveVideoSettings(
            brightness = Float.NaN,
            contrast = Float.POSITIVE_INFINITY,
            gamma = Float.NaN,
            sharpness = Float.NaN,
            anime4kStrength = Float.NaN,
        ).bounded()
        assertEquals(0f, s.brightness)
        assertEquals(1f, s.contrast)
        assertEquals(1f, s.gamma)
        assertEquals(0f, s.sharpness)
        assertEquals(1f, s.anime4kStrength)
        assertTrue(s.isIdentity())
    }

    @Test
    fun boundedClampsDebandIterationsAndRange() {
        val s = LiveVideoSettings(debandIterations = 99, debandRange = 0).bounded()
        assertEquals(16, s.debandIterations)
        assertEquals(1, s.debandRange)
    }

    @Test
    fun debandStrengthFactorKeepsHistoricalAtOne() {
        assertEquals(0.25f, debandStrengthFactor(0))
        assertEquals(1f, debandStrengthFactor(1))
        assertTrue(debandStrengthFactor(4) > 1f)
        assertEquals(2f, debandStrengthFactor(16))
        assertEquals(2f, debandStrengthFactor(100))
    }

    @Test
    fun activeFeaturesNamesWhatIsRequested() {
        val s = LiveVideoSettings(anime4kMode = 3, targetHeight = 1080, debandMode = 2)
        val f = s.activeFeatures()
        assertTrue(f.any { it.contains("Anime4K") })
        assertTrue(f.any { it.contains("1080") })
        assertTrue(f.contains("deband"))
        assertTrue(LiveVideoSettings().activeFeatures().isEmpty())
    }

    @Test
    fun droppedFeaturesByTier() {
        val s = LiveVideoSettings(
            anime4kMode = 1, targetHeight = 1080, sharpness = 0.5f,
            debandMode = 1, vignette = 0.3f,
        )
        assertTrue(LiveVideoEffect.droppedFeatures(s, LiveVideoEffect.Tier.FULL).isEmpty())
        val mid = LiveVideoEffect.droppedFeatures(s, LiveVideoEffect.Tier.MID)
        assertTrue(mid.contains("Anime4K"))
        assertFalse(mid.contains("upscale"))
        val basic = LiveVideoEffect.droppedFeatures(s, LiveVideoEffect.Tier.BASIC)
        assertTrue(basic.contains("upscale"))
        assertTrue(basic.contains("nettete"))
    }

    @Test
    fun fsrOutputTargetActuallyUpscales() {
        assertEquals(2560 to 1440, ShaderChainEffect.outputTargetSize(1280, 720))
        assertEquals(1920 to 1080, ShaderChainEffect.outputTargetSize(960, 540))
        // 480p : x2 = 960, pas une cible « standard » mais un vrai x2.
        assertEquals(1706 to 960, ShaderChainEffect.outputTargetSize(853, 480))
        assertEquals(3840 to 2160, ShaderChainEffect.outputTargetSize(3840, 2160))
    }

    @Test
    fun usesOutputSizeDetectsFsrStylePass() {
        val fsr = MpvUserShader.parse(
            "fsr",
            "//!HOOK MAIN\n//!BIND HOOKED\n//!WIDTH OUTPUT.w\n//!HEIGHT OUTPUT.h\n" +
                "vec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        val plain = MpvUserShader.parse(
            "plain",
            "//!HOOK MAIN\n//!BIND HOOKED\nvec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        assertTrue(ShaderChainEffect.usesOutputSize(listOf(fsr)))
        assertFalse(ShaderChainEffect.usesOutputSize(listOf(plain)))
    }

    @Test
    fun planWarnsWhenPassInactiveByWhen() {
        val p = MpvUserShader.parse(
            "w",
            "//!HOOK MAIN\n//!BIND HOOKED\n//!WHEN OUTPUT.w HOOKED.w >\n" +
                "vec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        val plan = MpvShaderPlan.build(listOf(p), 1920, 1080, 1280, 720)
        assertTrue(plan.passes.isEmpty())
        assertTrue(plan.warnings.any { it.contains("WHEN") })
    }

    @Test
    fun planWarnsIgnoredDirectivesAndPlaneHook() {
        val p = MpvUserShader.parse(
            "luma",
            "//!HOOK LUMA\n//!BIND HOOKED\n//!OFFSET 1 0\n//!COMPONENTS 1\n" +
                "vec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        val plan = MpvShaderPlan.build(listOf(p), 1280, 720, 1280, 720)
        assertEquals(1, plan.passes.size)
        assertTrue(plan.warnings.any { it.contains("LUMA") })
        assertTrue(plan.warnings.any { it.contains("OFFSET") })
        assertTrue(plan.warnings.any { it.contains("COMPONENTS") })
    }

    @Test
    fun planWarnsLastPassSaveAndMultiHook() {
        val p = MpvUserShader.parse(
            "save",
            "//!HOOK MAIN\n//!HOOK OUTPUT\n//!BIND HOOKED\n//!SAVE CARTE\n" +
                "vec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        val plan = MpvShaderPlan.build(listOf(p), 1280, 720, 1280, 720)
        assertTrue(plan.warnings.any { it.contains("SAVE CARTE") })
        assertTrue(plan.warnings.any { it.contains("seul MAIN") })
    }

    @Test
    fun generatedFragmentGuardsHighpPrecision() {
        val p = MpvUserShader.parse(
            "x",
            "//!HOOK MAIN\n//!BIND HOOKED\nvec4 hook() { return HOOKED_tex(HOOKED_pos); }",
        )
        val src = MpvShaderPlan.build(listOf(p), 640, 360, 640, 360).passes[0].fragmentSource
        assertTrue(src.contains("#ifdef GL_FRAGMENT_PRECISION_HIGH"))
        assertTrue(src.contains("precision mediump float;"))
    }

    @Test
    fun thermalLabelCoversAllStatuses() {
        assertEquals("normal", thermalLabel(0))
        assertEquals("sévère", thermalLabel(3))
        assertEquals("arrêt", thermalLabel(6))
        assertTrue(thermalLabel(-1).contains("inconnu"))
        assertTrue(thermalLabel(99).contains("inconnu"))
    }

    @Test
    fun sanitizerGuardsPrecisionAndDetectsMultiPass() {
        val out = GlslSanitizer.sanitizeForAndroid("vec4 hook() { return vec4(1.0); }")
        assertTrue(out.contains("#ifdef GL_FRAGMENT_PRECISION_HIGH"))
        assertTrue(
            GlslSanitizer.isMultiPass("//!HOOK MAIN\n//!SAVE X\nvec4 hook() { return vec4(0.0); }"),
        )
        assertFalse(
            GlslSanitizer.isMultiPass("//!HOOK MAIN\nvec4 hook() { return vec4(0.0); }"),
        )
    }

    @Test
    fun remasterInactiveReasonIsHonest() {
        assertTrue(RemasterPreset.inactiveReason(mpvInitialized = false, mediacodecEmbed = false) != null)
        assertTrue(RemasterPreset.inactiveReason(mpvInitialized = true, mediacodecEmbed = true) != null)
        assertEquals(null, RemasterPreset.inactiveReason(mpvInitialized = true, mediacodecEmbed = false))
    }

    @Test
    fun chainStatusActiveRequiresRunning() {
        val s = ShaderChainEffect.Status(requestedPasses = 2, activePasses = 2, running = false)
        assertFalse(s.active)
        assertTrue(s.copy(running = true).active)
    }
}
