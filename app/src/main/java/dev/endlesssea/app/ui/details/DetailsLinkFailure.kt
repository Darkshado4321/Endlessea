package dev.endlesssea.app.ui.details

import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.extensions.api.model.Episode

/**
 * §pas-de-serveur : quand une source n'a rendu aucun lien, l'écran affichait
 * « Aucun serveur trouvé » sans dire si c'était le réseau, le site ou
 * l'extension. Ces trois fonctions gardent la raison réelle et la mettent à la
 * disposition de la fiche, épisode par épisode.
 */
internal fun raisonEchecLiens(erreur: Throwable): String =
    (erreur.message ?: "").takeIf { it.isNotBlank() } ?: erreur.javaClass.simpleName

/** Retient (ou oublie, si [raison] est nulle) la raison d'échec d'un épisode. */
internal fun DetailsUiState.memoEchecLiens(episodeId: String, raison: String?): DetailsUiState =
    if (raison.isNullOrBlank()) {
        copy(linksErrorByEpisode = linksErrorByEpisode - episodeId)
    } else {
        copy(linksErrorByEpisode = linksErrorByEpisode + (episodeId to raison))
    }

/**
 * §pas-de-serveur : état à appliquer quand une extraction n'a rien rendu dans
 * le délai imparti. Rend `null` si la ligne a bougé entre-temps (autre épisode,
 * liens déjà arrivés), pour ne rien écraser.
 */
internal fun DetailsUiState.silenceLiens(episodeId: String, secondes: Int): DetailsUiState? {
    if (linksLoadingEpisode != episodeId) return null
    if (!linksByEpisode[episodeId].isNullOrEmpty()) return null
    return copy(
        linksLoadingEpisode = null,
        linksErrorByEpisode = linksErrorByEpisode + (
            episodeId to "Aucun serveur après $secondes s — source muette ou moteur bloqué"
            ),
    )
}

internal fun journaliseEchecLiens(extensionId: String, episode: Episode, raison: String) {
    EsLog.e(
        "Details",
        extensionId,
        "aucun lien pour « ${episode.title ?: episode.id} »",
        raison.take(300),
        recoverable = true,
    )
}

internal fun jsonStr(v: String): String =
    "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

internal fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f Go".format(b.toDouble() / (1L shl 30))
    b >= 1L shl 20 -> "%.1f Mo".format(b.toDouble() / (1L shl 20))
    b >= 1L shl 10 -> "%.1f Ko".format(b.toDouble() / (1L shl 10))
    else -> "$b o"
}
