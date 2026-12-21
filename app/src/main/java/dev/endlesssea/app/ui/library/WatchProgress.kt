package dev.endlesssea.app.ui.library

import dev.endlesssea.data.db.WatchHistoryEntity

/**
 * Progression de lecture d'une fiche, telle que l'affichent les cartes.
 *
 * Logique sortie de `LibraryViewModel` pour être vérifiable sans base de
 * données : c'est elle qui décide si une barre apparaît sur une affiche,
 * et un mauvais choix se verrait sur toute la grille.
 */
object WatchProgress {

    /** En dessous, la barre serait un trait invisible qui salit l'affiche. */
    const val MIN_VISIBLE = 0.01f

    /** Au-delà, l'épisode est considéré comme terminé. */
    const val DONE_ABOVE = 0.95f

    /**
     * Progression 0f..1f de [mediaId], ou null si rien n'est à montrer.
     *
     * On retient l'épisode **le plus récemment** regardé, pas une moyenne :
     * la carte répond à « où en suis-je ? », pas à « quelle part de la
     * série ai-je vue ». Une moyenne donnerait une barre qui recule quand
     * l'utilisateur commence une nouvelle saison.
     */
    fun forMedia(rows: List<WatchHistoryEntity>, mediaId: String): Float? {
        val row = rows
            .filter { it.mediaId == mediaId && it.durationMs > 0 }
            .maxByOrNull { it.updatedAt } ?: return null
        val fraction = row.positionMs.toFloat() / row.durationMs
        return fraction.coerceIn(0f, 1f).takeIf { it in MIN_VISIBLE..DONE_ABOVE }
    }
}
