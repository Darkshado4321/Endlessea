package dev.endlesssea.app.ui.player

import dev.endlesssea.player.CinemaPicturePreset

/**
 * §image — application des préréglages d'image en un appui.
 *
 * `CinemaPicturePreset` décrit sept réglages complets — Original, Cinéma,
 * Cinéma Net+, Anime HD, Éclatant, Nuit, Naturel — chacun avec sa
 * colorimétrie, sa netteté, son deband et sa vignette. Cette énumération
 * n'était référencée que par deux écrans jamais appelés :
 * `CinemaPictureSheet` (supprimé dans le même lot, il ne faisait rien de
 * plus que la feuille Image déjà câblée) et `SimplePlayerSettingsScreen`.
 * Le catalogue entier était donc inatteignable : pour obtenir un
 * rendu « Cinéma », il fallait régler six curseurs à la main en devinant
 * les valeurs.
 *
 * Ce fichier ne contient que la conversion vers les préférences réelles,
 * sans Android, pour qu'elle soit vérifiable par des tests ordinaires.
 *
 * **Ce qui est porté et ce qui ne l'est pas.** `PlayerExtraPrefs`
 * remplace les champs colorimétriques de la chaîne d'image : ce sont donc
 * les valeurs faisant autorité, et un préréglage s'y écrit fidèlement. En
 * revanche trois champs du préréglage n'ont pas de préférence
 * correspondante — `hdrToneMapMode`, `hdrBoost` et `debandThreshold` sont
 * pilotés par les réglages HDR et deband, qui ont leur propre écran et
 * leurs propres contraintes matérielles. Les écraser depuis une puce
 * « Cinéma » déferait en silence un réglage que l'utilisateur a pu faire
 * exprès. Ils sont volontairement laissés intacts, et l'écran le dit.
 */
object CinemaPresetApplier {

    /** Les valeurs qu'un préréglage écrit réellement, déjà bornées. */
    data class PrefValues(
        val brightness: Float,
        val contrast: Float,
        val saturation: Float,
        val gamma: Float,
        val temperature: Float,
        val sharpness: Float,
        val vignette: Float,
    )

    /** Bornes reprises une à une des setters de `PlayerExtraPrefs`. */
    fun valuesFor(preset: CinemaPicturePreset): PrefValues {
        val s = preset.settings
        return PrefValues(
            brightness = s.brightness.coerceIn(-1f, 1f),
            contrast = s.contrast.coerceIn(0f, 2f),
            saturation = s.saturation.coerceIn(-1f, 1f),
            gamma = s.gamma.coerceIn(0.1f, 4f),
            temperature = s.temperature.coerceIn(-1f, 1f),
            sharpness = s.sharpness.coerceIn(0f, 2f),
            vignette = s.vignette.coerceIn(0f, 1f),
        )
    }

    /**
     * Préréglage correspondant aux valeurs courantes, ou null.
     *
     * Sert à allumer la bonne puce. La comparaison est approchée : les
     * valeurs transitent par des curseurs et par un stockage en `Float`,
     * donc exiger l'égalité stricte éteindrait la puce dès le premier
     * aller-retour, et l'utilisateur croirait son préréglage perdu.
     */
    fun activePreset(current: PrefValues, tolerance: Float = 0.005f): CinemaPicturePreset? =
        CinemaPicturePreset.entries.firstOrNull { preset ->
            val v = valuesFor(preset)
            proche(v.brightness, current.brightness, tolerance) &&
                proche(v.contrast, current.contrast, tolerance) &&
                proche(v.saturation, current.saturation, tolerance) &&
                proche(v.gamma, current.gamma, tolerance) &&
                proche(v.temperature, current.temperature, tolerance) &&
                proche(v.sharpness, current.sharpness, tolerance) &&
                proche(v.vignette, current.vignette, tolerance)
        }

    private fun proche(a: Float, b: Float, t: Float) = kotlin.math.abs(a - b) <= t
}
