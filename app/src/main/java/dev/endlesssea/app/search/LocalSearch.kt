package dev.endlesssea.app.search

import dev.endlesssea.app.ui.common.TextSearch

/**
 * §chantier-M — recherche locale de l'écran Recherche.
 *
 * Avant, taper un titre déjà présent sur l'appareil ne cherchait que dans
 * les extensions : sans source ou sans réseau, la recherche rendait
 * « Aucun résultat » alors que le titre était en bibliothèque, dans
 * l'historique, téléchargé ou en fichier local. Ici, logique pure :
 * l'appelant fournit des candidats déjà connus localement (base Room,
 * dernier scan de fichiers), aucun réseau, aucun scan déclenché.
 *
 * N'écrase pas le hook `crossapp/InstantLocalSearch` (chantier L, branché
 * dans la bibliothèque) : celui-ci sert l'écran Recherche, avec ses
 * propres candidats et son ordre d'affichage.
 */
enum class LocalHitKind(val labelFr: String) {
    LIBRARY("Bibliothèque"),
    FAVORITE("Favori"),
    HISTORY("Historique"),
    DOWNLOAD("Téléchargé"),
    LOCAL_FILE("Fichier local"),
}

data class LocalCandidate(
    /** Id de fiche à ouvrir (`mediaId`, ou `local:<dossier>` pour un fichier). */
    val mediaId: String,
    val kind: LocalHitKind,
    val title: String,
    val subtitle: String? = null,
    val posterUrl: String? = null,
    /** Récence pour départager à score égal (plus grand = plus récent). */
    val touchedAtMs: Long = 0L,
)

data class LocalHit(
    val candidate: LocalCandidate,
    val score: Int,
)

object LocalSearch {

    const val MAX_HITS = 12

    /**
     * Tous les mots de la requête doivent apparaître (accents/casse
     * ignorés, via [TextSearch]) dans le titre ou le sous-titre. Score :
     * titre exact > début de titre > mot entier > sous-chaîne ; à score
     * égal, téléchargé/fichier d'abord (lisible hors ligne), puis récent.
     * Déduplication par fiche : la meilleure occurrence gagne, les autres
     * natures sont fusionnées dans le sous-titre affiché par l'appelant
     * via [LocalHit.candidate] conservé.
     */
    fun search(
        candidates: List<LocalCandidate>,
        query: String,
        limit: Int = MAX_HITS,
    ): List<LocalHit> {
        val tokens = TextSearch.tokens(query)
        if (tokens.isEmpty() || limit <= 0) return emptyList()
        val foldedQuery = TextSearch.fold(query)
        val hits = candidates.mapNotNull { candidate ->
            val title = TextSearch.fold(candidate.title)
            if (title.isEmpty()) return@mapNotNull null
            val haystack = if (candidate.subtitle.isNullOrBlank()) {
                title
            } else {
                title + " " + TextSearch.fold(candidate.subtitle)
            }
            if (!tokens.all { it in haystack }) return@mapNotNull null
            val score = when {
                title == foldedQuery -> 100
                title.startsWith(foldedQuery) -> 80
                tokens.all { token -> title.split(' ').any { it == token } } -> 60
                tokens.all { it in title } -> 40
                else -> 20
            }
            LocalHit(candidate, score)
        }
        return hits
            .groupBy { it.candidate.mediaId }
            .values
            .map { same ->
                same.maxWithOrNull(
                    compareBy<LocalHit> { it.score }
                        .thenBy { offlineRank(it.candidate.kind) }
                        .thenBy { it.candidate.touchedAtMs },
                )!!
            }
            .sortedWith(
                compareByDescending<LocalHit> { it.score }
                    .thenByDescending { offlineRank(it.candidate.kind) }
                    .thenByDescending { it.candidate.touchedAtMs }
                    .thenBy { TextSearch.fold(it.candidate.title) },
            )
            .take(limit)
    }

    /** Lisible sans réseau d'abord : téléchargé/fichier > favori > reste. */
    private fun offlineRank(kind: LocalHitKind): Int = when (kind) {
        LocalHitKind.DOWNLOAD, LocalHitKind.LOCAL_FILE -> 3
        LocalHitKind.FAVORITE -> 2
        LocalHitKind.LIBRARY -> 1
        LocalHitKind.HISTORY -> 0
    }
}
