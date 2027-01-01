package dev.endlesssea.app.ui.player.session

import kotlin.math.abs

/**
 * Logique pure de fiabilité de session (chantier B) : reprise, seek,
 * persistance et fusion d'historique. Aucun accès Android/réseau ici,
 * pour pouvoir tester chaque règle sans lecteur réel.
 */
internal object ReliabilityBSessionLogic {

    /** En deçà, reprendre au milieu du générique de fin n'a pas de sens. */
    const val NEAR_END_RESTART_MS = 10_000L

    /**
     * Position de reprise depuis l'historique.
     *
     * - Jamais vu : on reprend où l'on s'était arrêté, sauf tout près de la
     *   fin (sinon le lecteur passe en ENDED et enchaîne l'épisode suivant
     *   alors que l'utilisateur voulait revoir la fin).
     * - Déjà vu et position proche de la fin / au-delà du seuil : on repart
     *   du début (revisionnage).
     * - Déjà vu mais position au milieu : un revisionnage est en cours, on
     *   le reprend (le drapeau « vu » reste, voir [mergeWatched]).
     * - Position au-delà de la durée connue (autre montage/source) : début.
     */
    fun resumePositionMs(
        savedPositionMs: Long,
        savedDurationMs: Long,
        watched: Boolean,
        thresholdPercent: Int,
    ): Long {
        val pos = savedPositionMs.coerceAtLeast(0L)
        if (pos <= 0L) return 0L
        if (savedDurationMs <= 0L) return pos
        if (pos >= savedDurationMs) return 0L
        val remaining = savedDurationMs - pos
        if (remaining <= NEAR_END_RESTART_MS) return 0L
        if (watched) {
            val threshold = thresholdPercent.coerceIn(50, 100)
            val fraction = pos.toDouble() / savedDurationMs.toDouble()
            if (fraction >= threshold / 100.0) return 0L
        }
        return pos
    }

    /** Borne une position de reprise externe (recovery) à la durée connue. */
    fun clampResumeMs(positionMs: Long, knownDurationMs: Long): Long {
        val pos = positionMs.coerceAtLeast(0L)
        if (knownDurationMs <= 0L) return pos
        if (pos >= knownDurationMs) return 0L
        if (knownDurationMs - pos <= NEAR_END_RESTART_MS) return 0L
        return pos
    }

    /**
     * Cible d'un seek par fraction de barre de progression.
     * `null` = ne pas seeker (durée inconnue/live : seeker vers 0
     * redémarrerait la vidéo, c'était le bug historique).
     */
    fun seekFractionTargetMs(fraction: Float, durationMs: Long): Long? {
        if (durationMs <= 0L || fraction.isNaN()) return null
        val f = fraction.coerceIn(0f, 1f)
        return (f.toDouble() * durationMs.toDouble()).toLong().coerceIn(0L, durationMs)
    }

    /** Borne une cible de seek absolue ; durée inconnue = seulement >= 0. */
    fun clampSeekTargetMs(targetMs: Long, durationMs: Long): Long =
        if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)

    /** Position à persister : jamais négative, jamais au-delà de la durée. */
    fun persistablePositionMs(positionMs: Long, durationMs: Long, ended: Boolean): Long {
        var pos = positionMs.coerceAtLeast(0L)
        if (ended && pos <= 0L && durationMs > 0L) pos = durationMs
        if (durationMs > 0L) pos = pos.coerceAtMost(durationMs)
        return pos
    }

    /** « Vu » est collant : un revisionnage ne doit pas décocher l'épisode. */
    fun mergeWatched(previouslyWatched: Boolean, computedWatched: Boolean): Boolean =
        previouslyWatched || computedWatched

    /** La durée connue ne doit pas être écrasée par un 0 (retour externe…). */
    fun mergeDurationMs(knownDurationMs: Long, reportedDurationMs: Long): Long =
        maxOf(knownDurationMs.coerceAtLeast(0L), reportedDurationMs.coerceAtLeast(0L))

    data class PersistSnapshot(
        val episodeId: String,
        val positionMs: Long,
        val durationMs: Long,
        val watched: Boolean,
        val ended: Boolean,
    )

    /**
     * Faut-il réécrire l'historique ? Évite l'écriture toutes les 5 s en
     * pause et la rafale d'écritures tant que l'état ENDED dure, tout en
     * gardant un seek en pause (position modifiée) et le passage à « vu ».
     */
    fun shouldPersist(previous: PersistSnapshot?, next: PersistSnapshot): Boolean {
        if (previous == null) return true
        if (previous.episodeId != next.episodeId) return true
        if (previous.watched != next.watched) return true
        if (previous.ended != next.ended) return true
        if (previous.durationMs != next.durationMs && next.durationMs > 0L) return true
        return abs(next.positionMs - previous.positionMs) >= 1_000L
    }

    /** Un même épisode ne doit être signalé aux trackers qu'une fois. */
    fun shouldNotifyTracker(alreadyNotified: Set<String>, episodeId: String, watched: Boolean): Boolean =
        watched && episodeId.isNotBlank() && episodeId !in alreadyNotified
}
