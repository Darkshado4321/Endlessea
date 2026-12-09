package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerCommandHelpersTest {

    @Test
    fun parsePlayerScriptCommand_parsesSeekAndPause() {
        assertThat(parsePlayerScriptCommand("seek:1500")).isEqualTo(PlayerScriptAction.SeekByMs(1500L))
        assertThat(parsePlayerScriptCommand("pause")).isEqualTo(PlayerScriptAction.Pause)
        assertThat(parsePlayerScriptCommand("next")).isEqualTo(PlayerScriptAction.NextEpisode)
        assertThat(parsePlayerScriptCommand("unknown_cmd")).isNull()
    }

    @Test
    fun buildMedia3Chapters_buildsValidIntroAndOutro() {
        val chapters = buildMedia3Chapters(
            durationMs = 1_440_000L,
            markers = PlayerLaunchStore.SkipMarkers(introStartSec = 90, introEndSec = 180, outroStartSec = 1320),
        )
        assertThat(chapters).hasSize(2)
        assertThat(chapters[0].title).isEqualTo("Intro")
        assertThat(chapters[0].startMs).isEqualTo(90_000L)
        assertThat(chapters[0].endMs).isEqualTo(180_000L)
        assertThat(chapters[1].title).isEqualTo("Générique")
    }
}
