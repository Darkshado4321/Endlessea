package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeHeroStylesTest {
    @Test
    fun `only dedicated variants use the large hero layout`() {
        assertThat(isLargeHeroStyle("classic")).isFalse()
        assertThat(isLargeHeroStyle("portrait")).isFalse()
        assertThat(isLargeHeroStyle("affiches")).isFalse()
        assertThat(isLargeHeroStyle("cloudstream")).isTrue()
        assertThat(isLargeHeroStyle("nuvio")).isTrue()
        assertThat(isLargeHeroStyle("zangetsu")).isTrue()
        assertThat(isLargeHeroStyle("showcase")).isTrue()
        assertThat(isLargeHeroStyle("showcase_clean")).isTrue()
    }

    @Test
    fun `original shape and clean variants never overlay action buttons`() {
        assertThat(heroPresentation("classic").showActions).isFalse()
        assertThat(heroPresentation("zangetsu").showActions).isFalse()
        assertThat(heroPresentation("showcase_clean").showActions).isFalse()
    }

    @Test
    fun `bright glass is a bottom treatment only on its dedicated variant`() {
        assertThat(heroPresentation("glass").bottomGlass).isTrue()
        assertThat(heroPresentation("showcase").bottomGlass).isFalse()
        assertThat(heroPresentation("classic").bottomGlass).isFalse()
    }

    @Test
    fun `unknown persisted value falls back to the original compact shape`() {
        val fallback = heroPresentation("unknown")
        assertThat(fallback.large).isFalse()
        assertThat(fallback.showActions).isFalse()
    }
}
