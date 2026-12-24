package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Test

/** §chantier H — variantes déclarées des cartes historique / reprise. */
class HistoryCardSpecTest {

    @Test
    fun `chaque variante du registre history a une declaration`() {
        assertThat(HistoryCardSpec.declaredVariantIds)
            .containsExactlyElementsIn(StyleFamilies.HISTORY.ids)
            .inOrder()
    }

    @Test
    fun `defaut bootiful rendu actuel migration sans effet`() {
        assertThat(StyleFamilies.HISTORY.defaultId).isEqualTo("bootiful")
        val spec = HistoryCardSpec.forVariant(null)
        assertThat(spec.variantId).isEqualTo("bootiful")
        assertThat(spec.layout).isEqualTo(HistoryCardLayout.HERO)
        assertThat(spec.progressStyle).isEqualTo(HistoryProgressStyle.OVERLAY_FILET)
        assertThat(spec.actionStyle).isEqualTo(HistoryActionStyle.TEXT_BUTTONS)
        // Accueil actuel : carte paysage, lecture en icône, restant affiché.
        assertThat(spec.layoutFor(home = true)).isEqualTo(HistoryCardLayout.LANDSCAPE)
        assertThat(spec.homeShowRemaining).isTrue()
        assertThat(HistoryCardSpec.forVariant("variante_future").variantId)
            .isEqualTo("bootiful")
    }

    @Test
    fun `variantes nouvelles progression episode restant actions`() {
        val rich = HistoryCardSpec.forVariant("resume_rich")
        assertThat(rich.showEpisodePill).isTrue()
        assertThat(rich.showRemaining).isTrue()
        assertThat(rich.progressStyle).isEqualTo(HistoryProgressStyle.THICK_BAR)
        assertThat(rich.actionStyle).isEqualTo(HistoryActionStyle.RESUME_BUTTON)
        // Identique accueil / historique pour les variantes nouvelles.
        assertThat(rich.layoutFor(home = true)).isEqualTo(rich.layout)
        assertThat(rich.actionStyleFor(home = true)).isEqualTo(rich.actionStyle)

        val compact = HistoryCardSpec.forVariant("compact_line")
        assertThat(compact.isRowLayout(home = false)).isTrue()
        assertThat(compact.isRowLayout(home = true)).isTrue()
        assertThat(compact.dense).isTrue()
        assertThat(compact.actionStyle).isEqualTo(HistoryActionStyle.ICONS)
        assertThat(compact.showRemaining).isTrue()

        val poster = HistoryCardSpec.forVariant("poster_progress")
        assertThat(poster.layout).isEqualTo(HistoryCardLayout.POSTER)
        assertThat(poster.showEpisodePill).isTrue()
        assertThat(poster.showRemaining).isTrue()

        val minimal = HistoryCardSpec.forVariant("minimal_text")
        assertThat(minimal.layout).isEqualTo(HistoryCardLayout.TEXT)
        assertThat(minimal.showRemaining).isTrue()
        assertThat(minimal.showPercent).isTrue()
    }

    @Test
    fun `declarations toutes distinctes`() {
        val specs = StyleFamilies.HISTORY.ids.map { HistoryCardSpec.forVariant(it) }
        assertThat(specs.distinct()).hasSize(specs.size)
    }

    @Test
    fun `pastille saison episode extraction sans invention`() {
        assertThat(historyEpisodePill("Saison 2 · Épisode 5")).isEqualTo("S2 E5")
        assertThat(historyEpisodePill("S02E05")).isEqualTo("S2 E5")
        assertThat(historyEpisodePill("Épisode 12")).isEqualTo("E12")
        assertThat(historyEpisodePill("Film")).isEmpty()
        assertThat(historyEpisodePill("")).isEmpty()
    }

    @Test
    fun `restant et pourcentage bornes`() {
        assertThat(historyRemainingMinutes(0L, 24 * 60_000L)).isEqualTo(24L)
        assertThat(historyRemainingMinutes(23 * 60_000L + 20_000L, 24 * 60_000L))
            .isEqualTo(1L)
        assertThat(historyRemainingMinutes(24 * 60_000L, 24 * 60_000L)).isNull()
        assertThat(historyRemainingMinutes(0L, 0L)).isNull()
        assertThat(historyProgressPercent(754_000L, 1_420_000L)).isEqualTo(53)
        assertThat(historyProgressPercent(10L, 0L)).isEqualTo(0)
        assertThat(historyProgressPercent(999L, 100L)).isEqualTo(100)
    }
}
