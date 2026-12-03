package dev.endlesssea.app.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AdvancedDiscoveryFilter(
    val query: String = "",
    val format: String = "", // TV | MOVIE | OVA | ONA | SPECIAL
    val status: String = "", // RELEASING | FINISHED | NOT_YET_RELEASED
    val season: String = "", // WINTER | SPRING | SUMMER | FALL
    val year: Int? = null,
    val includeGenres: Set<String> = emptySet(),
    val excludeGenres: Set<String> = emptySet(),
    val minScorePercent: Int = 0,
    val sort: String = "POPULARITY_DESC", // POPULARITY_DESC | SCORE_DESC | TRENDING_DESC | START_DATE_DESC
)

data class AdvancedDiscoveryHit(
    val anilistId: Int,
    val title: String,
    val posterUrl: String?,
    val year: Int?,
    val episodes: Int?,
    val score: Int?,
    val genres: List<String>,
)

object AdvancedSearchHelper {

    val FORMATS = listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL")
    val STATUSES = listOf("RELEASING", "FINISHED", "NOT_YET_RELEASED")
    val SEASONS = listOf("WINTER", "SPRING", "SUMMER", "FALL")
    val SORTS = listOf(
        "POPULARITY_DESC" to "Popularité",
        "SCORE_DESC" to "Mieux notés",
        "TRENDING_DESC" to "Tendances",
        "START_DATE_DESC" to "Plus récents",
    )
    val COMMON_GENRES = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror",
        "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
    )

    suspend fun discoverAniList(http: OkHttpClient, filter: AdvancedDiscoveryFilter): List<AdvancedDiscoveryHit> =
        withContext(Dispatchers.IO) {
            val vars = JSONObject().put("sort", JSONArray().put(filter.sort))
            if (filter.query.isNotBlank()) vars.put("search", filter.query.trim())
            if (filter.format.isNotBlank()) vars.put("format", filter.format)
            if (filter.status.isNotBlank()) vars.put("status", filter.status)
            if (filter.season.isNotBlank()) vars.put("season", filter.season)
            filter.year?.takeIf { it in 1960..2035 }?.let { vars.put("seasonYear", it) }
            if (filter.includeGenres.isNotEmpty()) vars.put("genreIn", JSONArray(filter.includeGenres.toList()))
            if (filter.excludeGenres.isNotEmpty()) vars.put("genreNotIn", JSONArray(filter.excludeGenres.toList()))
            if (filter.minScorePercent > 0) vars.put("minScore", filter.minScorePercent)

            val gql = """
                query(
                  ${'$'}search: String, ${'$'}format: MediaFormat, ${'$'}status: MediaStatus,
                  ${'$'}season: MediaSeason, ${'$'}seasonYear: Int,
                  ${'$'}genreIn: [String], ${'$'}genreNotIn: [String],
                  ${'$'}minScore: Int, ${'$'}sort: [MediaSort]
                ) {
                  Page(perPage: 25) {
                    media(
                      type: ANIME,
                      isAdult: false,
                      search: ${'$'}search,
                      format: ${'$'}format,
                      status: ${'$'}status,
                      season: ${'$'}season,
                      seasonYear: ${'$'}seasonYear,
                      genre_in: ${'$'}genreIn,
                      genre_not_in: ${'$'}genreNotIn,
                      averageScore_greater: ${'$'}minScore,
                      sort: ${'$'}sort
                    ) {
                      id
                      title { userPreferred romaji english }
                      coverImage { large }
                      seasonYear
                      episodes
                      averageScore
                      genres
                    }
                  }
                }
            """.trimIndent()

            val payload = JSONObject().put("query", gql).put("variables", vars).toString()
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Accept", "application/json")
                .build()

            val body = runCatching {
                http.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull() ?: return@withContext emptyList()

            val arr = runCatching {
                JSONObject(body).optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
            }.getOrNull() ?: return@withContext emptyList()

            (0 until arr.length()).mapNotNull { idx ->
                val m = arr.optJSONObject(idx) ?: return@mapNotNull null
                val t = m.optJSONObject("title")
                val title = t?.optString("userPreferred")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: t?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: t?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                    ?: return@mapNotNull null
                val g = m.optJSONArray("genres")
                val genres = if (g != null) (0 until g.length()).mapNotNull { g.optString(it).takeIf { s -> s.isNotBlank() } } else emptyList()
                AdvancedDiscoveryHit(
                    anilistId = m.optInt("id"),
                    title = title,
                    posterUrl = m.optJSONObject("coverImage")?.optString("large"),
                    year = m.optInt("seasonYear").takeIf { it > 0 },
                    episodes = m.optInt("episodes").takeIf { it > 0 },
                    score = m.optInt("averageScore").takeIf { it > 0 },
                    genres = genres,
                )
            }
        }
}
