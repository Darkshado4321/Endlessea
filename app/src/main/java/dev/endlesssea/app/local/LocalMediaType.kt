package dev.endlesssea.app.local

/** The four editable labels used for local folders and downloaded groups. */
object LocalMediaType {

    // §optimisation-vitesse : Regex pré-compilés une fois. [infer] est
    // appelé pour chaque groupe/dossier au scan local.
    private val reTrailingEpisode = Regex("""[ ._-](\d{2,4})\s*$""")
    private val reMovieMarker = Regex("""(?:^|[\s._-])(film|movie|cinema)(?:$|[\s._-])""")
    private val reSeriesMarker = Regex("""(?:saison|season)[ ._-]*\d+|\bs\d{1,2}[ ._-]?e\d{1,3}\b""")

    const val ANIME = "ANIME"
    const val SERIES = "SERIES"
    const val MOVIE = "MOVIE"
    const val OTHER = "OTHER"

    val options: List<Pair<String, String>> = listOf(
        ANIME to "Anime",
        SERIES to "Série",
        MOVIE to "Film",
        OTHER to "Autre",
    )

    fun normalize(value: String?): String = when (value?.trim()?.uppercase()) {
        ANIME -> ANIME
        SERIES -> SERIES
        MOVIE -> MOVIE
        else -> OTHER
    }

    /**
     * Indice tiré des noms de fichiers uniquement ; l'utilisateur peut toujours
     * corriger le type depuis l'éditeur de métadonnées de la fiche.
     */
    fun infer(names: List<String>): String {
        val text = names.joinToString(" ").lowercase(java.util.Locale.ROOT)
        // Numéro d'épisode en fin de nom (« One Piece 03 »), en excluant les
        // années pour ne pas prendre « Film 2014 » pour un épisode 2014.
        val trailingEpisode = reTrailingEpisode
        val looksEpisodic = names.any { raw ->
            val base = raw.substringBeforeLast('.')
            trailingEpisode.find(base)?.groupValues?.get(1)?.let { n ->
                !(n.length == 4 && (n.startsWith("19") || n.startsWith("20")))
            } == true
        }
        return when {
            reMovieMarker.containsMatchIn(text) -> MOVIE
            reSeriesMarker.containsMatchIn(text) -> SERIES
            // §bibliotheque-locale : un dossier qui ne contient qu'un seul fichier,
            // sans aucune marque d'épisode, décrit un film. Le classer en ANIME
            // affichait « 1 épisode » pour un long métrage.
            names.size == 1 && !looksEpisodic -> MOVIE
            else -> ANIME
        }
    }
}
