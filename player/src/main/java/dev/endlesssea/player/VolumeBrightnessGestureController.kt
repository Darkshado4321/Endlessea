package dev.endlesssea.player

import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlayerDragMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME,
}

data class DragGestureUpdate(
    val mode: PlayerDragMode,
    val seekTargetMs: Long? = null,
    val brightness: Float? = null,
    val volume: Int? = null,
    val overlayText: String? = null,
    val progressFraction: Float? = null,
    /** Tranche 14-N : relâcher maintenant annulerait le seek. */
    val seekCancelArmed: Boolean = false,
)

/**
 * Coordinates touch drag gestures on the player viewport :
 * - Horizontal drag : scrubs playback position with formatted preview text.
 * - Vertical drag : left/right half controls brightness and media volume (reversible via [GestureConfig.brightnessOnLeft]).
 */
class VolumeBrightnessGestureController(
    config: GestureConfig = GestureConfig(),
) {
    // Configuration bornée une fois pour toutes : un pas vertical énorme
    // ou une zone morte NaN rendait le geste inutilisable ou brutal.
    private val config: GestureConfig = config.sanitized
    var mode: PlayerDragMode = PlayerDragMode.NONE
        private set

    private var surfaceWidth: Float = 1f
    private var surfaceHeight: Float = 1f
    private var startX: Float = 0f
    private var accumX: Float = 0f
    private var accumY: Float = 0f

    private var startPositionMs: Long = 0L
    private var durationMs: Long = 0L
    private var seekTargetMs: Long? = null

    /** Tranche 14-N : vrai quand relâcher annulerait le seek en cours. */
    var seekCancelArmed: Boolean = false
        private set

    private var brightness: Float = 0.5f
    private var volumeFraction: Float = 0.5f
    private var maxVolume: Int = 15

    fun startDrag(
        startX: Float,
        surfaceWidth: Float,
        surfaceHeight: Float,
        currentPositionMs: Long,
        durationMs: Long,
        currentBrightness: Float,
        currentVolume: Int,
        maxVolume: Int,
    ) {
        this.surfaceWidth = surfaceWidth.finiteOr(1f).coerceAtLeast(1f)
        this.surfaceHeight = surfaceHeight.finiteOr(1f).coerceAtLeast(1f)
        this.startX = startX.finiteOr(this.surfaceWidth / 2f)
            .coerceIn(0f, this.surfaceWidth)
        this.accumX = 0f
        this.accumY = 0f
        this.durationMs = durationMs.coerceIn(0L, MAX_PLAUSIBLE_MS)
        this.startPositionMs = currentPositionMs.coerceIn(0L, MAX_PLAUSIBLE_MS)
            .let { if (this.durationMs > 0L) it.coerceAtMost(this.durationMs) else it }
        this.seekTargetMs = null
        this.seekCancelArmed = false
        this.brightness = if (currentBrightness < 0f || !currentBrightness.isFinite()) {
            0.5f
        } else {
            currentBrightness.coerceIn(0.01f, 1f)
        }
        this.maxVolume = maxVolume.coerceIn(1, 1_000)
        this.volumeFraction = (currentVolume.coerceIn(0, this.maxVolume).toFloat() / this.maxVolume.toFloat())
            .coerceIn(0f, 1f)
        this.mode = PlayerDragMode.NONE
    }

    fun onDrag(
        deltaX: Float,
        deltaY: Float,
        formatTime: (Long) -> String,
    ): DragGestureUpdate {
        // Un delta NaN/infini (surface redimensionnée en plein geste)
        // empoisonnait les accumulateurs : plus aucun mode ne se
        // déclenchait, ou la luminosité devenait NaN.
        if (!deltaX.isFinite() || !deltaY.isFinite()) {
            return DragGestureUpdate(mode)
        }
        accumX = (accumX + deltaX).coerceIn(-MAX_ACCUM_PX, MAX_ACCUM_PX)
        accumY = (accumY + deltaY).coerceIn(-MAX_ACCUM_PX, MAX_ACCUM_PX)

        if (mode == PlayerDragMode.NONE) {
            val ax = abs(accumX)
            val ay = abs(accumY)
            if (ax >= config.seekDeadZonePx && ax >= ay) {
                mode = PlayerDragMode.SEEK
            } else if (config.verticalSwipeEnabled && ay >= config.seekDeadZonePx * 0.75f && ay > ax) {
                val leftHalf = startX < surfaceWidth * 0.5f
                val controlBrightness = if (config.brightnessOnLeft) leftHalf else !leftHalf
                mode = if (controlBrightness) PlayerDragMode.BRIGHTNESS else PlayerDragMode.VOLUME
            } else {
                return DragGestureUpdate(PlayerDragMode.NONE)
            }
        }

        return when (mode) {
            PlayerDragMode.NONE -> DragGestureUpdate(PlayerDragMode.NONE)
            PlayerDragMode.SEEK -> {
                val spanMs = if (durationMs > 0L) minOf(durationMs, 180_000L) else 90_000L
                val deltaMs = ((accumX / surfaceWidth) * spanMs.toFloat() *
                    config.sensitivities.seek).roundToInt().toLong()
                val upper = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                val target = (startPositionMs + deltaMs).coerceIn(0L, upper)
                seekTargetMs = target
                // Tranche 14-N : zone d'annulation au relâcher.
                seekCancelArmed = config.cancelSeekOnRelease &&
                    SeekCancelLogic.isInCancelZone(accumY, surfaceHeight)
                val deltaSec = ((target - startPositionMs) / 1000L).toInt()
                val sign = if (deltaSec >= 0) "+" else "−"
                val diff = abs(deltaSec)
                val progress = if (durationMs > 0L) (target.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else null
                DragGestureUpdate(
                    mode = PlayerDragMode.SEEK,
                    seekTargetMs = target,
                    overlayText = "${formatTime(target)} ($sign${diff}s)" +
                        SeekCancelLogic.overlaySuffix(seekCancelArmed),
                    progressFraction = progress,
                    seekCancelArmed = seekCancelArmed,
                )
            }
            PlayerDragMode.BRIGHTNESS -> {
                val sensitivity = (1.15f / surfaceHeight).coerceAtLeast(config.verticalStepPerPx) *
                    config.sensitivities.brightness
                brightness = (brightness - deltaY * sensitivity).coerceIn(0.01f, 1f)
                val pct = (brightness * 100f).roundToInt().coerceIn(1, 100)
                DragGestureUpdate(
                    mode = PlayerDragMode.BRIGHTNESS,
                    brightness = brightness,
                    overlayText = "Luminosité : $pct %",
                    progressFraction = brightness,
                )
            }
            PlayerDragMode.VOLUME -> {
                val sensitivity = (1.15f / surfaceHeight).coerceAtLeast(config.verticalStepPerPx) *
                    config.sensitivities.volume
                volumeFraction = (volumeFraction - deltaY * sensitivity).coerceIn(0f, 1f)
                val nextVolume = (volumeFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                val pct = ((nextVolume.toFloat() / maxVolume.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
                DragGestureUpdate(
                    mode = PlayerDragMode.VOLUME,
                    volume = nextVolume,
                    overlayText = "Volume : $pct %",
                    progressFraction = volumeFraction,
                )
            }
        }
    }

    fun endDrag(): Long? {
        // Annulation au relâcher : aucun seek, la lecture continue où
        // elle était. C'est le geste, pas une erreur.
        val seekTarget = if (mode == PlayerDragMode.SEEK && !seekCancelArmed) {
            seekTargetMs
        } else {
            null
        }
        reset()
        return seekTarget
    }

    fun reset() {
        mode = PlayerDragMode.NONE
        accumX = 0f
        accumY = 0f
        seekTargetMs = null
        seekCancelArmed = false
    }

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

    private companion object {
        const val MAX_PLAUSIBLE_MS = 24L * 60 * 60 * 1_000

        /** Au-delà, le glisser a déjà traversé l'écran plusieurs fois. */
        const val MAX_ACCUM_PX = 100_000f
    }
}
