package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Test

/** §chantier H — diff d'axes avant application (atelier + presets). */
class UiAxisDiffTest {

    @Test
    fun `candidat egal actuel et defaut badge actuel defaut`() {
        val change = uiAxisChange(StyleFamilies.HISTORY, "bootiful", "bootiful")
        assertThat(change.changesCurrent).isFalse()
        assertThat(change.differsFromDefault).isFalse()
        assertThat(change.badge).isEqualTo(UiAxisBadge.CURRENT_DEFAULT)
    }

    @Test
    fun `actuel hors defaut badge actuel modifie vs defaut`() {
        val change = uiAxisChange(StyleFamilies.HISTORY, "frosted", "frosted")
        assertThat(change.changesCurrent).isFalse()
        assertThat(change.currentDiffersFromDefault).isTrue()
        assertThat(change.badge).isEqualTo(UiAxisBadge.CURRENT)
    }

    @Test
    fun `retour au defaut distingue d un vrai changement`() {
        val back = uiAxisChange(StyleFamilies.HISTORY, "frosted", "bootiful")
        assertThat(back.changesCurrent).isTrue()
        assertThat(back.badge).isEqualTo(UiAxisBadge.CHANGED_TO_DEFAULT)

        val modified = uiAxisChange(StyleFamilies.HISTORY, "bootiful", "resume_rich")
        assertThat(modified.changesCurrent).isTrue()
        assertThat(modified.differsFromDefault).isTrue()
        assertThat(modified.badge).isEqualTo(UiAxisBadge.MODIFIED)
    }

    @Test
    fun `candidat inconnu normalise sur defaut pas de faux modifie`() {
        val change = uiAxisChange(StyleFamilies.HISTORY, "bootiful", "variante_future")
        assertThat(change.candidateVariant).isEqualTo("bootiful")
        assertThat(change.changesCurrent).isFalse()
    }

    @Test
    fun `defaut effectif navbar reference pas classic`() {
        val change = uiAxisChange(StyleFamilies.NAVBAR, "reference", "reference")
        assertThat(change.defaultVariant).isEqualTo("reference")
        assertThat(change.badge).isEqualTo(UiAxisBadge.CURRENT_DEFAULT)
    }

    @Test
    fun `resume preset axes changes conformes conserves ordre registre`() {
        val current = UiConfigResolver.resolve(UiProfileDocument()).choices
        val preset = UiPresets.byId("builtin:board-nuvio")!!
        val summary = uiPresetChangeSummary(current, preset)

        // Ordre du registre, pas ordre alphabétique ni ordre de la map.
        val registryOrder = StyleFamilies.all.map { it.familyId }
        assertThat(summary.changed.map { it.familyId })
            .isEqualTo(registryOrder.filter { id -> summary.changed.any { it.familyId == id } })
        // history bootiful -> resume_rich fait partie des changements.
        val history = summary.changed.first { it.familyId == "history" }
        assertThat(history.currentVariant).isEqualTo("bootiful")
        assertThat(history.candidateVariant).isEqualTo("resume_rich")
        assertThat(history.badge).isEqualTo(UiAxisBadge.MODIFIED)
        // motion/typography non spécifiés : conservés.
        assertThat(summary.keptFamilyIds).containsAtLeast("motion", "typography")
        assertThat(summary.unknownFamilyIds).isEmpty()
        assertThat(summary.specifiedCount).isEqualTo(preset.choices.size)
    }

    @Test
    fun `preset deja conforme aucun changement`() {
        val preset = UiPresets.byId(UiPresets.DEFAULT_ID)!!
        val current = UiConfigResolver.resolve(
            UiConfigResolver.applyPreset(UiProfileDocument(), preset),
        ).choices
        val summary = uiPresetChangeSummary(current, preset)
        assertThat(summary.hasChanges).isFalse()
        assertThat(summary.alreadyConforming).hasSize(preset.choices.size)
    }

    @Test
    fun `famille inconnue du preset signalee ignoree`() {
        val preset = UiPreset(
            id = "test:future",
            name = "Future",
            choices = mapOf("history" to "compact_line", "famille_future" to "x"),
        )
        val summary = uiPresetChangeSummary(emptyMap(), preset)
        assertThat(summary.unknownFamilyIds).containsExactly("famille_future")
        assertThat(summary.changed.map { it.familyId }).containsExactly("history")
        // Familles absentes de la config actuelle : défaut effectif.
        assertThat(summary.changed.single().currentVariant).isEqualTo("bootiful")
    }
}
