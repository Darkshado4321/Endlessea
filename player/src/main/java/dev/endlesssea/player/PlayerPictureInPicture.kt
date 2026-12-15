package dev.endlesssea.player

const val PIP_ACTION_INTENT = "dev.endlesssea.app.player.PIP_ACTION"
const val EXTRA_PIP_ACTION = "pip_action"

enum class PipRemoteActionType(val wireValue: String) {
    SKIP_BACK("skip_back"),
    PLAY_PAUSE("play_pause"),
    SKIP_FORWARD("skip_forward");

    companion object {
        fun fromWire(value: String?): PipRemoteActionType? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * Clamps the video dimensions into Android's mandatory PiP Rational bounds (100:239 .. 239:100)
 * so PictureInPictureParams never throws IllegalArgumentException on ultrawide or portrait streams.
 */
fun computePipAspectRatio(width: Int, height: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 16 to 9
    val ratio = width.toFloat() / height.toFloat()
    return when {
        ratio < 0.42f -> 100 to 238
        ratio > 2.39f -> 239 to 100
        else -> width to height
    }
}

fun shouldAutoEnterPip(
    pipEnabled: Boolean,
    isPlaying: Boolean,
    hasError: Boolean,
): Boolean = pipEnabled && isPlaying && !hasError

fun shouldPausePlaybackOnStop(
    isInPipMode: Boolean,
    isChangingConfigurations: Boolean,
): Boolean = !isInPipMode && !isChangingConfigurations
