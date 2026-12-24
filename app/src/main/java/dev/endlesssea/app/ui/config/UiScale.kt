package dev.endlesssea.app.ui.config

/**
 * ES-206 (verification code references, rapport 08) : echelle d'interface
 * 85-115 %, idee verifiee dans le code des références,
 * reimplementee ici. Parametre `surface.ui_scale` du document
 * d'interface (donc par profil, exportable.esui.json), defaut 100 =
 * aucun changement. Logique pure, bornee.
 */
object UiScale {
    const val FAMILY = "surface"
    const val KEY = "ui_scale"
    const val MIN_PERCENT = 85
    const val MAX_PERCENT = 115
    const val DEFAULT_PERCENT = 100

    fun normalizePercent(raw: String?): Int =
        raw?.trim()?.toIntOrNull()?.coerceIn(MIN_PERCENT, MAX_PERCENT)
            ?: DEFAULT_PERCENT

    fun normalizePercent(value: Int): Int =
        value.coerceIn(MIN_PERCENT, MAX_PERCENT)

    fun factor(percent: Int): Float = normalizePercent(percent) / 100f

    fun fromConfig(config: ResolvedUiConfig): Int =
        normalizePercent(config.param(FAMILY, KEY))
}
