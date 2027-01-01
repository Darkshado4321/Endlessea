package dev.endlesssea.player.shaders

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Ces tests valident la lecture du format mpv et la planification. Ils
 * remplacent l'essai sur appareil pour tout ce qui est calculable : un
 * shader ×2 qui rend à ×1, une texture lue avant écriture, une boucle de
 * passes. Ce sont exactement les défauts qui rendaient Anime4K différent de
 * celui de mpv, et aucun ne demande un GPU pour être détecté.
 */
class MpvUserShaderTest {

    // ---------- Lecture du format ----------

    @Test
    fun `une passe simple est lue avec son point d accroche`() {
        val p = MpvUserShader.parse(
            "test",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!DESC netteté
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        assertThat(p.passes).hasSize(1)
        assertThat(p.passes[0].primaryHook).isEqualTo("LUMA")
        assertThat(p.passes[0].binds).containsExactly("HOOKED")
        assertThat(p.passes[0].desc).isEqualTo("netteté")
        assertThat(p.label).isEqualTo("netteté")
    }

    @Test
    fun `deux passes consecutives sont separees sans marqueur de fin`() {
        val p = MpvUserShader.parse(
            "deux",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE INTER
            //!WIDTH HOOKED.w 2 *
            vec4 hook() { return vec4(1.0); }

            //!HOOK LUMA
            //!BIND INTER
            //!DESC seconde
            vec4 hook() { return INTER_tex(INTER_pos); }
            """.trimIndent(),
        )
        assertThat(p.passes).hasSize(2)
        assertThat(p.passes[0].save).isEqualTo("INTER")
        assertThat(p.passes[0].width).isEqualTo("HOOKED.w 2 *")
        assertThat(p.passes[1].binds).containsExactly("INTER")
    }

    @Test
    fun `un bloc sans fonction hook est ecarte`() {
        val p = MpvUserShader.parse(
            "vide",
            """
            //!HOOK LUMA
            //!DESC entete seul
            """.trimIndent(),
        )
        assertThat(p.passes).isEmpty()
        assertThat(p.warnings.any { it.contains("hook()") }).isTrue()
    }

    @Test
    fun `une passe COMPUTE est signalee et non executee`() {
        val p = MpvUserShader.parse(
            "compute",
            """
            //!HOOK LUMA
            //!COMPUTE 32 32
            //!BIND HOOKED
            vec4 hook() { return vec4(0.0); }
            """.trimIndent(),
        )
        assertThat(p.warnings.any { it.contains("COMPUTE") }).isTrue()
    }

    @Test
    fun `plusieurs HOOK sur une meme passe sont tous conserves`() {
        val p = MpvUserShader.parse(
            "multi",
            """
            //!HOOK LUMA
            //!HOOK CHROMA
            //!BIND HOOKED
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        assertThat(p.passes[0].hooks).containsExactly("LUMA", "CHROMA").inOrder()
    }

    // ---------- Notation polonaise inverse ----------

    @Test
    fun `la taille doublee est bien evaluee`() {
        val v = mapOf("HOOKED.w" to 960f)
        assertThat(MpvUserShader.evalSize("HOOKED.w 2 *", v)).isEqualTo(1920f)
    }

    @Test
    fun `une expression imbriquee est evaluee`() {
        val v = mapOf("HOOKED.w" to 100f, "OUTPUT.w" to 400f)
        assertThat(MpvUserShader.evalSize("OUTPUT.w HOOKED.w / 2 *", v)).isEqualTo(8f)
    }

    @Test
    fun `une expression incomplete ne rend rien plutot qu une valeur fausse`() {
        assertThat(MpvUserShader.evalSize("HOOKED.w *", mapOf("HOOKED.w" to 10f))).isNull()
        assertThat(MpvUserShader.evalSize("inconnu 2 *", emptyMap())).isNull()
    }

    @Test
    fun `une division par zero ne fait pas planter`() {
        assertThat(MpvUserShader.evalSize("10 0 /", emptyMap())).isNull()
    }

    @Test
    fun `une condition WHEN absente laisse la passe active`() {
        assertThat(MpvUserShader.evalWhen(null, emptyMap())).isTrue()
        assertThat(MpvUserShader.evalWhen("", emptyMap())).isTrue()
    }

    @Test
    fun `une condition WHEN fausse desactive la passe`() {
        val v = mapOf("OUTPUT.w" to 100f, "HOOKED.w" to 200f)
        assertThat(MpvUserShader.evalWhen("OUTPUT.w HOOKED.w >", v)).isFalse()
        assertThat(MpvUserShader.evalWhen("OUTPUT.w HOOKED.w <", v)).isTrue()
    }

    @Test
    fun `une condition illisible laisse la passe active plutot que de l effacer en silence`() {
        assertThat(MpvUserShader.evalWhen("n importe quoi", emptyMap())).isTrue()
    }

    // ---------- Planification ----------

    @Test
    fun `une passe d agrandissement rend bien a la taille doublee`() {
        val prog = MpvUserShader.parse(
            "x2",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE BIG
            //!WIDTH HOOKED.w 2 *
            //!HEIGHT HOOKED.h 2 *
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(prog), 960, 540, 1920, 1080)
        assertThat(plan.passes).hasSize(1)
        assertThat(plan.passes[0].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
    }

    @Test
    fun `une chaine de passes transmet la taille a la suivante`() {
        val prog = MpvUserShader.parse(
            "chaine",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE BIG
            //!WIDTH HOOKED.w 2 *
            //!HEIGHT HOOKED.h 2 *
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }

            //!HOOK LUMA
            //!BIND BIG
            //!WIDTH BIG.w 2 *
            //!HEIGHT BIG.h 2 *
            vec4 hook() { return BIG_tex(BIG_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(prog), 480, 270, 1920, 1080)
        assertThat(plan.passes).hasSize(2)
        assertThat(plan.passes[0].size).isEqualTo(MpvShaderPlan.Size(960, 540))
        assertThat(plan.passes[1].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
    }

    @Test
    fun `lire une texture jamais ecrite est signale et la passe est ecartee`() {
        val prog = MpvUserShader.parse(
            "orphelin",
            """
            //!HOOK LUMA
            //!BIND JAMAIS_ECRIT
            vec4 hook() { return JAMAIS_ECRIT_tex(JAMAIS_ECRIT_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(prog), 1920, 1080, 1920, 1080)
        assertThat(plan.passes).isEmpty()
        assertThat(plan.warnings.any { it.contains("JAMAIS_ECRIT") }).isTrue()
    }

    @Test
    fun `le nombre de passes est plafonne`() {
        val one = """
            //!HOOK LUMA
            //!BIND HOOKED
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
        """.trimIndent()
        val prog = MpvUserShader.parse("beaucoup", List(40) { one }.joinToString("\n\n"))
        val plan = MpvShaderPlan.build(listOf(prog), 1920, 1080, 1920, 1080)
        assertThat(plan.passes).hasSize(MpvShaderPlan.MAX_PASSES)
        assertThat(plan.warnings.any { it.contains("limite") }).isTrue()
    }

    @Test
    fun `une taille video inconnue ne planifie rien`() {
        val prog = MpvUserShader.parse("x", "//!HOOK LUMA\nvec4 hook() { return vec4(0.0); }")
        assertThat(MpvShaderPlan.build(listOf(prog), 0, 0, 1920, 1080).isEmpty).isTrue()
    }

    // ---------- Code produit ----------

    @Test
    fun `le code produit fournit le vocabulaire attendu par les shaders mpv`() {
        val prog = MpvUserShader.parse(
            "voc",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            vec4 hook() { return HOOKED_texOff(vec2(1.0, 0.0)); }
            """.trimIndent(),
        )
        val src = MpvShaderPlan.build(listOf(prog), 1920, 1080, 1920, 1080).passes[0].fragmentSource
        assertThat(src).contains("HOOKED_tex(")
        assertThat(src).contains("HOOKED_texOff(")
        assertThat(src).contains("#define HOOKED_pos")
        assertThat(src).contains("#define HOOKED_pt")
        assertThat(src).contains("void main()")
        assertThat(src).contains("precision highp float;")
    }

    @Test
    fun `les directives ne survivent pas dans le code compile`() {
        val prog = MpvUserShader.parse(
            "propre",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val src = MpvShaderPlan.build(listOf(prog), 1920, 1080, 1920, 1080).passes[0].fragmentSource
        assertThat(src).doesNotContain("//!")
    }

    @Test
    fun `une passe sans BIND explicite recoit quand meme HOOKED`() {
        val prog = MpvUserShader.parse(
            "nobind",
            """
            //!HOOK LUMA
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(prog), 1920, 1080, 1920, 1080)
        assertThat(plan.passes[0].binds).containsExactly("HOOKED")
        assertThat(plan.passes[0].fragmentSource).contains("HOOKED_raw")
    }

    @Test
    fun `un shader Anime4K realiste produit bien une chaine multi passes`() {
        // Forme condensée mais fidèle d'Anime4K : détection de contours,
        // sauvegarde intermédiaire, puis agrandissement qui la relit.
        val prog = MpvUserShader.parse(
            "Anime4K",
            """
            //!HOOK LUMA
            //!BIND HOOKED
            //!SAVE LINELUMA
            //!DESC Anime4K: Clamp Highlights
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }

            //!HOOK LUMA
            //!BIND HOOKED
            //!BIND LINELUMA
            //!SAVE GRAD
            //!WIDTH HOOKED.w 2 *
            //!HEIGHT HOOKED.h 2 *
            //!DESC Anime4K: Restore
            vec4 hook() { return LINELUMA_tex(LINELUMA_pos); }

            //!HOOK LUMA
            //!BIND GRAD
            //!WIDTH GRAD.w
            //!HEIGHT GRAD.h
            //!DESC Anime4K: Upscale
            vec4 hook() { return GRAD_tex(GRAD_pos); }
            """.trimIndent(),
        )
        val plan = MpvShaderPlan.build(listOf(prog), 960, 540, 1920, 1080)
        assertThat(plan.passes).hasSize(3)
        assertThat(plan.passes.map { it.output })
            .containsExactly("LINELUMA", "GRAD", "HOOKED").inOrder()
        assertThat(plan.passes[1].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
        assertThat(plan.passes[2].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
        assertThat(plan.passes[1].binds).containsExactly("HOOKED", "LINELUMA").inOrder()
        assertThat(plan.warnings).hasSize(3)
        assertThat(plan.warnings.all { it.contains("LUMA") && it.contains("approxime") }).isTrue()
    }
}
