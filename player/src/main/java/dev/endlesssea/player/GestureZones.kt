package dev.endlesssea.player

/**
 * §es-096 tranche 3 — grille de zones gestuelles configurable.
 *
 * Avant : tiers fixes (0,34 / 0,66) codés dans `PlayerActivity`. La grille
 * est maintenant une donnée bornée : la largeur de la zone centrale et la
 * hauteur des bandes haut/bas où les gestes verticaux sont ignorés (pour ne
 * pas voler les touches des barres). Défauts = comportement historique.
 * Logique pure : l'activité ne fait qu'appliquer [sideFor].
 */
data class GestureZones(
    /** Fraction de largeur de la zone centrale (0,20–0,60 ; défaut tiers). */
    val centerWidthFraction: Float = 0.32f,
    /** Fraction de hauteur ignorée en haut et en bas pour les glissers (0–0,25). */
    val edgeBandFraction: Float = 0f,
) {
    val sanitized: GestureZones
        get() = GestureZones(
            // coerceIn(NaN) rend NaN : sans ce garde, une fraction NaN
            // (largeur de surface nulle au premier layout) mettait toutes
            // les abscisses au centre et désactivait les sauts latéraux.
            centerWidthFraction = (if (centerWidthFraction.isFinite()) centerWidthFraction else 0.32f)
                .coerceIn(0.20f, 0.60f),
            edgeBandFraction = (if (edgeBandFraction.isFinite()) edgeBandFraction else 0f)
                .coerceIn(0f, 0.25f),
        )

    /** -1 = gauche, 0 = centre, 1 = droite, pour une abscisse relative 0..1. */
    fun sideFor(xFraction: Float): Int {
        val z = sanitized
        val half = z.centerWidthFraction / 2f
        val x = (if (xFraction.isFinite()) xFraction else 0.5f).coerceIn(0f, 1f)
        return when {
            x < 0.5f - half -> -1
            x > 0.5f + half -> 1
            else -> 0
        }
    }

    /** Vrai si l'ordonnée relative est dans une bande de bord ignorée. */
    fun inEdgeBand(yFraction: Float): Boolean {
        val band = sanitized.edgeBandFraction
        if (band <= 0f || !yFraction.isFinite()) return false
        val y = yFraction.coerceIn(0f, 1f)
        return y < band || y > 1f - band
    }

    companion object {
        /** Grille historique : tiers quasi égaux, aucune bande de bord. */
        val DEFAULT = GestureZones()

        /** Préréglages proposés dans les réglages (id -> grille). */
        val PRESETS: List<Pair<String, GestureZones>> = listOf(
            "tiers" to GestureZones(0.32f, 0f),
            "centre_large" to GestureZones(0.50f, 0.08f),
            "centre_etroit" to GestureZones(0.22f, 0f),
            "bords_proteges" to GestureZones(0.32f, 0.15f),
        )

        fun preset(id: String?): GestureZones =
            PRESETS.firstOrNull { it.first == id }?.second ?: DEFAULT
    }
}
