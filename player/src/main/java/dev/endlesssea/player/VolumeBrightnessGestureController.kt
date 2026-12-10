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
)

/**
 * Coordinates touch drag gestures on the player viewport:
 * - Horizontal drag: scrubs playback position with formatted preview text.
 * - Vertical drag: left/right half controls brightness and media volume (reversible via [GestureConfig.brightnessOnLeft]).
 */
class VolumeBrightnessGestureController(
    private val config: GestureConfig = GestureConfig(),
) {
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
        this.startX = startX
        this.surfaceWidth = surfaceWidth.coerceAtLeast(1f)
        this.surfaceHeight = surfaceHeight.coerceAtLeast(1f)
        this.accumX = 0f
        this.accumY = 0f
        this.startPositionMs = currentPositionMs.coerceAtLeast(0L)
        this.durationMs = durationMs.coerceAtLeast(0L)
        this.seekTargetMs = null
        this.brightness = if (currentBrightness < 0f || !currentBrightness.isFinite()) {
            0.5f
        } else {
            currentBrightness.coerceIn(0.01f, 1f)
        }
        this.maxVolume = maxVolume.coerceAtLeast(1)
        this.volumeFraction = (currentVolume.coerceIn(0, this.maxVolume).toFloat() / this.maxVolume.toFloat())
            .coerceIn(0f, 1f)
        this.mode = PlayerDragMode.NONE
    }

    fun onDrag(
        deltaX: Float,
        deltaY: Float,
        formatTime: (Long) -> String,
    ): DragGestureUpdate {
        accumX += deltaX
        accumY += deltaY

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
                val deltaMs = ((accumX / surfaceWidth) * spanMs.toFloat()).roundToInt().toLong()
                val upper = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                val target = (startPositionMs + deltaMs).coerceIn(0L, upper)
                seekTargetMs = target
                val deltaSec = ((target - startPositionMs) / 1000L).toInt()
                val sign = if (deltaSec >= 0) "+" else "−"
                val diff = abs(deltaSec)
                val progress = if (durationMs > 0L) (target.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else null
                DragGestureUpdate(
                    mode = PlayerDragMode.SEEK,
                    seekTargetMs = target,
                    overlayText = "${formatTime(target)} ($sign${diff}s)",
                    progressFraction = progress,
                )
            }
            PlayerDragMode.BRIGHTNESS -> {
                val sensitivity = (1.15f / surfaceHeight).coerceAtLeast(config.verticalStepPerPx)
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
                val sensitivity = (1.15f / surfaceHeight).coerceAtLeast(config.verticalStepPerPx)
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
        val seekTarget = if (mode == PlayerDragMode.SEEK) seekTargetMs else null
        reset()
        return seekTarget
    }

    fun reset() {
        mode = PlayerDragMode.NONE
        accumX = 0f
        accumY = 0f
        seekTargetMs = null
    }
}
