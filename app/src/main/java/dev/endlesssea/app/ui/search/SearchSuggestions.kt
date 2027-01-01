package dev.endlesssea.app.ui.search

import dev.endlesssea.core.identity.CanonicalIdentity

/**
 * §es-072 (tranche 3) — suggestions instantanées **locales**, logique pure.
 *
 * Le contrat d'extension n'est pas modifié (pas de `quickSearch` ajouté,
 * consigne Lea) : les suggestions viennent uniquement de ce que l'appareil
 * connaît déjà — historique du profil, tendances déjà chargées, titres des
 * résultats courants. Zéro requête réseau, donc zéro rafale ; l'appelant
 * applique un anti-rebond court (120 ms) avant d'afficher.
 */
object SearchSuggestions {

    enum class Origin { HISTORY, TRENDING, RESULT }

    data class Suggestion(val text: String, val origin: Origin)

    const val MAX_SUGGESTIONS: Int = 6
    const val MIN_QUERY_LENGTH: Int = 2

    /**
     * Suggestions pour [query], meilleures d'abord :
     * préfixe exact > préfixe de mot > contient > proche (distance ≤ 2,
     * requêtes ≥ 4 caractères). À score égal, l'historique passe avant les
     * tendances, avant les titres de résultats. La requête elle-même et les
     * doublons (normalisés) sont exclus.
     */
    fun suggest(
        query: String,
        history: List<String>,
        trending: List<String>,
        resultTitles: List<String>,
        limit: Int = MAX_SUGGESTIONS,
    ): List<Suggestion> {
        val clean = query.trim()
        if (clean.length < MIN_QUERY_LENGTH || limit <= 0) return emptyList()
        val needle = CanonicalIdentity.normalizeTitle(clean)
        if (needle.isEmpty()) return emptyList()

        val pools: List<Pair<Origin, List<String>>> = listOf(
            Origin.HISTORY to history,
            Origin.TRENDING to trending,
            Origin.RESULT to resultTitles,
        )
        val seen = HashSet<String>()
        seen += needle
        val scored = mutableListOf<Triple<Int, Int, Suggestion>>()
        pools.forEachIndexed { poolIndex, (origin, texts) ->
            texts.forEach { raw ->
                val text = raw.trim()
                if (text.isEmpty()) return@forEach
                val normalized = CanonicalIdentity.normalizeTitle(text)
                if (normalized.isEmpty() || !seen.add(normalized)) return@forEach
                val rank = rankOf(needle, normalized) ?: return@forEach
                scored += Triple(rank, poolIndex, Suggestion(text, origin))
            }
        }
        return scored
            .sortedWith(compareBy({ it.first }, { it.second }))
            .take(limit)
            .map { it.third }
    }

    /** Rang de pertinence (plus petit = mieux), null si hors sujet. */
    private fun rankOf(needle: String, candidate: String): Int? = when {
        candidate.startsWith(needle) -> 0
        candidate.split(' ').any { it.startsWith(needle) } -> 1
        candidate.contains(needle) -> 2
        needle.length >= 4 && candidate.split(' ').any { word ->
            word.length >= 4 && editDistanceAtMost(word, needle, 2)
        } -> 3
        else -> null
    }

    /** Distance d'édition bornée : vrai si ≤ [max], sans calcul complet inutile. */
    private fun editDistanceAtMost(a: String, b: String, max: Int): Boolean {
        if (kotlin.math.abs(a.length - b.length) > max) return false
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > max) return false
            val tmp = prev; prev = curr; curr = tmp
        }
        return prev[b.length] <= max
    }
}
