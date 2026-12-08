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
        AppPalette("mer", "Mer", "bleu", 0xFF4FC3F7, 0xFF141B2D, 0xFF1A233A, 0xFF253252, 0xFFF4F9FC, 0xFFFBFDFF, 0xFFDCE6EE),
        AppPalette("abysse", "Abysse", "nuit_bleue", 0xFF5B9EFF, 0xFF111D2E, 0xFF17263D, 0xFF213858, 0xFFF1F6FC, 0xFFF8FBFF, 0xFFD6E4F3),
        AppPalette("sakura", "Sakura", "sakura", 0xFFFF8FB8, 0xFF22141E, 0xFF2D1B28, 0xFF3E2636, 0xFFFFF5F8, 0xFFFFFBFC, 0xFFF5D8E3),
        AppPalette("foret", "Forêt", "emeraude", 0xFF74DFA0, 0xFF112019, 0xFF182C22, 0xFF223E30, 0xFFF3FBF6, 0xFFF9FDFB, 0xFFD5EBDD),
        AppPalette("brasier", "Brasier", "corail_vif", 0xFFFF8A62, 0xFF241713, 0xFF301F1A, 0xFF442B24, 0xFFFFF6F2, 0xFFFFFBF8, 0xFFF5DDD2),
        AppPalette("aurore", "Aurore", "amethyste", 0xFFC49BFF, 0xFF1B1329, 0xFF251A38, 0xFF352650, 0xFFF7F4FC, 0xFFFCFBFE, 0xFFE3D8F3),
        AppPalette("encre", "Encre", "ardoise", 0xFF9BB0C9, 0xFF1A1E24, 0xFF232830, 0xFF303742, 0xFFF5F6F8, 0xFFFBFCFD, 0xFFE0E4E8),
        AppPalette("lagon", "Lagon", "lagune", 0xFF3EE0C5, 0xFF102221, 0xFF172F2E, 0xFF214240, 0xFFF2FBFA, 0xFFF8FDFC, 0xFFD2EEEA),
        AppPalette("crepuscule", "Crépuscule", "orchidee", 0xFFE2A5FF, 0xFF201326, 0xFF2B1A34, 0xFF3E264B, 0xFFFBF5FC, 0xFFFEFBFE, 0xFFEFD8F4),
        AppPalette("sable", "Sable", "miel", 0xFFE6C98A, 0xFF211C15, 0xFF2C251C, 0xFF3E3427, 0xFFFBF8F2, 0xFFFFFCF7, 0xFFEDE2CC),
        AppPalette("neon", "Néon", "neon", 0xFF7CFF6B, 0xFF112114, 0xFF192D1D, 0xFF234029, 0xFFF4FBF4, 0xFFFAFEF9, 0xFFD7F0D4),
        AppPalette("vin", "Vin", "vin", 0xFFE07A9A, 0xFF241319, 0xFF311A22, 0xFF452430, 0xFFFFF5F7, 0xFFFFFBFC, 0xFFF5D5DE),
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
