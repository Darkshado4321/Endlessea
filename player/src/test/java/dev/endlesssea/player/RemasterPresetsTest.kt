package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §image : chaîne de remastérisation (shaders mpv).
 */
class RemasterPresetsTest {

    @Test
    fun `an unknown value falls back to none rather than crashing`() {
        for (bad in listOf(null, "", "   ", "licorne")) {
            assertThat(RemasterPreset.of(bad)).isEqualTo(RemasterPreset.NONE)
        }
        assertThat(RemasterPreset.of("FULL")).isEqualTo(RemasterPreset.FULL)
        assertThat(RemasterPreset.of(" upscale ")).isEqualTo(RemasterPreset.UPSCALE)
    }

    @Test
    fun `presets point at shaders that are actually shipped`() {
        // Ces deux fichiers existaient dans l'APK sans aucun appelant.
        val all = RemasterPreset.entries.flatMap { it.shaders }.toSet()
        assertThat(all).containsExactly(
            "shaders/mpv/cinema_upscale_lite.glsl",
            "shaders/mpv/cinema_sharpen_rcas.glsl",
        )
    }

    @Test
    fun `the full chain keeps its order`() {
        // L'agrandissement doit passer AVANT la nettete, sinon on accentue
        // les defauts avant de les corriger.
        assertThat(RemasterPreset.FULL.shaders).containsExactly(
            "shaders/mpv/cinema_upscale_lite.glsl",
            "shaders/mpv/cinema_sharpen_rcas.glsl",
        ).inOrder()
    }

    @Test
    fun `none applies no shader at all`() {
        assertThat(RemasterPreset.NONE.shaders).isEmpty()
        assertThat(RemasterPreset.glslShadersOption(RemasterPreset.NONE.shaders)).isEmpty()
    }

    @Test
    fun `the mpv option separates shaders with a colon`() {
        val opt = RemasterPreset.glslShadersOption(listOf("/a/one.glsl", "/a/two.glsl"))
        assertThat(opt).isEqualTo("/a/one.glsl:/a/two.glsl")
    }

    @Test
    fun `a path containing a colon is dropped rather than breaking the chain`() {
        // mpv separe par « : » : un chemin qui en contient casserait
        // silencieusement toute la chaine, y compris les shaders valides.
        val opt = RemasterPreset.glslShadersOption(listOf("/ok.glsl", "/bad:path.glsl", "", "   "))
        assertThat(opt).isEqualTo("/ok.glsl")
    }

    @Test
    fun `mediacodec embed disables remastering instead of promising it`() {
        // Ce mode court-circuite le rendu GPU de mpv : aucun shader ne
        // s'applique. Laisser le reglage actif mentirait a l'utilisateur.
        for (preset in RemasterPreset.entries) {
            assertThat(RemasterPreset.effective(preset, gpuNext = true, mediacodecEmbed = true))
                .isEqualTo(RemasterPreset.NONE)
        }
    }

    @Test
    fun `the full chain is degraded without gpu-next`() {
        assertThat(RemasterPreset.effective(RemasterPreset.FULL, gpuNext = false, mediacodecEmbed = false))
            .isEqualTo(RemasterPreset.SHARPEN)
        assertThat(RemasterPreset.effective(RemasterPreset.FULL, gpuNext = true, mediacodecEmbed = false))
            .isEqualTo(RemasterPreset.FULL)
    }

    @Test
    fun `every preset is described for the user`() {
        for (preset in RemasterPreset.entries) {
            assertThat(preset.label).isNotEmpty()
            assertThat(preset.description).isNotEmpty()
            assertThat(preset.id).isNotEmpty()
        }
        assertThat(RemasterPreset.entries.map { it.id }.toSet()).hasSize(RemasterPreset.entries.size)
    }
}
