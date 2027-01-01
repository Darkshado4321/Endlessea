package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.di.AppPrefPalettes
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.details.DetailsVariant
import dev.endlesssea.app.ui.home.CarouselVariants
import dev.endlesssea.app.ui.home.HomeVariants
import dev.endlesssea.app.ui.home.carouselRenderParams
import dev.endlesssea.app.ui.home.homeRenderParams
import dev.endlesssea.app.ui.player.themes.PlayerThemePreviews
import dev.endlesssea.app.ui.player.themes.ThemeProvider
import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Test

/**
 * Tranche 14-M : cohérence registre ↔ renderers ↔ presets ↔ aperçus.
 * Tests purs, écrits sans exécution dans cette tranche (aucune
 * compilation demandée) ; ils doivent passer à la première compilation.
 */
class InterfaceCoherence14MTest {

    @Test
    fun `registre et renderers fiche carrousel accueil lecteur alignes`() {
        assertThat(StyleFamilies.DETAILS.ids)
            .containsExactlyElementsIn(DetailsVariant.ALL)
        assertThat(StyleFamilies.CAROUSEL.ids)
            .containsExactlyElementsIn(CarouselVariants.ALL)
        assertThat(StyleFamilies.HOME.ids)
            .containsExactlyElementsIn(HomeVariants.ALL)
        assertThat(StyleFamilies.PLAYER.ids)
            .containsExactlyElementsIn(ThemeProvider.all.keys)
        assertThat(AppPrefPalettes.PLAYER_THEMES.keys)
            .containsExactlyElementsIn(StyleFamilies.PLAYER.ids)
        // Chaque variante a un rendu/aperçu de logique pure distinct
        // par son identifiant (pas de repli silencieux sur le défaut).
        assertThat(CarouselVariants.ALL.map { carouselRenderParams(it).variant })
            .containsExactlyElementsIn(CarouselVariants.ALL)
        assertThat(HomeVariants.ALL.map { homeRenderParams(it).variant })
            .containsExactlyElementsIn(HomeVariants.ALL)
        assertThat(PlayerThemePreviews.all().map { it.themeId })
            .containsExactlyElementsIn(ThemeProvider.all.keys)
        for (variant in DetailsVariant.ALL) {
            val axes = DetailsVariant.axes(variant)
            assertThat(axes.headerStyle).isNotEmpty()
            assertThat(axes.backdropStyle).isNotEmpty()
        }
    }

    @Test
    fun `presets choix et params connus noms neutres`() {
        assertThat(UiPresets.all).hasSize(27)
        assertThat(UiPresets.all.map { it.id }).containsNoDuplicates()
        val knownParamFamilies = setOf(
            "details", "carousel", "home", "search", "explore",
            "library", "history", "extensions", "settings",
            "background", "card", "navbar", "surface",
        )
        val forbidden = listOf(
            "anizen", "zangetsu", "nuvio", "cloudstream", "stremio",
            "aniyomi", "anymex", "dartotsu", "kotatsu", "dropsauce",
            "shonenx", "netflix", "spotify", "mihon", "komikku",
        )
        for (preset in UiPresets.all) {
            val visible = (preset.name + " " + preset.description).lowercase()
            for (name in forbidden) {
                assertThat(visible).doesNotContain(name)
            }
            for ((familyId, variant) in preset.choices) {
                assertThat(StyleFamilies.byId(familyId)?.ids).contains(variant)
            }
            for ((familyId, params) in preset.params) {
                assertThat(knownParamFamilies).contains(familyId)
                assertThat(params.keys).containsNoDuplicates()
            }
        }
    }

    @Test
    fun `params atelier tranche 14 reellement consommes`() {
        // Axes fiche : chaque param exposé change l'axe effectif.
        val base = DetailsVariant.axes("ambiance")
        assertThat(
            DetailsVariant.axes(
                "ambiance", mapOf("header_style" to "gallery"),
            ).headerStyle,
        ).isEqualTo("gallery")
        assertThat(
            DetailsVariant.axes(
                "ambiance", mapOf("anti_spoiler_episodes" to "full"),
            ).antiSpoilerEpisodes,
        ).isEqualTo("full")
        assertThat(base.antiSpoilerEpisodes).isEqualTo("off")
        // Valeur vide = retour au dérivé (réinitialisation atelier).
        assertThat(
            DetailsVariant.axes(
                "ambiance", mapOf("header_style" to ""),
            ).headerStyle,
        ).isEqualTo(base.headerStyle)

        // Carrousel : params bornés et effectifs.
        val carousel = carouselRenderParams(
            "classic",
            mapOf(
                "auto_scroll" to "off", "auto_delay_s" to "9",
                "max_items" to "5", "hero_height" to "400",
                "title_lines" to "1", "pause_button" to "on",
            ),
        )
        assertThat(carousel.autoScroll).isFalse()
        assertThat(carousel.autoDelayMs).isEqualTo(9_000L)
        assertThat(carousel.maxItems).isEqualTo(5)
        assertThat(carousel.heroHeightDp).isEqualTo(400)
        assertThat(carousel.titleLines).isEqualTo(1)
        assertThat(carousel.showPauseButton).isFalse()

        // Accueil : rangées et espacements effectifs.
        val home = homeRenderParams(
            "standard",
            mapOf(
                "row_style" to "ranked_row",
                "section_spacing" to "20", "hero_scale" to "1.2",
            ),
        )
        assertThat(home.rowStyle).isEqualTo("ranked_row")
        assertThat(home.sectionSpacingDp).isEqualTo(20)
        assertThat(home.heroScale).isWithin(0.001f).of(1.2f)

        // Beauté/en-tête : résolution des écrans réels.
        assertThat(
            EsBeautyLogic.beautyVariant(
                "library", "shelf", mapOf("beauty" to "statuts"),
            ),
        ).isEqualTo("statuts")
        assertThat(
            EsBeautyLogic.headerMode(
                mapOf("header_mode" to "flottant"),
                EsHeaderMode.COLLAPSING,
            ),
        ).isEqualTo(EsHeaderMode.FLOATING_GLASS)
        assertThat(
            EsBeautyLogic.headerMode(
                mapOf("header_mode" to ""), EsHeaderMode.COLLAPSING,
            ),
        ).isEqualTo(EsHeaderMode.COLLAPSING)
    }
}
