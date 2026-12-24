package dev.endlesssea.player

/**
 * §es-107 tranche 3 — progression du lecteur externe réintégrée.
 *
 * Avant : `openWithExternalPlayer` lançait un `ACTION_VIEW` en aller
 * simple ; la progression restait celle d'avant le départ, donc
 * « Reprendre » repartait en arrière.
 *
 * Maintenant : lancement en `startActivityForResult` avec la position de
 * départ en extra, et interprétation **honnête** du retour :
 *  - si le lecteur externe renvoie une position (extras connus : MX Player
 *    `position`/`duration`, VLC et génériques `position_ms`…), on la
 *    prend, bornée à la durée connue ;
 *  - sinon, estimation = position de départ + temps écoulé hors de
 *    l'application, **plafonnée** à la durée et signalée comme estimation
 *    dans l'interface. Jamais présentée comme une mesure.
 *
 * Logique pure : l'activité fournit les extras bruts et les horloges.
 */
object ExternalPlaybackReturn {

    /** Extras de position (ms) connus chez les lecteurs externes courants. */
    val POSITION_KEYS = listOf(
        "position", "position_ms", "pos", "current_position", "playback_position",
    )

    /** Extras de durée (ms) connus. */
    val DURATION_KEYS = listOf("duration", "duration_ms", "length")

    /** Au-delà, une « position » est un timestamp ou une erreur, pas un ms. */
    const val MAX_PLAUSIBLE_MS = 24L * 60 * 60 * 1_000

    sealed interface Outcome {
        /** Position renvoyée par le lecteur externe. */
        data class Reported(val positionMs: Long, val durationMs: Long) : Outcome

        /** Aucun retour : estimation par temps écoulé, à annoncer comme telle. */
        data class Estimated(val positionMs: Long, val durationMs: Long) : Outcome

        /** Rien d'exploitable : on garde la position de départ. */
        data class Unknown(val positionMs: Long, val durationMs: Long) : Outcome
    }

    /**
     * @param extras extras du résultat, valeurs déjà converties en Long
     *   (les extras non numériques sont écartés par l'appelant).
     * @param startPositionMs position au moment du départ.
     * @param knownDurationMs durée connue avant départ (0 si inconnue).
     * @param elapsedMs temps réel passé dans le lecteur externe.
     */
    fun interpret(
        extras: Map<String, Long>,
        startPositionMs: Long,
        knownDurationMs: Long,
        elapsedMs: Long,
    ): Outcome {
        val known = knownDurationMs.coerceIn(0L, MAX_PLAUSIBLE_MS)
        val reportedDuration = DURATION_KEYS.firstNotNullOfOrNull { key ->
            extras[key]?.takeIf { it in 1..MAX_PLAUSIBLE_MS }
        }
        // Une durée rapportée très inférieure à la durée connue est
        // presque toujours en secondes, pas en millisecondes (1200 pour
        // un film de 20 min) : la prendre au pied de la lettre plafonnait
        // la position reprise à 1,2 s. La durée connue avant départ,
        // mesurée par Media3, fait foi dans ce cas.
        val duration = when {
            reportedDuration != null && (known == 0L || reportedDuration >= known / 2) ->
                reportedDuration
            known > 0L -> known
            reportedDuration != null -> reportedDuration
            else -> 0L
        }
        val start = startPositionMs.coerceIn(0L, MAX_PLAUSIBLE_MS)
            .let { if (duration > 0L) it.coerceAtMost(duration) else it }
        val reported = POSITION_KEYS.firstNotNullOfOrNull { key ->
            extras[key]?.takeIf { it in 0..MAX_PLAUSIBLE_MS }
        }
        if (reported != null) {
            val pos = if (duration > 0L) reported.coerceAtMost(duration) else reported
            return Outcome.Reported(pos, duration)
        }
        // Estimation seulement si le temps écoulé est plausible et qu'on
        // connaît la durée : sans durée, on ne peut pas plafonner, et une
        // estimation non plafonnée peut marquer « vu » à tort.
        if (duration > 0L && elapsedMs in 1..MAX_PLAUSIBLE_MS) {
            // start et elapsed sont bornés ci-dessus : pas de débordement
            // possible (une durée « live » à Long.MAX_VALUE faisait
            // auparavant reboucler l'estimation en négatif).
            val estimated = (start + elapsedMs).coerceAtMost(duration)
            // Si l'utilisateur est revenu presque aussitôt, l'estimation
            // n'apporte rien et risque de dépasser sa vraie position.
            if (elapsedMs >= 5_000L) return Outcome.Estimated(estimated, duration)
        }
        return Outcome.Unknown(start, duration)
    }
}
