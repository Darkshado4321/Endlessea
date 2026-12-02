package dev.endlesssea.app.tracking

import org.json.JSONArray
import org.json.JSONObject

/** A season of one fiche followed on its own, separate from the fiche-wide link. */
data class SeasonTrack(
    val season: Int,
    val service: String,
    val remoteId: String,
    val title: String = "",
    val progress: Int = 0,
    val total: Int = 0,
    val status: String = "WATCHING",
    /** Empty follows the whole season. "vf" and "vostfr" are separate entries. */
    val lang: String = "",
)

object SeasonTracks {
    fun parse(raw: String?): List<SeasonTrack> = runCatching {
        val array = JSONArray(raw?.takeIf { it.isNotBlank() } ?: "[]")
        buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val season = row.optInt("season")
                val remoteId = row.optString("remoteId")
                val service = row.optString("service")
                if (season <= 0 || remoteId.isBlank() || service.isBlank()) continue
                add(
                    SeasonTrack(
                        season = season,
                        service = service,
                        remoteId = remoteId,
                        title = row.optString("title"),
                        progress = row.optInt("progress"),
                        total = row.optInt("total"),
                        status = row.optString("status").ifBlank { "WATCHING" },
                        lang = row.optString("lang"),
                    ),
                )
            }
        }.distinctBy { it.season to it.lang }
    }.getOrDefault(emptyList())

    fun write(tracks: List<SeasonTrack>): String {
        val array = JSONArray()
        tracks.sortedBy { it.season }.forEach { track ->
            array.put(
                JSONObject()
                    .put("season", track.season)
                    .put("service", track.service)
                    .put("remoteId", track.remoteId)
                    .put("title", track.title)
                    .put("progress", track.progress)
                    .put("total", track.total)
                    .put("status", track.status)
                    .put("lang", track.lang),
            )
        }
        return array.toString()
    }
}
