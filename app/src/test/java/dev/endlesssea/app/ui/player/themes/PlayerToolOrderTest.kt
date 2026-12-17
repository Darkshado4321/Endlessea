package dev.endlesssea.app.ui.player.themes

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerToolOrderTest {

    @Test
    fun `parametres et liste sont entre minuterie et cadrage`() {
        val d = PlayerToolOrder.DEFAULT
        assertThat(d.subList(d.indexOf("sleep_shortcut"), d.indexOf("framing") + 1))
            .containsExactly("sleep_shortcut", "more_settings", "playlist", "framing")
            .inOrder()
    }

    @Test
    fun `un outil ajoute par une mise a jour ne part pas en fin de barre`() {
        // Ordre enregistré par une version antérieure : ni more_settings ni playlist.
        val ancien = "quality,subtitles,audio,speed,sleep_shortcut,framing,filters"
        val fusion = PlayerToolOrder.parse(ancien)
        assertThat(fusion.indexOf("more_settings")).isGreaterThan(fusion.indexOf("sleep_shortcut"))
        assertThat(fusion.indexOf("playlist")).isLessThan(fusion.indexOf("framing"))
        assertThat(fusion).containsNoDuplicates()
        assertThat(fusion).containsAtLeastElementsIn(PlayerToolOrder.DEFAULT)
    }

    @Test
    fun `l'ordre personnalise est preserve`() {
        val perso = "audio,quality,subtitles"
        val fusion = PlayerToolOrder.parse(perso)
        assertThat(fusion.indexOf("audio")).isLessThan(fusion.indexOf("quality"))
        assertThat(fusion.indexOf("quality")).isLessThan(fusion.indexOf("subtitles"))
    }

    @Test
    fun `une preference vide ou invalide retombe sur l'ordre par defaut`() {
        assertThat(PlayerToolOrder.parse(null)).isEqualTo(PlayerToolOrder.DEFAULT)
        assertThat(PlayerToolOrder.parse("")).isEqualTo(PlayerToolOrder.DEFAULT)
        assertThat(PlayerToolOrder.parse("zzz,yyy")).isEqualTo(PlayerToolOrder.DEFAULT)
    }

    @Test
    fun `chaque outil a un libelle`() {
        PlayerToolOrder.DEFAULT.forEach {
            assertThat(PlayerToolOrder.LABELS).containsKey(it)
        }
    }
}
