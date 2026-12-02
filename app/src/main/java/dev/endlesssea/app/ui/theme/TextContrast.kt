package dev.endlesssea.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun contrastRatio(a: Int, b: Int): Double {
    fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val v = ((color ushr shift) and 255) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
    }
    val x = luminance(a); val y = luminance(b)
    return (maxOf(x, y) + .05) / (minOf(x, y) + .05)
}

/** Keep the user's hue where possible, but require readable text against every solid surface. */
internal fun readableColor(color: Int, backgrounds: List<Int>, minRatio: Double = 4.5): Int {
    if (backgrounds.isEmpty()) return color
    fun worst(candidate: Int) = backgrounds.minOf { contrastRatio(candidate, it) }
    if (worst(color) >= minRatio) return color
    val target = if (worst(-1) >= worst(0xFF000000.toInt())) -1 else 0xFF000000.toInt()
    for (step in 1..100) {
        var mixed = 0xFF000000.toInt()
        for (shift in listOf(0, 8, 16)) {
            val from = (color ushr shift) and 255
            val to = (target ushr shift) and 255
            mixed = mixed or ((from + (to - from) * step / 100.0).roundToInt() shl shift)
        }
        if (worst(mixed) >= minRatio) return mixed
    }
    return target
}

/** Returns crisp high-contrast black or white foreground for any solid or translucent fill. */
fun contrastForeground(background: Color, overSurface: Color = Color(0xFF0B0E1A)): Color {
    val opaque = if (background.alpha < 0.99f) background.compositeOver(overSurface) else background.copy(alpha = 1f)
    val argb = opaque.toArgb()
    val whiteScore = contrastRatio(argb, 0xFFFFFFFF.toInt())
    val darkScore = contrastRatio(argb, 0xFF0B0D12.toInt())
    return if (whiteScore >= darkScore) Color.White else Color(0xFF0B0D12)
}

/** Ensures [foreground] satisfies at least [minRatio] contrast over [background]. */
fun ensureContrast(foreground: Color, background: Color, minRatio: Double = 4.5): Color {
    val bg = background.copy(alpha = 1f).toArgb()
    val fg = (if (foreground.alpha < 0.99f) foreground.compositeOver(background) else foreground).toArgb()
    return Color(readableColor(fg, listOf(bg), minRatio))
}
