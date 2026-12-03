package dev.endlesssea.app.ui.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

data class LyricsTrack(
    val title: String,
    val artist: String,
    val syncedLines: List<LyricLine>,
    val plainLyrics: String,
)

/**
 * LRCLIB client (lrclib.net) fetching synced LRC & plain lyrics without requiring an API key.
 */
object LrclibClient {

    private val client by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun search(query: String, artist: String = ""): List<LyricsTrack> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val url = buildString {
            append("https://lrclib.net/api/search?q=").append(URLEncoder.encode(clean, "UTF-8"))
            if (artist.isNotBlank()) append("&artist_name=").append(URLEncoder.encode(artist.trim(), "UTF-8"))
        }
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()

        runCatching {
            val arr = JSONArray(body)
            (0 until minOf(arr.length(), 15)).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val syncedRaw = o.optString("syncedLyrics").takeUnless { it == "null" }.orEmpty()
                val plainRaw = o.optString("plainLyrics").takeUnless { it == "null" }.orEmpty()
                val parsed = parseLrc(syncedRaw)
                if (parsed.isEmpty() && plainRaw.isBlank()) return@mapNotNull null
                LyricsTrack(
                    title = o.optString("trackName").ifBlank { clean },
                    artist = o.optString("artistName"),
                    syncedLines = parsed,
                    plainLyrics = plainRaw,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun parseLrc(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val rx = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        return lrc.lines().mapNotNull { line ->
            val m = rx.find(line.trim()) ?: return@mapNotNull null
            val min = m.groupValues[1].toLongOrNull() ?: 0L
            val sec = m.groupValues[2].toLongOrNull() ?: 0L
            val fracRaw = m.groupValues[3]
            val ms = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val text = m.groupValues[4].trim()
            if (text.isBlank()) null else LyricLine(min * 60_000L + sec * 1000L + ms, text)
        }.sortedBy { it.timestampMs }
    }
}
