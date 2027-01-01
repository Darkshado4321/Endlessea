package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-053/054 : variantes fiche, ordre des blocs, densité, bornes. */
class DetailsVariantTest {

    @Test
    fun `new variant wins, legacy skin otherwise`() {
        assertThat(DetailsVariant.resolve("bleed", "ambiance")).isEqualTo("bleed")
        assertThat(DetailsVariant.resolve("no_background", "banniere"))
            .isEqualTo("no_background")
        assertThat(DetailsVariant.resolve("ambiance", "banniere")).isEqualTo("banniere")
        assertThat(DetailsVariant.resolve(null, "banniere")).isEqualTo("banniere")
        assertThat(DetailsVariant.resolve("inconnu", null)).isEqualTo("ambiance")
    }

    @Test
    fun `default block order is current order`() {
        assertThat(
            DetailsVariant.orderedBlocks(DetailsVariant.INFO_BLOCKS, null, null),
        ).containsExactlyElementsIn(DetailsVariant.INFO_BLOCKS).inOrder()
        assertThat(
            DetailsVariant.orderedBlocks(DetailsVariant.EXTRA_BLOCKS, "", ""),
        ).containsExactlyElementsIn(DetailsVariant.EXTRA_BLOCKS).inOrder()
    }

    @Test
    fun `block order and hidden are honored, unknowns ignored`() {
        val ordered = DetailsVariant.orderedBlocks(
            DetailsVariant.INFO_BLOCKS,
            orderParam = "synopsis,rating,synopsis,inconnu,trailer",
            hiddenParam = "genres,origin",
        )
        // « management » n'existe plus (doublon suivi/paramètres) :
        // un ancien ordre le contenant est ignoré proprement.
        assertThat(ordered).containsExactly(
            "synopsis", "rating", "progress", "info",
        ).inOrder()
        assertThat(DetailsVariant.INFO_BLOCKS).doesNotContain("management")
    }

    @Test
    fun `episode density defaults to comfortable`() {
        assertThat(DetailsVariant.episodeDensity(null))
            .isEqualTo(DetailsVariant.EpisodeDensity.COMFORTABLE)
        assertThat(DetailsVariant.episodeDensity("compact"))
            .isEqualTo(DetailsVariant.EpisodeDensity.COMPACT)
        assertThat(DetailsVariant.episodeDensity("spacious"))
            .isEqualTo(DetailsVariant.EpisodeDensity.SPACIOUS)
        assertThat(DetailsVariant.episodeDensity("nimporte"))
            .isEqualTo(DetailsVariant.EpisodeDensity.COMFORTABLE)
    }

    @Test
    fun `backdrop blur and alpha are bounded with current defaults`() {
        assertThat(DetailsVariant.backdropBlurDp(null)).isEqualTo(42f)
        assertThat(DetailsVariant.backdropBlurDp("200")).isEqualTo(64f)
        assertThat(DetailsVariant.backdropBlurDp("-5")).isEqualTo(0f)
        assertThat(DetailsVariant.backdropAlpha(null)).isWithin(0.001f).of(0.56f)
        assertThat(DetailsVariant.backdropAlpha("2")).isWithin(0.001f).of(0.9f)
        assertThat(DetailsVariant.backdropAlpha("0")).isWithin(0.001f).of(0.15f)
    }

    @Test
    fun `tranche 14 variants resolve and axes default to current rendering`() {
        for (id in listOf(
            "poster_rich", "tabs_overview", "cinematic_logo", "editorial",
            "compact_list", "glass_card", "tv_wide", "relations_first",
            "episodes_first", "library_sober", "two_blocks", "side_panel",
            "gallery",
        )) {
            assertThat(DetailsVariant.resolve(id, "ambiance")).isEqualTo(id)
            assertThat(DetailsVariant.ALL).contains(id)
        }
        // Défauts des variantes historiques = rendu actuel.
        val ambiance = DetailsVariant.axes("ambiance")
        assertThat(ambiance.headerStyle).isEqualTo("legacy")
        assertThat(ambiance.backdropStyle).isEqualTo("blurred")
        assertThat(ambiance.actionStyle).isEqualTo("dock")
        assertThat(ambiance.infoStyle).isEqualTo("glass")
        assertThat(ambiance.tabStyle).isEqualTo("floating")
        assertThat(ambiance.posterScale).isEqualTo(1f)
        assertThat(DetailsVariant.axes("bleed").headerAlign).isEqualTo("center")
        assertThat(DetailsVariant.axes("classic").headerMeta).isEqualTo("line")
        assertThat(DetailsVariant.axes("no_background").backdropStyle)
            .isEqualTo("none")
        // Nouvelles variantes : axes distincts et cohérents.
        assertThat(DetailsVariant.axes("tabs_overview").tabStyle)
            .isEqualTo("overview_episodes")
        assertThat(DetailsVariant.axes("episodes_first").tabStyle)
            .isEqualTo("episodes_first")
        assertThat(DetailsVariant.axes("tv_wide").layoutStyle)
            .isEqualTo("two_pane")
        assertThat(DetailsVariant.axes("compact_list").infoStyle)
            .isEqualTo("list")
    }

    @Test
    fun `axes params override derived values and are bounded`() {
        val axes = DetailsVariant.axes(
            "ambiance",
            mapOf(
                "header_style" to "editorial",
                "backdrop_style" to "sharp",
                "action_style" to "icons",
                "info_style" to "flat",
                "similar_style" to "grid",
                "cast_style" to "list",
                "tab_style" to "top",
                "layout_style" to "single",
                "header_align" to "end",
                "header_meta" to "none",
                "poster_scale" to "9",
                "backdrop_scale" to "0.1",
                "anti_spoiler_episodes" to "full",
            ),
        )
        assertThat(axes.headerStyle).isEqualTo("editorial")
        assertThat(axes.backdropStyle).isEqualTo("sharp")
        assertThat(axes.actionStyle).isEqualTo("icons")
        assertThat(axes.infoStyle).isEqualTo("flat")
        assertThat(axes.similarStyle).isEqualTo("grid")
        assertThat(axes.castStyle).isEqualTo("list")
        assertThat(axes.tabStyle).isEqualTo("top")
        assertThat(axes.layoutStyle).isEqualTo("single")
        assertThat(axes.headerAlign).isEqualTo("end")
        assertThat(axes.headerMeta).isEqualTo("none")
        assertThat(axes.posterScale).isEqualTo(1.5f)
        assertThat(axes.backdropScale).isEqualTo(0.7f)
        assertThat(axes.antiSpoilerEpisodes).isEqualTo("full")
        // Valeurs inconnues = axes dérivés, jamais d'écran vide.
        val fallback = DetailsVariant.axes(
            "classic", mapOf("header_style" to "licorne"),
        )
        assertThat(fallback.headerStyle).isEqualTo("classic")
    }

    @Test
    fun `anti spoiler masks only unwatched episodes`() {
        assertThat(DetailsVariant.spoilerMask("full", watched = false))
            .isEqualTo(true to true)
        assertThat(DetailsVariant.spoilerMask("titles", watched = false))
            .isEqualTo(true to false)
        assertThat(DetailsVariant.spoilerMask("images", watched = false))
            .isEqualTo(false to true)
        assertThat(DetailsVariant.spoilerMask("full", watched = true))
            .isEqualTo(false to false)
        assertThat(DetailsVariant.spoilerMask("off", watched = false))
            .isEqualTo(false to false)
        assertThat(DetailsVariant.spoilerMask(null, watched = false))
            .isEqualTo(false to false)
    }

    @Test
    fun `relations first reorders extras unless user order exists`() {
        assertThat(
            DetailsVariant.extraBlockOrderParam("relations_first", emptyMap()),
        ).startsWith("similar,")
        assertThat(
            DetailsVariant.extraBlockOrderParam(
                "relations_first", mapOf("block_order" to "trailer,similar"),
            ),
        ).isEqualTo("trailer,similar")
        assertThat(
            DetailsVariant.extraBlockOrderParam("ambiance", emptyMap()),
        ).isNull()
    }
}
