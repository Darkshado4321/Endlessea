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
        AppPalette("mer", "Mer", "bleu", 0xFF4FC3F7, 0xFF0C1018, 0xFF131924, 0xFF1D2636, 0xFFF6FAFD, 0xFFFFFFFF, 0xFFE2ECF4),
        AppPalette("abysse", "Abysse", "nuit_bleue", 0xFF5B9EFF, 0xFF0B0F17, 0xFF111824, 0xFF1B2538, 0xFFF4F8FD, 0xFFFFFFFF, 0xFFDCE7F5),
        AppPalette("sakura", "Sakura", "sakura", 0xFFFF8FB8, 0xFF110D12, 0xFF19131B, 0xFF261D29, 0xFFFFF7FA, 0xFFFFFFFF, 0xFFF5E1E9),
        AppPalette("foret", "Forêt", "emeraude", 0xFF6EE7B7, 0xFF0B110E, 0xFF111A16, 0xFF1A2721, 0xFFF4FBF7, 0xFFFFFFFF, 0xFFDCEEE4),
        AppPalette("brasier", "Brasier", "corail_vif", 0xFFFF8A62, 0xFF120E0D, 0xFF1B1412, 0xFF291E1B, 0xFFFFF8F5, 0xFFFFFFFF, 0xFFF5E3DC),
        AppPalette("aurore", "Aurore", "amethyste", 0xFFC49BFF, 0xFF0E0C14, 0xFF161320, 0xFF221D31, 0xFFF8F6FD, 0xFFFFFFFF, 0xFFE7DFF5),
        AppPalette("encre", "Encre", "ardoise", 0xFF9BB0C9, 0xFF0D0F12, 0xFF14171C, 0xFF1F242B, 0xFFF7F8FA, 0xFFFFFFFF, 0xFFE4E8EE),
        AppPalette("lagon", "Lagon", "lagune", 0xFF3EE0C5, 0xFF0A1111, 0xFF101A1A, 0xFF182727, 0xFFF3FCFB, 0xFFFFFFFF, 0xFFD8F0EC),
        AppPalette("crepuscule", "Crépuscule", "orchidee", 0xFFE2A5FF, 0xFF100C14, 0xFF18131E, 0xFF251D2E, 0xFFFCF7FD, 0xFFFFFFFF, 0xFFF0DFF5),
        AppPalette("sable", "Sable", "miel", 0xFFE6C98A, 0xFF11100C, 0xFF191712, 0xFF26231B, 0xFFFCF9F4, 0xFFFFFFFF, 0xFFEEE6D6),
        AppPalette("neon", "Néon", "neon", 0xFF7CFF6B, 0xFF0B100C, 0xFF111913, 0xFF19261C, 0xFFF5FCF5, 0xFFFFFFFF, 0xFFDCEFD9),
        AppPalette("vin", "Vin", "vin", 0xFFE07A9A, 0xFF120C0F, 0xFF1B1216, 0xFF281B21, 0xFFFFF6F8, 0xFFFFFFFF, 0xFFF5DCE3),
    )

    fun byId(id: String): AppPalette = all.firstOrNull { it.id == id } ?: all.first()
}

fun ColorScheme.withPalette(palette: AppPalette, dark: Boolean, amoled: Boolean): ColorScheme {
    val bg = if (amoled) Color.Black else Color(if (dark) palette.darkBg else palette.lightBg)
    val surfaceColor = if (amoled) Color.Black else Color(if (dark) palette.darkSurface else palette.lightSurface)
    // En AMOLED, aucune surface ne reprend la teinte « verre » du thème :
    // le fond, les cartes, les barres et les conteneurs restent noirs comme
    // dans les lecteurs vidéo AMOLED classiques. La hiérarchie est portée
    // par les contours et le contenu, pas par des aplats bleuâtres.
    val variant = if (amoled) Color.Black else Color(if (dark) palette.darkVariant else palette.lightVariant)
    val containerLowest = if (amoled) Color.Black else bg
    val containerLow = if (amoled) Color.Black else surfaceColor
    val containerMid = if (amoled) Color.Black else Color(if (dark) 0x33FFFFFF else 0x10000000).copy(alpha = if (dark) 0.04f else 0.025f).compositeOver(surfaceColor)
    val containerHigh = if (amoled) Color.Black else variant
    val containerHighest = if (amoled) Color.Black else (if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)).compositeOver(variant)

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
