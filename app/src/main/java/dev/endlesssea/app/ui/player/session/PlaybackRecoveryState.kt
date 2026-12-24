package dev.endlesssea.app.ui.player.session

import androidx.lifecycle.SavedStateHandle

/**
 * Minimal process-restoration record. It intentionally stores stable content IDs,
 * never provider links, headers, cookies, or other potentially signed URLs.
 */
internal data class PlaybackRecoveryState(
    val mediaId: String,
    val episodeId: String,
    val title: String,
    val positionMs: Long,
    /**
     * Tranche 14-N : instantané de file encodé (identifiants seuls,
     * voir QueueSnapshot) + vitesse, pour reprendre la file entière
     * après fermeture/crash, pas seulement l'épisode courant.
     */
    val queueSnapshotEncoded: String = "",
    val speed: Float = 1f,
) {
    val isValid: Boolean
        get() = mediaId.isNotBlank() && episodeId.isNotBlank() && positionMs >= 0L
}

/** SavedStateHandle-backed record restored by Android when the player task is recreated. */
internal class PlaybackRecoveryStore(private val handle: SavedStateHandle) {
    fun read(): PlaybackRecoveryState? {
        val mediaId = handle.get<String>(KEY_MEDIA_ID)?.takeIf { it.isNotBlank() } ?: return null
        val episodeId = handle.get<String>(KEY_EPISODE_ID)?.takeIf { it.isNotBlank() } ?: return null
        val title = handle.get<String>(KEY_TITLE).orEmpty()
        val positionMs = handle.get<Long>(KEY_POSITION_MS)?.coerceAtLeast(0L) ?: 0L
        val snapshot = handle.get<String>(KEY_QUEUE_SNAPSHOT).orEmpty()
            .take(dev.endlesssea.player.QueueSnapshot.MAX_ENCODED_CHARS)
        val speed = handle.get<Float>(KEY_SPEED)
            ?.takeIf { it.isFinite() }?.coerceIn(0.25f, 4f) ?: 1f
        return PlaybackRecoveryState(mediaId, episodeId, title, positionMs, snapshot, speed)
    }

    fun save(state: PlaybackRecoveryState?) {
        if (state == null || !state.isValid) {
            clear()
            return
        }
        handle[KEY_MEDIA_ID] = state.mediaId
        handle[KEY_EPISODE_ID] = state.episodeId
        handle[KEY_TITLE] = state.title
        handle[KEY_POSITION_MS] = state.positionMs.coerceAtLeast(0L)
        handle[KEY_QUEUE_SNAPSHOT] = state.queueSnapshotEncoded
            .take(dev.endlesssea.player.QueueSnapshot.MAX_ENCODED_CHARS)
        handle[KEY_SPEED] = state.speed.takeIf { it.isFinite() }
            ?.coerceIn(0.25f, 4f) ?: 1f
    }

    /** Met à jour l'instantané de file de la session active correspondante. */
    fun updateQueueSnapshot(mediaId: String?, episodeId: String?, encoded: String, speed: Float) {
        val current = read() ?: return
        if (current.mediaId != mediaId || current.episodeId != episodeId) return
        handle[KEY_QUEUE_SNAPSHOT] = encoded
            .take(dev.endlesssea.player.QueueSnapshot.MAX_ENCODED_CHARS)
        handle[KEY_SPEED] = speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 4f) ?: 1f
    }

    /** Update only the active matching session ; a stale callback cannot corrupt another episode. */
    fun updatePosition(mediaId: String?, episodeId: String?, positionMs: Long) {
        val current = read() ?: return
        if (current.mediaId != mediaId || current.episodeId != episodeId || positionMs < 0L) return
        handle[KEY_POSITION_MS] = positionMs
    }

    fun clear() {
        handle.remove<String>(KEY_MEDIA_ID)
        handle.remove<String>(KEY_EPISODE_ID)
        handle.remove<String>(KEY_TITLE)
        handle.remove<Long>(KEY_POSITION_MS)
        handle.remove<String>(KEY_QUEUE_SNAPSHOT)
        handle.remove<Float>(KEY_SPEED)
    }

    private companion object {
        const val KEY_MEDIA_ID = "player.recovery.media_id"
        const val KEY_EPISODE_ID = "player.recovery.episode_id"
        const val KEY_TITLE = "player.recovery.title"
        const val KEY_POSITION_MS = "player.recovery.position_ms"
        const val KEY_QUEUE_SNAPSHOT = "player.recovery.queue_snapshot"
        const val KEY_SPEED = "player.recovery.speed"
    }
}
