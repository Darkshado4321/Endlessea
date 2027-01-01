package dev.endlesssea.app.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** ES-042 : `classic` ≠ `dynamic`, défaut aligné, réglages honorés. */
class NavBarStyleParamsTest {

    @Test
    fun `classic and dynamic render differently`() {
        val classic = navBarRenderParams("classic", labelMode = "all")
        val dynamic = navBarRenderParams("dynamic", labelMode = "all")
        // Libellés : classic les montre tous, dynamic seul l'actif.
        assertThat(classic.showLabel(selected = false)).isTrue()
        assertThat(dynamic.showLabel(selected = false)).isFalse()
        assertThat(classic.showLabel(selected = true)).isTrue()
        assertThat(dynamic.showLabel(selected = true)).isTrue()
        // Étirement : classic emplacements égaux sans animation,
        // dynamic actif élargi et animé.
        assertThat(classic.selectedMinWidthDp).isEqualTo(classic.unselectedMinWidthDp)
        assertThat(classic.animateSelectedWidth).isFalse()
        assertThat(dynamic.selectedMinWidthDp).isGreaterThan(dynamic.unselectedMinWidthDp)
        assertThat(dynamic.animateSelectedWidth).isTrue()
        assertThat(classic).isNotEqualTo(dynamic)
    }

    @Test
    fun `label mode none hides every label in every style`() {
        for (style in listOf("classic", "dynamic", "reference")) {
            val params = navBarRenderParams(style, labelMode = "none")
            assertThat(params.showLabel(selected = true)).isFalse()
            assertThat(params.showLabel(selected = false)).isFalse()
        }
    }

    @Test
    fun `unknown style falls back to the persisted default`() {
        assertThat(DEFAULT_NAV_BAR_STYLE).isEqualTo("reference")
        assertThat(normalizeNavBarStyle(null)).isEqualTo("reference")
        assertThat(normalizeNavBarStyle("")).isEqualTo("reference")
        assertThat(normalizeNavBarStyle("licorne")).isEqualTo("reference")
        assertThat(normalizeNavBarStyle(" classic ")).isEqualTo("classic")
        assertThat(navBarRenderParams("licorne", "selected").style).isEqualTo("reference")
    }

    @Test
    fun `reference width honours wide and floating settings`() {
        assertThat(
            navBarRenderParams("reference", "selected", barWide = false, floating = true)
                .widthFraction,
        ).isEqualTo(0.85f)
        assertThat(
            navBarRenderParams("reference", "selected", barWide = true, floating = true)
                .widthFraction,
        ).isGreaterThan(0.85f)
        assertThat(
            navBarRenderParams("reference", "selected", barWide = false, floating = false)
                .widthFraction,
        ).isEqualTo(1f)
    }
}
