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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.filled.GridView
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
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.iptv.IptvScreen
import dev.endlesssea.app.torrent.TorrentScreen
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
import dev.endlesssea.app.ui.search.SearchScreen
import dev.endlesssea.app.ui.settings.SettingsScreen
import dev.endlesssea.app.ui.statistics.StatisticsScreen
import dev.endlesssea.app.ui.tracking.TrackersScreen
import dev.endlesssea.app.ui.analytics.LocalAnalyticsScreen
import dev.endlesssea.app.ui.apps.AppsScreen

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
    data object Apps : Screen("apps", "Applications", Icons.Filled.GridView)
    data object Extensions : Screen("extensions", "Extensions", Icons.Filled.Extension)
    data object Settings : Screen("settings", "Réglages", Icons.Filled.Settings)
}

/** Toutes les entrées personnalisables de la barre, dans un ordre stable. */
val allTabScreens: List<Screen> = listOf(
    Screen.Home,
    Screen.Explore,
    Screen.Library,
    Screen.Downloads,
    Screen.Favorites,
    Screen.ForYou,
    Screen.Agenda,
    Screen.Statistics,
    Screen.Apps,
    Screen.Settings,
    Screen.Search,
)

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
    style: String = "dynamic",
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
    val interfaceStyle = dev.endlesssea.app.ui.components.UiTuning.interfaceStyle.collectAsState().value
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = order.mapNotNull { byRoute[it] }.filter { it.route in tabs }.ifEmpty { listOf(Screen.Home) }
    val mainTabs = shown.filter { it.route != Screen.Search.route }.ifEmpty { shown.take(1) }
    val searchStandalone = shown.firstOrNull { it.route == Screen.Search.route }
    val activeBranch = NavigationBranches.tabForDestination(currentRoute)

    val pillShape = RoundedCornerShape(if (floating) 28.dp else 0.dp)
    val barDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val borderColor = when (interfaceStyle) {
        "epure_m3" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        "minimal" -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
        else -> (if (barDark) Color.White else MaterialTheme.colorScheme.outline)
            .copy(alpha = if (barDark) 0.16f else 0.24f)
    }

    fun navigateTo(route: String) {
        NavigationBranches.navigateToBranch(
            nav = nav,
            targetTabRoute = route,
            currentRoute = currentRoute,
        )
    }

    // §barre-de-reference : style aux proportions relevees dans les sources de
    // la reference principale (85 % de large, onglet actif 2,4 fois plus large,
    // rebond de 450 ms). Rendu par un composant dedie plutot qu'en tordant la
    // barre historique, qui doit rester disponible.
    // Le composant de référence ne sait rendre que sa pilule principale. Quand
    // Recherche est activée, utiliser le rendu complet plutôt que de la perdre.
    if (style == "reference" && searchStandalone == null) {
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
            modifier = modifier,
            translucent = translucent,
            bottomLift = barLift.coerceAtLeast(0).dp,
        )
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
                    val showLabel = labelMode == "all" ||
                        (labelMode == "selected" && selected && (style == "dynamic" || labelMode == "selected"))
                    val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val fgColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .minimumInteractiveComponentSize()
                            .testTag("nav_tab_${screen.route}")
                            .clickable { navigateTo(screen.route) }
                            .padding(horizontal = if (selected) 12.dp else 10.dp, vertical = 8.dp)
                            .animateContentSize(animationSpec = tween(motion.duration(220))),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            screen.icon,
                            contentDescription = t(screen.label),
                            tint = fgColor,
                            modifier = Modifier.size(22.dp),
                        )
                        if (showLabel && labelMode != "none") {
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
                val searchSelected = activeBranch == searchStandalone.route
                val orbBg = if (searchSelected) {
                    MaterialTheme.colorScheme.primary
                } else if (interfaceStyle == "endless_sea" && translucent && floating) {
                    floatingGlassBg
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val orbFg = if (searchSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }

                val searchShape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .size(if (floating) 52.dp else 48.dp)
                        .minimumInteractiveComponentSize()
                        .shadow(if (floating && interfaceStyle == "endless_sea") 8.dp else 2.dp, searchShape)
                        .clip(searchShape)
                        .background(orbBg)
                        .border(
                            1.dp,
                            if (searchSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else borderColor,
                            searchShape,
                        )
                        .testTag("nav_tab_${searchStandalone.route}")
                        .clickable { navigateTo(searchStandalone.route) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        searchStandalone.icon,
                        contentDescription = t(searchStandalone.label),
                        tint = orbFg,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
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
) {
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = order.mapNotNull { byRoute[it] }.filter { it.route in tabs }.ifEmpty { listOf(Screen.Home) }
    val activeBranch = NavigationBranches.tabForDestination(currentRoute)

    NavigationRail(
        modifier = modifier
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
                        NavigationBranches.navigateToBranch(
                            nav = nav,
                            targetTabRoute = screen.route,
                            currentRoute = currentRoute,
                        )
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
                    modifier = Modifier.testTag("nav_rail_${screen.route}"),
                )
            }
        }
    }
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

private fun openDetailsInBranch(nav: NavHostController, branch: String, id: String) {
    if (id.startsWith("downloaded:")) {
        nav.navigate("$branch/downloaded/${Uri.encode(id.removePrefix("downloaded:"))}")
    } else {
        nav.navigate("$branch/details/${Uri.encode(id)}")
    }
}

private fun NavGraphBuilder.installBranchRoot(branch: String, nav: NavHostController) {
    composable(NavigationBranches.rootRoute(branch)) {
        when (branch) {
            Screen.Home.route -> {
                val homeProviderId = HomeUiBus.currentProviderId.collectAsState().value
                HomeScreen(
                    onSearch = { nav.navigate("$branch/search/${Uri.encode(homeProviderId)}") },
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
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
                )
            }
            Screen.Explore.route -> {
                ExploreScreen(
                    onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
                    onSeeAll = { pkg, category -> nav.navigate("$branch/seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}") },
                    onOpenAgenda = { tab -> nav.navigate("$branch/agenda/$tab") },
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
                    onOpenDownloads = { nav.navigate("$branch/downloads") },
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
            Screen.Apps.route -> {
                AppsScreen(
                    onBack = { NavigationBranches.navigateToBranch(nav, Screen.Home.route) },
                )
            }
            Screen.Settings.route -> {
                SettingsScreen(
                    onOpenHistory = { nav.navigate("$branch/history") },
                    onOpenStatistics = { nav.navigate("$branch/statistics") },
                    onOpenExtensions = { nav.navigate("$branch/extensions") },
                    onOpenTrackers = { nav.navigate("$branch/trackers") },
                    onOpenDiagnostics = { nav.navigate("$branch/diagnostics") },
                )
            }
            Screen.Search.route -> {
                SearchScreen(onMediaClick = { id -> openDetailsInBranch(nav, branch, id) })
            }
        }
    }
}

private fun NavGraphBuilder.installBranchDestinations(branch: String, nav: NavHostController) {
    composable("$branch/history") {
        HistoryScreen(
            onBack = { nav.popBackStack() },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
        )
    }
    composable("$branch/forYou") {
        ForYouScreen(onMediaClick = { id -> openDetailsInBranch(nav, branch, id) }, onBack = { nav.popBackStack() })
    }
    composable("$branch/agenda/{tab}") { entry ->
        AgendaScreen(
            initialTab = entry.arguments?.getString("tab") ?: "programme",
            onBack = { nav.popBackStack() },
            onSearch = { query -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(query)}") },
        )
    }
    composable("$branch/exploreSource/{pkg}") { entry ->
        val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
        ExploreScreen(
            initialSource = pkg,
            onBack = { nav.popBackStack() },
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            onSeeAll = { sourcePkg, category -> nav.navigate("$branch/seeAll/${Uri.encode(sourcePkg)}/${Uri.encode(category)}") },
            onOpenAgenda = { tab -> nav.navigate("$branch/agenda/$tab") },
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
            onOpenDownloads = { nav.navigate("$branch/downloads") },
        )
    }
    composable("$branch/seeAll/{pkg}/{category}") {
        SeeAllScreen(onMediaClick = { id -> openDetailsInBranch(nav, branch, id) }, onBack = { nav.popBackStack() })
    }
    composable("$branch/search/{source}") { entry ->
        SearchScreen(
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            initialSource = entry.arguments?.getString("source") ?: "ALL",
        )
    }
    composable("$branch/searchQuery/{source}/{query}") { entry ->
        SearchScreen(
            onMediaClick = { id -> openDetailsInBranch(nav, branch, id) },
            initialSource = entry.arguments?.getString("source") ?: "ALL",
            initialQuery = entry.arguments?.getString("query").orEmpty(),
        )
    }
    composable("$branch/libraryLocal") {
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
    composable("$branch/favorites") {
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
    composable("$branch/downloaded/{key}") { entry ->
        DownloadedFolderScreen(
            folderKey = Uri.decode(entry.arguments?.getString("key").orEmpty()),
            onBack = { nav.popBackStack() },
        )
    }
    composable("$branch/localDetails/{folder}") { entry ->
        DetailsScreen(
            mediaId = dev.endlesssea.app.local.LocalMediaIds.series(entry.arguments?.getString("folder").orEmpty()),
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
        )
    }
    composable("$branch/downloads") {
        DownloadsScreen(
            onOpenTorrents = { nav.navigate("$branch/torrents") },
            onOpenIptv = { nav.navigate("$branch/iptv") },
            onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
        )
    }
    composable("$branch/torrents") { TorrentScreen(onBack = { nav.popBackStack() }) }
    composable("$branch/iptv") { IptvScreen(onBack = { nav.popBackStack() }) }
    composable("$branch/statistics") {
        StatisticsScreen(
            onBack = { nav.popBackStack() },
            onOpenLocalAnalytics = { nav.navigate("$branch/localAnalytics") },
        )
    }
    composable("$branch/localAnalytics") {
        LocalAnalyticsScreen(onBack = { nav.popBackStack() })
    }
    composable("$branch/extensionTest/{pkg}") {
        ExtensionTestScreen(
            onBack = { nav.popBackStack() },
            onOpen = { id -> openDetailsInBranch(nav, branch, id) },
        )
    }
    composable("$branch/extensions") {
        ExtensionsScreen(
            onExplore = { NavigationBranches.navigateToBranch(nav, Screen.Explore.route) },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
            onTestExtension = { pkg -> nav.navigate("$branch/extensionTest/${Uri.encode(pkg)}") },
        )
    }
    composable("$branch/settings") {
        SettingsScreen(
            onOpenHistory = { nav.navigate("$branch/history") },
            onOpenStatistics = { nav.navigate("$branch/statistics") },
            onOpenExtensions = { nav.navigate("$branch/extensions") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onOpenDiagnostics = { nav.navigate("$branch/diagnostics") },
        )
    }
    composable("$branch/diagnostics") {
        dev.endlesssea.app.ui.diagnostics.DiagnosticsScreen(onBack = { nav.popBackStack() })
    }
    composable("$branch/trackers") { TrackersScreen(onBack = { nav.popBackStack() }) }
    composable("$branch/resume/{id}") { entry ->
        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
        DetailsScreen(
            mediaId = id,
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
            autoResume = true,
        )
    }
    composable("$branch/details/{id}") { entry ->
        val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
        DetailsScreen(
            mediaId = id,
            onBack = { nav.popBackStack() },
            onDownloadQueued = { nav.navigate("$branch/downloads") },
            onOpenTrackers = { nav.navigate("$branch/trackers") },
            onSearchRelated = { title -> nav.navigate("$branch/searchQuery/ALL/${Uri.encode(title)}") },
            onOpenExtension = { pkg -> nav.navigate("$branch/exploreSource/${Uri.encode(pkg)}") },
        )
    }
}
