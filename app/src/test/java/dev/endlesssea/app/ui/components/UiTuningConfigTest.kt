package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.config.UiConfigResolver
import dev.endlesssea.app.ui.config.UiProfileDocument
import org.junit.After
import org.junit.Test

/** Tranche 2 : UiTuning alimente depuis ResolvedUiConfig. */
class UiTuningConfigTest {

    @After
    fun restore() {
        UiTuning.update(12, 25, "portrait", tintArgb = null, liquid = 40)
        UiTuning.updateCardSpecJson("")
        UiTuning.updateInterfaceStyle("endless_sea")
        UiTuning.updateAnimations(true)
    }

    @Test
    fun `config defauts sans migration repli legacy exact`() {
        UiTuning.update(12, 25, "exotic")
        UiTuning.updateCardSpecJson("""{"preset":"exotic","titleLines":1}""")
        val defaults = UiConfigResolver.resolve(UiProfileDocument())
        assertThat(UiTuning.isDefaultConfig(defaults)).isTrue()
        assertThat(UiTuning.cardSpecFor(defaults))
            .isEqualTo(UiTuning.cardSpecFor("exotic"))
        assertThat(UiTuning.cardSpecFor(defaults).titleLines).isEqualTo(1)
    }

    @Test
    fun `spec depuis config migree cache par style et json`() {
        val doc = UiConfigResolver.migrateLegacy(
            mapOf(
                "card_style" to "modern",
                "card_spec_json" to """{"preset":"modern","titleLines":3}""",
            ),
        )
        val config = UiConfigResolver.resolve(doc)
        assertThat(UiTuning.isDefaultConfig(config)).isFalse()
        val first = UiTuning.cardSpecFor(config)
        val second = UiTuning.cardSpecFor(config)
        assertThat(second).isSameInstanceAs(first)
        assertThat(first.preset).isEqualTo("modern")
        assertThat(first.titleLines).isEqualTo(3)
    }

    @Test
    fun `nouvelles variantes carte ont un spec distinct`() {
        for (style in listOf(
            "landscape_rich", "dense_library", "m3_expressive", "glass", "poster_meta",
        )) {
            val config = UiConfigResolver.resolve(
                UiProfileDocument(choices = mapOf("card" to style)),
            )
            val spec = UiTuning.cardSpecFor(config)
            assertThat(spec.preset).isEqualTo(style)
            assertThat(spec.width).isGreaterThan(0f)
            assertThat(spec.posterHeight).isGreaterThan(0f)
        }
        val landscape = UiTuning.cardSpecFor(
            UiConfigResolver.resolve(
                UiProfileDocument(choices = mapOf("card" to "landscape_rich")),
            ),
        )
        assertThat(landscape.posterAspect).isGreaterThan(1f)
        // Styles historiques inchanges.
        assertThat(UiTuning.cardSpecFor("portrait"))
            .isEqualTo(CardStyleSpec.forPreset("portrait"))
    }

    @Test
    fun `applyResolvedConfig pousse choix et parametres presents`() {
        val doc = UiProfileDocument(
            choices = mapOf(
                "surface" to "amoled", "card" to "glass",
                "carousel" to "top10", "history" to "frosted",
                "motion" to "disabled",
            ),
            params = mapOf(
                "surface" to mapOf(
                    "glass_overlay" to "20", "liquid_glass" to "55",
                    "border_strength" to "30",
                ),
                "card" to mapOf("card_gap" to "8", "poster_shape" to "square"),
            ),
            preserved = mapOf("card_spec_json" to """{"preset":"glass"}"""),
        )
        UiTuning.applyResolvedConfig(UiConfigResolver.resolve(doc))
        assertThat(UiTuning.interfaceStyle.value).isEqualTo("amoled")
        assertThat(UiTuning.cardStyle.value).isEqualTo("glass")
        assertThat(UiTuning.carouselStyle.value).isEqualTo("top10")
        assertThat(UiTuning.historyCardStyle.value).isEqualTo("frosted")
        assertThat(UiTuning.animations.value).isFalse()
        assertThat(UiTuning.glassOverlay.value).isEqualTo(20)
        assertThat(UiTuning.liquid.value).isEqualTo(55)
        assertThat(UiTuning.borders.value).isEqualTo(30)
        assertThat(UiTuning.cardGap.value).isEqualTo(8)
        assertThat(UiTuning.posterShape.value).isEqualTo("square")
        assertThat(UiTuning.cardSpecJson.value).isEqualTo("""{"preset":"glass"}""")
        assertThat(UiTuning.paramsFor(UiConfigResolver.resolve(doc), "card"))
            .containsEntry("card_gap", "8")
    }

    @Test
    fun `updateInterfaceStyle accepte nouvelles surfaces refuse inconnu`() {
        UiTuning.updateInterfaceStyle("compact")
        assertThat(UiTuning.interfaceStyle.value).isEqualTo("compact")
        UiTuning.updateInterfaceStyle("n-importe-quoi")
        assertThat(UiTuning.interfaceStyle.value).isEqualTo("endless_sea")
    }
}
