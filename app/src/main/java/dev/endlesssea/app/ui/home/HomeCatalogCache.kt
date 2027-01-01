package dev.endlesssea.app.ui.home

import android.content.Context
import dev.endlesssea.app.ui.search.SearchItemUi
import org.json.JSONArray
import org.json.JSONObject

/** Last catalogue rows, so lists open without waiting for a radio. */
internal object HomeCatalogCache {
    private const val FILE = "home_rows.json"
    private const val PINS = "home_pins.json"

    internal data class Snapshot(
        val rows: List<HomeRowUi>,
        val savedAtMs: Long,
    )

    fun read(context: Context): List<HomeRowUi> = readSnapshot(context).rows

    fun readSnapshot(context: Context): Snapshot = runCatching {
        val file = context.cacheDir.resolve(FILE)
        if (!file.exists()) return Snapshot(emptyList(), 0L)
        val array = JSONArray(file.readText())
        val rows = buildList {
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                val items = row.optJSONArray("items") ?: JSONArray()
                add(HomeRowUi(
                    title = row.optString("title"),
                    items = (0 until items.length()).mapNotNull { index ->
                        val item = items.optJSONObject(index) ?: return@mapNotNull null
                        SearchItemUi(
                            id = item.optString("id"),
                            title = item.optString("title"),
                            posterUrl = item.optString("poster").ifBlank { null },
                            bannerUrl = item.optString("banner").ifBlank { null },
                            subtitle = item.optString("sub").ifBlank { null },
                        )
                    },
                    sourcePkg = row.optString("pkg"),
                    sourceName = row.optString("name"),
                    iconUrl = row.optString("icon").ifBlank { null },
                    category = row.optString("cat").ifBlank { "main" },
                    snapshotAtMs = row.optLong("savedAt", file.lastModified()).coerceAtLeast(0L),
                ))
            }
        }
        Snapshot(
            rows,
            rows.map { it.snapshotAtMs }.filter { it > 0L }.minOrNull()
                ?: file.lastModified().coerceAtLeast(0L),
        )
    }.getOrDefault(Snapshot(emptyList(), 0L))

    fun write(context: Context, rows: List<HomeRowUi>) {
        val file = context.cacheDir.resolve(FILE)
        if (rows.isEmpty()) {
            runCatching { file.delete() }
            return
        }
        runCatching {
            val array = JSONArray()
            val now = System.currentTimeMillis()
            rows.take(24).forEach { row ->
                val items = JSONArray()
                row.items.take(16).forEach { item ->
                    items.put(JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("poster", item.posterUrl.orEmpty())
                        .put("banner", item.bannerUrl.orEmpty())
                        .put("sub", item.subtitle.orEmpty()))
                }
                array.put(JSONObject()
                    .put("title", row.title)
                    .put("pkg", row.sourcePkg)
                    .put("name", row.sourceName)
                    .put("icon", row.iconUrl.orEmpty())
                    .put("cat", row.category)
                    .put("savedAt", row.snapshotAtMs.takeIf { it > 0L } ?: now)
                    .put("items", items))
            }
            file.writeText(array.toString())
        }
    }

    fun readPins(context: Context): List<SearchItemUi> = runCatching {
        val file = context.filesDir.resolve(PINS)
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id")
            if (id.isBlank()) null else SearchItemUi(
                id = id,
                title = item.optString("title"),
                posterUrl = item.optString("poster").ifBlank { null },
                bannerUrl = item.optString("banner").ifBlank { null },
                subtitle = item.optString("sub").ifBlank { null },
                sourcePkg = item.optString("pkg"),
            )
        }
    }.getOrDefault(emptyList())

    fun writePins(context: Context, items: List<SearchItemUi>) {
        runCatching {
            val array = JSONArray()
            items.distinctBy { it.id }.take(12).forEach { item ->
                array.put(JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("poster", item.posterUrl.orEmpty())
                    .put("banner", item.bannerUrl.orEmpty())
                    .put("sub", item.subtitle.orEmpty())
                    .put("pkg", item.sourcePkg))
            }
            context.filesDir.resolve(PINS).writeText(array.toString())
        }
    }
}
