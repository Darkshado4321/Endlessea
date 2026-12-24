package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UiProfileDocumentCodecTest {

    @Test
    fun `aller retour serialisation identique`() {
        val doc = UiProfileDocument(
            id = "user:current",
            name = "Mon interface",
            basePresetId = "builtin:board-nuvio",
            choices = mapOf("card" to "exotic", "navbar" to "dynamic"),
            params = mapOf(
                "background" to mapOf("bg_dim" to "55", "bg_image_present" to "true"),
                "player" to mapOf("hidden_player_buttons" to "danmaku,sync_bar"),
            ),
            preserved = mapOf("card_spec_json" to "{\"preset\":\"exotic\"}"),
        )
        val encoded = UiProfileDocumentCodec.encode(doc)
        assertThat(UiProfileDocumentCodec.decode(encoded)).isEqualTo(doc)
        // Deterministe : re-encoder le decode rend la meme chaine.
        assertThat(UiProfileDocumentCodec.encode(UiProfileDocumentCodec.decode(encoded)!!))
            .isEqualTo(encoded)
    }

    @Test
    fun `document vide aller retour`() {
        val doc = UiProfileDocument()
        assertThat(UiProfileDocumentCodec.decode(UiProfileDocumentCodec.encode(doc)))
            .isEqualTo(doc)
    }

    @Test
    fun `illisible futur ou demesure rend null sans changement`() {
        assertThat(UiProfileDocumentCodec.decode(null)).isNull()
        assertThat(UiProfileDocumentCodec.decode("")).isNull()
        assertThat(UiProfileDocumentCodec.decode("pas du json")).isNull()
        assertThat(
            UiProfileDocumentCodec.decode("{\"schemaVersion\":99,\"choices\":{}}"),
        ).isNull()
        val huge = "{\"schemaVersion\":1,\"name\":\"" +
            "x".repeat(UiProfileDocument.MAX_SERIALIZED_BYTES) + "\"}"
        assertThat(UiProfileDocumentCodec.decode(huge)).isNull()
    }

    @Test
    fun `champs inconnus ignores`() {
        val decoded = UiProfileDocumentCodec.decode(
            "{\"schemaVersion\":1,\"id\":\"user:x\",\"futur\":{\"a\":1}," +
                "\"choices\":{\"card\":\"list\",\"future_family\":\"y\"}}",
        )
        assertThat(decoded).isNotNull()
        assertThat(decoded!!.choices["card"]).isEqualTo("list")
        assertThat(decoded.choices["future_family"]).isEqualTo("y")
    }
}
