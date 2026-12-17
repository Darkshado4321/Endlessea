package dev.endlesssea.app.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §onglet-rend-le-mauvais-ecran — Ouvrir Paramètres depuis l'accueil, passer à
 * Bibliothèque puis revenir à Accueil réaffichait Paramètres : la pile de l'onglet
 * mémorisait un écran utilitaire global. Ces tests figent la distinction entre
 * contenu d'onglet (restauré) et écran utilitaire (abandonné).
 */
class BranchRestoreTest {

    @Test
    fun `les ecrans utilitaires sont transitoires`() {
        listOf(
            "home/settings", "home/extensions", "library/trackers", "home/history",
            "home/statistics", "home/forYou", "home/diagnostics", "home/agenda/programme",
        ).forEach {
            assertThat(NavigationBranches.isTransientDestination(it)).isTrue()
        }
    }

    @Test
    fun `le vrai contenu d'un onglet reste restaurable`() {
        listOf(
            "home/details/abc", "library/localDetails/xyz", "explore/exploreSource/pkg",
            "home/root", "library/root",
        ).forEach {
            assertThat(NavigationBranches.isTransientDestination(it)).isFalse()
        }
    }

    @Test
    fun `une route inconnue ou vide n'est pas transitoire`() {
        assertThat(NavigationBranches.isTransientDestination(null)).isFalse()
        assertThat(NavigationBranches.isTransientDestination("")).isFalse()
        assertThat(NavigationBranches.isTransientDestination("branch/home")).isFalse()
    }

    @Test
    fun `settings reste rattache a l'onglet qui l'a ouvert`() {
        assertThat(NavigationBranches.tabForDestination("home/settings")).isEqualTo("home")
    }
}
