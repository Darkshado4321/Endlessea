package dev.endlesssea.app.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navigation
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.iptv.IptvScreen
import dev.endlesssea.app.torrent.TorrentScreen
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.details.DetailsScreen
import dev.endlesssea.app.ui.downloads.DownloadedFolderScreen
import dev.endlesssea.app.ui.downloads.DownloadsScreen
import dev.endlesssea.app.ui.explore.AgendaScreen
import dev.endlesssea.app.ui.explore.ExploreScreen
import dev.endlesssea.app.ui.explore.SeeAllScreen
import dev.endlesssea.app.ui.extensions.ExtensionTestScreen
import dev.endlesssea.app.ui.extensions.ExtensionsScreen
import dev.endlesssea.app.ui.history.HistoryScreen
import dev.endlesssea.app.ui.home.ForYouScreen
import dev.endlesssea.app.ui.home.HomeScreen
import dev.endlesssea.app.ui.home.HomeUiBus
import dev.endlesssea.app.ui.library.LibraryScreen
import dev.endlesssea.app.ui.motion.LocalAppMotion
import androidx.compose.ui.focus.focusRequester
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.search.SearchScreen
import dev.endlesssea.app.ui.settings.SettingsScreen
import dev.endlesssea.app.ui.statistics.StatisticsScreen
import dev.endlesssea.app.ui.tracking.TrackersScreen
import dev.endlesssea.app.ui.analytics.LocalAnalyticsScreen

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home : Screen("home", "Accueil", Icons.Filled.Home)
    data object Explore : Screen("explore", "Explorer", Icons.Filled.Explore)
    data object Search : Screen("search", "Recherche", Icons.Filled.Search)
    data object Library : Screen("library", "Bibliothèque", Icons.AutoMirrored.Filled.PlaylistPlay)
    data object Favorites : Screen("favorites", "Favoris", Icons.Filled.Favorite)
    data object ForYou : Screen("forYou", "Suggestions", Icons.Filled.AutoAwesome)
    data object Agenda : Screen("agenda", "Calendrier", Icons.Filled.CalendarMonth)
    data object Downloads : Screen("downloads", "Téléchargements", Icons.Filled.Download)
    data object Statistics : Screen("statistics", "Statistiques", Icons.Filled.QueryStats)
    data object Extensions : Screen("extensions", "Extensions", Icons.Filled.Extension)
    data object Settings : Screen("settings", "Réglages", Icons.Filled.Settings)
}

/** Toutes les entrées personnalisables de la barre, dans un ordre stable. */
val allTabScreens: List<Screen> = listOf(
    Screen.Home,
    Screen.Explore,
    Screen.Library,
    Screen.Favorites,
    Screen.ForYou,
    Screen.Agenda,
    Screen.Statistics,
    Screen.Downloads,
    Screen.Settings,
    Screen.Search,
)

/**
 * Params `navbar` du document UI (actions re-tap ES-216), lus via le
 * repository : les barres vivent hors du `LocalUiConfig` de MainActivity.
 * Échec d'accès (aperçu) = params vides = comportement historique.
 */
@Composable
private fun rememberNavbarParams(): Map<String, String> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = androidx.compose.runtime.remember(context) {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                dev.endlesssea.app.ui.config.UiConfigEntryPoint::class.java,
            ).uiConfigRepository()
        }.getOrNull()
    } ?: return emptyMap()
    val resolved by repository.resolved.collectAsStateWithLifecycle()
    return resolved.params["navbar"].orEmpty()
}

/**
 * Tap d'onglet partagé par toutes les variantes de barre : changement
 * d'onglet normal, ou action assignée au re-tap de l'onglet actif
 * (ES-216, défaut = retour racine historique).
 */
private fun navigateTabTap(
    nav: NavHostController,
    route: String,
    currentRoute: String?,
    navbarParams: Map<String, String>,
) {
    val activeBranch = NavigationBranches.tabForDestination(currentRoute)
    val action = NavTabActions.resolveRetap(navbarParams, route, activeBranch)
    when {
        action == null || action == NavTabActions.ROOT ->
            NavigationBranches.navigateToBranch(nav, route, currentRoute)
        NavTabActions.isTabAction(action) ->
            NavigationBranches.navigateToBranch(nav, action, currentRoute)
        else -> {
            val branch = activeBranch ?: route
            val target = "$branch/$action"
            if (currentRoute != target) {
                nav.navigate(target) { launchSingleTop = true }
            }
        }
    }
}

/**
 * Barre de navigation flottante en verre dépoli :
 * - Pilule principale (Accueil, Explorer, Bibliothèque par défaut + onglets optionnels)
 * - Orbe de recherche isolé tout seul à l'extrême droite (`Screen.Search`).
 */
@Composable
fun EsBottomBar(
    nav: NavHostController,
    currentRoute: String?,
    tabs: Set<String>,
    order: List<String> = AppPrefs.ALL_TAB_ROUTES,
    marginDp: Int = 16,
    // Défaut aligné sur AppPrefs (« reference »), pas un troisième défaut.
    style: String = DEFAULT_NAV_BAR_STYLE,
    translucent: Boolean = true,
    labelMode: String = "selected",
    barScale: Float = 1f,
    barLift: Int = 0,
    barWide: Boolean = false,
    floating: Boolean = true,
    plate: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAppMotion.current
    val interfaceStyle = dev.endlesssea.app.ui.components.UiTuning.interfaceStyle.collectAsStateWithLifecycle().value
    val byRoute = allTabScreens.associateBy { it.route }
    // §tranche2 : routes validées (inconnue ignorée, doublon dédupliqué,
    // onglet activé jamais perdu, repli accueil).
    val shown = validatedNavTabs(order, tabs, allTabScreens.map { it.route })
        .mapNotNull { byRoute[it] }
    val activeBranch = NavigationBranches.tabForDestination(currentRoute)
    // Résolution pure du style : classic ≠ dynamic, inconnu → défaut persisté.
    val barParams = navBarRenderParams(
        style = style,
        labelMode = labelMode,
        barWide = barWide,
        floating = floating,
    )
    val mainTabs = if (barParams.searchOrb) {
        shown.filter { it.route != Screen.Search.route }.ifEmpty { shown.take(1) }
    } else {
        shown
    }
    val searchStandalone = if (barParams.searchOrb) {
        shown.firstOrNull { it.route == Screen.Search.route }
    } else {
        null
    }

    val pillShape = RoundedCornerShape(if (floating) 28.dp else 0.dp)
    val barDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val borderColor = when (interfaceStyle) {
        "epure_m3" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        "minimal" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
        else -> (if (barDark) Color.White else MaterialTheme.colorScheme.outline)
            .copy(alpha = if (barDark) 0.16f else 0.24f)
    }

    val navbarParams = rememberNavbarParams()
    fun navigateTo(route: String) {
        navigateTabTap(nav, route, currentRoute, navbarParams)
    }

    // §tranche2 : variantes basses nouvelles, mêmes routes/onglets.
    fun pillItems(screens: List<Screen>): List<PillNavItem> = screens.map { screen ->
        PillNavItem(
            route = screen.route,
            label = t(screen.label),
            icon = screen.icon,
            onClick = { navigateTo(screen.route) },
        )
    }
    when (barParams.style) {
        "docked_m3" -> {
            DockedM3NavBar(
                items = pillItems(shown), selectedRoute = activeBranch,
                labelMode = labelMode, barScale = barScale, plate = plate,
                modifier = modifier,
            )
            return
        }
        "orb_pill" -> {
            Row(
                modifier = modifier.fillMaxWidth()
                    .padding(horizontal = if (floating) 10.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                OrbPillNavBar(
                    items = pillItems(mainTabs), selectedRoute = activeBranch,
                    labelMode = labelMode, marginDp = marginDp, barScale = barScale,
                    barLift = barLift, floating = floating, translucent = translucent,
                    modifier = Modifier.weight(1f),
                )
                if (searchStandalone != null) {
                    Spacer(Modifier.width(10.dp))
                    EsSearchOrb(
                        screen = searchStandalone,
                        selected = activeBranch == searchStandalone.route,
                        floating = floating,
                        translucent = translucent,
                        shape = CircleShape,
                        floatingSizeDp = 56,
                        onClick = { navigateTo(searchStandalone.route) },
                    )
                }
            }
            return
        }
        "liquid_glass" -> {
            LiquidGlassNavBar(
                items = pillItems(shown), selectedRoute = activeBranch,
                labelMode = labelMode, marginDp = marginDp, barScale = barScale,
                barLift = barLift, floating = floating, translucent = translucent,
                modifier = modifier,
            )
            return
        }
        // top_bar/drawer/rail sont placés par MainActivity selon
        // barParams.placement ; si on les reçoit ici, repli bas sûr.
        "top_bar", "drawer", "rail" -> Unit
    }

    // §barre-de-reference : style aux proportions relevees dans les sources de
    // la reference principale (85 % de large, onglet actif 2,4 fois plus large,
    // rebond de 450 ms). Rendu par un composant dedie plutot qu'en tordant la
    // barre historique, qui doit rester disponible.
    if (barParams.style == "reference") {
        // Les réglages de barre s'appliquent aussi à ce style : marge
        // minimale, échelle, largeur, libellés, flottant/docké, lift — et
        // l'orbe de recherche, que ce style faisait disparaître alors que
        // l'utilisateur avait choisi l'onglet Recherche.
        Row(
            modifier = modifier
                .fillMaxWidth()
                .then(
                    if (floating) {
                        Modifier.padding(bottom = barLift.coerceAtLeast(0).dp)
                    } else {
                        Modifier.background(
                            if (plate != Color.Transparent) plate
                            else MaterialTheme.colorScheme.surfaceContainer,
                        )
                    },
                )
                .graphicsLayer {
                    val s = if (floating) barScale.coerceIn(0.8f, 1.6f) else 1f
                    scaleX = s
                    scaleY = s
                }
                .padding(horizontal = if (searchStandalone != null && floating) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            EsPillNavBar(
                items = mainTabs.map { screen ->
                    PillNavItem(
                        route = screen.route,
                        label = t(screen.label),
                        icon = screen.icon,
                        onClick = { navigateTo(screen.route) },
                    )
                },
                selectedRoute = activeBranch,
                modifier = Modifier.weight(1f),
                translucent = translucent,
                widthFraction = barParams.widthFraction,
                labelMode = labelMode,
                floating = floating,
                plateColor = plate,
                minHorizontalMarginDp = if (floating && !barWide) marginDp else 0,
            )
            if (searchStandalone != null) {
                Spacer(Modifier.width(10.dp))
                EsSearchOrb(
                    screen = searchStandalone,
                    selected = activeBranch == searchStandalone.route,
                    floating = floating,
                    translucent = translucent,
                    shape = RoundedCornerShape(if (floating) 20.dp else 16.dp),
                    floatingSizeDp = 52,
                    onClick = { navigateTo(searchStandalone.route) },
                )
            }
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (floating) {
                    Modifier
                        .padding(
                            horizontal = if (barWide) 10.dp else marginDp.coerceAtLeast(12).dp,
                            vertical = 6.dp,
                        )
                        .padding(bottom = barLift.coerceAtLeast(0).dp)
                } else {
                    val dockedBg = if (plate != Color.Transparent) plate else MaterialTheme.colorScheme.surfaceContainer
                    Modifier
                        .background(dockedBg)
                        .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                },
            )
            .graphicsLayer {
                scaleX = if (floating) barScale else 1f
                scaleY = if (floating) barScale else 1f
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (searchStandalone != null) Arrangement.SpaceBetween else Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            val floatingGlassBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                alpha = if (barDark) 0.86f else 0.92f,
            )
            Row(
                modifier = Modifier
                    .weight(1f, fill = barWide || searchStandalone != null)
                    .then(if (floating && interfaceStyle == "endless_sea") Modifier.shadow(8.dp, pillShape) else Modifier)
                    .then(
                        when {
                            !floating -> Modifier.background(Color.Transparent)
                            interfaceStyle == "epure_m3" -> Modifier.clip(pillShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            interfaceStyle == "minimal" -> Modifier.clip(pillShape).background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f))
                            translucent -> Modifier.clip(pillShape).background(floatingGlassBg)
                            else -> Modifier.clip(pillShape).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))
                        },
                    )
                    .then(if (floating) Modifier.border(1.dp, borderColor, pillShape) else Modifier)
                    .padding(horizontal = if (floating) 6.dp else 2.dp, vertical = if (floating) 4.dp else 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mainTabs.forEach { screen ->
                    val selected = activeBranch == screen.route
                    // classic : libellés selon le réglage (tous en mode « all »),
                    // emplacements égaux, pas d'étirement animé.
                    // dynamic : seul l'actif porte son libellé et s'étire.
                    val showLabel = barParams.showLabel(selected)
                    val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val fgColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)

                    Row(
                        modifier = Modifier
                            .widthIn(
                                min = (if (selected) barParams.selectedMinWidthDp
                                else barParams.unselectedMinWidthDp).dp,
                            )
                            .esFocusRing(cornerDp = 22f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .minimumInteractiveComponentSize()
                            .semantics {
                                role = androidx.compose.ui.semantics.Role.Tab
                                this.selected = selected
                                contentDescription = t(screen.label)
                            }
                            .testTag("nav_tab_${screen.route}")
                            .clickable { navigateTo(screen.route) }
                            .padding(
                                horizontal = if (selected && barParams.animateSelectedWidth) 14.dp else 10.dp,
                                vertical = 8.dp,
                            )
                            .then(
                                if (barParams.animateSelectedWidth) {
                                    Modifier.animateContentSize(
                                        animationSpec = tween(motion.duration(220)),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            screen.icon,
                            contentDescription = t(screen.label),
                            tint = fgColor,
                            modifier = Modifier.size(22.dp),
                        )
                        if (showLabel) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                t(screen.label),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fgColor,
                            )
                        }
                    }
                }
            }

            if (searchStandalone != null) {
                Spacer(Modifier.width(10.dp))
                EsSearchOrb(
                    screen = searchStandalone,
                    selected = activeBranch == searchStandalone.route,
                    floating = floating,
                    translucent = translucent,
                    shape = RoundedCornerShape(20.dp),
                    floatingSizeDp = 52,
                    containerColor = if (interfaceStyle == "endless_sea" &&
                        translucent && floating
                    ) {
                        floatingGlassBg
                    } else {
                        null
                    },
                    onClick = { navigateTo(searchStandalone.route) },
                )
            }
        }
    }
}

/**
 * §tranche14-H (doublons D-01/D-04) : orbe de recherche unique, accès
 * global clair à la recherche. Les trois copies historiques (pilule,
 * référence, classique) partagent désormais états pressé/sélectionné/
 * focus TV du système de boutons ; seule la forme varie par variante.
 */
@Composable
private fun EsSearchOrb(
    screen: Screen,
    selected: Boolean,
    floating: Boolean,
    translucent: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    floatingSizeDp: Int,
    containerColor: Color? = null,
    onClick: () -> Unit,
) {
    EsIconButton(
        icon = screen.icon,
        contentDescription = t(screen.label),
        onClick = onClick,
        selected = selected,
        size = if (floating) floatingSizeDp.dp else 48.dp,
        shape = shape,
        iconSize = 24.dp,
        containerColor = containerColor
            ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                alpha = if (translucent && floating) 0.88f else 0.97f,
            ),
        modifier = Modifier
            .shadow(if (floating) 8.dp else 2.dp, shape)
            .testTag("nav_tab_${screen.route}"),
    )
}

/**
 * NavigationRail adaptative pour les tablettes, écrans pliables dépliés et ChromeOS (>= 600 dp).
 */
@Composable
fun EsNavigationRail(
    nav: NavHostController,
    currentRoute: String?,
    tabs: Set<String>,
    order: List<String> = AppPrefs.ALL_TAB_ROUTES,
    labelMode: String = "selected",
    translucent: Boolean = true,
    modifier: Modifier = Modifier,
    barScale: Float = 1f,
) {
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = validatedNavTabs(order, tabs, allTabScreens.map { it.route })
        .mapNotNull { byRoute[it] }
    val activeBranch = NavigationBranches.tabForDestination(currentRoute)
    val navbarParams = rememberNavbarParams()
    // ES-160 : focus initial du rail en D-pad/TV (premier affichage),
    // sans voler une restauration de focus en attente (retour de fiche).
    val keyboardActive = dev.endlesssea.app.ui.focus.rememberEsKeyboardActive()
    val railFocusRequester = androidx.compose.runtime.remember {
        androidx.compose.ui.focus.FocusRequester()
    }
    LaunchedEffect(Unit) {
        if (keyboardActive) {
            kotlinx.coroutines.delay(150)
            if (!dev.endlesssea.app.ui.focus.EsFocusMemory.store.hasAnyPending()) {
                runCatching { railFocusRequester.requestFocus() }
            }
        }
    }

    NavigationRail(
        modifier = modifier
            .width((80f * barScale.coerceIn(0.8f, 1.4f)).dp)
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .testTag("es_navigation_rail"),
        containerColor = if (translucent) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxHeight()
                .esFocusRestorer()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            shown.forEach { screen ->
                val selected = activeBranch == screen.route
                val showLabel = labelMode == "all" || (labelMode == "selected" && selected)
                NavigationRailItem(
                    selected = selected,
                    onClick = {
                        navigateTabTap(nav, screen.route, currentRoute, navbarParams)
                    },
                    icon = {
                        Icon(
                            imageVector = screen.icon,
                            contentDescription = t(screen.label),
                        )
                    },
                    label = if (showLabel && labelMode != "none") {
                        {
                            Text(
                                t(screen.label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else null,
                    alwaysShowLabel = labelMode == "all",
                    modifier = Modifier
                        .then(
                            if (selected) {
                                Modifier
                                    .focusRequester(railFocusRequester)
                                    .esFocusRing(cornerDp = 24f)
                            } else {
                                Modifier.esFocusRing(cornerDp = 24f)
                            },
                        )
                        .testTag("nav_rail_${screen.route}"),
                )
            }
        }
    }
}

/**
 * Barre haute (variante `top_bar`) : mêmes onglets configurés et mêmes
 * branches que la barre basse, placée en haut par MainActivity.
 */
@Composable
fun EsTopNavigationBar(
    nav: NavHostController,
    currentRoute: String?,
    tabs: Set<String>,
    order: List<String> = AppPrefs.ALL_TAB_ROUTES,
    marginDp: Int = 16,
    labelMode: String = "selected",
    barScale: Float = 1f,
    translucent: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = validatedNavTabs(order, tabs, allTabScreens.map { it.route })
        .mapNotNull { byRoute[it] }
    val navbarParams = rememberNavbarParams()
    TopNavBar(
        items = shown.map { screen ->
            PillNavItem(screen.route, t(screen.label), screen.icon) {
                navigateTabTap(nav, screen.route, currentRoute, navbarParams)
            }
        },
        selectedRoute = NavigationBranches.tabForDestination(currentRoute),
        labelMode = labelMode, marginDp = marginDp, barScale = barScale,
        translucent = translucent, modifier = modifier,
    )
}

/** Tiroir (variante `drawer`) : bouton + panneau, mêmes routes/branches. */
@Composable
fun EsDrawerNavigation(
    nav: NavHostController,
    currentRoute: String?,
    tabs: Set<String>,
    order: List<String> = AppPrefs.ALL_TAB_ROUTES,
    labelMode: String = "selected",
    barLift: Int = 0,
    modifier: Modifier = Modifier,
) {
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = validatedNavTabs(order, tabs, allTabScreens.map { it.route })
        .mapNotNull { byRoute[it] }
    val navbarParams = rememberNavbarParams()
    DrawerNav(
        items = shown.map { screen ->
            PillNavItem(screen.route, t(screen.label), screen.icon) {
                navigateTabTap(nav, screen.route, currentRoute, navbarParams)
            }
        },
        selectedRoute = NavigationBranches.tabForDestination(currentRoute),
        labelMode = labelMode, barLift = barLift, modifier = modifier,
    )
}

@Composable
fun EsNavGraph(nav: NavHostController, startRoute: String = Screen.Home.route) {
    val motion = LocalAppMotion.current
    val enterAnim = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 }
    val exitAnim = fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it / 14 }
    val popEnterAnim = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 14 }
    val popExitAnim = fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 14 }

    val safeStartTab = if (startRoute in NavigationBranches.KNOWN_TABS) startRoute else Screen.Home.route
    val startBranchRoute = NavigationBranches.branchRoute(safeStartTab)

    // §restes-t2 : config résolue poussée dans UiTuning (overlay sûr,
    // voir UiTuning.applyResolvedConfigOverlay) + fond par section
    // derrière le graphe. EsNavGraph est le seul point toujours composé
    // sous le LocalUiConfig de MainActivity.
    val uiConfig = dev.endlesssea.app.ui.config.LocalUiConfig.current
    LaunchedEffect(uiConfig) {
        dev.endlesssea.app.ui.components.UiTuning.applyResolvedConfigOverlay(uiConfig)
    }
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentSection = NavigationBranches.tabForDestination(
        backStackEntry?.destination?.route,
    )
    val sectionBackground = dev.endlesssea.app.ui.components.EsBackgroundLogic
        .sectionVariant(uiConfig.params["background"].orEmpty(), currentSection)
    val sectionBanner by dev.endlesssea.app.ui.components.GlassBackgroundSource
        .currentBanner.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize()) {
        if (sectionBackground != null) {
            dev.endlesssea.app.ui.components.EsBackground(
                variant = sectionBackground,
                imageUri = null,
                bannerUri = sectionBanner,
                dimPercent = 35,
                blurDp = 0,
                params = uiConfig.params["background"].orEmpty(),
                motionEnabled = motion.loop && uiConfig.choices["motion"] != "disabled",
                solidPlain = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
        NavHost(
        navController = nav,
        startDestination = startBranchRoute,
        enterTransition = {
            val fromRoot = NavigationBranches.isRootDestination(initialState.destination.route)
            val toRoot = NavigationBranches.isRootDestination(targetState.destination.route)
            if (!motion.enabled) EnterTransition.None
            else if (fromRoot && toRoot) fadeIn(tween(180))
            else enterAnim
        },
        exitTransition = {
            val fromRoot = NavigationBranches.isRootDestination(initialState.destination.route)
            val toRoot = NavigationBranches.isRootDestination(targetState.destination.route)
            if (!motion.enabled) ExitTransition.None
            else if (fromRoot && toRoot) fadeOut(tween(140))
            else exitAnim
        },
        popEnterTransition = { if (motion.enabled) popEnterAnim else EnterTransition.None },
        popExitTransition = { if (motion.enabled) popExitAnim else ExitTransition.None },
    ) {
        allTabScreens.forEach { tabScreen ->
            val branch = tabScreen.route
            navigation(
                route = NavigationBranches.branchRoute(branch),
                startDestination = NavigationBranches.rootRoute(branch),
            ) {
                installBranchRoot(branch = branch, nav = nav)
                installBranchDestinations(branch = branch, nav = nav)
            }
        }
        }
    }
}

private fun openDetailsInBranch(nav: NavHostController, branch: String, id: String) {
    if (id.startsWith("downloaded:")) {
        nav.navigate("$branch/downloaded/${Uri.encode(id.removePrefix("downloaded:"))}")
    } else {
        nav.navigate("$branch/details/${Uri.encode(id)}")
    }
}

/**
 * ES-233 : chaque destination est une portée de focus (identifiant stable
 * de l'entrée de pile) : au retour d'une fiche, le focus D-pad retombe
 * sur la carte quittée. Voir ui/focus/EsFocus.kt.
 */
private fun NavGraphBuilder.esComposable(
    route: String,
    content: @androidx.compose.runtime.Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable(route) { entry ->
        dev.endlesssea.app.ui.focus.EsFocusScope(entry.id) { content(entry) }
    }
}

private fun NavGraphBuilder.installBranchRoot(branch: String, nav: NavHostController) {
    esComposable(NavigationBranches.rootRoute(branch)) {
        when (branch) {
            Screen.Home.route -> {
                val homeProviderId = HomeUiBus.currentProviderId.collectAsStateWithLifecycle().value
                HomeScreen(
                    onSearch = { nav.navigate("$branch/search/${Uri.encode(homeProviderId)}") },
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onPlayMedia = { id -> nav.navigate("$branch/resume/${Uri.encode(id)}") },
                    onContinue = { item ->
                        val target = item.mediaId.ifBlank { item.id }
                        if (!item.isLocal && !target.startsWith("downloaded:") && !target.startsWith("local:")) {
                            nav.navigate("$branch/resume/${Uri.encode(target)}")
                        } else {
                            openDetailsInBranch(nav, branch, target)
                        }
                    },
                    onOpenContinueDetails = { item -> openDetailsInBranch(nav, branch, item.mediaId.ifBlank { item.id }) },
                    onSeeAll = { pkg, category -> nav.navigate("$branch/seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}") },
                    onOpenAgenda = { tab -> nav.navigate("$branch/agenda/$tab") },
                    onOpenDownloads = { nav.navigate("$branch/downloads") },
                    onOpenSavedSearch = { query, source ->
                        nav.navigate(
                            if (source == "ALL" || source.isBlank()) {
                                "$branch/searchQuery/ALL/${Uri.encode(query)}"
                            } else {
                                "$branch/searchQuery/${Uri.encode(source)}/${Uri.encode(query)}"
                            },
                        )
                    },
                )
            }
            Screen.Explore.route -> {
                ExploreScreen(
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onSeeAll = { pkg, category -> nav.navigate("$branch/seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}") },
                    onOpenAgenda = { tab -> nav.navigate("$branch/agenda/$tab") },
                    onOpenDownloads = { nav.navigate("$branch/downloads") },
                    onSearch = { query, source ->
                        nav.navigate(
                            if (query.isBlank()) "$branch/search/${Uri.encode(source)}"
                            else "$branch/searchQuery/${Uri.encode(source)}/${Uri.encode(query)}",
                        )
                    },
                    onOpenSettings = { nav.navigate("$branch/settings") },
                    onOpenExtensions = { nav.navigate("$branch/extensions") },
                    onOpenTrackers = { nav.navigate("$branch/trackers") },
                    onOpenForYou = { nav.navigate("$branch/forYou") },
                    onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
                )
            }
            Screen.Library.route -> {
                LibraryScreen(
                    onFindSource = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onOpenHistory = { nav.navigate("$branch/history") },
                    onOpenStatistics = { nav.navigate("$branch/statistics") },
                    onPlayDownloaded = { mediaId -> openDetailsInBranch(nav, branch, mediaId) },
                    onOpenForYou = { nav.navigate("$branch/forYou") },
                    onOpenCalendar = { nav.navigate("$branch/agenda/programme") },
                    onOpenDownloads = { nav.navigate("$branch/downloads") },
                    onLocalFolderClick = { folderUri ->
                        openDetailsInBranch(nav, branch, dev.endlesssea.app.local.LocalMediaIds.series(folderUri))
                    },
                    onDownloadedFolderClick = { key -> nav.navigate("$branch/downloaded/${Uri.encode(key)}") },
                )
            }
            Screen.Favorites.route -> {
                LibraryScreen(
                    initialDestination = "FAV",
                    onFindSource = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onOpenHistory = { nav.navigate("$branch/history") },
                    onOpenStatistics = { nav.navigate("$branch/statistics") },
                    onPlayDownloaded = { mediaId -> openDetailsInBranch(nav, branch, mediaId) },
                    onOpenForYou = { nav.navigate("$branch/forYou") },
                    onOpenCalendar = { nav.navigate("$branch/agenda/programme") },
                    onOpenDownloads = { nav.navigate("$branch/downloads") },
                    onLocalFolderClick = { folderUri ->
                        openDetailsInBranch(nav, branch, dev.endlesssea.app.local.LocalMediaIds.series(folderUri))
                    },
                    onDownloadedFolderClick = { key -> nav.navigate("$branch/downloaded/${Uri.encode(key)}") },
                )
            }
            Screen.ForYou.route -> {
                ForYouScreen(
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onBack = { NavigationBranches.navigateToBranch(nav, Screen.Home.route) },
                )
            }
            Screen.Agenda.route -> {
                AgendaScreen(
                    initialTab = "programme",
                    onBack = { NavigationBranches.navigateToBranch(nav, Screen.Explore.route) },
                    onSearch = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
                )
            }
            Screen.Statistics.route -> {
                StatisticsScreen(
                    onBack = { NavigationBranches.navigateToBranch(nav, Screen.Library.route) },
                    onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
                )
            }
            Screen.Downloads.route -> {
                DownloadsScreen(
                    onOpenTorrents = { nav.navigate("$branch/torrents") },
                    onOpenIptv = { nav.navigate("$branch/iptv") },
                    onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
                )
            }
            Screen.Settings.route -> {
                SettingsScreen(
                    onOpenCategory = { category ->
                        nav.navigate("$branch/settingsCategory/${Uri.encode(category)}") {
                            popUpTo(NavigationBranches.rootRoute(branch))
                            launchSingleTop = true
                        }
                    },
                    onOpenHistory = { nav.navigate("$branch/history") },
                    onOpenStatistics = { nav.navigate("$branch/statistics") },
                    onOpenExtensions = { nav.navigate("$branch/extensions") },
                    onOpenTrackers = { nav.navigate("$branch/trackers") },
                    onOpenDiagnostics = { nav.navigate("$branch/diagnostics") },
                    onOpenPersonalServer = { nav.navigate("$branch/personalServer") },
                )
            }
            Screen.Search.route -> {
                SearchScreen(
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onOpenSettings = { nav.navigate("$branch/settings") },
                    onOpenExtensions = { nav.navigate("$branch/extensions") },
                )
            }
        }
    }
}

private fun NavGraphBuilder.installBranchDestinations(branch: String, nav: NavHostController) {
    esComposable("$branch/history") {
        HistoryScreen(
            onBack = { nav.popBackStack() },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
        )
    }
    esComposable("$branch/forYou") {
        ForYouScreen(onMediaClick = { id -> openDetailsInBranch(nav, branch, id) }, onBack = { nav.popBackStack() })
    }
    esComposable("$branch/agenda/{tab}") { entry ->
        AgendaScreen(
            initialTab = entry.arguments?.getString("tab") ?: "programme",
            onBack = { nav.popBackStack() },
            onSearch = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
        )
    }
    esComposable("$branch/exploreSource/{pkg}") { entry ->
        val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
        ExploreScreen(
            initialSource = pkg,
            onBack = { nav.popBackStack() },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onSeeAll = { sourcePkg, category -> nav.navigate("$branch/seeAll/${Uri.encode(sourcePkg)}/${Uri.encode(category)}") },
            onOpenAgenda = { tab -> nav.navigate("$branch/agenda/$tab") },
            onOpenDownloads = { nav.navigate("$branch/downloads") },
            onSearch = { query, source ->
                nav.navigate(
                    if (query.isBlank()) "$branch/search/${Uri.encode(source)}"
                    else "$branch/searchQuery/${Uri.encode(source)}/${Uri.encode(query)}",
                )
            },
            onOpenSettings = { nav.navigate("$branch/settings") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onOpenForYou = { nav.navigate("$branch/forYou") },
        )
    }
    esComposable("$branch/seeAll/{pkg}/{category}") {
        SeeAllScreen(onMediaClick = { id -> openDetailsInBranch(nav, branch, id) }, onBack = { nav.popBackStack() })
    }
    esComposable("$branch/search/{source}") { entry ->
        SearchScreen(
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenSettings = { nav.navigate("$branch/settings") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            initialSource = entry.arguments?.getString("source") ?: "ALL",
        )
    }
    esComposable("$branch/searchQuery/{source}/{query}") { entry ->
        SearchScreen(
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenSettings = { nav.navigate("$branch/settings") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            initialSource = entry.arguments?.getString("source") ?: "ALL",
            initialQuery = entry.arguments?.getString("query").orEmpty(),
        )
    }
    esComposable("$branch/libraryLocal") {
        LibraryScreen(
            initialDestination = "LOCAL",
            onFindSource = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenHistory = { nav.navigate("$branch/history") },
            onOpenStatistics = { nav.navigate("$branch/statistics") },
            onPlayDownloaded = { mediaId -> openDetailsInBranch(nav, branch, mediaId) },
            onOpenForYou = { nav.navigate("$branch/forYou") },
            onOpenCalendar = { nav.navigate("$branch/agenda/programme") },
            onOpenDownloads = { nav.navigate("$branch/downloads") },
            onLocalFolderClick = { folderUri ->
                openDetailsInBranch(nav, branch, dev.endlesssea.app.local.LocalMediaIds.series(folderUri))
            },
            onDownloadedFolderClick = { key -> nav.navigate("$branch/downloaded/${Uri.encode(key)}") },
        )
    }
    esComposable("$branch/favorites") {
        LibraryScreen(
            initialDestination = "FAV",
            onFindSource = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenHistory = { nav.navigate("$branch/history") },
            onOpenStatistics = { nav.navigate("$branch/statistics") },
            onPlayDownloaded = { mediaId -> openDetailsInBranch(nav, branch, mediaId) },
            onOpenForYou = { nav.navigate("$branch/forYou") },
            onOpenCalendar = { nav.navigate("$branch/agenda/programme") },
            onOpenDownloads = { nav.navigate("$branch/downloads") },
            onLocalFolderClick = { folderUri ->
                openDetailsInBranch(nav, branch, dev.endlesssea.app.local.LocalMediaIds.series(folderUri))
            },
            onDownloadedFolderClick = { key -> nav.navigate("$branch/downloaded/${Uri.encode(key)}") },
        )
    }
    esComposable("$branch/downloaded/{key}") { entry ->
        DownloadedFolderScreen(
            folderKey = Uri.decode(entry.arguments?.getString("key").orEmpty()),
            onBack = { nav.popBackStack() },
        )
    }
    esComposable("$branch/localDetails/{folder}") { entry ->
        DetailsScreen(
            mediaId = dev.endlesssea.app.local.LocalMediaIds.series(entry.arguments?.getString("folder").orEmpty()),
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenMedia = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
        )
    }
    esComposable("$branch/downloads") {
        DownloadsScreen(
            onOpenTorrents = { nav.navigate("$branch/torrents") },
            onOpenIptv = { nav.navigate("$branch/iptv") },
            onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
        )
    }
    esComposable("$branch/torrents") { TorrentScreen(onBack = { nav.popBackStack() }) }
    esComposable("$branch/iptv") { IptvScreen(onBack = { nav.popBackStack() }) }
    esComposable("$branch/statistics") {
        StatisticsScreen(
            onBack = { nav.popBackStack() },
            onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
        )
    }
    esComposable("$branch/localAnalytics") {
        LocalAnalyticsScreen(onBack = { nav.popBackStack() })
    }
    esComposable("$branch/extensionTest/{pkg}") {
        ExtensionTestScreen(
            onBack = { nav.popBackStack() },
            onOpen = { id -> openDetailsInBranch(nav, branch, id) },
        )
    }
    esComposable("$branch/extensions") {
        ExtensionsScreen(
            onExplore = { NavigationBranches.navigateToBranch(nav, Screen.Explore.route) },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
            onTestExtension = { pkg -> nav.navigate("$branch/extensionTest/${Uri.encode(pkg)}") },
        )
    }
    esComposable("$branch/settings") {
        SettingsScreen(
            onOpenCategory = { category ->
                nav.navigate("$branch/settingsCategory/${Uri.encode(category)}") {
                    popUpTo("$branch/settings")
                    launchSingleTop = true
                }
            },
            onOpenHistory = { nav.navigate("$branch/history") },
            onOpenStatistics = { nav.navigate("$branch/statistics") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onOpenDiagnostics = { nav.navigate("$branch/diagnostics") },
            onOpenPersonalServer = { nav.navigate("$branch/personalServer") },
        )
    }
    esComposable("$branch/settingsCategory/{category}") { entry ->
        val category = Uri.decode(entry.arguments?.getString("category").orEmpty())
        SettingsScreen(
            initialCategory = category,
            onBackFromCategory = { nav.popBackStack() },
            onOpenCategory = { next ->
                nav.navigate("$branch/settingsCategory/${Uri.encode(next)}") {
                    popUpTo("$branch/settingsCategory/{category}") { inclusive = true }
                    launchSingleTop = true
                }
            },
            onOpenHistory = { nav.navigate("$branch/history") },
            onOpenStatistics = { nav.navigate("$branch/statistics") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onOpenDiagnostics = { nav.navigate("$branch/diagnostics") },
            onOpenPersonalServer = { nav.navigate("$branch/personalServer") },
        )
    }
    esComposable("$branch/diagnostics") {
        dev.endlesssea.app.ui.diagnostics.DiagnosticsScreen(onBack = { nav.popBackStack() })
    }
    esComposable("$branch/trackers") { TrackersScreen(onBack = { nav.popBackStack() }) }
    // §tranche15-E : bibliothèque du serveur personnel (lecture branchée).
    esComposable("$branch/personalServer") {
        dev.endlesssea.app.mediaserver.PersonalServerScreen(onBack = { nav.popBackStack() })
    }
    esComposable("$branch/resume/{id}") { entry ->
        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
        DetailsScreen(
            mediaId = id,
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenMedia = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
            autoResume = true,
        )
    }
    esComposable("$branch/details/{id}") { entry ->
        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
        DetailsScreen(
            mediaId = id,
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenMedia = { id -> openDetailsInBranch(nav, branch, id) },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
        )
    }
}
