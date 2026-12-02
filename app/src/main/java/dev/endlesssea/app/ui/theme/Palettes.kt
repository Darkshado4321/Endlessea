package dev.endlesssea.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Ambiances complètes : le fond change, pas seulement la pastille d'accent.
 * « mer » conserve le bleu nuit actuel.
 */
data class AppPalette(
    val id: String,
    val label: String,
    val accent: String,
    val swatch: Long,
    val darkBg: Long,
    val darkSurface: Long,
    val darkVariant: Long,
    val lightBg: Long,
    val lightSurface: Long,
    val lightVariant: Long,
)

object AppPalettes {
    val all = listOf(
        AppPalette("mer", "Mer", "bleu", 0xFF4FC3F7, 0xFF080A14, 0xFF0B0E1A, 0xFF141830, 0xFFF6FAFB, 0xFFFBFDFE, 0xFFDCE4E8),
        AppPalette("abysse", "Abysse", "nuit_bleue", 0xFF1B3A6B, 0xFF07111C, 0xFF0C1A2C, 0xFF16304A, 0xFFF3F7FB, 0xFFF8FBFE, 0xFFD5E3F0),
        AppPalette("sakura", "Sakura", "sakura", 0xFFFF8FB8, 0xFF160910, 0xFF241018, 0xFF3A1826, 0xFFFFF6F8, 0xFFFFFBFC, 0xFFF6D7E2),
        AppPalette("foret", "Forêt", "emeraude", 0xFF74DFA0, 0xFF07140E, 0xFF0E1C14, 0xFF163224, 0xFFF4FBF6, 0xFFF9FDF9, 0xFFD5EBDD),
        AppPalette("brasier", "Brasier", "corail_vif", 0xFFFF8A62, 0xFF160C08, 0xFF24140E, 0xFF3A2218, 0xFFFFF7F3, 0xFFFFFBF8, 0xFFF6DDD2),
        AppPalette("aurore", "Aurore", "amethyste", 0xFFC49BFF, 0xFF100818, 0xFF1A1028, 0xFF2C1C44, 0xFFF8F5FC, 0xFFFCFBFE, 0xFFE4D8F4),
        AppPalette("encre", "Encre", "ardoise", 0xFF9BB0C9, 0xFF101214, 0xFF181B1F, 0xFF262B31, 0xFFF6F7F8, 0xFFFBFCFC, 0xFFE0E3E7),
        AppPalette("lagon", "Lagon", "lagune", 0xFF3EE0C5, 0xFF061412, 0xFF0C1E1C, 0xFF143430, 0xFFF3FBFA, 0xFFF8FDFC, 0xFFD2EEEA),
        AppPalette("crepuscule", "Crépuscule", "orchidee", 0xFFE2A5FF, 0xFF140816, 0xFF201028, 0xFF381848, 0xFFFBF5FC, 0xFFFEFBFE, 0xFFF0D8F4),
        AppPalette("sable", "Sable", "miel", 0xFFE6C98A, 0xFF14100A, 0xFF201A12, 0xFF342818, 0xFFFBF8F2, 0xFFFFFCF7, 0xFFEDE2CC),
        AppPalette("neon", "Néon", "neon", 0xFF7CFF6B, 0xFF081208, 0xFF102010, 0xFF183818, 0xFFF5FBF4, 0xFFFAFEF8, 0xFFD7F0D4),
        AppPalette("vin", "Vin", "vin", 0xFFE07A9A, 0xFF16080C, 0xFF261016, 0xFF3E1824, 0xFFFFF5F7, 0xFFFFFBFC, 0xFFF6D5DE),
    )

    fun byId(id: String): AppPalette = all.firstOrNull { it.id == id } ?: all.first()
}

fun ColorScheme.withPalette(palette: AppPalette, dark: Boolean, amoled: Boolean): ColorScheme {
    if (palette.id == "mer") return this
    val bg = Color(if (dark) palette.darkBg else palette.lightBg)
    val surface = Color(if (dark) palette.darkSurface else palette.lightSurface)
    val variant = Color(if (dark) palette.darkVariant else palette.lightVariant)
    return copy(
        background = if (amoled) Color.Black else bg,
        surface = if (amoled) Color.Black else surface,
        surfaceVariant = variant,
        surfaceContainer = if (amoled) Color(0xFF050505) else surface,
        surfaceContainerHigh = variant,
    )
}
