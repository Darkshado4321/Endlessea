package dev.endlesssea.app.shaders

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import dev.endlesssea.player.shaders.MpvShaderPlan
import dev.endlesssea.player.shaders.MpvUserShader
import dev.endlesssea.player.shaders.ShaderLibrary
import java.io.File
import org.junit.Test

/**
 * Vérifie les fichiers `.glsl` **réellement livrés**, et non une copie
 * écrite dans le test.
 *
 * Ce point est tout l'intérêt de ce fichier. Les deux anciens shaders de
 * `assets/shaders/mpv/` étaient parfaitement valides et n'ont jamais été
 * exécutés, parce que rien ne reliait leur existence à leur usage. Un test
 * qui relit les fichiers depuis le disque et les fait passer par le vrai
 * parseur rend ce silence impossible : renommer un fichier, casser une
 * directive ou changer le nombre de passes annoncé fait échouer la CI.
 */
class ShippedShadersTest {

    /**
     * Les tests unitaires Gradle tournent avec le dossier du module pour
     * répertoire courant, donc `app/`.
     */
    private fun assetFile(path: String) = File("src/main/assets/$path")

    @Test
    fun `chaque shader du catalogue existe sur le disque`() {
        for (entry in ShaderLibrary.BUILT_IN) {
            val f = assetFile(entry.assetPath!!)
            assertWithMessage("${entry.id} -> ${f.path} absent")
                .that(f.exists()).isTrue()
            assertThat(f.length()).isGreaterThan(200L)
        }
    }

    @Test
    fun `chaque shader se lit sans avertissement et donne le nombre de passes annonce`() {
        for (entry in ShaderLibrary.BUILT_IN) {
            val src = assetFile(entry.assetPath!!).readText()
            val program = MpvUserShader.parse(entry.id, src)

            assertWithMessage("${entry.id} : ${program.warnings}")
                .that(program.warnings).isEmpty()
            assertWithMessage("${entry.id} : nombre de passes")
                .that(program.passes).hasSize(entry.passes)
            assertWithMessage("${entry.id} : chaque passe doit décrire ce qu'elle fait")
                .that(program.passes.all { !it.desc.isNullOrBlank() }).isTrue()
        }
    }

    @Test
    fun `chaque shader se planifie et produit du GLSL complet`() {
        for (entry in ShaderLibrary.BUILT_IN) {
            val program = MpvUserShader.parse(entry.id, assetFile(entry.assetPath!!).readText())
            // Une source 540p affichée en 1080p : le cas courant.
            val plan = MpvShaderPlan.build(listOf(program), 960, 540, 1920, 1080)

            val unexpectedWarnings = plan.warnings.filterNot {
                entry.id == "anime4k_restore" && it.contains("COMPONENTS 2 ignore")
            }
            assertWithMessage("${entry.id} : ${plan.warnings}")
                .that(unexpectedWarnings).isEmpty()
            assertThat(plan.passes).hasSize(entry.passes)
            for (pass in plan.passes) {
                assertThat(pass.fragmentSource).contains("void main()")
                assertThat(pass.fragmentSource).contains("vec4 hook()")
                assertThat(pass.fragmentSource).contains("precision highp float;")
                // Une directive restée dans le code ferait échouer la
                // compilation sur l'appareil, et nulle part ailleurs.
                assertThat(pass.fragmentSource).doesNotContain("//!")
                // Chaque texture lue doit être déclarée, sinon le pilote
                // refuse le programme.
                for (bind in pass.binds) {
                    assertWithMessage("${entry.id} : ${bind}_raw manquant")
                .that(pass.fragmentSource).contains("${bind}_raw")
                }
            }
        }
    }

    @Test
    fun `l agrandissement Anime4K double bien la resolution`() {
        // Le défaut historique en un seul test : tant que WIDTH était
        // commenté, cette passe rendait en 960x540 et l'agrandissement
        // n'existait pas.
        val entry = ShaderLibrary.byId(ShaderLibrary.ANIME4K_UPSCALE)!!
        val program = MpvUserShader.parse(entry.id, assetFile(entry.assetPath!!).readText())
        val plan = MpvShaderPlan.build(listOf(program), 960, 540, 1920, 1080)

        assertThat(plan.passes[0].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
        assertThat(plan.passes[1].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
    }

    @Test
    fun `FSR rend directement a la taille de l ecran`() {
        val entry = ShaderLibrary.byId(ShaderLibrary.FSR)!!
        val program = MpvUserShader.parse(entry.id, assetFile(entry.assetPath!!).readText())
        // Agrandissement non entier : c'est là qu'un shader qui doublerait
        // bêtement se ferait prendre.
        val plan = MpvShaderPlan.build(listOf(program), 1280, 720, 1920, 1080)
        assertThat(plan.passes[0].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
        assertThat(plan.passes[1].size).isEqualTo(MpvShaderPlan.Size(1920, 1080))
    }

    @Test
    fun `les passes a deux textures declarent bien les deux`() {
        // Anime4K restauration relit la carte de traits de la passe 1. Ce
        // besoin est exactement ce qu'une chaîne linéaire ne sait pas
        // exprimer, donc ce qui justifie l'exécuteur à textures nommées.
        val entry = ShaderLibrary.byId(ShaderLibrary.ANIME4K_RESTORE)!!
        val program = MpvUserShader.parse(entry.id, assetFile(entry.assetPath!!).readText())
        assertThat(program.passes[0].save).isEqualTo("A4K_LINE")
        assertThat(program.passes[1].binds).containsExactly("HOOKED", "A4K_LINE").inOrder()
    }

    @Test
    fun `une chaine complete reste sous le plafond de passes`() {
        val programs = listOf(ShaderLibrary.DEBAND, ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.ANIME4K_UPSCALE)
            .mapNotNull(ShaderLibrary::byId)
            .map { MpvUserShader.parse(it.id, assetFile(it.assetPath!!).readText()) }
        val plan = MpvShaderPlan.build(programs, 960, 540, 1920, 1080)
        assertThat(plan.warnings.filterNot { it.contains("COMPONENTS 2 ignore") }).isEmpty()
        assertThat(plan.passes.size).isAtMost(MpvShaderPlan.MAX_PASSES)
        assertThat(plan.passes).hasSize(6)
    }
}
