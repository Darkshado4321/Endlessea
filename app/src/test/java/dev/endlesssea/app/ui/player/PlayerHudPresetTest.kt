package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.player.themes.PlayerToolOrder
import org.junit.Test

/** §es-093 : preset complet, export/import via le modèle .esui.json. */
class PlayerHudPresetTest {

    @Test
    fun `aller retour export import conserve tout`() {
        val preset = PlayerHudPreset(
            name = "Mon preset",
            themeId = "liquide_verre",
            hiddenButtons = setOf("danmaku", "cast", "inconnu"),
            toolOrder = listOf("subtitles", "quality") +
                PlayerToolOrder.DEFAULT.filter { it !in setOf("subtitles", "quality") },
            seekbarAtTop = true,
            toolsAtTop = true,
            hudOpacity = 0.7f,
            hudCompact = true,
            progressThickness = 9,
            progressRounded = false,
        )
        val (imported, errors) = PlayerHudPreset.importJson(preset.exportJson())
        assertThat(errors).isEmpty()
        assertThat(imported).isNotNull()
        imported!!
        assertThat(imported.name).isEqualTo("Mon preset")
        assertThat(imported.themeId).isEqualTo("liquide_verre")
        // Identifiant inconnu écarté à l'assainissement.
        assertThat(imported.hiddenButtons).containsExactly("danmaku", "cast")
        assertThat(imported.toolOrder.take(2)).containsExactly("subtitles", "quality").inOrder()
        assertThat(imported.seekbarAtTop).isTrue()
        assertThat(imported.toolsAtTop).isTrue()
        assertThat(imported.hudOpacity).isWithin(0.01f).of(0.7f)
        assertThat(imported.hudCompact).isTrue()
        assertThat(imported.progressThickness).isEqualTo(9)
        assertThat(imported.progressRounded).isFalse()
    }

    @Test
    fun `presets integres couvrent chaque theme`() {
        val themes = PlayerHudPreset.BUILT_INS.map { it.themeId }.toSet()
        assertThat(themes).containsAtLeast(
            "cinema", "epure", "minimal_gestes", "pro", "liquide_verre", "tv_focus",
        )
        PlayerHudPreset.BUILT_INS.forEach { preset ->
            val (imported, errors) = PlayerHudPreset.importJson(preset.exportJson())
            assertThat(errors).isEmpty()
            assertThat(imported!!.themeId).isEqualTo(preset.themeId)
        }
    }

    @Test
    fun `import refuse sans reglage lecteur`() {
        val (preset, errors) = PlayerHudPreset.importJson(
            """{"format":"endless-sea-ui-profile","formatVersion":1,""" +
                """"document":{"schemaVersion":1,"choices":{"home":"standard"}}}""",
        )
        assertThat(preset).isNull()
        assertThat(errors).isNotEmpty()
    }

    @Test
    fun `disposition 14N aller retour sans secret`() {
        val preset = PlayerHudPreset(
            name = "Disposition test",
            themeId = "cinematique",
            hiddenButtons = emptySet(),
            toolOrder = PlayerToolOrder.DEFAULT,
            dockCompactTools = false,
            subtitleScaleMultiplier = 1.4f,
            subtitleBottomOverride = 0.2f,
            seekSensitivity = 0.7f,
            volumeSensitivity = 1.3f,
            brightnessSensitivity = 0.9f,
        )
        val json = preset.exportJson()
        assertThat(json).doesNotContain("http")
        assertThat(json.lowercase()).doesNotContain("api_key")
        assertThat(json.lowercase()).doesNotContain("cookie")
        val (imported, errors) = PlayerHudPreset.importJson(json)
        assertThat(errors).isEmpty()
        imported!!
        assertThat(imported.dockCompactTools).isFalse()
        assertThat(imported.subtitleScaleMultiplier).isWithin(0.01f).of(1.4f)
        assertThat(imported.subtitleBottomOverride).isWithin(0.01f).of(0.2f)
        assertThat(imported.seekSensitivity).isWithin(0.01f).of(0.7f)
        assertThat(preset.previewLines()).isNotEmpty()
        // Trois dispositions intégrées 14-N.
        assertThat(
            PlayerHudPreset.BUILT_INS.map { it.name },
        ).containsAtLeast(
            "Disposition Lecture", "Disposition Contrôle", "Disposition Salon",
        )
    }

    @Test
    fun `bornes appliquees`() {
        val p = PlayerHudPreset(
            name = "x", themeId = "nimporte",
            hiddenButtons = emptySet(), toolOrder = emptyList(),
            hudOpacity = 5f, progressThickness = 99,
        ).sanitized()
        assertThat(p.themeId).isEqualTo("cinema")
        assertThat(p.hudOpacity).isEqualTo(1.0f)
        assertThat(p.progressThickness).isEqualTo(14)
        assertThat(p.toolOrder).containsExactlyElementsIn(PlayerToolOrder.DEFAULT).inOrder()
    }
}
