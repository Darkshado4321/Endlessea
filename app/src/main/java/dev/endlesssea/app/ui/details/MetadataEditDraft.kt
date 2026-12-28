package dev.endlesssea.app.ui.details

import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaStatus
import org.json.JSONArray
import org.json.JSONObject

/** Métadonnées éditables localement, préremplies depuis la fiche existante. */
internal data class MetadataEditDraft(
    val title: String? = null,
    val coverUri: String? = null,
    val synopsis: String? = null,
    val year: Int? = null,
    val genres: List<String>? = null,
    val studios: List<String>? = null,
    val status: String? = null,
    val altTitles: List<String>? = null,
    val bannerUrl: String? = null,
    val languages: List<String>? = null,
    val episodeCount: Int? = null,
    val durationMin: Int? = null,
    val rating: Double? = null,
    val externalIds: Map<String, String>? = null,
)

internal fun csvMetadata(raw: String): List<String> = raw.split(',')
    .map(String::trim).filter(String::isNotEmpty).distinct()

internal fun externalIdsMetadata(raw: String): Map<String, String> = runCatching {
    val json = JSONObject(raw.ifBlank { "{}" })
    json.keys().asSequence().associateWith { json.optString(it) }.filterValues(String::isNotBlank)
}.getOrDefault(emptyMap())

internal data class AppliedMetadata(val entity: MediaEntity, val details: MediaDetails?)

/** Applique le brouillon sans perdre les champs enrichis hors constructeur. */
internal fun applyMetadataDraft(old: MediaEntity, current: MediaDetails?, draft: MetadataEditDraft): AppliedMetadata {
    val title = draft.title?.trim()?.takeIf(String::isNotBlank)
    val cover = draft.coverUri?.trim()?.takeIf(String::isNotBlank)
    val synopsis = draft.synopsis?.trim()?.takeIf(String::isNotBlank) ?: old.synopsis
    val year = draft.year?.takeIf { it in 1800..2200 } ?: old.year
    val genres = draft.genres ?: current?.genres.orEmpty()
    val studios = draft.studios ?: current?.studios.orEmpty()
    val altTitles = draft.altTitles ?: current?.altTitles.orEmpty()
    val languages = draft.languages ?: current?.languages.orEmpty().map { it.name }
    val statusRaw = draft.status?.takeIf(String::isNotBlank) ?: old.status
    val ids = draft.externalIds ?: runCatching {
        val json = JSONObject(old.externalIdsJson); json.keys().asSequence().associateWith { json.optString(it) }
    }.getOrDefault(emptyMap())
    fun array(values: List<String>) = JSONArray(values).toString()
    val entity = old.copy(
        customTitle = title, customCoverUri = cover, synopsis = synopsis, year = year,
        genresJson = array(genres), studiosJson = array(studios), altTitlesJson = array(altTitles),
        languagesJson = array(languages), status = statusRaw,
        bannerUrl = draft.bannerUrl?.trim()?.takeIf(String::isNotBlank) ?: old.bannerUrl,
        episodeCount = draft.episodeCount ?: old.episodeCount,
        durationMin = draft.durationMin ?: old.durationMin,
        rating = draft.rating ?: old.rating,
        externalIdsJson = JSONObject(ids).toString(),
    )
    val details = current?.copy(
        title = title ?: old.title, posterUrl = cover ?: old.posterUrl, synopsis = synopsis,
        year = year, genres = genres, studios = studios, altTitles = altTitles,
        bannerUrl = entity.bannerUrl, episodeCount = entity.episodeCount,
        durationMin = entity.durationMin, externalIds = ids,
        languages = languages.mapNotNull { raw -> AudioLang.entries.firstOrNull { it.name.equals(raw, true) } },
        status = runCatching { MediaStatus.valueOf(statusRaw.orEmpty()) }.getOrDefault(current.status),
    )?.also { copy ->
        copy.trailerUrl = current.trailerUrl; copy.characters = current.characters
        copy.rating = entity.rating ?: current.rating; copy.ratingCount = current.ratingCount
        copy.related = current.related
    }
    return AppliedMetadata(entity, details)
}
