package dev.endlesssea.app.ui.player.themes

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §es-090 : cohérence registre ↔ thèmes ↔ presets ↔ ordre.
 * Ajouter un outil = une déclaration ; ce test échoue si une pièce
 * dérivée ne suit pas.
 */
class PlayerToolRegistryTest {

    @Test
    fun `identifiants uniques et zones declarees`() {
        val ids = PlayerToolRegistry.ALL.map { it.id }
        assertThat(ids).containsNoDuplicates()
        assertThat(ids).containsAtLeast("mini_player", "autosync")
        PlayerToolRegistry.ALL.forEach { def ->
            assertThat(def.label).isNotEmpty()
            if (def.zone == PlayerToolZone.DOCK) {
                assertThat(def.orderable).isTrue()
            }
        }
    }

    @Test
    fun `ordre du dock derive et historique preserve`() {
        val dock = PlayerToolOrder.DEFAULT
        assertThat(dock).containsExactlyElementsIn(
            PlayerToolRegistry.dockTools.map { it.id },
        ).inOrder()
        // Positions historiques inchangées, nouveaux outils en fin.
        assertThat(dock.subList(0, 8)).containsExactly(
            "quality", "subtitles", "subtitle_style", "audio",
            "speed", "sleep_shortcut", "more_settings", "playlist",
        ).inOrder()
        assertThat(dock.takeLast(2)).containsExactly("mini_player", "autosync").inOrder()
        dock.forEach { assertThat(PlayerToolOrder.LABELS).containsKey(it) }
    }

    @Test
    fun `presets derives identiques aux historiques plus nouveaux outils`() {
        assertThat(PlayerButtonPresets.COMPLET_HIDDEN).isEmpty()
        assertThat(PlayerButtonPresets.ESSENTIEL_HIDDEN).containsAtLeast(
            "decoder_pill", "step_back", "ab_loop", "customize",
            "mini_player", "autosync",
        )
        assertThat(PlayerButtonPresets.ESSENTIEL_HIDDEN)
            .containsNoneOf("sync_bar", "quick_fit", "subtitles", "quality")
        assertThat(PlayerButtonPresets.EPURE_HIDDEN).containsAtLeast(
            "prev_ep", "next_ep", "battery_saver", "sync_bar",
        )
        // Qualité reste visible en Vue pure, comme avant.
        assertThat(PlayerButtonPresets.EPURE_HIDDEN).doesNotContain("quality")
        val ids = PlayerToolRegistry.ALL.map { it.id }.toSet()
        PlayerPresetIds.ALL.forEach { preset ->
            assertThat(ids).containsAtLeastElementsIn(
                PlayerToolRegistry.hiddenForPreset(preset),
            )
        }
    }

    @Test
    fun `chaque theme rend tout le registre`() {
        val registryIds = PlayerToolRegistry.ALL.map { it.id }.toSet()
        ThemeProvider.all.values.forEach { theme ->
            assertThat(theme.supportedToolIds).containsAtLeastElementsIn(registryIds)
            assertThat(theme.description).isNotEmpty()
        }
    }

    @Test
    fun `chaque outil du dock a une liaison generique`() {
        val state = PlayerControlsState(
            chapters = listOf(
                dev.endlesssea.player.Media3ChapterSegment("Intro", 0L, 60_000L, "Chapitre"),
            ),
            hasLinks = true,
            statsVisible = true,
            batterySaverActive = true,
        )
        PlayerToolRegistry.dockTools.forEach { def ->
            assertThat(toolBinding(def.id, state, PlayerControlsActions()))
                .isNotNull()
        }
        // Outils du haut rendus génériquement par les thèmes d'échafaudage.
        listOf(
            "back", "decoder_pill", "chapters", "stats", "battery_saver",
            "sync_bar", "quick_fit", "lock", "pip",
        ).forEach { id ->
            assertThat(toolBinding(id, state, PlayerControlsActions())).isNotNull()
        }
    }

    @Test
    fun `ancien ordre enregistre recoit les nouveaux outils apres customize`() {
        val ancien = "quality,subtitles,audio,speed,sleep_shortcut,more_settings," +
            "playlist,framing,filters,orientation,cast,ab_loop,bookmark,screenshot," +
            "mirror_h,flip_v,danmaku,skip_editor,customize,subtitle_style"
        val fusion = PlayerToolOrder.parse(ancien)
        assertThat(fusion.indexOf("mini_player"))
            .isGreaterThan(fusion.indexOf("customize"))
        assertThat(fusion).containsNoDuplicates()
        assertThat(fusion).containsAtLeastElementsIn(PlayerToolOrder.DEFAULT)
    }
}
