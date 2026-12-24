package dev.endlesssea.app.inedit

import kotlin.math.exp
import kotlin.math.max

/**
 * §chantier J (inédit EndlessSea) — Boussole de reprise.
 *
 * L'existant trie « Reprendre » par récence seule
 * (`ui/home/ContinueWatching.kt:latestContinueEntries`). La boussole répond
 * à une autre question, entièrement locale : « par quoi reprendre
 * *maintenant* ? » en combinant récence, proximité de la fin, adéquation au
 * temps disponible et disponibilité hors-ligne — et elle **explique** chaque
 * suggestion par des raisons lisibles. Aucune télémétrie, aucun contenu par
 * défaut : seuls les candidats fournis par l'appelant (historique du profil
 * actif) sont classés. Opt-in : rien ne s'affiche tant que l'appelant ne
 * branche pas le composant.
 */
data class CompassCandidate(
    val id: String,
    val title: String,
    /** Position déjà vue dans l'épisode/film courant (ms). */
    val positionMs: Long,
    /** Durée totale connue (ms), 0 si inconnue. */
    val durationMs: Long,
    /** Dernière activité (epoch ms). */
    val updatedAtMs: Long,
    /** Épisodes restants connus après celui-ci, null si inconnu. */
    val episodesLeft: Int? = null,
    val downloaded: Boolean = false,
    val pinned: Boolean = false,
)

enum class CompassReason(val labelFr: String) {
    PINNED("Épinglé par vous"),
    ALMOST_DONE("Presque terminé"),
    FITS_TIME("Tient dans votre temps disponible"),
    RECENT("Repris récemment"),
    OFFLINE_READY("Déjà téléchargé, prêt hors-ligne"),
    STALE("En pause depuis longtemps"),
    UNKNOWN_DURATION("Durée inconnue"),
}

data class CompassSuggestion(
    val candidate: CompassCandidate,
    /** Score 0..100, uniquement pour trier — jamais affiché comme une note. */
    val score: Int,
    val reasons: List<CompassReason>,
    /** Temps restant estimé de l'élément courant (ms), null si inconnu. */
    val remainingMs: Long?,
)

object ResumeCompass {

    /**
     * Classe [candidates] pour l'instant [nowMs]. [availableMinutes] > 0
     * favorise ce qui tient dans le créneau. Déterministe : à score égal,
     * récence puis id. Les éléments terminés (≥ 98 %) ou sans position sont
     * écartés — ce n'est pas une reprise.
     */
    fun suggest(
        candidates: List<CompassCandidate>,
        nowMs: Long,
        availableMinutes: Int = 0,
        limit: Int = 5,
    ): List<CompassSuggestion> {
        val scored = candidates.mapNotNull { c ->
            if (c.positionMs <= 0L) return@mapNotNull null
            val remaining: Long? = if (c.durationMs > 0L) {
                val left = c.durationMs - c.positionMs
                if (left <= c.durationMs / 50L) return@mapNotNull null // ≥ 98 % vu
                max(left, 0L)
            } else {
                null
            }
            val reasons = ArrayList<CompassReason>()
            var score = 0.0

            // Récence : décroissance douce, demi-vie ~3 jours.
            val ageDays = max(0.0, (nowMs - c.updatedAtMs).toDouble() / 86_400_000.0)
            score += 40.0 * exp(-ageDays / 4.3)
            if (ageDays < 1.0) reasons += CompassReason.RECENT
            if (ageDays > 30.0) {
                score -= 10.0
                reasons += CompassReason.STALE
            }

            if (remaining != null) {
                val fractionLeft = remaining.toDouble() / c.durationMs.toDouble()
                if (fractionLeft <= 0.25) {
                    score += 25.0 * (1.0 - fractionLeft / 0.25)
                    reasons += CompassReason.ALMOST_DONE
                }
                if (availableMinutes > 0 && remaining <= availableMinutes * 60_000L) {
                    score += 20.0
                    reasons += CompassReason.FITS_TIME
                }
            } else {
                reasons += CompassReason.UNKNOWN_DURATION
            }

            if (c.downloaded) {
                score += 8.0
                reasons += CompassReason.OFFLINE_READY
            }
            if (c.pinned) {
                score += 30.0
                reasons += CompassReason.PINNED
            }
            // Fin de série proche : petit coup de pouce, jamais dominant.
            val left = c.episodesLeft
            if (left != null && left in 1..3) score += 5.0

            CompassSuggestion(c, score.toInt().coerceIn(0, 100), reasons, remaining)
        }
        return scored
            .sortedWith(
                compareByDescending<CompassSuggestion> { it.score }
                    .thenByDescending { it.candidate.updatedAtMs }
                    .thenBy { it.candidate.id },
            )
            .take(limit.coerceAtLeast(0))
    }
}
