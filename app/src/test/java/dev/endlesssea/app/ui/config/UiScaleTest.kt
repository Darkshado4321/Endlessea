package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UiScaleTest {
    @Test fun `defaut et invalide valent 100`() {
        assertThat(UiScale.normalizePercent(null)).isEqualTo(100)
        assertThat(UiScale.normalizePercent("abc")).isEqualTo(100)
        assertThat(UiScale.normalizePercent("")).isEqualTo(100)
    }

    @Test fun `borne 85 a 115`() {
        assertThat(UiScale.normalizePercent("50")).isEqualTo(85)
        assertThat(UiScale.normalizePercent("200")).isEqualTo(115)
        assertThat(UiScale.normalizePercent(90)).isEqualTo(90)
        assertThat(UiScale.factor(115)).isWithin(0.001f).of(1.15f)
        assertThat(UiScale.factor(100)).isWithin(0.001f).of(1f)
    }
}
