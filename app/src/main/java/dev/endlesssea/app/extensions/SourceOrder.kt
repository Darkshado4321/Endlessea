package dev.endlesssea.app.extensions

import dev.endlesssea.extensions.api.EsExtension

/** Lower index is tried first. Unknown names stay after the saved list. */
internal fun sourceRank(order: List<String>, id: String, name: String = id): Int {
    if (order.isEmpty()) return 0
    val index = order.indexOfFirst { it.equals(id, true) || it.equals(name, true) }
    return if (index < 0) order.size else index
}

internal fun List<Pair<String, EsExtension>>.bySourcePriority(order: List<String>): List<Pair<String, EsExtension>> =
    if (order.isEmpty()) this else sortedBy { (_, ext) -> sourceRank(order, ext.info.id, ext.info.name) }
