package dev.endlesssea.app.ui.details

/**
 * §import-selectif : champs qu'un import de metadonnees peut remplacer.
 *
 * Importer depuis AniList ou TMDB ecrasait tout d'un bloc. On veut souvent
 * un seul element — recuperer le synopsis sans perdre l'affiche choisie.
 * Chaque cle correspond a une case dans la fenetre de confirmation.
 */
object MetadataField {
    const val TITLE = "title"
    const val COVER = "cover"
    const val BANNER = "banner"
    const val SYNOPSIS = "synopsis"
    const val YEAR = "year"
    const val GENRES = "genres"

    /** Ordre d'affichage, avec le libelle montre a l'utilisateur. */
    val LABELS: List<Pair<String, String>> = listOf(
        TITLE to "Titre",
        COVER to "Affiche",
        BANNER to "Bannière",
        SYNOPSIS to "Synopsis",
        YEAR to "Année",
        GENRES to "Genres",
    )

    val ALL: Set<String> = LABELS.map { it.first }.toSet()
}
