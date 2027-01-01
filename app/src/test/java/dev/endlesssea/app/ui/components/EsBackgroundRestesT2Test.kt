package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.config.UiConfigResolver
import dev.endlesssea.app.ui.config.UiProfileDocument
import org.junit.After
import org.junit.Test

/** §restes-t2 : fond par section, recadrage, accent profil, overlay UiTuning. */
class EsBackgroundRestesT2Test {

    @After
    fun restore() {
        UiTuning.update(12, 25, "portrait", tintArgb = null, liquid = 40)
        UiTuning.updateInterfaceStyle("endless_sea")
        UiTuning.updateAnimations(true)
        UiTuning.updateStyles(1f, 1f, 1f, 1f, true, "classic", "bootiful")
    }

    @Test
    fun `section variant inherit unknown and image refused`() {
        val params = mapOf(
            "section_home" to "aurora",
            "section_library" to "inherit",
            "section_explore" to "image",
            "section_search" to "licorne",
        )
        assertThat(EsBackgroundLogic.sectionVariant(params, "home"))
            .isEqualTo("aurora")
        assertThat(EsBackgroundLogic.sectionVariant(params, "library")).isNull()
        assertThat(EsBackgroundLogic.sectionVariant(params, "explore")).isNull()
        assertThat(EsBackgroundLogic.sectionVariant(params, "search")).isNull()
        assertThat(EsBackgroundLogic.sectionVariant(params, "inconnue")).isNull()
        assertThat(EsBackgroundLogic.sectionVariant(params, null)).isNull()
        assertThat(EsBackgroundLogic.sectionParamKey("home"))
            .isEqualTo("section_home")
    }

    @Test
    fun `position encode round trips through positionBias`() {
        val encoded = EsBackgroundLogic.encodePosition(-0.5f, 2f)
        val (x, y) = EsBackgroundLogic.positionBias(mapOf("position" to encoded))
        assertThat(x).isWithin(0.001f).of(-0.5f)
        assertThat(y).isWithin(0.001f).of(1f)
        assertThat(EsBackgroundLogic.saturationPercent(emptyMap())).isEqualTo(100)
        assertThat(
            EsBackgroundLogic.saturationPercent(mapOf("saturation" to "0.5")),
        ).isEqualTo(50)
    }

    @Test
    fun `profile accent wins over theme and forces opaque`() {
        assertThat(
            EsBackgroundLogic.profileAccent(0x00112233L, 0xFF445566L),
        ).isEqualTo(0xFF112233L)
        assertThat(EsBackgroundLogic.profileAccent(null, 0xFF445566L))
            .isEqualTo(0xFF445566L)
        assertThat(EsBackgroundLogic.profileAccent(0L, 0L)).isNull()
        assertThat(EsBackgroundLogic.profileAccent(null, null)).isNull()
    }

    @Test
    fun `overlay pushes choices but never relights animations`() {
        UiTuning.updateAnimations(false)
        val doc = UiProfileDocument(
            choices = mapOf(
                "surface" to "amoled", "card" to "glass",
                "carousel" to "top10", "history" to "frosted",
                "motion" to "enabled",
            ),
        )
        UiTuning.applyResolvedConfigOverlay(UiConfigResolver.resolve(doc))
        assertThat(UiTuning.cardStyle.value).isEqualTo("glass")
        assertThat(UiTuning.carouselStyle.value).isEqualTo("top10")
        assertThat(UiTuning.historyCardStyle.value).isEqualTo("frosted")
        assertThat(UiTuning.interfaceStyle.value).isEqualTo("amoled")
        // Motion non désactivée dans la config : le legacy éteint reste éteint.
        assertThat(UiTuning.animations.value).isFalse()

        val disabled = UiProfileDocument(
            choices = mapOf("card" to "portrait", "motion" to "disabled"),
        )
        UiTuning.updateAnimations(true)
        UiTuning.applyResolvedConfigOverlay(UiConfigResolver.resolve(disabled))
        assertThat(UiTuning.cardStyle.value).isEqualTo("portrait")
        assertThat(UiTuning.animations.value).isFalse()
    }

    @Test
    fun `overlay default config leaves legacy exact`() {
        UiTuning.update(12, 25, "exotic")
        UiTuning.applyResolvedConfigOverlay(
            UiConfigResolver.resolve(UiProfileDocument()),
        )
        assertThat(UiTuning.cardStyle.value).isEqualTo("exotic")
    }
}
