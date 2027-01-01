package dev.endlesssea.player

import kotlin.random.Random

/**
 * Chantier H — politique pure de file de lecture : répétition,
 * aléatoire sans répétition, suivant/précédent, compte à rebours
 * d'autoplay. Inspirée des boutons Repeat/Shuffle de la référence, de
 * la playlist et du compte à rebours d'autoplay des références,
 * sans copier leur code.
 *
 * EndlessSea a déjà une file d'épisodes ; il lui manque ces modes
 * (surtout pour la bibliothèque locale et les playlists). Tout est
 * déterministe à graine égale pour être testable et stable après
 * rotation/redémarrage si l'appelant persiste la graine.
 *
 * Hook : le ViewModel du lecteur conserve [QueueState], appelle
 * [onTrackEnded] / [next] / [previous] et applique l'index retourné ;
 * [autoplayDecision] pilote l'écran « Épisode suivant dans Xs ».
 */
object PlaybackQueuePolicy {

    enum class RepeatMode { OFF, ALL, ONE }

    data class QueueState(
        val size: Int,
        val currentIndex: Int,
        val repeatMode: RepeatMode = RepeatMode.OFF,
        val shuffle: Boolean = false,
        /** Ordre de lecture mélangé (permutation d'indices), si shuffle. */
        val shuffleOrder: List<Int> = emptyList(),
        /** Position dans [shuffleOrder]. */
        val shufflePosition: Int = 0,
    )

    /** Permutation déterministe commençant par l'élément courant. */
    fun shuffledOrder(size: Int, currentIndex: Int, seed: Long): List<Int> {
        if (size <= 0) return emptyList()
        val rest = (0 until size).filter { it != currentIndex }.toMutableList()
        rest.shuffle(Random(seed))
        return if (currentIndex in 0 until size) listOf(currentIndex) + rest else rest
    }

    fun withShuffle(state: QueueState, enabled: Boolean, seed: Long): QueueState =
        if (enabled) {
            state.copy(
                shuffle = true,
                shuffleOrder = shuffledOrder(state.size, state.currentIndex, seed),
                shufflePosition = 0,
            )
        } else {
            state.copy(shuffle = false, shuffleOrder = emptyList(), shufflePosition = 0)
        }

    sealed interface NextAction {
        data class Play(val index: Int) : NextAction
        data object ReplayCurrent : NextAction
        data object Stop : NextAction
    }

    /** Fin naturelle d'un élément : répéter un / suivant / boucler / stop. */
    fun onTrackEnded(state: QueueState): NextAction {
        if (state.size <= 0) return NextAction.Stop
        if (state.repeatMode == RepeatMode.ONE) return NextAction.ReplayCurrent
        return advance(state, wrapAllowed = state.repeatMode == RepeatMode.ALL)
    }

    /** Bouton « suivant » manuel : ignore Repeat ONE, boucle si Repeat ALL. */
    fun next(state: QueueState): NextAction =
        advance(state, wrapAllowed = state.repeatMode == RepeatMode.ALL)

    private fun advance(state: QueueState, wrapAllowed: Boolean): NextAction {
        if (state.size <= 0) return NextAction.Stop
        if (state.shuffle && state.shuffleOrder.isNotEmpty()) {
            val nextPos = state.shufflePosition + 1
            return when {
                nextPos < state.shuffleOrder.size ->
                    NextAction.Play(state.shuffleOrder[nextPos])
                wrapAllowed -> NextAction.Play(state.shuffleOrder.first())
                else -> NextAction.Stop
            }
        }
        val nextIndex = state.currentIndex + 1
        return when {
            nextIndex < state.size -> NextAction.Play(nextIndex)
            wrapAllowed -> NextAction.Play(0)
            else -> NextAction.Stop
        }
    }

    /**
     * Bouton « précédent » : si on est à plus de [restartThresholdMs]
     * dans l'élément, recommencer l'élément (comportement universel des
     * lecteurs média) ; sinon élément précédent (ou boucler si Repeat ALL).
     */
    fun previous(state: QueueState, positionMs: Long, restartThresholdMs: Long = 3_000L): NextAction {
        if (state.size <= 0) return NextAction.Stop
        if (positionMs > restartThresholdMs) return NextAction.ReplayCurrent
        if (state.shuffle && state.shuffleOrder.isNotEmpty()) {
            val prevPos = state.shufflePosition - 1
            return when {
                prevPos >= 0 -> NextAction.Play(state.shuffleOrder[prevPos])
                state.repeatMode == RepeatMode.ALL ->
                    NextAction.Play(state.shuffleOrder.last())
                else -> NextAction.ReplayCurrent
            }
        }
        val prevIndex = state.currentIndex - 1
        return when {
            prevIndex >= 0 -> NextAction.Play(prevIndex)
            state.repeatMode == RepeatMode.ALL -> NextAction.Play(state.size - 1)
            else -> NextAction.ReplayCurrent
        }
    }

    /** État après application d'une action Play (synchronise le shuffle). */
    fun applied(state: QueueState, action: NextAction): QueueState = when (action) {
        is NextAction.Play -> {
            val pos = state.shuffleOrder.indexOf(action.index)
            state.copy(
                currentIndex = action.index,
                shufflePosition = if (pos >= 0) pos else state.shufflePosition,
            )
        }
        else -> state
    }

    // ------------------------------------------------------------------
    // Compte à rebours « suivant », annulable
    // ------------------------------------------------------------------

    enum class AutoplayDecision { SHOW_COUNTDOWN, PLAY_NEXT_NOW, DO_NOTHING }

    /**
     * À appeler près de la fin : affiche le compte à rebours seulement
     * si l'autoplay est activé, qu'il reste un suivant, que l'utilisateur
     * n'a pas annulé pour cet élément, et qu'on est dans la fenêtre.
     */
    fun autoplayDecision(
        autoplayEnabled: Boolean,
        hasNext: Boolean,
        cancelledForCurrent: Boolean,
        remainingMs: Long,
        countdownWindowMs: Long = 10_000L,
    ): AutoplayDecision = when {
        !autoplayEnabled || !hasNext || cancelledForCurrent -> AutoplayDecision.DO_NOTHING
        remainingMs <= 0L -> AutoplayDecision.PLAY_NEXT_NOW
        remainingMs <= countdownWindowMs -> AutoplayDecision.SHOW_COUNTDOWN
        else -> AutoplayDecision.DO_NOTHING
    }

    /** Secondes restantes affichées (arrondi supérieur, jamais 0 en fenêtre). */
    fun countdownSeconds(remainingMs: Long): Int =
        if (remainingMs <= 0L) 0 else ((remainingMs + 999L) / 1_000L).toInt()
}
