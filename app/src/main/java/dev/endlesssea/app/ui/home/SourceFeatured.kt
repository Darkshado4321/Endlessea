package dev.endlesssea.app.ui.home

import dev.endlesssea.app.ui.search.SearchItemUi

/** A selected source NEVER inherits another source's cached carousel. */
internal fun sourceFeatured(
    rows: List<HomeRowUi>,
    source: String,
    recent: List<SearchItemUi>,
    localRows: List<HomeRowUi> = emptyList(),
): List<SearchItemUi> {
    if (source == "LOCAL") {
        return localRows.flatMap { it.items }.distinctBy { it.id }.take(6)
    }
    val items = rows.filter { source == "ALL" || it.sourcePkg == source }.flatMap { it.items }.distinctBy { it.id }
    val resolved = when {
        items.isNotEmpty() -> items
        source == "ALL" -> localRows.flatMap { it.items }.distinctBy { it.id }.ifEmpty { recent }
        else -> emptyList()
    }
    return resolved.take(6)
}
