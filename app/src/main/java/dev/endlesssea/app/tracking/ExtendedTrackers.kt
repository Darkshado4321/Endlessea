package dev.endlesssea.app.tracking

import android.content.Context
import dev.endlesssea.data.db.TrackerAccountEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
private val JSON_API_TYPE = "application/vnd.api+json".toMediaType()
private const val UA = "EndlessSea/2.0 (+https://github.com/j97970293-lang/endlesssea)"

/**
 * LocalList — zero-account offline tracker storing user watch progress & library entries locally.
 */
class LocalListService(
    private val context: Context,
    private val http: OkHttpClient,
) : TrackerService {
    override val id = "LOCAL"
    private val prefs by lazy { context.getSharedPreferences("local_list_tracker", Context.MODE_PRIVATE) }

    override suspend fun whoAmI(account: TrackerAccountEntity): String = "Liste locale (hors-ligne)"

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val online = runCatching { MetadataEnricher.searchAniList(http, clean) }.getOrDefault(emptyList())
        if (online.isNotEmpty()) return online
        return listOf(TrackerSearchHit(remoteId = "local_${clean.hashCode()}", title = clean))
    }

    override suspend fun readProgress(account: TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? {
        val obj = readEntries().optJSONObject(remoteId) ?: return null
        return RemoteTrackerProgress(
            progress = obj.optInt("progress", 0),
            status = obj.optString("status", "PLANNING"),
        )
    }

    override suspend fun library(account: TrackerAccountEntity): List<RemoteLibraryEntry> {
        val root = readEntries()
        return buildList {
            root.keys().forEach { id ->
                val o = root.optJSONObject(id) ?: return@forEach
                add(
                    RemoteLibraryEntry(
                        id = id,
                        title = o.optString("title").ifBlank { id },
                        poster = o.optString("poster").takeIf { it.isNotBlank() },
                        progress = o.optInt("progress", 0),
                        total = o.optInt("total", 0).takeIf { it > 0 },
                        status = o.optString("status", "WATCHING"),
                        year = o.optInt("year", 0).takeIf { it > 0 },
                        format = o.optString("format", "LOCAL"),
                    ),
                )
            }
        }
    }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean {
        val root = readEntries()
        val prev = root.optJSONObject(remoteId) ?: JSONObject()
        val next = JSONObject(prev.toString())
            .put("progress", progress)
            .put("status", status)
        if (totalEpisodes != null && totalEpisodes > 0) next.put("total", totalEpisodes)
        root.put(remoteId, next)
        prefs.edit().putString("entries", root.toString()).apply()
        return true
    }

    fun upsertMetadata(remoteId: String, title: String, poster: String?, total: Int?) {
        val root = readEntries()
        val prev = root.optJSONObject(remoteId) ?: JSONObject()
        prev.put("title", title)
        if (!poster.isNullOrBlank()) prev.put("poster", poster)
        if (total != null && total > 0) prev.put("total", total)
        root.put(remoteId, prev)
        prefs.edit().putString("entries", root.toString()).apply()
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? {
        val obj = readEntries().optJSONObject(remoteId)
        val title = obj?.optString("title")?.takeIf { it.isNotBlank() }
        val poster = obj?.optString("poster")?.takeIf { it.isNotBlank() }
        val existingIds = if (remoteId.all { it.isDigit() }) mapOf("anilist" to remoteId) else emptyMap()
        val enriched = if (!title.isNullOrBlank() || existingIds.isNotEmpty()) {
            runCatching {
                MetadataEnricher.resolve(http, title ?: "", existingIds, needMediaMeta = true, needEpisodes = false)
            }.getOrNull()
        } else null
        return if (enriched != null || title != null || poster != null) {
            TrackerDetails(
                posterUrl = poster ?: enriched?.posterUrl,
                bannerUrl = enriched?.bannerUrl,
                trailerUrl = enriched?.trailerUrl,
                synopsis = enriched?.synopsis,
                year = obj?.optInt("year")?.takeIf { it > 0 } ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = enriched?.genres.orEmpty(),
            )
        } else null
    }

    private fun readEntries(): JSONObject = runCatching {
        JSONObject(prefs.getString("entries", "{}") ?: "{}")
    }.getOrDefault(JSONObject())
}

// ------------------------------------------------------------------ Kitsu

class KitsuService(private val http: OkHttpClient) : TrackerService {
    override val id = "KITSU"

    data class KitsuAuthTokens(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

    suspend fun loginWithPassword(username: String, password: String): KitsuAuthTokens = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        val cleanPass = password
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            throw TrackerError("Identifiant et mot de passe Kitsu requis")
        }
        val form = "grant_type=password&username=" + URLEncoder.encode(cleanUser, "UTF-8") +
            "&password=" + URLEncoder.encode(cleanPass, "UTF-8")
        val req = Request.Builder()
            .url("https://kitsu.io/api/oauth/token")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .build()
        val (code, body) = http.newCall(req).execute().use { r -> r.code to r.body?.string().orEmpty() }
        if (code == 400 || code == 401) {
            throw TrackerError("Identifiants Kitsu invalides (e-mail ou mot de passe incorrect)", code)
        }
        if (code !in 200..299) {
            throw TrackerError("Kitsu HTTP $code : ${body.take(120)}", code)
        }
        val json = JSONObject(body)
        val token = json.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Kitsu n'a pas renvoyé de jeton")
        val expires = json.optLong("expires_in", 30L * 24 * 3600).coerceIn(60L, 365L * 24 * 3600)
        KitsuAuthTokens(
            accessToken = token,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresAt = System.currentTimeMillis() + expires * 1000L,
        )
    }

    suspend fun refresh(account: TrackerAccountEntity): KitsuAuthTokens? = withContext(Dispatchers.IO) {
        val refresh = account.refreshToken ?: return@withContext null
        val form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refresh, "UTF-8")
        val req = Request.Builder()
            .url("https://kitsu.io/api/oauth/token")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .build()
        runCatching {
            val (code, body) = http.newCall(req).execute().use { r -> r.code to r.body?.string().orEmpty() }
            if (code !in 200..299) return@runCatching null
            val json = JSONObject(body)
            val token = json.optString("access_token").takeIf { it.isNotBlank() } ?: return@runCatching null
            val expires = json.optLong("expires_in", 30L * 24 * 3600).coerceIn(60L, 365L * 24 * 3600)
            KitsuAuthTokens(
                accessToken = token,
                refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() } ?: refresh,
                expiresAt = System.currentTimeMillis() + expires * 1000L,
            )
        }.getOrNull()
    }

    override suspend fun library(account: TrackerAccountEntity): List<RemoteLibraryEntry> = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Connectez Kitsu pour importer votre liste")
        val userId = currentUserId(token) ?: throw TrackerError("Profil Kitsu introuvable")
        val out = mutableListOf<RemoteLibraryEntry>()
        var nextUrl: String? = "$API/library-entries?filter[user_id]=$userId&filter[kind]=anime&include=anime&page[limit]=50"
        var pages = 0
        while (nextUrl != null && pages < 40) {
            pages++
            val req = Request.Builder().url(nextUrl)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.api+json")
                .build()
            val body = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw TrackerError("Kitsu HTTP ${r.code}", r.code)
                r.body?.string().orEmpty()
            }
            val root = JSONObject(body)
            val included = root.optJSONArray("included")
            val animeById = HashMap<String, JSONObject>()
            if (included != null) {
                for (i in 0 until included.length()) {
                    val inc = included.optJSONObject(i) ?: continue
                    if (inc.optString("type") == "anime") animeById[inc.optString("id")] = inc
                }
            }
            val data = root.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val attr = item.optJSONObject("attributes") ?: continue
                val animeId = item.optJSONObject("relationships")?.optJSONObject("anime")
                    ?.optJSONObject("data")?.optString("id")?.takeIf { it.isNotBlank() }
                    ?: continue
                val animeAttr = animeById[animeId]?.optJSONObject("attributes")
                out += RemoteLibraryEntry(
                    id = animeId,
                    title = animeAttr?.optString("canonicalTitle")?.takeIf { it.isNotBlank() } ?: "Kitsu #$animeId",
                    poster = animeAttr?.optJSONObject("posterImage")?.optString("large")?.takeIf { it.startsWith("http") },
                    progress = attr.optInt("progress", 0),
                    total = animeAttr?.optInt("episodeCount")?.takeIf { it > 0 },
                    status = mapFromKitsuStatus(attr.optString("status")),
                    year = animeAttr?.optString("startDate")?.take(4)?.toIntOrNull(),
                    format = "ANIME",
                )
            }
            nextUrl = root.optJSONObject("links")?.optString("next")?.takeIf { it.startsWith("https://") }
        }
        out.distinctBy { it.id }
    }

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        val req = Request.Builder().url("$API/users?filter[self]=true")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.api+json")
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw TrackerError("Kitsu HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
        JSONObject(body).optJSONArray("data")?.optJSONObject(0)
            ?.optJSONObject("attributes")?.optString("name")?.takeIf { it.isNotBlank() }
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val url = "$API/anime?filter[text]=${URLEncoder.encode(query, "UTF-8")}&page[limit]=10"
            val req = Request.Builder().url(url).header("Accept", "application/vnd.api+json").build()
            val body = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext emptyList()
                r.body?.string().orEmpty()
            }
            val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val item = arr.optJSONObject(i) ?: return@mapNotNull null
                val attr = item.optJSONObject("attributes") ?: return@mapNotNull null
                TrackerSearchHit(
                    remoteId = item.optString("id"),
                    title = attr.optString("canonicalTitle"),
                    totalEpisodes = attr.optInt("episodeCount").takeIf { it > 0 },
                    posterUrl = attr.optJSONObject("posterImage")?.optString("large"),
                    year = attr.optString("startDate").take(4).toIntOrNull(),
                )
            }
        }

    override suspend fun readProgress(account: TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? =
        withContext(Dispatchers.IO) {
            val token = account.accessToken ?: throw TrackerError("Compte non connecté")
            val userId = currentUserId(token) ?: throw TrackerError("Profil Kitsu introuvable")
            val req = Request.Builder().url("$API/library-entries?filter[user_id]=$userId&filter[anime_id]=$remoteId")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.api+json")
                .build()
            val body = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw TrackerError("Kitsu HTTP ${r.code}", r.code)
                r.body?.string().orEmpty()
            }
            val attr = JSONObject(body).optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes")
                ?: return@withContext null
            RemoteTrackerProgress(attr.optInt("progress", 0), mapFromKitsuStatus(attr.optString("status")))
        }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val userId = currentUserId(token) ?: return@withContext false
        val existingId = findEntryId(token, userId, remoteId)
        val kitsuStatus = when {
            totalEpisodes != null && totalEpisodes > 0 && progress >= totalEpisodes -> "completed"
            status == "COMPLETED" -> "completed"
            status == "PLANNING" -> "planned"
            status == "DROPPED" -> "dropped"
            status == "PAUSED" -> "on_hold"
            else -> "current"
        }
        val attrs = JSONObject().put("progress", progress).put("status", kitsuStatus)
        val data = JSONObject().put("type", "libraryEntries").put("attributes", attrs)
        if (existingId != null) {
            data.put("id", existingId)
            val req = Request.Builder().url("$API/library-entries/$existingId")
                .patch(JSONObject().put("data", data).toString().toRequestBody(JSON_API_TYPE))
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/vnd.api+json")
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        } else {
            data.put(
                "relationships",
                JSONObject()
                    .put("user", JSONObject().put("data", JSONObject().put("type", "users").put("id", userId)))
                    .put("anime", JSONObject().put("data", JSONObject().put("type", "anime").put("id", remoteId))),
            )
            val req = Request.Builder().url("$API/library-entries")
                .post(JSONObject().put("data", data).toString().toRequestBody(JSON_API_TYPE))
                .header("Authorization", "Bearer $token")
                .header("Content-Type", "application/vnd.api+json")
                .build()
            http.newCall(req).execute().use { it.isSuccessful }
        }
    }

    private fun currentUserId(token: String): String? {
        val req = Request.Builder().url("$API/users?filter[self]=true")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.api+json")
            .build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) null
            else JSONObject(r.body?.string().orEmpty()).optJSONArray("data")?.optJSONObject(0)?.optString("id")
        }
    }

    private fun findEntryId(token: String, userId: String, animeId: String): String? {
        val req = Request.Builder().url("$API/library-entries?filter[user_id]=$userId&filter[anime_id]=$animeId")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.api+json")
            .build()
        return http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) null
            else JSONObject(r.body?.string().orEmpty()).optJSONArray("data")?.optJSONObject(0)?.optString("id")
        }
    }

    private fun mapFromKitsuStatus(s: String) = when (s) {
        "completed" -> "COMPLETED"
        "planned" -> "PLANNING"
        "dropped" -> "DROPPED"
        "on_hold" -> "PAUSED"
        else -> "WATCHING"
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$API/anime/$remoteId").header("Accept", "application/vnd.api+json").build()
            val body = http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val attr = runCatching { JSONObject(body).optJSONObject("data")?.optJSONObject("attributes") }.getOrNull()
                ?: return@withContext null
            val title = attr.optString("canonicalTitle").takeIf { it.isNotBlank() }
            val poster = attr.optJSONObject("posterImage")?.let { p ->
                p.optString("original").ifBlank { p.optString("large") }.takeIf { it.startsWith("http") }
            }
            val banner = attr.optJSONObject("coverImage")?.let { c ->
                c.optString("original").ifBlank { c.optString("large") }.takeIf { it.startsWith("http") }
            }
            val ytId = attr.optString("youtubeVideoId").takeIf { it.isNotBlank() && it != "null" }
            val enriched = if (title != null && (banner == null || ytId == null)) {
                runCatching { MetadataEnricher.resolve(http, title, needMediaMeta = true, needEpisodes = false) }.getOrNull()
            } else null
            TrackerDetails(
                posterUrl = poster ?: enriched?.posterUrl,
                bannerUrl = banner ?: enriched?.bannerUrl,
                trailerUrl = ytId?.let { "https://www.youtube.com/watch?v=$it" } ?: enriched?.trailerUrl,
                synopsis = attr.optString("synopsis").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                year = attr.optString("startDate").take(4).toIntOrNull() ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = enriched?.genres.orEmpty(),
            )
        }

    companion object {
        private const val API = "https://kitsu.io/api/edge"
    }
}

// ------------------------------------------------------------------ Trakt

class TraktService(private val http: OkHttpClient) : TrackerService {
    override val id = "TRAKT"

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        val key = account.clientId ?: account.apiKey ?: throw TrackerError("Client ID Trakt requis")
        val req = Request.Builder().url("$API/users/me")
            .header("Authorization", "Bearer $token")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", key)
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw TrackerError("Trakt HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
        JSONObject(body).optString("username").takeIf { it.isNotBlank() }
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val key = account.clientId ?: account.apiKey ?: return@withContext emptyList()
            val url = "$API/search/show,movie?query=" + URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder().url(url)
                .header("trakt-api-version", "2")
                .header("trakt-api-key", key)
                .build()
            val body = http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withContext emptyList(); r.body?.string().orEmpty() }
            val arr = JSONArray(body)
            (0 until minOf(arr.length(), 10)).mapNotNull { i ->
                val item = arr.optJSONObject(i) ?: return@mapNotNull null
                val type = item.optString("type")
                val obj = item.optJSONObject(type) ?: return@mapNotNull null
                val traktId = obj.optJSONObject("ids")?.optLong("trakt")?.takeIf { it > 0 } ?: return@mapNotNull null
                TrackerSearchHit(
                    remoteId = "$type:$traktId",
                    title = obj.optString("title"),
                    year = obj.optInt("year").takeIf { it > 0 },
                )
            }
        }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val key = account.clientId ?: account.apiKey ?: return@withContext false
        val kind = remoteId.substringBefore(':', "show")
        val id = remoteId.substringAfter(':').toLongOrNull() ?: return@withContext false
        val payload = if (kind == "movie") {
            JSONObject().put("movies", JSONArray().put(JSONObject().put("ids", JSONObject().put("trakt", id))))
        } else {
            val eps = JSONArray()
            for (ep in 1..progress.coerceAtMost(200)) eps.put(JSONObject().put("number", ep))
            JSONObject().put(
                "shows",
                JSONArray().put(
                    JSONObject().put("ids", JSONObject().put("trakt", id))
                        .put("seasons", JSONArray().put(JSONObject().put("number", 1).put("episodes", eps))),
                ),
            )
        }
        val req = Request.Builder().url("$API/sync/history")
            .header("Authorization", "Bearer $token")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", key)
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        http.newCall(req).execute().use { it.isSuccessful }
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val key = account.clientId ?: account.apiKey ?: return@withContext null
            val kind = remoteId.substringBefore(':', "show")
            val id = remoteId.substringAfter(':').ifBlank { remoteId }
            val path = if (kind == "movie") "movies" else "shows"
            val req = Request.Builder().url("$API/$path/$id?extended=full")
                .header("trakt-api-version", "2")
                .header("trakt-api-key", key)
                .build()
            val body = http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val title = obj.optString("title").takeIf { it.isNotBlank() }
            val idsObj = obj.optJSONObject("ids")
            val enriched = title?.let {
                runCatching {
                    MetadataEnricher.resolve(
                        http = http,
                        title = it,
                        existingIds = buildMap {
                            idsObj?.optString("imdb")?.takeIf { s -> s.isNotBlank() }?.let { s -> put("imdb", s) }
                            idsObj?.optInt("tmdb")?.takeIf { n -> n > 0 }?.let { n -> put("tmdb", n.toString()) }
                            idsObj?.optInt("tvdb")?.takeIf { n -> n > 0 }?.let { n -> put("tvdb", n.toString()) }
                        },
                        needMediaMeta = true,
                        needEpisodes = false,
                    )
                }.getOrNull()
            }
            val genresArr = obj.optJSONArray("genres")
            val genres = if (genresArr != null) {
                (0 until genresArr.length()).mapNotNull { genresArr.optString(it).takeIf { g -> g.isNotBlank() } }
            } else emptyList()
            TrackerDetails(
                posterUrl = enriched?.posterUrl,
                bannerUrl = enriched?.bannerUrl,
                trailerUrl = obj.optString("trailer").takeIf { it.startsWith("http") } ?: enriched?.trailerUrl,
                synopsis = obj.optString("overview").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                year = obj.optInt("year").takeIf { it > 0 } ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = genres.ifEmpty { enriched?.genres.orEmpty() },
            )
        }

    data class TraktTokens(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

    suspend fun exchangeAuthCode(
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String,
    ): TraktTokens = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("code", code.trim())
            .put("client_id", clientId.trim())
            .put("client_secret", clientSecret.trim())
            .put("redirect_uri", redirectUri.trim())
            .put("grant_type", "authorization_code")
            .toString()
        val req = Request.Builder()
            .url("$API/oauth/token")
            .post(payload.toRequestBody(JSON_TYPE))
            .header("Accept", "application/json")
            .header("User-Agent", UA)
            .build()
        val (httpCode, body) = http.newCall(req).execute().use { r -> r.code to r.body?.string().orEmpty() }
        if (httpCode !in 200..299) {
            throw TrackerError("Trakt OAuth HTTP $httpCode : ${body.take(120)}", httpCode)
        }
        val json = JSONObject(body)
        val token = json.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Trakt n'a pas renvoyé de jeton")
        val expires = json.optLong("expires_in", 90L * 24 * 3600).coerceIn(60L, 365L * 24 * 3600)
        TraktTokens(
            accessToken = token,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresAt = System.currentTimeMillis() + expires * 1000L,
        )
    }

    companion object {
        private const val API = "https://api.trakt.tv"

        fun authorizeUrl(clientId: String, redirectUri: String): String =
            "https://trakt.tv/oauth/authorize?response_type=code&client_id=" +
                URLEncoder.encode(clientId.trim(), "UTF-8") +
                "&redirect_uri=" + URLEncoder.encode(redirectUri.trim(), "UTF-8")
    }
}

// ------------------------------------------------------------------ Bangumi

class BangumiService(private val http: OkHttpClient) : TrackerService {
    override val id = "BANGUMI"

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        val req = Request.Builder().url("$API/v0/me")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", UA)
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw TrackerError("Bangumi HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
        JSONObject(body).optString("nickname").ifBlank { JSONObject(body).optString("username") }
            .takeIf { it.isNotBlank() }
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val url = "$API/search/subject/${URLEncoder.encode(query, "UTF-8")}?type=2&responseGroup=small&max_results=10"
            val req = Request.Builder().url(url).header("User-Agent", UA).build()
            val body = http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withContext emptyList(); r.body?.string().orEmpty() }
            val arr = JSONObject(body).optJSONArray("list") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                TrackerSearchHit(
                    remoteId = o.optInt("id").toString(),
                    title = o.optString("name_cn").ifBlank { o.optString("name") },
                    posterUrl = o.optJSONObject("images")?.optString("large"),
                )
            }
        }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val sid = remoteId.toIntOrNull() ?: return@withContext false
        val bgmType = when {
            totalEpisodes != null && totalEpisodes > 0 && progress >= totalEpisodes -> 2
            status == "COMPLETED" -> 2
            status == "PLANNING" -> 1
            status == "PAUSED" -> 4
            status == "DROPPED" -> 5
            else -> 3
        }
        val body = JSONObject().put("type", bgmType).put("ep_status", progress).toString()
        val req = Request.Builder().url("$API/v0/users/-/collections/$sid")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", UA)
            .post(body.toRequestBody(JSON_TYPE))
            .build()
        http.newCall(req).execute().use { it.isSuccessful }
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val sid = remoteId.toIntOrNull() ?: return@withContext null
            val req = Request.Builder().url("$API/v0/subjects/$sid").header("User-Agent", UA).build()
            val body = http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val title = obj.optString("name_cn").ifBlank { obj.optString("name") }.takeIf { it.isNotBlank() }
            val poster = obj.optJSONObject("images")?.let { img ->
                img.optString("large").ifBlank { img.optString("common") }.takeIf { it.startsWith("http") }
            }
            val enriched = title?.let {
                runCatching { MetadataEnricher.resolve(http, it, needMediaMeta = true, needEpisodes = false) }.getOrNull()
            }
            TrackerDetails(
                posterUrl = poster ?: enriched?.posterUrl,
                bannerUrl = enriched?.bannerUrl,
                trailerUrl = enriched?.trailerUrl,
                synopsis = obj.optString("summary").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                year = obj.optString("date").take(4).toIntOrNull() ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = enriched?.genres.orEmpty(),
            )
        }

    companion object {
        private const val API = "https://api.bgm.tv"
    }
}

// ------------------------------------------------------------------ MangaUpdates

class MangaUpdatesService(private val http: OkHttpClient) : TrackerService {
    override val id = "MANGAUPDATES"

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        val req = Request.Builder().url("$API/account/profile")
            .header("Authorization", "Bearer $token")
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw TrackerError("MangaUpdates HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
        JSONObject(body).optString("username").takeIf { it.isNotBlank() }
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().put("search", query).put("perpage", 10).toString()
            val req = Request.Builder().url("$API/series/search")
                .post(payload.toRequestBody(JSON_TYPE))
                .build()
            val body = http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withContext emptyList(); r.body?.string().orEmpty() }
            val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val rec = arr.optJSONObject(i)?.optJSONObject("record") ?: return@mapNotNull null
                TrackerSearchHit(
                    remoteId = rec.optLong("series_id").toString(),
                    title = rec.optString("title"),
                    posterUrl = rec.optJSONObject("image")?.optJSONObject("url")?.optString("original"),
                    year = rec.optString("year").toIntOrNull(),
                )
            }
        }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val sid = remoteId.toLongOrNull() ?: return@withContext false
        val listId = when (status) {
            "COMPLETED" -> 2
            "PLANNING" -> 1
            "PAUSED" -> 3
            "DROPPED" -> 4
            else -> 0
        }
        val arr = JSONArray().put(
            JSONObject().put("series", JSONObject().put("id", sid))
                .put("list_id", listId)
                .put("status", JSONObject().put("chapter", progress)),
        )
        val req = Request.Builder().url("$API/lists/series/update")
            .header("Authorization", "Bearer $token")
            .post(arr.toString().toRequestBody(JSON_TYPE))
            .build()
        http.newCall(req).execute().use { it.isSuccessful }
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val sid = remoteId.toLongOrNull() ?: return@withContext null
            val req = Request.Builder().url("$API/series/$sid").build()
            val body = http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val obj = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
            val title = obj.optString("title").takeIf { it.isNotBlank() }
            val poster = obj.optJSONObject("image")?.optJSONObject("url")?.optString("original")?.takeIf { it.startsWith("http") }
            val enriched = title?.let {
                runCatching { MetadataEnricher.resolve(http, it, needMediaMeta = true, needEpisodes = false) }.getOrNull()
            }
            TrackerDetails(
                posterUrl = poster ?: enriched?.posterUrl,
                bannerUrl = enriched?.bannerUrl,
                trailerUrl = enriched?.trailerUrl,
                synopsis = obj.optString("description").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                year = obj.optString("year").toIntOrNull() ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = enriched?.genres.orEmpty(),
            )
        }

    companion object {
        private const val API = "https://api.mangaupdates.com/v1"
    }
}

// ------------------------------------------------------------------ MangaBaka

class MangaBakaService(private val http: OkHttpClient) : TrackerService {
    override val id = "MANGABAKA"

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        val req = Request.Builder().url("$API/v1/my/profile")
            .header("Authorization", "Bearer $token")
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw TrackerError("MangaBaka HTTP ${r.code}", r.code)
            r.body?.string().orEmpty()
        }
        JSONObject(body).optJSONObject("data")?.optString("username")?.takeIf { it.isNotBlank() }
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val url = "$API/v1/series/search?q=${URLEncoder.encode(query, "UTF-8")}"
            val req = Request.Builder().url(url).build()
            val body = http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withContext emptyList(); r.body?.string().orEmpty() }
            val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
            (0 until minOf(arr.length(), 10)).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                TrackerSearchHit(
                    remoteId = o.optString("id"),
                    title = o.optString("title"),
                    posterUrl = o.optString("cover"),
                    year = o.optInt("year").takeIf { it > 0 },
                )
            }
        }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val body = JSONObject().put("state", status.lowercase()).put("progress_chapter", progress).toString()
        val req = Request.Builder().url("$API/v1/my/library/$remoteId")
            .header("Authorization", "Bearer $token")
            .patch(body.toRequestBody(JSON_TYPE))
            .build()
        http.newCall(req).execute().use { it.isSuccessful }
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$API/v1/series/$remoteId").build()
            val body = http.newCall(req).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
            val data = runCatching { JSONObject(body).optJSONObject("data") }.getOrNull() ?: return@withContext null
            val title = data.optString("title").takeIf { it.isNotBlank() }
            val poster = data.optString("cover").takeIf { it.startsWith("http") }
            val enriched = title?.let {
                runCatching { MetadataEnricher.resolve(http, it, needMediaMeta = true, needEpisodes = false) }.getOrNull()
            }
            TrackerDetails(
                posterUrl = poster ?: enriched?.posterUrl,
                bannerUrl = enriched?.bannerUrl,
                trailerUrl = enriched?.trailerUrl,
                synopsis = data.optString("description").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                year = data.optInt("year").takeIf { it > 0 } ?: enriched?.year,
                title = title ?: enriched?.title,
                genres = enriched?.genres.orEmpty(),
            )
        }

    companion object {
        private const val API = "https://api.mangabaka.dev"
    }
}
