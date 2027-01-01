package dev.endlesssea.app.ui.details

import dev.endlesssea.core.util.FileNames
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaStatus
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.json.JSONArray
import org.json.JSONObject


internal fun logMetadataImportEvent(
    service: String, message: String, mediaId: String, remoteId: String, fields: Set<String>? = null,
) = EsLog.i(
    "MetadataImport", service, message,
    "media=$mediaId remote=$remoteId" + (fields?.let { " fields=${it.sorted()}" } ?: ""),
)

internal fun logMetadataImportFailure(
    service: String, mediaId: String, remoteId: String, fields: Set<String>, error: Throwable,
) = EsLog.e(
    category = "MetadataImport", component = service,
    message = error.message ?: error.javaClass.simpleName,
    details = "media=$mediaId remote=$remoteId fields=${fields.sorted()}\n" +
        error.stackTraceToString().take(500),
)

/**
 * Decode les identifiants historiques sans faire echouer un import si une
 * ancienne version (ou une extension) a stocke une valeur vide/malformee.
 */
internal fun mutableExternalIds(raw: String?): JSONObject = runCatching {
    raw?.takeIf { it.isNotBlank() }?.let(::JSONObject) ?: JSONObject()
}.getOrElse { JSONObject() }

internal fun extensionForStream(link: VideoLink): String = when (link.streamType) {
    StreamType.HLS -> ".ts"
    StreamType.DIRECT_FILE ->
        runCatching { java.net.URI(link.url).path.substringAfterLast('.', "").lowercase() }.getOrDefault("")
            .let { if (it in setOf("mp4", "mkv", "webm", "ts", "m4v", "avi", "mov")) ".$it" else ".mp4" }
    else -> ".mp4"
}

internal fun MediaDetails.toEntity(mediaId: String, extensionId: String) = MediaEntity(
    // Clef primaire = "<identifiant de source>:<clef du media>", calculee par
    // l'appelant. L'identifiant porte par la fiche vient de la source et ne
    // sert pas d'index local.
    id = mediaId,
    extensionId = extensionId,
    type = type.name,
    title = title,
    titleKey = FileNames.normalizedKey(title),
    synopsis = synopsis,
    posterUrl = posterUrl,
    bannerUrl = bannerUrl,
    year = year,
    status = status.name,
    rating = rating,
    episodeCount = episodeCount,
    durationMin = durationMin,
    // Sérialisation confiée au constructeur JSON : les titres contiennent des
    // guillemets et des barres obliques qu'une concaténation manuelle casse.
    genresJson = JSONArray(genres).toString(),
    altTitlesJson = JSONArray(altTitles).toString(),
    studiosJson = JSONArray(studios).toString(),
    languagesJson = JSONArray(languages.map { it.name }).toString(),
    externalIdsJson = JSONObject(externalIds).toString(),
)

internal fun Episode.toEntity(parentMediaId: String) = EpisodeEntity(
    id = id,
    mediaId = parentMediaId,
    season = season,
    number = number,
    title = title,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
    data = data,
)

internal fun EpisodeEntity.toEpisode() = Episode(
    id = id,
    number = number,
    season = season,
    title = title,
    thumbnailUrl = thumbnailUrl,
    durationMs = durationMs,
    data = data,
)

internal fun MediaEntity.toDetails(mediaKey: String) = MediaDetails(
    id = id,  // deja la clef locale complete

    url = mediaKey,
    title = customTitle ?: title,
    altTitles = runCatching {
        val a = JSONArray(altTitlesJson)
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList()),
    synopsis = synopsis,
    posterUrl = customCoverUri ?: posterUrl,
    bannerUrl = bannerUrl,
    type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.ANIME),
    year = year,
    status = runCatching { MediaStatus.valueOf(status ?: "UNKNOWN") }.getOrDefault(MediaStatus.UNKNOWN),
    episodeCount = episodeCount,
    durationMin = durationMin,
    studios = runCatching {
        val a = JSONArray(studiosJson)
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList()),
    genres = runCatching {
        val a = JSONArray(genresJson)
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList()),
    languages = runCatching {
        val a = JSONArray(languagesJson)
        (0 until a.length()).mapNotNull { index ->
            runCatching { AudioLang.valueOf(a.getString(index)) }.getOrNull()
        }
    }.getOrDefault(emptyList()),
    externalIds = runCatching {
        val obj = JSONObject(externalIdsJson)
        obj.keys().asSequence().associateWith { key -> obj.optString(key) }
    }.getOrDefault(emptyMap()),
).apply {
    this.rating = this@toDetails.rating
}
