package dev.endlesssea.player

/**
 * Chantier H — politique pure de focus audio et d'interruptions,
 * inspirée des services de lecture en arrière-plan de référence et du
 * service lecteur de la référence, sans copier leur code.
 *
 * Constat dans EndlessSea : aucun handleAudioFocus / AUDIO_BECOMING_NOISY
 * trouvé dans app/player — débrancher un casque ou recevoir un appel
 * peut donc laisser la lecture partir sur le haut-parleur. Cette
 * politique décide, l'appelant applique (pause, volume, reprise).
 *
 * Règles : perte définitive ou casque débranché = pause sans reprise
 * auto ; perte transitoire (appel, navigation) = pause puis reprise
 * seulement si ça jouait et que l'utilisateur n'a pas mis pause entre
 * temps ; « duck » (notification) = baisser le volume sans pause, sauf
 * si l'utilisateur a choisi pause plutôt que duck ; en PiP/arrière-plan
 * audio seul, mêmes règles (pas d'exception silencieuse).
 *
 * Hook : AudioManager.OnAudioFocusChangeListener + récepteur
 * ACTION_AUDIO_BECOMING_NOISY dans le service/activité lecteur ;
 * appliquer [Decision] au moteur (Media3 ou mpv) et restaurer le
 * volume à [Decision.volumeFactor] quand le focus revient.
 */
object AudioFocusPolicy {

    enum class Event {
        FOCUS_GAIN,
        FOCUS_LOSS,
        FOCUS_LOSS_TRANSIENT,
        FOCUS_LOSS_TRANSIENT_CAN_DUCK,
        BECOMING_NOISY,
    }

    data class State(
        val isPlaying: Boolean,
        /** Pause demandée par l'utilisateur : ne jamais reprendre tout seul. */
        val userPaused: Boolean,
        /** On a mis pause à cause d'une perte transitoire : reprise possible. */
        val pausedByTransientLoss: Boolean = false,
        val ducked: Boolean = false,
        /** Préférence : baisser le volume (true) ou mettre pause (false). */
        val duckInsteadOfPause: Boolean = true,
    )

    data class Decision(
        val pause: Boolean,
        val resume: Boolean,
        /** 1.0 = volume normal, 0.2 = duck. */
        val volumeFactor: Float,
        val nextState: State,
    )

    const val DUCK_FACTOR: Float = 0.2f

    fun onEvent(state: State, event: Event): Decision = when (event) {
        Event.BECOMING_NOISY, Event.FOCUS_LOSS -> {
            // Casque débranché / perte définitive : pause, aucune reprise auto.
            val next = state.copy(
                isPlaying = false,
                pausedByTransientLoss = false,
                ducked = false,
            )
            Decision(pause = state.isPlaying, resume = false, volumeFactor = 1f, nextState = next)
        }
        Event.FOCUS_LOSS_TRANSIENT -> {
            val wasPlaying = state.isPlaying && !state.userPaused
            val next = state.copy(
                isPlaying = false,
                pausedByTransientLoss = wasPlaying,
                ducked = false,
            )
            Decision(pause = state.isPlaying, resume = false, volumeFactor = 1f, nextState = next)
        }
        Event.FOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
            if (state.duckInsteadOfPause && state.isPlaying && !state.userPaused) {
                Decision(
                    pause = false,
                    resume = false,
                    volumeFactor = DUCK_FACTOR,
                    nextState = state.copy(ducked = true),
                )
            } else {
                val wasPlaying = state.isPlaying && !state.userPaused
                Decision(
                    pause = state.isPlaying,
                    resume = false,
                    volumeFactor = 1f,
                    nextState = state.copy(
                        isPlaying = false,
                        pausedByTransientLoss = wasPlaying,
                        ducked = false,
                    ),
                )
            }
        }
        Event.FOCUS_GAIN -> {
            val shouldResume = state.pausedByTransientLoss && !state.userPaused
            Decision(
                pause = false,
                resume = shouldResume,
                volumeFactor = 1f,
                nextState = state.copy(
                    isPlaying = state.isPlaying || shouldResume,
                    pausedByTransientLoss = false,
                    ducked = false,
                ),
            )
        }
    }

    /** L'utilisateur met pause/lecture : annule toute reprise automatique. */
    fun onUserPlayPause(state: State, playing: Boolean): State =
        state.copy(
            isPlaying = playing,
            userPaused = !playing,
            pausedByTransientLoss = if (playing) false else state.pausedByTransientLoss,
        )
}
