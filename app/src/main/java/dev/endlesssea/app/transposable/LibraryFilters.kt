package dev.endlesssea.app.transposable

/**
 * §chantier-G — filtres à trois états, filtres sauvegardés et actions en
 * lot (logique pure, non branchée).
 *
 * Idées transposées : filtres de bibliothèque à trois états
 * (indifférent / oui / non) de la référence, filtres sauvegardés de la référence,
 * favoris en lot et sélection multiple de la référence, annulation après
 * suppression (J2K). Un même geste cyclique sur une puce suffit :
 * tap = « seulement », tap = « sauf », tap = retour à indifférent.
 *
 * Hook parent : puces au-dessus de la bibliothèque consommant
 * [LibraryFilterSet.apply] sur les [LibrarySnapshotItem] déjà chargés ;
 * persistance des presets via [LibraryFilterCodec]; actions en lot via
 * [BulkLibraryActions] avec instantané d'annulation.
 */

enum class TriState {
    IGNORED, INCLUDE, EXCLUDE;

    fun next(): TriState = when (this) {
        IGNORED -> INCLUDE
        INCLUDE -> EXCLUDE
        EXCLUDE -> IGNORED
    }

    fun accepts(value: Boolean): Boolean = when (this) {
        IGNORED -> true
        INCLUDE -> value
        EXCLUDE -> !value
    }
}

data class LibraryFilterSet(
    val downloaded: TriState = TriState.IGNORED,
    val unseen: TriState = TriState.IGNORED,
    val started: TriState = TriState.IGNORED,
    val favorite: TriState = TriState.IGNORED,
    val completed: TriState = TriState.IGNORED,
    val tracked: TriState = TriState.IGNORED,
    /** Restriction optionnelle à une source / un type / un genre. */
    val sourceId: String? = null,
    val type: String? = null,
    val genre: String? = null,
    val minRating: Double? = null,
    val query: String = "",
) {
    val isActive: Boolean
        get() = this != LibraryFilterSet()

    val activeCount: Int
        get() = listOf(downloaded, unseen, started, favorite, completed, tracked)
            .count { it != TriState.IGNORED } +
            listOf(sourceId, type, genre).count { it != null } +
            (if (minRating != null) 1 else 0) +
            (if (query.isNotBlank()) 1 else 0)

    fun apply(items: List<LibrarySnapshotItem>): List<LibrarySnapshotItem> =
        items.filter { item ->
            downloaded.accepts(item.downloadedCount > 0) &&
                unseen.accepts(item.unseenCount > 0) &&
                started.accepts(item.started) &&
                favorite.accepts(item.favorite) &&
                completed.accepts(item.status == "COMPLETED") &&
                tracked.accepts(item.tracked) &&
                (sourceId == null || item.sourceId == sourceId) &&
                (type == null || item.type.equals(type, ignoreCase = true)) &&
                (genre == null || item.genres.any { it.equals(genre, ignoreCase = true) }) &&
                (minRating == null || (item.rating ?: 0.0) >= minRating) &&
                (query.isBlank() || item.title.contains(query, ignoreCase = true))
        }

    /** Compteurs « si j'activais ce filtre » pour les puces. */
    fun facetCounts(items: List<LibrarySnapshotItem>): Map<String, Int> = mapOf(
        "downloaded" to items.count { it.downloadedCount > 0 },
        "unseen" to items.count { it.unseenCount > 0 },
        "started" to items.count { it.started },
        "favorite" to items.count { it.favorite },
        "completed" to items.count { it.status == "COMPLETED" },
        "tracked" to items.count { it.tracked },
    )
}

/** Filtre sauvegardé nommé (idée de référence saved_filters). */
data class SavedLibraryFilter(
    val id: String,
    val label: String,
    val filters: LibraryFilterSet,
)

object LibraryFilterCodec {

    fun encode(set: LibraryFilterSet): String {
        fun tri(name: String, value: TriState) =
            if (value == TriState.IGNORED) null else "$name=${value.name}"
        return listOfNotNull(
            tri("dl", set.downloaded), tri("un", set.unseen), tri("st", set.started),
            tri("fav", set.favorite), tri("done", set.completed), tri("trk", set.tracked),
            set.sourceId?.let { "src=${escape(it)}" },
            set.type?.let { "type=${escape(it)}" },
            set.genre?.let { "genre=${escape(it)}" },
            set.minRating?.let { "rating=$it" },
            set.query.takeIf { it.isNotBlank() }?.let { "q=${escape(it)}" },
        ).joinToString("&")
    }

    fun decode(raw: String?): LibraryFilterSet {
        if (raw.isNullOrBlank()) return LibraryFilterSet()
        val map = raw.split("&").mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else part.substring(0, eq) to unescape(part.substring(eq + 1))
        }.toMap()
        fun tri(name: String): TriState =
            runCatching { TriState.valueOf(map[name] ?: "") }.getOrDefault(TriState.IGNORED)
        return LibraryFilterSet(
            downloaded = tri("dl"), unseen = tri("un"), started = tri("st"),
            favorite = tri("fav"), completed = tri("done"), tracked = tri("trk"),
            sourceId = map["src"], type = map["type"], genre = map["genre"],
            minRating = map["rating"]?.toDoubleOrNull(),
            query = map["q"] ?: "",
        )
    }

    private fun escape(s: String): String =
        s.replace("%", "%25").replace("&", "%26").replace("=", "%3D")

    private fun unescape(s: String): String =
        s.replace("%3D", "=").replace("%26", "&").replace("%25", "%")
}

/**
 * Actions en lot sur une sélection, avec instantané d'annulation :
 * appliquer retourne le nouvel état ET de quoi revenir en arrière en un
 * geste (idée J2K/la référence). Aucune suppression définitive ici.
 */
object BulkLibraryActions {

    data class BulkResult(
        val items: List<LibrarySnapshotItem>,
        val changedIds: Set<String>,
        /** État d'avant, pour « Annuler ». */
        val undoSnapshot: List<LibrarySnapshotItem>,
    )

    fun setFavorite(
        items: List<LibrarySnapshotItem>,
        selectedIds: Set<String>,
        favorite: Boolean,
    ): BulkResult = transform(items, selectedIds) { it.copy(favorite = favorite) }

    fun setStatus(
        items: List<LibrarySnapshotItem>,
        selectedIds: Set<String>,
        status: String,
    ): BulkResult = transform(items, selectedIds) { it.copy(status = status) }

    fun addToCategory(
        items: List<LibrarySnapshotItem>,
        selectedIds: Set<String>,
        category: String,
    ): BulkResult = transform(items, selectedIds) {
        it.copy(manualCategories = it.manualCategories + category)
    }

    fun removeFromCategory(
        items: List<LibrarySnapshotItem>,
        selectedIds: Set<String>,
        category: String,
    ): BulkResult = transform(items, selectedIds) {
        it.copy(manualCategories = it.manualCategories - category)
    }

    private fun transform(
        items: List<LibrarySnapshotItem>,
        selectedIds: Set<String>,
        change: (LibrarySnapshotItem) -> LibrarySnapshotItem,
    ): BulkResult {
        val changed = mutableSetOf<String>()
        val out = items.map { item ->
            if (item.mediaId !in selectedIds) item
            else change(item).also { if (it != item) changed += item.mediaId }
        }
        return BulkResult(out, changed, items)
    }

    /** Sélection par plage dans l'ordre affiché (voir aussi UpdateErrors). */
    fun rangeSelection(idsInDisplayOrder: List<String>, fromIndex: Int, toIndex: Int): Set<String> =
        UpdateErrors.rangeSelection(idsInDisplayOrder, fromIndex, toIndex)
}
