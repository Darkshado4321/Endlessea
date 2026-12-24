package dev.endlesssea.app.max13c

import kotlin.math.pow

/**
 * Chantier C (13) — matériaux visuels du lecteur : liquide/verre, verre
 * dépoli, fumé, néon, clair.
 *
 * Honnêteté technique : la vidéo Media3 vit dans une SurfaceView/TextureView
 * séparée ; Compose ne peut pas flouter ce qui est *derrière* un contrôle
 * sans capturer chaque image (coût GPU/batterie, casse PiP/HDR). Aucun
 * matériau ici ne prétend donc à un « backdrop blur » de la vidéo. Le verre
 * est rendu par : base fumée translucide (plancher de lisibilité), dégradé
 * spéculaire statique, bord lumineux, halo borné. Le vrai flou reste là où
 * il est réel et déjà branché : fond de cadrage (VideoFramingBackdrop) et
 * aperçus. L'intensité règle réellement translucidité/spéculaire/bord/halo,
 * mais jamais sous le plancher de contraste sur vidéo blanche.
 */
enum class PlayerMaterialKind(val id: String) {
    SMOKED("smoked"),
    LIQUID_GLASS("liquid_glass"),
    FROSTED("frosted"),
    NEON("neon"),
    CLEAR("clear"),
    ;

    companion object {
        fun of(id: String?): PlayerMaterialKind =
            entries.firstOrNull { it.id == id } ?: LIQUID_GLASS
    }
}

/** Conditions d'appareil/utilisateur qui bornent le matériau (replis). */
data class MaterialConditions(
    /** Animations désactivées dans l'app : aucun reflet animé. */
    val reducedMotion: Boolean = false,
    /** Contraste renforcé demandé : base plus opaque, halo coupé. */
    val highContrast: Boolean = false,
    /** Appareil low-RAM ou économie d'énergie : pas de halo, spéculaire réduit. */
    val lowPower: Boolean = false,
)

/**
 * Spécification résolue, consommée telle quelle par le rendu Compose et par
 * les aperçus : ce que l'aperçu montre est ce que le lecteur dessine.
 * Toutes les alphas sont dans 0..1.
 */
data class PlayerMaterialSpec(
    val kind: PlayerMaterialKind,
    /** Intensité demandée, bornée 0..100. */
    val intensity: Int,
    /** Alpha de la base fumée sombre (lisibilité sur vidéo claire). */
    val baseAlpha: Float,
    /** Alpha du reflet spéculaire supérieur (dégradé statique). */
    val specularAlpha: Float,
    /** Alpha du bord lumineux. */
    val borderAlpha: Float,
    /** Alpha du halo externe (néon/liquide) ; 0 si repli perf/contraste. */
    val glowAlpha: Float,
    /** Le reflet peut-il s'animer lentement ? Jamais en mouvement réduit. */
    val animatedSpecular: Boolean,
    /** Raison de repli affichable, ou null si aucun repli actif. */
    val fallbackReason: String?,
) {
    /**
     * Contraste WCAG d'un glyphe blanc sur ce matériau posé sur une vidéo
     * entièrement blanche (pire cas). Doit rester >= 3 (icônes) et vise
     * >= 4.5 (texte) dès l'intensité par défaut.
     */
    fun whiteGlyphContrastOnWhiteVideo(): Double {
        // Base sombre (luminance ~0) compositée à baseAlpha sur blanc :
        // luminance résultante = 1 - baseAlpha (approximation linéaire
        // prudente : le vrai composite sRGB est plus sombre, donc le
        // contraste réel est meilleur que cette borne).
        val bg = (1.0 - baseAlpha).coerceIn(0.0, 1.0)
        val bgLum = srgbToLinear(bg)
        return (1.0 + 0.05) / (bgLum + 0.05)
    }

    companion object {
        internal fun srgbToLinear(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
}

object PlayerMaterials {
    const val DEFAULT_INTENSITY = 60

    /**
     * Plancher d'alpha de la base : en dessous, un glyphe blanc sur vidéo
     * blanche tombe sous le contraste 3:1. C'est le défaut corrigé du thème
     * historique « Liquide verre » (dock blanc à 18 %, boutons blancs à
     * 12 %: invisibles sur image claire, et aperçu mensonger en noir 55 %).
     */
    const val MIN_BASE_ALPHA = 0.52f
    const val HIGH_CONTRAST_BASE_ALPHA = 0.82f

    fun resolve(
        kind: PlayerMaterialKind,
        intensity: Int,
        conditions: MaterialConditions = MaterialConditions(),
    ): PlayerMaterialSpec {
        val level = intensity.coerceIn(0, 100)
        val t = level / 100f
        // Base : plus l'intensité monte, plus le verre est présent — mais la
        // translucidité ne descend jamais sous le plancher de lisibilité.
        val (base, specular, border, glow) = when (kind) {
            PlayerMaterialKind.SMOKED ->
                Quad(0.62f + 0.26f * t, 0.05f + 0.10f * t, 0.14f + 0.18f * t, 0f)
            PlayerMaterialKind.LIQUID_GLASS ->
                Quad(0.54f + 0.20f * t, 0.18f + 0.42f * t, 0.30f + 0.45f * t, 0.10f + 0.25f * t)
            PlayerMaterialKind.FROSTED ->
                Quad(0.58f + 0.24f * t, 0.12f + 0.28f * t, 0.22f + 0.33f * t, 0.04f + 0.10f * t)
            PlayerMaterialKind.NEON ->
                Quad(0.60f + 0.22f * t, 0.08f + 0.18f * t, 0.45f + 0.50f * t, 0.25f + 0.55f * t)
            PlayerMaterialKind.CLEAR ->
                // « Clair » = le plus transparent autorisé par la lisibilité,
                // pas transparent tout court : le plancher s'applique.
                Quad(MIN_BASE_ALPHA + 0.08f * t, 0.10f + 0.20f * t, 0.20f + 0.25f * t, 0f)
        }
        var baseAlpha = base.coerceAtLeast(MIN_BASE_ALPHA)
        var specularAlpha = specular
        var glowAlpha = glow
        val reasons = mutableListOf<String>()
        if (conditions.highContrast) {
            baseAlpha = maxOf(baseAlpha, HIGH_CONTRAST_BASE_ALPHA)
            glowAlpha = 0f
            reasons += "contraste renforcé : base opaque, halo coupé"
        }
        if (conditions.lowPower) {
            glowAlpha = 0f
            specularAlpha *= 0.5f
            reasons += "économie d'énergie / appareil modeste : halo coupé, reflet réduit"
        }
        val animated = !conditions.reducedMotion && !conditions.lowPower &&
            kind == PlayerMaterialKind.LIQUID_GLASS && level > 0
        if (conditions.reducedMotion && kind == PlayerMaterialKind.LIQUID_GLASS) {
            reasons += "mouvement réduit : reflet fixe"
        }
        return PlayerMaterialSpec(
            kind = kind,
            intensity = level,
            baseAlpha = baseAlpha.coerceIn(0f, 0.96f),
            specularAlpha = specularAlpha.coerceIn(0f, 0.85f),
            borderAlpha = border.coerceIn(0f, 1f),
            glowAlpha = glowAlpha.coerceIn(0f, 0.85f),
            animatedSpecular = animated,
            fallbackReason = reasons.takeIf { it.isNotEmpty() }?.joinToString(" · "),
        )
    }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)
}
