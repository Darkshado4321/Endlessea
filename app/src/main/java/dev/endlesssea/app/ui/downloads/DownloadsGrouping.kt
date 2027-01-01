package dev.endlesssea.app.ui.downloads

/**
 * §es-063 (tranche 2) — dispositions de l'écran téléchargements,
 * groupements et jauge de stockage en logique pure testable.
 *
 * Variantes : `cards` (défaut = cartes actuelles groupées par série,
 * rendu exact), `dense_list`, `grouped_title` (groupes par titre avec
 * jauge de stockage), `grouped_season` (titre puis saison).
 *
 * Aucune action nouvelle : les groupes ne font qu'afficher des totaux
 * calculés depuis les lignes déjà chargées. L'espace « libérable »
 * est la somme des fichiers **terminés** du groupe — les téléchargements
 * en cours/en pause ne sont jamais comptés comme libérables.
 */
object DownloadsLayout {
    val VARIANTS: Set<String> = setOf(
        "cards", "dense_list", "grouped_title", "grouped_season", "grouped_profile",
        "poster_grid", "queue_offline",
    )

    fun resolve(configChoice: String?): String =
        configChoice?.takeIf { it in VARIANTS } ?: "cards"
}

/** Un groupe d'affichage : clé stable, titre, lignes, totaux stockage. */
data class DownloadGroupUi(
    val key: String,
    val title: String,
    val rows: List<DownloadRowUi>,
    /** Octets totaux connus du groupe (toutes lignes). */
    val totalBytes: Long,
    /** Octets des fichiers terminés = espace libérable si supprimés. */
    val releasableBytes: Long,
    /** Part du groupe dans le total terminé affiché, 0f..1f. */
    val storageShare: Float,
) {
    val count: Int get() = rows.size
    val completedCount: Int get() = rows.count { it.status == "COMPLETED" }
}

object DownloadsGrouping {

    /**
     * Saison d'une ligne : champ structuré d'abord, sinon déduite du
     * titre/détail (`S02E05`, « Saison 2 »). Null = inconnue.
     */
    fun seasonOf(row: DownloadRowUi): Int? {
        row.season?.takeIf { it > 0 }?.let { return it }
        val text = row.title + " " + row.detail
        Regex("""(?i)\bS(\d{1,2})E\d{1,3}\b""").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        Regex("""(?i)\bsaison\s+(\d{1,2})\b""").find(text)
            ?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
        return null
    }

    /**
     * Groupes selon la variante. L'ordre des groupes suit la première
     * apparition dans [rows] (tri existant conservé) ; pour
     * `grouped_season`, les saisons d'un même titre sont ordonnées
     * croissantes, saison inconnue en dernier.
     */
    fun group(rows: List<DownloadRowUi>, variant: String): List<DownloadGroupUi> {
        val completedTotal = rows
            .filter { it.status == "COMPLETED" }
            .sumOf { it.totalBytes.coerceAtLeast(0L) }
        fun build(key: String, title: String, groupRows: List<DownloadRowUi>): DownloadGroupUi {
            val releasable = groupRows
                .filter { it.status == "COMPLETED" }
                .sumOf { it.totalBytes.coerceAtLeast(0L) }
            return DownloadGroupUi(
                key = key,
                title = title,
                rows = groupRows,
                totalBytes = groupRows.sumOf { it.totalBytes.coerceAtLeast(0L) },
                releasableBytes = releasable,
                storageShare = if (completedTotal > 0L) {
                    (releasable.toFloat() / completedTotal.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                },
            )
        }
        return when (variant) {
            "grouped_profile" -> {
                val byProfile = linkedMapOf<String, MutableList<DownloadRowUi>>()
                for (row in rows) byProfile.getOrPut(row.profileId) { mutableListOf() } += row
                byProfile.map { (profileId, profileRows) ->
                    build(
                        key = "profile:$profileId",
                        title = if (profileId == "default") "Profil par défaut" else "Profil $profileId",
                        groupRows = profileRows,
                    )
                }
            }
            "grouped_season" -> {
                val byTitle = linkedMapOf<String, MutableList<DownloadRowUi>>()
                for (row in rows) byTitle.getOrPut(row.seriesKey) { mutableListOf() } += row
                byTitle.flatMap { (seriesKey, titleRows) ->
                    val bySeason = titleRows.groupBy { seasonOf(it) }
                    bySeason.entries
                        .sortedWith(compareBy(nullsLast<Int>()) { it.key })
                        .map { (season, seasonRows) ->
                            val title = seasonRows.first().seriesTitle
                            build(
                                key = "season:$seriesKey:${season ?: "unknown"}",
                                title = if (season != null) "$title · Saison $season" else title,
                                groupRows = seasonRows,
                            )
                        }
                }
            }
            // cards / grouped_title / dense_list : groupe par titre.
            // (dense_list n'utilise pas les en-têtes, mais le calcul des
            // totaux reste disponible et testé de la même façon.)
            else -> {
                val byTitle = linkedMapOf<String, MutableList<DownloadRowUi>>()
                for (row in rows) byTitle.getOrPut(row.seriesKey) { mutableListOf() } += row
                byTitle.map { (seriesKey, titleRows) ->
                    build(
                        key = "title:$seriesKey",
                        title = titleRows.first().seriesTitle,
                        groupRows = titleRows,
                    )
                }
            }
        }
    }

    /** Espace libérable total (fichiers terminés uniquement). */
    fun releasableBytes(rows: List<DownloadRowUi>): Long =
        rows.filter { it.status == "COMPLETED" }
            .sumOf { it.totalBytes.coerceAtLeast(0L) }
}
