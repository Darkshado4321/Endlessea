package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §balayage-I : logique pure de pagination « Tout voir ».
 *
 * Deux défauts corrigés ici, vérifiés dans le code des références
 * (la référence déduplique ses pages de recherche par URL à l'ajout) :
 * 1. une source qui répète des titres d'une page à l'autre produisait des
 *    clés Lazy dupliquées (plantage Compose) ;
 * 2. après un échec de première page, `hasNextPage=false` rendait le
 *    bouton « Réessayer » définitivement inopérant.
 */
internal object SeeAllPaging {

    /** Fusionne une page en gardant la première occurrence de chaque id. */
    fun merge(existing: List<SearchItemUi>, incoming: List<SearchItemUi>): List<SearchItemUi> {
        if (incoming.isEmpty()) return existing
        val seen = existing.mapTo(HashSet(existing.size)) { it.id }
        val fresh = incoming.filter { it.id.isNotBlank() && seen.add(it.id) }
        return if (fresh.isEmpty()) existing else existing + fresh
    }

    /**
     * Peut-on (re)charger ? Oui si une page suivante est annoncée, ou si le
     * dernier essai a échoué (réessai explicite), jamais pendant un
     * chargement déjà en cours.
     */
    fun canLoad(
        loading: Boolean,
        loadingMore: Boolean,
        hasNextPage: Boolean,
        error: String?,
    ): Boolean {
        if (loadingMore) return false
        if (error != null) return true
        return loading || hasNextPage
    }
}
