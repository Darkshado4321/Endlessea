package dev.endlesssea.player

/**
 * §gestes-lecteur (conversation 2) — configuration **centralisée** des gestes
 * du lecteur : seuils et pas, au lieu de nombres magiques dispersés dans
 * l'activité. Les valeurs viennent des réglages de l'utilisateur (secondes du
 * saut, glisser luminosité/volume inversé, pincement activé ou non).
 *
 * Le comportement appliqué :
 *  - tap = afficher/masquer les commandes ;
 *  - double tap gauche/droite = saut de ±[skipSeconds];
 *  - appui long = vitesse ×[longPressSpeed] (restaurée au relâchement) ;
 *  - glisser horizontal = déplacement dans la vidéo avec aperçu ;
 *  - glisser vertical = luminosité (gauche) / volume (droite), inversable ;
 *  - pincement = zoom de 1× à [maxPinchZoom], déplacement à deux doigts.
 */
data class GestureConfig(
    /** Fenêtre pendant laquelle un nouvel appui enchaîne un saut (« double appui continu »). */
    val doubleTapWindowMs: Long = 900L,
    /** Secondes sautées par double appui (et par la pastille de saut). */
    val skipSeconds: Int = 10,
    /** Zoom maximal au pincement. */
    val maxPinchZoom: Float = 3f,
    /** Vitesse appliquée pendant un appui long. */
    val longPressSpeed: Float = 2f,
    /** Glisser vertical : luminosité à gauche et volume à droite (false = inversé). */
    val brightnessOnLeft: Boolean = true,
    /** Pas de réglage par pixel glissé (luminosité / volume). */
    val verticalStepPerPx: Float = 0.0016f,
    /** Déplacement horizontal requis (px) pour changer de vitesse au glisser. */
    val seekDeadZonePx: Float = 24f,
    /** Pincement activé (sinon les gestes à deux doigts sont ignorés). */
    val pinchZoomEnabled: Boolean = true,
    /** Glisser vertical activé. */
    val verticalSwipeEnabled: Boolean = true,
    /** Action du double appui dans le tiers gauche de l'écran. */
    val doubleTapLeft: TapAction = TapAction.SEEK,
    /** Action du double appui au centre de l'écran. */
    val doubleTapCenter: TapAction = TapAction.PLAY_PAUSE,
    /** Action du double appui dans le tiers droit de l'écran. */
    val doubleTapRight: TapAction = TapAction.SEEK,
    /** Action de l'appui long maintenu. */
    val holdAction: HoldAction = HoldAction.SPEED,
    /** Tranche 14-N : sensibilités séparées seek / volume / luminosité. */
    val sensitivities: GestureSensitivities = GestureSensitivities(),
    /** Tranche 14-N : glisser vers le haut pendant un seek puis relâcher annule. */
    val cancelSeekOnRelease: Boolean = true,
    /** Tranche 14-N : double-appui précis (petit pas) plutôt que saut normal. */
    val preciseDoubleTapSeek: Boolean = false,
) {
    /**
     * Copie bornée, à utiliser partout où la configuration est appliquée.
     *
     * Les valeurs viennent de préférences (et, pour [skipSeconds], d'un
     * réglage par titre) : rien ne garantit qu'elles soient finies ni dans
     * une plage sensée. Un `skipSeconds` négatif inversait le sens des
     * sauts, un `maxPinchZoom` NaN ou < 1 rendait le pincement inutilisable,
     * une vitesse d'appui long nulle ou énorme figeait ou emballait la
     * lecture. Les bornes ci-dessous gardent les valeurs historiques
     * intactes et ne corrigent que l'absurde ; la valeur stockée n'est
     * jamais réécrite.
     */
    val sanitized: GestureConfig
        get() = copy(
            doubleTapWindowMs = doubleTapWindowMs.coerceIn(100L, 3_000L),
            skipSeconds = skipSeconds.coerceIn(1, 300),
            maxPinchZoom = maxPinchZoom.finiteOr(3f).coerceIn(1f, 8f),
            longPressSpeed = longPressSpeed.finiteOr(2f).coerceIn(0.25f, 4f),
            verticalStepPerPx = verticalStepPerPx.finiteOr(0.0016f).coerceIn(0.0001f, 0.02f),
            seekDeadZonePx = seekDeadZonePx.finiteOr(24f).coerceIn(0f, 200f),
            sensitivities = sensitivities.sanitized,
        )

    private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
}
