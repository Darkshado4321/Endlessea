package dev.endlesssea.app.local

/**
 * §max13d — inventaire hors-ligne portable : texte simple listant ce qui
 * est réellement sur l'appareil (titre, série, taille), sans URI complète
 * ni chemin privé, pour vérifier avant un voyage ou partager la liste.
 * 100 % local, aucun réseau.
 */
object OfflineInventory {

    data class Entry(
        val seriesTitle: String,
        val title: String,
        val bytes: Long,
        val hasLocalSubtitles: Boolean,
    )

    fun build(entries: List<Entry>): String {
        if (entries.isEmpty()) return "EndlessSea — hors-ligne : aucun fichier terminé."
        val total = entries.sumOf { it.bytes.coerceAtLeast(0L) }
        val builder = StringBuilder()
        builder.append("EndlessSea — inventaire hors-ligne (")
            .append(entries.size).append(" fichiers, ")
            .append(formatBytes(total)).append(")\n")
        entries.groupBy { it.seriesTitle.ifBlank { "Téléchargements" } }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
            .forEach { (series, group) ->
                builder.append("\n").append(series).append("\n")
                group.sortedBy { it.title.lowercase() }.forEach { entry ->
                    builder.append("- ").append(entry.title)
                        .append(" · ").append(formatBytes(entry.bytes))
                    if (entry.hasLocalSubtitles) builder.append(" · sous-titres locaux")
                    builder.append("\n")
                }
            }
        return builder.toString().trimEnd()
    }

    fun formatBytes(bytes: Long): String = when {
        bytes <= 0 -> "taille inconnue"
        bytes < 1_000_000L -> "${bytes / 1_000L} Ko"
        bytes < 1_000_000_000L -> "%.0f Mo".format(bytes / 1_000_000.0)
        else -> "%.2f Go".format(bytes / 1_000_000_000.0)
    }
}
