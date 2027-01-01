package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.VideoLink

/** §29 Watchlist : statuts de suivi (chaînés aux chips de la fiche + filtre bibliothèque). */
val WATCH_STATUSES = listOf("NONE", "WISHLIST", "WATCHING", "COMPLETED", "DROPPED")

fun watchStatusLabel(status: String) = when (status) {
    "WISHLIST" -> "À regarder"
    "WATCHING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "DROPPED" -> "Abandonné"
    else -> "Sans statut"
}

/** Ligne « Sur l'appareil » §hors-ligne : fichier téléchargé disponible sur cette fiche. */
data class DeviceFileUi(
    val id: String,
    val label: String,
    val sizeBytes: Long,
    val targetUri: String,
    /** §hors-ligne : épisode correspondant, pour marquer la liste d'épisodes. */
    val episodeId: String? = null,
    /** Chemin lisible (« downloads/Source/Série ») affiché sous le titre. */
    val location: String = "",
    val managedDownload: Boolean = true,
)

data class DetailsUiState(
    val loading: Boolean = true,
    val details: MediaDetails? = null,
    val episodes: List<Episode> = emptyList(),
    /** §episodes-en-continu : une page d'episodes supplementaire est disponible. */
    val canLoadMoreEpisodes: Boolean = false,
    /** Chargement de la page d'episodes suivante en cours. */
    val loadingMoreEpisodes: Boolean = false,
    /** Derniere page d'episodes demandee (la page 1 vient de load()). */
    val episodesPage: Int = 1,
    val inLibrary: Boolean = false,
    val favorite: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    // Liens déjà résolus pour l'épisode demandé (clé = id d'épisode)
    val linksByEpisode: Map<String, List<VideoLink>> = emptyMap(),
    /** Statut de chaque candidat : extrait n'implique jamais vérifié. Clé interne = URL. */
    val streamVerificationByEpisode: Map<String, Map<String, StreamVerification>> = emptyMap(),
    /**
     * §pas-de-serveur : raison exacte pour laquelle aucun lien n'est sorti pour
     * cet épisode (erreur de script de l'extension, délai, captcha…). Sans elle,
     * l'écran affichait « Aucun serveur trouvé » et l'utilisateur n'avait aucun
     * moyen de savoir si c'était le réseau, le site ou l'extension.
     */
    val linksErrorByEpisode: Map<String, String> = emptyMap(),
    val linksLoadingEpisode: String? = null,
    /** « Tout télécharger » en cours (sélection auto meilleure qualité directe). */
    val batchRunning: Boolean = false,
    /** Prochain épisode à lancer : reprise en cours, sinon le premier non vu. */
    val resumeEpisodeId: String? = null,
    val resumeLabel: String? = null,
    val resumePositionMs: Long? = null,
    val resumeHasProgress: Boolean = false,
    val resumeResolved: Boolean = false,
    /** Statut watchlist §29 : NONE / WISHLIST / WATCHING / COMPLETED / DROPPED. */
    val libraryStatus: String = "NONE",
    /** §hors-ligne : fichiers présents sur l'appareil pour cette fiche. */
    val deviceFiles: List<DeviceFileUi> = emptyList(),
    /** Recherche publique d'une bande-annonce quand la source n'en donne pas. */
    val trailerLoading: Boolean = false,
    /** Temps d'ouverture complet de la fiche en millisecondes. */
    val loadDurationMs: Long? = null,
)
