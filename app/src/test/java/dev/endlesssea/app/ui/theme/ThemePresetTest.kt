package dev.endlesssea.app.ui.theme

import dev.endlesssea.app.di.PlayerControlTheme
import dev.endlesssea.app.ui.components.UiTuning
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePresetTest {

    @After
    fun resetTuning() {
        UiTuning.updateInterfaceStyle("endless_sea")
    }

    @Test
    fun `uiTuning normalizes interfaceStyle to valid presets`() {
        UiTuning.updateInterfaceStyle("epure_m3")
        assertEquals("epure_m3", UiTuning.interfaceStyle.value)

        UiTuning.updateInterfaceStyle("minimal")
        assertEquals("minimal", UiTuning.interfaceStyle.value)

        UiTuning.updateInterfaceStyle("unknown_theme")
        assertEquals("endless_sea", UiTuning.interfaceStyle.value)
    }

    @Test
    fun `playerControlTheme includes pure unobstructed preset and falls back to glass`() {
        assertEquals(PlayerControlTheme.PURE, PlayerControlTheme.of("pure"))
        assertEquals(PlayerControlTheme.CLASSIC, PlayerControlTheme.of("classic"))
        assertEquals(PlayerControlTheme.GLOSSY, PlayerControlTheme.of("glossy"))
        assertEquals(PlayerControlTheme.GLASS, PlayerControlTheme.of("invalid"))
    }
}
