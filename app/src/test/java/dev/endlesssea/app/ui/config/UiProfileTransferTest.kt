package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-024 : aller-retour, inconnu, oversize, secrets, rapport. */
class UiProfileTransferTest {

    private fun sample() = UiProfileDocument(
        name = "Mon interface",
        basePresetId = "builtin:board-nuvio",
        choices = mapOf(
            "surface" to "glass", "navbar" to "liquid_glass",
            "home" to "board", "explore" to "rows_by_source",
            "search" to "grouped", "downloads" to "grouped_title",
            "card" to "landscape_rich", "background" to "mesh",
        ),
        params = mapOf(
            "navbar" to mapOf("bar_margin" to "20", "tab_order" to "home,search"),
            "card" to mapOf("card_gap" to "10"),
        ),
        preserved = mapOf("card_spec_json" to "{\"preset\":\"landscape_rich\"}"),
    )

    @Test
    fun `aller retour export import identique`() {
        val exported = UiProfileTransfer.export(sample())
        assertThat(exported).contains("\"format\":\"endless-sea-ui-profile\"")
        assertThat(exported).contains("\"formatVersion\":1")
        assertThat(exported).contains("\"app\":\"EndlessSea\"")
        val preview = UiProfileTransfer.previewImport(exported)
        assertThat(preview.isApplicable).isTrue()
        assertThat(preview.report.errors).isEmpty()
        assertThat(preview.candidate).isEqualTo(sample())
        assertThat(preview.resolved?.home).isEqualTo("board")
        assertThat(preview.report.appliedChoices).containsEntry("card", "landscape_rich")
        assertThat(preview.report.fallbacks).isEmpty()
    }

    @Test
    fun `document nu accepte a l import`() {
        val preview = UiProfileTransfer.previewImport(
            UiProfileDocumentCodec.encode(sample()),
        )
        assertThat(preview.isApplicable).isTrue()
        assertThat(preview.candidate?.choices).containsEntry("home", "board")
    }

    @Test
    fun `inconnu alias famille future et rapport complet`() {
        val raw = """
            {"format":"endless-sea-ui-profile","formatVersion":1,"app":"EndlessSea",
             "name":"Recu","cle-surprise":true,
             "document":{"schemaVersion":1,"id":"user:current","name":"Recu",
               "basePresetId":"builtin:du-futur",
               "choices":{"card":"poster","home":"hologramme",
                          "navbar":"rail","famille-future":"x"},
               "params":{"navbar":{"bar_margin":"12"}}}}
        """.trimIndent()
        val preview = UiProfileTransfer.previewImport(raw)
        assertThat(preview.isApplicable).isTrue()
        assertThat(preview.candidate?.choices).containsEntry("card", "modern")
        assertThat(preview.candidate?.choices).containsEntry("home", "standard")
        assertThat(preview.candidate?.choices).containsEntry("famille-future", "x")
        assertThat(preview.resolved?.navbar).isEqualTo("rail")
        assertThat(preview.report.aliasesResolved)
            .containsExactly(UiImportAlias("card", "poster", "modern"))
        assertThat(preview.report.fallbacks)
            .containsExactly(UiImportFallback("home", "hologramme", "standard"))
        assertThat(preview.report.unknownFamilies).containsExactly("famille-future")
        assertThat(preview.report.unknownPresetId).isEqualTo("builtin:du-futur")
        assertThat(preview.report.ignoredKeys).contains("cle-surprise")
    }

    @Test
    fun `oversize et illisible et version future rejetes sans candidat`() {
        val big = "{" + "\"x\":\"" + "a".repeat(UiProfileTransfer.MAX_BYTES) + "\"}"
        val oversize = UiProfileTransfer.previewImport(big)
        assertThat(oversize.candidate).isNull()
        assertThat(oversize.isApplicable).isFalse()
        assertThat(oversize.report.errors).hasSize(1)

        assertThat(UiProfileTransfer.previewImport("pas du json").candidate).isNull()
        assertThat(UiProfileTransfer.previewImport("").candidate).isNull()
        assertThat(UiProfileTransfer.previewImport(null).candidate).isNull()
        val future = UiProfileTransfer.previewImport(
            """{"format":"endless-sea-ui-profile","formatVersion":99,"document":{"schemaVersion":1}}""",
        )
        assertThat(future.candidate).isNull()
        val wrongFormat = UiProfileTransfer.previewImport(
            """{"format":"autre","formatVersion":1,"document":{"schemaVersion":1}}""",
        )
        assertThat(wrongFormat.candidate).isNull()
        val badSection = UiProfileTransfer.previewImport(
            """{"schemaVersion":1,"choices":"pas-un-objet"}""",
        )
        assertThat(badSection.candidate).isNull()
    }

    @Test
    fun `export ne contient ni secret ni URI locale`() {
        val dirty = sample().copy(
            params = mapOf(
                "background" to mapOf(
                    "bg_image_uri" to "content://media/external/images/42",
                    "bg_dim" to "55",
                ),
                "surface" to mapOf("api_token" to "s3cret", "glass_overlay" to "12"),
                "home" to mapOf("wallpaper" to "file:///data/local/x.png"),
            ),
            preserved = mapOf(
                "card_spec_json" to "{}",
                "tracker_token" to "s3cret",
                "home_section_prefs" to "[]",
            ),
        )
        val exported = UiProfileTransfer.export(dirty)
        assertThat(exported).doesNotContain("content://")
        assertThat(exported).doesNotContain("file://")
        assertThat(exported).doesNotContain("s3cret")
        assertThat(exported).doesNotContain("bg_image_uri")
        val (clean, stripped) = UiProfileTransfer.sanitizedForExport(dirty)
        assertThat(clean.params["background"]).containsExactly("bg_dim", "55")
        assertThat(clean.preserved.keys)
            .containsExactly("card_spec_json", "home_section_prefs")
        assertThat(stripped).containsAtLeast(
            "background.bg_image_uri", "surface.api_token",
            "home.wallpaper", "preserved:tracker_token",
        )
    }

    @Test
    fun `import retire secrets et URI et les liste`() {
        val raw = """
            {"schemaVersion":1,
             "choices":{"background":"image"},
             "params":{"background":{"bg_image_uri":"content://media/1","bg_dim":"40"}},
             "preserved":{"card_spec_json":"{}","session_cookie":"abc"}}
        """.trimIndent()
        val preview = UiProfileTransfer.previewImport(raw)
        assertThat(preview.isApplicable).isTrue()
        assertThat(preview.candidate?.params?.get("background"))
            .containsExactly("bg_dim", "40")
        assertThat(preview.candidate?.preserved?.keys)
            .containsExactly("card_spec_json")
        assertThat(preview.report.strippedSensitiveKeys)
            .containsAtLeast("background.bg_image_uri", "preserved:session_cookie")
    }
}
