package dev.endlesssea.app.ui.details

/** Champs réellement éditables localement, indépendamment de la source distante. */
internal data class MetadataEditDraft(
    val title: String? = null,
    val coverUri: String? = null,
    val synopsis: String? = null,
    val year: Int? = null,
    val genres: List<String>? = null,
    val studios: List<String>? = null,
    val status: String? = null,
)

internal fun csvMetadata(raw: String): List<String> = raw.split(',')
    .map(String::trim).filter(String::isNotEmpty).distinct()
