package dev.endlesssea.app.crossapp

import kotlin.math.pow

/**
 * §chantier K — accessibilité et personnalisation vérifiables.
 * Idées des apps la référence (réglages d'accessibilité simples et directs),
 * la référence et la référence (grosses cibles, libellés explicites) :
 * chaque réglage doit avoir un effet mesurable et un aperçu, en écho
 * au signalement de Lea sur les réglages fantômes.
 *
 * Ici : calcul de contraste WCAG pour valider les thèmes (texte sur
 * affiche/fond), échelle de texte bornée avec aperçu, politique de
 * mouvement réduit, taille minimale de cible tactile, et libellés
 * TalkBack construits depuis les données (jamais « bouton » tout court).
 * Logique pure, non branchée.
 */

object ContrastChecker {
    /** Luminance relative WCAG 2.x d'une couleur ARGB. */
    fun relativeLuminance(argb: Int): Double {
        fun channel(value: Int): Double {
            val s = value / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val (light, dark) = if (l1 >= l2) l1 to l2 else l2 to l1
        return (light + 0.05) / (dark + 0.05)
    }

    enum class ContrastGrade(val labelFr: String) {
        AAA("Excellent (AAA)"), AA("Bon (AA)"),
        AA_LARGE("Suffisant pour les grands textes"),
        INSUFFICIENT("Insuffisant"),
    }

    fun grade(ratio: Double): ContrastGrade = when {
        ratio >= 7.0 -> ContrastGrade.AAA
        ratio >= 4.5 -> ContrastGrade.AA
        ratio >= 3.0 -> ContrastGrade.AA_LARGE
        else -> ContrastGrade.INSUFFICIENT
    }

    /**
     * Voile minimal à appliquer sur une image pour que le texte blanc
     * (ou noir) par-dessus atteigne [targetRatio]: on assombrit/
     * éclaircit la couleur moyenne de l'image jusqu'au seuil.
     * Retourne l'opacité 0..0.85 du voile noir (texte blanc) ou blanc.
     */
    fun scrimOpacityForText(
        imageAverageArgb: Int,
        whiteText: Boolean = true,
        targetRatio: Double = 4.5,
    ): Float {
        val text = if (whiteText) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        if (contrastRatio(text, imageAverageArgb) >= targetRatio) return 0f
        var opacity = 0f
        while (opacity < 0.85f) {
            opacity += 0.05f
            val blended = blend(imageAverageArgb, if (whiteText) 0xFF000000.toInt()
            else 0xFFFFFFFF.toInt(), opacity)
            if (contrastRatio(text, blended) >= targetRatio) return opacity
        }
        return 0.85f
    }

    fun blend(baseArgb: Int, overlayArgb: Int, overlayAlpha: Float): Int {
        val a = overlayAlpha.coerceIn(0f, 1f)
        fun mix(shift: Int): Int {
            val base = (baseArgb shr shift) and 0xFF
            val over = (overlayArgb shr shift) and 0xFF
            return (base * (1 - a) + over * a).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}

data class AccessibilityProfile(
    /** Facteur de texte 0,85..1,6, appliqué en plus du réglage système. */
    val textScale: Float = 1f,
    val reduceMotion: Boolean = false,
    val largerTouchTargets: Boolean = false,
    val highContrastText: Boolean = false,
    /** Descriptions audio des affiches (titre + année + note) pour TalkBack. */
    val verbosePosterLabels: Boolean = true,
    val hapticsEnabled: Boolean = true,
) {
    fun validated(): AccessibilityProfile =
        copy(textScale = textScale.coerceIn(0.85f, 1.6f))

    /** Cible tactile minimale en dp : 48 par défaut, 56 en mode large. */
    fun minTouchTargetDp(): Int = if (largerTouchTargets) 56 else 48

    /** Durée d'animation effective : 0 si mouvement réduit. */
    fun animationDurationMs(baseMs: Int): Int = if (reduceMotion) 0 else baseMs

    /** Échelle combinée système × profil, bornée pour ne pas casser la mise en page. */
    fun effectiveTextScale(systemFontScale: Float): Float =
        (systemFontScale * validated().textScale).coerceIn(0.85f, 2.0f)
}

object TalkBackLabels {
    fun poster(
        title: String,
        year: Int? = null,
        kindLabel: String? = null,
        progressFraction: Float? = null,
        downloaded: Boolean = false,
        verbose: Boolean = true,
    ): String {
        if (!verbose) return title
        val parts = mutableListOf(title)
        kindLabel?.let { parts += it }
        year?.let { parts += it.toString() }
        progressFraction?.let {
            if (it in 0.01f..0.99f) parts += "vu à ${(it * 100).toInt()} %"
            else if (it >= 0.99f) parts += "vu"
        }
        if (downloaded) parts += "téléchargé"
        return parts.joinToString(", ")
    }

    fun queueEntry(title: String, episodeLabel: String?, position: Int, total: Int): String =
        listOfNotNull(title, episodeLabel, "position $position sur $total")
            .joinToString(", ")

    fun selectionToggle(title: String, selected: Boolean): String =
        if (selected) "$title, sélectionné. Toucher pour désélectionner"
        else "$title, non sélectionné. Toucher pour sélectionner"
}
