package dev.endlesssea.app.ui.explore

import dev.endlesssea.extensions.api.model.MediaType

/** Genre metadata is available for cached details ; unknown values do not match a filter. */
internal fun filterExploreRows(
    rows: List<ExploreRowUi>,
    genre: String?,
    year: Int?,
    typeLabel: String?,
): List<ExploreRowUi> {
    val type = when (typeLabel) {
        "Anime" -> MediaType.ANIME
        "Film" -> MediaType.MOVIE
        "Série" -> MediaType.SERIES
        "OVA" -> MediaType.OVA
        "ONA" -> MediaType.ONA
        "Spécial", "SPECIAL" -> MediaType.SPECIAL
        else -> null
    }
    // §audit-13b : les libellés du dialogue sont français, les genres
    // des fiches sont ceux des sources (souvent anglais AniList) :
    // sans synonymes, « Aventure/Comédie/SF » ne matchait presque rien.
    val genreAliases = when (genre) {
        "Aventure" -> setOf("Aventure", "Adventure")
        "Comédie" -> setOf("Comédie", "Comedy")
        "Fantastique" -> setOf("Fantastique", "Fantasy")
        "Horreur" -> setOf("Horreur", "Horror")
        "SF" -> setOf("SF", "Sci-Fi", "Science Fiction")
        else -> setOfNotNull(genre)
    }
    return rows.map { row ->
        row.copy(items = row.items.filter { item ->
            (genre == null || item.genres.any { g ->
                genreAliases.any { g.equals(it, ignoreCase = true) }
            }) &&
                (year == null || item.year == year) &&
                (typeLabel == null || (type != null && item.type == type))
        })
    }.filter { it.items.isNotEmpty() }
}
