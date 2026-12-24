package dev.endlesssea.app.tracking

import dev.endlesssea.core.diag.EsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom

/**
 * §suivi (v2.0) — implémentations des services de suivi gratuits :
 * AniList, MyAnimeList (OAuth2 PKCE + liste), Shikimori, Simkl, et TMDB.
 */
interface TrackerService {
    val id: String

    /** Ping : renvoie le pseudo si les identifiants sont valides, null sinon. */
    suspend fun whoAmI(account: dev.endlesssea.data.db.TrackerAccountEntity): String?

    /** Recherche un titre (sert au rattachement manuel depuis la fiche). */
    suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
    ): List<TrackerSearchHit>

    /** Null means confirmed absence ; network/auth failures must throw, never mean zero. */
    suspend fun readProgress(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? =
        throw TrackerError("Ce service ne fournit pas de progression")

    suspend fun library(account: dev.endlesssea.data.db.TrackerAccountEntity): List<RemoteLibraryEntry> =
        throw TrackerError("Import de liste indisponible pour ce service")

    /** Écrit progression et statut sur le service. False = à rejouer plus tard. */
    suspend fun pushProgress(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean

    /** Détails complémentaires (affiche, bannière, bande-annonce) — TMDB / AniList / Shikimori. */
    suspend fun details(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
    ): TrackerDetails? = null
}

data class RemoteTrackerProgress(val progress: Int, val status: String)

/** Résultat de recherche d'un service (proposé au rattachement manuel). */
data class TrackerSearchHit(
    val remoteId: String,
    val title: String,
    val totalEpisodes: Int? = null,
    val posterUrl: String? = null,
    val year: Int? = null,
)

/** Métadonnées récupérées auprès d'un fournisseur. */
data class TrackerDetails(
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val trailerUrl: String? = null,
    val synopsis: String? = null,
    val year: Int? = null,
    val title: String? = null,
    val genres: List<String> = emptyList(),
)

/** Extraction intelligente d'un jeton OAuth ou d'une URL de redirection complète collée par l'utilisateur. */
object TrackerTokenParser {
    fun extractAccessToken(raw: String?): String? {
        val trimmed = raw?.trim()?.trim('"', '\'') ?: return null
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            return trimmed.substring(7).trim().takeIf { it.isNotBlank() }
        }
        val match = Regex("""(?:^|[#?&])access_token=([^&#\s]+)""").find(trimmed)
        if (match != null) {
            return runCatching { URLDecoder.decode(match.groupValues[1], "UTF-8") }
                .getOrDefault(match.groupValues[1])
                .trim()
                .takeIf { it.isNotBlank() }
        }
        return trimmed
    }

    fun extractAuthCode(rawUrl: String): String? {
        val match = Regex("""(?:^|[#?&])code=([^&#\s]+)""").find(rawUrl) ?: return null
        return runCatching { URLDecoder.decode(match.groupValues[1], "UTF-8") }
            .getOrDefault(match.groupValues[1])
            .trim()
            .takeIf { it.isNotBlank() }
    }
}

private val JSON = "application/json; charset=utf-8".toMediaType()
private const val TRACKER_UA = "EndlessSea/2.0 (+https://github.com/Darkshado4321/Endlessea)"

private fun OkHttpClient.call(request: Request): String {
    var lastError: IOException? = null
    repeat(2) { attempt ->
        try {
            newCall(request).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.code == 401 || res.code == 403) throw TrackerError("Jeton refusé ou expiré (HTTP ${res.code})", res.code)
                if (res.code == 429) {
                    // §tranche15-E : Retry-After du service respecté (borné).
                    val waitMs = TrackerCapabilities.retryAfterMs(
                        res.header("Retry-After"), fallbackMs = 600,
                    )
                    if (attempt == 0 && request.method == "GET" && waitMs <= 5_000) {
                        Thread.sleep(waitMs)
                        return@use
                    }
                    throw TrackerError(
                        "Quota atteint (HTTP 429) — réessaie dans " +
                            "${(waitMs / 1000).coerceAtLeast(1)} s",
                        429,
                    )
                }
                if (res.code in 500..599 && attempt == 0 && request.method == "GET") {
                    Thread.sleep(400)
                    return@use
                }
                if (res.code !in 200..299) throw TrackerError("Le service a répondu HTTP ${res.code}", res.code)
                return body
            }
        } catch (e: TrackerError) {
            throw e
        } catch (e: IOException) {
            lastError = e
            if (attempt == 0 && request.method == "GET") {
                Thread.sleep(350)
            }
        }
    }
    throw TrackerError("Réseau indisponible (${lastError?.message ?: "timeout"})")
}

class TrackerError(message: String, val httpCode: Int? = null) : Exception(message)

private fun OkHttpClient.getJson(url: String, bearer: String? = null, extra: Map<String, String> = emptyMap()): String {
    val b = Request.Builder().url(url)
    if (bearer != null) b.header("Authorization", "Bearer $bearer")
    b.header("User-Agent", TRACKER_UA)
    b.header("Accept", "application/json")
    extra.forEach { (k, v) -> b.header(k, v) }
    return call(b.get().build())
}

private fun OkHttpClient.postJson(url: String, json: String, bearer: String? = null): String {
    val b = Request.Builder().url(url).post(json.toRequestBody(JSON))
    if (bearer != null) b.header("Authorization", "Bearer $bearer")
    b.header("User-Agent", TRACKER_UA)
    b.header("Accept", "application/json")
    return call(b.build())
}

// ------------------------------------------------------------------ AniList

class AniListService(private val http: OkHttpClient) : TrackerService {
    override val id = "ANILIST"

    override suspend fun whoAmI(account: dev.endlesssea.data.db.TrackerAccountEntity): String? =
        withContext(Dispatchers.IO) {
            val token = account.accessToken ?: return@withContext null
            val body = http.postJson(ENDPOINT, """{"query":"query { Viewer { name } }"}""", token)
            JSONObject(body).optJSONObject("data")?.optJSONObject("Viewer")?.optString("name")
                ?.takeIf { it.isNotBlank() }
        }

    override suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
    ): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext emptyList()
        val gql = """
            query (${'$'}q: String) {
              Page(perPage: 10) {
                media(search: ${'$'}q, type: ANIME, sort: SEARCH_MATCH) {
                  id
                  title { romaji english }
                  episodes
                  seasonYear
                  coverImage { large }
                }
              }
            }
        """.trimIndent()
        val payload = JSONObject()
            .put("query", gql)
            .put("variables", JSONObject().put("q", query))
            .toString()
        val body = http.postJson(ENDPOINT, payload, token)
        val result = JSONObject(body)
        if (result.optJSONArray("errors")?.length()?.let { it > 0 } == true) {
            throw TrackerError("Recherche AniList refusée ou indisponible. Vérifiez votre connexion.")
        }
        val media = result.optJSONObject("data")
            ?.optJSONObject("Page")?.optJSONArray("media") ?: throw TrackerError("Réponse AniList incomplète")
        (0 until media.length()).mapNotNull { i ->
            val m = media.optJSONObject(i) ?: return@mapNotNull null
            val title = m.optJSONObject("title")
            TrackerSearchHit(
                remoteId = m.optInt("id").toString(),
                title = title?.optString("romaji").orEmpty().ifBlank {
                    title?.optString("english").orEmpty()
                },
                totalEpisodes = m.optInt("episodes").takeIf { it > 0 },
                posterUrl = m.optJSONObject("coverImage")?.optString("large"),
                year = m.optInt("seasonYear").takeIf { it > 0 },
            )
        }
    }

    override suspend fun readProgress(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Compte non connecté")
        val query = "query (${'$'}id: Int) { Media(id: ${'$'}id, type: ANIME) { mediaListEntry { progress status } } }"
        val payload = JSONObject().put("query", query).put("variables", JSONObject().put("id", remoteId.toInt())).toString()
        val response = JSONObject(http.postJson(ENDPOINT, payload, token))
        if (response.has("errors")) throw TrackerError("Lecture de la progression AniList impossible")
        val media = response.getJSONObject("data").getJSONObject("Media")
        val entry = media.optJSONObject("mediaListEntry") ?: return@withContext null
        RemoteTrackerProgress(entry.getInt("progress"), entry.getString("status").let { if (it == "CURRENT") "WATCHING" else it })
    }

    override suspend fun library(account: dev.endlesssea.data.db.TrackerAccountEntity): List<RemoteLibraryEntry> = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Connectez AniList pour importer votre liste")
        val viewer = JSONObject(http.postJson(ENDPOINT, JSONObject().put("query", "query { Viewer { id } }").toString(), token))
        if (viewer.has("errors")) throw TrackerError("Compte AniList refusé ; reconnectez-vous")
        val userId = viewer.getJSONObject("data").getJSONObject("Viewer").getInt("id")
        val query = """query (${'$'}user: Int!, ${'$'}page: Int!) {
            Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                mediaList(userId: ${'$'}user, type: ANIME) {
                    progress status media { id title { userPreferred romaji english } episodes seasonYear format type coverImage { large } }
                }
            }
        }""".trimIndent()
        val entries = mutableListOf<RemoteLibraryEntry>()
        for (page in 1..100) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val payload = JSONObject().put("query", query).put("variables", JSONObject().put("user", userId).put("page", page))
            val result = parseAniListPage(JSONObject(http.postJson(ENDPOINT, payload.toString(), token)))
            if (result.hasNext && result.entries.isEmpty()) throw TrackerError("Réponse de pagination AniList incohérente")
            entries += result.entries
            if (!result.hasNext) return@withContext entries.distinctBy { it.id }
        }
        throw TrackerError("Liste trop longue : import incomplet, ancien cache conservé")
    }

    override suspend fun details(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): TrackerDetails? = withContext(Dispatchers.IO) {
        val query = """query (${'$'}id: Int!) { Media(id: ${'$'}id, type: ANIME) {
            title { userPreferred romaji } description(asHtml: false) bannerImage coverImage { extraLarge } seasonYear genres
        } }"""
        val payload = JSONObject().put("query", query).put("variables", JSONObject().put("id", remoteId.toInt()))
        val result = JSONObject(http.postJson(ENDPOINT, payload.toString(), account.accessToken))
        if (result.has("errors")) throw TrackerError("Métadonnées AniList indisponibles")
        val media = result.getJSONObject("data").getJSONObject("Media")
        fun text(key: String) = media.optString(key).takeUnless { it.isBlank() || it == "null" }
        val genres = media.optJSONArray("genres")
        TrackerDetails(
            posterUrl = media.optJSONObject("coverImage")?.optString("extraLarge"),
            bannerUrl = text("bannerImage"),
            synopsis = text("description"),
            year = media.optInt("seasonYear").takeIf { it > 0 },
            title = media.getJSONObject("title").optString("userPreferred").ifBlank { media.getJSONObject("title").getString("romaji") },
            genres = if (genres == null) emptyList() else (0 until genres.length()).map { genres.getString(it) },
        )
    }

    override suspend fun pushProgress(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val gql = """
            mutation (${'$'}mediaId: Int, ${'$'}progress: Int, ${'$'}status: MediaListStatus) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, progress: ${'$'}progress, status: ${'$'}status) {
                id
              }
            }
        """.trimIndent()
        val effective = if (totalEpisodes != null && progress >= totalEpisodes && totalEpisodes > 0) {
            "COMPLETED"
        } else if (status == "WATCHING") "CURRENT" else status
        val payload = JSONObject()
            .put("query", gql)
            .put(
                "variables",
                JSONObject()
                    .put("mediaId", remoteId.toIntOrNull() ?: return@withContext false)
                    .put("progress", progress)
                    .put("status", effective),
            )
            .toString()
        val body = http.postJson(ENDPOINT, payload, token)
        JSONObject(body).has("data") && !JSONObject(body).has("errors")
    }

    companion object {
        private const val ENDPOINT = "https://graphql.anilist.co"

        fun searchUrl(query: String) =
            "https://anilist.co/search/anime?search=" + URLEncoder.encode(query, "UTF-8")
    }
}

// ------------------------------------------------------------------ MyAnimeList

class MalService(private val http: OkHttpClient) : TrackerService {
    override val id = "MAL"

    override suspend fun whoAmI(account: dev.endlesssea.data.db.TrackerAccountEntity): String? =
        withContext(Dispatchers.IO) {
            val token = account.accessToken ?: return@withContext null
            val body = http.getJson("$API/users/@me", token)
            JSONObject(body).optString("name").takeIf { it.isNotBlank() }
        }

    override suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
    ): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext emptyList()
        val url = "$API/anime?q=" + URLEncoder.encode(query, "UTF-8") +
            "&limit=10&fields=id,title,num_episodes,start_season,main_picture"
        val body = http.getJson(url, token)
        val arr = JSONObject(body).optJSONArray("data") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val node = arr.optJSONObject(i)?.optJSONObject("node") ?: return@mapNotNull null
            TrackerSearchHit(
                remoteId = node.optInt("id").toString(),
                title = node.optString("title"),
                totalEpisodes = node.optInt("num_episodes").takeIf { it > 0 },
                posterUrl = node.optJSONObject("main_picture")?.optString("large")
                    ?.takeIf { it.isNotBlank() }
                    ?: node.optJSONObject("main_picture")?.optString("medium"),
                year = node.optJSONObject("start_season")?.optInt("year")?.takeIf { it > 0 },
            )
        }
    }

    override suspend fun readProgress(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Compte non connecté")
        require(remoteId.toLongOrNull() != null)
        val response = JSONObject(http.getJson("$API/anime/$remoteId?fields=my_list_status", token))
        require(response.has("id")) { "Réponse MAL invalide" }
        val entry = response.optJSONObject("my_list_status") ?: return@withContext null
        RemoteTrackerProgress(entry.getInt("num_episodes_watched"), mapMalStatus(entry.getString("status")))
    }

    override suspend fun library(account: dev.endlesssea.data.db.TrackerAccountEntity): List<RemoteLibraryEntry> = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Connectez MyAnimeList pour importer votre liste")
        val out = mutableListOf<RemoteLibraryEntry>()
        var nextUrl: String? = "$API/users/@me/animelist?fields=list_status,num_episodes,start_season,media_type,main_picture&limit=100"
        var pages = 0
        while (nextUrl != null && pages < 50) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            pages++
            val root = JSONObject(http.getJson(nextUrl, token))
            val data = root.optJSONArray("data") ?: break
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val node = item.optJSONObject("node") ?: continue
                val statusObj = item.optJSONObject("list_status")
                out += RemoteLibraryEntry(
                    id = node.optInt("id").toString(),
                    title = node.optString("title").ifBlank { "Sans titre" },
                    poster = node.optJSONObject("main_picture")?.optString("large")
                        ?.takeIf { it.isNotBlank() }
                        ?: node.optJSONObject("main_picture")?.optString("medium"),
                    progress = statusObj?.optInt("num_episodes_watched") ?: 0,
                    total = node.optInt("num_episodes").takeIf { it > 0 },
                    status = mapMalStatus(statusObj?.optString("status").orEmpty()),
                    year = node.optJSONObject("start_season")?.optInt("year")?.takeIf { it > 0 },
                    format = mediaKindLabel(node.optString("media_type"), "ANIME"),
                )
            }
            // §securite : la page suivante vient de la REPONSE du serveur et
            // est appelee avec le jeton Bearer. Ne verifier que le « https:// »
            // laisserait une reponse alteree — API compromise, proxy hostile,
            // reseau non fiable — renvoyer « https://attaquant.example/… » et
            // recevoir le jeton de l'utilisateur. On exige l'hote exact.
            nextUrl = root.optJSONObject("paging")?.optString("next")
                ?.takeIf { sameTrackerHost(it, API) }
        }
        out.distinctBy { it.id }
    }

    override suspend fun details(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): TrackerDetails? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext null
        if (remoteId.toLongOrNull() == null) return@withContext null
        val root = JSONObject(http.getJson("$API/anime/$remoteId?fields=id,title,main_picture,synopsis,genres,start_season", token))
        val genres = root.optJSONArray("genres")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
        }.orEmpty()
        TrackerDetails(
            posterUrl = root.optJSONObject("main_picture")?.optString("large"),
            synopsis = root.optString("synopsis").takeIf { it.isNotBlank() && it != "null" },
            year = root.optJSONObject("start_season")?.optInt("year")?.takeIf { it > 0 },
            title = root.optString("title").takeIf { it.isNotBlank() },
            genres = genres,
        )
    }

    override suspend fun pushProgress(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val effective = if (totalEpisodes != null && totalEpisodes > 0 && progress >= totalEpisodes) {
            "completed"
        } else when (status) {
            "COMPLETED" -> "completed"
            "DROPPED" -> "dropped"
            "PLANNING" -> "plan_to_watch"
            "PAUSED" -> "on_hold"
            else -> "watching"
        }
        val form = "num_watched_episodes=$progress&status=$effective"
        val request = Request.Builder()
            .url("$API/anime/$remoteId/my_list_status")
            .put(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("User-Agent", TRACKER_UA)
            .build()
        http.call(request)
        true
    }

    data class RefreshedToken(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

    suspend fun exchangeAuthCode(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String? = null,
    ): RefreshedToken = withContext(Dispatchers.IO) {
        val form = buildString {
            append("client_id=").append(URLEncoder.encode(clientId.trim(), "UTF-8"))
            append("&code=").append(URLEncoder.encode(code.trim(), "UTF-8"))
            append("&code_verifier=").append(URLEncoder.encode(codeVerifier, "UTF-8"))
            append("&grant_type=authorization_code")
            if (!redirectUri.isNullOrBlank()) {
                append("&redirect_uri=").append(URLEncoder.encode(redirectUri.trim(), "UTF-8"))
            }
        }
        val request = Request.Builder()
            .url("https://myanimelist.net/v1/oauth2/token")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .header("User-Agent", TRACKER_UA)
            .build()
        val response = JSONObject(http.call(request))
        val token = response.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw TrackerError("MAL n'a pas renvoyé de jeton")
        val seconds = response.optLong("expires_in").coerceIn(0L, 365L * 24 * 3600)
        RefreshedToken(
            accessToken = token,
            refreshToken = response.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresAt = if (seconds > 0L) System.currentTimeMillis() + seconds * 1000L else 0L,
        )
    }

    /** Renouvellement d'un client natif public, sans secret ; conserve les données du serveur. */
    suspend fun refresh(account: dev.endlesssea.data.db.TrackerAccountEntity): RefreshedToken? =
        withContext(Dispatchers.IO) {
            val clientId = account.clientId ?: return@withContext null
            val refresh = account.refreshToken ?: return@withContext null
            val form = "client_id=" + URLEncoder.encode(clientId, "UTF-8") + "&grant_type=refresh_token&refresh_token=" +
                URLEncoder.encode(refresh, "UTF-8")
            val request = Request.Builder()
                .url("https://myanimelist.net/v1/oauth2/token")
                .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .header("User-Agent", TRACKER_UA)
                .build()
            runCatching {
                val response = JSONObject(http.call(request))
                val token = response.optString("access_token").takeIf { it.isNotBlank() } ?: return@runCatching null
                val seconds = response.optLong("expires_in").coerceIn(0L, 365L * 24 * 3600)
                RefreshedToken(
                    accessToken = token,
                    refreshToken = response.optString("refresh_token").takeIf { it.isNotBlank() } ?: account.refreshToken,
                    expiresAt = if (seconds > 0L) System.currentTimeMillis() + seconds * 1000L else 0L,
                )
            }.getOrNull()
        }

    private fun mapMalStatus(raw: String): String = when (raw) {
        "completed" -> "COMPLETED"
        "dropped" -> "DROPPED"
        "plan_to_watch" -> "PLANNING"
        "on_hold" -> "PAUSED"
        else -> "WATCHING"
    }

    companion object {
        private const val API = "https://api.myanimelist.net/v2"

        /** Génère un code_verifier PKCE valide (64 caractères alphanumériques, méthode plain supportée par MAL). */
        fun generatePkceVerifier(): String {
            val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
            val rnd = SecureRandom()
            return buildString(64) {
                repeat(64) { append(chars[rnd.nextInt(chars.length)]) }
            }
        }

        fun pkceAuthorizeUrl(clientId: String, verifier: String, redirectUri: String? = null): String = buildString {
            append("https://myanimelist.net/v1/oauth2/authorize?response_type=code")
            append("&client_id=").append(URLEncoder.encode(clientId.trim(), "UTF-8"))
            append("&code_challenge=").append(URLEncoder.encode(verifier, "UTF-8"))
            append("&code_challenge_method=plain")
            if (!redirectUri.isNullOrBlank()) {
                append("&redirect_uri=").append(URLEncoder.encode(redirectUri.trim(), "UTF-8"))
            }
        }
    }
}

// ------------------------------------------------------------------ Shikimori

class ShikimoriService(private val http: OkHttpClient) : TrackerService {
    override val id = "SHIKIMORI"

    override suspend fun whoAmI(account: dev.endlesssea.data.db.TrackerAccountEntity): String? =
        withContext(Dispatchers.IO) {
            val token = account.accessToken ?: return@withContext null
            val body = http.getJson("$API/users/whoami", token)
            JSONObject(body).optString("nickname").takeIf { it.isNotBlank() }
        }

    override suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
    ): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val url = "$API/animes?search=" + URLEncoder.encode(query, "UTF-8") +
            "&limit=10&order=popularity"
        val body = http.getJson(url)
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONObject(i) ?: return@mapNotNull null
            val rawImg = a.optJSONObject("image")?.optString("original").orEmpty()
            val poster = if (rawImg.startsWith("/")) "https://shikimori.one$rawImg" else rawImg.takeIf { it.startsWith("http") }
            TrackerSearchHit(
                remoteId = a.optInt("id").toString(),
                title = a.optString("name"),
                totalEpisodes = a.optInt("episodes").takeIf { it > 0 },
                posterUrl = poster,
                year = a.optString("aired_on").take(4).toIntOrNull(),
            )
        }
    }

    override suspend fun details(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): TrackerDetails? = withContext(Dispatchers.IO) {
        if (remoteId.toLongOrNull() == null) return@withContext null
        val root = JSONObject(http.getJson("$API/animes/$remoteId", account.accessToken))
        val rawImg = root.optJSONObject("image")?.optString("original").orEmpty()
        val poster = if (rawImg.startsWith("/")) "https://shikimori.one$rawImg" else rawImg.takeIf { it.startsWith("http") }
        val genres = root.optJSONArray("genres")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
        }.orEmpty()
        TrackerDetails(
            posterUrl = poster,
            synopsis = root.optString("description").takeIf { it.isNotBlank() && it != "null" },
            year = root.optString("aired_on").take(4).toIntOrNull(),
            title = root.optString("name").takeIf { it.isNotBlank() },
            genres = genres,
        )
    }

    override suspend fun readProgress(account: dev.endlesssea.data.db.TrackerAccountEntity, remoteId: String): RemoteTrackerProgress? = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: throw TrackerError("Compte non connecté")
        require(remoteId.toLongOrNull() != null)
        val user = JSONObject(http.getJson("$API/users/whoami", token)).getLong("id")
        require(user > 0)
        val rates = JSONArray(http.getJson("$API/v2/user_rates?user_id=$user&target_id=$remoteId&target_type=Anime", token))
        val entry = (0 until rates.length()).map { rates.getJSONObject(it) }
            .firstOrNull { it.optString("target_id") == remoteId && it.optString("target_type") == "Anime" }
            ?: return@withContext null
        RemoteTrackerProgress(entry.getInt("episodes"), when (entry.getString("status")) {
            "completed" -> "COMPLETED"
            "dropped" -> "DROPPED"
            "planned" -> "PLANNING"
            "on_hold" -> "PAUSED"
            else -> "WATCHING"
        })
    }

    override suspend fun pushProgress(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val token = account.accessToken ?: return@withContext false
        val shikiStatus = when {
            totalEpisodes != null && totalEpisodes > 0 && progress >= totalEpisodes -> "completed"
            status.equals("COMPLETED", true) -> "completed"
            status.equals("DROPPED", true) -> "dropped"
            status.equals("PLANNING", true) -> "planned"
            status.equals("PAUSED", true) -> "on_hold"
            else -> "watching"
        }
        val user = JSONObject(http.getJson("$API/users/whoami", token)).optLong("id")
        if (user <= 0 || remoteId.toLongOrNull() == null) return@withContext false
        val rates = JSONArray(http.getJson("$API/v2/user_rates?user_id=$user&target_id=$remoteId&target_type=Anime", token))
        val rateId = (0 until rates.length()).mapNotNull { index -> rates.optJSONObject(index) }
            .firstOrNull { it.optString("target_id") == remoteId && it.optString("target_type") == "Anime" }
            ?.optLong("id")?.takeIf { it > 0 }
        val fields = JSONObject().put("episodes", progress).put("status", shikiStatus)
        if (rateId == null) fields.put("user_id", user).put("target_id", remoteId.toLong()).put("target_type", "Anime")
        val payload = JSONObject().put("user_rate", fields).toString().toRequestBody(JSON)
        val request = Request.Builder()
            .url(if (rateId != null) "$API/v2/user_rates/$rateId" else "$API/v2/user_rates")
            .method(if (rateId != null) "PATCH" else "POST", payload)
            .header("Authorization", "Bearer $token")
            .header("User-Agent", TRACKER_UA)
            .build()
        http.call(request)
        true
    }

    data class ShikimoriTokens(val accessToken: String, val refreshToken: String?, val expiresAt: Long)

    suspend fun exchangeAuthCode(
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String,
    ): ShikimoriTokens = withContext(Dispatchers.IO) {
        val form = buildString {
            append("grant_type=authorization_code")
            append("&client_id=").append(URLEncoder.encode(clientId.trim(), "UTF-8"))
            if (clientSecret.isNotBlank()) {
                append("&client_secret=").append(URLEncoder.encode(clientSecret.trim(), "UTF-8"))
            }
            append("&code=").append(URLEncoder.encode(code.trim(), "UTF-8"))
            append("&redirect_uri=").append(URLEncoder.encode(redirectUri.trim(), "UTF-8"))
        }
        val req = Request.Builder()
            .url("https://shikimori.one/oauth/token")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .header("User-Agent", TRACKER_UA)
            .header("Accept", "application/json")
            .build()
        val body = http.call(req)
        val json = JSONObject(body)
        val token = json.optString("access_token").takeIf { it.isNotBlank() }
            ?: throw TrackerError("Shikimori n'a pas renvoyé de jeton")
        val expires = json.optLong("expires_in", 24L * 3600).coerceIn(60L, 365L * 24 * 3600)
        ShikimoriTokens(
            accessToken = token,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresAt = System.currentTimeMillis() + expires * 1000L,
        )
    }

    companion object {
        private const val API = "https://shikimori.one/api"

        fun authorizeUrl(clientId: String, redirectUri: String): String =
            "https://shikimori.one/oauth/authorize?response_type=code&client_id=" +
                URLEncoder.encode(clientId.trim(), "UTF-8") +
                "&redirect_uri=" + URLEncoder.encode(redirectUri.trim(), "UTF-8") +
                "&scope=user_rates"
    }
}

// ------------------------------------------------------------------ TMDB

class TmdbService(private val http: OkHttpClient) : TrackerService {
    override val id = "TMDB"
    private fun JSONObject.text(key: String) = optString(key).takeUnless { it.isBlank() || it == "null" }
    private fun safeLanguage(value: String) =
        value.takeIf { it in setOf("fr-FR", "en-US", "ja-JP", "es-ES", "de-DE", "it-IT", "pt-BR", "ar-SA") } ?: "fr-FR"

    override suspend fun whoAmI(account: dev.endlesssea.data.db.TrackerAccountEntity): String? =
        withContext(Dispatchers.IO) {
            val key = account.apiKey ?: return@withContext null
            val body = http.getJson("$API/configuration?api_key=$key")
            if (JSONObject(body).has("images")) "Clé TMDB valide" else null
        }

    override suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
    ): List<TrackerSearchHit> = search(account, query, "fr-FR")

    suspend fun search(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        query: String,
        language: String,
    ): List<TrackerSearchHit> = withContext(Dispatchers.IO) {
        val key = account.apiKey ?: return@withContext emptyList()
        val url = "$API/search/multi?api_key=$key&include_adult=false&language=${safeLanguage(language)}&query=" +
            URLEncoder.encode(query, "UTF-8")
        val body = http.getJson(url)
        val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val r = arr.optJSONObject(i) ?: return@mapNotNull null
            val kind = r.optString("media_type")
            if (kind != "tv" && kind != "movie") return@mapNotNull null
            TrackerSearchHit(
                remoteId = "$kind:${r.optInt("id")}",
                title = r.text("name") ?: r.text("title") ?: return@mapNotNull null,
                totalEpisodes = r.optInt("number_of_episodes").takeIf { it > 0 },
                posterUrl = r.text("poster_path")?.let { IMAGE_BASE + it },
                year = (r.text("first_air_date") ?: r.text("release_date"))?.take(4)?.toIntOrNull(),
            )
        }
    }

    override suspend fun pushProgress(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        progress: Int,
        totalEpisodes: Int?,
        status: String,
    ): Boolean = false

    override suspend fun details(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
    ): TrackerDetails? = details(account, remoteId, "fr-FR")

    suspend fun details(
        account: dev.endlesssea.data.db.TrackerAccountEntity,
        remoteId: String,
        language: String,
    ): TrackerDetails? = withContext(Dispatchers.IO) {
        val key = account.apiKey ?: return@withContext null
        val parts = remoteId.split(":")
        if (parts.size != 2) return@withContext null
        val (kind, tmdbId) = parts
        val body = http.getJson("$API/$kind/$tmdbId?api_key=$key&language=${safeLanguage(language)}&append_to_response=videos")
        val root = JSONObject(body)
        val videos = root.optJSONObject("videos")?.optJSONArray("results")
        var trailer: String? = null
        if (videos != null) {
            for (i in 0 until videos.length()) {
                val v = videos.optJSONObject(i) ?: continue
                if (!v.optString("site").equals("YouTube", true)) continue
                val key2 = v.optString("key")
                val type = v.optString("type")
                if (type == "Trailer" || type == "Teaser") trailer = "https://www.youtube.com/watch?v=$key2"
                if (type == "Trailer") break
            }
        }
        TrackerDetails(
            posterUrl = root.text("poster_path")?.let { IMAGE_BASE + it },
            bannerUrl = root.text("backdrop_path")?.let { IMAGE_BASE + it },
            trailerUrl = trailer,
            synopsis = root.text("overview"),
            title = root.text("name") ?: root.text("title"),
            genres = root.optJSONArray("genres")?.let { genres ->
                (0 until genres.length()).mapNotNull { genres.optJSONObject(it)?.text("name") }
            }.orEmpty(),
            year = (root.text("first_air_date") ?: root.text("release_date"))?.take(4)?.toIntOrNull(),
        )
    }

    companion object {
        private const val API = "https://api.themoviedb.org/3"
        private const val IMAGE_BASE = "https://image.tmdb.org/t/p/w500"
    }
}

/**
 * Fabrique centralisée : connaît les 9 services anime/films/séries
 * (LocalList, AniList, MAL, Kitsu, Shikimori, Simkl, Trakt, Bangumi, TMDB).
 *
 * Périmètre sans lecture : les anciens services de suivi de lecture ne sont
 * plus instanciés ni proposés. Les comptes/rattachements déjà enregistrés
 * sous leurs identifiants restent en base (aucune purge silencieuse) mais
 * sont ignorés : `TrackerRepository.service(id)` rend `null` pour un id
 * inconnu et chaque appelant traite ce cas sans planter.
 */
object TrackerRegistry {
    fun all(http: OkHttpClient, context: android.content.Context? = null): List<TrackerService> = buildList {
        if (context != null) add(LocalListService(context.applicationContext ?: context, http))
        add(AniListService(http))
        add(MalService(http))
        add(KitsuService(http))
        add(ShikimoriService(http))
        add(SimklService(http))
        add(TraktService(http))
        add(BangumiService(http))
        add(TmdbService(http))
    }

    /** Libellés affichés dans l'interface (écran « Comptes & suivi »). */
    val LABELS: Map<String, String> = mapOf(
        "LOCAL" to "LocalList (Hors-ligne, sans compte)",
        "ANILIST" to "AniList",
        "MAL" to "MyAnimeList",
        "KITSU" to "Kitsu",
        "SHIKIMORI" to "Shikimori",
        "SIMKL" to "Simkl (Films, Séries & Anime)",
        "TRAKT" to "Trakt.tv",
        "BANGUMI" to "Bangumi (bgm.tv)",
        "TMDB" to "TMDB (Affiches & bandes-annonces)",
    )

    val HINTS: Map<String, String> = mapOf(
        "LOCAL" to "Suivi 100 % local sans compte requis : notez vos épisodes, statuts et notes privées sur cet appareil.",
        "ANILIST" to "Connexion en 1 clic (intégrée ou navigateur avec retour automatique endlesssea://auth/anilist).",
        "MAL" to "Connexion OAuth2 PKCE sans secret (retour automatique endlesssea://auth/mal).",
        "KITSU" to "Connectez-vous directement avec votre e-mail et mot de passe Kitsu, ou utilisez un jeton.",
        "SHIKIMORI" to "Connexion OAuth2 intégrée ou via navigateur (redirection endlesssea://auth/shikimori).",
        "SIMKL" to "Créez une application AUTH V2 sur simkl.com/settings/developer, collez son Client ID et validez le code PIN.",
        "TRAKT" to "Connexion OAuth2 intégrée ou via navigateur (redirection endlesssea://auth/trakt) pour vos films et séries.",
        "BANGUMI" to "Renseignez votre jeton personnel Bangumi (next.bgm.tv/demo/access-token).",
        "TMDB" to "themoviedb.org/settings/api → clé API gratuite (v3) pour enrichir affiches, synopsis et bandes-annonces.",
    )

    val TOKEN_PAGES: Map<String, String> = mapOf(
        "LOCAL" to "",
        "ANILIST" to "https://anilist.co/settings/developer",
        "MAL" to "https://myanimelist.net/apiconfig",
        "KITSU" to "https://kitsu.io/settings/account",
        "SHIKIMORI" to "https://shikimori.one/oauth/applications",
        "SIMKL" to "https://simkl.com/settings/developer",
        "TRAKT" to "https://trakt.tv/oauth/applications",
        "BANGUMI" to "https://next.bgm.tv/demo/access-token",
        "TMDB" to "https://www.themoviedb.org/settings/api",
    )

    fun log(tag: String, message: String) = EsLog.e("Tracker", tag, message)
}