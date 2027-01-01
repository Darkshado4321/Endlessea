package dev.endlesssea.app.tracking

/**
 * §tranche15-E — capacités réelles de chaque service de suivi connecté
 * par l'utilisateur, dites dans l'interface au lieu d'une présentation
 * uniforme trompeuse. Vérifié dans le code des services : lecture de
 * progression, import de liste, envoi de note et métadonnées varient
 * selon le service ; un service de métadonnées n'est pas un tracker.
 * Les noms sont ceux des services que l'utilisateur connecte lui-même :
 * ils restent identifiables (classification, pas renommage silencieux).
 */
object TrackerCapabilities {

    data class Capabilities(
        val pushProgress: Boolean,
        val readProgress: Boolean,
        val importLibrary: Boolean,
        val pushScore: Boolean,
        val metadata: Boolean,
        /** Service de métadonnées seulement, pas de suivi de progression. */
        val metadataOnly: Boolean = false,
    ) {
        /** Libellés courts affichés en puces, dans l'ordre d'usage. */
        fun labelsFr(): List<String> = buildList {
            if (metadataOnly) {
                add("Affiches et infos")
                return@buildList
            }
            if (pushProgress) add("Envoie la progression")
            if (readProgress) add("Lit la progression")
            if (importLibrary) add("Importe la liste")
            if (pushScore) add("Envoie la note")
            if (metadata) add("Affiches et infos")
        }
    }

    private val BY_ID: Map<String, Capabilities> = mapOf(
        "LOCAL" to Capabilities(true, true, true, false, true),
        "ANILIST" to Capabilities(true, true, true, true, true),
        "MAL" to Capabilities(true, true, true, true, true),
        "KITSU" to Capabilities(true, true, true, false, true),
        "SHIKIMORI" to Capabilities(true, true, false, false, true),
        "SIMKL" to Capabilities(true, true, true, true, true),
        "TRAKT" to Capabilities(true, false, false, false, true),
        "BANGUMI" to Capabilities(true, false, false, false, true),
        "TMDB" to Capabilities(
            pushProgress = false, readProgress = false,
            importLibrary = false, pushScore = false,
            metadata = true, metadataOnly = true,
        ),
    )

    fun of(serviceId: String): Capabilities? = BY_ID[serviceId.uppercase()]

    /** Attente avant réessai : en-tête Retry-After borné, sinon repli. */
    fun retryAfterMs(headerValue: String?, fallbackMs: Long): Long {
        val seconds = headerValue?.trim()?.toLongOrNull()
        return if (seconds != null && seconds >= 0) {
            (seconds * 1000L).coerceIn(0L, 60_000L)
        } else {
            fallbackMs.coerceIn(0L, 60_000L)
        }
    }
}
