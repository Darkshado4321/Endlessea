package dev.endlesssea.app.max13a

import kotlin.math.max
import kotlin.math.pow

/**
 * §max13-A — matériaux visuels (demande Lea : « les liquides, glass,
 * etc. aussi »). Logique pure : chaque variante a une intensité réelle
 * (0..100) qui agit sur voile, reflet, bordure et halo ; replis
 * contraste (WCAG) et performance (SDK, mouvement réduit, économie
 * d'énergie) calculés ici, jamais un réglage fantôme.
 *
 * État existant honnête : le verre actuel est un voile dégradé + reflet
 * (pas de vrai flou d'arrière-plan — Compose ne floute que le contenu,
 * `blurIfSupported` ne doit donc jamais être posé sur une carte de
 * texte) ; les fonds liquid/mesh/aurora/amoled existent déjà
 * (EsBackground) mais les cartes ne portent aucun matériau au choix.
 * Ce module ajoute le matériau de carte, par-dessus l'existant.
 */
object MaterialLogic {

    enum class Variant(val id: String, val labelFr: String) {
        INHERIT("inherit", "Thème actuel"),
        LIQUID_GLASS("liquid_glass", "Liquid Glass"),
        FROSTED("frosted", "Verre dépoli"),
        NEON("neon", "Néon"),
        AURORA("aurora", "Aurora"),
        MESH("mesh", "Mesh"),
        AMOLED("amoled", "AMOLED"),
        CONTRAST("contrast", "Contraste net"),
        ;

        companion object {
            fun fromId(id: String?): Variant =
                entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: INHERIT
        }
    }

    data class Resolved(
        val variant: Variant,
        /** Intensité effective 0..1 après replis. */
        val intensity: Float,
        /** Alpha du voile de surface (lisibilité du texte). */
        val scrimAlpha: Float,
        /** Alpha du reflet spéculaire diagonal. */
        val specularAlpha: Float,
        /** Alpha du halo coloré (aurora/mesh/néon/liquid). */
        val haloAlpha: Float,
        /** Alpha de la bordure lumineuse. */
        val borderAlpha: Float,
        /** Rayon de flou décoratif max (dp), 0 si non supporté/éco. */
        val blurDp: Float,
        /** Animation du halo autorisée (mouvement + perf). */
        val animate: Boolean,
        /** Vrai si un repli contraste/perf a réduit l'effet demandé. */
        val fallbackApplied: Boolean,
        val fallbackReasonFr: String?,
    )

    /**
     * @param intensityPercent réglage utilisateur 0..100.
     * @param dark thème sombre/AMOLED.
     * @param backdropLuminance luminance 0..1 du fond derrière la carte
     *   (affiche/bannière) ; inconnue = 0.5 prudent.
     * @param sdkInt niveau Android (flou RenderEffect dès 31).
     * @param reducedMotion mouvement réduit système/app.
     * @param powerSave économie d'énergie active.
     */
    fun resolve(
        variant: Variant,
        intensityPercent: Int,
        dark: Boolean,
        backdropLuminance: Float = 0.5f,
        sdkInt: Int = 31,
        reducedMotion: Boolean = false,
        powerSave: Boolean = false,
    ): Resolved {
        val requested = intensityPercent.coerceIn(0, 100) / 100f
        if (variant == Variant.INHERIT || requested <= 0f) {
            return Resolved(variant, 0f, 1f, 0f, 0f, 0f, 0f,
                animate = false, fallbackApplied = false, fallbackReasonFr = null)
        }
        var intensity = requested
        var reason: String? = null
        // Repli performance : pas d'animation ni de flou coûteux.
        val perfLimited = powerSave || sdkInt < 31
        if (powerSave && intensity > 0.45f) {
            intensity = 0.45f
            reason = "Économie d'énergie : effet réduit"
        }
        // Repli contraste : fond clair derrière un thème sombre (ou
        // l'inverse) exige un voile plus opaque ; on plafonne l'effet
        // plutôt que de rendre le texte illisible.
        val lum = backdropLuminance.coerceIn(0f, 1f)
        val hostileBackdrop = (dark && lum > 0.72f) || (!dark && lum < 0.18f)
        if (hostileBackdrop && variant != Variant.CONTRAST && variant != Variant.AMOLED) {
            if (intensity > 0.35f) {
                intensity = 0.35f
                reason = "Fond très lumineux : voile renforcé pour le contraste"
            }
        }
        val baseScrim = when (variant) {
            Variant.LIQUID_GLASS -> if (dark) 0.42f else 0.55f
            Variant.FROSTED -> if (dark) 0.62f else 0.74f
            Variant.NEON -> 0.88f
            Variant.AURORA, Variant.MESH -> if (dark) 0.58f else 0.72f
            Variant.AMOLED -> 0.96f
            Variant.CONTRAST -> 1f
            Variant.INHERIT -> 1f
        }
        // Plus l'intensité monte, plus le voile s'allège — mais jamais
        // sous le plancher de lisibilité de la variante.
        val floor = when (variant) {
            Variant.LIQUID_GLASS -> if (hostileBackdrop) 0.86f else 0.34f
            Variant.FROSTED -> if (hostileBackdrop) 0.86f else 0.55f
            Variant.AURORA, Variant.MESH -> if (hostileBackdrop) 0.84f else 0.50f
            else -> baseScrim
        }
        val scrim = max(floor, baseScrim - intensity * 0.22f).coerceIn(0f, 1f)
        val specular = when (variant) {
            Variant.LIQUID_GLASS -> 0.28f * intensity
            Variant.FROSTED -> 0.12f * intensity
            Variant.NEON -> 0.06f * intensity
            else -> 0.10f * intensity
        }.coerceIn(0f, 0.35f)
        val halo = when (variant) {
            Variant.AURORA, Variant.MESH -> 0.34f * intensity
            Variant.NEON -> 0.30f * intensity
            Variant.LIQUID_GLASS -> 0.22f * intensity
            Variant.FROSTED -> 0.08f * intensity
            else -> 0f
        }.coerceIn(0f, 0.40f)
        val border = when (variant) {
            Variant.NEON -> 0.85f * intensity
            Variant.LIQUID_GLASS -> 0.55f * intensity
            Variant.AMOLED -> 0.28f * intensity
            Variant.CONTRAST -> 0.45f
            else -> 0.40f * intensity
        }.coerceIn(0f, 0.90f)
        val blur = when {
            perfLimited -> 0f
            variant == Variant.FROSTED -> 18f * intensity
            variant == Variant.LIQUID_GLASS -> 12f * intensity
            else -> 0f
        }
        val animate = !reducedMotion && !powerSave &&
            variant in setOf(Variant.LIQUID_GLASS, Variant.AURORA, Variant.MESH, Variant.NEON)
        return Resolved(
            variant = variant,
            intensity = intensity,
            scrimAlpha = scrim,
            specularAlpha = specular,
            haloAlpha = halo,
            borderAlpha = border,
            blurDp = blur,
            animate = animate,
            fallbackApplied = reason != null || (perfLimited && requested > 0f),
            fallbackReasonFr = reason ?: if (perfLimited) {
                "Flou non disponible sur cet appareil : voile seul"
            } else null,
        )
    }

    /** Luminance relative WCAG d'une couleur ARGB. */
    fun relativeLuminance(argb: Long): Float {
        fun channel(v: Long): Double {
            val s = v / 255.0
            return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
    }

    /** Ratio de contraste WCAG entre deux luminances relatives. */
    fun contrastRatio(lumA: Float, lumB: Float): Float {
        val hi = max(lumA, lumB); val lo = minOf(lumA, lumB)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /**
     * Le texte posé sur le voile reste-t-il ≥ 4.5:1 dans le pire cas
     * (fond derrière = blanc en thème sombre, noir en thème clair) ?
     * Sert de garde-fou testable pour les planchers de voile.
     */
    fun worstCaseTextContrast(resolved: Resolved, dark: Boolean): Float {
        // Surface effective ≈ voile (sombre si dark) composé sur fond hostile.
        val veilLum = if (dark) 0.02f else 0.92f
        val backdropLum = if (dark) 1f else 0f
        val effective = veilLum * resolved.scrimAlpha +
            backdropLum * (1f - resolved.scrimAlpha)
        val textLum = if (dark) 0.92f else 0.02f
        return contrastRatio(textLum, effective)
    }
}
