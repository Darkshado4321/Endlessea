package dev.endlesssea.app.tracking

import dev.endlesssea.app.scene.titlesClose
import org.json.JSONObject

data class LocalTitle(
    val anilistId: Int,
    val title: String,
    val episodes: Int?,
    val progress: Int = 0,
    val score: Int = 0,
)

/** Public AniList search used when no tracker account is connected. */
fun parsePublicAniList(body: String): List<LocalTitle> = runCatching {
    val media = JSONObject(body).optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media") ?: return emptyList()
    (0 until media.length()).mapNotNull { index ->
        val row = media.optJSONObject(index) ?: return@mapNotNull null
        val id = row.optInt("id")
        if (id <= 0) return@mapNotNull null
        val titles = row.optJSONObject("title")
        val title = titles?.optString("romaji").orEmpty().ifBlank { titles?.optString("english").orEmpty() }.ifBlank { titles?.optString("native").orEmpty() }
        if (title.isBlank()) return@mapNotNull null
        LocalTitle(id, title, row.optInt("episodes").takeIf { it > 0 })
    }
}.getOrDefault(emptyList())

fun bestPublicMatch(query: String, hits: List<LocalTitle>): LocalTitle? {
    val exact = hits.firstOrNull { titlesClose(query, it.title) && normalize(query) == normalize(it.title) }
    if (exact != null) return exact
    val close = hits.filter { titlesClose(query, it.title) }
    return close.singleOrNull()
}

private fun normalize(raw: String) = raw.lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()

fun anilistScoreRaw(scoreOutOfTen: Int): Int = scoreOutOfTen.coerceIn(1, 10) * 10
