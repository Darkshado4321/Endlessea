package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §tranche14-H — logique pure des états de bouton unifiés :
 * chargement anti-double-tap, succès/sélectionné, erreur réessayable.
 */
class EsButtonLogicTest {

    @Test
    fun `loading blocks clicks`() {
        assertThat(
            EsButtonLogic.clickEnabled(enabled = true, EsButtonState.Loading),
        ).isFalse()
        assertThat(EsButtonLogic.showsSpinner(EsButtonState.Loading)).isTrue()
    }

    @Test
    fun `disabled stays disabled in every state`() {
        EsButtonState.entries.forEach { state ->
            assertThat(EsButtonLogic.clickEnabled(enabled = false, state)).isFalse()
        }
    }

    @Test
    fun `error remains clickable for retry`() {
        assertThat(
            EsButtonLogic.clickEnabled(enabled = true, EsButtonState.Error),
        ).isTrue()
        assertThat(EsButtonLogic.showsError(EsButtonState.Error)).isTrue()
    }

    @Test
    fun `check shown for success and selected`() {
        assertThat(
            EsButtonLogic.showsCheck(EsButtonState.Success, selected = false),
        ).isTrue()
        assertThat(
            EsButtonLogic.showsCheck(EsButtonState.Normal, selected = true),
        ).isTrue()
        assertThat(
            EsButtonLogic.showsCheck(EsButtonState.Normal, selected = false),
        ).isFalse()
    }
}
