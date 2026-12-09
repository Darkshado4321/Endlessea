package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.skip.SkipSegment
import dev.endlesssea.app.skip.SkipType
import org.junit.Test

class PlayerCommandHelpersTest {

    @Test
    fun parsePlayerScriptCommand_reconnaitLesCommandesConnues() {
        assertThat(parsePlayerScriptCommand("seek 15")).isEqualTo(PlayerScriptAction.Seek(15))
        assertThat(parsePlayerScriptCommand("  SEEK -30 ")).isEqualTo(PlayerScriptAction.Seek(-30))
        assertThat(parsePlayerScriptCommand("speed 1.5")).isEqualTo(PlayerScriptAction.Speed(1.5f))
        assertThat(parsePlayerScriptCommand("cycle-pause")).isEqualTo(PlayerScriptAction.TogglePause)
        assertThat(parsePlayerScriptCommand("ab-loop")).isEqualTo(PlayerScriptAction.ToggleAbLoop)
        assertThat(parsePlayerScriptCommand("frame-step")).isEqualTo(PlayerScriptAction.StepForward)
        assertThat(parsePlayerScriptCommand("frame-back-step")).isEqualTo(PlayerScriptAction.StepBackward)
        assertThat(parsePlayerScriptCommand("stats")).isEqualTo(PlayerScriptAction.ToggleStats)
    }

    @Test
    fun parsePlayerScriptCommand_rendLaCommandeBruteQuandElleEstInconnue() {
        assertThat(parsePlayerScriptCommand("commande_inconnue"))
            .isEqualTo(PlayerScriptAction.Unknown("commande_inconnue"))
        // Argument illisible : la commande n'est pas silencieusement ignorée.
        assertThat(parsePlayerScriptCommand("seek beaucoup"))
            .isEqualTo(PlayerScriptAction.Unknown("seek beaucoup"))
        assertThat(parsePlayerScriptCommand("speed vite"))
            .isEqualTo(PlayerScriptAction.Unknown("speed vite"))
    }

    @Test
    fun buildMedia3Chapters_deduitIntroEtOutroDesSecondes() {
        val chapters = buildMedia3Chapters(
            skipSegments = emptyList(),
            introStartSec = 90,
            introEndSec = 180,
            outroStartSec = 1_320,
            durationMs = 1_440_000L,
        )
        assertThat(chapters).hasSize(2)
        assertThat(chapters[0].title).isEqualTo("Intro")
        assertThat(chapters[0].startMs).isEqualTo(90_000L)
        assertThat(chapters[0].endMs).isEqualTo(180_000L)
        assertThat(chapters[0].categoryLabel).isEqualTo("INTRO")
        assertThat(chapters[1].title).isEqualTo("Outro / Crédits")
        assertThat(chapters[1].startMs).isEqualTo(1_320_000L)
        // La fin annoncée est plus proche que la fin réelle : on garde la durée du média.
        assertThat(chapters[1].endMs).isEqualTo(1_440_000L)
    }

    @Test
    fun buildMedia3Chapters_rendLesChapitresTriesSansDoublon() {
        val chapters = buildMedia3Chapters(
            skipSegments = listOf(
                SkipSegment(type = SkipType.INTRO, startMs = 60_000L, endMs = 150_000L),
            ),
            introStartSec = 90,
            introEndSec = 180,
            outroStartSec = null,
            durationMs = 1_200_000L,
        )
        // Le marqueur déduit ne doit pas doubler un segment déjà fourni.
        assertThat(chapters).hasSize(1)
        assertThat(chapters[0].startMs).isEqualTo(60_000L)
        assertThat(chapters[0].categoryLabel).isEqualTo("INTRO")
    }

    @Test
    fun buildMedia3Chapters_sansMarqueurRendUneListeVide() {
        val chapters = buildMedia3Chapters(
            skipSegments = emptyList(),
            introStartSec = null,
            introEndSec = null,
            outroStartSec = null,
            durationMs = 600_000L,
        )
        assertThat(chapters).isEmpty()
    }
}
