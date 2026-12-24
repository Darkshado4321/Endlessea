package dev.endlesssea.player

import android.content.Context
import android.view.Surface
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Contract for connecting an alternative native playback backend (`libmpv` + `libass` + `FFmpeg`)
 * without coupling UI or `:app` directly to JNI details.
 *
 * Contrat de fiabilité : [supports] ne doit rendre vrai que si le moteur
 * est réellement prêt à rendre des images (initialisé, surface
 * attachable). Des bibliothèques présentes mais un moteur inactif
 * doivent rendre faux, pour que l'appelant reste sur Media3 au lieu de
 * confier la lecture à un pont muet. Les implémentations par défaut
 * ci-dessous sont des no-op : une implémentation qui ne les surcharge
 * pas ne doit donc jamais annoncer [supports] à vrai.
 */
interface ExternalPlayerBridge {
    val engineId: String
    fun isAvailable(): Boolean
    fun supports(link: VideoLink): Boolean
    fun attachSurface(context: Context, surface: Surface, config: PlayerRenderConfig) {}
    fun detachSurface() {}
    fun loadMedia(link: VideoLink, positionMs: Long = 0L) {}
    fun setPaused(paused: Boolean) {}
    fun seekTo(positionMs: Long) {}
    fun setSpeed(speed: Float) {}
    fun setSubtitleDelayMs(delayMs: Long) {}
    fun setAudioDelayMs(delayMs: Long) {}
    fun setAssOverrideMode(mode: String) {}
    fun setCustomFontDir(path: String?) {}
    fun addSubtitle(path: String) {}
    fun release()
}
