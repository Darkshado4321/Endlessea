package dev.endlesssea.player

/**
 * §es-210 tranche 3 — « Vous regardez toujours ? » (idée de référence, vérifiée
 * dans son code : compte à rebours avant pause dans le lecteur).
 *
 * Ici, version sobre et locale : après N épisodes enchaînés automatiquement
 * sans interaction, on demande avant de continuer ; sans réponse dans le
 * délai, la lecture se met en pause (jamais de fermeture, jamais de
 * télémétrie). Désactivé par défaut (0) pour ne rien changer aux habitudes.
 * Logique pure, l'horloge est injectée par l'appelant.
 */
object StillWatching {
    const val DEFAULT_EPISODES = 0 // 0 = désactivé
    const val MAX_EPISODES = 12
    const val COUNTDOWN_SEC = 30

    fun sanitizeEpisodes(v: Int): Int = v.coerceIn(0, MAX_EPISODES)

    /**
     * Faut-il demander avant l'épisode suivant ?
     * [autoAdvancedCount] = épisodes enchaînés sans interaction depuis la
     * dernière réponse / interaction explicite.
     */
    fun shouldPrompt(autoAdvancedCount: Int, thresholdEpisodes: Int): Boolean {
        val threshold = sanitizeEpisodes(thresholdEpisodes)
        return threshold > 0 && autoAdvancedCount >= threshold
    }

    /** Secondes restantes du compte à rebours, bornées à [0, COUNTDOWN_SEC]. */
    fun remainingSec(promptShownAtMs: Long, nowMs: Long): Int {
        if (promptShownAtMs <= 0L) return COUNTDOWN_SEC
        val elapsedSec = ((nowMs - promptShownAtMs).coerceAtLeast(0L) / 1_000L).toInt()
        return (COUNTDOWN_SEC - elapsedSec).coerceIn(0, COUNTDOWN_SEC)
    }
}
