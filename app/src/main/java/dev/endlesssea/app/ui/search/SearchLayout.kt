package dev.endlesssea.app.ui.search

/**
 * §es-062 (tranche 2) — dispositions de recherche, logique pure.
 *
 * Variantes : `grouped` (défaut = en-têtes par source actuels, rendu
 * exact), `grid` (grille plate sans en-têtes), `list` (rangées),
 * `rows_by_source` (en-tête + rangée horizontale par source).
 * Params de la famille `search`: `density`
 * (`compact|comfortable|spacious`, défaut `comfortable` = actuel).
 */
object SearchLayout {
    val VARIANTS: Set<String> = setOf("grouped", "grid", "list", "rows_by_source")

    fun resolve(configChoice: String?): String =
        configChoice?.takeIf { it in VARIANTS } ?: "grouped"

    fun densityFactor(density: String?): Float = when (density?.trim()?.lowercase()) {
        "compact", "dense" -> 0.78f
        "spacious", "large" -> 1.18f
        else -> 1f
    }

    /**
     * Groupes par source dans l'ordre d'apparition des résultats
     * (l'ordre de tri existant est conservé à l'intérieur des groupes).
     * [resultsOnly] = un seul groupe sans en-tête, comme avant.
     */
    fun groupBySource(
        results: List<SearchItemUi>,
        resultsOnly: Boolean,
    ): List<Pair<String, List<SearchItemUi>>> {
        if (resultsOnly) return listOf("" to results)
        val groups = linkedMapOf<String, MutableList<SearchItemUi>>()
        for (item in results) {
            groups.getOrPut(item.sourceName.ifBlank { "Source" }) { mutableListOf() } += item
        }
        return groups.entries.map { it.key to it.value.toList() }
    }

    /** Groupe d'une source identifiée par son id d'extension (§es-070/071). */
    data class SourceGroup(
        val sourcePkg: String,
        val sourceName: String,
        val items: List<SearchItemUi>,
    )

    /**
     * Groupes par **id d'extension** (deux sources homonymes ne fusionnent
     * plus), ordre d'apparition conservé. [resultsOnly] = un seul groupe
     * sans en-tête, comme avant.
     */
    fun groupBySourcePkg(
        results: List<SearchItemUi>,
        resultsOnly: Boolean,
    ): List<SourceGroup> {
        if (resultsOnly) return listOf(SourceGroup("", "", results))
        val groups = linkedMapOf<String, MutableList<SearchItemUi>>()
        val names = linkedMapOf<String, String>()
        for (item in results) {
            val pkg = item.sourcePkg.ifBlank { item.sourceName.ifBlank { "Source" } }
            groups.getOrPut(pkg) { mutableListOf() } += item
            names.putIfAbsent(pkg, item.sourceName.ifBlank { "Source" })
        }
        return groups.entries.map { (pkg, items) ->
            SourceGroup(pkg, names[pkg] ?: pkg, items.toList())
        }
    }
}
