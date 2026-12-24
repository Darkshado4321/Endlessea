package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §14-I : socle beauté écrans, logique pure. */
class EsBeautyLogicTest {

    @Test
    fun `header mode parses french and english aliases`() {
        assertThat(EsBeautyLogic.parseHeaderMode("fixe", EsHeaderMode.COLLAPSING))
            .isEqualTo(EsHeaderMode.FIXED_COMPACT)
        assertThat(EsBeautyLogic.parseHeaderMode("rétractable", EsHeaderMode.FIXED_COMPACT))
            .isEqualTo(EsHeaderMode.COLLAPSING)
        assertThat(EsBeautyLogic.parseHeaderMode("flottant_verre", EsHeaderMode.FIXED_COMPACT))
            .isEqualTo(EsHeaderMode.FLOATING_GLASS)
        assertThat(EsBeautyLogic.parseHeaderMode("licorne", EsHeaderMode.COLLAPSING))
            .isEqualTo(EsHeaderMode.COLLAPSING)
        assertThat(EsBeautyLogic.parseHeaderMode(null, EsHeaderMode.FIXED_COMPACT))
            .isEqualTo(EsHeaderMode.FIXED_COMPACT)
    }

    @Test
    fun `header mode reads document params per family`() {
        assertThat(
            EsBeautyLogic.headerMode(
                mapOf("header_mode" to "flottant"), EsHeaderMode.COLLAPSING,
            ),
        ).isEqualTo(EsHeaderMode.FLOATING_GLASS)
        assertThat(
            EsBeautyLogic.headerMode(emptyMap(), EsHeaderMode.COLLAPSING),
        ).isEqualTo(EsHeaderMode.COLLAPSING)
    }

    @Test
    fun `beauty variant explicit param wins, existing choice translated`() {
        assertThat(
            EsBeautyLogic.beautyVariant("search", "grid", mapOf("beauty" to "vitrine")),
        ).isEqualTo("vitrine")
        assertThat(EsBeautyLogic.beautyVariant("search", "grid", emptyMap()))
            .isEqualTo("grille")
        assertThat(EsBeautyLogic.beautyVariant("search", "grouped", emptyMap()))
            .isEqualTo("calme")
        assertThat(EsBeautyLogic.beautyVariant("explore", "grid", emptyMap()))
            .isEqualTo("contenu")
        assertThat(EsBeautyLogic.beautyVariant("explore", "dense_grid", emptyMap()))
            .isEqualTo("dense")
        assertThat(EsBeautyLogic.beautyVariant("library", "shelf", emptyMap()))
            .isEqualTo("etagere")
        assertThat(EsBeautyLogic.beautyVariant("library", "tabs", emptyMap()))
            .isEqualTo("etagere")
        assertThat(EsBeautyLogic.beautyVariant("history", "bootiful", emptyMap()))
            .isEqualTo("reprendre")
        assertThat(EsBeautyLogic.beautyVariant("extensions", null, emptyMap()))
            .isEqualTo("magasin")
        assertThat(
            EsBeautyLogic.beautyVariant("library", "shelf", mapOf("beauty" to "statuts")),
        ).isEqualTo("statuts")
    }

    @Test
    fun `density factor combines variant and density, bounded`() {
        assertThat(EsBeautyLogic.densityFactor("calme", null)).isEqualTo(1f)
        assertThat(EsBeautyLogic.densityFactor("dense", null)).isLessThan(1f)
        assertThat(EsBeautyLogic.densityFactor("vitrine", null)).isGreaterThan(1f)
        assertThat(EsBeautyLogic.densityFactor("dense", "compact"))
            .isAtLeast(0.62f)
        assertThat(EsBeautyLogic.densityFactor("vitrine", "spacious"))
            .isAtMost(1.45f)
        assertThat(EsBeautyLogic.gridGapDp("dense", null)).isEqualTo(6)
        assertThat(EsBeautyLogic.gridGapDp("calme", null)).isEqualTo(8)
        assertThat(EsBeautyLogic.gridGapDp("vitrine", null)).isEqualTo(12)
    }

    @Test
    fun `collapsing only in collapsing mode after scroll`() {
        assertThat(
            EsBeautyLogic.headerCollapsed(EsHeaderMode.COLLAPSING, 0, 0),
        ).isFalse()
        assertThat(
            EsBeautyLogic.headerCollapsed(EsHeaderMode.COLLAPSING, 0, 100),
        ).isTrue()
        assertThat(
            EsBeautyLogic.headerCollapsed(EsHeaderMode.COLLAPSING, 2, 0),
        ).isTrue()
        assertThat(
            EsBeautyLogic.headerCollapsed(EsHeaderMode.FIXED_COMPACT, 5, 500),
        ).isFalse()
        assertThat(
            EsBeautyLogic.headerHeightDp(EsHeaderMode.COLLAPSING, false, "calme"),
        ).isGreaterThan(
            EsBeautyLogic.headerHeightDp(EsHeaderMode.COLLAPSING, true, "calme"),
        )
    }

    @Test
    fun `recents at focus by default, param overrides`() {
        assertThat(
            EsBeautyLogic.showRecents(emptyMap(), true, true, true),
        ).isTrue()
        assertThat(
            EsBeautyLogic.showRecents(emptyMap(), false, true, true),
        ).isFalse()
        assertThat(
            EsBeautyLogic.showRecents(mapOf("recents" to "always"), false, true, true),
        ).isTrue()
        assertThat(
            EsBeautyLogic.showRecents(mapOf("recents" to "never"), true, true, true),
        ).isFalse()
        assertThat(
            EsBeautyLogic.showRecents(emptyMap(), true, false, true),
        ).isFalse()
        assertThat(
            EsBeautyLogic.showRecents(emptyMap(), true, true, false),
        ).isFalse()
    }

    @Test
    fun `filter count and local filter label`() {
        assertThat(EsBeautyLogic.activeFilterCount(2, 0, 1)).isEqualTo(3)
        assertThat(EsBeautyLogic.activeFilterCount(true, false, true)).isEqualTo(2)
        assertThat(EsBeautyLogic.localFilterLabel("votre collection"))
            .isEqualTo("Filtrer · votre collection")
        assertThat(EsBeautyLogic.localFilterLabel("")).isEqualTo("Filtrer")
    }

    @Test
    fun `library tabs clarified, no misleading default count`() {
        assertThat(EsBeautyLogic.libraryTabLabel(0)).isEqualTo("Collection")
        assertThat(EsBeautyLogic.libraryTabLabel(1)).isEqualTo("Favoris")
        assertThat(EsBeautyLogic.libraryTabLabel(2)).isEqualTo("Hors ligne")
        assertThat(EsBeautyLogic.libraryTabLabel(3)).isEqualTo("Suivi")
        assertThat(EsBeautyLogic.libraryTabSubtitle(0, 12)).contains("12")
        assertThat(EsBeautyLogic.libraryTabSubtitle(2, 3)).contains("sans réseau")
    }

    @Test
    fun `status groups and years by decade`() {
        assertThat(EsBeautyLogic.statusGroup(0.95f, 0)).isEqualTo("Terminés")
        assertThat(EsBeautyLogic.statusGroup(0.4f, 0)).isEqualTo("En cours")
        assertThat(EsBeautyLogic.statusGroup(null, 3)).isEqualTo("En cours")
        assertThat(EsBeautyLogic.statusGroup(null, null)).isEqualTo("À voir")
        val decades = EsBeautyLogic.yearsByDecade(listOf(2024, 2021, 1999, 1990, 1950))
        assertThat(decades.map { it.first }).containsExactly(2020, 1990, 1950).inOrder()
        assertThat(decades[0].second).containsExactly(2024, 2021).inOrder()
    }

    @Test
    fun `source health only when tested, bool params`() {
        assertThat(EsBeautyLogic.showSourceHealth(false, emptyMap())).isFalse()
        assertThat(EsBeautyLogic.showSourceHealth(true, emptyMap())).isTrue()
        assertThat(
            EsBeautyLogic.showSourceHealth(true, mapOf("show_health" to "off")),
        ).isFalse()
        assertThat(EsBeautyLogic.boolParam(emptyMap(), "show_bilan", false)).isFalse()
        assertThat(
            EsBeautyLogic.boolParam(mapOf("show_bilan" to "on"), "show_bilan", false),
        ).isTrue()
    }

    @Test
    fun `tokens are the single scale`() {
        assertThat(EsSpace.screenMarginDp(400)).isEqualTo(16)
        assertThat(EsSpace.screenMarginDp(800)).isEqualTo(20)
        assertThat(EsSpace.BOTTOM_NAV_CLEARANCE).isEqualTo(112)
        assertThat(EsRadius.CARD).isEqualTo(20)
        assertThat(EsRadius.SHEET).isEqualTo(28)
    }
}
