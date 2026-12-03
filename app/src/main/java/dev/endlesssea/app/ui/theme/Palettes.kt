package dev.endlesssea.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/**
 * Ambiances complètes : le fond et tous les conteneurs M3 suivent la palette choisie,
 * avec contraste garanti entre texte et surface.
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
        AppPalette("mer", "Mer", "bleu", 0xFF4FC3F7, 0xFF080A14, 0xFF0B0E1A, 0xFF141830, 0xFFF4F9FC, 0xFFFBFDFF, 0xFFDCE6EE),
        AppPalette("abysse", "Abysse", "nuit_bleue", 0xFF5B9EFF, 0xFF060E18, 0xFF0A1626, 0xFF132944, 0xFFF1F6FC, 0xFFF8FBFF, 0xFFD6E4F3),
        AppPalette("sakura", "Sakura", "sakura", 0xFFFF8FB8, 0xFF140910, 0xFF211018, 0xFF341825, 0xFFFFF5F8, 0xFFFFFBFC, 0xFFF5D8E3),
        AppPalette("foret", "Forêt", "emeraude", 0xFF74DFA0, 0xFF07120D, 0xFF0D1B14, 0xFF162F22, 0xFFF3FBF6, 0xFFF9FDFB, 0xFFD5EBDD),
        AppPalette("brasier", "Brasier", "corail_vif", 0xFFFF8A62, 0xFF140B08, 0xFF21130E, 0xFF362017, 0xFFFFF6F2, 0xFFFFFBF8, 0xFFF5DDD2),
        AppPalette("aurore", "Aurore", "amethyste", 0xFFC49BFF, 0xFF0F0817, 0xFF191026, 0xFF2A1C40, 0xFFF7F4FC, 0xFFFCFBFE, 0xFFE3D8F3),
        AppPalette("encre", "Encre", "ardoise", 0xFF9BB0C9, 0xFF0F1114, 0xFF171A1F, 0xFF242930, 0xFFF5F6F8, 0xFFFBFCFD, 0xFFE0E4E8),
        AppPalette("lagon", "Lagon", "lagune", 0xFF3EE0C5, 0xFF061312, 0xFF0C1C1B, 0xFF14312E, 0xFFF2FBFA, 0xFFF8FDFC, 0xFFD2EEEA),
        AppPalette("crepuscule", "Crépuscule", "orchidee", 0xFFE2A5FF, 0xFF130816, 0xFF1E1026, 0xFF341842, 0xFFFBF5FC, 0xFFFEFBFE, 0xFFEFD8F4),
        AppPalette("sable", "Sable", "miel", 0xFFE6C98A, 0xFF130F09, 0xFF1E1811, 0xFF322617, 0xFFFBF8F2, 0xFFFFFCF7, 0xFFEDE2CC),
        AppPalette("neon", "Néon", "neon", 0xFF7CFF6B, 0xFF071108, 0xFF0F1D10, 0xFF183319, 0xFFF4FBF4, 0xFFFAFEF9, 0xFFD7F0D4),
        AppPalette("vin", "Vin", "vin", 0xFFE07A9A, 0xFF15080C, 0xFF231016, 0xFF3A1823, 0xFFFFF5F7, 0xFFFFFBFC, 0xFFF5D5DE),
    )

    fun byId(id: String): AppPalette = all.firstOrNull { it.id == id } ?: all.first()
}

fun ColorScheme.withPalette(palette: AppPalette, dark: Boolean, amoled: Boolean): ColorScheme {
    val bg = if (amoled) Color.Black else Color(if (dark) palette.darkBg else palette.lightBg)
    val surfaceColor = if (amoled) Color.Black else Color(if (dark) palette.darkSurface else palette.lightSurface)
    val variant = if (amoled) Color(0xFF0E1016) else Color(if (dark) palette.darkVariant else palette.lightVariant)
    val containerLowest = if (amoled) Color.Black else bg
    val containerLow = if (amoled) Color(0xFF06070A) else surfaceColor
    val containerMid = if (amoled) Color(0xFF0A0C10) else Color(if (dark) 0x33FFFFFF else 0x10000000).copy(alpha = if (dark) 0.04f else 0.025f).compositeOver(surfaceColor)
    val containerHigh = variant
    val containerHighest = if (amoled) Color(0xFF141822) else (if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)).compositeOver(variant)

    val onText = if (dark) Color(0xFFF1F4FA) else Color(0xFF11151C)
    val onVariantText = if (dark) Color(0xFFC2C9DA) else Color(0xFF3E4652)
    val outlineBase = if (dark) Color(0xFF6B7490) else Color(0xFF647080)
    val outlineVariantBase = if (dark) Color(0xFF2D3448) else Color(0xFFCFD8E3)

    return copy(
        background = bg,
        onBackground = ensureContrast(onText, bg, minRatio = 7.0),
        surface = surfaceColor,
        onSurface = ensureContrast(onText, surfaceColor, minRatio = 7.0),
        surfaceVariant = variant,
        onSurfaceVariant = ensureContrast(onVariantText, variant, minRatio = 4.6),
        surfaceContainerLowest = containerLowest,
        surfaceContainerLow = containerLow,
        surfaceContainer = containerMid,
        surfaceContainerHigh = containerHigh,
        surfaceContainerHighest = containerHighest,
        outline = outlineBase,
        outlineVariant = outlineVariantBase,
        inverseSurface = if (dark) Color(0xFFEEF2F8) else Color(0xFF121722),
        inverseOnSurface = if (dark) Color(0xFF11151C) else Color(0xFFF3F6FA),
    )
}
