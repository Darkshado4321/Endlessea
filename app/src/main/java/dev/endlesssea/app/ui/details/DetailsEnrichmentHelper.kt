package dev.endlesssea.app.ui.details

import dev.endlesssea.app.tracking.MetadataEnricher
import dev.endlesssea.app.tracking.StoredTitleExtras
import dev.endlesssea.app.tracking.ThemeSong
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.extensions.api.model.MediaDetails
import org.json.JSONArray
import org.json.JSONObject

/**
 * Helpers de persistance et de fusion des métadonnées/extras (AniList, MAL, TMDB)
 * extraits de [DetailsViewModel].
 */
internal object DetailsEnrichmentHelper {

    suspend fun persistTitleMedia(
        mediaDao: MediaDao,
        mediaId: String,
        trailer: String?,
        themes: List<ThemeSong>,
    ) {
        if (trailer.isNullOrBlank() && themes.isEmpty()) return
        val entity = mediaDao.byId(mediaId) ?: return
        val json = runCatching { JSONObject(entity.externalIdsJson) }.getOrDefault(JSONObject())
        if (!trailer.isNullOrBlank()) json.put("trailer", trailer)
        if (themes.isNotEmpty()) json.put("themes", StoredTitleExtras.encode(themes))
        mediaDao.upsertAll(listOf(entity.copy(externalIdsJson = json.toString())))
    }

    suspend fun persistPublicMetadata(
        mediaDao: MediaDao,
        mediaId: String,
        merged: MediaDetails,
        publicMeta: MetadataEnricher.PublicMeta,
    ) {
        val entity = mediaDao.byId(mediaId) ?: return
        val idsJson = runCatching { JSONObject(entity.externalIdsJson) }.getOrDefault(JSONObject())
        publicMeta.anilistId?.let { if (!idsJson.has("anilist")) idsJson.put("anilist", it.toString()) }
        publicMeta.malId?.let { if (!idsJson.has("mal")) idsJson.put("mal", it.toString()) }
        publicMeta.imdbId?.let { if (!idsJson.has("imdb")) idsJson.put("imdb", it) }
        publicMeta.tmdbId?.let { if (!idsJson.has("tmdb")) idsJson.put("tmdb", it) }
        publicMeta.tvdbId?.let { if (!idsJson.has("tvdb")) idsJson.put("tvdb", it) }
        publicMeta.trailerUrl?.let { if (!idsJson.has("trailer")) idsJson.put("trailer", it) }
        mediaDao.upsertAll(
            listOf(
                entity.copy(
                    posterUrl = entity.posterUrl ?: merged.posterUrl,
                    bannerUrl = entity.bannerUrl ?: merged.bannerUrl,
                    synopsis = entity.synopsis ?: merged.synopsis,
                    year = entity.year ?: merged.year,
                    rating = entity.rating ?: merged.rating,
                    genresJson = if (entity.genresJson == "[]" && merged.genres.isNotEmpty()) {
                        JSONArray(merged.genres).toString()
                    } else entity.genresJson,
                    externalIdsJson = idsJson.toString(),
                ),
            ),
        )
    }
}
