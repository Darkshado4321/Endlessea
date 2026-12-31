package dev.endlesssea.app.ui.details

import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import org.json.JSONArray

internal data class CustomMetadataEdit(val entity: MediaEntity, val details: MediaDetails?)

/** Applies the same editable metadata fields to Room and the visible details model. */
internal fun applyCustomMetadataEdit(
    old: MediaEntity,
    current: MediaDetails?,
    customTitle: String?,
    customCoverUri: String?,
    synopsis: String?,
    genres: List<String>?,
    year: Int?,
    mediaType: MediaType?,
): CustomMetadataEdit {
    val title = customTitle?.trim()?.takeIf(String::isNotBlank)
    val cover = customCoverUri?.trim()?.takeIf(String::isNotBlank)
    val summary = synopsis?.trim()?.takeIf(String::isNotBlank) ?: old.synopsis
    val savedGenres = runCatching {
        val array = JSONArray(old.genresJson)
        List(array.length()) { array.optString(it) }.filter(String::isNotBlank)
    }.getOrDefault(emptyList())
    val cleanGenres = genres?.map { it.trim() }?.filter(String::isNotBlank)?.distinct() ?: savedGenres
    val type = mediaType?.name ?: old.type
    val externalIds = if (old.extensionId == "local") {
        runCatching { org.json.JSONObject(old.externalIdsJson) }.getOrElse { org.json.JSONObject() }
            .put("local_manual_meta", true)
            .put("local_media_type", mediaType != null)
            .toString()
    } else old.externalIdsJson
    val entity = old.copy(
        customTitle = title,
        customCoverUri = cover,
        synopsis = summary,
        genresJson = JSONArray(cleanGenres).toString(),
        year = year ?: old.year,
        type = type,
        titleKey = FileNames.normalizedKey(title ?: old.title),
        externalIdsJson = externalIds,
    )
    val visible = current?.copy(
        title = title ?: old.title,
        posterUrl = cover ?: old.posterUrl,
        synopsis = summary,
        genres = cleanGenres,
        year = year ?: old.year,
        type = mediaType ?: current.type,
    )?.also {
        it.trailerUrl = current.trailerUrl
        it.characters = current.characters
        it.rating = current.rating
        it.ratingCount = current.ratingCount
    }
    return CustomMetadataEdit(entity, visible)
}
