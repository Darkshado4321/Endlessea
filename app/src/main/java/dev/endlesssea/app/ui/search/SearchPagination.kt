package dev.endlesssea.app.ui.search

/**
 * §es-070 (tranche 3) — pagination **par source** de la recherche, logique pure.
 *
 * Le contrat d'extension existant rend déjà `PagedResult(items, page,
 * hasNextPage)`; l'écran ne lisait que la page 1. Chaque source garde ici
 * son propre état : page courante, `hasNext`, chargement en cours, dernière
 * erreur. « Plus de résultats » ne relance que cette source, à la page
 * suivante, sans toucher aux autres (modèle `expandAndReturn` de
 * la référence : verrou par source, dédup par id, échec = on s'arrête sans
 * perdre ce qui est affiché — ici l'erreur reste visible et réessayable).
 */
object SearchPagination {

    /** Plafond dur de pages par source et par requête (charge sources bornée). */
    const val MAX_PAGES: Int = 10

    data class SourcePageState(
        val sourcePkg: String,
        val sourceName: String,
        /** Dernière page effectivement reçue (0 = aucune). */
        val page: Int = 0,
        val hasNext: Boolean = false,
        val loadingMore: Boolean = false,
        /** Dernière erreur de page suivante, visible dans l'en-tête du groupe. */
        val error: String? = null,
        /** Nombre de résultats déjà affichés pour cette source. */
        val resultCount: Int = 0,
        /** Circuit ouvert / source en pause : non interrogée, mais visible. */
        val paused: Boolean = false,
    ) {
        /** Vrai si « Plus de résultats » peut partir maintenant. */
        val canLoadMore: Boolean
            get() = hasNext && !loadingMore && !paused && page in 1 until MAX_PAGES

        /** Page à demander ensuite, ou null si rien à demander. */
        val nextPage: Int? get() = if (canLoadMore) page + 1 else null
    }

    /** État initial après la page 1 d'une source. */
    fun afterFirstPage(
        sourcePkg: String,
        sourceName: String,
        hasNext: Boolean,
        resultCount: Int,
    ): SourcePageState = SourcePageState(
        sourcePkg = sourcePkg,
        sourceName = sourceName,
        page = 1,
        // Une page vide qui prétend avoir une suite bouclerait : on coupe.
        hasNext = hasNext && resultCount > 0,
        resultCount = resultCount,
    )

    /** Source non interrogée (circuit ouvert) : visible, réessayable à la main. */
    fun paused(sourcePkg: String, sourceName: String): SourcePageState =
        SourcePageState(sourcePkg = sourcePkg, sourceName = sourceName, paused = true)

    /** Marque le départ d'une page suivante ; null si la demande est invalide. */
    fun beginLoadMore(state: SourcePageState): SourcePageState? =
        if (state.canLoadMore) state.copy(loadingMore = true, error = null) else null

    /**
     * Applique une page reçue. [newResultCount] = résultats **nouveaux**
     * après dédup : une page qui n'apporte rien de neuf coupe la pagination
     * même si la source annonce une suite (protection anti-boucle).
     */
    fun applyPage(
        state: SourcePageState,
        receivedPage: Int,
        hasNext: Boolean,
        newResultCount: Int,
    ): SourcePageState = state.copy(
        page = maxOf(state.page, receivedPage),
        hasNext = hasNext && newResultCount > 0 && receivedPage < MAX_PAGES,
        loadingMore = false,
        error = null,
        resultCount = state.resultCount + newResultCount.coerceAtLeast(0),
    )

    /**
     * Échec d'une page suivante : les résultats affichés restent, la page
     * courante ne bouge pas, `hasNext` est conservé pour permettre un
     * réessai explicite, et l'erreur est portée par l'état (visible).
     */
    fun applyError(state: SourcePageState, message: String): SourcePageState =
        state.copy(loadingMore = false, error = message)

    /** Annulation (nouvelle requête, écran quitté) : retour à l'état stable. */
    fun applyCancelled(state: SourcePageState): SourcePageState =
        state.copy(loadingMore = false)

    /**
     * Fusionne une page suivante dans les résultats affichés : les nouveaux
     * items de la source sont insérés juste après le dernier item de cette
     * même source (le groupe reste contigu en mode groupé), dédupliqués par
     * id contre tout l'existant. Les autres sources ne bougent pas.
     */
    fun mergePage(
        current: List<SearchItemUi>,
        sourcePkg: String,
        incoming: List<SearchItemUi>,
    ): List<SearchItemUi> {
        val known = current.mapTo(HashSet()) { it.id }
        val fresh = incoming.filter { known.add(it.id) }
        if (fresh.isEmpty()) return current
        val lastIndex = current.indexOfLast { it.sourcePkg == sourcePkg }
        if (lastIndex < 0) return current + fresh
        return current.toMutableList().apply { addAll(lastIndex + 1, fresh) }
    }
}
