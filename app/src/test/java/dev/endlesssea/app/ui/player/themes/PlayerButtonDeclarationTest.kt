package dev.endlesssea.app.ui.player.themes

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerButtonDeclarationTest {

    @Test
    fun `sync_bar et quick_fit declares masquables`() {
        val ids = ALL_PLAYER_BUTTONS.map { it.first }
        assertThat(ids).containsAtLeast("sync_bar", "quick_fit")
        assertThat(ids).containsNoDuplicates()
        // Presets sobres : masques. Essentiel/Complet : visibles comme
        // avant, aucun changement visuel par defaut.
        assertThat(PlayerButtonPresets.EPURE_HIDDEN).containsAtLeast("sync_bar", "quick_fit")
        assertThat(PlayerButtonPresets.MINIMALISTE_HIDDEN)
            .containsAtLeast("sync_bar", "quick_fit")
        assertThat(PlayerButtonPresets.ESSENTIEL_HIDDEN)
            .containsNoneOf("sync_bar", "quick_fit")
        assertThat(PlayerButtonPresets.COMPLET_HIDDEN).isEmpty()
    }

    @Test
    fun `presets et ordre ne nomment que des boutons declares`() {
        val ids = ALL_PLAYER_BUTTONS.map { it.first }.toSet()
        val presets = listOf(
            PlayerButtonPresets.ESSENTIEL_HIDDEN,
            PlayerButtonPresets.COMPLET_HIDDEN,
            PlayerButtonPresets.MINIMALISTE_HIDDEN,
            PlayerButtonPresets.EPURE_HIDDEN,
        )
        for (preset in presets) {
            assertThat(ids).containsAtLeastElementsIn(preset)
        }
        assertThat(ids).containsAtLeastElementsIn(PlayerToolOrder.DEFAULT)
    }
}
