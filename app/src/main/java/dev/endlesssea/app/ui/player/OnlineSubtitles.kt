package dev.endlesssea.app.ui.player

import dev.endlesssea.app.skip.SkipTarget
import dev.endlesssea.app.skip.cleanPlaybackTitle
import dev.endlesssea.app.tracking.MetadataEnricher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * §sous-titres-en-ligne — recherche multi-sources de sous-titres publics :
 *  1. OpenSubtitles v3 (Stremio addon API, rapide, sans Cloudflare via IMDb ID)
 *  2. Wyzie Subs (sub.wyzie.ru via TMDB / IMDb ID)
 *  3. OpenSubtitles REST (recherche textuelle)
 *  4. Jimaku (anime JP/FR/EN si clé configurée)
 */
data class OnlineSubtitle(
    val name: String,
    val lang: String,
    val downloadUrl: String,
    val format: String,
    val source: String = "OpenSubtitles",
)

object OnlineSubtitles {

    private const val REST_BASE = "https://rest.opensubtitles.org/search"
    private const val STREMIO_OS_BASE = "https://opensubtitles-v3.strem.io/subtitles"
    private const val WYZIE_BASE = "https://sub.wyzie.ru/search"

    private val client by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /** Recherche multi-sources ; [langs] au format ISO 639-2 (« fre,eng » ou « all »). */
    suspend fun search(
        query: String,
        langs: String = "fre,eng",
        jimakuKey: String = "",
        imdbId: String? = null,
        tmdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<OnlineSubtitle> = withContext(Dispatchers.IO) {
        val rawClean = query.trim()
            .replace(Regex("""\.[a-zA-Z0-9]{2,4}$"""), "")
            .replace(Regex("""[._]+"""), " ")
            .trim()
        if (rawClean.isBlank() && imdbId.isNullOrBlank() && tmdbId.isNullOrBlank()) {
            return@withContext emptyList()
        }
        val parsed = SkipTarget.parseSeasonEpisode(query)
        val effSeason = season?.takeIf { it > 0 } ?: parsed.first.takeIf { it > 0 }
        val effEpisode = episode?.takeIf { it > 0 } ?: parsed.second.takeIf { it > 0 }
        val titleOnly = cleanPlaybackTitle(rawClean).ifBlank { rawClean }

        var effImdb = imdbId?.takeIf { it.startsWith("tt") }
        var effTmdb = tmdbId?.takeIf { it.isNotBlank() }
        if ((effImdb == null || effTmdb == null) && titleOnly.length >= 2) {
            val resolved = runCatching {
                MetadataEnricher.resolve(
                    http = client,
                    title = titleOnly,
                    needMediaMeta = false,
                    needEpisodes = false,
                )
            }.getOrNull()
            effImdb = effImdb ?: resolved?.imdbId
            effTmdb = effTmdb ?: resolved?.tmdbId
        }

        val wantedIso2 = when {
            langs.equals("all", true) -> emptySet()
            else -> langs.split(",").mapNotNull { code ->
                when (code.trim().lowercase(Locale.ROOT)) {
                    "fre", "fra", "fr" -> "fr"
                    "eng", "en" -> "en"
                    "jpn", "ja", "jp" -> "ja"
                    "spa", "es" -> "es"
                    else -> code.trim().take(2).takeIf { it.isNotBlank() }
                }
            }.toSet()
        }

        coroutineScope {
            val stremioJob = async { stremioOpenSubtitles(effImdb, effSeason, effEpisode, wantedIso2) }
            val wyzieJob = async { wyzie(effTmdb ?: effImdb, effSeason, effEpisode, wantedIso2) }
            val restJob = async { openSubtitlesRest(titleOnly, effSeason, effEpisode, langs) }
            val jimakuJob = async { jimaku(titleOnly, jimakuKey) }

            val combined = stremioJob.await() + wyzieJob.await() + restJob.await() + jimakuJob.await()
            combined
                .distinctBy { it.downloadUrl.trim() }
                .sortedWith(
                    compareBy<OnlineSubtitle> { langPriority(it.lang) }
                        .thenBy { sourcePriority(it.source) },
                )
        }
    }

    private fun stremioOpenSubtitles(
        imdbId: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
    ): List<OnlineSubtitle> {
        if (imdbId.isNullOrBlank()) return emptyList()
        val path = if (episode != null && episode > 0) {
            "series/$imdbId:${season ?: 1}:$episode.json"
        } else {
            "movie/$imdbId.json"
        }
        val body = getText("$STREMIO_OS_BASE/$path") ?: return emptyList()
        return runCatching {
            val arr = JSONObject(body).optJSONArray("subtitles") ?: return emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), 40)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url")
                    if (!url.startsWith("http")) continue
                    val rawLang = o.optString("lang").lowercase(Locale.ROOT)
                    val iso2 = normalizeIso2(rawLang)
                    if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) continue
                    val label = o.optString("SubFileName")
                        .ifBlank { o.optString("id") }
                        .ifBlank { "OpenSubtitles ${iso2.uppercase(Locale.ROOT)}" }
                    add(
                        OnlineSubtitle(
                            name = label,
                            lang = displayLang(iso2, rawLang),
                            downloadUrl = url,
                            format = url.substringAfterLast('.').substringBefore('?')
                                .lowercase(Locale.ROOT).takeIf { it in setOf("srt", "vtt", "ass", "ssa") } ?: "srt",
                            source = "OpenSubtitles v3",
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun wyzie(
        id: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
    ): List<OnlineSubtitle> {
        if (id.isNullOrBlank()) return emptyList()
        val url = buildString {
            append("$WYZIE_BASE?id=").append(URLEncoder.encode(id, "UTF-8"))
            if (season != null && season > 0) append("&season=$season")
            if (episode != null && episode > 0) append("&episode=$episode")
        }
        val body = getText(url) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until minOf(arr.length(), 30)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val dl = o.optString("url")
                    if (!dl.startsWith("http")) continue
                    val rawLang = o.optString("language").ifBlank { o.optString("display") }
                    val iso2 = normalizeIso2(rawLang)
                    if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) continue
                    val format = o.optString("format").lowercase(Locale.ROOT)
                        .takeIf { it in setOf("srt", "vtt", "ass", "ssa") } ?: "srt"
                    val name = o.optString("release").ifBlank { o.optString("display") }
                        .ifBlank { "Wyzie $iso2" }
                    add(
                        OnlineSubtitle(
                            name = name,
                            lang = displayLang(iso2, rawLang),
                            downloadUrl = dl,
                            format = format,
                            source = "Wyzie",
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun openSubtitlesRest(
        title: String,
        season: Int?,
        episode: Int?,
        langs: String,
    ): List<OnlineSubtitle> {
        if (title.isBlank()) return emptyList()
        val langPart = if (langs.equals("all", true) || langs.isBlank()) "" else "/sublanguageid-$langs"
        val epPart = buildString {
            if (season != null && season > 0) append("/season-$season")
            if (episode != null && episode > 0) append("/episode-$episode")
        }
        val url = "$REST_BASE/query-${URLEncoder.encode(title, "UTF-8").replace("+", "%20")}$epPart$langPart"
        val body = getText(url, "TemporaryUserAgent") ?: return emptyList()
        return runCatching {
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until minOf(arr.length(), 30)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val link = o.optString("SubDownloadLink")
                    if (link.isBlank()) continue
                    add(
                        OnlineSubtitle(
                            name = o.optString("SubFileName").ifBlank { "Sous-titre" },
                            lang = o.optString("LanguageName").ifBlank { o.optString("SubLanguageID") },
                            downloadUrl = link,
                            format = o.optString("SubFormat").ifBlank { "srt" },
                            source = "OpenSubtitles",
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun jimaku(query: String, key: String): List<OnlineSubtitle> {
        if (key.isBlank() || query.isBlank()) return emptyList()
        return runCatching {
            fun getAuth(url: String) = client.newCall(
                okhttp3.Request.Builder().url(url).header("Authorization", key).header("Accept", "application/json").build(),
            ).execute().use { response -> if (!response.isSuccessful) null else response.body?.string() }
            val search = getAuth("https://jimaku.cc/api/entries/search?query=" + URLEncoder.encode(query, "UTF-8"))
                ?: return@runCatching emptyList()
            val entries = JSONArray(search)
            (0 until minOf(entries.length(), 3)).flatMap { index ->
                val id = entries.optJSONObject(index)?.optInt("id") ?: return@flatMap emptyList()
                val body = getAuth("https://jimaku.cc/api/entries/$id/files") ?: return@flatMap emptyList()
                val arr = JSONArray(body)
                (0 until minOf(arr.length(), 6)).mapNotNull { fileIndex ->
                    val file = arr.optJSONObject(fileIndex) ?: return@mapNotNull null
                    val url = file.optString("url").ifBlank { file.optString("downloadUrl") }
                    if (!url.startsWith("https://")) return@mapNotNull null
                    OnlineSubtitle(
                        name = file.optString("name").ifBlank { "Jimaku" },
                        lang = "Japonais / Anime",
                        downloadUrl = url,
                        format = url.substringAfterLast('.').substringBefore('?')
                            .lowercase(Locale.ROOT).takeIf { it in setOf("srt", "vtt", "ass", "ssa") } ?: "srt",
                        source = "Jimaku",
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Télécharge (et dézippe si GZIP réel, nettoie BOM/HTML) un sous-titre dans le cache ; renvoie l'URI. */
    suspend fun download(
        context: android.content.Context,
        sub: OnlineSubtitle,
    ): String? = withContext(Dispatchers.IO) {
        repeat(2) { attempt ->
            val result = runCatching {
                val req = okhttp3.Request.Builder()
                    .url(sub.downloadUrl)
                    .header("User-Agent", "TemporaryUserAgent")
                    .header("Accept", "*/*")
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching null
                    val rawStream = r.body?.byteStream() ?: return@runCatching null
                    val buffered = BufferedInputStream(rawStream, 8192)
                    buffered.mark(4)
                    val b0 = buffered.read()
                    val b1 = buffered.read()
                    buffered.reset()
                    val isGzip = (b0 == 0x1F && b1 == 0x8B)
                    val decodedBytes = if (isGzip) {
                        GZIPInputStream(buffered).use { it.readBytes() }
                    } else {
                        buffered.readBytes()
                    }
                    if (decodedBytes.isEmpty() || decodedBytes.size > 16 * 1024 * 1024) return@runCatching null
                    val text = decodedBytes.toString(Charsets.UTF_8)
                        .trimStart('\uFEFF')
                    val probe = text.trimStart().take(64).lowercase(Locale.ROOT)
                    if (probe.startsWith("<!doctype html") || probe.startsWith("<html")) {
                        return@runCatching null
                    }
                    val safeExt = sub.format.lowercase(Locale.ROOT)
                        .takeIf { it in setOf("srt", "vtt", "ass", "ssa", "ttml") } ?: "srt"
                    val dir = File(context.cacheDir, "subs").apply { mkdirs() }
                    val out = File(dir, "sub_${System.currentTimeMillis()}.$safeExt")
                    out.writeText(text, Charsets.UTF_8)
                    if (out.length() <= 0) null else android.net.Uri.fromFile(out).toString()
                }
            }.getOrNull()
            if (result != null) return@withContext result
            if (attempt == 0) kotlinx.coroutines.delay(200)
        }
        null
    }

    private fun getText(url: String, ua: String = "EndlessSea/2.0"): String? = runCatching {
        val req = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "application/json, */*")
            .build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) null else r.body?.string()
        }
    }.getOrNull()

    private fun normalizeIso2(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "fre", "fra", "fr", "french", "français" -> "fr"
        "eng", "en", "english", "anglais" -> "en"
        "jpn", "ja", "jp", "japanese", "japonais" -> "ja"
        "spa", "es", "spanish", "espagnol" -> "es"
        else -> raw.trim().take(2).lowercase(Locale.ROOT)
    }

    private fun displayLang(iso2: String, raw: String): String = when (iso2) {
        "fr" -> "Français"
        "en" -> "Anglais"
        "ja" -> "Japonais"
        "es" -> "Espagnol"
        else -> raw.replaceFirstChar { it.uppercase() }.ifBlank { "Inconnu" }
    }

    private fun langPriority(lang: String): Int = when {
        lang.contains("fr", true) -> 0
        lang.contains("en", true) || lang.contains("angl", true) -> 1
        lang.contains("jap", true) || lang.contains("jimaku", true) -> 2
        else -> 3
    }

    private fun sourcePriority(source: String): Int = when (source) {
        "OpenSubtitles v3" -> 0
        "Wyzie" -> 1
        "Jimaku" -> 2
        else -> 3
    }
}
