package dev.endlesssea.app.ui.player

import dev.endlesssea.app.skip.SkipTarget
import dev.endlesssea.app.skip.cleanPlaybackTitle
import dev.endlesssea.app.tracking.MetadataEnricher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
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
 *  1. OpenSubtitles v3 (Stremio addon API)
 *  2. Wyzie Subs (sub.wyzie.io + repli .ru + clé + filtre AI)
 *  3. OpenSubtitles REST (recherche textuelle + REST v1 avec clé API)
 *  4. SubDL v1 (clé API optionnelle)
 *  5. SubSource v1 (clé API optionnelle)
 *  6. BetaSeries (clé API optionnelle)
 *  7. Jimaku (anime JP/FR/EN)
 *  8. Addons Stremio personnalisés
 */
data class OnlineSubtitle(
    val name: String,
    val lang: String,
    val downloadUrl: String,
    val format: String,
    val source: String = "OpenSubtitles",
    val isAiTranslated: Boolean = false,
    val encodingDetected: String? = null,
)

data class SubtitleSearchOutcome(
    val results: List<OnlineSubtitle>,
    val errorsByProvider: Map<String, String> = emptyMap(),
)

data class OnlineSubtitleKeys(
    val wyzieKey: String = "",
    val includeAiSubtitles: Boolean = true,
    val openSubtitlesApiKey: String = "",
    val subdlApiKey: String = "",
    val subsourceApiKey: String = "",
    val betaSeriesApiKey: String = "",
    val jimakuKey: String = "",
    val customStremioAddons: List<String> = emptyList(),
)

object OnlineSubtitles {

    private const val REST_BASE = "https://rest.opensubtitles.org/search"
    private const val OS_API_V1_BASE = "https://api.opensubtitles.com/api/v1"
    private const val STREMIO_OS_BASE = "https://opensubtitles-v3.strem.io/subtitles"
    private const val WYZIE_IO_BASE = "https://sub.wyzie.io/search"
    private const val WYZIE_RU_BASE = "https://sub.wyzie.ru/search"

    private val client by lazy {
        dev.endlesssea.core.net.HttpClients.baseBuilder()
            .callTimeout(12, TimeUnit.SECONDS)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    suspend fun search(
        query: String,
        langs: String = "fre,eng",
        jimakuKey: String = "",
        imdbId: String? = null,
        tmdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): List<OnlineSubtitle> = searchDetailed(
        query = query,
        langs = langs,
        keys = OnlineSubtitleKeys(jimakuKey = jimakuKey),
        imdbId = imdbId,
        tmdbId = tmdbId,
        season = season,
        episode = episode,
    ).results

    suspend fun searchDetailed(
        query: String,
        langs: String = "fre,eng",
        keys: OnlineSubtitleKeys = OnlineSubtitleKeys(),
        imdbId: String? = null,
        tmdbId: String? = null,
        season: Int? = null,
        episode: Int? = null,
    ): SubtitleSearchOutcome = withContext(Dispatchers.IO) {
        val rawClean = query.trim()
            .replace(Regex("""\.[a-zA-Z0-9]{2,4}$"""), "")
            .replace(Regex("""[._]+"""), " ")
            .trim()
        if (rawClean.isBlank() && imdbId.isNullOrBlank() && tmdbId.isNullOrBlank()) {
            return@withContext SubtitleSearchOutcome(emptyList())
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
                    "deu", "ger", "de" -> "de"
                    "ita", "it" -> "it"
                    "por", "pt" -> "pt"
                    else -> code.trim().take(2).takeIf { it.isNotBlank() }
                }
            }.toSet()
        }

        val errors = java.util.concurrent.ConcurrentHashMap<String, String>()

        suspend fun guarded(provider: String, block: () -> List<OnlineSubtitle>): List<OnlineSubtitle> =
            runCatching { block() }.getOrElse { e ->
                errors[provider] = e.message?.take(120) ?: "Indisponible"
                emptyList()
            }

        coroutineScope {
            val stremioJob = async { guarded("OpenSubtitles v3") { stremioOpenSubtitles(STREMIO_OS_BASE, effImdb, effSeason, effEpisode, wantedIso2, "OpenSubtitles v3") } }
            val wyzieJob = async { guarded("Wyzie") { wyzie(effTmdb ?: effImdb, effSeason, effEpisode, wantedIso2, keys.wyzieKey, keys.includeAiSubtitles) } }
            val osV1Job = async { guarded("OpenSubtitles REST v1") { openSubtitlesV1(titleOnly, effImdb, effSeason, effEpisode, wantedIso2, keys.openSubtitlesApiKey) } }
            val restJob = async { guarded("OpenSubtitles") { openSubtitlesRest(titleOnly, effSeason, effEpisode, langs) } }
            val subdlJob = async { guarded("SubDL") { subDl(titleOnly, effImdb, effTmdb, effSeason, effEpisode, wantedIso2, keys.subdlApiKey) } }
            val subsourceJob = async { guarded("SubSource") { subSource(titleOnly, effImdb, effSeason, effEpisode, wantedIso2, keys.subsourceApiKey) } }
            val betaJob = async { guarded("BetaSeries") { betaSeries(titleOnly, effSeason, effEpisode, wantedIso2, keys.betaSeriesApiKey) } }
            val jimakuJob = async { guarded("Jimaku") { jimaku(titleOnly, keys.jimakuKey) } }
            val customJobs = keys.customStremioAddons.filter { it.startsWith("http") }.take(4).mapIndexed { idx, base ->
                async {
                    guarded("Addon ${idx + 1}") {
                        val clean = base.removeSuffix("/manifest.json").trimEnd('/') + "/subtitles"
                        stremioOpenSubtitles(clean, effImdb, effSeason, effEpisode, wantedIso2, "Addon ${idx + 1}")
                    }
                }
            }

            val combined = stremioJob.await() + wyzieJob.await() + osV1Job.await() + restJob.await() +
                subdlJob.await() + subsourceJob.await() + betaJob.await() + jimakuJob.await() +
                customJobs.flatMap { it.await() }

            val sorted = combined
                .filter { keys.includeAiSubtitles || !it.isAiTranslated }
                .distinctBy { it.downloadUrl.trim() }
                .sortedWith(
                    compareBy<OnlineSubtitle> { langPriority(it.lang) }
                        .thenBy { sourcePriority(it.source) },
                )
            SubtitleSearchOutcome(sorted, errors.toMap())
        }
    }

    private fun stremioOpenSubtitles(
        base: String,
        imdbId: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        sourceLabel: String,
    ): List<OnlineSubtitle> {
        if (imdbId.isNullOrBlank()) return emptyList()
        val path = if (episode != null && episode > 0) {
            "series/$imdbId:${season ?: 1}:$episode.json"
        } else {
            "movie/$imdbId.json"
        }
        val body = getTextOrThrow("$base/$path")
        val arr = JSONObject(body).optJSONArray("subtitles") ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), 40)) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                if (!url.startsWith("http")) continue
                val rawLang = o.optString("lang").lowercase(Locale.ROOT)
                val iso2 = normalizeIso2(rawLang)
                if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) continue
                // L'addon Stremio ne renvoie presque jamais « SubFileName » : il n'a
                // qu'un « id » NUMÉRIQUE. L'afficher tel quel donnait une liste de
                // chiffres illisible. On préfère, dans l'ordre : le vrai nom de
                // fichier, puis le nom de fichier déduit de l'URL, puis un libellé
                // « Langue · source ». L'id n'est jamais montré.
                val fromUrl = url.substringAfterLast('/').substringBefore('?')
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .replace('.', ' ')
                    .trim()
                    .takeIf { it.length in 3..90 && it.any { c -> c.isLetter() } }
                val label = o.optString("SubFileName")
                    .ifBlank { fromUrl.orEmpty() }
                    .ifBlank { "${displayLang(iso2, rawLang)} · $sourceLabel" }
                add(
                    OnlineSubtitle(
                        name = label,
                        lang = displayLang(iso2, rawLang),
                        downloadUrl = url,
                        format = url.substringAfterLast('.').substringBefore('?')
                            .lowercase(Locale.ROOT).takeIf { it in setOf("srt", "vtt", "ass", "ssa") } ?: "srt",
                        source = sourceLabel,
                    ),
                )
            }
        }
    }

    private fun wyzie(
        id: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        apiKey: String,
        includeAi: Boolean,
    ): List<OnlineSubtitle> {
        if (id.isNullOrBlank()) return emptyList()
        fun buildUrl(base: String) = buildString {
            append("$base?id=").append(URLEncoder.encode(id, "UTF-8"))
            if (season != null && season > 0) append("&season=$season")
            if (episode != null && episode > 0) append("&episode=$episode")
            if (apiKey.isNotBlank()) append("&key=").append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
        }
        val body = runCatching { getTextOrThrow(buildUrl(WYZIE_IO_BASE)) }
            .getOrElse { getTextOrThrow(buildUrl(WYZIE_RU_BASE)) }
        val arr = JSONArray(body)
        return buildList {
            for (i in 0 until minOf(arr.length(), 30)) {
                val o = arr.optJSONObject(i) ?: continue
                val dl = o.optString("url")
                if (!dl.startsWith("http")) continue
                val rawLang = o.optString("language").ifBlank { o.optString("display") }
                val iso2 = normalizeIso2(rawLang)
                if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) continue
                val ai = o.optBoolean("isHearingImpaired", false).let {
                    o.optBoolean("isAi", false) || o.optString("source").contains("ai", true)
                }
                if (!includeAi && ai) continue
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
                        isAiTranslated = ai,
                    ),
                )
            }
        }
    }

    private fun openSubtitlesV1(
        title: String,
        imdbId: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        apiKey: String,
    ): List<OnlineSubtitle> {
        if (apiKey.isBlank()) return emptyList()
        val url = buildString {
            append("$OS_API_V1_BASE/subtitles?")
            if (!imdbId.isNullOrBlank()) append("imdb_id=").append(imdbId.removePrefix("tt"))
            else append("query=").append(URLEncoder.encode(title, "UTF-8"))
            if (season != null && season > 0) append("&season_number=$season")
            if (episode != null && episode > 0) append("&episode_number=$episode")
            if (wantedIso2.isNotEmpty()) append("&languages=").append(wantedIso2.joinToString(","))
        }
        val req = okhttp3.Request.Builder().url(url)
            .header("Api-Key", apiKey.trim())
            .header("User-Agent", "EndlessSea/2.0")
            .header("Accept", "application/json")
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
        return (0 until minOf(data.length(), 20)).mapNotNull { i ->
            val attr = data.optJSONObject(i)?.optJSONObject("attributes") ?: return@mapNotNull null
            val files = attr.optJSONArray("files") ?: return@mapNotNull null
            val fileId = files.optJSONObject(0)?.optLong("file_id")?.takeIf { it > 0 } ?: return@mapNotNull null
            val fileName = files.optJSONObject(0)?.optString("file_name").orEmpty().ifBlank { attr.optString("release") }
            val rawLang = attr.optString("language")
            val dlPayload = JSONObject().put("file_id", fileId).toString()
            val dlReq = okhttp3.Request.Builder()
                .url("$OS_API_V1_BASE/download")
                .header("Api-Key", apiKey.trim())
                .header("User-Agent", "EndlessSea/2.0")
                .post(dlPayload.toRequestBody("application/json".toMediaType()))
                .build()
            val link = runCatching {
                client.newCall(dlReq).execute().use { r ->
                    if (!r.isSuccessful) "" else JSONObject(r.body?.string().orEmpty()).optString("link")
                }
            }.getOrDefault("")
            if (!link.startsWith("http")) return@mapNotNull null
            OnlineSubtitle(
                name = fileName.ifBlank { "OpenSubtitles" },
                lang = displayLang(normalizeIso2(rawLang), rawLang),
                downloadUrl = link,
                format = fileName.substringAfterLast('.', "srt").lowercase().takeIf { it in setOf("srt", "vtt", "ass", "ssa") } ?: "srt",
                source = "OpenSubtitles v1",
                isAiTranslated = attr.optBoolean("ai_translated", false) || attr.optBoolean("machine_translated", false),
            )
        }
    }

    private fun subDl(
        title: String,
        imdbId: String?,
        tmdbId: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        apiKey: String,
    ): List<OnlineSubtitle> {
        if (apiKey.isBlank()) return emptyList()
        val url = buildString {
            append("https://api.subdl.com/api/v1/subtitles?api_key=").append(URLEncoder.encode(apiKey.trim(), "UTF-8"))
            if (!imdbId.isNullOrBlank()) append("&imdb_id=$imdbId")
            else if (!tmdbId.isNullOrBlank()) append("&tmdb_id=$tmdbId")
            else append("&film_name=").append(URLEncoder.encode(title, "UTF-8"))
            if (season != null && season > 0) append("&season_number=$season")
            if (episode != null && episode > 0) append("&episode_number=$episode")
            if (wantedIso2.isNotEmpty()) append("&languages=").append(wantedIso2.joinToString(",") { it.uppercase() })
        }
        val body = getTextOrThrow(url)
        val arr = JSONObject(body).optJSONArray("subtitles") ?: return emptyList()
        return (0 until minOf(arr.length(), 25)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val rawUrl = o.optString("url")
            val dl = if (rawUrl.startsWith("http")) rawUrl else "https://dl.subdl.com$rawUrl"
            val rawLang = o.optString("language")
            OnlineSubtitle(
                name = o.optString("release_name").ifBlank { o.optString("name") }.ifBlank { "SubDL" },
                lang = displayLang(normalizeIso2(rawLang), rawLang),
                downloadUrl = dl,
                format = "srt",
                source = "SubDL",
            )
        }
    }

    private fun subSource(
        title: String,
        imdbId: String?,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        apiKey: String,
    ): List<OnlineSubtitle> {
        if (apiKey.isBlank()) return emptyList()
        val q = imdbId ?: title
        val url = buildString {
            append("https://api.subsource.net/api/v1/subtitles/search?q=").append(URLEncoder.encode(q, "UTF-8"))
            if (season != null && season > 0) append("&season=$season")
            if (episode != null && episode > 0) append("&episode=$episode")
        }
        val req = okhttp3.Request.Builder().url(url)
            .header("X-API-Key", apiKey.trim())
            .header("Accept", "application/json")
            .build()
        val body = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            res.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONArray("data") ?: return emptyList()
        return (0 until minOf(arr.length(), 20)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val dl = o.optString("downloadUrl").ifBlank { o.optString("link") }
            if (!dl.startsWith("http")) return@mapNotNull null
            val rawLang = o.optString("language")
            val iso2 = normalizeIso2(rawLang)
            if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) return@mapNotNull null
            OnlineSubtitle(
                name = o.optString("releaseName").ifBlank { o.optString("title") }.ifBlank { "SubSource" },
                lang = displayLang(iso2, rawLang),
                downloadUrl = dl,
                format = "srt",
                source = "SubSource",
            )
        }
    }

    private fun betaSeries(
        title: String,
        season: Int?,
        episode: Int?,
        wantedIso2: Set<String>,
        apiKey: String,
    ): List<OnlineSubtitle> {
        if (apiKey.isBlank() || title.isBlank()) return emptyList()
        val searchUrl = "https://api.betaseries.com/shows/search?title=" + URLEncoder.encode(title, "UTF-8")
        val showReq = okhttp3.Request.Builder().url(searchUrl).header("X-BetaSeries-Key", apiKey.trim()).build()
        val showBody = client.newCall(showReq).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
        val showId = JSONObject(showBody).optJSONArray("shows")?.optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }
            ?: return emptyList()
        val epUrl = buildString {
            append("https://api.betaseries.com/subtitles/show?id=$showId")
            if (season != null && season > 0) append("&season=$season")
            if (episode != null && episode > 0) append("&episode=$episode")
        }
        val subReq = okhttp3.Request.Builder().url(epUrl).header("X-BetaSeries-Key", apiKey.trim()).build()
        val subBody = client.newCall(subReq).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
        val arr = JSONObject(subBody).optJSONArray("subtitles") ?: return emptyList()
        return (0 until minOf(arr.length(), 20)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val dl = o.optString("url")
            if (!dl.startsWith("http")) return@mapNotNull null
            val rawLang = o.optString("language")
            val iso2 = normalizeIso2(rawLang)
            if (wantedIso2.isNotEmpty() && iso2 !in wantedIso2) return@mapNotNull null
            OnlineSubtitle(
                name = o.optString("file").ifBlank { "BetaSeries" },
                lang = displayLang(iso2, rawLang),
                downloadUrl = dl,
                format = "srt",
                source = "BetaSeries",
            )
        }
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
        val body = getTextOrThrow(url, "TemporaryUserAgent")
        val arr = JSONArray(body)
        return buildList {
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
    }

    private fun jimaku(query: String, key: String): List<OnlineSubtitle> {
        if (key.isBlank() || query.isBlank()) return emptyList()
        fun getAuth(url: String) = client.newCall(
            okhttp3.Request.Builder().url(url).header("Authorization", key).header("Accept", "application/json").build(),
        ).execute().use { response ->
            if (!response.isSuccessful) error("Jimaku HTTP ${response.code}")
            response.body?.string().orEmpty()
        }
        val search = getAuth("https://jimaku.cc/api/entries/search?query=" + URLEncoder.encode(query, "UTF-8"))
        val entries = JSONArray(search)
        return (0 until minOf(entries.length(), 3)).flatMap { index ->
            val id = entries.optJSONObject(index)?.optInt("id") ?: return@flatMap emptyList()
            val body = getAuth("https://jimaku.cc/api/entries/$id/files")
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
    }

    /** Télécharge (dézippe si GZIP, détecte l'encodage non-UTF8, nettoie BOM/HTML) dans le cache ; renvoie l'URI. */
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
                    val text = dev.endlesssea.core.subtitle.SubtitleEncodingDetector.decode(decodedBytes).text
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

    private fun getTextOrThrow(url: String, ua: String = "EndlessSea/2.0"): String {
        val req = okhttp3.Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "application/json, */*")
            .build()
        return client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
    }

    private fun normalizeIso2(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "fre", "fra", "fr", "french", "français" -> "fr"
        "eng", "en", "english", "anglais" -> "en"
        "jpn", "ja", "jp", "japanese", "japonais" -> "ja"
        "spa", "es", "spanish", "espagnol" -> "es"
        "deu", "ger", "de", "german", "allemand" -> "de"
        "ita", "it", "italian", "italien" -> "it"
        "por", "pt", "portuguese", "portugais" -> "pt"
        else -> raw.trim().take(2).lowercase(Locale.ROOT)
    }

    private fun displayLang(iso2: String, raw: String): String = when (iso2) {
        "fr" -> "Français"
        "en" -> "Anglais"
        "ja" -> "Japonais"
        "es" -> "Espagnol"
        "de" -> "Allemand"
        "it" -> "Italien"
        "pt" -> "Portugais"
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
        "OpenSubtitles v1" -> 2
        "SubDL" -> 3
        "SubSource" -> 4
        "Jimaku" -> 5
        "BetaSeries" -> 6
        else -> 7
    }
}
