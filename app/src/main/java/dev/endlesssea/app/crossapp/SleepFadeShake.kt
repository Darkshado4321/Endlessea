package dev.endlesssea.app.crossapp

import kotlin.math.sqrt

/**
 * §chantier K — minuterie de veille douce : fondu + secousse.
 * Vérifié dans la référence (`playback/service/internal/ShakeListener.java`:
 * secousse pour réinitialiser la minuterie, vibration de confirmation ;
 * `ClockSleepTimer`, option « shake to reset ») et la référence
 * (`playback/SleepTimer.kt`: durée ou fin du morceau).
 *
 * EndlessSea a déjà une minuterie de veille ; il lui manque le fondu
 * progressif du volume/luminosité avant l'arrêt (pas de coupure brutale
 * qui réveille), la prolongation par secousse sans regarder l'écran,
 * et un bilan honnête. Logique pure, non branchée ; l'appelant fournit
 * les échantillons d'accéléromètre et applique volume/luminosité.
 */

data class SleepFadePlan(
    val triggerAtMs: Long,
    /** Durée du fondu avant l'arrêt (0 = arrêt net, ancien comportement). */
    val fadeDurationMs: Long = 60_000L,
    val fadeVolume: Boolean = true,
    val fadeBrightness: Boolean = false,
    val pauseAtEpisodeEnd: Boolean = false,
) {
    init {
        require(fadeDurationMs in 0..600_000L)
    }

    fun remainingMs(nowMs: Long): Long = (triggerAtMs - nowMs).coerceAtLeast(0L)
    fun isDue(nowMs: Long): Boolean = nowMs >= triggerAtMs

    /**
     * Facteur 1→0 pendant le fondu, courbe douce (cosinus) pour ne pas
     * percevoir de marche. Avant le fondu : 1. Après l'échéance : 0.
     */
    fun fadeFactor(nowMs: Long): Float {
        if (fadeDurationMs == 0L) return if (isDue(nowMs)) 0f else 1f
        val fadeStart = triggerAtMs - fadeDurationMs
        if (nowMs <= fadeStart) return 1f
        if (nowMs >= triggerAtMs) return 0f
        val progress = (nowMs - fadeStart).toFloat() / fadeDurationMs
        val eased = (1f - kotlin.math.cos(progress * Math.PI.toFloat())) / 2f
        return (1f - eased).coerceIn(0f, 1f)
    }

    fun volumeFactor(nowMs: Long): Float = if (fadeVolume) fadeFactor(nowMs) else 1f
    fun brightnessFactor(nowMs: Long): Float = if (fadeBrightness) fadeFactor(nowMs) else 1f

    /** Prolongation (secousse ou bouton) : repousse l'échéance, fondu inclus. */
    fun extend(nowMs: Long, extraMs: Long = 10 * 60_000L): SleepFadePlan =
        copy(triggerAtMs = maxOf(triggerAtMs, nowMs) + extraMs)

    fun labelFr(nowMs: Long): String {
        val minutes = (remainingMs(nowMs) + 59_999L) / 60_000L
        return when {
            isDue(nowMs) -> "Veille atteinte"
            pauseAtEpisodeEnd -> "Pause à la fin de l'épisode"
            minutes <= 1L -> "Pause dans moins d'une minute"
            else -> "Pause dans $minutes min"
        }
    }
}

/**
 * Détecteur de secousse pur : échantillons d'accélération (m/s²) en
 * entrée, événement en sortie. Seuil en g, anti-rebond, et exigence de
 * plusieurs pics rapprochés pour éviter les faux positifs en marchant
 * (la référence se contente d'un pic ; on est plus prudent car prolonger
 * sans le vouloir est plus gênant que rater une secousse).
 */
class ShakeDetector(
    private val thresholdG: Float = 2.2f,
    private val requiredPeaks: Int = 2,
    private val windowMs: Long = 700L,
    private val cooldownMs: Long = 3_000L,
) {
    private val peakTimes = mutableListOf<Long>()
    private var lastFiredAtMs: Long = Long.MIN_VALUE / 2

    /** Retourne vrai une fois quand la secousse est reconnue. */
    fun onSample(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        val g = sqrt(x * x + y * y + z * z) / 9.80665f
        if (g < thresholdG) return false
        if (atMs - lastFiredAtMs < cooldownMs) return false
        peakTimes.removeAll { atMs - it > windowMs }
        // Évite de compter le même pic échantillonné plusieurs fois.
        if (peakTimes.isNotEmpty() && atMs - peakTimes.last() < 90L) return false
        peakTimes += atMs
        if (peakTimes.size >= requiredPeaks) {
            peakTimes.clear()
            lastFiredAtMs = atMs
            return true
        }
        return false
    }

    fun reset() {
        peakTimes.clear()
        lastFiredAtMs = Long.MIN_VALUE / 2
    }
}
