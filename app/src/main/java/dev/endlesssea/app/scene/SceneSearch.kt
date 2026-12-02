package dev.endlesssea.app.scene

import org.json.JSONObject

data class SceneHit(
    val title: String,
    val anilistId: Int?,
    val episode: Int?,
    val fromSec: Double,
    val toSec: Double,
    val similarity: Double,
    val imageUrl: String?,
    val adult: Boolean,
)

/** Parses a trace.moe JSON body. A missing or odd payload yields an empty list, never a guessed title. */
fun parseSceneSearch(body: String): List<SceneHit> = runCatching {
    val root = JSONObject(body)
    val error = root.optString("error").takeIf { it.isNotBlank() }
    if (error != null) error(error)
    val rows = root.optJSONArray("result") ?: return emptyList()
    buildList {
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val anilist = row.opt("anilist")
            val media = anilist as? JSONObject
            val title = media?.optJSONObject("title")?.let { titles ->
                titles.optString("romaji").ifBlank { titles.optString("english") }.ifBlank { titles.optString("native") }
            }.orEmpty().ifBlank { row.optString("filename").substringBeforeLast('.') }
            if (title.isBlank()) continue
            add(
                SceneHit(
                    title = title,
                    anilistId = media?.optInt("id")?.takeIf { it > 0 } ?: (anilist as? Number)?.toInt()?.takeIf { it > 0 },
                    episode = row.opt("episode")?.let { value ->
                        when (value) { is Number -> value.toInt(); is String -> value.toIntOrNull(); else -> null }
                    }?.takeIf { it > 0 },
                    fromSec = row.optDouble("from", 0.0).coerceAtLeast(0.0),
                    toSec = row.optDouble("to", 0.0).coerceAtLeast(0.0),
                    similarity = row.optDouble("similarity", 0.0).coerceIn(0.0, 1.0),
                    imageUrl = row.optString("image").takeIf { it.startsWith("https://") },
                    adult = media?.optBoolean("isAdult") == true,
                ),
            )
        }
    }.sortedByDescending { it.similarity }
}.getOrElse { throw IllegalStateException(it.message ?: "Réponse de recherche par image illisible") }

fun sceneClock(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
