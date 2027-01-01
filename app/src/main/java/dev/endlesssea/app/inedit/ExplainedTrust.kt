package dev.endlesssea.app.inedit

import kotlin.math.roundToInt

/**
 * §chantier J (inédit EndlessSea) — Confiance **expliquée** (source ou
 * sous-titre).
 *
 * L'existant affiche des chiffres bruts (ex. confiance d'auto-synchro
 * sous-titre en % dans `PlayerSubtitlesSheet`, santé de source dans
 * `extensions/SourceHealthMonitor`) sans dire *pourquoi*. Ici, chaque
 * facteur local connu contribue de façon visible et pondérée ; un facteur
 * inconnu est dit inconnu — jamais compté comme mauvais — et le verdict est
 * une **bande** (« plutôt fiable ») plutôt qu'un pourcentage faussement
 * précis. Entrées 100 % locales (historique de l'appareil), zéro télémétrie.
 */
enum class TrustBand(val labelFr: String) {
    UNKNOWN("Pas encore assez d'historique local"),
    FRAGILE("Fragile sur cet appareil"),
    MIXED("Mitigé sur cet appareil"),
    SOLID("Plutôt fiable sur cet appareil"),
}

data class TrustFactor(
    val labelFr: String,
    /** Contribution signée en points, déjà pondérée. */
    val points: Int,
    /** Détail factuel, ex. « 18 réussites sur 20 ». */
    val detailFr: String,
)

data class ExplainedTrust(
    val band: TrustBand,
    /** Score interne 0..100 pour trier ; l'UI montre la bande + les facteurs. */
    val score: Int,
    val factors: List<TrustFactor>,
    /** Nombre d'observations locales derrière le verdict. */
    val observations: Int,
)

object ExplainedTrustEngine {

    /**
     * @param successes échecs/réussites locaux observés (recherches, lectures,
     *   téléchargements de sous-titres… selon l'appelant).
     * @param medianLatencyMs latence médiane locale, null si inconnue.
     * @param lastSuccessAgeDays ancienneté du dernier succès, null si jamais.
     * @param matchQuality qualité d'appariement 0..1 quand elle existe
     *   (ex. titre/épisode du sous-titre), null sinon.
     */
    fun evaluate(
        successes: Int,
        failures: Int,
        medianLatencyMs: Long? = null,
        lastSuccessAgeDays: Double? = null,
        matchQuality: Float? = null,
    ): ExplainedTrust {
        val observations = (successes + failures).coerceAtLeast(0)
        if (observations < 3 && matchQuality == null) {
            return ExplainedTrust(TrustBand.UNKNOWN, 50, emptyList(), observations)
        }
        val factors = ArrayList<TrustFactor>()
        var score = 50.0

        if (observations > 0) {
            val rate = successes.toDouble() / observations
            // Lissage : peu d'observations = verdict prudent, pas extrême.
            val weight = observations.toDouble() / (observations + 5.0)
            val points = ((rate - 0.5) * 70.0 * weight).roundToInt()
            score += points
            factors += TrustFactor(
                "Réussites locales", points,
                "$successes réussite(s) sur $observations sur cet appareil",
            )
        }
        if (matchQuality != null) {
            val points = ((matchQuality.coerceIn(0f, 1f) - 0.5f) * 40f).roundToInt()
            score += points
            factors += TrustFactor(
                "Appariement titre/épisode", points,
                if (matchQuality >= 0.8f) "Correspond bien à l'épisode demandé"
                else if (matchQuality >= 0.5f) "Correspondance partielle, à vérifier"
                else "Correspondance faible, risque de mauvais épisode",
            )
        }
        if (medianLatencyMs != null && medianLatencyMs > 0L) {
            val points = when {
                medianLatencyMs <= 800L -> 8
                medianLatencyMs <= 2_500L -> 3
                medianLatencyMs <= 6_000L -> -5
                else -> -12
            }
            score += points
            factors += TrustFactor("Réactivité locale", points, "Réponse médiane ≈ ${medianLatencyMs} ms ici")
        }
        if (lastSuccessAgeDays != null) {
            val points = when {
                lastSuccessAgeDays <= 2.0 -> 6
                lastSuccessAgeDays <= 14.0 -> 0
                lastSuccessAgeDays <= 60.0 -> -6
                else -> -12
            }
            score += points
            factors += TrustFactor(
                "Dernier succès", points,
                when {
                    lastSuccessAgeDays < 1.0 -> "Aujourd'hui"
                    lastSuccessAgeDays < 2.0 -> "Hier"
                    else -> "Il y a ${lastSuccessAgeDays.toInt()} jours"
                },
            )
        }
        val finalScore = score.roundToInt().coerceIn(0, 100)
        val band = when {
            finalScore >= 68 -> TrustBand.SOLID
            finalScore >= 45 -> TrustBand.MIXED
            else -> TrustBand.FRAGILE
        }
        return ExplainedTrust(band, finalScore, factors.sortedByDescending { kotlin.math.abs(it.points) }, observations)
    }
}
