package dev.endlesssea.app.ui.library

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.data.db.WatchHistoryEntity
import org.junit.Test

/**
 * Progression affichée sur les cartes de la bibliothèque.
 *
 * Ce calcul existe parce que `CardStyleSpec.progress` décrivait quatre
 * formes de barre depuis le départ alors qu'aucune carte ne portait de
 * progression : le réglage ne pouvait avoir aucun effet, quel que soit le
 * choix de l'utilisateur.
 */
class WatchProgressTest {

    private fun row(
        episodeId: String,
        mediaId: String = "m1",
        positionMs: Long,
        durationMs: Long,
        updatedAt: Long = 0L,
    ) = WatchHistoryEntity(
        episodeId = episodeId,
        mediaId = mediaId,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = updatedAt,
    )

    @Test
    fun `la progression vient de l episode le plus recent`() {
        // Pas d'une moyenne : une moyenne ferait reculer la barre dès que
        // l'utilisateur commence une nouvelle saison.
        val rows = listOf(
            row("e1", positionMs = 900, durationMs = 1000, updatedAt = 10),
            row("e2", positionMs = 200, durationMs = 1000, updatedAt = 99),
        )
        assertThat(WatchProgress.forMedia(rows, "m1")).isWithin(0.001f).of(0.2f)
    }

    @Test
    fun `un episode quasi termine ne montre pas de barre`() {
        val rows = listOf(row("e1", positionMs = 990, durationMs = 1000, updatedAt = 1))
        assertThat(WatchProgress.forMedia(rows, "m1")).isNull()
    }

    @Test
    fun `un episode a peine commence ne montre pas de trait invisible`() {
        val rows = listOf(row("e1", positionMs = 2, durationMs = 1000, updatedAt = 1))
        assertThat(WatchProgress.forMedia(rows, "m1")).isNull()
    }

    @Test
    fun `une duree inconnue ne produit pas de division par zero`() {
        // Le cas réel : un flux en direct, ou une entrée écrite avant que
        // la durée soit connue. Une division donnerait NaN ou l'infini, et
        // fillMaxWidth(NaN) fait tomber la composition.
        val rows = listOf(row("e1", positionMs = 500, durationMs = 0, updatedAt = 1))
        assertThat(WatchProgress.forMedia(rows, "m1")).isNull()
    }

    @Test
    fun `une position aberrante est ramenee dans les bornes`() {
        val rows = listOf(row("e1", positionMs = 5000, durationMs = 1000, updatedAt = 1))
        // 5.0 ramené à 1.0, donc au-dessus du seuil de fin : rien à montrer.
        assertThat(WatchProgress.forMedia(rows, "m1")).isNull()
    }

    @Test
    fun `une fiche sans historique n a pas de progression`() {
        assertThat(WatchProgress.forMedia(emptyList(), "m1")).isNull()
        val autres = listOf(row("e1", mediaId = "autre", positionMs = 300, durationMs = 1000))
        assertThat(WatchProgress.forMedia(autres, "m1")).isNull()
    }

    @Test
    fun `les entrees d une autre fiche ne sont pas melangees`() {
        val rows = listOf(
            row("e1", mediaId = "autre", positionMs = 800, durationMs = 1000, updatedAt = 50),
            row("e2", mediaId = "m1", positionMs = 300, durationMs = 1000, updatedAt = 10),
        )
        assertThat(WatchProgress.forMedia(rows, "m1")).isWithin(0.001f).of(0.3f)
    }
}
