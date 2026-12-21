package dev.endlesssea.app.ui.settings

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.player.shaders.ShaderLibrary
import org.junit.Test

/**
 * L'écran de réglage affiche « ce qui s'applique ». Ces tests vérifient que
 * cette phrase dit vrai, sans lancer l'interface.
 *
 * C'est la contrepartie de la règle « un réglage doit montrer son effet » :
 * un aperçu faux est pire qu'une absence d'aperçu, parce qu'on lui fait
 * confiance.
 */
class ShaderChainSummaryTest {

    @Test
    fun `sans shader la phrase le dit clairement`() {
        val s = summarizeShaderChain(emptyList(), 1f)
        assertThat(s.chosen).isEmpty()
        assertThat(s.totalPasses).isEqualTo(0)
        assertThat(s.appliedLine).contains("Aucun shader")
        assertThat(s.loadWarning).isNull()
        assertThat(s.conflicts).isEmpty()
    }

    @Test
    fun `le nombre de passes annonce est la somme reelle`() {
        val ids = listOf(ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.ANIME4K_UPSCALE)
        val s = summarizeShaderChain(ids, 1f)
        val attendu = ids.mapNotNull(ShaderLibrary::byId).sumOf { it.passes }
        assertThat(s.totalPasses).isEqualTo(attendu)
        assertThat(s.appliedLine).contains("$attendu passes")
    }

    @Test
    fun `l ordre affiche est l ordre d execution et non celui de la saisie`() {
        // L'utilisateur coche l'agrandissement d'abord ; il s'exécute
        // pourtant en dernier. Afficher l'ordre de saisie laisserait croire
        // que l'agrandissement précède la restauration.
        val s = summarizeShaderChain(
            listOf(ShaderLibrary.ANIME4K_UPSCALE, ShaderLibrary.DEBAND, ShaderLibrary.ANIME4K_RESTORE),
            1f,
        )
        assertThat(s.chosen.map { it.id }).containsExactly(
            ShaderLibrary.DEBAND, ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.ANIME4K_UPSCALE,
        ).inOrder()
    }

    @Test
    fun `deux agrandisseurs declenchent un avertissement de conflit`() {
        val s = summarizeShaderChain(listOf(ShaderLibrary.ANIME4K_UPSCALE, ShaderLibrary.FSR), 1f)
        assertThat(s.conflicts).hasSize(1)
    }

    @Test
    fun `une charge excessive est signalee`() {
        val tout = ShaderLibrary.BUILT_IN.map { it.id }
        val s = summarizeShaderChain(tout, 1f)
        assertThat(s.loadWarning).isNotNull()
    }

    @Test
    fun `une charge raisonnable ne declenche aucune alarme`() {
        // Crier au loup sur une sélection légère ferait ignorer
        // l'avertissement quand il compte vraiment.
        val s = summarizeShaderChain(listOf(ShaderLibrary.DEBAND), 2f)
        assertThat(s.loadWarning).isNull()
    }

    @Test
    fun `un identifiant inconnu est ignore sans faire planter l ecran`() {
        // Une préférence peut contenir l'identifiant d'un shader retiré
        // d'une version ultérieure. L'écran doit continuer de s'afficher.
        val s = summarizeShaderChain(listOf("shader_disparu", ShaderLibrary.DEBAND), 1f)
        assertThat(s.chosen.map { it.id }).containsExactly(ShaderLibrary.DEBAND)
        assertThat(s.totalPasses).isEqualTo(ShaderLibrary.byId(ShaderLibrary.DEBAND)!!.passes)
    }

    @Test
    fun `la phrase appliquee mentionne le cout en rendus plein ecran`() {
        val s = summarizeShaderChain(listOf(ShaderLibrary.FSR), 1f)
        assertThat(s.appliedLine).contains("plein écran")
        assertThat(s.fullscreenCost).isGreaterThan(0f)
    }
}
