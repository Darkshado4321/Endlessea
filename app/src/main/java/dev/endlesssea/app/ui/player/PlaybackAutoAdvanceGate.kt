package dev.endlesssea.app.ui.player

/**
 * Ensures that one completed stream advances the episode queue at most once.
 * Media3 can report the same ended state more than once while listeners update.
 */
internal class PlaybackAutoAdvanceGate {
    private var lastHandledGeneration: Long? = null

    /** Réclame une génération une seule fois (politique de file 15-D). */
    @Synchronized
    fun claim(generation: Long): Boolean {
        val previous = lastHandledGeneration
        if (previous != null && generation <= previous) return false
        lastHandledGeneration = generation
        return true
    }

    @Synchronized
    fun nextIndex(
        generation: Long,
        queueSize: Int,
        currentIndex: Int,
        loading: Boolean,
    ): Int? {
        val previousGeneration = lastHandledGeneration
        if (previousGeneration != null && generation <= previousGeneration) return null
        lastHandledGeneration = generation

        if (loading || currentIndex < 0 || currentIndex >= queueSize - 1) return null
        return currentIndex + 1
    }

    /**
     * L'enchaînement a échoué (résolution de l'épisode suivant impossible) :
     * on rend la génération pour qu'une relance explicite puisse réessayer.
     * Sans cela, l'état ENDED déjà consommé ne réémettait jamais et
     * l'utilisateur restait bloqué sur l'écran de fin.
     */
    @Synchronized
    fun release(generation: Long) {
        if (lastHandledGeneration == generation) {
            lastHandledGeneration = generation - 1
        }
    }
}
