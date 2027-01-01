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

    @Test
    fun `large heroes adapt to short phones and wide screens`() {
        assertThat(resolvedHeroHeight("classic", 360, 640).value).isEqualTo(310f)
        assertThat(resolvedHeroHeight("nuvio", 360, 640).value).isWithin(0.01f).of(460.8f)
        assertThat(resolvedHeroHeight("nuvio", 800, 700).value).isWithin(0.01f).of(462f)
        assertThat(resolvedHeroHeight("nuvio", 360, 1200).value).isEqualTo(560f)
    }

    @Test
    fun `indicator window follows long carousels without visual overflow`() {
        assertThat(heroIndicatorWindow(4, 0).toList()).containsExactly(0, 1, 2, 3).inOrder()
        assertThat(heroIndicatorWindow(12, 0).toList()).containsExactly(0, 1, 2, 3, 4, 5, 6).inOrder()
        assertThat(heroIndicatorWindow(12, 6).toList()).containsExactly(3, 4, 5, 6, 7, 8, 9).inOrder()
        assertThat(heroIndicatorWindow(12, 11).toList()).containsExactly(5, 6, 7, 8, 9, 10, 11).inOrder()
    }
}
