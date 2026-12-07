package dev.endlesssea.app.tracking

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
import java.time.Instant

data class SimklPin(
    val userCode: String,
    val deviceCode: String,
    val url: String,
    val expiresIn: Int,
    val interval: Int,
)

data class SimklToken(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAt: Long,
)

/**
 * Suivi films, séries et anime via Simkl. Aucun secret n'est inclus :
 * l'utilisateur colle le client ID public d'une application AUTH V2
 * créée sur simkl.com/settings/developer. Le flux PIN fonctionne sur Android 8.
 */
class SimklService(private val http: OkHttpClient) : TrackerService {
    override val id = "SIMKL"

    suspend fun beginPin(clientId: String): SimklPin = withContext(Dispatchers.IO) {
        val body = postForm(
            "https://api.simkl.com/oauth2/device",
            mapOf("client_id" to clientId.trim(), "scope" to "media:read media:write"),
        )
        val json = JSONObject(body)
        val userCode = json.optString("user_code").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Simkl n'a pas renvoyé de code")
        val deviceCode = json.optString("device_code").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Simkl n'a pas renvoyé de code appareil")
        SimklPin(
            userCode = userCode,
            deviceCode = deviceCode,
            url = json.optString("verification_uri_complete").ifBlank { "https://simkl.com/pin?user_code=$userCode" },
            expiresIn = json.optInt("expires_in", 900).coerceIn(60, 1800),
            interval = json.optInt("interval", 5).coerceIn(5, 30),
        )
    }

    /** Null tant que l'utilisateur n'a pas autorisé. */
    suspend fun pollPin(clientId: String, deviceCode: String): SimklToken? = withContext(Dispatchers.IO) {
        val result = postFormRaw(
            "https://api.simkl.com/oauth2/token",
            mapOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "client_id" to clientId.trim(),
                "device_code" to deviceCode,
            ),
        )
        if (result.code == 400) {
            val error = runCatching { JSONObject(result.body).optString("error") }.getOrDefault("")
            if (error == "authorization_pending") return@withContext null
            if (error == "slow_down") throw TrackerError("slow_down")
            if (error == "expired_token") throw TrackerError("Le code Simkl a expiré")
            throw TrackerError(error.ifBlank { "Simkl a refusé le code" })
        }
        if (result.code == 401) throw TrackerError("Client ID Simkl refusé. Il faut une application AUTH V2.")
        if (result.code !in 200..299) throw TrackerError("HTTP ${result.code}")
        parseToken(result.body)
    }

    fun refresh(account: TrackerAccountEntity): SimklToken? {
        val clientId = account.clientId ?: return null
        val refresh = account.refreshToken ?: return null
        val result = postFormRaw(
            "https://api.simkl.com/oauth2/token",
            mapOf("grant_type" to "refresh_token", "client_id" to clientId, "refresh_token" to refresh),
        )
        if (result.code !in 200..299) return null
        return runCatching { parseToken(result.body) }.getOrNull()
    }

    override suspend fun whoAmI(account: TrackerAccountEntity): String? = withContext(Dispatchers.IO) {
        val clientId = account.clientId ?: throw TrackerError("Client ID Simkl requis")
        val token = account.accessToken ?: throw TrackerError("Jeton Simkl requis")
        val body = get("https://api.simkl.com/users/settings", token, clientId)
        val root = JSONObject(body)
        root.optJSONObject("user")?.optString("name")?.takeIf { it.isNotBlank() } ?: "Simkl"
    }

    override suspend fun search(account: TrackerAccountEntity, query: String): List<TrackerSearchHit> =
        withContext(Dispatchers.IO) {
            val clientId = account.clientId ?: return@withContext emptyList()
            val token = account.accessToken
            listOf("anime", "tv", "movie").flatMap { type ->
                val url = "https://api.simkl.com/search/$type?q=" + URLEncoder.encode(query, "UTF-8")
                val body = runCatching { get(url, null, clientId) }.getOrNull() ?: return@flatMap emptyList()
                parseSimklSearch(body, type)
            }.take(8)
        }

    override suspend fun readProgress(account: TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? =
        withContext(Dispatchers.IO) {
            val (type, id) = splitId(remoteId)
            val item = items(account, type).firstOrNull { it.id.substringAfter(':') == id } ?: return@withContext null
            RemoteTrackerProgress(item.progress, item.status)
        }

    override suspend fun library(account: TrackerAccountEntity): List<RemoteLibraryEntry> = withContext(Dispatchers.IO) {
        listOf("anime", "tv", "movie").flatMap { items(account, it) }
    }

    override suspend fun pushProgress(
        account: TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val clientId = account.clientId ?: return@withContext false
        val token = account.accessToken ?: return@withContext false
        val (type, id) = splitId(remoteId)
        val simklType = if (type == "tv") "shows" else if (type == "movie") "movies" else "anime"
        val to = when (status.uppercase()) {
            "COMPLETED" -> "completed"
            "PLANNING" -> "plantowatch"
            "DROPPED" -> "dropped"
            "PAUSED" -> "hold"
            else -> "watching"
        }
        val listBody = JSONObject().put(
            simklType,
            JSONArray().put(JSONObject().put("to", to).put("ids", JSONObject().put("simkl", id.toLong()))),
        )
        postJson("https://api.simkl.com/sync/add-to-list", listBody.toString(), token, clientId)
        if (type != "movie" && progress > 0) {
            val episodes = JSONArray()
            for (number in 1..progress.coerceAtMost(500)) episodes.put(JSONObject().put("number", number))
            val entry = JSONObject().put("ids", JSONObject().put("simkl", id.toLong()))
            if (type == "tv") {
                entry.put("seasons", JSONArray().put(JSONObject().put("number", 1).put("episodes", episodes)))
            } else {
                entry.put("episodes", episodes)
            }
            postJson(
                "https://api.simkl.com/sync/history",
                JSONObject().put(simklType, JSONArray().put(entry)).toString(),
                token,
                clientId,
            )
        } else if (type == "movie" && (progress > 0 || status.equals("COMPLETED", true))) {
            val movie = JSONObject()
                .put("ids", JSONObject().put("simkl", id.toLong()))
                .put("watched_at", Instant.now().toString())
            postJson(
                "https://api.simkl.com/sync/history",
                JSONObject().put("movies", JSONArray().put(movie)).toString(),
                token,
                clientId,
            )
        }
        true
    }

    override suspend fun details(account: TrackerAccountEntity, remoteId: String): TrackerDetails? =
        withContext(Dispatchers.IO) {
            val clientId = account.clientId
            val (type, id) = splitId(remoteId)
            val endpoint = when (type) {
                "tv" -> "shows"
                "movie" -> "movies"
                else -> "anime"
            }
            if (!clientId.isNullOrBlank()) {
                val raw = runCatching { get("https://api.simkl.com/$endpoint/$id?extended=full", account.accessToken, clientId) }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    val obj = runCatching { JSONObject(raw) }.getOrNull()
                    if (obj != null) {
                        val title = obj.optString("title").takeIf { it.isNotBlank() }
                        val poster = obj.optString("poster").takeIf { it.isNotBlank() && it != "null" }
                            ?.let { if (it.startsWith("http")) it else "https://simkl.in/posters/${it}_m.jpg" }
                        val fanart = obj.optString("fanart").takeIf { it.isNotBlank() && it != "null" }
                            ?.let { if (it.startsWith("http")) it else "https://simkl.in/fanart/${it}_medium.jpg" }
                        val genresArr = obj.optJSONArray("genres")
                        val genres = if (genresArr != null) {
                            (0 until genresArr.length()).mapNotNull { genresArr.optString(it).takeIf { g -> g.isNotBlank() } }
                        } else emptyList()
                        val idsObj = obj.optJSONObject("ids")
                        val enriched = if (title != null && (poster == null || fanart == null)) {
                            MetadataEnricher.resolve(
                                http = http,
                                title = title,
                                existingIds = buildMap {
                                    idsObj?.optString("anilist")?.takeIf { it.isNotBlank() }?.let { put("anilist", it) }
                                    idsObj?.optString("mal")?.takeIf { it.isNotBlank() }?.let { put("mal", it) }
                                    idsObj?.optString("imdb")?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                                },
                                needMediaMeta = true,
                                needEpisodes = false,
                            )
                        } else null
                        return@withContext TrackerDetails(
                            posterUrl = poster ?: enriched?.posterUrl,
                            bannerUrl = fanart ?: enriched?.bannerUrl,
                            trailerUrl = obj.optJSONArray("trailers")?.optJSONObject(0)?.optString("youtube")
                                ?.takeIf { it.isNotBlank() }?.let { "https://www.youtube.com/watch?v=$it" }
                                ?: enriched?.trailerUrl,
                            synopsis = obj.optString("overview").takeIf { it.isNotBlank() } ?: enriched?.synopsis,
                            year = obj.optInt("year").takeIf { it > 0 } ?: enriched?.year,
                            title = title ?: enriched?.title,
                            genres = genres.ifEmpty { enriched?.genres.orEmpty() },
                        )
                    }
                }
            }
            null
        }

    private fun items(account: TrackerAccountEntity, type: String): List<RemoteLibraryEntry> {
        val clientId = account.clientId ?: return emptyList()
        val token = account.accessToken ?: return emptyList()
        val endpoint = when (type) {
            "tv" -> "shows"
            "movie" -> "movies"
            else -> "anime"
        }
        val body = get("https://api.simkl.com/sync/all-items/$endpoint", token, clientId)
        return parseSimklLibrary(body, type)
    }

    private fun get(url: String, token: String?, clientId: String): String {
        val builder = Request.Builder().url(withApp(url, clientId))
            .header("simkl-api-key", clientId)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        return http.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 401 || response.code == 403) throw TrackerError("Jeton Simkl refusé", response.code)
            if (response.code !in 200..299) throw TrackerError("HTTP ${response.code} : ${body.take(160)}", response.code)
            body
        }
    }

    private fun postJson(url: String, json: String, token: String, clientId: String): String {
        val request = Request.Builder().url(withApp(url, clientId))
            .post(json.toRequestBody(JSON))
            .header("Authorization", "Bearer $token")
            .header("simkl-api-key", clientId)
            .header("Content-Type", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        return http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code !in 200..299) throw TrackerError("HTTP ${response.code} : ${body.take(160)}", response.code)
            body
        }
    }

    private fun withApp(url: String, clientId: String): String {
        val sep = if (url.contains("?")) "&" else "?"
        return url + sep + "client_id=" + URLEncoder.encode(clientId, "UTF-8") +
            "&app-name=endlesssea&app-version=2.0"
    }

    private fun postForm(url: String, fields: Map<String, String>): String {
        val result = postFormRaw(url, fields)
        if (result.code !in 200..299) throw TrackerError("HTTP ${result.code} : ${result.body.take(180)}", result.code)
        return result.body
    }

    private fun postFormRaw(url: String, fields: Map<String, String>): HttpText {
        val encoded = fields.entries.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
        val target = fields["client_id"]?.let { withApp(url, it) } ?: url
        val request = Request.Builder().url(target)
            .post(encoded.toRequestBody(FORM))
            .header("User-Agent", USER_AGENT)
            .build()
        return http.newCall(request).execute().use { response ->
            HttpText(response.code, response.body?.string().orEmpty())
        }
    }

    private fun parseToken(body: String): SimklToken {
        val json = JSONObject(body)
        val access = json.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Simkl n'a pas renvoyé de jeton")
        val expires = json.optLong("expires_in", 7 * 24 * 3600).coerceAtLeast(60)
        return SimklToken(
            accessToken = access,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresAt = System.currentTimeMillis() + expires * 1000,
        )
    }

    private data class HttpText(val code: Int, val body: String)

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val FORM = "application/x-www-form-urlencoded".toMediaType()
        const val USER_AGENT = "EndlessSea/2.0 (Android)"
    }
}

internal fun splitId(remoteId: String): Pair<String, String> {
    val type = remoteId.substringBefore(':', "anime").takeIf { it in setOf("anime", "tv", "movie") } ?: "anime"
    val id = remoteId.substringAfter(':').ifBlank { remoteId }
    return type to id
}

internal fun parseSimklSearch(json: String, type: String): List<TrackerSearchHit> = runCatching {
    val array = if (json.trim().startsWith("[")) JSONArray(json) else JSONObject(json).optJSONArray(type) ?: JSONArray()
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val id = item.optJSONObject("ids")?.optLong("simkl")?.takeIf { it > 0 } ?: return@mapNotNull null
        val poster = item.optString("poster").takeIf { it.isNotBlank() && it != "null" }
        TrackerSearchHit(
            remoteId = "$type:$id",
            title = item.optString("title").ifBlank { "Sans titre" },
            posterUrl = poster?.let { if (it.startsWith("http")) it else "https://simkl.in$it" },
            year = item.optInt("year").takeIf { it > 0 },
        )
    }
}.getOrDefault(emptyList())

internal fun parseSimklLibrary(json: String, type: String): List<RemoteLibraryEntry> = runCatching {
    val trimmed = json.trim()
    val array = when {
        trimmed.startsWith("[") -> JSONArray(trimmed)
        else -> {
            val root = JSONObject(trimmed)
            root.optJSONArray(type) ?: root.optJSONArray(if (type == "tv") "shows" else type) ?: JSONArray()
        }
    }
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val show = item.optJSONObject("show") ?: item.optJSONObject("movie") ?: item
        val id = (show.optJSONObject("ids") ?: item.optJSONObject("ids"))?.optLong("simkl")?.takeIf { it > 0 }
            ?: return@mapNotNull null
        val poster = show.optString("poster").takeIf { it.startsWith("/") || it.startsWith("http") }
        RemoteLibraryEntry(
            id = "$type:$id",
            title = show.optString("title").ifBlank { item.optString("title") }.ifBlank { "Sans titre" },
            poster = poster?.let { if (it.startsWith("http")) it else "https://simkl.in$it" },
            progress = item.optInt("watched_episodes_count", item.optInt("watched_episodes", 0)),
            total = show.optInt("episodes", 0).takeIf { it > 0 },
            status = when (item.optString("status").lowercase()) {
                "completed" -> "COMPLETED"
                "plantowatch" -> "PLANNING"
                "hold" -> "PAUSED"
                "dropped" -> "DROPPED"
                else -> "WATCHING"
            },
            year = show.optInt("year").takeIf { it > 0 },
            format = type,
        )
    }
}.getOrDefault(emptyList())
