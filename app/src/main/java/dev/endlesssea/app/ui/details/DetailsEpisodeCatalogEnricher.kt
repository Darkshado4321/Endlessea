package dev.endlesssea.app.ui.details

import dev.endlesssea.app.skip.cleanPlaybackTitle
import dev.endlesssea.app.tracking.TrackerRepository
import dev.endlesssea.app.tracking.mergeCatalog
import dev.endlesssea.app.tracking.parseAniZipEpisodes
import dev.endlesssea.app.tracking.parseJikanEpisodes
import dev.endlesssea.app.tracking.parseTmdbSeason
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Enrichit les épisodes incomplets sans mêler réseau, fusion de catalogues et
 * état Compose dans `DetailsViewModel`.
 *
 * Une exécution effectue au plus une recherche AniList, un catalogue AniZip ou
 * Jikan et une saison TMDB. Les URL d'identifiants restent strictement bornées.
 */
internal object DetailsEpisodeCatalogEnricher {

    internal fun safeExternalId(raw: String?): String? =
        raw?.trim()?.takeIf { it.matches(Regex("[A-Za-z0-9:_-]{1,40}")) }

    suspend fun enrich(
        details: MediaDetails,
        episodes: List<Episode>,
        isLocal: Boolean,
        mediaId: String,
        trackers: TrackerRepository,
        http: OkHttpClient,
        metadataLanguage: String,
    ): List<Episode> {
        val needsLookup = episodes.isNotEmpty() &&
            (isLocal || episodes.any { it.title.isNullOrBlank() || it.thumbnailUrl.isNullOrBlank() })
        if (!needsLookup) return episodes

        val ids = details.externalIds
        val link = runCatching { trackers.linkOf(mediaId) }.getOrNull()
        var anilist = safeExternalId(ids["anilist"] ?: ids["anilist_id"])
            ?: link?.takeIf { it.service == "ANILIST" }?.let { safeExternalId(it.remoteId.substringAfter(':')) }
        var mal = safeExternalId(ids["mal"] ?: ids["mal_id"])
            ?: link?.takeIf { it.service == "MAL" }?.let { safeExternalId(it.remoteId.substringAfter(':')) }

        if (anilist == null && mal == null && details.title.isNotBlank()) {
            val dollar = '$'
            val payload = JSONObject()
                .put("query", "query(${dollar}search:String){Page(perPage:1){media(search:${dollar}search,type:ANIME,sort:SEARCH_MATCH){id idMal}}}")
                .put(
                    "variables",
                    JSONObject().put(
                        "search",
                        cleanPlaybackTitle(details.title).ifBlank { details.title }.take(80),
                    ),
                )
            val raw = runCatching {
                http.newCall(
                    Request.Builder()
                        .url("https://graphql.anilist.co")
                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .header("Accept", "application/json")
                        .header("User-Agent", "EndlessSea")
                        .build(),
                ).execute().use { response -> if (response.isSuccessful) response.body?.string() else null }
            }.getOrNull()
            raw?.let { body ->
                val media = JSONObject(body).optJSONObject("data")
                    ?.optJSONObject("Page")?.optJSONArray("media")?.optJSONObject(0)
                anilist = media?.optInt("id")?.takeIf { it > 0 }?.toString()
                mal = media?.optInt("idMal")?.takeIf { it > 0 }?.toString()
            }
        }

        val catalog = when {
            !anilist.isNullOrBlank() -> getJson(http, "https://api.ani.zip/mappings?anilist_id=$anilist")
                ?.let(::parseAniZipEpisodes)
            !mal.isNullOrBlank() -> getJson(http, "https://api.ani.zip/mappings?mal_id=$mal")
                ?.let(::parseAniZipEpisodes)
                ?: getJson(http, "https://api.jikan.moe/v4/anime/$mal/episodes?page=1")
                    ?.let(::parseJikanEpisodes)
            else -> null
        }.orEmpty()

        var merged = mergeCatalog(episodes, catalog)
        val tmdb = ids["tmdb"] ?: ids["tmdb_id"]
        if (merged.any { it.thumbnailUrl.isNullOrBlank() } && !tmdb.isNullOrBlank()) {
            val account = runCatching { trackers.accounts.first() }.getOrNull()
                ?.firstOrNull { it.service == "TMDB" && it.enabled && !it.apiKey.isNullOrBlank() }
            val key = account?.apiKey
            val season = (merged.firstOrNull { it.thumbnailUrl.isNullOrBlank() }?.season ?: 1).coerceIn(1, 20)
            val tmdbId = safeExternalId(tmdb)
            if (!key.isNullOrBlank() && tmdbId != null && details.type != MediaType.MOVIE) {
                val encodedKey = URLEncoder.encode(key, "UTF-8")
                val encodedLanguage = URLEncoder.encode(metadataLanguage, "UTF-8")
                getJson(
                    http,
                    "https://api.themoviedb.org/3/tv/$tmdbId/season/$season?api_key=$encodedKey&language=$encodedLanguage",
                )?.let(::parseTmdbSeason)?.let { merged = mergeCatalog(merged, it) }
            }
        }
        return merged
    }

    private fun getJson(http: OkHttpClient, url: String): String? = runCatching {
        http.newCall(
            Request.Builder().url(url).header("Accept", "application/json")
                .header("User-Agent", "EndlessSea").build(),
        ).execute().use { response ->
            if (!response.isSuccessful) {
                EsLog.e("Metadata", "EpisodeCatalog", "HTTP ${response.code}", url.substringBefore('?'))
                return null
            }
            response.body?.string()
        }
    }.onFailure {
        EsLog.e("Metadata", "EpisodeCatalog", "Catalogue indisponible", it.javaClass.simpleName)
    }.getOrNull()
}
