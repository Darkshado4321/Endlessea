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

/** Pushes a 1–10 score. A missing account or an unsupported service returns false and keeps the local score. */
suspend fun pushScore(
    http: OkHttpClient,
    account: TrackerAccountEntity,
    remoteId: String,
    scoreOutOfTen: Int,
): Boolean = withContext(Dispatchers.IO) {
    val score = scoreOutOfTen.coerceIn(1, 10)
    runCatching {
        when (account.service) {
            "ANILIST" -> pushAniList(http, account.accessToken ?: return@withContext false, remoteId, score)
            "MAL" -> pushMal(http, account.accessToken ?: return@withContext false, remoteId, score)
            "SIMKL" -> pushSimkl(http, account, remoteId, score)
            else -> false
        }
    }.getOrDefault(false)
}

private fun pushAniList(http: OkHttpClient, token: String, remoteId: String, score: Int): Boolean {
    val id = remoteId.toIntOrNull() ?: return false
    val query = """mutation (${'$'}id: Int, ${'$'}score: Int) { SaveMediaListEntry(mediaId: ${'$'}id, scoreRaw: ${'$'}score) { id } }"""
    val payload = JSONObject().put("query", query).put("variables", JSONObject().put("id", id).put("score", anilistScoreRaw(score))).toString()
    val body = post(http, "https://graphql.anilist.co", payload, token, json = true)
    val root = JSONObject(body)
    return root.has("data") && !root.has("errors")
}

private fun pushMal(http: OkHttpClient, token: String, remoteId: String, score: Int): Boolean {
    if (remoteId.toLongOrNull() == null) return false
    val request = Request.Builder()
        .url("https://api.myanimelist.net/v2/anime/$remoteId/my_list_status")
        .put("score=$score".toRequestBody("application/x-www-form-urlencoded".toMediaType()))
        .header("Authorization", "Bearer $token")
        .header("User-Agent", "EndlessSea/2.0")
        .build()
    return http.newCall(request).execute().use { it.isSuccessful }
}

private fun pushSimkl(http: OkHttpClient, account: TrackerAccountEntity, remoteId: String, score: Int): Boolean {
    val clientId = account.clientId ?: return false
    val token = account.accessToken ?: return false
    val id = remoteId.substringAfter(':').substringAfterLast(':').toLongOrNull() ?: return false
    val kind = when {
        remoteId.startsWith("movie") -> "movies"
        remoteId.startsWith("tv") -> "shows"
        else -> "anime"
    }
    val body = JSONObject().put(kind, JSONArray().put(JSONObject().put("rating", score).put("ids", JSONObject().put("simkl", id)))).toString()
    val request = Request.Builder()
        .url("https://api.simkl.com/sync/ratings")
        .post(body.toRequestBody("application/json".toMediaType()))
        .header("Authorization", "Bearer $token")
        .header("simkl-api-key", clientId)
        .build()
    return http.newCall(request).execute().use { it.isSuccessful }
}

private fun post(http: OkHttpClient, url: String, payload: String, token: String, json: Boolean): String {
    val request = Request.Builder().url(url)
        .post(payload.toRequestBody("application/json".toMediaType()))
        .header("Authorization", if (json) "Bearer $token" else token)
        .header("Accept", "application/json")
        .build()
    return http.newCall(request).execute().use { response ->
        if (!response.isSuccessful) error("HTTP ${response.code}")
        response.body?.string().orEmpty()
    }
}
