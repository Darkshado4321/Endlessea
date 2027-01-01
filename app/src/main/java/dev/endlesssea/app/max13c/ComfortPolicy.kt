package dev.endlesssea.app.max13c

/**
 * Chantier C (13) — confort de lecture, logique pure.
 * Chaque fonction correspond à un réglage opt-in réellement branché ;
 * rien ici n'est décoratif.
 */
object ComfortPolicy {

    /**
     * Reprise après longue pause (idée références, réimplémentée) :
     * recul borné proportionnel à la pause, jamais près du début ni dans
     * le générique. Retourne la position cible ou null si aucun recul.
     */
    fun resumeRewindTargetMs(
        positionMs: Long,
        durationMs: Long,
        pausedForMs: Long,
        enabled: Boolean,
    ): Long? {
        if (!enabled) return null
        if (pausedForMs < 30_000L) return null
        if (positionMs < 20_000L) return null
        if (durationMs > 0L && positionMs > durationMs - 60_000L) return null
        val rewind = when {
            pausedForMs < 2 * 60_000L -> 5_000L
            pausedForMs < 10 * 60_000L -> 10_000L
            else -> 15_000L
        }
        return (positionMs - rewind).coerceAtLeast(0L)
    }

    /**
     * Fondu de minuterie sommeil : volume 1 → 0 sur les dernières secondes,
     * pour ne pas couper net. [remainingMs] <= 0 ou fondu désactivé : null
     * (ne pas toucher au volume). Fenêtre bornée à 30 s.
     */
    fun sleepFadeVolume(remainingMs: Long, enabled: Boolean, fadeWindowMs: Long = 30_000L): Float? {
        if (!enabled) return null
        if (remainingMs <= 0L || remainingMs > fadeWindowMs) return null
        val t = remainingMs.toFloat() / fadeWindowMs.toFloat()
        // Courbe douce : reste audible puis descend franchement à la fin.
        return (t * t).coerceIn(0f, 1f)
    }

    /** Santé du tampon affichable (stats/hub), sans télémétrie. */
    enum class BufferHealth { UNKNOWN, CRITICAL, LOW, HEALTHY, GENEROUS }

    fun bufferHealth(bufferedAheadMs: Long, playing: Boolean): BufferHealth = when {
        bufferedAheadMs < 0L -> BufferHealth.UNKNOWN
        bufferedAheadMs < 3_000L -> BufferHealth.CRITICAL
        bufferedAheadMs < 10_000L -> BufferHealth.LOW
        bufferedAheadMs < 45_000L -> BufferHealth.HEALTHY
        else -> BufferHealth.GENEROUS
    }.let { if (!playing && it == BufferHealth.CRITICAL) BufferHealth.LOW else it }

    fun bufferHealthLabel(health: BufferHealth): String = when (health) {
        BufferHealth.UNKNOWN -> "tampon inconnu"
        BufferHealth.CRITICAL -> "tampon critique"
        BufferHealth.LOW -> "tampon faible"
        BufferHealth.HEALTHY -> "tampon sain"
        BufferHealth.GENEROUS -> "tampon confortable"
    }

    /**
     * Plafond débit « économie de données » (opt-in) : bornes affichables.
     * 0 = aucun plafond (comportement historique ABR).
     */
    val DATA_SAVER_CAPS_BPS = listOf(0, 800_000, 1_500_000, 2_500_000, 4_000_000)

    fun sanitizeDataSaverCapBps(v: Int): Int =
        DATA_SAVER_CAPS_BPS.minByOrNull { kotlin.math.abs(it - v) } ?: 0

    fun dataSaverLabel(capBps: Int): String = when (capBps) {
        0 -> "Aucun plafond"
        else -> "≤ %.1f Mb/s".format(capBps / 1_000_000.0)
    }
}
