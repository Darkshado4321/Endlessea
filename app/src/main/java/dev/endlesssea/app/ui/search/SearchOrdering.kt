package dev.endlesssea.app.ui.search

/**
 * §recherche — ordre d'affichage des résultats multi-extensions.
 *
 * La recherche interrogeait déjà toutes les extensions en parallèle, mais
 * elle rendait les résultats **triés par rang de source** : toutes les
 * fiches de la première source, puis toutes celles de la deuxième, et ainsi
 * de suite. Quand la source la mieux classée renvoyait quarante résultats,
 * les autres étaient hors écran — l'intérêt d'une recherche multi-sources
 * disparaissait à l'affichage.
 *
 * Cloudstream résout cela par un **tourniquet** (`bundleSearch`) : une fiche
 * de chaque source à tour de rôle. Le rang de source reste respecté, mais à
 * l'intérieur de chaque tour.
 *
 * Les deux fonctions sont pures et génériques, donc testables sans Android.
 */
object SearchOrdering {

    /** Ordre d'affichage demandé par l'utilisateur. */
    enum class Mode {
        /** Tourniquet : une fiche par source à tour de rôle (Cloudstream). */
        INTERLEAVED,

        /** Par source : tout le lot d'une source, puis le suivant. */
        GROUPED,
        ;

        companion object {
            fun of(raw: String?): Mode =
                entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: INTERLEAVED
        }
    }

    /**
     * Regroupe par source en respectant le rang, sans rien réordonner à
     * l'intérieur d'un groupe.
     *
     * Le tri est **stable** : à rang égal, l'ordre d'arrivée est conservé,
     * donc l'affichage ne sautille pas pendant que les réponses arrivent.
     */
    fun <T> grouped(items: List<T>, sourceOf: (T) -> String, rankOf: (String) -> Int): List<T> =
        items.sortedBy { rankOf(sourceOf(it)) }

    /**
     * Tourniquet entre les sources.
     *
     * L'ordre des sources suit [rankOf] ; à rang égal, c'est la source qui a
     * répondu la première. Une source épuisée est simplement sautée, ce qui
     * évite les trous quand les sources ne renvoient pas le même nombre de
     * résultats.
     */
    fun <T> interleaved(items: List<T>, sourceOf: (T) -> String, rankOf: (String) -> Int): List<T> {
        if (items.size < 2) return items

        // LinkedHashMap : l'ordre d'insertion departage les rangs egaux.
        val buckets = LinkedHashMap<String, MutableList<T>>()
        for (item in items) buckets.getOrPut(sourceOf(item)) { mutableListOf() } += item
        if (buckets.size < 2) return items

        val ordered = buckets.entries.sortedBy { rankOf(it.key) }.map { it.value }
        val out = ArrayList<T>(items.size)
        var index = 0
        var remaining = items.size
        while (remaining > 0) {
            for (bucket in ordered) {
                if (index < bucket.size) {
                    out += bucket[index]
                    remaining--
                }
            }
            index++
        }
        return out
    }

    /** Applique le mode demandé. */
    fun <T> apply(
        mode: Mode,
        items: List<T>,
        sourceOf: (T) -> String,
        rankOf: (String) -> Int,
    ): List<T> = when (mode) {
        Mode.INTERLEAVED -> interleaved(items, sourceOf, rankOf)
        Mode.GROUPED -> grouped(items, sourceOf, rankOf)
    }
}
