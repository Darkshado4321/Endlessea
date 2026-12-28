package dev.endlesssea.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.components.esTabSemantics
import dev.endlesssea.app.ui.motion.LocalAppMotion
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Barre de navigation en pilule, aux proportions de la référence principale.
 *
 * §barre-de-reference — valeurs relevées directement dans les sources, et non
 * estimées à l'œil :
 *  - largeur 85 % de l'écran, centrée, et non pleine largeur ;
 *  - rayon modéré, bordure discrète et ombre courte : la navigation reste
 *    lisible sans concurrencer le contenu ;
 *  - fond `surfaceContainer` à 95 % d'opacité, ou 30 % en mode translucide ;
 *  - rangée haute de 52 dp, marge intérieure 10 × 4 ;
 *  - l'onglet actif occupe 2,4 fois la largeur d'un onglet inactif ; la
 *    transition reste courte et sans dépassement ;
 *  - icône 20 dp, libellé 12 sp en demi-gras, écart de 8 dp ;
 *  - l'onglet actif utilise `primaryContainer`, les autres un texte secondaire.
 */

/** Courbe calme commune : arrivée nette, sans dépassement décoratif. */
private val CalmEasing: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

private const val SELECTED_FLEX = 2.4f
private const val UNSELECTED_FLEX = 1.0f

/**
 * Style de barre par défaut, aligné sur le défaut réellement persisté
 * (`AppPrefs.navBarStyle`: « reference »). Le registre de styles déclare
 * encore « classic » par défaut — fichier hors de ce périmètre, écart à
 * corriger là-bas ; ici, un style inconnu ou corrompu retombe sur le même
 * défaut que celui d'une installation neuve, pas sur un troisième rendu.
 */
const val DEFAULT_NAV_BAR_STYLE = "reference"

/** Identifiants canoniques de la barre (registre étendu côté cœur). */
val NAV_BAR_STYLES: List<String> = listOf(
    "classic", "dynamic", "reference",
    "docked_m3", "orb_pill", "liquid_glass", "top_bar", "drawer", "rail",
)

/** Variantes déjà représentables par le réglage legacy `nav_bar_style`. */
val NAV_BAR_LEGACY_STYLES: Set<String> = setOf("classic", "dynamic", "reference")

fun normalizeNavBarStyle(style: String?): String {
    val raw = style?.trim()?.lowercase().orEmpty()
    return if (raw in NAV_BAR_STYLES) raw else DEFAULT_NAV_BAR_STYLE
}

/**
 * Style effectif : la config composable ne gagne que pour les variantes
 * que le legacy ne représente pas ; pour classic/dynamic/reference, le
 * réglage existant fait foi (défauts de migration). Aucun changement par
 * défaut.
 */
fun effectiveNavBarStyle(configChoice: String?, legacyStyle: String?): String {
    val config = configChoice?.trim()?.lowercase().orEmpty()
    return if (config in NAV_BAR_STYLES && config !in NAV_BAR_LEGACY_STYLES) {
        config
    } else {
        normalizeNavBarStyle(legacyStyle)
    }
}

/** Emplacement de la navigation selon la variante. */
enum class NavPlacement { BOTTOM, TOP, DRAWER, RAIL }

/** Plafond explicite d'onglets affichés (recherche comprise). */
const val MAX_NAV_TABS: Int = 7

/** Onglet de secours non masquable : toujours affiché, toujours joignable. */
const val RESCUE_NAV_TAB: String = "home"

/**
 * Onglets réellement affichés : ordre configuré dédupliqué, route inconnue
 * ignorée, seuls les onglets activés, **plafond [MAX_NAV_TABS]** (les
 * premiers dans l'ordre de l'utilisateur ; le réglage stocké n'est pas
 * modifié, réordonner fait entrer les suivants) et **onglet de secours**
 * [RESCUE_NAV_TAB] toujours présent (à sa place dans l'ordre, sinon en
 * tête) pour ne jamais enfermer l'utilisateur hors de l'accueil.
 * Un onglet activé absent de l'ordre est ajouté à la fin (avant plafond).
 */
fun validatedNavTabs(
    order: List<String>,
    tabs: Set<String>,
    knownRoutes: List<String>,
): List<String> {
    val known = knownRoutes.toSet()
    val rescue = RESCUE_NAV_TAB.takeIf { it in known }
        ?: knownRoutes.firstOrNull() ?: RESCUE_NAV_TAB
    val enabled = (order + knownRoutes).distinct()
        .filter { it in known && it in tabs }
    val withRescue = if (rescue in enabled) {
        enabled
    } else {
        // Secours inséré à sa place dans l'ordre configuré si connue.
        val rescueIndex = order.indexOf(rescue)
        if (rescueIndex < 0) {
            listOf(rescue) + enabled
        } else {
            val before = enabled.count { order.indexOf(it).let { i -> i in 0 until rescueIndex } }
            enabled.toMutableList().apply { add(before.coerceIn(0, size), rescue) }
        }
    }
    if (withRescue.size <= MAX_NAV_TABS) return withRescue
    val capped = withRescue.take(MAX_NAV_TABS).toMutableList()
    if (rescue !in capped) {
        // Le secours remplace le dernier plutôt que de dépasser le plafond.
        capped[capped.lastIndex] = rescue
    }
    return capped
}

/**
 * §es-216 — actions assignables au **re-tap de l'onglet actif** (le tap
 * normal et le changement d'onglet sont inchangés ; toutes les variantes
 * de barre partagent ce chemin unique, contrairement à un appui long à
 * câbler dans chaque rendu). Stockées dans les params `navbar` du
 * document UI : `retap_<route>` = identifiant d'action. Défaut `root`
 * = comportement historique (retour à la racine de la branche).
 */
object NavTabActions {
    const val ROOT: String = "root"

    /** Actions proposables : id -> libellé. Destinations existantes only. */
    val ACTIONS: List<Pair<String, String>> = listOf(
        ROOT to "Retour à la racine",
        "search" to "Recherche",
        "downloads" to "Téléchargements",
        "agenda" to "Calendrier",
        "forYou" to "Suggestions",
        "history" to "Historique",
        "extensions" to "Extensions",
        "settings" to "Réglages",
        "statistics" to "Statistiques",
    )

    private val knownActions: Set<String> = ACTIONS.map { it.first }.toSet()

    fun paramKey(route: String): String = "retap_" + route.trim()

    /** Action assignée à [route]; inconnue/absente = [ROOT] historique. */
    fun actionFor(params: Map<String, String>, route: String): String =
        params[paramKey(route)]?.trim()?.takeIf { it in knownActions } ?: ROOT

    /**
     * Action à exécuter pour un tap : seulement si l'onglet tapé est déjà
     * l'onglet actif ; sinon null (navigation normale). `root` reste
     * l'action par défaut, y compris déjà à la racine (sans effet visible,
     * comme avant).
     */
    fun resolveRetap(
        params: Map<String, String>,
        tappedRoute: String,
        activeRoute: String?,
    ): String? = if (tappedRoute == activeRoute) actionFor(params, tappedRoute) else null

    /** Vrai si l'action est un onglet (branche) plutôt qu'un écran feuille. */
    fun isTabAction(action: String): Boolean =
        action in setOf("search", "downloads", "agenda", "forYou")
}

/**
 * §es-217 — navigation adaptative **par suggestion, jamais automatique**:
 * logique pure qui propose un ajustement d'onglets à partir de l'état
 * configuré (dépassement du plafond, onglet de démarrage masqué,
 * recherche absente). Rien n'est appliqué sans le bouton de l'utilisateur
 * dans les réglages ; aucun compteur d'usage, aucune télémétrie.
 */
object NavAdaptiveSuggestion {

    enum class Kind { TRIM_TO_CAP, ADD_START_TAB, ADD_SEARCH }

    data class Suggestion(
        val kind: Kind,
        /** Route concernée (à ajouter), ou null pour un écrêtage. */
        val route: String?,
        val message: String,
    )

    /**
     * Première suggestion pertinente, ou null. [shownTabs] = onglets
     * activés dans l'ordre (avant plafond), [startTab] = onglet de
     * démarrage configuré.
     */
    fun suggest(shownTabs: List<String>, startTab: String): Suggestion? {
        val shown = shownTabs.distinct()
        if (shown.size > MAX_NAV_TABS) {
            return Suggestion(
                Kind.TRIM_TO_CAP, null,
                "${shown.size} onglets activés pour un plafond de $MAX_NAV_TABS : " +
                    "seuls les $MAX_NAV_TABS premiers s'affichent. " +
                    "Désactiver les autres rend l'ordre prévisible.",
            )
        }
        if (startTab.isNotBlank() && startTab != RESCUE_NAV_TAB && startTab !in shown) {
            return Suggestion(
                Kind.ADD_START_TAB, startTab,
                "L'application s'ouvre sur un onglet absent de la barre. " +
                    "L'ajouter le rend joignable en un tap.",
            )
        }
        if ("search" !in shown && shown.size < MAX_NAV_TABS) {
            return Suggestion(
                Kind.ADD_SEARCH, "search",
                "La recherche n'est pas dans la barre. " +
                    "L'ajouter crée son orbe dédié, comme par défaut.",
            )
        }
        return null
    }
}

/**
 * Paramètres de rendu résolus d'un style de barre (logique pure, testée).
 *
 * `classic` et `dynamic` rendaient à l'identique : la condition de libellé
 * contenait une tautologie. Ils se distinguent désormais réellement :
 *  - `classic`: emplacements de même largeur minimale, aucun étirement
 *    animé, libellés selon le réglage (`all` = tous les onglets) ;
 *  - `dynamic`: l'onglet actif s'étire (largeur minimale supérieure,
 *    transition animée) et porte seul son libellé, même en mode `all` —
 *    c'est le principe décrit par l'aperçu des réglages ;
 *  - `reference`: pilule centrée, onglet actif 2,4× plus large, libellé
 *    de l'actif seulement ; sa largeur suit `barWide`/`floating` au lieu
 *    d'ignorer ces réglages.
 *
 * Dans les trois styles, `labelMode = "none"` supprime tout libellé.
 */
data class NavBarRenderParams(
    val style: String,
    val labelOnSelected: Boolean,
    val labelOnUnselected: Boolean,
    val animateSelectedWidth: Boolean,
    val selectedMinWidthDp: Int,
    val unselectedMinWidthDp: Int,
    val selectedFlex: Float,
    val widthFraction: Float,
    /** Emplacement (bas par défaut, historique). */
    val placement: NavPlacement = NavPlacement.BOTTOM,
    /** La variante impose un rendu docké même si `floating` est actif. */
    val forceDocked: Boolean = false,
    /** Recherche en orbe séparé (styles historiques + orb_pill). */
    val searchOrb: Boolean = true,
) {
    fun showLabel(selected: Boolean): Boolean =
        if (selected) labelOnSelected else labelOnUnselected
}

fun navBarRenderParams(
    style: String?,
    labelMode: String,
    barWide: Boolean = false,
    floating: Boolean = true,
): NavBarRenderParams {
    val normalized = normalizeNavBarStyle(style)
    val labels = labelMode.trim().lowercase()
    return when (normalized) {
        "classic" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = labels == "all",
            animateSelectedWidth = false,
            selectedMinWidthDp = 56,
            unselectedMinWidthDp = 56,
            selectedFlex = 1f,
            widthFraction = 1f,
        )
        "dynamic" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = false,
            animateSelectedWidth = true,
            selectedMinWidthDp = 112,
            unselectedMinWidthDp = 52,
            selectedFlex = 1.6f,
            widthFraction = 1f,
        )
        "docked_m3" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = labels == "all",
            animateSelectedWidth = false,
            selectedMinWidthDp = 64,
            unselectedMinWidthDp = 64,
            selectedFlex = 1f,
            widthFraction = 1f,
            forceDocked = true,
            searchOrb = false,
        )
        "orb_pill" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = false,
            animateSelectedWidth = true,
            selectedMinWidthDp = 64,
            unselectedMinWidthDp = 48,
            selectedFlex = 1.3f,
            widthFraction = if (barWide) 0.96f else 0.88f,
            // Orbe de recherche séparée, comme les styles historiques ;
            // dans la pilule, l'actif est en plus relevé en orbe.
            searchOrb = true,
        )
        "liquid_glass" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = labels == "all",
            animateSelectedWidth = true,
            selectedMinWidthDp = 72,
            unselectedMinWidthDp = 52,
            selectedFlex = 1.5f,
            widthFraction = if (!floating) 1f else if (barWide) 0.96f else 0.92f,
            searchOrb = false,
        )
        "top_bar" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = labels == "all",
            animateSelectedWidth = false,
            selectedMinWidthDp = 56,
            unselectedMinWidthDp = 56,
            selectedFlex = 1f,
            widthFraction = 1f,
            placement = NavPlacement.TOP,
            searchOrb = false,
        )
        "drawer" -> NavBarRenderParams(
            style = normalized,
            // Un tiroir liste toujours ses libellés, sauf mode « none ».
            labelOnSelected = labels != "none",
            labelOnUnselected = labels != "none",
            animateSelectedWidth = false,
            selectedMinWidthDp = 0,
            unselectedMinWidthDp = 0,
            selectedFlex = 1f,
            widthFraction = 1f,
            placement = NavPlacement.DRAWER,
            searchOrb = false,
        )
        "rail" -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = labels == "all",
            animateSelectedWidth = false,
            selectedMinWidthDp = 56,
            unselectedMinWidthDp = 56,
            selectedFlex = 1f,
            widthFraction = 1f,
            placement = NavPlacement.RAIL,
            searchOrb = false,
        )
        else -> NavBarRenderParams(
            style = normalized,
            labelOnSelected = labels != "none",
            labelOnUnselected = false,
            animateSelectedWidth = true,
            selectedMinWidthDp = 0,
            unselectedMinWidthDp = 0,
            selectedFlex = SELECTED_FLEX,
            widthFraction = when {
                !floating -> 1f
                barWide -> 0.96f
                else -> 0.85f
            },
        )
    }
}
/** Espace réservé au contenu pour qu'une barre basse ne masque jamais la dernière action. */
fun navContentBottomInsetDp(
    visible: Boolean,
    placement: NavPlacement,
    usesRail: Boolean,
    floating: Boolean,
    style: String?,
    barLift: Int,
): Int {
    if (!visible || usesRail || placement != NavPlacement.BOTTOM) return 0
    if (!floating || normalizeNavBarStyle(style) == "docked_m3") return 56
    // 52 dp de barre + marges + zone de navigation système courante.
    return 88 + barLift.coerceIn(0, 64)
}

private val BAR_HEIGHT = 52.dp
private val BAR_RADIUS = 20.dp
private val ITEM_RADIUS = 12.dp
private const val ANIM_MS = 220

/** Un onglet tel que la barre le consomme. */
data class PillNavItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector = icon,
    val onClick: () -> Unit,
)

@Composable
fun EsPillNavBar(
    items: List<PillNavItem>,
    selectedRoute: String?,
    modifier: Modifier = Modifier,
    translucent: Boolean = false,
    widthFraction: Float = 0.85f,
    bottomLift: Dp = 0.dp,
    /** Réglage « libellés » : "none" supprime aussi le libellé de l'actif. */
    labelMode: String = "selected",
    /** Barre flottante ou dockée pleine largeur (réglage honoré). */
    floating: Boolean = true,
    /** Fond de la plaque dockée ; transparent = surface du thème. */
    plateColor: Color = Color.Transparent,
    /** Marge horizontale minimale (réglage « marge de la barre »). */
    minHorizontalMarginDp: Int = 0,
) {
    if (items.isEmpty()) return
    val params = navBarRenderParams(
        style = "reference",
        labelMode = labelMode,
        barWide = widthFraction > 0.85f,
        floating = floating,
    )
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }.coerceAtLeast(0)
    // Sans libellé, l'actif n'a pas besoin de s'étirer autant : il garde une
    // présence nette sans voler la place des autres onglets.
    val selectedFlex = if (params.labelOnSelected) SELECTED_FLEX else 1.4f
    val totalFlex = selectedFlex + UNSELECTED_FLEX * (items.size - 1)
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (floating) BAR_RADIUS else 0.dp)
    val barBackground = when {
        !floating && plateColor != Color.Transparent -> plateColor
        !floating -> scheme.surfaceContainer
        else -> scheme.surfaceContainer.copy(alpha = if (translucent) 0.30f else 0.95f)
    }

    Box(modifier.fillMaxWidth().padding(bottom = bottomLift), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // La fraction de référence (85 %) reste la cible, mais la marge
            // réglée par l'utilisateur est un plancher : une marge de 48 dp
            // ne doit pas être silencieusement ignorée par ce style.
            val byFraction = maxWidth * widthFraction.coerceIn(0.5f, 1f)
            val byMargin = maxWidth - (minHorizontalMarginDp.coerceIn(0, 64) * 2).dp
            val barWidth = if (floating) minOf(byFraction, byMargin).coerceAtLeast(200.dp) else maxWidth
            val innerWidth = barWidth - 20.dp // marge intérieure 10 de chaque côté
            Row(
                Modifier
                    .align(Alignment.Center)
                    .width(barWidth)
                    .then(
                        if (floating) {
                            Modifier.shadow(elevation = 8.dp, shape = shape, clip = false)
                        } else {
                            Modifier
                        },
                    )
                    .clip(shape)
                    .background(barBackground)
                    .border(0.8.dp, scheme.onSurface.copy(alpha = 0.08f), shape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .height(BAR_HEIGHT),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                val motion = LocalAppMotion.current
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val flex = if (selected) selectedFlex else UNSELECTED_FLEX
                    val target = innerWidth * (flex / totalFlex)
                    val animatedWidth by animateDpAsState(
                        targetValue = target,
                        animationSpec = tween(if (motion.enabled) ANIM_MS else 0, easing = CalmEasing),
                        label = "largeur_onglet",
                    )
                    PillNavEntry(
                        item = item,
                        selected = selected,
                        showLabel = params.showLabel(selected),
                        modifier = Modifier
                            .width(animatedWidth)
                            .testTag("pill_nav_${item.route}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PillNavEntry(
    item: PillNavItem,
    selected: Boolean,
    showLabel: Boolean = selected,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = LocalAppMotion.current
    val interaction = remember { MutableInteractionSource() }
    val fg = if (selected) scheme.onPrimaryContainer else scheme.onSurface.copy(alpha = 0.72f)
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(ITEM_RADIUS))
            .background(if (selected) scheme.primaryContainer else Color.Transparent)
            .esFocusRing(cornerDp = 12f)
            .esTabSemantics(item.label, selected, item.onClick)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = item.onClick,
            )
            .padding(horizontal = if (selected) 18.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) item.selectedIcon else item.icon,
            contentDescription = item.label,
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
        // Le libellé n'apparaît que sur l'onglet actif, en glissant depuis la
        // gauche plutôt qu'en apparaissant d'un coup.
        AnimatedVisibility(
            visible = showLabel,
            enter = expandHorizontally(tween(if (motion.enabled) ANIM_MS else 0, easing = CalmEasing)) +
                fadeIn(tween(if (motion.enabled) 180 else 0)),
            exit = shrinkHorizontally(tween(if (motion.enabled) ANIM_MS else 0, easing = CalmEasing)) +
                fadeOut(tween(if (motion.enabled) 120 else 0)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(8.dp))
                Text(
                    item.label,
                    color = scheme.onPrimaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
