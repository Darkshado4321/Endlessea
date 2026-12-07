package dev.endlesssea.extensions.api.model

/** Kinds of resources an extension can provide as a fallback for another source. */
enum class ResourceKind {
    STREAM,
    SUBTITLE,
    TRAILER,
    METADATA,
}

/**
 * Request emitted when the primary source lacks playable streams, subtitles,
 * trailer, or metadata.
 */
data class MissingResourceRequest(
    val title: String,
    val year: Int? = null,
    val mediaType: MediaType = MediaType.OTHER,
    val episodeNumber: Float? = null,
    val season: Int? = null,
    val needed: Set<ResourceKind> = emptySet(),
    val hintUrl: String? = null,
)

/**
 * Resources contributed by another extension when the active source is missing them.
 */
data class MissingResourceResult(
    val links: List<VideoLink> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val trailerUrl: String? = null,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
)
