package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §personnalisation : carte paramétrique (modèle Dartotsu).
 *
 * L'enjeu principal de ces tests est la **non-régression** : les
 * préréglages doivent reproduire au nombre près les valeurs qui étaient
 * codées en dur dans MediaCard et CardMetrics.
 */
class CardStyleSpecTest {

    @Test
    fun `presets reproduce the previous hard-coded widths`() {
        // Memes valeurs que CardMetrics.baseWidth, qui reste la reference.
        for (preset in listOf("portrait", "exotic", "minimal_exotic", "modern", "cover", "list")) {
            assertThat(CardStyleSpec.forPreset(preset).width)
                .isEqualTo(CardMetrics.baseWidth(preset))
        }
    }

    @Test
    fun `presets reproduce the previous poster and caption heights`() {
        // Valeurs relevees dans MediaCard avant le passage au parametrique.
        val portrait = CardStyleSpec.forPreset("portrait")
        assertThat(portrait.posterHeight).isEqualTo(162f)
        assertThat(portrait.captionHeight).isEqualTo(64f)

        val exotic = CardStyleSpec.forPreset("exotic")
        assertThat(exotic.posterHeight).isEqualTo(125f * 1.5f)
        assertThat(exotic.captionHeight).isEqualTo(68f)

        val minimal = CardStyleSpec.forPreset("minimal_exotic")
        assertThat(minimal.posterHeight).isEqualTo(120f * 1.5f)
        assertThat(minimal.captionHeight).isEqualTo(38f)

        // Les styles a titre en surimpression n'ont pas de bandeau.
        assertThat(CardStyleSpec.forPreset("modern").captionHeight).isEqualTo(0f)
        assertThat(CardStyleSpec.forPreset("cover").captionHeight).isEqualTo(0f)
    }

    @Test
    fun `an unknown preset falls back to portrait`() {
        assertThat(CardStyleSpec.forPreset("licorne")).isEqualTo(CardStyleSpec.forPreset("portrait"))
        assertThat(CardStyleSpec.forPreset("")).isEqualTo(CardStyleSpec.forPreset("portrait"))
    }

    @Test
    fun `the cover preset hides everything but the poster`() {
        val cover = CardStyleSpec.forPreset("cover")
        assertThat(cover.showScore).isFalse()
        assertThat(cover.showSubtitle).isFalse()
        assertThat(cover.showBadge).isFalse()
        assertThat(cover.progress).isEqualTo(CardStyleSpec.Progress.NONE)
    }

    @Test
    fun `a partial setting keeps the rest of its preset`() {
        // Le piege : repartir des defauts de la classe donnerait un portrait
        // deguise en « cover ». On doit repartir du prereglage.
        val spec = CardStyleSpec.fromJson("""{"preset":"cover"}""")
        assertThat(spec).isEqualTo(CardStyleSpec.forPreset("cover"))
        assertThat(spec.showScore).isFalse()
    }

    @Test
    fun `an override only changes the field concerned`() {
        val spec = CardStyleSpec.fromJson("""{"preset":"portrait","titleLines":1,"showScore":false}""")
        assertThat(spec.titleLines).isEqualTo(1)
        assertThat(spec.showScore).isFalse()
        // Le reste du prereglage est intact.
        assertThat(spec.width).isEqualTo(140f)
        assertThat(spec.posterHeight).isEqualTo(162f)
    }

    @Test
    fun `out of range values are clamped rather than refused`() {
        val spec = CardStyleSpec.fromJson(
            """{"preset":"portrait","width":9000,"posterHeight":-5,"titleLines":42,"roundness":-3}""",
        )
        assertThat(spec.width).isEqualTo(CardStyleSpec.MAX_WIDTH)
        assertThat(spec.posterHeight).isEqualTo(CardStyleSpec.MIN_POSTER)
        assertThat(spec.titleLines).isEqualTo(3)
        assertThat(spec.roundness).isEqualTo(0f)
        // Une carte ne peut jamais avoir une hauteur nulle.
        assertThat(spec.totalHeight).isGreaterThan(0f)
    }

    @Test
    fun `rubbish input gives the default card rather than crashing`() {
        for (bad in listOf(null, "", "   ", "pas du json", "[1,2]")) {
            assertThat(CardStyleSpec.fromJson(bad)).isEqualTo(CardStyleSpec.forPreset("portrait"))
        }
    }

    @Test
    fun `unknown enum values fall back without losing the rest`() {
        val spec = CardStyleSpec.fromJson("""{"preset":"portrait","progress":"licorne","scoreCorner":"","titleLines":1}""")
        assertThat(spec.progress).isEqualTo(CardStyleSpec.forPreset("portrait").progress)
        assertThat(spec.scoreCorner).isEqualTo(CardStyleSpec.forPreset("portrait").scoreCorner)
        assertThat(spec.titleLines).isEqualTo(1)
    }

    @Test
    fun `enum values are read case-insensitively`() {
        val spec = CardStyleSpec.fromJson("""{"preset":"portrait","progress":"pill","scoreCorner":"top_start"}""")
        assertThat(spec.progress).isEqualTo(CardStyleSpec.Progress.PILL)
        assertThat(spec.scoreCorner).isEqualTo(CardStyleSpec.Corner.TOP_START)
    }

    @Test
    fun `a serialised card is read back identically`() {
        for (preset in listOf("portrait", "exotic", "minimal_exotic", "modern", "cover", "list")) {
            val original = CardStyleSpec.forPreset(preset)
            assertThat(CardStyleSpec.fromJson(original.toJson())).isEqualTo(original)
        }
        val tweaked = CardStyleSpec.forPreset("exotic").copy(
            titleLines = 3,
            compact = true,
            progress = CardStyleSpec.Progress.OUTSIDE,
            scoreCorner = CardStyleSpec.Corner.NONE,
        )
        assertThat(CardStyleSpec.fromJson(tweaked.toJson())).isEqualTo(tweaked)
    }

    @Test
    fun `the list style stays wide enough to force a single column`() {
        // Une largeur inferieure a celle d'un telephone remettrait deux
        // colonnes en mode Liste, ce qui en annule l'interet.
        assertThat(CardStyleSpec.forPreset("list").width).isAtLeast(500f)
    }
}
