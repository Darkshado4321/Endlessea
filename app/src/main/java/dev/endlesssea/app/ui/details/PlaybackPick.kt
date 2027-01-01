package dev.endlesssea.app.ui.details

/**
 * Choix de lecture et de sélection, sans Android : le bouton Lire et le lien
 * profond s'appuient sur ces règles pour ne pas retomber sur le premier épisode
 * ni couper un identifiant qui contient des barres.
 */
data class PlayableEpisode(
    val id: String,
    val season: Int? = null,
    val number: Float = 0f,
)

data class WatchPoint(
    val episodeId: String,
    val positionMs: Long = 0L,
    val watched: Boolean = false,
    val updatedAt: Long = 0L,
)

fun orderedEpisodes(episodes: List<PlayableEpisode>): List<PlayableEpisode> =
    episodes
        // Un même épisode renvoyé deux fois (deux sources, doublon de
        // catalogue) ne doit pas occuper deux places dans la file.
        .distinctBy { it.id }
        .sortedWith(
            compareBy<PlayableEpisode> { it.season ?: 0 }
                // NaN (numéro illisible) en fin de saison, pas en tête.
                .thenBy { if (it.number.isFinite()) it.number else Float.MAX_VALUE }
                .thenBy { it.id },
        )

/**
 * Reprend l'épisode commencé. Sinon le premier non marqué vu, dans l'ordre du
 * catalogue. Si tout est vu, le dernier — jamais le premier après un épisode fini.
 */
fun nextEpisodeToPlay(episodes: List<PlayableEpisode>, history: List<WatchPoint>): PlayableEpisode? {
    val order = orderedEpisodes(episodes)
    if (order.isEmpty()) return null
    val known = order.associateBy { it.id }
    // Une seule vérité par épisode : l'entrée la plus récente. Sans ce
    // regroupement, un épisode marqué vu puis « dé-marqué » (ou recommencé
    // à zéro) restait vu à cause de l'ancienne ligne et était sauté.
    val latestByEpisode = history
        .filter { it.episodeId in known }
        .groupBy { it.episodeId }
        .mapValues { (_, points) ->
            points.maxWithOrNull(
                compareBy<WatchPoint> { it.updatedAt }.thenBy { it.positionMs },
            )!!
        }
    val resume = latestByEpisode.values
        .filter { !it.watched && it.positionMs > 0L }
        .maxByOrNull { it.updatedAt }
    if (resume != null) return known.getValue(resume.episodeId)
    val watched = latestByEpisode.values.filter { it.watched }.map { it.episodeId }.toSet()
    return order.firstOrNull { it.id !in watched } ?: order.last()
}

/**
 * Un appui dans l'intervalle de deux épisodes déjà choisis remplit tout l'intervalle.
 * Ailleurs, l'appui ajoute ou retire seulement l'épisode touché.
 */
/** Remplit tout ce qui se trouve entre le premier et le dernier épisode déjà choisi. */
fun fillSelectionSpan(shownIds: List<String>, selected: Set<String>): Set<String> {
    val indexes = selected.mapNotNull { id -> shownIds.indexOf(id).takeIf { it >= 0 } }
    if (indexes.size < 2) return selected
    return selected + shownIds.subList(indexes.min(), indexes.max() + 1).toSet()
}

fun selectionAfterTap(shownIds: List<String>, selected: Set<String>, tappedId: String): Set<String> {
    val tap = shownIds.indexOf(tappedId)
    if (tap < 0) return selected
    val indexes = selected.mapNotNull { id -> shownIds.indexOf(id).takeIf { it >= 0 } }
    if (tappedId !in selected && indexes.size >= 2) {
        val min = indexes.min()
        val max = indexes.max()
        if (tap in min..max) return selected + shownIds.subList(min, max + 1).toSet()
    }
    return if (tappedId in selected) selected - tappedId else selected + tappedId
}
