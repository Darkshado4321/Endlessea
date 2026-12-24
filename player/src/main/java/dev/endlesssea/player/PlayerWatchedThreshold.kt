package dev.endlesssea.player

/**
 * §es-109 tranche 3 — seuil « vu » réglable.
 *
 * Avant : 90 % codé en dur dans `PlayerViewModel.persistPosition`, plus une
 * fenêtre « à 15 s de la fin ». Le seuil est désormais un réglage borné
 * (50–100 %, défaut 90 = comportement historique, aucune donnée existante
 * n'est réinterprétée). La fenêtre de fin ne s'applique que si elle ne
 * contredit pas un seuil volontairement haut : à 100 %, seul la fin réelle
 * (ou la toute dernière seconde) compte, sinon le réglage serait mensonger.
 */
object PlayerWatchedThreshold {
    const val DEFAULT_PERCENT = 90
    const val MIN_PERCENT = 50
    const val MAX_PERCENT = 100

    /** Fenêtre historique « presque fini » appliquée sous le seuil 100 %. */
    const val NEAR_END_MS = 15_000L

    fun sanitize(percent: Int): Int = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun isWatched(
        positionMs: Long,
        durationMs: Long,
        ended: Boolean,
        thresholdPercent: Int = DEFAULT_PERCENT,
    ): Boolean {
        if (ended) return true
        if (durationMs <= 0L || positionMs <= 0L) return false
        val threshold = sanitize(thresholdPercent)
        if (positionMs.toDouble() / durationMs.toDouble() >= threshold / 100.0) return true
        // À 100 % l'utilisateur a explicitement refusé l'arrondi de fin.
        return threshold < MAX_PERCENT && (durationMs - positionMs) <= NEAR_END_MS
    }
}
