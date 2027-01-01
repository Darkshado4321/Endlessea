package dev.endlesssea.app.ui.styles

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Tranche 2 (P2) : ids canoniques imposes, coherence du registre. */
class StyleRegistryP2Test {

    @Test
    fun `variantes P2 canoniques par famille`() {
        assertThat(StyleFamilies.CAROUSEL.ids).containsAtLeast(
            "cinematic", "landscape", "top10", "minimal", "none",
        )
        assertThat(StyleFamilies.BACKGROUND.ids).containsAtLeast(
            "mesh", "cover_halo", "profile_gradient", "amoled", "aurora",
        )
        assertThat(StyleFamilies.NAVBAR.ids).containsAtLeast(
            "docked_m3", "orb_pill", "liquid_glass", "top_bar", "drawer", "rail",
        )
        assertThat(StyleFamilies.CARDS.ids).containsAtLeast(
            "landscape_rich", "dense_library", "m3_expressive", "glass", "poster_meta",
        )
        assertThat(StyleFamilies.DETAILS.ids).containsAtLeast(
            "bleed", "framed_halo", "classic", "no_background",
        )
        assertThat(StyleFamilies.LIBRARY.ids).containsAtLeast(
            "dense_grid", "list", "folders",
        )
        assertThat(StyleFamilies.SURFACE.ids).containsAtLeast(
            "glass", "m3_expressive", "amoled", "compact",
        )
    }

    @Test
    fun `nouvelles familles et defauts egaux aux rendus actuels`() {
        assertThat(StyleFamilies.HOME.familyId).isEqualTo("home")
        assertThat(StyleFamilies.HOME.defaultId).isEqualTo("standard")
        assertThat(StyleFamilies.HOME.ids).containsExactly(
            "standard", "cinematic", "compact", "board", "minimal",
            "personal", "calm", "library_first", "editorial_home",
            "tv_home", "dense_wall", "discovery", "agenda",
        ).inOrder()
        assertThat(StyleFamilies.EXPLORE.defaultId).isEqualTo("grid")
        assertThat(StyleFamilies.EXPLORE.ids).containsExactly(
            "grid", "list", "rows_by_source", "dense_grid",
        ).inOrder()
        assertThat(StyleFamilies.SEARCH.defaultId).isEqualTo("grouped")
        assertThat(StyleFamilies.SEARCH.ids).containsExactly(
            "grouped", "grid", "list", "rows_by_source",
        ).inOrder()
        assertThat(StyleFamilies.DOWNLOADS.defaultId).isEqualTo("cards")
        assertThat(StyleFamilies.DOWNLOADS.ids).containsExactly(
            "cards", "dense_list", "grouped_title", "grouped_season",
            "grouped_profile", "poster_grid", "queue_offline",
        ).inOrder()
        for (family in listOf(
            StyleFamilies.HOME, StyleFamilies.EXPLORE,
            StyleFamilies.SEARCH, StyleFamilies.DOWNLOADS,
        )) {
            assertThat(StyleFamilies.byId(family.familyId)).isSameInstanceAs(family)
            assertThat(StyleFamilies.all).contains(family)
        }
    }

    @Test
    fun `coherence chaque famille ids uniques defaut present libelles`() {
        assertThat(StyleFamilies.all.map { it.familyId }).containsNoDuplicates()
        assertThat(StyleFamilies.all).hasSize(15)
        for (family in StyleFamilies.all) {
            assertThat(family.ids).containsNoDuplicates()
            assertThat(family.ids).contains(family.defaultId)
            for (style in family.styles) {
                assertThat(style.label).isNotEmpty()
                assertThat(style.description).isNotEmpty()
                assertThat(family.normalize(style.id)).isEqualTo(style.id)
                assertThat(family.isKnown(style.id)).isTrue()
            }
            assertThat(family.normalize("variante-inconnue")).isEqualTo(family.defaultId)
            assertThat(family.isKnown("variante-inconnue")).isFalse()
        }
    }

    @Test
    fun `aliasTarget distingue alias actuel et inconnu`() {
        assertThat(StyleFamilies.CARDS.aliasTarget("poster")).isEqualTo("modern")
        assertThat(StyleFamilies.CARDS.aliasTarget("portrait")).isNull()
        assertThat(StyleFamilies.CARDS.aliasTarget("inconnu")).isNull()
        assertThat(StyleFamilies.CARDS.aliasTarget(null)).isNull()
    }

    @Test
    fun `tranche 14 fiche carrousel accueil sans nom dautre application`() {
        assertThat(StyleFamilies.DETAILS.ids).containsAtLeast(
            "poster_rich", "tabs_overview", "cinematic_logo", "editorial",
            "compact_list", "glass_card", "tv_wide", "relations_first",
            "episodes_first", "library_sober", "two_blocks", "side_panel",
            "gallery",
        )
        // Toutes les familles : noms neutres décrivant le style,
        // jamais une autre application (le champ d'inspiration a été
        // retiré du modèle en tranche 14-M, pas seulement vidé).
        val forbidden = listOf(
            "anizen", "zangetsu", "nuvio", "cloudstream", "stremio",
            "aniyomi", "anymex", "dartotsu", "kotatsu", "dropsauce",
            "shonenx", "netflix", "spotify", "mihon", "komikku",
        )
        for (family in StyleFamilies.all) {
            for (style in family.styles) {
                val visible = (style.label + " " + style.description +
                    " " + (style.badge ?: "")).lowercase()
                for (name in forbidden) {
                    assertThat(visible).doesNotContain(name)
                }
            }
        }
        // Descriptions honnêtes des anciennes variantes trompeuses.
        assertThat(StyleFamilies.DETAILS.definition("bleed").description)
            .contains("bannière")
        assertThat(StyleFamilies.DETAILS.definition("no_background")
            .description).contains("sans affiche")
    }
}
