package dev.endlesssea.app.ui.details

/**
 * §épisodes — étiquettes des tranches d'épisodes.
 *
 * Le découpage par tranches existait déjà (`EpisodeRangeChips`), mais ses
 * étiquettes étaient calculées sur la **position dans la liste** :
 * `idx * 25 + 1` à `(idx + 1) * 25`. Elles coïncident avec la réalité
 * seulement si les épisodes sont numérotés 1, 2, 3… sans trou.
 *
 * Or c'est rarement le cas :
 *  - une saison affichée seule commence souvent à un numéro élevé ;
 *  - les hors-séries et récapitulatifs créent des trous ;
 *  - certaines sources numérotent à partir de 0 ;
 *  - une recherche en cours réduit la liste, et l'étiquette continuait de
 *    compter à partir de 1.
 *
 * L'utilisateur lisait donc « 26-50 » sur une tranche contenant les
 * épisodes 112 à 136. Ces fonctions produisent l'étiquette à partir des
 * numéros réellement présents.
 */
object EpisodeRanges {

    /** Une tranche : ce qu'elle contient, et comment on l'annonce. */
    data class Range(
        /** Position du premier élément dans la liste affichée, incluse. */
        val fromIndex: Int,
        /** Position du dernier élément, incluse. */
        val toIndex: Int,
        val label: String,
    )

    /**
     * Découpe une liste de numéros d'épisodes en tranches de [pageSize].
     *
     * @param numbers numéros dans l'ordre d'affichage. Un numéro absent
     *   (`null`) est toléré : la tranche se rabat alors sur les numéros
     *   connus qui l'entourent.
     */
    fun build(numbers: List<Double?>, pageSize: Int): List<Range> {
        if (pageSize <= 0 || numbers.isEmpty()) return emptyList()
        val out = ArrayList<Range>((numbers.size + pageSize - 1) / pageSize)
        var start = 0
        while (start < numbers.size) {
            val end = minOf(start + pageSize, numbers.size) - 1
            val slice = numbers.subList(start, end + 1).filterNotNull()
            val label = when {
                // Aucun numero connu : on retombe sur les positions. Le cas
                // d'un seul element doit se replier comme ailleurs, sinon la
                // derniere tranche s'ecrit « 3–3 » au lieu de « 3 ».
                slice.isEmpty() && start == end -> "${start + 1}"
                slice.isEmpty() -> "${start + 1}–${end + 1}"
                slice.size == 1 || slice.min() == slice.max() -> format(slice.min())
                else -> "${format(slice.min())}–${format(slice.max())}"
            }
            out += Range(fromIndex = start, toIndex = end, label = label)
            start += pageSize
        }
        return out
    }

    /**
     * Un numéro entier s'écrit sans décimale ; un épisode « 7.5 » garde la
     * sienne, sinon deux hors-séries deviendraient le même libellé.
     */
    fun format(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else trimZeros(value)

    private fun trimZeros(value: Double): String =
        value.toString().trimEnd('0').trimEnd('.').ifEmpty { "0" }
}
