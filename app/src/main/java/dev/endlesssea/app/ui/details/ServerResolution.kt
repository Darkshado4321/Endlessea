package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.VideoLink

/** Resolutions actually offered by each server. Blank when a link has no known quality. */
fun serverResolutions(links: List<VideoLink>): Map<String, String> =
    links.groupBy { it.server.trim() }
        .filterKeys { it.isNotBlank() }
        .mapValues { (_, rows) ->
            rows.map { it.quality }
                .filter { it.pixels > 0 }
                .distinctBy { it.label }
                .sortedByDescending { it.pixels }
                .joinToString(" · ") { it.label }
        }
        .filterValues { it.isNotBlank() }

/** Short line for a bulk-download row : server name plus the resolutions found on it. */
fun episodeServerLine(links: List<VideoLink>): String {
    if (links.isEmpty()) return ""
    val grouped = links.groupBy { it.server.trim().ifBlank { "Source" } }
    val shown = grouped.entries.take(4).joinToString(" · ") { (server, rows) ->
        val labels = rows.map { it.quality }
            .filter { it.pixels > 0 }
            .distinctBy { it.label }
            .sortedByDescending { it.pixels }
            .joinToString("/") { it.label }
        if (labels.isBlank()) server else "$server $labels"
    }
    val extra = grouped.size - 4
    return if (extra > 0) "$shown +$extra" else shown
}
