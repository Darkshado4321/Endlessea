package dev.endlesssea.app.ui.theme

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.theme.CoverColorChoice.Swatch
import org.junit.Test

/**
 * Tranche 14-J : palette dynamique par affiche — extraction bornée,
 * spécification pure, contraste WCAG, replis, AMOLED, intensité, cache.
 */
class PosterPaletteTest {

    private val vividRed = 0xFFD62828.toInt()
    private val vividBlue = 0xFF1E6BD6.toInt()
    private val darkGrey = 0xFF1A1A1C.toInt()

    @Test
    fun `sampling is bounded whatever the image size`() {
        val width = 800
        val height = 1200
        val pixels = IntArray(width * height) { vividRed }
        val swatches = PosterPalette.sampleAndQuantize(pixels, width, height)
        assertThat(swatches).isNotEmpty()
        assertThat(swatches.size).isAtMost(PosterPalette.MAX_COLORS)
        // Au plus MAX_SAMPLES pixels lus : la population totale le prouve.
        assertThat(swatches.sumOf { it.population })
            .isAtMost(PosterPalette.MAX_SAMPLES)
        assertThat(swatches.first().argb).isEqualTo(vividRed)
    }

    @Test
    fun `transparent pixels are ignored and empty input yields nothing`() {
        val transparent = IntArray(100) { 0x001E6BD6 }
        assertThat(PosterPalette.sampleAndQuantize(transparent, 10, 10)).isEmpty()
        assertThat(PosterPalette.sampleAndQuantize(IntArray(0), 0, 0)).isEmpty()
        assertThat(PosterPalette.sampleAndQuantize(intArrayOf(vividRed), 0, 1)).isEmpty()
    }

    @Test
    fun `quantize keeps distinct colours sorted by population`() {
        val pixels = IntArray(1000) { if (it < 750) vividBlue else vividRed }
        val swatches = PosterPalette.sampleAndQuantize(pixels, 40, 25)
        assertThat(swatches.size).isEqualTo(2)
        assertThat(swatches[0].argb).isEqualTo(vividBlue)
        assertThat(swatches[0].population).isGreaterThan(swatches[1].population)
    }

    @Test
    fun `grey poster falls back to user theme`() {
        val spec = PosterPalette.fromSwatches(
            listOf(Swatch(darkGrey, 90_000), Swatch(0xFF8A8A8A.toInt(), 10_000)),
            PosterBaseColors.DARK, dark = true,
        )
        assertThat(spec).isNull()
        assertThat(
            PosterPalette.fromSeed(darkGrey, PosterBaseColors.DARK, dark = true),
        ).isNull()
    }

    @Test
    fun `disabled or zero intensity yields no palette`() {
        val swatches = listOf(Swatch(vividRed, 5_000))
        assertThat(
            PosterPalette.fromSwatches(
                swatches, PosterBaseColors.DARK, dark = true, enabled = false,
            ),
        ).isNull()
        assertThat(
            PosterPalette.fromSwatches(
                swatches, PosterBaseColors.DARK, dark = true, intensity = 0f,
            ),
        ).isNull()
        assertThat(
            PosterPalette.fromSwatches(
                swatches, PosterBaseColors.DARK, dark = true, intensity = Float.NaN,
            ),
        ).isNull()
    }

    @Test
    fun `dark palette accent and chips meet WCAG AA`() {
        val spec = PosterPalette.fromSwatches(
            listOf(Swatch(darkGrey, 90_000), Swatch(vividRed, 4_000)),
            PosterBaseColors.DARK, dark = true, intensity = 1f,
        )!!
        assertThat(spec.seed).isEqualTo(vividRed)
        assertThat(contrastRatio(spec.accent, spec.backgroundTint)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.accent, spec.surfaceTint)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.onAccent, spec.accent)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.chipSelectedFg, spec.chipSelectedBg)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.chipIdleFg, spec.chipIdleBg)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.onAccentContainer, spec.accentContainer))
            .isAtLeast(4.5)
        assertThat(spec.glassAlpha).isAtLeast(PosterPalette.GLASS_ALPHA_FLOOR)
        assertThat(spec.seekPlayed).isEqualTo(spec.accent)
    }

    @Test
    fun `light palette accent meets WCAG AA on light surfaces`() {
        val spec = PosterPalette.fromSeed(
            vividBlue, PosterBaseColors.LIGHT, dark = false, intensity = 1f,
        )!!
        assertThat(contrastRatio(spec.accent, spec.backgroundTint)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.onAccent, spec.accent)).isAtLeast(4.5)
        assertThat(contrastRatio(spec.chipIdleFg, spec.chipIdleBg)).isAtLeast(4.5)
    }

    @Test
    fun `amoled keeps pure black background and surface`() {
        val spec = PosterPalette.fromSeed(
            vividRed, PosterBaseColors.DARK, dark = true, amoled = true, intensity = 1f,
        )!!
        assertThat(spec.backgroundTint).isEqualTo(0xFF000000.toInt())
        assertThat(spec.surfaceTint).isEqualTo(0xFF000000.toInt())
        assertThat(spec.barTint).isEqualTo(0xFF000000.toInt())
        // L'accent reste teinté et lisible sur noir.
        assertThat(contrastRatio(spec.accent, spec.backgroundTint)).isAtLeast(4.5)
    }

    @Test
    fun `intensity moves surfaces from user theme toward poster`() {
        val low = PosterPalette.fromSeed(
            vividRed, PosterBaseColors.DARK, dark = true, intensity = 0.15f,
        )!!
        val high = PosterPalette.fromSeed(
            vividRed, PosterBaseColors.DARK, dark = true, intensity = 1f,
        )!!
        fun distance(a: Int, b: Int): Int =
            (16 downTo 0 step 8).sumOf { shift ->
                kotlin.math.abs(((a shr shift) and 0xFF) - ((b shr shift) and 0xFF))
            }
        assertThat(distance(low.backgroundTint, PosterBaseColors.DARK.background))
            .isLessThan(distance(high.backgroundTint, PosterBaseColors.DARK.background))
        assertThat(low.intensity).isWithin(0.001f).of(0.15f)
        assertThat(PosterPalette.sanitizeIntensity(2f)).isEqualTo(1f)
        assertThat(PosterPalette.sanitizeIntensity(-1f)).isEqualTo(0f)
    }

    @Test
    fun `secondary accent comes from a distinct poster hue`() {
        val spec = PosterPalette.fromSwatches(
            listOf(Swatch(vividRed, 5_000), Swatch(vividBlue, 4_000)),
            PosterBaseColors.DARK, dark = true, intensity = 1f,
        )!!
        val seedHue = CoverColorChoice.toHsl(spec.seed).first
        val secondaryHue = CoverColorChoice.toHsl(spec.secondaryAccent).first
        assertThat(PosterPalette.hueDistance(seedHue, secondaryHue)).isAtLeast(35f)
    }

    @Test
    fun `cache is bounded and evicts least recently used`() {
        val cache = PosterPaletteCache(maxEntries = 2)
        val swatches = listOf(Swatch(vividRed, 10))
        cache.put("a", swatches)
        cache.put("b", swatches)
        assertThat(cache.get("a")).isEqualTo(swatches) // a devient récent
        cache.put("c", swatches)
        assertThat(cache.size()).isEqualTo(2)
        assertThat(cache.get("b")).isNull()
        assertThat(cache.get("a")).isEqualTo(swatches)
        cache.put("", swatches)
        assertThat(cache.size()).isEqualTo(2)
    }

    @Test
    fun `best foreground guarantees AA for every hue saturation lightness`() {
        // §tranche15-C : balayage complet, noir pur ou blanc.
        for (hue in 0 until 360 step 5) {
            for (sat in listOf(0f, 0.35f, 0.7f, 1f)) {
                for (light in listOf(0.1f, 0.3f, 0.5f, 0.7f, 0.9f)) {
                    val bg = PosterPalette.hslToArgb(hue.toFloat(), sat, light)
                    val fg = PosterPalette.bestForegroundOn(bg)
                    assertThat(fg).isAnyOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt())
                    assertThat(contrastRatio(fg, bg)).isAtLeast(4.5)
                }
            }
        }
    }

    @Test
    fun `palette pairs meet AA across hues themes and intensities`() {
        for (hue in 0 until 360 step 15) {
            val seed = PosterPalette.hslToArgb(hue.toFloat(), 0.8f, 0.5f)
            for (dark in listOf(true, false)) {
                for (amoled in listOf(false, true)) {
                    if (amoled && !dark) continue
                    for (intensity in listOf(0.2f, 0.6f, 1f)) {
                        val spec = PosterPalette.fromSeed(
                            seed,
                            if (dark) PosterBaseColors.DARK else PosterBaseColors.LIGHT,
                            dark = dark,
                            amoled = amoled,
                            intensity = intensity,
                        ) ?: continue
                        assertThat(contrastRatio(spec.accent, spec.backgroundTint))
                            .isAtLeast(4.5)
                        assertThat(contrastRatio(spec.accent, spec.surfaceTint))
                            .isAtLeast(4.5)
                        assertThat(contrastRatio(spec.onAccent, spec.accent))
                            .isAtLeast(4.5)
                        assertThat(
                            contrastRatio(spec.onAccentContainer, spec.accentContainer),
                        ).isAtLeast(4.5)
                        assertThat(contrastRatio(spec.chipSelectedFg, spec.chipSelectedBg))
                            .isAtLeast(4.5)
                        assertThat(contrastRatio(spec.chipIdleFg, spec.chipIdleBg))
                            .isAtLeast(4.5)
                        assertThat(contrastRatio(spec.secondaryAccent, spec.backgroundTint))
                            .isAtLeast(4.5)
                    }
                }
            }
        }
    }

    @Test
    fun `blend and hsl round trip are sane`() {
        assertThat(PosterPalette.blend(vividRed, vividBlue, 0f)).isEqualTo(vividRed)
        assertThat(PosterPalette.blend(vividRed, vividBlue, 1f)).isEqualTo(vividBlue)
        assertThat(PosterPalette.blend(vividRed, vividBlue, Float.NaN)).isEqualTo(vividRed)
        val red = PosterPalette.hslToArgb(0f, 1f, 0.5f)
        assertThat(red).isEqualTo(0xFFFF0000.toInt())
        assertThat(PosterPalette.hueDistance(350f, 10f)).isWithin(0.01f).of(20f)
    }
}
