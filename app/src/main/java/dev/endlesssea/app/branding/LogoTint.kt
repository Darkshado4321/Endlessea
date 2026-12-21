package dev.endlesssea.app.branding

/**
 * Teinte appliquée au logo affiché dans l'interface.
 *
 * Le défaut corrigé : la préférence `logo_tint` existait, un
 * `setLogoTint` l'écrivait **et affichait un message « Logo teinté X »**,
 * mais aucun rendu ne lisait la valeur. L'application confirmait à
 * l'utilisateur un changement qui n'avait jamais lieu — un réglage mort
 * qui se présente comme actif est pire qu'un réglage absent, parce qu'il
 * fait douter de ses yeux.
 *
 * Aucune interface ne permettait d'ailleurs de le choisir : seul le
 * ViewModel exposait le setter.
 */
object LogoTint {

    const val ORIGINAL = "original"
    const val ACCENT = "accent"
    const val MONOCHROME = "mono"

    val ALL = listOf(ORIGINAL, ACCENT, MONOCHROME)

    /** Toute valeur inconnue retombe sur le logo intact. */
    fun normalize(raw: String?): String =
        raw?.trim()?.lowercase()?.takeIf { it in ALL } ?: ORIGINAL

    fun label(id: String): String = when (normalize(id)) {
        ACCENT -> "Couleur d'accent"
        MONOCHROME -> "Monochrome"
        else -> "Couleurs d'origine"
    }

    fun description(id: String): String = when (normalize(id)) {
        ACCENT -> "Le logo prend la couleur d'accent du thème"
        MONOCHROME -> "Le logo suit la couleur du texte, utile sur un thème très sombre ou très clair"
        else -> "Le logo garde ses couleurs telles qu'elles ont été dessinées"
    }
}
