package dev.endlesssea.app.ui.components

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import dev.endlesssea.app.ui.config.LocalUiConfig

/**
 * §es-050/165 (tranche 2) — résolution **unique par grille** du style de
 * carte : l'écran appelle [rememberEsCardResolution] une fois et passe
 * le résultat à chaque carte. Les cartes qui reçoivent une résolution
 * ne collectent aucun flow et ne parsent aucun JSON par item ; les
 * appels historiques sans résolution (accueil, réglages) gardent le
 * chemin legacy via [UiTuning].
 *
 * Le document UI ([LocalUiConfig]) n'intervient que pour les nouvelles
 * variantes et les params : voir [EsCardVariants.resolve] pour la
 * garantie « aucun changement visuel si config = migration/défauts ».
 */
data class EsCardResolution(
    val style: String,
    val spec: CardStyleSpec,
    val params: EsCardParams,
    /** Params bruts de la famille, pour re-résoudre sous un autre style. */
    val rawParams: Map<String, String> = emptyMap(),
    val roundnessMult: Float = 1f,
    val glowMult: Float = 1f,
    val cardScale: Float = 1f,
    val borderStrength: Float = 0f,
    val animate: Boolean = true,
    /** Ids possédant un fichier téléchargé, collectés une fois par écran. */
    val offlineIds: Set<String> = emptySet(),
    val posterShape: String = "portrait",
    val localPosterShape: String = "portrait",
) {
    val isNewVariant: Boolean get() = style in EsCardVariants.NEW

    /**
     * Même résolution sous un autre style (ex. disposition « liste »
     * d'un écran explore/recherche/bibliothèque) : spec et réglages
     * globaux conservés, params re-résolus pour le style forcé.
     */
    fun withStyle(newStyle: String): EsCardResolution = copy(
        style = newStyle,
        params = EsCardParams.fromParams(rawParams, newStyle, spec),
    )

    /** Largeur de colonne conseillée pour les grilles de cet écran. */
    fun columnWidthDp(compact: Boolean = false): Float {
        val base = EsCardVariants.columnWidthDp(style, spec, cardScale)
        return if (compact) base * 0.86f else base
    }
}

/**
 * Collecte unique, au niveau de l'écran, de tout ce dont une grille de
 * cartes a besoin. À appeler une fois par écran/grille, jamais par item.
 */
@Composable
fun rememberEsCardResolution(): EsCardResolution {
    val config = LocalUiConfig.current
    val tunedStyle by UiTuning.cardStyle.collectAsStateWithLifecycle()
    // Collecté pour recomposer quand le réglage fin change.
    val specJson by UiTuning.cardSpecJson.collectAsStateWithLifecycle()
    val roundnessMult by UiTuning.roundness.collectAsStateWithLifecycle()
    val glowMult by UiTuning.glow.collectAsStateWithLifecycle()
    val animate by UiTuning.cardAnimation.collectAsStateWithLifecycle()
    val cardScale by UiTuning.cardScale.collectAsStateWithLifecycle()
    val borders by UiTuning.borders.collectAsStateWithLifecycle()
    val offlineIds by DownloadedRegistry.ids.collectAsStateWithLifecycle()
    val posterShape by UiTuning.posterShape.collectAsStateWithLifecycle()
    val localPosterShape by UiTuning.localPosterShape.collectAsStateWithLifecycle()

    val style = EsCardVariants.resolve(config.choices["card"], tunedStyle)
    val rawParams = config.params["card"].orEmpty()
    val spec = remember(style, specJson) { esCardSpecFor(style) }
    val params = remember(rawParams, style, spec) {
        EsCardParams.fromParams(rawParams, style, spec)
    }
    return EsCardResolution(
        style = style,
        spec = spec,
        params = params,
        rawParams = rawParams,
        roundnessMult = roundnessMult,
        glowMult = glowMult,
        cardScale = cardScale,
        borderStrength = borders / 100f,
        animate = animate,
        offlineIds = offlineIds,
        posterShape = posterShape,
        localPosterShape = localPosterShape,
    )
}

/**
 * Spec effectif d'un style : réglage fin s'il porte sur ce style, sinon
 * défaut de la nouvelle variante, sinon préréglage legacy. Le parsing
 * JSON reste celui, caché, de [UiTuning.cardSpecFor].
 */
fun esCardSpecFor(style: String): CardStyleSpec {
    val base = UiTuning.cardSpecFor(style)
    return if (base.preset == style) base
    else EsCardVariants.defaultSpecFor(style) ?: base
}

/**
 * Variante effective d'une surface (fiche, bibliothèque, explore,
 * recherche, téléchargements) : une nouvelle variante du document UI
 * gagne, sinon le choix legacy fait foi exactement comme avant.
 * [legacy] est le choix déjà normalisé par l'écran (skin, défaut…).
 */
@Composable
fun rememberEsSurfaceVariant(
    family: String,
    legacy: String,
    newVariants: Set<String>,
): String {
    val choice = LocalUiConfig.current.choices[family]
    return if (choice in newVariants) choice!! else legacy
}

/** Params bruts d'une famille du document UI (vide si famille inconnue). */
@Composable
fun rememberEsSurfaceParams(family: String): Map<String, String> =
    LocalUiConfig.current.params[family].orEmpty()
