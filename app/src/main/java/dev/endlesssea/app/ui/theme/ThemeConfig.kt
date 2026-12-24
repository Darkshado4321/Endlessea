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
    val themeMode: Int = AppPrefs.THEME_SYSTEM,
    val dynamicColor: Boolean = false,
    val accentKey: String = AppPrefs.DEFAULT_ACCENT,
    val customAccentArgb: Long? = null,
    val paletteId: String = "mer",
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val contrastLevel: ThemeContrastLevel = ThemeContrastLevel.STANDARD,
    val uiBrightness: Int = 18,
    val textOutline: Boolean = true,
    val fontId: String = "system",
    /**
     * §personnalisation : thème importé par l'utilisateur, au format JSON
     * (voir [CustomJsonTheme]). Vide quand aucun thème n'est importé.
     * Conservé sous forme de texte pour que l'aller-retour export/import
     * soit exact et que le fichier d'origine reste lisible.
     */
    val customThemeJson: String = "",
    /**
     * §3 : couleur tiree de l'affiche en cours de consultation, quand
     * l'option « suivre la couverture » est active et qu'une couleur
     * exploitable a ete trouvee.
     *
     * Ce champ n'est **pas persiste**: il depend de l'ecran affiche a
     * l'instant, pas d'un reglage. Au prochain demarrage, le theme repart
     * donc du choix de l'utilisateur, jamais d'une affiche vue la veille.
     */
    val followCoverArgb: Int? = null,
    /**
     * Tranche 14-J : échantillons complets de l'affiche en cours (palette
     * fond/verre/chips/barres, voir [PosterPalette]). Non persistés, comme
     * [followCoverArgb]. Vides = seule la graine est connue.
     */
    val followCoverSwatches: List<CoverColorChoice.Swatch> = emptyList(),
    /**
     * Tranche 14-J/M : intensité de la couleur d'affiche, 0..1 (0 =
     * aucune teinte, thème utilisateur seul). Persistée par
     * [ThemeDataStore] (clé `poster_color_intensity`, défaut 0,65),
     * réglable dans Apparence ; le lecteur la surcharge pendant la
     * lecture depuis ses préférences dédiées.
     */
    val posterColorIntensity: Float = PosterPalette.DEFAULT_INTENSITY,
) {
    val isCustomAccent: Boolean
        get() = accentKey == CUSTOM_ACCENT_KEY && customAccentArgb != null

    /**
     * §deux-couleurs : l'application proposait DEUX choix de couleur
     * concurrents dans le meme ecran — une « ambiance complete » (la palette,
     * qui porte deja sa propre couleur d'accent et ses surfaces) et une liste
     * d'accents separee qui ecrasait ensuite la couleur primaire. Choisir
     * l'ambiance Sakura laissait donc des surfaces roses avec un accent bleu :
     * deux couleurs qui se battaient, sans que rien ne l'explique.
     *
     * Desormais l'accent suit la palette par defaut. Il ne s'en ecarte que si
     * l'utilisateur a explicitement choisi un accent dans la liste ou saisi
     * une couleur personnalisee.
     */
    fun effectiveAccentArgb(): Long {
        if (accentKey == CUSTOM_ACCENT_KEY && customAccentArgb != null) {
            return (customAccentArgb and 0x00FFFFFFL) or 0xFF000000L
        }
        if (accentKey == ACCENT_FOLLOW_PALETTE) {
            // Chaque ambiance declare deja l'accent qui lui va : on le reprend.
            val paired = AppPalettes.byId(paletteId).accent
            AppPrefs.ACCENTS[paired]?.let { return it }
            return AppPalettes.byId(paletteId).swatch
        }
        return AppPrefs.ACCENTS[accentKey] ?: AppPrefs.ACCENTS.getValue(AppPrefs.DEFAULT_ACCENT)
    }

    /** Vrai quand la couleur vient de l'ambiance et non d'un choix separe. */
    val accentFollowsPalette: Boolean
        get() = accentKey == ACCENT_FOLLOW_PALETTE

    companion object {
        const val CUSTOM_ACCENT_KEY = "custom"

        /** Valeur d'accent signifiant « prendre la couleur de l'ambiance ». */
        const val ACCENT_FOLLOW_PALETTE = "palette"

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
