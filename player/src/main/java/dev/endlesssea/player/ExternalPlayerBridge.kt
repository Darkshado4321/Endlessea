package dev.endlesssea.player

import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Contrat d'extension pour brancher un moteur natif alternatif (libmpv / FFmpeg via NDK)
 * sans modifier l'UI ni la couche :app.
 */
interface ExternalPlayerBridge {
    val engineId: String
    fun isAvailable(): Boolean
    fun supports(link: VideoLink): Boolean
    fun release()
}
