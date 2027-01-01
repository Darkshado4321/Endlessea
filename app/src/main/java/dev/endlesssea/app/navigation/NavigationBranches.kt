package dev.endlesssea.app.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

/**
 * Pure per-tab navigation branch routing model.
 *
 * Each bottom-bar tab owns an isolated nested navigation graph (`branch/<tab>`)
 * with its own start destination (`<tab>/root`) and branch-scoped child routes
 * (`<tab>/details/{id}`, `<tab>/exploreSource/{pkg}`,...). Switching tabs saves
 * and restores each branch's own back stack independently without cross-tab collisions.
 */
object NavigationBranches {

    val KNOWN_TABS: Set<String> = allTabScreens.map { it.route }.toSet()

    fun branchRoute(tabRoute: String): String {
        val safe = if (tabRoute in KNOWN_TABS) tabRoute else Screen.Home.route
        return "branch/$safe"
    }

    /**
     * §es-044 : hôte de deep link `endlesssea://<hôte>` -> onglet, ou null
     * si inconnu/malformé (sans effet). Aucun paramètre n'est lu : un lien
     * externe ne peut ouvrir qu'un écran, jamais un contenu ni une action.
     */
    fun tabForDeepLinkHost(host: String?): String? = when (host?.lowercase()) {
        "home" -> Screen.Home.route
        "search" -> Screen.Search.route
        "library" -> Screen.Library.route
        "downloads" -> Screen.Downloads.route
        "agenda" -> Screen.Agenda.route
        else -> null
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

    /**
     * §onglet-rend-le-mauvais-ecran — Écrans utilitaires GLOBAUX ouverts depuis le
     * menu, et non contenus propres à un onglet.
     *
     * Ils sont pourtant routés dans la branche active (`accueil/settings`), donc la
     * sauvegarde de pile par onglet les mémorisait : ouvrir Paramètres depuis
     * l'accueil, passer à Bibliothèque puis revenir à Accueil réaffichait
     * Paramètres au lieu de l'accueil. On considère ces destinations comme
     * transitoires : quitter l'onglet les abandonne, tandis que le contenu réel
     * (fiche, source, dossier…) reste bien restauré.
     */
    private val TRANSIENT_LEAVES = setOf(
        "settings", "extensions", "trackers", "history",
        "statistics", "forYou", "diagnostics", "agenda",
    )

    /** Vrai si [destinationRoute] est un écran utilitaire global, pas un contenu d'onglet. */
    fun isTransientDestination(destinationRoute: String?): Boolean {
        if (destinationRoute.isNullOrBlank()) return false
        val tab = tabForDestination(destinationRoute) ?: return false
        val rest = destinationRoute.removePrefix("$tab/")
        if (rest == destinationRoute) return false
        return rest.substringBefore('/') in TRANSIENT_LEAVES
    }

    /**
     * §reglages-plein-ecran : les ecrans de reglages se consultent en plein
     * ecran, sans barre de navigation. La barre y etait inutile — on ne
     * change pas d'onglet au milieu d'un reglage — et elle masquait le bas de
     * la liste. On la retire, comme le fait la reference principale : les
     * reglages sont une destination poussee par-dessus, pas un onglet.
     */
    private val BARLESS_LEAVES = setOf("settings", "diagnostics")

    /** Vrai si [destinationRoute] doit s'afficher sans barre de navigation. */
    fun isBarlessDestination(destinationRoute: String?): Boolean {
        if (destinationRoute.isNullOrBlank()) return false
        val direct = destinationRoute.substringBefore('/')
        if (direct in BARLESS_LEAVES) return true
        val tab = tabForDestination(destinationRoute) ?: return false
        val rest = destinationRoute.removePrefix("$tab/")
        if (rest == destinationRoute) return false
        return rest.substringBefore('/') in BARLESS_LEAVES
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
        // On quitte un onglet dont le sommet est un écran utilitaire global : on le
        // retire AVANT la sauvegarde de pile, sinon l'onglet le réaffichera au retour.
        if (activeTab != null && isTransientDestination(currentRoute)) {
            nav.popBackStack(rootRoute(activeTab), inclusive = false)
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
