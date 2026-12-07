package dev.endlesssea.app.ui.theme

import dev.endlesssea.app.di.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ThemeConfigTest {

    @Test
    fun parseHexColorAccepts6And8DigitFormatsAndRejectsInvalid() {
        assertEquals(0xFFFF5500L, ThemeConfig.parseHexColorOrNull("#ff5500"))
        assertEquals(0xFF12AB34L, ThemeConfig.parseHexColorOrNull("0x8012AB34"))
        assertEquals(0xFF4FC3F7L, ThemeConfig.parseHexColorOrNull("4FC3F7"))
        assertNull(ThemeConfig.parseHexColorOrNull("#12345"))
        assertNull(ThemeConfig.parseHexColorOrNull("zzzzzz"))
        assertEquals("#4FC3F7", ThemeConfig.formatHexColor(0xFF4FC3F7L))
    }

    @Test
    fun effectiveAccentUsesCustomColorWhenSelected() {
        val custom = ThemeConfig(
            accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
            customAccentArgb = 0x80E91E63L,
        )
        assertTrue(custom.isCustomAccent)
        assertEquals(0xFFE91E63L, custom.effectiveAccentArgb())

        val preset = ThemeConfig(accentKey = "emeraude", customAccentArgb = 0xFFE91E63L)
        assertFalse(preset.isCustomAccent)
        assertEquals(AppPrefs.ACCENTS.getValue("emeraude"), preset.effectiveAccentArgb())
    }

    @Test
    fun monochromeStyleDesaturatesAccentPalette() {
        val monoScheme = resolveEndlessSeaColorScheme(
            ThemeConfig(
                themeMode = AppPrefs.THEME_DARK,
                accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
                customAccentArgb = 0xFFFF3366L,
                paletteStyle = PaletteStyle.MONOCHROME,
            ),
        )
        val spreadPrimary = maxOf(monoScheme.primary.red, monoScheme.primary.green, monoScheme.primary.blue) -
            minOf(monoScheme.primary.red, monoScheme.primary.green, monoScheme.primary.blue)
        assertTrue("Expected low chroma in monochrome mode, got spread=$spreadPrimary", spreadPrimary < 0.25f)
    }

    @Test
    fun expressiveStyleProducesDistinctSecondaryAndTertiaryHues() {
        val base = ThemeConfig(
            themeMode = AppPrefs.THEME_DARK,
            accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
            customAccentArgb = 0xFF4FC3F7L,
            paletteStyle = PaletteStyle.EXPRESSIVE,
        )
        val expressive = resolveEndlessSeaColorScheme(base)
        val tonal = resolveEndlessSeaColorScheme(base.copy(paletteStyle = PaletteStyle.TONAL_SPOT))
        assertNotEquals(tonal.tertiary, expressive.tertiary)
        assertNotEquals(expressive.primary, expressive.tertiary)
    }

    @Test
    fun highContrastEnforcesStricterMinimumContrastRatios() {
        val high = resolveEndlessSeaColorScheme(
            ThemeConfig(
                themeMode = AppPrefs.THEME_DARK,
                accentKey = ThemeConfig.CUSTOM_ACCENT_KEY,
                customAccentArgb = 0xFF285580L,
                contrastLevel = ThemeContrastLevel.HIGH,
            ),
        )
        assertTrue(contrastRatio(high.primary, high.surface) >= ThemeContrastLevel.HIGH.primaryMinRatio - 0.1)
        assertTrue(contrastRatio(high.onSurface, high.surface) >= ThemeContrastLevel.HIGH.textMinRatio - 0.1)
        assertTrue(contrastRatio(high.onBackground, high.background) >= ThemeContrastLevel.HIGH.textMinRatio - 0.1)
    }

    @Test
    fun amoledModeForcesPureBlackBackgroundRegardlessOfPalette() {
        val amoled = resolveEndlessSeaColorScheme(
            ThemeConfig(
                themeMode = AppPrefs.THEME_AMOLED,
                paletteId = "abysse",
                uiBrightness = 30,
            ),
        )
        assertEquals(0f, max(amoled.background.red, max(amoled.background.green, amoled.background.blue)), 0.001f)
        assertEquals(0f, min(amoled.surface.red, min(amoled.surface.green, amoled.surface.blue)), 0.001f)
    }
}
