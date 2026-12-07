package dev.endlesssea.app.ui.theme

import androidx.compose.runtime.Immutable
import dev.endlesssea.app.di.AppPrefs

enum class PaletteStyle(val id: String, val label: String) {
    TONAL_SPOT("tonal_spot", "Tonal"),
    VIBRANT("vibrant", "Vibrant"),
    EXPRESSIVE("expressive", "Expressif"),
    MONOCHROME("monochrome", "Monochrome");

    companion object {
        fun of(id: String?): PaletteStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TONAL_SPOT
    }
}

enum class ThemeContrastLevel(
    val id: String,
    val label: String,
    val primaryMinRatio: Double,
    val textMinRatio: Double,
) {
    STANDARD("standard", "Standard", 4.5, 7.0),
    MEDIUM("medium", "Moyen", 5.5, 8.5),
    HIGH("high", "Élevé", 7.0, 11.0);

    companion object {
        fun of(id: String?): ThemeContrastLevel =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: STANDARD
    }
}

@Immutable
data class ThemeConfig(
    val themeMode: Int = AppPrefs.THEME_AMOLED,
    val dynamicColor: Boolean = false,
    val accentKey: String = AppPrefs.DEFAULT_ACCENT,
    val customAccentArgb: Long? = null,
    val paletteId: String = "mer",
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val uiBrightness: Int = 10,
    val textOutline: Boolean = true,
    val fontId: String = "system",
) {
    val isCustomAccent: Boolean
        get() = accentKey == CUSTOM_ACCENT_KEY && customAccentArgb != null

    fun effectiveAccentArgb(): Long {
        if (accentKey == CUSTOM_ACCENT_KEY && customAccentArgb != null) {
            return (customAccentArgb and 0x00FFFFFFL) or 0xFF000000L
        }
        return AppPrefs.ACCENTS[accentKey] ?: AppPrefs.ACCENTS.getValue(AppPrefs.DEFAULT_ACCENT)
    }

    companion object {
        const val CUSTOM_ACCENT_KEY = "custom"

        fun parseHexColorOrNull(input: String): Long? {
            val cleaned = input.trim()
                .removePrefix("#")
                .removePrefix("0x")
                .removePrefix("0X")
            if (cleaned.length != 6 && cleaned.length != 8) return null
            val parsed = cleaned.toLongOrNull(16) ?: return null
            return 0xFF000000L or (parsed and 0x00FFFFFFL)
        }

        fun formatHexColor(argb: Long): String =
            "#%06X".format(argb and 0x00FFFFFFL)
    }
}
