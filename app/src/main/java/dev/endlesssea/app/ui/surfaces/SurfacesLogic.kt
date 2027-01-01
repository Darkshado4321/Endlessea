package dev.endlesssea.app.ui.surfaces

import dev.endlesssea.app.ui.search.SearchItemUi
import kotlin.math.abs

/**
 * Tranche 15, chantier C — surfaces (accueil, recherche, explorer, fiche,
 * bibliothèque, historique, favoris, collections).
 *
 * Logique pure, originale, locale : aucun réseau, aucune télémétrie, aucun
 * contenu par défaut. Chaque fonction ici a un appelant réel dans un écran
 * (voir rapport 15-parts/C-surfaces.md) ; rien n'est livré en squelette.
 */
object SurfacesLogic {

    // ---------------------------------------------------------- À suivre
    /**
     * « À suivre » (Next Up) distinct de « Reprendre » : le dernier épisode
     * entamé est terminé, il reste des épisodes connus non vus, et aucun
     * épisode n'est en cours. Sans total connu on ne devine pas : le titre
     * n'apparaît pas (honnêteté des compteurs).
     */
    data class NextUpCandidate(
        val mediaId: String,
        val title: String,
        val posterUrl: String?,
        val bannerUrl: String?,
        val watchedCount: Int,
        val episodeCount: Int?,
        val hasUnfinished: Boolean,
        val status: String,
        val favorite: Boolean,
        val lastWatchedAtMs: Long,
        val genres: List<String> = emptyList(),
        val year: Int? = null,
        val rating: Double? = null,
        val typeName: String? = null,
    )

    data class NextUpItem(
        val candidate: NextUpCandidate,
        val unseenCount: Int,
        val reasonFr: String,
    )

    fun nextUp(candidates: List<NextUpCandidate>, limit: Int = 12): List<NextUpItem> =
        candidates.asSequence()
            .filter { it.mediaId.isNotBlank() && it.title.isNotBlank() }
            .filter { !it.hasUnfinished && it.watchedCount > 0 }
            .filter { it.status !in setOf("COMPLETED", "DROPPED") }
            .mapNotNull { c ->
                val total = c.episodeCount?.takeIf { it > c.watchedCount } ?: return@mapNotNull null
                val unseen = total - c.watchedCount
                NextUpItem(
                    candidate = c,
                    unseenCount = unseen,
                    reasonFr = if (unseen == 1) {
                        "Plus qu'un épisode connu à voir"
                    } else {
                        "$unseen épisodes connus à voir"
                    },
                )
            }
            .sortedWith(
                compareByDescending<NextUpItem> { it.candidate.lastWatchedAtMs }
                    .thenByDescending { it.candidate.favorite }
                    .thenBy { it.candidate.title.lowercase() },
            )
            .distinctBy { it.candidate.mediaId }
            .take(limit.coerceAtLeast(0))
            .toList()

    /** Non-vus exacts seulement si le total est connu ; sinon `null` (jamais estimé). */
    fun exactUnseen(episodeCount: Int?, watchedCount: Int): Int? {
        val total = episodeCount?.takeIf { it > 0 } ?: return null
        return (total - watchedCount.coerceAtLeast(0)).coerceAtLeast(0)
    }

    // ---------------------------------------------------------- fraîcheur
    /** Libellé de fraîcheur d'une rangée/recherche sauvegardée. */
    fun freshnessLabel(updatedAtMs: Long, nowMs: Long): String {
        if (updatedAtMs <= 0L) return "Jamais actualisé"
        val age = (nowMs - updatedAtMs).coerceAtLeast(0L)
        return when {
            age < 60_000L -> "Actualisé à l'instant"
            age < 3_600_000L -> "Actualisé il y a ${age / 60_000L} min"
            age < 86_400_000L -> "Actualisé il y a ${age / 3_600_000L} h"
            age < 2L * 86_400_000L -> "Actualisé hier"
            age < 30L * 86_400_000L -> "Actualisé il y a ${age / 86_400_000L} jours"
            else -> "Actualisé il y a plus d'un mois"
        }
    }

    fun isStale(updatedAtMs: Long, nowMs: Long, thresholdMs: Long = 6L * 3_600_000L): Boolean =
        updatedAtMs <= 0L || nowMs - updatedAtMs >= thresholdMs

    // ---------------------------------------------------------- explorer
    /** Décennies présentes, récentes d'abord, avec compteurs exacts. */
    fun decades(items: List<SearchItemUi>): List<Pair<Int, Int>> =
        items.mapNotNull { it.year }
            .filter { it in 1900..2100 }
            .groupingBy { (it / 10) * 10 }
            .eachCount()
            .entries.sortedByDescending { it.key }
            .map { it.key to it.value }

    fun inDecade(item: SearchItemUi, decade: Int?): Boolean =
        decade == null || (item.year != null && (item.year / 10) * 10 == decade)

    /**
     * Masquer ce qui est déjà dans la bibliothèque. L'appariement se fait
     * par id exact, puis par titre normalisé + année quand les deux sont
     * connus (même titre, autre source) — jamais par titre seul, pour ne
     * pas masquer un remake.
     */
    fun hideInLibrary(
        items: List<SearchItemUi>,
        libraryIds: Set<String>,
        libraryTitleYears: Set<Pair<String, Int>>,
        normalize: (String) -> String,
    ): List<SearchItemUi> = items.filter { item ->
        item.id !in libraryIds &&
            (item.year == null || (normalize(item.title) to item.year) !in libraryTitleYears)
    }

    // ---------------------------------------------------------- collections
    /** Couverture mosaïque : jusqu'à 4 affiches distinctes, ordre stable. */
    fun mosaicPosters(items: List<SearchItemUi>, max: Int = 4): List<String> =
        items.asSequence()
            .mapNotNull { it.posterUrl?.takeIf { u -> u.isNotBlank() } ?: it.bannerUrl?.takeIf { u -> u.isNotBlank() } }
            .distinct()
            .take(max.coerceIn(0, 4))
            .toList()

    data class CollectionStats(
        val total: Int,
        val unseenKnown: Int,
        val unseenUnknownTitles: Int,
        val averageRating: Double?,
        val topGenres: List<Pair<String, Int>>,
        val decades: List<Pair<Int, Int>>,
        val summaryFr: String,
    )

    fun collectionStats(items: List<SearchItemUi>): CollectionStats {
        val distinct = items.distinctBy { it.id }
        val unseenKnown = distinct.sumOf { it.unseenCount ?: it.remainingCount ?: 0 }
        val unknown = distinct.count { it.unseenCount == null && it.remainingCount == null }
        val ratings = distinct.mapNotNull { it.rating?.takeIf { r -> r > 0.0 } }
        val genres = distinct.flatMap { it.genres }
            .map { it.trim() }.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3).map { it.key to it.value }
        val parts = mutableListOf("${distinct.size} titre(s)")
        if (unseenKnown > 0) parts += "$unseenKnown épisode(s) à voir (connus)"
        if (ratings.isNotEmpty()) {
            parts += "note moyenne ${"%.1f".format(ratings.average()).replace('.', ',')}/10"
        }
        if (genres.isNotEmpty()) parts += genres.joinToString(", ") { it.first }
        return CollectionStats(
            total = distinct.size,
            unseenKnown = unseenKnown,
            unseenUnknownTitles = unknown,
            averageRating = ratings.takeIf { it.isNotEmpty() }?.average(),
            topGenres = genres,
            decades = decades(distinct),
            summaryFr = parts.joinToString(" · "),
        )
    }

    /** Nom libre pour dupliquer une collection (« X (copie) », « X (copie 2) »…). */
    fun duplicateName(name: String, existing: Collection<String>): String {
        val base = name.trim().ifBlank { "Collection" }
        val taken = existing.map { it.trim().lowercase() }.toSet()
        val first = "$base (copie)"
        if (first.lowercase() !in taken) return first
        var n = 2
        while ("$base (copie $n)".lowercase() in taken) n++
        return "$base (copie $n)"
    }

    /** Export texte lisible d'une collection (partage par l'utilisateur). */
    fun exportCollectionText(name: String, items: List<SearchItemUi>): String {
        val sb = StringBuilder()
        sb.append(name.trim().ifBlank { "Collection" }).append('\n')
        sb.append(collectionStats(items).summaryFr).append("\n\n")
        items.distinctBy { it.id }.forEachIndexed { index, item ->
            sb.append(index + 1).append(". ").append(item.title)
            item.year?.let { sb.append(" (").append(it).append(')') }
            item.rating?.takeIf { it > 0.0 }?.let {
                sb.append(" — ").append("%.1f".format(it).replace('.', ',')).append("/10")
            }
            if (item.genres.isNotEmpty()) {
                sb.append(" — ").append(item.genres.take(3).joinToString(", "))
            }
            sb.append('\n')
        }
        return sb.toString().trimEnd()
    }

    /**
     * Pourquoi un titre entre dans une collection vivante : phrase
     * affichée dans l'aperçu avant création (collection qui s'explique).
     */
    fun livingReason(kind: String, value: String, item: SearchItemUi, status: String, favorite: Boolean): String? =
        when (kind) {
            "genre" -> item.genres.firstOrNull { it.equals(value, ignoreCase = true) }
                ?.let { "Genre : $it" }
            "category" -> "Catégorie : $value"
            "status" -> if (status.equals(value, ignoreCase = true)) {
                "Statut : ${statusLabelFr(status)}"
            } else null
            "favorite" -> if (favorite) "Dans vos favoris" else null
            else -> null
        }

    fun statusLabelFr(status: String): String = when (status.uppercase()) {
        "WISHLIST" -> "À regarder"
        "WATCHING" -> "En cours"
        "COMPLETED" -> "Terminé"
        "DROPPED" -> "Abandonné"
        else -> status
    }

    // ---------------------------------------------------------- favoris
    data class FavoritePick(val item: SearchItemUi, val reasonFr: String)

    /**
     * « Un favori pour ce soir » : choix déterministe par jour parmi les
     * favoris non terminés, pondéré par note et épisodes restants connus.
     * Même jour + même liste = même proposition (pas de hasard opaque) ;
     * [seedOffset] permet « un autre ».
     */
    fun favoritePick(
        favorites: List<SearchItemUi>,
        epochDay: Long,
        seedOffset: Int = 0,
        excludeIds: Set<String> = emptySet(),
    ): FavoritePick? {
        val pool = favorites.distinctBy { it.id }
            .filter { it.id !in excludeIds }
            .filter { (it.progress ?: 0f) < 0.9f }
        if (pool.isEmpty()) return null
        fun score(item: SearchItemUi): Double {
            var s = 1.0 + (item.rating ?: 6.0).coerceIn(0.0, 10.0) / 5.0
            val unseen = item.unseenCount ?: item.remainingCount
            if (unseen != null && unseen > 0) s += 0.8
            if ((item.progress ?: 0f) > 0f) s += 0.5
            // Variation quotidienne stable par titre.
            val hash = abs((item.id.hashCode().toLong() * 31L + epochDay * 1_000_003L + seedOffset * 97L) % 1000L)
            return s + hash / 1000.0
        }
        val best = pool.maxByOrNull { score(it) } ?: return null
        val unseen = best.unseenCount ?: best.remainingCount
        val reason = when {
            unseen != null && unseen > 0 ->
                "Favori avec $unseen épisode(s) connu(s) à voir"
            (best.progress ?: 0f) > 0f -> "Favori déjà commencé"
            best.rating != null -> "Favori bien noté (${"%.1f".format(best.rating).replace('.', ',')}/10)"
            else -> "Un de vos favoris, choisi pour aujourd'hui"
        }
        return FavoritePick(best, reason)
    }

    // ---------------------------------------------------------- historique : import
    data class HistoryImportEntry(
        val mediaId: String,
        val episodeId: String,
        val positionMs: Long,
        val durationMs: Long,
        val watched: Boolean,
        val updatedAtMs: Long,
        val title: String,
    )

    data class HistoryImportPlan(
        val toInsert: List<HistoryImportEntry>,
        val duplicates: Int,
        val invalid: Int,
        val summaryFr: String,
    )

    /**
     * Plan d'import de l'export historique EndlessSea : aperçu avant
     * écriture, doublons (même épisode déjà présent) jamais écrasés,
     * entrées invalides comptées et dites. Aucune donnée existante n'est
     * remplacée : fusion seulement.
     */
    fun planHistoryImport(
        parsed: List<HistoryImportEntry?>,
        existingEpisodeIds: Set<String>,
    ): HistoryImportPlan {
        var invalid = 0
        var duplicates = 0
        val seen = existingEpisodeIds.toMutableSet()
        val insert = mutableListOf<HistoryImportEntry>()
        for (entry in parsed) {
            if (entry == null || entry.episodeId.isBlank() || entry.mediaId.isBlank() ||
                entry.positionMs < 0L || entry.durationMs < 0L
            ) {
                invalid++
                continue
            }
            if (!seen.add(entry.episodeId)) {
                duplicates++
                continue
            }
            insert += entry.copy(
                positionMs = if (entry.durationMs > 0L) {
                    entry.positionMs.coerceAtMost(entry.durationMs)
                } else entry.positionMs,
                updatedAtMs = entry.updatedAtMs.coerceAtLeast(0L),
            )
        }
        val summary = buildString {
            append("${insert.size} entrée(s) à ajouter")
            if (duplicates > 0) append(", $duplicates déjà présente(s) (conservées telles quelles)")
            if (invalid > 0) append(", $invalid illisible(s) ignorée(s)")
            append('.')
        }
        return HistoryImportPlan(insert, duplicates, invalid, summary)
    }

    /** Analyse l'export JSON produit par l'écran Historique (format propre). */
    fun parseHistoryExport(json: String): List<HistoryImportEntry?>? {
        val root = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return null
        if (root.optString("format") != "endlesssea_history_export") return null
        val array = root.optJSONArray("entries") ?: return null
        if (array.length() > 20_000) return null
        return (0 until array.length()).map { i ->
            val o = array.optJSONObject(i) ?: return@map null
            HistoryImportEntry(
                mediaId = o.optString("mediaId"),
                episodeId = o.optString("episodeId"),
                positionMs = o.optLong("positionMs", -1L),
                durationMs = o.optLong("durationMs", 0L),
                watched = o.optBoolean("watched", false),
                updatedAtMs = o.optLong("updatedAtMs", 0L),
                title = o.optString("title"),
            )
        }
    }

    // ---------------------------------------------------------- fil du titre (inédit)
    /**
     * « Votre fil » : synthèse locale d'un titre sur la fiche — ce que
     * l'utilisateur a déjà fait de ce titre (progression, notes, file,
     * favori, collection), sans rien inventer. Inédit EndlessSea.
     */
    data class TitleThread(
        val linesFr: List<String>,
        val hasAnything: Boolean,
    )

    fun titleThread(
        watchedCount: Int,
        episodeCount: Int?,
        favorite: Boolean,
        inLibrary: Boolean,
        status: String,
        noteCount: Int,
        inQueue: Boolean,
        collectionNames: List<String>,
    ): TitleThread {
        val lines = mutableListOf<String>()
        val unseen = exactUnseen(episodeCount, watchedCount)
        when {
            watchedCount > 0 && unseen != null && unseen > 0 ->
                lines += "$watchedCount épisode(s) vu(s), encore $unseen connu(s)."
            watchedCount > 0 && unseen == 0 ->
                lines += "Terminé : $watchedCount épisode(s) vu(s)."
            watchedCount > 0 ->
                lines += "$watchedCount épisode(s) vu(s) (total inconnu)."
        }
        if (favorite) lines += "Dans vos favoris."
        else if (inLibrary) lines += "Dans votre bibliothèque (${statusLabelFr(status)})."
        if (collectionNames.isNotEmpty()) {
            lines += "Collection(s) : ${collectionNames.distinct().take(3).joinToString(", ")}."
        }
        if (inQueue) lines += "Dans votre file « À suivre »."
        if (noteCount > 0) lines += "$noteCount note(s) personnelle(s) sur ce titre."
        return TitleThread(lines, lines.isNotEmpty())
    }

    // ---------------------------------------------------------- recherche : mémoire
    /** Résumé honnête d'une recherche mémorisée (fréquence + épinglage). */
    fun searchMemoryLabel(count: Int, pinned: Boolean): String = when {
        pinned && count > 1 -> "Épinglée · cherchée $count fois"
        pinned -> "Épinglée"
        count > 1 -> "Cherchée $count fois"
        count == 1 -> "Cherchée 1 fois"
        else -> ""
    }
}
