package dev.endlesssea.app.ui.home

/**
 * §suggestions — classe des titres par affinité avec ce que l'utilisateur
 * regarde réellement.
 *
 * L'écran « Pour vous » affichait jusqu'ici le catalogue **à plat** :
 * toutes les rangées aplaties, dédupliquées par identifiant, dans l'ordre
 * d'arrivée des sources. C'était donc la page d'accueil sans ses titres de
 * rangées — rien de personnel, malgré son nom.
 *
 * Le classement repose sur les genres : ceux des titres vus et mis en
 * favori forment un profil de goût, et chaque candidat reçoit un score
 * d'affinité.
 *
 * Trois garde-fous, parce qu'un moteur de recommandation naïf devient vite
 * inutilisable :
 *
 *  1. **Rien de déjà vu.** Proposer ce que l'utilisateur vient de terminer
 *     est le défaut le plus visible de ce genre d'écran.
 *  2. **Plafond par genre.** Sans lui, quelqu'un qui a vu trois comédies ne
 *     verrait plus que des comédies, et l'écran se refermerait sur lui-même.
 *  3. **Repli assumé.** Sans historique, on ne rend pas une page vide : on
 *     rend les mieux notés, ce qui reste un choix défendable.
 *
 * Fonctions pures, sans Android ni base de données : le classement est
 * vérifiable par des tests ordinaires.
 */
object SuggestionEngine {

    /** Nombre maximal de titres partageant le même genre dominant. */
    const val MAX_PER_GENRE = 4

    /** Un candidat, réduit à ce dont le classement a besoin. */
    data class Candidate(
        val id: String,
        val genres: List<String> = emptyList(),
        val rating: Double? = null,
    )

    /**
     * Profil de goût : poids par genre, normalisé en minuscules.
     *
     * Un titre mis en favori pèse plus lourd qu'un titre simplement
     * ouvert : le geste est explicite.
     */
    fun buildTasteProfile(
        watchedGenres: List<List<String>>,
        favoriteGenres: List<List<String>> = emptyList(),
    ): Map<String, Double> {
        val weights = mutableMapOf<String, Double>()
        for (genres in watchedGenres) {
            for (g in genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()) {
                weights[g] = (weights[g] ?: 0.0) + 1.0
            }
        }
        for (genres in favoriteGenres) {
            for (g in genres.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()) {
                weights[g] = (weights[g] ?: 0.0) + 2.0
            }
        }
        return weights
    }

    /**
     * Score d'affinité d'un candidat.
     *
     * La note de la source n'entre que comme **départage** (coefficient
     * faible) : elle ne doit pas écraser l'affinité, sinon on retombe sur
     * un classement par popularité qui ignore les goûts.
     */
    fun score(candidate: Candidate, profile: Map<String, Double>): Double {
        val affinity = candidate.genres
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sumOf { profile[it] ?: 0.0 }
        val ratingBonus = ((candidate.rating ?: 0.0).coerceIn(0.0, 10.0)) * 0.01
        return affinity + ratingBonus
    }

    /**
     * Classe les candidats.
     *
     * @param excludeIds titres déjà vus ou en cours, à ne jamais proposer.
     * @param limit nombre de suggestions rendues.
     */
    fun rank(
        candidates: List<Candidate>,
        profile: Map<String, Double>,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 60,
        maxPerGenre: Int = MAX_PER_GENRE,
    ): List<Candidate> {
        if (limit <= 0) return emptyList()
        val eligible = candidates
            .asSequence()
            .filter { it.id.isNotBlank() && it.id !in excludeIds }
            .distinctBy { it.id }
            .toList()
        if (eligible.isEmpty()) return emptyList()

        // Sans profil, on ne rend pas une page vide : les mieux notes.
        if (profile.isEmpty()) {
            return eligible
                .sortedByDescending { it.rating ?: 0.0 }
                .take(limit)
        }

        val sorted = eligible
            .map { it to score(it, profile) }
            // Tri stable : a score egal, l'ordre d'arrivee est conserve,
            // donc l'ecran ne se reorganise pas d'une ouverture a l'autre.
            .sortedByDescending { it.second }

        val perGenre = mutableMapOf<String, Int>()
        val out = ArrayList<Candidate>(minOf(limit, sorted.size))
        val deferred = ArrayList<Candidate>()

        for ((candidate, value) in sorted) {
            if (out.size >= limit) break
            // Le genre dominant est celui qui pese le plus dans le profil.
            val dominant = candidate.genres
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .maxByOrNull { profile[it] ?: 0.0 }
            if (value <= 0.0 || dominant == null) {
                deferred += candidate
                continue
            }
            val used = perGenre[dominant] ?: 0
            if (used >= maxPerGenre) {
                deferred += candidate
                continue
            }
            perGenre[dominant] = used + 1
            out += candidate
        }

        // Les ecartes par le plafond completent la fin de liste plutot que
        // de disparaitre : mieux vaut une page pleine qu'une page courte.
        for (candidate in deferred) {
            if (out.size >= limit) break
            out += candidate
        }
        return out
    }
}
