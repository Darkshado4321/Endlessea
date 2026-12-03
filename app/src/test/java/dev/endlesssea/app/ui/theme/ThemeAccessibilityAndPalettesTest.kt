package dev.endlesssea.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.endlesssea.app.di.AppPrefs
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAccessibilityAndPalettesTest {

    @Test
    fun allPalettesMaintainWcagContrastOnDarkLightAndAmoled() {
        val baseDark = darkColorScheme()
        val baseLight = lightColorScheme()

        AppPalettes.all.forEach { palette ->
            val accent = Color(palette.swatch)
            listOf(
                "dark" to baseDark.withPalette(palette, dark = true, amoled = false),
                "amoled" to baseDark.withPalette(palette, dark = true, amoled = true),
                "light" to baseLight.withPalette(palette, dark = false, amoled = false),
            ).forEach { (mode, scheme) ->
                assertTrue(
                    "${palette.id}/$mode onBackground contrast < 7.0",
                    contrastRatio(scheme.onBackground, scheme.background) >= 7.0,
                )
                assertTrue(
                    "${palette.id}/$mode onSurface contrast < 7.0",
                    contrastRatio(scheme.onSurface, scheme.surface) >= 7.0,
                )
                assertTrue(
                    "${palette.id}/$mode onSurfaceVariant contrast < 4.5",
                    contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5,
                )
                val safeAccent = readableAccent(
                    accent,
                    listOf(scheme.background, scheme.surface, scheme.surfaceContainer, scheme.surfaceVariant),
                    minRatio = 4.5,
                )
                assertTrue(
                    "${palette.id}/$mode readableAccent vs surface < 4.5",
                    contrastRatio(safeAccent, scheme.surface) >= 4.5,
                )
                assertTrue(
                    "${palette.id}/$mode readableAccent vs surfaceVariant < 4.5",
                    contrastRatio(safeAccent, scheme.surfaceVariant) >= 4.5,
                )
                val onAccent = contrastForeground(safeAccent, scheme.surface)
                assertTrue(
                    "${palette.id}/$mode onAccent contrast < 4.5",
                    contrastRatio(onAccent, safeAccent) >= 4.5,
                )
            }
        }
    }

    @Test
    fun blueAbyssePaletteNeverLeavesDarkTextOnBlueSurfaces() {
        val abysse = AppPalettes.byId("abysse")
        val darkBlue = darkColorScheme().withPalette(abysse, dark = true, amoled = false)
        val lightBlue = lightColorScheme().withPalette(abysse, dark = false, amoled = false)

        val fixedDarkBlack = ensureContrast(Color.Black, darkBlue.surface, 4.5)
        assertTrue(contrastRatio(fixedDarkBlack, darkBlue.surface) >= 4.5)
        val fixedLightWhite = ensureContrast(Color.White, lightBlue.surface, 4.5)
        assertTrue(contrastRatio(fixedLightWhite, lightBlue.surface) >= 4.5)
    }

    @Test
    fun allGlassVariantsProduceReadableForegrounds() {
        AppPrefs.GLASS_VARIANTS.forEach { (id, tintArgb) ->
            val bg = Color(tintArgb)
            val fg = contrastForeground(bg)
            assertTrue(
                "Glass variant $id foreground contrast < 4.5",
                contrastRatio(fg.toArgb(), bg.toArgb()) >= 4.5,
            )
        }
    }
}
