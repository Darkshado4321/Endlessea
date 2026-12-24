package dev.endlesssea.app.ui.details

import android.content.Context
import dev.endlesssea.app.filler.fillerLabel
import dev.endlesssea.app.filler.parseFillerHtml
import dev.endlesssea.app.people.TitlePeople
import dev.endlesssea.app.people.parseTitlePeople
import dev.endlesssea.app.scene.normalizeTitle
import dev.endlesssea.app.tracking.LocalTitle
import dev.endlesssea.app.tracking.bestPublicMatch
import dev.endlesssea.app.tracking.parsePublicAniList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** Identification, score and filler that work without a tracker account. */
class DetailInsights(private val http: OkHttpClient, private val context: Context) {
    val people = MutableStateFlow(TitlePeople())
    /**
     * §restes-t2 (ES-055) : relations + recommandations parsées de la
     * même réponse AniList que [people] — aucun appel réseau ajouté.
     */
    val related = MutableStateFlow<List<DetailsRelatedTitle>>(emptyList())
    val filler = MutableStateFlow<Map<Int, String>>(emptyMap())
    val local = MutableStateFlow<LocalTitle?>(null)
    val note = MutableStateFlow<String?>(null)

    fun forget(mediaId: String) {
        forgetLocalFollow(context, mediaId)
        local.value = null
        related.value = emptyList()
    }

    suspend fun refresh(mediaId: String, title: String, force: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            if (force) forget(mediaId)
            refreshNow(mediaId, title)
        }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { note.value = "Suivi public indisponible pour le moment" }
    }

    private fun refreshNow(mediaId: String, title: String) {
        val stored = read(mediaId)
        val match = stored ?: identify(title)?.also { save(mediaId, it) }
        local.value = match
        if (match == null) {
            note.value = "Aucun titre public assez proche pour un suivi automatique."
            return
        }
        note.value = "Suivi local sans compte : ${match.title}"
        val body = runCatching { postAniList(peopleQuery(match.anilistId)) }.getOrNull()
        people.value = body?.let {
            runCatching { parseTitlePeople(it) }
                .getOrDefault(TitlePeople(error = "Personnages indisponibles"))
        } ?: TitlePeople(error = "Personnages indisponibles")
        related.value = body?.let { DetailsSimilar.parseAniListRelated(it) }
            ?: emptyList()
        filler.value = runCatching { cachedFiller(match) }.getOrDefault(emptyMap())
    }

    fun score(mediaId: String): Int = read(mediaId)?.score ?: 0

    fun setScore(mediaId: String, score: Int): LocalTitle? {
        val current = read(mediaId) ?: return null
        val updated = current.copy(score = score.coerceIn(0, 10))
        save(mediaId, updated)
        local.value = updated
        return updated
    }

    fun record(mediaId: String, episode: Int) {
        val current = read(mediaId) ?: return
        if (episode <= current.progress) return
        val updated = current.copy(progress = episode)
        save(mediaId, updated)
        local.value = updated
    }

    fun fillerFor(episode: Float): String? = fillerLabel(filler.value[episode.toInt()])

    private fun identify(title: String): LocalTitle? {
        val body = postAniList(searchQuery(title))
        return bestPublicMatch(title, parsePublicAniList(body))
    }

    private fun cachedFiller(match: LocalTitle): Map<Int, String> {
        val cache = File(context.cacheDir, "filler-${match.anilistId}.html")
        val html = if (cache.isFile && cache.length() > 0) cache.readText() else {
            val slug = normalizeTitle(match.title).replace(' ', '-')
            val url = "https://www.animefillerlist.com/shows/$slug"
            val request = Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()
            val page = http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyMap()
                response.body?.string().orEmpty()
            }
            if (!page.contains("Number", ignoreCase = true)) return emptyMap()
            cache.writeText(page)
            page
        }
        return parseFillerHtml(html)
    }

    private fun postAniList(query: String): String {
        val payload = JSONObject().put("query", query).toString()
        val request = Request.Builder().url("https://graphql.anilist.co")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("AniList indisponible")
            response.body?.string().orEmpty()
        }
    }

    private fun file() = File(context.filesDir, "local-follow.json").apply { if (!exists()) writeText("{}") }

    private fun read(mediaId: String): LocalTitle? = runCatching {
        val row = JSONObject(file().readText()).optJSONObject(mediaId) ?: return null
        LocalTitle(row.getInt("anilistId"), row.getString("title"), row.optInt("episodes").takeIf { it > 0 }, row.optInt("progress"), row.optInt("score"))
    }.getOrNull()

    private fun save(mediaId: String, title: LocalTitle) {
        val root = runCatching { JSONObject(file().readText()) }.getOrDefault(JSONObject())
        root.put(mediaId, JSONObject().put("anilistId", title.anilistId).put("title", title.title).put("episodes", title.episodes ?: 0).put("progress", title.progress).put("score", title.score))
        file().writeText(root.toString())
    }
}

private fun searchQuery(title: String): String {
    val safe = title.replace("\\", "").replace("\"", "").take(80)
    return "query { Page(perPage: 5) { media(search: \"$safe\", type: ANIME) { id title { romaji english native } episodes } } }"
}

// Même requête qu'avant, champs bornés en plus pour ES-055 : couverture/
// année/note des relations et recommandations (8 max). Aucun appel ajouté.
private fun peopleQuery(id: Int) = """query { Media(id: $id, type: ANIME) { id characters(perPage: 8, sort: ROLE) { edges { role node { name { full } image { medium } } voiceActors(language: JAPANESE) { name { full } } } } staff(perPage: 6) { edges { role node { name { full } } } } relations { edges { relationType node { id type format seasonYear averageScore coverImage { large } title { romaji english } } } } recommendations(perPage: 8, sort: RATING_DESC) { nodes { mediaRecommendation { id type format seasonYear averageScore coverImage { large } title { romaji english } } } } } }"""

fun fillerShowUrl(title: String): String = "https://www.animefillerlist.com/shows/" + URLEncoder.encode(title, "UTF-8")

fun forgetLocalFollow(context: Context, mediaId: String) {
    val file = File(context.filesDir, "local-follow.json")
    if (!file.isFile) return
    runCatching {
        val root = JSONObject(file.readText())
        root.remove(mediaId)
        file.writeText(root.toString())
    }
}

fun recordLocalEpisode(context: Context, mediaId: String, episode: Int) {
    if (episode <= 0) return
    val file = File(context.filesDir, "local-follow.json")
    if (!file.isFile) return
    runCatching {
        val root = JSONObject(file.readText())
        val row = root.optJSONObject(mediaId) ?: return
        if (episode <= row.optInt("progress")) return
        row.put("progress", episode)
        root.put(mediaId, row)
        file.writeText(root.toString())
    }
}
