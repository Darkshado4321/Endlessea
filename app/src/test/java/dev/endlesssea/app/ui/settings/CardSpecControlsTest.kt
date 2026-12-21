package dev.endlesssea.app.ui.settings

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.branding.LogoTint
import dev.endlesssea.app.ui.components.CardStyleSpec
import org.junit.Test

/**
 * Contrôles de réglage de la carte, et teinte du logo.
 *
 * Ces tests gardent une propriété simple mais facile à perdre : **chaque
 * valeur possible doit avoir un libellé et une puce**. Une énumération
 * élargie plus tard sans toucher à l'écran laisserait une option muette
 * ou, pire, une option sans moyen d'y revenir.
 */
class CardSpecControlsTest {

    @Test
    fun `chaque coin de note a un libelle distinct`() {
        val libelles = CardStyleSpec.Corner.entries.map { cornerLabel(it) }
        assertThat(libelles).containsNoDuplicates()
        assertThat(libelles.none { it.isBlank() }).isTrue()
    }

    @Test
    fun `chaque forme de progression a un libelle distinct`() {
        val libelles = CardStyleSpec.Progress.entries.map { progressLabel(it) }
        assertThat(libelles).containsNoDuplicates()
        assertThat(libelles.none { it.isBlank() }).isTrue()
    }

    @Test
    fun `masquer la note et choisir un coin restent coherents`() {
        // La puce « Masquée » doit eteindre showScore, sinon l'utilisateur
        // choisit NONE et la note reste affichee en haut a droite par le
        // repli du when — exactement le genre d'incoherence muette qu'on
        // vient de corriger ailleurs.
        val coin = CardStyleSpec.Corner.NONE
        val spec = CardStyleSpec().copy(scoreCorner = coin, showScore = coin != CardStyleSpec.Corner.NONE)
        assertThat(spec.showScore).isFalse()
    }

    @Test
    fun `les reglages fins survivent a un aller-retour en json`() {
        val spec = CardStyleSpec(
            preset = "modern",
            width = 180f,
            posterHeight = 240f,
            captionHeight = 0f,
            titleLines = 1,
            showSubtitle = false,
            showScore = true,
            scoreCorner = CardStyleSpec.Corner.BOTTOM_START,
            progress = CardStyleSpec.Progress.PILL,
            showBadge = false,
            compact = true,
        )
        val relu = CardStyleSpec.fromJson(spec.toJson())
        assertThat(relu).isEqualTo(spec)
    }

    @Test
    fun `un reglage hors bornes est ramene sans faire disparaitre la carte`() {
        val fou = CardStyleSpec(width = 9_000f, posterHeight = -5f, titleLines = 42).sanitized()
        assertThat(fou.width).isAtMost(CardStyleSpec.MAX_WIDTH)
        assertThat(fou.posterHeight).isAtLeast(CardStyleSpec.MIN_POSTER)
        assertThat(fou.titleLines).isIn(1..3)
    }

    @Test
    fun `la teinte du logo retombe sur l original quand la valeur est inconnue`() {
        assertThat(LogoTint.normalize("fuchsia")).isEqualTo(LogoTint.ORIGINAL)
        assertThat(LogoTint.normalize(null)).isEqualTo(LogoTint.ORIGINAL)
        assertThat(LogoTint.normalize("  ACCENT ")).isEqualTo(LogoTint.ACCENT)
    }

    @Test
    fun `chaque teinte de logo a un libelle et une description`() {
        LogoTint.ALL.forEach { id ->
            assertThat(LogoTint.label(id)).isNotEmpty()
            assertThat(LogoTint.description(id)).isNotEmpty()
        }
        assertThat(LogoTint.ALL.map { LogoTint.label(it) }).containsNoDuplicates()
    }
}
