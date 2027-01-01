package dev.endlesssea.player.shaders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier D : shaders qui ne doivent plus casser la lecture. */
class ReliabilityDShaderTest {

    private fun program(body: String) = MpvUserShader.parse("test", body)

    @Test
    fun computePassIsReallyDropped() {
        val p = program(
            """
            //!HOOK LUMA
            //!COMPUTE 32 32
            //!BIND HOOKED
            vec4 hook() { return vec4(0.0); }

            //!HOOK LUMA
            //!BIND HOOKED
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        assertEquals(1, p.passes.size)
        assertTrue(p.warnings.any { it.contains("COMPUTE") })
    }

    @Test
    fun hookWordInCommentIsNotRunnable() {
        val p = program(
            """
            //!HOOK LUMA
            // hook() viendra plus tard
            vec4 autre() { return vec4(0.0); }
            """.trimIndent(),
        )
        assertTrue(p.passes.isEmpty())
    }

    @Test
    fun namesNormalizedAndDeduplicated() {
        val p = program(
            """
            //!HOOK main extra
            //!BIND hooked
            //!BIND HOOKED
            //!SAVE inter
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        assertEquals(listOf("MAIN"), p.passes[0].hooks)
        assertEquals(listOf("HOOKED"), p.passes[0].binds)
        assertEquals("INTER", p.passes[0].save)
    }

    @Test
    fun evalSizeRejectsNonFiniteAndHugeExpressions() {
        assertNull(MpvUserShader.evalSize("NaN", emptyMap()))
        assertNull(MpvUserShader.evalSize("Infinity 2 *", emptyMap()))
        assertNull(MpvUserShader.evalSize("1 ".repeat(100), emptyMap()))
        assertEquals(1920f, MpvUserShader.evalSize("HOOKED.w 2 *", mapOf("HOOKED.w" to 960f)))
    }

    @Test
    fun planCapsAbsurdPassSizeWithWarning() {
        val p = program(
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!WIDTH HOOKED.w 100 *
            //!HEIGHT HOOKED.h 100 *
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(p), 1920, 1080, 1920, 1080)
        assertEquals(1, plan.passes.size)
        assertTrue(plan.passes[0].size.width <= MpvShaderPlan.MAX_DIMENSION)
        assertTrue(plan.passes[0].size.width <= 1920 * MpvShaderPlan.MAX_SCALE)
        assertTrue(plan.warnings.any { it.contains("plafonnée") })
    }

    @Test
    fun planSkipsUnknownHookAndInvalidTextureNames() {
        val unknownHook = program(
            """
            //!HOOK NIMPORTE
            //!BIND HOOKED
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan1 = MpvShaderPlan.build(listOf(unknownHook), 1920, 1080, 1920, 1080)
        assertTrue(plan1.passes.isEmpty())
        assertTrue(plan1.warnings.any { it.contains("NIMPORTE") })

        val badName = program(
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE 9BAD-NAME
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan2 = MpvShaderPlan.build(listOf(badName), 1920, 1080, 1920, 1080)
        assertTrue(plan2.passes.isEmpty())
        assertTrue(plan2.warnings.any { it.contains("invalide") })
    }

    @Test
    fun planWarnsOnUnevaluableHeightAndWhen() {
        val p = program(
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!HEIGHT nimporte quoi
            //!WHEN aussi nimporte
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(p), 1920, 1080, 1920, 1080)
        assertEquals(1, plan.passes.size)
        assertEquals(MpvShaderPlan.Size(1920, 1080), plan.passes[0].size)
        assertTrue(plan.warnings.any { it.contains("HEIGHT") })
        assertTrue(plan.warnings.any { it.contains("WHEN") })
    }

    @Test
    fun planSaveDoesNotReplaceHookedSize() {
        // Passe 1 : SAVE BIG en x2, l'entrée LUMA reste 960.
        // Passe 2 : WIDTH HOOKED.w doit donc valoir 960, pas 1920.
        val p = program(
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE BIG
            //!WIDTH HOOKED.w 2 *
            //!HEIGHT HOOKED.h 2 *
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }

            //!HOOK LUMA
            //!BIND BIG
            //!WIDTH HOOKED.w
            //!HEIGHT HOOKED.h
            vec4 hook() { return BIG_tex(BIG_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(p), 960, 540, 1920, 1080)
        assertEquals(2, plan.passes.size)
        assertEquals(MpvShaderPlan.Size(1920, 1080), plan.passes[0].size)
        assertEquals(MpvShaderPlan.Size(960, 540), plan.passes[1].size)
    }

    @Test
    fun planSurvivesUnknownTargetSize() {
        val p = program(
            """
            //!HOOK OUTPUT
            //!BIND HOOKED
            //!WIDTH OUTPUT.w
            //!HEIGHT OUTPUT.h
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(p), 1280, 720, 0, -1)
        assertEquals(1, plan.passes.size)
        assertEquals(MpvShaderPlan.Size(1280, 720), plan.passes[0].size)
    }

    @Test
    fun libraryDedupesAndSanitizesCost() {
        val ordered = ShaderLibrary.inExecutionOrder(
            listOf(ShaderLibrary.FSR, ShaderLibrary.FSR, ShaderLibrary.DEBAND),
        )
        assertEquals(2, ordered.size)
        val cost = ShaderLibrary.totalFullscreenPasses(
            listOf(ShaderLibrary.FSR), Float.NaN,
        )
        assertTrue(cost.isFinite() && cost > 0f)
        assertFalse(ShaderLibrary.conflicts(listOf(ShaderLibrary.FSR, ShaderLibrary.FSR)).isNotEmpty())
    }
}
