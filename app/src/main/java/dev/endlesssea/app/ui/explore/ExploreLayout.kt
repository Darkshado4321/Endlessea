package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §es-062 (tranche 2) — dispositions explore, logique pure testable.
 *
 * Variantes : `grid` (défaut = grille actuelle exacte), `list`,
 * `rows_by_source` (en-tête par source + rangée horizontale),
 * `dense_grid`. Aucun choix legacy n'existait pour explore : sans
 * document UI, `grid` et le rendu actuel sont conservés.
 *
 * Params de la famille `explore`: `density`
 * (`compact|comfortable|spacious`, défaut `comfortable` = actuel).
 */
object ExploreLayout {
    val VARIANTS: Set<String> = setOf("grid", "list", "rows_by_source", "dense_grid")

    fun resolve(configChoice: String?): String =
        configChoice?.takeIf { it in VARIANTS } ?: "grid"

    /** Multiplicateur de largeur de colonne selon la densité. */
    fun densityFactor(density: String?): Float = when (density?.trim()?.lowercase()) {
        "compact", "dense" -> 0.78f
        "spacious", "large" -> 1.18f
        else -> 1f
    }

    /** Écart de grille (dp) selon la densité ; défaut = 8 dp actuels. */
    fun gapDp(density: String?, variant: String): Float = when {
        variant == "dense_grid" -> 6f
        density?.trim()?.lowercase() in setOf("compact", "dense") -> 6f
        density?.trim()?.lowercase() in setOf("spacious", "large") -> 12f
        else -> 8f
    }

    /** Une rangée par source pour `rows_by_source`. */
    data class SourceRow(
        val sourceKey: String,
        val title: String,
        val items: List<SearchItemUi>,
    )

    /**
     * Regroupe les rangées de catalogue par source en conservant
     * l'ordre d'apparition ; les items sont dédupliqués par id dans
     * chaque source. Le titre est le nom d'extension si connu, sinon
     * le titre de la première rangée de la source.
     */
    fun rowsBySource(
        rows: List<ExploreRowUi>,
        extensionNames: Map<String, String> = emptyMap(),
    ): List<SourceRow> {
        val bySource = linkedMapOf<String, MutableList<SearchItemUi>>()
        val firstTitle = mutableMapOf<String, String>()
        for (row in rows) {
            firstTitle.putIfAbsent(row.pkg, row.title)
            val bucket = bySource.getOrPut(row.pkg) { mutableListOf() }
            val known = bucket.mapTo(hashSetOf()) { it.id }
            for (item in row.items) {
                if (known.add(item.id)) bucket += item
            }
        }
        return bySource.entries
            .filter { it.value.isNotEmpty() }
            .map { (pkg, items) ->
                SourceRow(
                    sourceKey = pkg,
                    title = extensionNames[pkg]?.takeIf { it.isNotBlank() }
                        ?: firstTitle[pkg].orEmpty().substringBefore(" — ").ifBlank { pkg },
                    items = items,
                )
            }
    }
}
