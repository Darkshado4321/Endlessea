package dev.endlesssea.app.tracking

import org.json.JSONArray
import org.json.JSONObject

/** Trailer and openings/endings kept on the fiche, including a local folder. */
object StoredTitleExtras {
    fun readThemes(raw: String?): List<ThemeSong> = runCatching {
        val array = JSONArray(raw?.takeIf { it.isNotBlank() && it != "[]" } ?: return emptyList())
        buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val title = row.optString("title")
                val url = row.optString("videoUrl").takeIf { it.startsWith("http") }
                val qualities = row.optJSONArray("qualities")?.let { videos ->
                    buildList {
                        for (videoIndex in 0 until videos.length()) {
                            val video = videos.optJSONObject(videoIndex) ?: continue
                            val videoUrl = video.optString("url").takeIf { it.startsWith("http") } ?: continue
                            add(ThemeVideo(video.optString("label").ifBlank { "Lecture" }, videoUrl))
                        }
                    }
                }.orEmpty()
                if (title.isBlank() && url == null && qualities.isEmpty()) continue
                add(
                    ThemeSong(
                        kind = row.optString("kind").ifBlank { "OP" },
                        sequence = row.optInt("sequence").takeIf { it > 0 },
                        title = title.ifBlank { row.optString("kind").ifBlank { "Générique" } },
                        videoUrl = url,
                        artist = row.optString("artist").takeIf { it.isNotBlank() },
                        qualities = qualities,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    fun encode(themes: List<ThemeSong>): String {
        val array = JSONArray()
        themes.take(24).forEach { song ->
            val videos = JSONArray()
            song.qualities.take(6).forEach { video ->
                if (video.url.startsWith("http")) {
                    videos.put(JSONObject().put("label", video.label).put("url", video.url))
                }
            }
            array.put(
                JSONObject()
                    .put("kind", song.kind)
                    .put("sequence", song.sequence ?: 0)
                    .put("title", song.title)
                    .put("videoUrl", song.videoUrl.orEmpty())
                    .put("artist", song.artist.orEmpty())
                    .put("qualities", videos),
            )
        }
        return array.toString()
    }
}
