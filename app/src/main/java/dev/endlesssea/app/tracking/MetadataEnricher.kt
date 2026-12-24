package dev.endlesssea.app.tracking

import dev.endlesssea.extensions.api.model.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

data class PublicMediaMetadata(
    val anilistId: Int? = null,
    val malId: Int? = null,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val tvdbId: String? = null,
    val title: String? = null,
    val synopsis: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val rating: Float? = null,
    val trailerUrl: String? = null,
    val episodes: List<CatalogEpisode> = emptyList(),
)

/**
 * Enrichissement public multi-sources (sans compte requis) :
 *  1. AniList GraphQL public (affiche HD, bannière, synopsis, genres, note, trailer, idMal)
 *  2. AniZip mappings (pont AniList/MAL <-> IMDb/TMDB/TVDB + catalogue d'épisodes avec vignettes)
 *  3. Kitsu & Jikan v4 en repli quand AniList ne retourne rien ou pour les synopsis/épisodes.
 */
object MetadataEnricher {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val UA = "EndlessSea/2.0 (+https://github.com/Darkshado4321/Endlessea)"
    private const val CACHE_TTL_MS = 15L * 60L * 1000L

    private data class CachedMeta(val meta: PublicMediaMetadata, val timestamp: Long)
    private val resolveCache = java.util.concurrent.ConcurrentHashMap<String, CachedMeta>()

    suspend fun resolve(
        http: OkHttpClient,
        title: String,
        existingIds: Map<String, String> = emptyMap(),
        needMediaMeta: Boolean = true,
        needEpisodes: Boolean = true,
    ): PublicMediaMetadata? = withContext(Dispatchers.IO) {
        val cleanTitle = dev.endlesssea.app.skip.cleanPlaybackTitle(title).ifBlank { title.trim() }
        val cacheKey = "${cleanTitle.lowercase()}|${existingIds["anilist"]}|${existingIds["mal"]}|${existingIds["imdb"]}|$needMediaMeta|$needEpisodes"
        val now = System.currentTimeMillis()
        resolveCache[cacheKey]?.takeIf { now - it.timestamp < CACHE_TTL_MS }?.let { cached ->
            return@withContext cached.meta
        }
        var anilistId = existingIds["anilist"]?.toIntOrNull()
            ?: existingIds["anilist_id"]?.toIntOrNull()
        var malId = existingIds["mal"]?.toIntOrNull()
            ?: existingIds["mal_id"]?.toIntOrNull()
        var imdbId = existingIds["imdb"]?.takeIf { it.startsWith("tt") }
            ?: existingIds["imdb_id"]?.takeIf { it.startsWith("tt") }
        var tmdbId = existingIds["tmdb"]?.takeIf { it.isNotBlank() }
            ?: existingIds["tmdb_id"]?.takeIf { it.isNotBlank() }
        var tvdbId = existingIds["tvdb"]?.takeIf { it.isNotBlank() }
            ?: existingIds["tvdb_id"]?.takeIf { it.isNotBlank() }

        var resolvedTitle: String? = null
        var synopsis: String? = null
        var posterUrl: String? = null
        var bannerUrl: String? = null
        var genres: List<String> = emptyList()
        var year: Int? = null
        var rating: Float? = null
        var trailerUrl: String? = null
        var episodes: List<CatalogEpisode> = emptyList()

        // 1. AniList public GraphQL
        if (cleanTitle.length >= 2 || anilistId != null || malId != null) {
            val aniObj = runCatching { fetchAniList(http, cleanTitle, anilistId, malId) }.getOrNull()
            if (aniObj != null) {
                anilistId = anilistId ?: aniObj.optInt("id").takeIf { it > 0 }
                malId = malId ?: aniObj.optInt("idMal").takeIf { it > 0 }
                if (needMediaMeta) {
                    val t = aniObj.optJSONObject("title")
                    resolvedTitle = t?.optString("userPreferred")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: t?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: t?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                    synopsis = cleanDescription(aniObj.optString("description"))
                    val cover = aniObj.optJSONObject("coverImage")
                    posterUrl = cover?.optString("extraLarge")?.takeIf { it.startsWith("http") }
                        ?: cover?.optString("large")?.takeIf { it.startsWith("http") }
                    bannerUrl = aniObj.optString("bannerImage").takeIf { it.startsWith("http") }
                    year = aniObj.optInt("seasonYear").takeIf { it > 0 }
                    rating = aniObj.optInt("averageScore").takeIf { it > 0 }?.let { it / 10f }
                    val gArr = aniObj.optJSONArray("genres")
                    if (gArr != null) {
                        genres = (0 until gArr.length()).mapNotNull { gArr.optString(it).takeIf { s -> s.isNotBlank() } }
                    }
                    val tr = aniObj.optJSONObject("trailer")
                    if (tr != null && tr.optString("site").equals("youtube", true)) {
                        val tid = tr.optString("id")
                        if (tid.isNotBlank() && tid != "null") trailerUrl = "https://www.youtube.com/watch?v=$tid"
                    }
                }
            }
        }

        // 2. AniZip mappings (cross-IDs + vignettes/titres épisodes)
        val aniZipBody = when {
            anilistId != null -> get(http, "https://api.ani.zip/mappings?anilist_id=$anilistId")
            malId != null -> get(http, "https://api.ani.zip/mappings?mal_id=$malId")
            imdbId != null -> get(http, "https://api.ani.zip/mappings?imdb_id=$imdbId")
            else -> null
        }
        if (!aniZipBody.isNullOrBlank()) {
            runCatching {
                val root = JSONObject(aniZipBody)
                val map = root.optJSONObject("mappings")
                if (map != null) {
                    anilistId = anilistId ?: map.optInt("anilist_id").takeIf { it > 0 }
                    malId = malId ?: map.optInt("mal_id").takeIf { it > 0 }
                    imdbId = imdbId ?: map.optString("imdb_id").takeIf { it.startsWith("tt") }
                    tmdbId = tmdbId ?: map.optInt("themoviedb_id").takeIf { it > 0 }?.toString()
                    tvdbId = tvdbId ?: map.optInt("thetvdb_id").takeIf { it > 0 }?.toString()
                }
                if (needEpisodes) {
                    episodes = parseAniZipEpisodes(aniZipBody)
                }
            }
        }

        // 3. Repli Jikan v4 si AniList n'a rien trouvé ou s'il manque des épisodes
        if ((needMediaMeta && posterUrl == null && cleanTitle.length >= 2) ||
            (needEpisodes && episodes.isEmpty() && malId != null)
        ) {
            runCatching {
                if (malId == null && cleanTitle.length >= 2) {
                    val encoded = URLEncoder.encode(cleanTitle.take(80), "UTF-8")
                    val jikanSearch = get(http, "https://api.jikan.moe/v4/anime?limit=3&q=$encoded")
                    val arr = jikanSearch?.let { JSONObject(it).optJSONArray("data") }
                    val best = if (arr != null && arr.length() > 0) arr.optJSONObject(0) else null
                    if (best != null) {
                        malId = best.optInt("mal_id").takeIf { it > 0 }
                        if (needMediaMeta) {
                            resolvedTitle = resolvedTitle ?: best.optString("title").takeIf { it.isNotBlank() }
                            synopsis = synopsis ?: cleanDescription(best.optString("synopsis"))
                            posterUrl = posterUrl ?: best.optJSONObject("images")?.optJSONObject("jpg")
                                ?.optString("large_image_url")?.takeIf { it.startsWith("http") }
                            year = year ?: best.optInt("year").takeIf { it > 0 }
                            rating = rating ?: best.optDouble("score", 0.0).takeIf { it > 0.0 }?.toFloat()
                            val yt = best.optJSONObject("trailer")?.optString("youtube_id")?.takeIf { it.isNotBlank() }
                            if (trailerUrl == null && yt != null) trailerUrl = "https://www.youtube.com/watch?v=$yt"
                        }
                    }
                }
                if (needEpisodes && episodes.isEmpty() && malId != null) {
                    val jEp = get(http, "https://api.jikan.moe/v4/anime/$malId/episodes?page=1")
                    if (!jEp.isNullOrBlank()) episodes = parseJikanEpisodes(jEp)
                }
            }
        }

        // 4. Repli Kitsu pour affiches/bannières manquantes
        if (needMediaMeta && (posterUrl == null || bannerUrl == null) && cleanTitle.length >= 2) {
            runCatching {
                val encoded = URLEncoder.encode(cleanTitle.take(80), "UTF-8")
                val kitsuBody = get(http, "https://kitsu.io/api/edge/anime?filter[text]=$encoded&page[limit]=1")
                val attr = kitsuBody?.let { JSONObject(it).optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes") }
                if (attr != null) {
                    posterUrl = posterUrl ?: attr.optJSONObject("posterImage")?.optString("large")?.takeIf { it.startsWith("http") }
                    bannerUrl = bannerUrl ?: attr.optJSONObject("coverImage")?.optString("large")?.takeIf { it.startsWith("http") }
                    synopsis = synopsis ?: cleanDescription(attr.optString("synopsis"))
                }
            }
        }

        val hasAny = anilistId != null || malId != null || imdbId != null || posterUrl != null ||
            bannerUrl != null || synopsis != null || episodes.isNotEmpty()
        if (!hasAny) null else PublicMediaMetadata(
            anilistId = anilistId,
            malId = malId,
            imdbId = imdbId,
            tmdbId = tmdbId,
            tvdbId = tvdbId,
            title = resolvedTitle,
            synopsis = synopsis,
            posterUrl = posterUrl,
            bannerUrl = bannerUrl,
            genres = genres,
            year = year,
            rating = rating,
            trailerUrl = trailerUrl,
            episodes = episodes,
        ).also { resolved ->
            if (resolveCache.size > 200) resolveCache.clear()
            resolveCache[cacheKey] = CachedMeta(resolved, System.currentTimeMillis())
        }
    }

    suspend fun searchAniList(http: OkHttpClient, query: String): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val clean = query.trim().take(80)
        if (clean.isBlank()) return@withContext emptyList()
        val gql = "query(${'$'}search:String){Page(perPage:12){media(search:${'$'}search,type:ANIME,sort:SEARCH_MATCH){id idMal title{userPreferred english romaji} episodes seasonYear coverImage{large extraLarge}}}}"
        val payload = JSONObject()
            .put("query", gql)
            .put("variables", JSONObject().put("search", clean))
            .toString()
        val req = Request.Builder()
            .url("https://graphql.anilist.co")
            .post(payload.toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .build()
        val body = runCatching {
            http.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val arr = runCatching {
            JSONObject(body).optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
        }.getOrNull() ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { idx ->
            val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
            val id = obj.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val t = obj.optJSONObject("title")
            val title = t?.optString("userPreferred")?.takeIf { it.isNotBlank() && it != "null" }
                ?: t?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                ?: t?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                ?: return@mapNotNull null
            val cover = obj.optJSONObject("coverImage")
            TrackerSearchHit(
                remoteId = id.toString(),
                title = title,
                totalEpisodes = obj.optInt("episodes").takeIf { it > 0 },
                posterUrl = cover?.optString("large")?.takeIf { it.startsWith("http") }
                    ?: cover?.optString("extraLarge")?.takeIf { it.startsWith("http") },
                year = obj.optInt("seasonYear").takeIf { it > 0 },
            )
        }
    }

    suspend fun detailsAniList(http: OkHttpClient, anilistId: Int): TrackerDetails? = withContext(Dispatchers.IO) {
        val obj = runCatching { fetchAniList(http, "", anilistId, null) }.getOrNull() ?: return@withContext null
        val t = obj.optJSONObject("title")
        val resolvedTitle = t?.optString("userPreferred")?.takeIf { it.isNotBlank() && it != "null" }
            ?: t?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
            ?: t?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
        val cover = obj.optJSONObject("coverImage")
        val posterUrl = cover?.optString("extraLarge")?.takeIf { it.startsWith("http") }
            ?: cover?.optString("large")?.takeIf { it.startsWith("http") }
        val bannerUrl = obj.optString("bannerImage").takeIf { it.startsWith("http") }
        val genresArr = obj.optJSONArray("genres")
        val genres = if (genresArr != null) {
            (0 until genresArr.length()).mapNotNull { genresArr.optString(it).takeIf { s -> s.isNotBlank() } }
        } else emptyList()
        val tr = obj.optJSONObject("trailer")
        val trailerUrl = if (tr != null && tr.optString("site").equals("youtube", true)) {
            tr.optString("id").takeIf { it.isNotBlank() && it != "null" }?.let { "https://www.youtube.com/watch?v=$it" }
        } else null
        TrackerDetails(
            posterUrl = posterUrl,
            bannerUrl = bannerUrl,
            trailerUrl = trailerUrl,
            synopsis = cleanDescription(obj.optString("description")),
            year = obj.optInt("seasonYear").takeIf { it > 0 },
            title = resolvedTitle,
            genres = genres,
        )
    }

    fun applyMissingToDetails(current: MediaDetails, meta: PublicMediaMetadata): MediaDetails {
        val mergedIds = current.externalIds.toMutableMap().apply {
            meta.anilistId?.let { putIfAbsent("anilist", it.toString()) }
            meta.malId?.let { putIfAbsent("mal", it.toString()) }
            meta.imdbId?.let { putIfAbsent("imdb", it) }
            meta.tmdbId?.let { putIfAbsent("tmdb", it) }
            meta.tvdbId?.let { putIfAbsent("tvdb", it) }
            meta.trailerUrl?.let { putIfAbsent("trailer", it) }
        }
        return current.copy(
            posterUrl = current.posterUrl?.takeIf { it.isNotBlank() } ?: meta.posterUrl,
            bannerUrl = current.bannerUrl?.takeIf { it.isNotBlank() } ?: meta.bannerUrl,
            synopsis = current.synopsis?.takeIf { it.isNotBlank() } ?: meta.synopsis,
            genres = current.genres.ifEmpty { meta.genres },
            year = current.year ?: meta.year,
            externalIds = mergedIds,
        ).also { copy ->
            copy.rating = current.rating ?: meta.rating?.toDouble()
            copy.ratingCount = current.ratingCount
            copy.trailerUrl = current.trailerUrl?.takeIf { it.isNotBlank() } ?: meta.trailerUrl
            copy.characters = current.characters
        }
    }

    private fun fetchAniList(http: OkHttpClient, title: String, anilistId: Int?, malId: Int?): JSONObject? {
        val fields = """
            id idMal
            title { userPreferred romaji english native }
            description(asHtml: false)
            bannerImage
            coverImage { extraLarge large }
            genres
            seasonYear
            averageScore
            trailer { id site }
        """.trimIndent()
        val query = when {
            anilistId != null -> "query(${'$'}id:Int){Media(id:${'$'}id,type:ANIME){$fields}}"
            malId != null -> "query(${'$'}idMal:Int){Media(idMal:${'$'}idMal,type:ANIME){$fields}}"
            else -> "query(${'$'}search:String){Page(perPage:5){media(search:${'$'}search,type:ANIME,sort:SEARCH_MATCH){$fields}}}"
        }
        val vars = when {
            anilistId != null -> JSONObject().put("id", anilistId)
            malId != null -> JSONObject().put("idMal", malId)
            else -> JSONObject().put("search", title.take(80))
        }
        val payload = JSONObject().put("query", query).put("variables", vars).toString()
        val req = Request.Builder()
            .url("https://graphql.anilist.co")
            .post(payload.toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .build()
        val body = runCatching {
            repeat(2) { attempt ->
                http.newCall(req).execute().use { res ->
                    if (res.code == 429 && attempt == 0) {
                        val waitMs = (res.header("Retry-After")?.toLongOrNull() ?: 1L).coerceIn(1L, 3L) * 1000L
                        Thread.sleep(waitMs)
                        return@use
                    }
                    if (res.isSuccessful) return@runCatching res.body?.string()
                    return@runCatching null
                }
            }
            null
        }.getOrNull() ?: return null
        val data = JSONObject(body).optJSONObject("data") ?: return null
        data.optJSONObject("Media")?.let { return it }
        val pageArr = data.optJSONObject("Page")?.optJSONArray("media") ?: return null
        if (pageArr.length() == 0) return null
        val candidates = (0 until pageArr.length()).mapNotNull { i -> pageArr.optJSONObject(i) }
        val normQuery = title.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        return candidates.firstOrNull { obj ->
            val t = obj.optJSONObject("title") ?: return@firstOrNull false
            listOf("userPreferred", "english", "romaji").any { k ->
                t.optString(k).lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() == normQuery
            }
        } ?: candidates.firstOrNull()
    }

    private fun get(http: OkHttpClient, url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.api+json, application/json")
            .header("User-Agent", UA)
            .build()
        repeat(2) { attempt ->
            http.newCall(req).execute().use { res ->
                if (res.code == 429 && attempt == 0) {
                    val waitMs = (res.header("Retry-After")?.toLongOrNull() ?: 1L).coerceIn(1L, 3L) * 1000L
                    Thread.sleep(waitMs)
                    return@use
                }
                return@runCatching if (!res.isSuccessful) null else res.body?.string()
            }
        }
        null
    }.getOrNull()

    private fun cleanDescription(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isBlank() || text.equals("null", true)) return null
        // Decodage par le decodeur partage : la chaine de replace manuelle
        // qui etait ici ne connaissait que trois entites (les accents
        // restaient bruts) et traitait &amp ; en premier, ce qui decodait
        // deux fois « &amp;lt ; ».
        return dev.endlesssea.core.text.HtmlEntities.decodeRequired(
            text
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]+>"), ""),
        )
            .trim()
            .takeIf { it.isNotBlank() }
    }
}
