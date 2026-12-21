package dev.endlesssea.player.shaders

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ShaderLibraryTest {

    @Test
    fun `les identifiants sont uniques et les chemins renseignes`() {
        val ids = ShaderLibrary.BUILT_IN.map { it.id }
        assertThat(ids).containsNoDuplicates()
        assertThat(ShaderLibrary.BUILT_IN.all { !it.assetPath.isNullOrBlank() }).isTrue()
        assertThat(ShaderLibrary.BUILT_IN.all { it.passes >= 1 }).isTrue()
    }

    @Test
    fun `chaque shader livre est multi passes`() {
        // C'est la raison d'être de ce catalogue : un shader à une passe ne
        // peut pas faire ce que fait mpv. Si une entrée tombait à une
        // passe, elle aurait sa place dans le gros shader, pas ici.
        assertThat(ShaderLibrary.BUILT_IN.all { it.passes >= 2 }).isTrue()
    }

    @Test
    fun `les conflits declares sont reciproques`() {
        // Un conflit déclaré d'un seul côté ne serait détecté que dans un
        // sens, selon l'ordre où l'utilisateur coche les cases.
        for (e in ShaderLibrary.BUILT_IN) {
            for (otherId in e.conflictsWith) {
                val other = ShaderLibrary.byId(otherId)
                assertThat(other).isNotNull()
                assertThat(other!!.conflictsWith).contains(e.id)
            }
        }
    }

    @Test
    fun `deux agrandisseurs ensemble sont signales`() {
        val c = ShaderLibrary.conflicts(listOf(ShaderLibrary.ANIME4K_UPSCALE, ShaderLibrary.FSR))
        assertThat(c).hasSize(1)
    }

    @Test
    fun `une selection saine ne signale aucun conflit`() {
        val c = ShaderLibrary.conflicts(
            listOf(ShaderLibrary.DEBAND, ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.ANIME4K_UPSCALE),
        )
        assertThat(c).isEmpty()
    }

    @Test
    fun `l ordre d execution place la couleur avant la restauration avant l agrandissement`() {
        val order = ShaderLibrary.inExecutionOrder(
            // Volontairement donné à l'envers.
            listOf(ShaderLibrary.ANIME4K_UPSCALE, ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.DEBAND),
        ).map { it.id }
        assertThat(order).containsExactly(
            ShaderLibrary.DEBAND, ShaderLibrary.ANIME4K_RESTORE, ShaderLibrary.ANIME4K_UPSCALE,
        ).inOrder()
    }

    @Test
    fun `un identifiant inconnu est ignore et ne fait pas planter`() {
        assertThat(ShaderLibrary.byId("inexistant")).isNull()
        assertThat(ShaderLibrary.inExecutionOrder(listOf("inexistant"))).isEmpty()
        assertThat(ShaderLibrary.conflicts(listOf("inexistant", ShaderLibrary.FSR))).isEmpty()
    }

    @Test
    fun `le cout augmente avec le nombre de shaders`() {
        val one = ShaderLibrary.totalFullscreenPasses(listOf(ShaderLibrary.DEBAND), 1f)
        val two = ShaderLibrary.totalFullscreenPasses(
            listOf(ShaderLibrary.DEBAND, ShaderLibrary.FSR), 1f,
        )
        assertThat(two).isGreaterThan(one)
    }

    @Test
    fun `une passe rendue a la resolution d entree coute moins cher quand on agrandit beaucoup`() {
        // Un shader qui travaille sur une source 540p avant un
        // agrandissement vers 1080p ne coûte qu'un quart d'un rendu plein
        // écran. Le dire évite de décourager un réglage peu coûteux.
        val sansAgrandissement = ShaderLibrary.totalFullscreenPasses(listOf(ShaderLibrary.DEBAND), 1f)
        val avecAgrandissement = ShaderLibrary.totalFullscreenPasses(listOf(ShaderLibrary.DEBAND), 2f)
        assertThat(avecAgrandissement).isLessThan(sansAgrandissement)
    }

    @Test
    fun `tout est decrit en francais et sans champ vide`() {
        for (e in ShaderLibrary.BUILT_IN) {
            assertThat(e.label).isNotEmpty()
            assertThat(e.description).isNotEmpty()
            // Une description qui ne dit pas à quoi sert le shader ne sert
            // à rien : on exige une vraie phrase.
            assertThat(e.description.length).isAtLeast(60)
        }
    }
}
