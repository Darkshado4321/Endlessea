package dev.endlesssea.app.ui.surfaces

import android.content.Context
import android.content.SharedPreferences
import dev.endlesssea.app.crossapp.InboxItem
import dev.endlesssea.app.crossapp.InboxState
import dev.endlesssea.app.crossapp.QueueEntry
import dev.endlesssea.app.crossapp.TitleNote
import dev.endlesssea.app.crossapp.WatchQueue
import dev.endlesssea.app.crossapp.WatchQueueCodec
import dev.endlesssea.app.max13b.SearchBrain
import dev.endlesssea.app.refplus.SectionsPersonnalisees
import dev.endlesssea.app.transposable.LibraryFilterCodec
import dev.endlesssea.app.transposable.LibraryFilterSet
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistance locale des surfaces tranche 15. Fichier dédié : aucune clé
 * existante touchée, données et réglages préservés. Tout est borné,
 * local, sans réseau ni télémétrie. Les codecs des logiques pures
 * existantes sont réutilisés (file, sections, filtres) plutôt que
 * dupliqués.
 */
object SurfacesStore {
    private const val FILE = "surfaces15"
    private const val MAX_NOTES = 2_000
    private const val MAX_QUEUE = 200
    private const val MAX_INBOX = 300
    private const val MAX_PEOPLE = 500
    private const val MAX_SECTIONS = 12
    private const val MAX_SAVED_FILTERS = 12

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------- notes par titre
    fun notes(context: Context): List<TitleNote> {
        val raw = prefs(context).getString("title_notes", null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val titleId = o.optString("titleId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TitleNote(
                id = id,
                titleId = titleId,
                episodeId = o.optString("episodeId").takeIf { it.isNotBlank() },
                text = o.optString("text").take(4_000),
                atPositionMs = o.optLong("atPositionMs", -1L).takeIf { it >= 0L },
                tags = o.optJSONArray("tags")?.let { tags ->
                    (0 until tags.length()).mapNotNull { tags.optString(it).takeIf { t -> t.isNotBlank() } }.toSet()
                } ?: emptySet(),
                pinned = o.optBoolean("pinned", false),
                createdAtMs = o.optLong("createdAtMs", 0L),
                updatedAtMs = o.optLong("updatedAtMs", 0L),
                trashedAtMs = o.optLong("trashedAtMs", -1L).takeIf { it >= 0L },
            )
        }
    }

    fun saveNotes(context: Context, notes: List<TitleNote>) {
        val bounded = notes
            .filter { it.id.isNotBlank() && it.titleId.isNotBlank() }
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_NOTES)
        val array = JSONArray()
        bounded.forEach { note ->
            array.put(
                JSONObject()
                    .put("id", note.id)
                    .put("titleId", note.titleId)
                    .put("episodeId", note.episodeId ?: "")
                    .put("text", note.text.take(4_000))
                    .put("atPositionMs", note.atPositionMs ?: -1L)
                    .put("tags", JSONArray(note.tags.toList()))
                    .put("pinned", note.pinned)
                    .put("createdAtMs", note.createdAtMs)
                    .put("updatedAtMs", note.updatedAtMs)
                    .put("trashedAtMs", note.trashedAtMs ?: -1L),
            )
        }
        prefs(context).edit().putString("title_notes", array.toString()).apply()
    }

    // ---------------------------------------------------------- file « À suivre »
    fun queue(context: Context): WatchQueue =
        prefs(context).getString("watch_queue", null)
            ?.let { WatchQueueCodec.decode(it) }
            ?: WatchQueue()

    fun saveQueue(context: Context, queue: WatchQueue) {
        val bounded = if (queue.entries.size <= MAX_QUEUE) queue else queue.copy(
            entries = queue.entries.take(MAX_QUEUE),
            currentIndex = queue.currentIndex.coerceAtMost(MAX_QUEUE - 1),
        )
        prefs(context).edit().putString("watch_queue", WatchQueueCodec.encode(bounded)).apply()
    }

    /** Ajoute (ou déplace en fin) un titre ; rend vrai s'il était déjà là. */
    fun enqueue(context: Context, entry: QueueEntry): Boolean {
        val current = queue(context)
        val already = current.entries.any { it.titleId == entry.titleId }
        val without = current.entries.filterNot { it.titleId == entry.titleId }
        saveQueue(
            context,
            current.copy(
                entries = without + entry,
                currentIndex = current.currentIndex.coerceAtMost(without.lastIndex),
            ),
        )
        return already
    }

    fun isQueued(context: Context, titleId: String): Boolean =
        queue(context).entries.any { it.titleId == titleId }

    // ---------------------------------------------------------- boîte nouveautés
    fun inbox(context: Context): List<InboxItem> {
        val raw = prefs(context).getString("inbox", null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            InboxItem(
                id = id,
                titleId = o.optString("titleId"),
                title = o.optString("title"),
                episodeLabel = o.optString("episodeLabel").takeIf { it.isNotBlank() },
                arrivedAtMs = o.optLong("arrivedAtMs", 0L),
                state = runCatching { InboxState.valueOf(o.optString("state")) }
                    .getOrDefault(InboxState.UNREAD),
                snoozedUntilMs = o.optLong("snoozedUntilMs", -1L).takeIf { it >= 0L },
                pinned = o.optBoolean("pinned", false),
            )
        }
    }

    fun saveInbox(context: Context, items: List<InboxItem>) {
        val array = JSONArray()
        items.sortedByDescending { it.arrivedAtMs }.take(MAX_INBOX).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("titleId", item.titleId)
                    .put("title", item.title)
                    .put("episodeLabel", item.episodeLabel ?: "")
                    .put("arrivedAtMs", item.arrivedAtMs)
                    .put("state", item.state.name)
                    .put("snoozedUntilMs", item.snoozedUntilMs ?: -1L)
                    .put("pinned", item.pinned),
            )
        }
        prefs(context).edit().putString("inbox", array.toString()).apply()
    }

    // ---------------------------------------------------------- personnes favorites
    fun favoritePeople(context: Context): Set<String> =
        prefs(context).getStringSet("favorite_people", emptySet())?.toSet() ?: emptySet()

    fun setFavoritePerson(context: Context, name: String, favorite: Boolean): Set<String> {
        val key = name.trim()
        if (key.isEmpty()) return favoritePeople(context)
        val next = favoritePeople(context).toMutableSet()
        if (favorite) {
            if (next.size < MAX_PEOPLE) next += key
        } else {
            next -= key
        }
        prefs(context).edit().putStringSet("favorite_people", next).apply()
        return next
    }

    // ---------------------------------------------------------- mémoire de recherche
    /**
     * Fréquence + épinglage de l'historique de recherche, en magasin
     * annexe : le schéma Room existant n'est pas touché (aucune migration,
     * données préservées), la logique frecency existante est branchée.
     */
    fun searchMemory(context: Context, profileId: String): List<SearchBrain.HistoryEntry> {
        val raw = prefs(context).getString("search_memory:$profileId", null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val query = o.optString("query").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SearchBrain.HistoryEntry(
                query = query,
                count = o.optInt("count", 1).coerceAtLeast(1),
                lastAtMs = o.optLong("lastAtMs", 0L),
                pinned = o.optBoolean("pinned", false),
            )
        }
    }

    fun saveSearchMemory(context: Context, profileId: String, entries: List<SearchBrain.HistoryEntry>) {
        val array = JSONArray()
        entries.take(80).forEach { entry ->
            array.put(
                JSONObject()
                    .put("query", entry.query)
                    .put("count", entry.count)
                    .put("lastAtMs", entry.lastAtMs)
                    .put("pinned", entry.pinned),
            )
        }
        prefs(context).edit().putString("search_memory:$profileId", array.toString()).apply()
    }

    fun recordSearch(context: Context, profileId: String, query: String, nowMs: Long) {
        if (query.isBlank()) return
        // Tranche 15 F : incognito du profil, aucune recherche écrite.
        if (!dev.endlesssea.app.max13g.PrivacyGate.shouldRecordSearch(context, profileId)) return
        saveSearchMemory(
            context, profileId,
            SearchBrain.recordHistory(searchMemory(context, profileId), query, nowMs),
        )
    }

    fun setSearchPinned(context: Context, profileId: String, query: String, pinned: Boolean) {
        val entries = searchMemory(context, profileId)
        val exists = entries.any { it.query.equals(query, ignoreCase = true) }
        val next = if (exists) {
            entries.map {
                if (it.query.equals(query, ignoreCase = true)) it.copy(pinned = pinned) else it
            }
        } else {
            entries + SearchBrain.HistoryEntry(query, 1, System.currentTimeMillis(), pinned)
        }
        saveSearchMemory(context, profileId, next)
    }

    fun forgetSearch(context: Context, profileId: String, query: String) {
        saveSearchMemory(
            context, profileId,
            searchMemory(context, profileId).filterNot { it.query.equals(query, ignoreCase = true) },
        )
    }

    // ---------------------------------------------------------- sections personnalisées (accueil)
    fun customSections(context: Context): List<SectionsPersonnalisees.Section> =
        SectionsPersonnalisees.decoderToutes(prefs(context).getString("custom_sections", null))

    fun saveCustomSections(context: Context, sections: List<SectionsPersonnalisees.Section>) {
        prefs(context).edit()
            .putString(
                "custom_sections",
                SectionsPersonnalisees.encoderToutes(sections.take(MAX_SECTIONS)),
            )
            .apply()
    }

    // ---------------------------------------------------------- filtres bibliothèque
    fun libraryFilters(context: Context, profileId: String): LibraryFilterSet =
        LibraryFilterCodec.decode(prefs(context).getString("library_filters:$profileId", null))

    fun saveLibraryFilters(context: Context, profileId: String, filters: LibraryFilterSet) {
        prefs(context).edit()
            .putString("library_filters:$profileId", LibraryFilterCodec.encode(filters))
            .apply()
    }

    data class SavedFilter(val label: String, val filters: LibraryFilterSet)

    fun savedLibraryFilters(context: Context, profileId: String): List<SavedFilter> {
        val raw = prefs(context).getString("library_saved_filters:$profileId", null)
            ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val label = o.optString("label").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            SavedFilter(label, LibraryFilterCodec.decode(o.optString("filters")))
        }
    }

    fun saveSavedLibraryFilters(context: Context, profileId: String, saved: List<SavedFilter>) {
        val array = JSONArray()
        saved.take(MAX_SAVED_FILTERS).forEach { entry ->
            array.put(
                JSONObject()
                    .put("label", entry.label.take(60))
                    .put("filters", LibraryFilterCodec.encode(entry.filters)),
            )
        }
        prefs(context).edit()
            .putString("library_saved_filters:$profileId", array.toString())
            .apply()
    }

    // ---------------------------------------------------------- choix d'écran persistés
    fun bool(context: Context, key: String, default: Boolean = false): Boolean =
        prefs(context).getBoolean("ui:$key", default)

    fun setBool(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean("ui:$key", value).apply()
    }

    fun string(context: Context, key: String, default: String = ""): String =
        prefs(context).getString("ui:$key", default) ?: default

    fun setString(context: Context, key: String, value: String) {
        prefs(context).edit().putString("ui:$key", value.take(200)).apply()
    }
}
