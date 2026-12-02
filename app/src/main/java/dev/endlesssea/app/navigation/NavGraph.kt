package dev.endlesssea.app.navigation

import dev.endlesssea.app.di.AppPrefs

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.details.DetailsScreen
import dev.endlesssea.app.ui.downloads.DownloadsScreen
import dev.endlesssea.app.ui.explore.ExploreScreen
import dev.endlesssea.app.ui.extensions.ExtensionsScreen
import dev.endlesssea.app.ui.home.HomeScreen
import dev.endlesssea.app.ui.library.LibraryScreen
import dev.endlesssea.app.ui.search.SearchScreen
import dev.endlesssea.app.ui.settings.SettingsScreen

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

/** Barre de navigation flottante « verre » — onglets filtrés par les préférences utilisateur. */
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
    plate: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Transparent,
    modifier: Modifier = Modifier,
) {
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val byRoute = allTabScreens.associateBy { it.route }
    val shown = order.mapNotNull { byRoute[it] }.filter { it.route in tabs }.ifEmpty { listOf(Screen.Home) }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(if (floating) 28.dp else 0.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (floating) Modifier.padding(horizontal = if (barWide) 4.dp else (marginDp.coerceAtLeast(16)).dp, vertical = 8.dp).padding(bottom = (barLift + 8).dp) else Modifier.background(plate))
            .graphicsLayer { scaleX = if (floating) barScale else 1f; scaleY = if (floating) barScale else 1f },
        horizontalArrangement = Arrangement.Center,
    ) {
        val barDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
        val glassBorder = if (translucent && floating) {
            Modifier.border(
                1.dp,
                (if (barDark) Color.White else MaterialTheme.colorScheme.outline).copy(alpha = if (barDark) 0.22f else 0.28f),
                shape,
            )
        } else Modifier
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                modifier = Modifier
                    .then(if (floating) Modifier.shadow(10.dp, shape) else Modifier)
                    .then(
                        when {
                            !floating -> Modifier.background(plate)
                            translucent -> Modifier.glass(cornerRadius = 28.dp)
                            else -> Modifier.clip(shape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                        }
                    )
                    .then(glassBorder)
                    .then(if (barWide || !floating) Modifier.fillMaxWidth() else Modifier)
                    .padding(horizontal = 6.dp, vertical = if (floating) 4.dp else 6.dp),
                horizontalArrangement = if (barWide) Arrangement.SpaceEvenly else Arrangement.Center,
            ) {
                shown.forEach { screen ->
                    val selected = currentRoute == screen.route
                    val showLabel = labelMode == "all" || (labelMode == "selected" && selected && style == "dynamic") ||
                        (labelMode == "selected" && selected)
                    val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val fgColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                            .background(pillBg)
                            .testTag("nav_tab_${screen.route}")
                            .clickable {
                                nav.navigate(screen.route) {
                                    popUpTo(Screen.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                            .padding(horizontal = if (selected) 14.dp else 12.dp, vertical = 13.dp)
                            .animateContentSize(animationSpec = androidx.compose.animation.core.tween(motion.duration(220))),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            screen.icon,
                            contentDescription = dev.endlesssea.app.i18n.t(screen.label),
                            tint = fgColor,
                            modifier = Modifier.size(22.dp),
                        )
                        if (showLabel && labelMode != "none") {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                dev.endlesssea.app.i18n.t(screen.label),
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge,
                                color = fgColor,
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun EsNavGraph(nav: NavHostController, startRoute: String = Screen.Home.route) {
    // L'id composite « ext:url » peut contenir des caractères spéciaux → encodage
    fun openDetails(nav: NavHostController, id: String) = nav.navigate("details/${Uri.encode(id)}")

    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val tabs = allTabScreens.map { it.route }.toSet()
    // §animations : transitions douces entre tous les écrans (fondu + léger glissé)
    val enterAnim = androidx.compose.animation.fadeIn(
        androidx.compose.animation.core.tween(220),
    ) + androidx.compose.animation.slideInHorizontally(
        androidx.compose.animation.core.tween(260),
    ) { it / 14 }
    val exitAnim = androidx.compose.animation.fadeOut(
        androidx.compose.animation.core.tween(180),
    ) + androidx.compose.animation.slideOutHorizontally(
        androidx.compose.animation.core.tween(220),
    ) { -it / 14 }
    val popEnterAnim = androidx.compose.animation.fadeIn(
        androidx.compose.animation.core.tween(220),
    ) + androidx.compose.animation.slideInHorizontally(
        androidx.compose.animation.core.tween(260),
    ) { -it / 14 }
    val popExitAnim = androidx.compose.animation.fadeOut(
        androidx.compose.animation.core.tween(180),
    ) + androidx.compose.animation.slideOutHorizontally(
        androidx.compose.animation.core.tween(220),
    ) { it / 14 }

    val safeStart = if (startRoute in tabs) startRoute else Screen.Home.route
    NavHost(
        navController = nav,
        startDestination = safeStart,
        enterTransition = {
            if (!motion.enabled) androidx.compose.animation.EnterTransition.None
            else if (initialState.destination.route in tabs && targetState.destination.route in tabs)
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180))
            else enterAnim
        },
        exitTransition = {
            if (!motion.enabled) androidx.compose.animation.ExitTransition.None
            else if (initialState.destination.route in tabs && targetState.destination.route in tabs)
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140))
            else exitAnim
        },
        popEnterTransition = { if (motion.enabled) popEnterAnim else androidx.compose.animation.EnterTransition.None },
        popExitTransition = { if (motion.enabled) popExitAnim else androidx.compose.animation.ExitTransition.None },
    ) {
        composable("history") {
            dev.endlesssea.app.ui.history.HistoryScreen(onBack = { nav.popBackStack() })
        }
        composable(Screen.Home.route) {
            val homeProviderId = dev.endlesssea.app.ui.home.HomeUiBus.currentProviderId
                .collectAsState().value
            HomeScreen(
                onOpenSettings = { nav.navigate("settings") },
                onSearch = {
                    nav.navigate("search/" + android.net.Uri.encode(homeProviderId))
                },
                onMediaClick = { id -> openDetails(nav, id) },
                onContinue = { item -> openDetails(nav, item.mediaId.ifBlank { item.id }) },
                onOpenContinueDetails = { item -> openDetails(nav, item.mediaId.ifBlank { item.id }) },
                onSeeAll = { pkg, category ->
                    nav.navigate("seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}")
                },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
            )
        }
        composable("forYou") {
            dev.endlesssea.app.ui.home.ForYouScreen(
                onMediaClick = { openDetails(nav, it) },
                onBack = { nav.popBackStack() },
            )
        }
        composable("agenda/{tab}") { entry ->
            dev.endlesssea.app.ui.explore.AgendaScreen(
                initialTab = entry.arguments?.getString("tab") ?: "programme",
                onBack = { nav.popBackStack() },
                onSearch = { query -> nav.navigate("searchQuery/ALL/${Uri.encode(query)}") },
            )
        }
        composable(Screen.Explore.route) {
            ExploreScreen(
                onMediaClick = { openDetails(nav, it) },
                onSeeAll = { pkg, category ->
                    nav.navigate("seeAll/${Uri.encode(pkg)}/${Uri.encode(category)}")
                },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
                onSearch = { query, source -> nav.navigate(if (query.isBlank()) "search/${Uri.encode(source)}" else "searchQuery/${Uri.encode(source)}/${Uri.encode(query)}") },
            )
        }
        composable("exploreSource/{pkg}") { entry ->
            val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
            ExploreScreen(
                initialSource = pkg,
                onMediaClick = { openDetails(nav, it) },
                onSeeAll = { sourcePkg, category ->
                    nav.navigate("seeAll/${Uri.encode(sourcePkg)}/${Uri.encode(category)}")
                },
                onOpenAgenda = { tab -> nav.navigate("agenda/$tab") },
                onSearch = { query, source -> nav.navigate(if (query.isBlank()) "search/${Uri.encode(source)}" else "searchQuery/${Uri.encode(source)}/${Uri.encode(query)}") },
            )
        }
        composable("seeAll/{pkg}/{category}") { entry ->
            val pkg = Uri.decode(entry.arguments?.getString("pkg").orEmpty())
            dev.endlesssea.app.ui.explore.SeeAllScreen(
                onMediaClick = { openDetails(nav, it) },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Screen.Search.route) {
            SearchScreen(onMediaClick = { openDetails(nav, it) })
        }
        // §recherche-source : « rechercher dans <extension> » depuis la barre du haut
        composable("search/{source}") { entry ->
            SearchScreen(
                onMediaClick = { openDetails(nav, it) },
                initialSource = entry.arguments?.getString("source") ?: "ALL",
            )
        }
        composable("searchQuery/{source}/{query}") { entry ->
            SearchScreen(onMediaClick = { openDetails(nav,it) },
                initialSource = entry.arguments?.getString("source") ?: "ALL",
                initialQuery = entry.arguments?.getString("query").orEmpty())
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
                // §fiche-locale : un dossier local s'ouvre comme une fiche de source
                onLocalFolderClick = { folderUri ->
                    openDetails(nav, dev.endlesssea.app.local.LocalMediaIds.series(folderUri))
                },
                // §telecharges-bibliotheque : la fiche d'une « série » téléchargée
                onDownloadedFolderClick = { key ->
                    nav.navigate("downloaded/" + Uri.encode(key))
                },
            )
        }
        // §telecharges-bibliotheque (conversation 7) : épisodes sur l'appareil
        composable("downloaded/{key}") { entry ->
            dev.endlesssea.app.ui.downloads.DownloadedFolderScreen(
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
        composable("torrents") { dev.endlesssea.app.torrent.TorrentScreen(onBack = { nav.popBackStack() }) }
        composable("iptv") { dev.endlesssea.app.iptv.IptvScreen(onBack = { nav.popBackStack() }) }
        composable(Screen.Statistics.route) {
            dev.endlesssea.app.ui.statistics.StatisticsScreen(onBack = { nav.popBackStack() })
        }
        composable("extensionTest/{pkg}") {
            dev.endlesssea.app.ui.extensions.ExtensionTestScreen(
                onBack = { nav.popBackStack() },
                onOpen = { id -> openDetails(nav, id) },
            )
        }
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
                // §suivi (conversation 11) : comptes AniList / MAL / Shikimori / TMDB
                onOpenTrackers = { nav.navigate("trackers") },
            )
        }
        composable("trackers") {
            dev.endlesssea.app.ui.tracking.TrackersScreen(onBack = { nav.popBackStack() })
        }

        // L'action « Reprendre » utilise la même fiche mais lance directement
        // le dernier épisode connu, sans demander une seconde confirmation.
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
