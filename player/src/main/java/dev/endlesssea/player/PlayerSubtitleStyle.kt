package dev.endlesssea.player

import kotlin.math.roundToInt

const val MIN_SUBTITLE_SCALE = 0.7f
const val MAX_SUBTITLE_SCALE = 2.2f
const val MIN_SUBTITLE_BG_ALPHA = 0
const val MAX_SUBTITLE_BG_ALPHA = 100
const val MIN_SUBTITLE_BOTTOM_PERCENT = 2
const val MAX_SUBTITLE_BOTTOM_PERCENT = 40
const val DEFAULT_SUBTITLE_TEXT_COLOR = 0xFFFFFFFF.toInt()

data class SubtitleColorPreset(
    val id: String,
    val label: String,
    val argb: Int,
)

val SUBTITLE_TEXT_COLOR_PRESETS = listOf(
    SubtitleColorPreset("white", "Blanc", 0xFFFFFFFF.toInt()),
    SubtitleColorPreset("yellow", "Jaune", 0xFFFACC15.toInt()),
    SubtitleColorPreset("cyan", "Cyan", 0xFF38BDF8.toInt()),
    SubtitleColorPreset("green", "Vert", 0xFF4ADE80.toInt()),
    SubtitleColorPreset("coral", "Rose", 0xFFFB7185.toInt()),
)

fun clampSubtitleScale(scale: Float): Float =
    if (scale.isFinite()) scale.coerceIn(MIN_SUBTITLE_SCALE, MAX_SUBTITLE_SCALE) else 1.0f

fun clampSubtitleBgAlpha(alphaPercent: Int): Int =
    alphaPercent.coerceIn(MIN_SUBTITLE_BG_ALPHA, MAX_SUBTITLE_BG_ALPHA)

fun clampSubtitleBottomPercent(percent: Int): Int =
    percent.coerceIn(MIN_SUBTITLE_BOTTOM_PERCENT, MAX_SUBTITLE_BOTTOM_PERCENT)

fun buildSubtitleStyle(
    textScale: Float,
    foregroundColor: Int,
    backgroundAlphaPercent: Int,
    outlineColor: Int = 0xFF000000.toInt(),
    fontName: String = "sans-serif",
): SubtitleStyle {
    val safeAlpha = clampSubtitleBgAlpha(backgroundAlphaPercent)
    val bgAlphaByte = (safeAlpha / 100f * 255f).roundToInt().coerceIn(0, 255)
    return SubtitleStyle(
        textScale = clampSubtitleScale(textScale),
        fontName = fontName.ifBlank { "sans-serif" },
        foregroundColor = foregroundColor,
        outlineColor = outlineColor,
        backgroundColor = (bgAlphaByte shl 24) or 0x000000,
    )
}
