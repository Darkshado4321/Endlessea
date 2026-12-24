package dev.endlesssea.app.tracking

import dev.endlesssea.core.net.readBoundedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.WeekFields

/**
 * Programme, actualités, bande-annonce, opening et ending.
 * AniList et AnimeThemes sont publics ; la liste personnelle n'est lue
 * que si un compte est déjà connecté.
 */
class TrackerHubClient(private val http: OkHttpClient) {
    private val json = "application/json; charset=utf-8".toMediaType()

    suspend fun weekAndLibrary(
        anilistToken: String?,
        malToken: String?,
        nowSec: Long = System.currentTimeMillis() / 1000,
        tmdbKey: String? = null,
        scheduleToken: String? = null,
    ): Pair<List<AiringSlot>, List<AiringSlot>> = withContext(Dispatchers.IO) {
        val start = nowSec - 6 * 3600
        val end = nowSec + 7 * 24 * 3600
        val week = mutableListOf<AiringSlot>()
        for (page in 1..3) {
            val body = postAniList(WEEK_QUERY, JSONObject().put("start", start).put("end", end).put("page", page), token = null)
            week += parseAniListWeekSchedule(body)
            if (!anilistWeekHasNext(body)) break
        }
        week += publicCalendar(nowSec, tmdbKey)
        if (!scheduleToken.isNullOrBlank()) {
            week += scheduleAdditions(week, animeSchedule(scheduleToken, nowSec))
        }
        val library = mutableListOf<AiringSlot>()
        val libraryIds = mutableSetOf<String>()
        if (!anilistToken.isNullOrBlank()) {
            runCatching {
                val viewer = parseAniListViewerId(postAniList("""query { Viewer { id } }""", JSONObject(), anilistToken))
                if (viewer != null) {
                    val body = postAniList(LIBRARY_QUERY, JSONObject().put("user", viewer).put("page", 1), anilistToken)
                    val slots = parseAniListLibrarySchedule(body)
                    library += slots
                    libraryIds += slots.map { it.mediaId }
                }
            }
        }
        val malTitles = if (!malToken.isNullOrBlank()) {
            runCatching { parseMalWatchingTitles(get("https://api.myanimelist.net/v2/users/@me/animelist?status=watching&limit=100", malToken)) }
                .getOrDefault(emptyList())
        } else emptyList()
        val marked = markLibrarySlots(week.distinctBy { it.mediaId to it.episode to it.kind }, libraryIds, malTitles.toSet())
        val personal = (library + marked.filter { it.fromLibrary })
            .distinctBy { it.mediaId }
            .sortedBy { it.airingAtEpochSec }
        personal to marked.sortedBy { it.airingAtEpochSec }
    }

    suspend fun news(): List<NewsArticle> = withContext(Dispatchers.IO) {
        val rss = get("https://www.animenewsnetwork.com/news/rss.xml")
        parseAnnRss(rss)
    }

    suspend fun titleExtras(title: String, anilistId: Int?, malId: Int?, anilistToken: String?): TitleExtras =
        withContext(Dispatchers.IO) {
            val query = if (anilistId != null) {
                """query (${'$'}id: Int) { Media(id: ${'$'}id, type: ANIME) { id idMal title { userPreferred } trailer { id site } nextAiringEpisode { airingAt episode } } }"""
            } else {
                """query (${'$'}search: String) { Page(perPage: 1) { media(search: ${'$'}search, type: ANIME, sort: SEARCH_MATCH) { id idMal title { userPreferred } trailer { id site } nextAiringEpisode { airingAt episode } } } }"""
            }
            val variables = if (anilistId != null) JSONObject().put("id", anilistId) else JSONObject().put("search", title)
            val media = parseAniListMediaExtras(postAniList(query, variables, anilistToken))
            val resolvedMal = malId ?: media.malId
            val themes = media.anilistId?.let { id ->
                runCatching {
                    parseAnimeThemes(get("https://api.animethemes.moe/anime?filter[has]=resources&filter[site]=Anilist&filter[external_id]=$id&include=animethemes.animethemeentries.videos,animethemes.song.artists"))
                }.getOrDefault(emptyList())
            }.orEmpty()
            // §11 : AnimeThemes donne les fichiers, donc l'ecoute et le
            // telechargement. Quand elle ne repond pas, la section musique
            // etait entierement vide. Jikan n'a pas de fichiers mais il a les
            // noms des chansons : la fiche reste informative, et l'interface
            // affiche deja « Metadonnees seulement » pour ces entrees.
            // Repli strict : on n'interroge Jikan que si la premiere source
            // n'a rien rendu, pour ne pas la solliciter sans raison.
            val withFallback = themes.ifEmpty {
                resolvedMal?.let { id ->
                    runCatching { parseJikanThemes(get("https://api.jikan.moe/v4/anime/$id/themes")) }
                        .getOrDefault(emptyList())
                }.orEmpty()
            }
            val articles = resolvedMal?.let { id ->
                runCatching { parseJikanNews(get("https://api.jikan.moe/v4/anime/$id/news")) }.getOrDefault(emptyList())
            }.orEmpty()
            media.copy(connected = true, malId = resolvedMal, news = articles, themes = withFallback)
        }

    private fun publicCalendar(nowSec: Long, tmdbKey: String?): List<AiringSlot> {
        val extra = mutableListOf<AiringSlot>()
        runCatching { extra += parseAniListMovies(postAniList(MOVIE_QUERY, JSONObject().put("page", 1), token = null), nowSec) }
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochSecond(nowSec).atZone(zone).toLocalDate()
        for (offset in 0..3) {
            val date = today.plusDays(offset.toLong())
            runCatching { extra += parseTvMazeSchedule(get("https://api.tvmaze.com/schedule/web?date=$date")).take(18) }
        }
        if (!tmdbKey.isNullOrBlank()) {
            runCatching {
                extra += parseTmdbDated(get("https://api.themoviedb.org/3/movie/upcoming?api_key=$tmdbKey&language=fr-FR"), "film").take(12)
            }
            runCatching {
                extra += parseTmdbDated(get("https://api.themoviedb.org/3/tv/on_the_air?api_key=$tmdbKey&language=fr-FR"), "series").take(12)
            }
        }
        return extra
    }

    private fun postAniList(query: String, variables: JSONObject, token: String?): String {
        val payload = JSONObject().put("query", query).put("variables", variables).toString()
        val builder = Request.Builder()
            .url("https://graphql.anilist.co")
            .post(payload.toRequestBody(json))
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        return http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.readBoundedText(TRACKER_BODY_MAX_BYTES).orEmpty()
            if (!response.isSuccessful) error("AniList HTTP ${response.code}")
            body
        }
    }

    /** Sub et dub de la semaine, avec les retards annoncés. Un jeton refusé n'efface pas le calendrier AniList. */
    private fun animeSchedule(token: String, nowSec: Long): List<AiringSlot> {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochSecond(nowSec).atZone(zone)
        val fields = WeekFields.ISO
        val year = date.get(fields.weekBasedYear())
        val week = date.get(fields.weekOfWeekBasedYear())
        val tz = URLEncoder.encode(zone.id, "UTF-8")
        val clean = token.trim().removePrefix("Bearer ").trim()
        return listOf("sub", "dub").flatMap { audio ->
            val url = "https://animeschedule.net/api/v3/timetables/$audio?year=$year&week=$week&tz=$tz"
            val body = runCatching { get(url, clean) }.getOrNull() ?: return@flatMap emptyList()
            parseAnimeScheduleTimetable(body, audio)
        }
    }

    private fun get(url: String, bearer: String? = null): String {
        val builder = Request.Builder().url(url).header("User-Agent", USER_AGENT).header("Accept", "application/json, application/rss+xml, */*")
        if (!bearer.isNullOrBlank()) builder.header("Authorization", "Bearer $bearer")
        return http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.readBoundedText(TRACKER_BODY_MAX_BYTES).orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            body
        }
    }

    private companion object {
        // AniList/MAL/Jikan/RSS : quelques centaines de Kio en pratique.
        const val TRACKER_BODY_MAX_BYTES = 8L * 1024 * 1024
        const val USER_AGENT = "EndlessSea/2.0 (+https://github.com/Darkshado4321/Endlessea)"
        val WEEK_QUERY = """
            query (${'$'}start: Int, ${'$'}end: Int, ${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(airingAt_greater: ${'$'}start, airingAt_lesser: ${'$'}end, sort: TIME) {
                  airingAt episode
                  media { id title { userPreferred romaji } coverImage { large } format }
                }
              }
            }
        """.trimIndent()
        val MOVIE_QUERY = """
            query (${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 30) {
                media(type: ANIME, format: MOVIE, sort: START_DATE_DESC, status_in: [FINISHED, RELEASING, NOT_YET_RELEASED]) {
                  id title { userPreferred romaji } coverImage { large } format startDate { year month day }
                }
              }
            }
        """.trimIndent()
        val LIBRARY_QUERY = """
            query (${'$'}user: Int, ${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                mediaList(userId: ${'$'}user, type: ANIME, status: CURRENT, sort: UPDATED_TIME_DESC) {
                  media {
                    id title { userPreferred romaji } coverImage { large }
                    nextAiringEpisode { airingAt episode }
                  }
                }
              }
            }
        """.trimIndent()
    }
}
