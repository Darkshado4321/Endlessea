package dev.endlesssea.app.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §restes-t2 : plafond d'onglets, secours, re-tap ES-216, suggestion ES-217. */
class NavRestesT2Test {

    private val known = listOf(
        "home", "explore", "library", "favorites", "forYou",
        "agenda", "statistics", "downloads", "settings", "search",
    )

    @Test
    fun `rescue tab always shown at its configured place`() {
        assertThat(validatedNavTabs(emptyList(), setOf("library"), known))
            .containsExactly("home", "library").inOrder()
        assertThat(
            validatedNavTabs(
                order = listOf("explore", "home", "library"),
                tabs = setOf("explore", "library"),
                knownRoutes = known,
            ),
        ).containsExactly("explore", "home", "library").inOrder()
        assertThat(validatedNavTabs(listOf("licorne"), emptySet(), known))
            .containsExactly("home")
    }

    @Test
    fun `tab cap keeps first in order and never drops rescue`() {
        val all = known.toSet()
        val shown = validatedNavTabs(known, all, known)
        assertThat(shown).hasSize(MAX_NAV_TABS)
        assertThat(shown).containsExactlyElementsIn(known.take(MAX_NAV_TABS))
            .inOrder()
        // Secours en fin d'ordre : il remplace le dernier du plafond.
        val rescueLast = known.drop(1) + "home"
        val shown2 = validatedNavTabs(rescueLast, all, known)
        assertThat(shown2).hasSize(MAX_NAV_TABS)
        assertThat(shown2).contains("home")
        assertThat(shown2.last()).isEqualTo("home")
    }

    @Test
    fun `retap action only for active tab default root`() {
        val params = mapOf("retap_home" to "search", "retap_library" to "bogus")
        assertThat(NavTabActions.resolveRetap(params, "home", "home"))
            .isEqualTo("search")
        assertThat(NavTabActions.resolveRetap(params, "home", "library"))
            .isNull()
        assertThat(NavTabActions.resolveRetap(params, "library", "library"))
            .isEqualTo(NavTabActions.ROOT)
        assertThat(NavTabActions.resolveRetap(emptyMap(), "explore", "explore"))
            .isEqualTo(NavTabActions.ROOT)
        assertThat(NavTabActions.isTabAction("downloads")).isTrue()
        assertThat(NavTabActions.isTabAction("settings")).isFalse()
    }

    @Test
    fun `adaptive suggestion is explicit and prioritized`() {
        val overCap = NavAdaptiveSuggestion.suggest(known, "home")
        assertThat(overCap?.kind)
            .isEqualTo(NavAdaptiveSuggestion.Kind.TRIM_TO_CAP)
        val startHidden = NavAdaptiveSuggestion.suggest(
            listOf("home", "explore", "search"), "library",
        )
        assertThat(startHidden?.kind)
            .isEqualTo(NavAdaptiveSuggestion.Kind.ADD_START_TAB)
        assertThat(startHidden?.route).isEqualTo("library")
        val noSearch = NavAdaptiveSuggestion.suggest(
            listOf("home", "explore", "library"), "home",
        )
        assertThat(noSearch?.kind)
            .isEqualTo(NavAdaptiveSuggestion.Kind.ADD_SEARCH)
        assertThat(
            NavAdaptiveSuggestion.suggest(
                listOf("home", "explore", "library", "search"), "home",
            ),
        ).isNull()
    }
}
