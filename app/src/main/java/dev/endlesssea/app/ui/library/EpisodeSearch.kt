package dev.endlesssea.app.ui.library

import dev.endlesssea.app.ui.common.TextSearch

/**
 * A number means an exact episode, not a substring (1000 must not return 10001).
 *
 * §chantier-K : la partie titre passe par [TextSearch] (accents/casse
 * ignorés, mots dans n'importe quel ordre), et « ep 12 » / « épisode 12 »
 * vaut le numéro exact 12, comme « #12 ».
 */
internal fun matchesEpisodeSearch(query: String, number: Double?, vararg titles: String?): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    val numericText = q.lowercase().removePrefix("#").trim()
        .removePrefix("épisode ").removePrefix("episode ").removePrefix("ep ")
        .trim().replace(',', '.')
    val numeric = numericText.toDoubleOrNull()
    if (numeric != null && number != null) return numeric == number
    if (numeric != null && number == null) return false
    return TextSearch.matches(q, *titles)
}
