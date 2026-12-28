package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** §tranche2 : mapping variante → paramètres, blocs, collections/recherches. */
class HomeVariantsTest {

    @Test
    fun `every carousel id maps to distinct bounded params unknown falls back classic`() {
        val params = CarouselVariants.ALL.map { carouselRenderParams(it) }
        assertThat(params.map { it.variant }).containsExactlyElementsIn(CarouselVariants.ALL)
        assertThat(carouselRenderParams("cinematic").fullBleed).isTrue()
        assertThat(carouselRenderParams("cinematic").heroHeightDp)
            .isGreaterThan(carouselRenderParams("classic").heroHeightDp)
        assertThat(carouselRenderParams("top10").numbered).isTrue()
        assertThat(carouselRenderParams("top10").maxItems).isEqualTo(10)
        assertThat(carouselRenderParams("none").maxItems).isEqualTo(0)
        assertThat(carouselRenderParams("minimal").heroHeightDp)
            .isLessThan(carouselRenderParams("classic").heroHeightDp)
        assertThat(carouselRenderParams("licorne").variant).isEqualTo("classic")
        assertThat(carouselRenderParams(null).variant).isEqualTo("classic")
    }

    @Test
    fun `only large full bleed carousels are immersive`() {
        assertThat(carouselIsImmersive("cinematic")).isTrue()
        assertThat(carouselIsImmersive("spotlight")).isTrue()
        assertThat(carouselIsImmersive("hero_tv")).isTrue()
        assertThat(carouselIsImmersive("ambient")).isTrue()
        assertThat(carouselIsImmersive("classic")).isFalse()
        assertThat(carouselIsImmersive("panorama")).isFalse()
        assertThat(carouselIsImmersive("minimal")).isFalse()
    }

    @Test
    fun `immersive hero keeps the first content row visible`() {
        assertThat(responsiveHeroMaxHeight(640)).isEqualTo(320)
        assertThat(responsiveHeroMaxHeight(800)).isEqualTo(400)
        assertThat(responsiveHeroMaxHeight(1_200)).isEqualTo(440)
    }

    @Test
    fun `carousel config wins only for new variants legacy otherwise`() {
        // Défauts de migration : le legacy fait foi, aucun changement.
        assertThat(CarouselVariants.effective("classic", "portrait")).isEqualTo("portrait")
        assertThat(CarouselVariants.effective(null, "affiches")).isEqualTo("affiches")
        assertThat(CarouselVariants.effective("classic", null)).isEqualTo("classic")
        // Nouvelles variantes : la config gagne.
        for (id in listOf(
            "cinematic", "landscape", "top10", "minimal", "none",
            "spotlight", "shelf", "editorial_top", "collections",
            "resume_next", "pinned_searches", "panorama", "hero_tv",
            "poster_wall", "mosaic", "genre_hubs", "queue_next",
            "calendar_day", "ambient",
        )) {
            assertThat(CarouselVariants.effective(id, "classic")).isEqualTo(id)
        }
        assertThat(CarouselVariants.effective("inconnu", "portrait")).isEqualTo("portrait")
    }

    @Test
    fun `home variants map to distinct density and hero params`() {
        val all = HomeVariants.ALL.map { homeRenderParams(it) }
        assertThat(all.map { it.variant }).containsExactlyElementsIn(HomeVariants.ALL)
        assertThat(homeRenderParams("standard").heroScale).isEqualTo(1f)
        assertThat(homeRenderParams("cinematic").heroScale)
            .isGreaterThan(homeRenderParams("standard").heroScale)
        assertThat(homeRenderParams("compact").sectionSpacingDp)
            .isLessThan(homeRenderParams("standard").sectionSpacingDp)
        assertThat(homeRenderParams("board").showHero).isFalse()
        assertThat(homeRenderParams("minimal").compactRows).isTrue()
        assertThat(homeRenderParams("licorne").variant).isEqualTo("standard")
    }

    @Test
    fun `hero carousel none and board hide hero rows kept override only on classic`() {
        assertThat(effectiveHeroCarousel("standard", "none")).isEqualTo("none")
        assertThat(effectiveHeroCarousel("board", "classic")).isEqualTo("none")
        assertThat(effectiveHeroCarousel("board", "top10")).isEqualTo("none")
        assertThat(effectiveHeroCarousel("cinematic", "classic")).isEqualTo("cinematic")
        // Un choix explicite de carrousel n'est pas écrasé par l'accueil.
        assertThat(effectiveHeroCarousel("cinematic", "portrait")).isEqualTo("portrait")
        assertThat(effectiveHeroCarousel("minimal", "classic")).isEqualTo("minimal")
        assertThat(effectiveHeroCarousel("standard", "landscape")).isEqualTo("landscape")
    }

    @Test
    fun `old json without block entries gives historical home`() {
        // Ancien JSON relu identique : rangées seulement, blocs par défaut.
        val oldJson = """[{"key":"ext.a:main","customTitle":"","enabled":true,"heroSource":true,"order":0}]"""
        val prefs = HomeSectionPrefs.fromJson(oldJson)
        val blocks = HomeBlocks.resolve(prefs)
        assertThat(blocks.filter { it.enabled }.map { it.kind })
            .containsExactly(HomeBlockKind.CONTINUE, HomeBlockKind.ROWS).inOrder()
        // Et la rangée historique s'applique toujours.
        val row = HomeRowUi("Tendances", emptyList(), sourcePkg = "ext.a", category = "main")
        assertThat(HomeSectionPrefs.apply(listOf(row), prefs)).containsExactly(row)
    }

    @Test
    fun `block order hide unknown ignored dedup and round trip`() {
        var prefs = emptyMap<String, HomeSectionPref>()
        var blocks = HomeBlocks.resolve(prefs)
        blocks = HomeBlocks.withEnabled(blocks, HomeBlockKind.SHORTCUTS, true)
        blocks = HomeBlocks.withEnabled(blocks, HomeBlockKind.CONTINUE, false)
        blocks = HomeBlocks.move(blocks, HomeBlockKind.ROWS, -8)
        prefs = HomeBlocks.encode(prefs, blocks)
        // Entrée inconnue + doublon : ignorés/dédupliqués à la relecture.
        prefs = prefs + ("${ES2_PREFIX}block:licorne" to
            HomeSectionPref("${ES2_PREFIX}block:licorne", enabled = true, order = -5))
        val reread = HomeBlocks.resolve(
            HomeSectionPrefs.fromJson(HomeSectionPrefs.toJson(prefs)),
        )
        assertThat(reread.first().kind).isEqualTo(HomeBlockKind.ROWS)
        assertThat(reread.map { it.kind }).containsNoDuplicates()
        assertThat(reread.size).isEqualTo(HomeBlockKind.entries.size)
        assertThat(reread.first { it.kind == HomeBlockKind.SHORTCUTS }.enabled).isTrue()
        assertThat(reread.first { it.kind == HomeBlockKind.CONTINUE }.enabled).isFalse()
        assertThat(reread.map { it.order }).containsExactlyElementsIn(
            (0 until HomeBlockKind.entries.size).toList(),
        ).inOrder()
    }

    @Test
    fun `config params seed blocks only when nothing persisted`() {
        val seeded = HomeBlocks.resolve(
            emptyMap(),
            mapOf("blocks" to "shortcuts,rangees", "hidden_blocks" to "continue"),
        )
        assertThat(seeded.first().kind).isEqualTo(HomeBlockKind.SHORTCUTS)
        assertThat(seeded.first { it.kind == HomeBlockKind.SHORTCUTS }.enabled).isTrue()
        assertThat(seeded.first { it.kind == HomeBlockKind.CONTINUE }.enabled).isFalse()
        // Une fois persisté, l'éditeur local gagne sur les params.
        val persisted = HomeBlocks.encode(emptyMap(), HomeBlocks.defaults())
        val resolved = HomeBlocks.resolve(persisted, mapOf("blocks" to "shortcuts"))
        assertThat(resolved.first { it.kind == HomeBlockKind.SHORTCUTS }.enabled).isFalse()
    }

    private fun item(id: String) = SearchItemUi(
        id = id, title = "Titre $id", posterUrl = "https://x/$id.jpg",
        bannerUrl = "https://x/$id-bg.jpg", subtitle = "2024", rating = 8.5,
        sourcePkg = "ext.a", year = 2024,
    )

    @Test
    fun `collection and saved search codec round trip through section prefs json`() {
        var prefs = emptyMap<String, HomeSectionPref>()
        prefs = HomeCollections.putCollection(
            prefs,
            HomeCollection("c1", "Mes films", listOf(item("a"), item("a"), item("b")), order = 0),
        )
        prefs = HomeCollections.putSavedSearch(
            prefs,
            HomeSavedSearch(
                "s1", "frieren", "ALL", listOf(item("c")),
                updatedAtMs = 1_000L, order = 0,
            ),
        )
        val reread = HomeSectionPrefs.fromJson(HomeSectionPrefs.toJson(prefs))
        val collection = HomeCollections.collections(reread).single()
        assertThat(collection.name).isEqualTo("Mes films")
        assertThat(collection.items.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(collection.items.first().rating).isEqualTo(8.5)
        val search = HomeCollections.savedSearches(reread).single()
        assertThat(search.query).isEqualTo("frieren")
        assertThat(search.items.map { it.id }).containsExactly("c")
        // Masquage comme une rangée, suppression propre.
        val hidden = HomeCollections.setCollectionEnabled(reread, "c1", false)
        assertThat(HomeCollections.collections(hidden).single().enabled).isFalse()
        assertThat(HomeCollections.collections(HomeCollections.removeCollection(hidden, "c1")))
            .isEmpty()
    }

    @Test
    fun `corrupt or future payloads are ignored without losing other entries`() {
        val prefs = mapOf(
            "${ES2_PREFIX}collection:bad" to HomeSectionPref(
                "${ES2_PREFIX}collection:bad", customTitle = "pas du json",
            ),
            "${ES2_PREFIX}collection:future" to HomeSectionPref(
                "${ES2_PREFIX}collection:future",
                customTitle = """{"v":99,"name":"Futur","items":[]}""",
            ),
            "${ES2_PREFIX}search:bad" to HomeSectionPref(
                "${ES2_PREFIX}search:bad", customTitle = """{"v":1,"query":""}""",
            ),
        )
        assertThat(HomeCollections.collections(prefs)).isEmpty()
        assertThat(HomeCollections.savedSearches(prefs)).isEmpty()
    }

    @Test
    fun `saved search frozen filters round trip and old payloads stay readable`() {
        // §es-034 tranche 3 : types/langues figés à la création.
        var prefs = HomeCollections.putSavedSearch(
            emptyMap(),
            HomeSavedSearch(
                id = "s1", query = "frieren", sourcePkg = "ALL",
                types = setOf("ANIME"), langs = setOf("vostfr"),
            ),
        )
        val reread = HomeCollections.savedSearches(prefs).single()
        assertThat(reread.types).containsExactly("ANIME")
        assertThat(reread.langs).containsExactly("vostfr")
        assertThat(reread.filterSummary()).isEqualTo("ANIME · VOSTFR")

        // Payload tranche 2 sans filtres : relu sans filtre, pas rejeté.
        prefs = mapOf(
            "${ES2_PREFIX}search:old" to HomeSectionPref(
                "${ES2_PREFIX}search:old",
                customTitle = """{"v":1,"query":"naruto","source":"ALL","updatedAt":5,"items":[]}""",
            ),
        )
        val old = HomeCollections.savedSearches(prefs).single()
        assertThat(old.types).isEmpty()
        assertThat(old.langs).isEmpty()
    }

    @Test
    fun `saved search refresh is bounded by staleness`() {
        val fresh = HomeSavedSearch("s", "q", updatedAtMs = 10_000L)
        assertThat(fresh.isStale(10_000L + HomeSavedSearch.REFRESH_INTERVAL_MS - 1)).isFalse()
        assertThat(fresh.isStale(10_000L + HomeSavedSearch.REFRESH_INTERVAL_MS)).isTrue()
        assertThat(fresh.copy(enabled = false)
            .isStale(10_000L + HomeSavedSearch.REFRESH_INTERVAL_MS * 2)).isFalse()
    }

    @Test
    fun `carousel params override derived render params and are bounded`() {
        val render = carouselRenderParams(
            "classic",
            mapOf(
                "auto_scroll" to "off",
                "auto_delay_s" to "99",
                "show_actions" to "off",
                "indicator_style" to "bar",
                "max_items" to "3",
                "hero_height" to "9999",
                "badge_style" to "genre",
                "show_meta" to "off",
                "show_synopsis" to "off",
                "title_lines" to "1",
                "pause_button" to "on",
            ),
        )
        assertThat(render.autoScroll).isFalse()
        assertThat(render.autoDelayMs).isEqualTo(15_000L)
        assertThat(render.showActions).isFalse()
        assertThat(render.indicatorStyle).isEqualTo("bar")
        assertThat(render.maxItems).isEqualTo(3)
        assertThat(render.heroHeightDp).isEqualTo(640)
        assertThat(render.badgeStyle).isEqualTo("genre")
        assertThat(render.showMeta).isFalse()
        assertThat(render.showSynopsis).isFalse()
        assertThat(render.titleLines).isEqualTo(1)
        assertThat(render.showPauseButton).isFalse()
        // Sans param : défauts historiques intacts.
        val classic = carouselRenderParams("classic")
        assertThat(classic.autoScroll).isTrue()
        assertThat(classic.autoDelayMs).isEqualTo(CAROUSEL_AUTO_SCROLL_MS)
        assertThat(classic.heroHeightDp).isEqualTo(280)
        assertThat(classic.maxItems).isEqualTo(8)
        // Nouvelles variantes bornées et distinctes.
        assertThat(carouselRenderParams("spotlight").maxItems).isEqualTo(6)
        assertThat(carouselRenderParams("spotlight").autoDelayMs)
            .isEqualTo(8_000L)
        assertThat(carouselRenderParams("hero_tv").autoDelayMs)
            .isEqualTo(10_000L)
        assertThat(carouselRenderParams("ambient").showActions).isFalse()
        assertThat(carouselRenderParams("none", mapOf("max_items" to "5"))
            .maxItems).isEqualTo(0)
    }

    @Test
    fun `home params row style spacing and hero scale are effective`() {
        val params = homeRenderParams(
            "personal",
            mapOf(
                "row_style" to "ranked_row",
                "section_spacing" to "99",
                "hero_scale" to "0.1",
            ),
        )
        assertThat(params.rowStyle).isEqualTo("ranked_row")
        assertThat(params.sectionSpacingDp).isEqualTo(28)
        assertThat(params.heroScale).isEqualTo(0.4f)
        assertThat(homeRenderParams("personal").rowStyle)
            .isEqualTo("landscape_row")
        assertThat(homeRenderParams("library_first").showHero).isFalse()
        assertThat(homeRenderParams("board").seedBlocks)
            .isEqualTo("continue,collections,recherches,rangees")
        assertThat(normalizeRowStyle("licorne")).isEqualTo("poster_row")
        for (style in ROW_STYLES) {
            assertThat(normalizeRowStyle(style)).isEqualTo(style)
        }
    }

    @Test
    fun `hero source and sort select local pools with featured fallback`() {
        val featured = listOf(item("a"), item("b"))
        val recent = listOf(
            item("c").copy(rating = 6.0, year = 2020),
            item("d").copy(rating = 9.0, year = 2010),
        )
        assertThat(selectHeroItems(emptyMap(), featured).map { it.id })
            .containsExactly("a", "b").inOrder()
        assertThat(
            selectHeroItems(
                mapOf("hero_source" to "recent", "hero_sort" to "rating"),
                featured, recent = recent,
            ).map { it.id },
        ).containsExactly("d", "c").inOrder()
        assertThat(
            selectHeroItems(
                mapOf("hero_source" to "collections"),
                featured, collections = emptyList(),
            ).map { it.id },
        ).containsExactly("a", "b").inOrder()
    }
}
