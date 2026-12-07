package dev.endlesssea.app.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

/**
 * Pure per-tab navigation branch routing model.
 *
 * Each bottom-bar tab owns an isolated nested navigation graph (`branch/<tab>`)
 * with its own start destination (`<tab>/root`) and branch-scoped child routes
 * (`<tab>/details/{id}`, `<tab>/exploreSource/{pkg}`, ...). Switching tabs saves
 * and restores each branch's own back stack independently without cross-tab collisions.
 */
object NavigationBranches {

    val KNOWN_TABS: Set<String> = allTabScreens.map { it.route }.toSet()

    fun branchRoute(tabRoute: String): String {
        val safe = if (tabRoute in KNOWN_TABS) tabRoute else Screen.Home.route
        return "branch/$safe"
    }

    fun rootRoute(tabRoute: String): String {
        val safe = if (tabRoute in KNOWN_TABS) tabRoute else Screen.Home.route
        return "$safe/root"
    }

    fun scopedRoute(branch: String, childRoute: String): String {
        val safe = if (branch in KNOWN_TABS) branch else Screen.Home.route
        return "$safe/${childRoute.removePrefix("/")}"
    }

    /**
     * Resolves which tab branch owns [destinationRoute], supporting nested branch routes,
     * scoped child routes (`explore/details/...`), and legacy flat route names.
     */
    fun tabForDestination(destinationRoute: String?): String? {
        if (destinationRoute.isNullOrBlank()) return null
        if (destinationRoute.startsWith("branch/")) {
            val candidate = destinationRoute.removePrefix("branch/").substringBefore('/')
            if (candidate in KNOWN_TABS) return candidate
        }
        val prefix = destinationRoute.substringBefore('/')
        if (prefix in KNOWN_TABS) return prefix
        return when {
            destinationRoute.startsWith("libraryLocal") -> Screen.Library.route
            destinationRoute.startsWith("downloaded/") -> Screen.Library.route
            destinationRoute.startsWith("localDetails/") -> Screen.Library.route
            destinationRoute.startsWith("exploreSource/") -> Screen.Explore.route
            destinationRoute.startsWith("seeAll/") -> Screen.Explore.route
            destinationRoute.startsWith("extensionTest/") -> Screen.Explore.route
            destinationRoute.startsWith("torrents") -> Screen.Downloads.route
            destinationRoute.startsWith("iptv") -> Screen.Downloads.route
            else -> null
        }
    }

    fun isRootDestination(destinationRoute: String?): Boolean {
        if (destinationRoute.isNullOrBlank()) return false
        val tab = tabForDestination(destinationRoute) ?: return false
        return destinationRoute == rootRoute(tab) || destinationRoute == tab
    }

    fun isImmersiveDestination(destinationRoute: String?): Boolean {
        if (destinationRoute.isNullOrBlank()) return false
        return destinationRoute.startsWith("details/") ||
            destinationRoute.startsWith("localDetails/") ||
            destinationRoute.contains("/details/") ||
            destinationRoute.contains("/localDetails/")
    }

    /**
     * Switches cleanly to [targetTabRoute]'s isolated branch, preserving and restoring
     * its own back stack. Tapping the already-active tab while deeper in its branch
     * pops back to that branch's root destination.
     */
    fun navigateToBranch(
        nav: NavHostController,
        targetTabRoute: String,
        currentRoute: String? = nav.currentDestination?.route,
    ) {
        val safeTab = if (targetTabRoute in KNOWN_TABS) targetTabRoute else Screen.Home.route
        val activeTab = tabForDestination(currentRoute)
        val branchRoot = rootRoute(safeTab)
        if (activeTab == safeTab) {
            if (currentRoute != branchRoot) {
                nav.popBackStack(branchRoot, inclusive = false)
            }
            return
        }
        val targetBranch = branchRoute(safeTab)
        val startDestId = nav.graph.findStartDestination().id
        nav.navigate(targetBranch) {
            popUpTo(startDestId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
}
