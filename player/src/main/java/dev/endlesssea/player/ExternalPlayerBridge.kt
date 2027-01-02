package dev.endlesssea.player

import android.content.Context
import android.view.Surface
import dev.endlesssea.extensions.api.model.VideoLink

/**
 * Contract for connecting an alternative native playback backend (`libmpv` + `libass` + `FFmpeg`)
 * without coupling UI or `:app` directly to JNI details.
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

/**
 * Règles communes aux lancements « moteur externe / mpv » : quels en-têtes
 * transmettre, et combien de pistes de sous-titres on ajoute.
 *
 * Les en-têtes viennent d'un site tiers : ils sont filtrés (pas de retour à la
 * ligne, pas de secret de session recopié tel quel dans une ligne de commande
 * d'option) et bornés en nombre.
 */
object ExternalPlayerLaunch {

    /** Au-delà, mpv met plusieurs secondes à charger et rien n'y gagne. */
    const val MAX_SUBTITLES: Int = 8

    /** Nombre maximal d'en-têtes HTTP transmis au lecteur externe. */
    private const val MAX_HEADERS: Int = 16

    private val AUTORISES = setOf(
        "referer", "origin", "user-agent", "cookie", "accept", "accept-language",
        "authorization", "x-requested-with", "x-api-key", "range",
    )

    fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> =
        headers.entries
            .asSequence()
            .map { (k, v) -> k.trim() to v.trim() }
            .filter { (k, v) -> k.isNotEmpty() && v.isNotEmpty() }
            .filter { (k, v) -> k.none { it.code < 0x20 } && v.none { it.code < 0x20 || it.code == 0x7F } }
            .filter { (k, _) -> k.lowercase() in AUTORISES }
            .take(MAX_HEADERS)
            .associate { it }
}
