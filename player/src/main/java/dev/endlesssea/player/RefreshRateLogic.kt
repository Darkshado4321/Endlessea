package dev.endlesssea.player

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tranche 14-N — correspondance cadence vidéo / écran, dite honnêtement.
 *
 * Choisit, parmi les modes d'affichage réellement proposés par
 * l'appareil, celui dont la fréquence est un multiple entier (ou le
 * plus proche) de la cadence de la vidéo : 24 i/s sur 120 Hz = chaque
 * image exactement 5 fois, sans saccade de conversion. Si aucun mode
 * ne convient, on ne force rien et on le dit.
 */
data class DisplayModeChoice(
    val modeId: Int,
    val refreshHz: Float,
    /** Multiple entier de la cadence, ou 0 si simple proximité. */
    val multiple: Int,
    val explanation: String,
)

data class SupportedDisplayMode(val modeId: Int, val refreshHz: Float)

fun chooseDisplayMode(
    contentFps: Float,
    modes: List<SupportedDisplayMode>,
): DisplayModeChoice? {
    if (!contentFps.isFinite() || contentFps < 10f || contentFps > 240f) return null
    val usable = modes.filter { it.refreshHz.isFinite() && it.refreshHz in 24f..480f }
    if (usable.isEmpty()) return null

    // Multiple entier exact d'abord (tolérance 0,6 Hz : 23,976 → 119,88).
    val exact = usable.mapNotNull { mode ->
        val ratio = mode.refreshHz / contentFps
        val multiple = ratio.roundToInt()
        if (multiple >= 1 && abs(mode.refreshHz - contentFps * multiple) <= 0.6f) {
            mode to multiple
        } else {
            null
        }
    }
    if (exact.isNotEmpty()) {
        // Le plus petit multiple suffit et ménage la batterie, sauf 1×
        // sur un écran rapide qui peut faire mieux sans coût visible :
        // on préfère le multiple le plus proche de 2..5, puis le plus bas.
        val (mode, multiple) = exact.minWithOrNull(
            compareBy<Pair<SupportedDisplayMode, Int>>(
                { if (it.second == 1) 1 else 0 },
                { it.second },
            ),
        ) ?: return null
        return DisplayModeChoice(
            modeId = mode.modeId,
            refreshHz = mode.refreshHz,
            multiple = multiple,
            explanation = "Écran à ${formatHz(mode.refreshHz)} : chaque image " +
                "(${formatHz(contentFps)} i/s) est affichée $multiple fois, " +
                "sans saccade de conversion.",
        )
    }

    // Sinon, le mode le plus proche au-dessus de la cadence, dit comme tel.
    val nearest = usable.minByOrNull { abs(it.refreshHz - contentFps) } ?: return null
    if (abs(nearest.refreshHz - contentFps) > 12f) return null
    return DisplayModeChoice(
        modeId = nearest.modeId,
        refreshHz = nearest.refreshHz,
        multiple = 0,
        explanation = "Aucun mode multiple exact de ${formatHz(contentFps)} i/s " +
            "sur cet écran ; mode le plus proche : ${formatHz(nearest.refreshHz)}.",
    )
}

fun formatHz(hz: Float): String =
    if (hz == hz.toInt().toFloat()) "${hz.toInt()} Hz"
    else "%.2f Hz".format(java.util.Locale.FRANCE, hz)

/** La cadence actuelle est-elle déjà accordée à la vidéo ? */
fun refreshMatchesContent(contentFps: Float, displayHz: Float): Boolean {
    if (!contentFps.isFinite() || !displayHz.isFinite()) return false
    if (contentFps < 10f || displayHz < 24f) return false
    val ratio = displayHz / contentFps
    val multiple = ratio.roundToInt()
    return multiple >= 1 && abs(displayHz - contentFps * multiple) <= 0.6f
}
