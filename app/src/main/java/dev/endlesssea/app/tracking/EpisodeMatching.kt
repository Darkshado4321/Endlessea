package dev.endlesssea.app.tracking

/**
 * Sans saison verrouillée, toute la fiche compte : les saisons de l'extension
 * restent ensemble. Une saison n'est isolée que si l'utilisateur l'a choisie.
 */
internal object EpisodeMatching {
    fun absoluteNumber(items: List<Pair<Int?, Float?>>, index: Int): Float? {
        if (index !in items.indices) return null
        val seasons = items.map { it.first }.distinct()
        if (seasons.size <= 1) return items[index].second
        return (index + 1).toFloat()
    }

    fun nextProgress(
        enabled: Boolean, matchedSeason: Int?, season: Int?, number: Float?,
        progress: Int, total: Int,
    ): Int? {
        if (!enabled || number == null || !number.isFinite()) return null
        if (matchedSeason != null && season != matchedSeason) return null
        if (number <= 0f || number >= Int.MAX_VALUE.toFloat() || number % 1f != 0f) return null
        val episode = number.toInt()
        if (episode <= progress || (total > 0 && episode > total)) return null
        return episode
    }
}
