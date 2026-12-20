package dev.endlesssea.app.ui.theme

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.theme.CoverColorChoice.Swatch
import org.junit.Test

/**
 * §3 : le choix de la couleur retenue dans une affiche.
 */
class CoverColorChoiceTest {

    private val DARK_GREY = 0xFF1A1A1C.toInt()
    private val VIVID_BLUE = 0xFF1E6BD6.toInt()
    private val VIVID_RED = 0xFFD62828.toInt()
    private val NEAR_BLACK = 0xFF050505.toInt()
    private val NEAR_WHITE = 0xFFFAFAFA.toInt()

    @Test
    fun `a dominant grey does not win over a vivid colour`() {
        // Le defaut evite : les affiches sont surtout faites de fonds
        // neutres, le plus repandu est presque toujours un gris sombre.
        val picked = CoverColorChoice.pick(
            listOf(
                Swatch(DARK_GREY, population = 90_000),
                Swatch(VIVID_BLUE, population = 4_000),
            ),
        )
        assertThat(picked).isEqualTo(VIVID_BLUE)
    }

    @Test
    fun `among two vivid colours the more present one wins`() {
        val picked = CoverColorChoice.pick(
            listOf(
                Swatch(VIVID_BLUE, population = 1_000),
                Swatch(VIVID_RED, population = 50_000),
            ),
        )
        assertThat(picked).isEqualTo(VIVID_RED)
    }

    @Test
    fun `an all grey poster yields no colour`() {
        // Rendre null est un resultat valable : on garde le theme de
        // l'utilisateur plutot que d'imposer un gris sale.
        val picked = CoverColorChoice.pick(
            listOf(
                Swatch(DARK_GREY, population = 80_000),
                Swatch(0xFF8A8A8A.toInt(), population = 20_000),
            ),
        )
        assertThat(picked).isNull()
    }

    @Test
    fun `near black and near white are rejected`() {
        assertThat(CoverColorChoice.pick(listOf(Swatch(NEAR_BLACK, 10_000)))).isNull()
        assertThat(CoverColorChoice.pick(listOf(Swatch(NEAR_WHITE, 10_000)))).isNull()
    }

    @Test
    fun `an empty or zero population list yields no colour`() {
        assertThat(CoverColorChoice.pick(emptyList())).isNull()
        assertThat(CoverColorChoice.pick(listOf(Swatch(VIVID_BLUE, 0)))).isNull()
    }

    @Test
    fun `a single usable swatch is retained`() {
        assertThat(CoverColorChoice.pick(listOf(Swatch(VIVID_RED, 7)))).isEqualTo(VIVID_RED)
    }

    @Test
    fun `hsl conversion handles the grey axis`() {
        val (_, sBlack, lBlack) = CoverColorChoice.toHsl(0xFF000000.toInt())
        assertThat(sBlack).isEqualTo(0f)
        assertThat(lBlack).isEqualTo(0f)
        val (_, sWhite, lWhite) = CoverColorChoice.toHsl(0xFFFFFFFF.toInt())
        assertThat(sWhite).isEqualTo(0f)
        assertThat(lWhite).isEqualTo(1f)
    }

    @Test
    fun `hsl conversion gives the expected hues`() {
        val (hRed, sRed, _) = CoverColorChoice.toHsl(0xFFFF0000.toInt())
        assertThat(hRed).isWithin(0.5f).of(0f)
        assertThat(sRed).isWithin(0.01f).of(1f)
        val (hGreen, _, _) = CoverColorChoice.toHsl(0xFF00FF00.toInt())
        assertThat(hGreen).isWithin(0.5f).of(120f)
        val (hBlue, _, _) = CoverColorChoice.toHsl(0xFF0000FF.toInt())
        assertThat(hBlue).isWithin(0.5f).of(240f)
    }

    @Test
    fun `hue stays positive for colours between magenta and red`() {
        // Le calcul passe par un modulo qui peut rendre une valeur negative.
        val (h, _, _) = CoverColorChoice.toHsl(0xFFFF0080.toInt())
        assertThat(h).isAtLeast(0f)
        assertThat(h).isAtMost(360f)
    }

    @Test
    fun `a transparent swatch is made opaque`() {
        // Sans cela l'accent serait delave de facon imprevisible.
        assertThat(CoverColorChoice.opaque(0x401E6BD6)).isEqualTo(VIVID_BLUE)
        assertThat(CoverColorChoice.opaque(VIVID_BLUE)).isEqualTo(VIVID_BLUE)
    }

    @Test
    fun `an unusable swatch scores zero whatever its presence`() {
        assertThat(CoverColorChoice.score(Swatch(DARK_GREY, 100_000), 100_000f)).isEqualTo(0f)
        assertThat(CoverColorChoice.score(Swatch(VIVID_BLUE, 1), 100_000f)).isGreaterThan(0f)
    }
}
