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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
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

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home : Screen("home", "Accueil", Icons.Filled.Home)
    data object Explore : Screen("explore", "Explorer", Icons.Filled.Explore)
    data object Search : Screen("search", "Recherche", Icons.Filled.Search)
    data object Library : Screen("library", "Bibliothèque", Icons.AutoMirrored.Filled.PlaylistPlay)
    data object Downloads : Screen("downloads", "Téléchargements", Icons.Filled.Download)
    data object Statistics : Screen("statistics", "Statistiques", Icons.Filled.QueryStats)
    data object Extensions : Screen("extensions", "Extensions", Icons.Filled.Explore)
    data object Settings : Screen("settings", "Réglages", Icons.Filled.Settings)
}

/** Toutes les entrées possibles de la barre, dans un ordre stable. */
val allTabScreens: List<Screen> =
    listOf(Screen.Home, Screen.Search, Screen.Library, Screen.Downloads, Screen.Settings)

/**
 * Barre de navigation flottante en verre dépoli :
 * - Pilule principale (Accueil, Bibliothèque, Téléchargements, Réglages)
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
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = order.mapNotNull { byRoute[it] }.filter { it.route in tabs }.ifEmpty { listOf(Screen.Home) }
    val mainTabs = shown.filter { it.route != Screen.Search.route }.ifEmpty { shown.take(1) }
    val searchStandalone = shown.firstOrNull { it.route == Screen.Search.route }

    val pillShape = RoundedCornerShape(if (floating) 28.dp else 0.dp)
    val barDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val borderColor = (if (barDark) Color.White else MaterialTheme.colorScheme.outline)
        .copy(alpha = if (barDark) 0.24f else 0.30f)

    fun navigateTo(route: String) {
        nav.navigate(route) {
            popUpTo(Screen.Home.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (floating) {
                    Modifier
                        .padding(
                            horizontal = if (barWide) 8.dp else marginDp.coerceAtLeast(14).dp,
                            vertical = 8.dp,
                        )
                        .padding(bottom = (barLift + 6).dp)
                } else {
                    Modifier.background(plate).padding(horizontal = 8.dp, vertical = 4.dp)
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
            Row(
                modifier = Modifier
                    .weight(1f, fill = barWide || searchStandalone != null)
                    .then(if (floating) Modifier.shadow(12.dp, pillShape) else Modifier)
                    .then(
                        when {
                            !floating -> Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            translucent -> Modifier.glass(cornerRadius = 28.dp)
                            else -> Modifier.clip(pillShape).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))
                        },
                    )
                    .then(if (floating) Modifier.border(1.dp, borderColor, pillShape) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mainTabs.forEach { screen ->
                    val selected = currentRoute == screen.route
                    val showLabel = labelMode == "all" ||
                        (labelMode == "selected" && selected && (style == "dynamic" || labelMode == "selected"))
                    val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val fgColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .minimumInteractiveComponentSize()
                            .testTag("nav_tab_${screen.route}")
                            .clickable { navigateTo(screen.route) }
                            .padding(horizontal = if (selected) 13.dp else 11.dp, vertical = 12.dp)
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
                val searchSelected = currentRoute == searchStandalone.route ||
                    currentRoute?.startsWith("search") == true
                val orbBg = if (searchSelected) {
                    MaterialTheme.colorScheme.primary
                } else if (translucent && floating) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val orbFg = if (searchSelected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }

                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .minimumInteractiveComponentSize()
                        .shadow(if (floating) 12.dp else 4.dp, CircleShape)
                        .then(
                            if (!searchSelected && translucent && floating) {
                                Modifier.glass(cornerRadius = 27.dp)
                            } else {
                                Modifier.clip(CircleShape).background(orbBg)
                            },
                        )
                        .border(
                            1.dp,
                            if (searchSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else borderColor,
                            CircleShape,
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

@Composable
fun EsNavGraph(nav: NavHostController, startRoute: String = Screen.Home.route) {
    fun openDetails(nav: NavHostController, id: String) = nav.navigate("details/${Uri.encode(id)}")

    val motion = LocalAppMotion.current
    val tabs = allTabScreens.map { it.route }.toSet()
    val enterAnim = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 }
    val exitAnim = fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it / 14 }
    val popEnterAnim = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 14 }
    val popExitAnim = fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 14 }

    val safeStart = if (startRoute in tabs) startRoute else Screen.Home.route
    NavHost(
        navController = nav,
        startDestination = safeStart,
        enterTransition = {
            if (!motion.enabled) EnterTransition.None
            else if (initialState.destination.route in tabs && targetState.destination.route in tabs) {
                fadeIn(tween(180))
            } else {
                enterAnim
            }
        },
        exitTransition = {
            if (!motion.enabled) ExitTransition.None
            else if (initialState.destination.route in tabs && targetState.destination.route in tabs) {
                fadeOut(tween(140))
            } else {
                exitAnim
            }
        },
        popEnterTransition = { if (motion.enabled) popEnterAnim else EnterTransition.None },
        popExitTransition = { if (motion.enabled) popExitAnim else ExitTransition.None },
    ) {
        composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
        composable(Screen.Home.route) {
            val homeProviderId = HomeUiBus.currentProviderId.collectAsState().value
            HomeScreen(
                onOpenSettings = { nav.navigate("settings") },
                onSearch = { nav.navigate("search/" + Uri.encode(homeProviderId)) },
                onMediaClick = { id -> openDetails(nav, id) },
                onContinue = { item -> openDetails(nav, item.mediaId.ifBlank { item.id }) },
                onOpenContinueDetails = { item -> openDetails(nav, item.mediaId.ifBlank { item.id }) },
                onSeeAll = { pkg, category -> nav.navigate("seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}") },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
            )
        }
        composable("forYou") {
            ForYouScreen(onMediaClick = { openDetails(nav, it) }, onBack = { nav.popBackStack() })
        }
        composable("agenda/{tab}") { entry ->
            AgendaScreen(
                initialTab = entry.arguments?.getString("tab") ?: "programme",
                onBack = { nav.popBackStack() },
                onSearch = { query -> nav.navigate("searchQuery/ALL/${Uri.encode(query)}") },
            )
        }
        composable(Screen.Explore.route) {
            ExploreScreen(
                onMediaClick = { openDetails(nav, it) },
                onSeeAll = { pkg, category -> nav.navigate("seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}") },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
                onSearch = { query, source ->
                    nav.navigate(if (query.isBlank()) "search/${Uri.encode(source)}" else "searchQuery/${Uri.encode(source)}/${Uri.encode(query)}")
                },
            )
        }
        composable("exploreSource/{pkg}") { entry ->
            val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
            ExploreScreen(
                initialSource = pkg,
                onMediaClick = { openDetails(nav, it) },
                onSeeAll = { sourcePkg, category -> nav.navigate("seeAll/${Uri.encode(sourcePkg)}/${Uri.encode(category)}") },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
                onSearch = { query, source ->
                    nav.navigate(if (query.isBlank()) "search/${Uri.encode(source)}" else "searchQuery/${Uri.encode(source)}/${Uri.encode(query)}")
                },
            )
        }
        composable("seeAll/{pkg}/{category}") {
            SeeAllScreen(onMediaClick = { openDetails(nav, it) }, onBack = { nav.popBackStack() })
        }
        composable(Screen.Search.route) {
            SearchScreen(onMediaClick = { openDetails(nav, it) })
        }
        composable("search/{source}") { entry ->
            SearchScreen(
                onMediaClick = { openDetails(nav, it) },
                initialSource = entry.arguments?.getString("source") ?: "ALL",
            )
        }
        composable("searchQuery/{source}/{query}") { entry ->
            SearchScreen(
                onMediaClick = { openDetails(nav, it) },
                initialSource = entry.arguments?.getString("source") ?: "ALL",
                initialQuery = entry.arguments?.getString("query").orEmpty(),
            )
        }
        composable(Screen.Library.route) {
            LibraryScreen(
                onFindSource = { query -> nav.navigate("searchQuery/ALL/${Uri.encode(query)}") },
                onMediaClick = { openDetails(nav, it) },
                onOpenHistory = { nav.navigate("history") },
                onOpenStatistics = { nav.navigate(Screen.Statistics.route) },
                onPlayDownloaded = { mediaId -> openDetails(nav, mediaId) },
                onOpenForYou = { nav.navigate("forYou") },
                onOpenCalendar = { nav.navigate("agenda/programme") },
                onLocalFolderClick = { folderUri -> openDetails(nav, dev.endlesssea.app.local.LocalMediaIds.series(folderUri)) },
                onDownloadedFolderClick = { key -> nav.navigate("downloaded/" + Uri.encode(key)) },
            )
        }
        composable("downloaded/{key}") { entry ->
            DownloadedFolderScreen(
                folderKey = Uri.decode(entry.arguments?.getString("key").orEmpty()),
                onBack = { nav.popBackStack() },
            )
        }
        composable("localDetails/{folder}") { entry ->
            DetailsScreen(
                mediaId = dev.endlesssea.app.local.LocalMediaIds.series(entry.arguments?.getString("folder").orEmpty()),
                onBack = { nav.popBackStack() },
                onDownloadQueued = { nav.navigate(Screen.Downloads.route) },
                onOpenTrackers = { nav.navigate("trackers") },
                onSearchRelated = { title -> nav.navigate("searchQuery/ALL/${Uri.encode(title)}") },
                onOpenExtension = { pkg -> nav.navigate("exploreSource/${Uri.encode(pkg)}") },
            )
        }
        composable(Screen.Downloads.route) {
            DownloadsScreen(
                onOpenTorrents = { nav.navigate("torrents") },
                onOpenIptv = { nav.navigate("iptv") },
            )
        }
        composable("torrents") { TorrentScreen(onBack = { nav.popBackStack() }) }
        composable("iptv") { IptvScreen(onBack = { nav.popBackStack() }) }
        composable(Screen.Statistics.route) { StatisticsScreen(onBack = { nav.popBackStack() }) }
        composable("extensionTest/{pkg}") { ExtensionTestScreen(onBack = { nav.popBackStack() }, onOpen = { openDetails(nav, it) }) }
        composable(Screen.Extensions.route) {
            ExtensionsScreen(
                onExplore = { nav.navigate(Screen.Explore.route) },
                onOpenExtension = { pkg -> nav.navigate("exploreSource/${Uri.encode(pkg)}") },
                onTestExtension = { pkg -> nav.navigate("extensionTest/${Uri.encode(pkg)}") },
            )
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onOpenHistory = { nav.navigate("history") },
                onOpenStatistics = { nav.navigate(Screen.Statistics.route) },
                onOpenExtensions = { nav.navigate(Screen.Extensions.route) },
                onOpenTrackers = { nav.navigate("trackers") },
            )
        }
        composable("trackers") { TrackersScreen(onBack = { nav.popBackStack() }) }
        composable("resume/{id}") { entry ->
            val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
            DetailsScreen(
                mediaId = id,
                onBack = { nav.popBackStack() },
                onDownloadQueued = { nav.navigate(Screen.Downloads.route) },
                onOpenTrackers = { nav.navigate("trackers") },
                onSearchRelated = { title -> nav.navigate("searchQuery/ALL/${Uri.encode(title)}") },
                onOpenExtension = { pkg -> nav.navigate("exploreSource/${Uri.encode(pkg)}") },
                autoResume = true,
            )
        }
        composable("details/{id}") { entry ->
            val id = Uri.decode(entry.arguments?.getString("id").orEmpty())
            DetailsScreen(
                mediaId = id,
                onBack = { nav.popBackStack() },
                onDownloadQueued = { nav.navigate(Screen.Downloads.route) },
                onOpenTrackers = { nav.navigate("trackers") },
                onSearchRelated = { title -> nav.navigate("searchQuery/ALL/${Uri.encode(title)}") },
                onOpenExtension = { pkg -> nav.navigate("exploreSource/${Uri.encode(pkg)}") },
            )
        }
    }
}
