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
}
