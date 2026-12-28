package dev.endlesssea.app.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §tranche2 (ES-042/043) : nouvelles variantes de barre et validation des routes. */
class NavVariantsTest {

    @Test
    fun `all nine styles normalize and map to placement`() {
        assertThat(NAV_BAR_STYLES).hasSize(9)
        for (style in NAV_BAR_STYLES) {
            assertThat(normalizeNavBarStyle(style)).isEqualTo(style)
            assertThat(navBarRenderParams(style, "selected").style).isEqualTo(style)
        }
        assertThat(navBarRenderParams("top_bar", "selected").placement)
            .isEqualTo(NavPlacement.TOP)
        assertThat(navBarRenderParams("drawer", "selected").placement)
            .isEqualTo(NavPlacement.DRAWER)
        assertThat(navBarRenderParams("rail", "selected").placement)
            .isEqualTo(NavPlacement.RAIL)
        for (style in listOf("classic", "dynamic", "reference", "docked_m3", "orb_pill", "liquid_glass")) {
            assertThat(navBarRenderParams(style, "selected").placement)
                .isEqualTo(NavPlacement.BOTTOM)
        }
        assertThat(normalizeNavBarStyle("licorne")).isEqualTo(DEFAULT_NAV_BAR_STYLE)
    }

    @Test
    fun `new variants honour label mode and docked is forced`() {
        for (style in NAV_BAR_STYLES) {
            val none = navBarRenderParams(style, "none")
            assertThat(none.showLabel(selected = true)).isFalse()
            assertThat(none.showLabel(selected = false)).isFalse()
            assertThat(navBarRenderParams(style, "selected").showLabel(selected = true)).isTrue()
        }
        assertThat(navBarRenderParams("docked_m3", "all", floating = true).forceDocked).isTrue()
        assertThat(navBarRenderParams("docked_m3", "all").showLabel(selected = false)).isTrue()
        assertThat(navBarRenderParams("drawer", "selected").showLabel(selected = false)).isTrue()
        assertThat(navBarRenderParams("liquid_glass", "selected", floating = false).widthFraction)
            .isEqualTo(1f)
        // Recherche en orbe séparé seulement pour les styles historiques.
        assertThat(navBarRenderParams("reference", "selected").searchOrb).isTrue()
        assertThat(navBarRenderParams("docked_m3", "selected").searchOrb).isFalse()
        assertThat(navBarRenderParams("top_bar", "selected").searchOrb).isFalse()
    }

    @Test
    fun `effective style config wins only for new variants`() {
        assertThat(effectiveNavBarStyle("reference", "classic")).isEqualTo("classic")
        assertThat(effectiveNavBarStyle(null, "dynamic")).isEqualTo("dynamic")
        for (style in listOf("docked_m3", "orb_pill", "liquid_glass", "top_bar", "drawer", "rail")) {
            assertThat(effectiveNavBarStyle(style, "reference")).isEqualTo(style)
        }
        assertThat(effectiveNavBarStyle("inconnu", "classic")).isEqualTo("classic")
    }

    @Test
    fun `bottom navigation always reserves content clearance`() {
        assertThat(
            navContentBottomInsetDp(true, NavPlacement.BOTTOM, false, true, "reference", 0),
        ).isEqualTo(88)
        assertThat(
            navContentBottomInsetDp(true, NavPlacement.BOTTOM, false, true, "reference", 20),
        ).isEqualTo(108)
        assertThat(
            navContentBottomInsetDp(true, NavPlacement.BOTTOM, false, false, "reference", 20),
        ).isEqualTo(56)
        assertThat(
            navContentBottomInsetDp(true, NavPlacement.BOTTOM, false, true, "docked_m3", 20),
        ).isEqualTo(56)
        assertThat(
            navContentBottomInsetDp(true, NavPlacement.TOP, false, true, "reference", 20),
        ).isEqualTo(0)
        assertThat(
            navContentBottomInsetDp(false, NavPlacement.BOTTOM, false, true, "reference", 20),
        ).isEqualTo(0)
    }

    @Test
    fun `tab validation ignores unknown dedups and falls back home`() {
        val known = listOf("home", "explore", "library", "search")
        assertThat(
            validatedNavTabs(
                order = listOf("explore", "licorne", "explore", "home"),
                tabs = setOf("home", "explore", "search"),
                knownRoutes = known,
            ),
        ).containsExactly("explore", "home", "search").inOrder()
        assertThat(validatedNavTabs(listOf("licorne"), emptySet(), known))
            .containsExactly("home")
        // §restes-t2 : l'onglet de secours (accueil) est toujours affiché.
        assertThat(validatedNavTabs(emptyList(), setOf("library"), known))
            .containsExactly("home", "library").inOrder()
    }
}
