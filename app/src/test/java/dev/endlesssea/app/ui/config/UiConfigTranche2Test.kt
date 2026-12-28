package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Test

/** Tranche 2 : nouvelles familles, merge legacy, tab_order, profils. */
class UiConfigTranche2Test {

    @Test
    fun `ancien document sans nouvelles familles resout sur defauts`() {
        val old = UiProfileDocument(
            choices = mapOf("card" to "exotic", "navbar" to "classic"),
        )
        val resolved = UiConfigResolver.resolve(old)
        assertThat(resolved.home).isEqualTo("standard")
        assertThat(resolved.explore).isEqualTo("grid")
        assertThat(resolved.search).isEqualTo("grouped")
        assertThat(resolved.downloads).isEqualTo("cards")
        assertThat(resolved.card).isEqualTo("exotic")
        assertThat(resolved.choices.keys)
            .containsExactlyElementsIn(StyleFamilies.all.map { it.familyId })
    }

    @Test
    fun `nouvelles familles choisies et inconnue repliee par famille`() {
        val doc = UiProfileDocument(
            choices = mapOf(
                "home" to "board", "explore" to "rows_by_source",
                "search" to "list", "downloads" to "grouped_season",
                "carousel" to "top10", "background" to "mesh",
                "navbar" to "rail", "card" to "glass",
                "details" to "bleed", "library" to "folders",
                "surface" to "amoled",
            ),
        )
        val resolved = UiConfigResolver.resolve(doc)
        assertThat(resolved.home).isEqualTo("board")
        assertThat(resolved.explore).isEqualTo("rows_by_source")
        assertThat(resolved.search).isEqualTo("list")
        assertThat(resolved.downloads).isEqualTo("grouped_season")
        assertThat(resolved.carousel).isEqualTo("top10")
        assertThat(resolved.background).isEqualTo("mesh")
        assertThat(resolved.navbar).isEqualTo("rail")
        assertThat(resolved.card).isEqualTo("glass")
        val unknown = UiConfigResolver.resolve(
            UiProfileDocument(choices = mapOf("home" to "hologramme", "card" to "glass")),
        )
        assertThat(unknown.home).isEqualTo("standard")
        assertThat(unknown.card).isEqualTo("glass")
    }

    @Test
    fun `mergeLegacy preserve variantes non representables et nouvelles familles`() {
        val doc = UiProfileDocument(
            choices = mapOf(
                "surface" to "glass", "card" to "landscape_rich",
                "details" to "bleed", "library" to "folders",
                "background" to "aurora", "home" to "board",
                "explore" to "list", "famille-future" to "x",
            ),
            params = mapOf(
                "home" to mapOf("density" to "compact"),
                "navbar" to mapOf("bar_margin" to "99", "futur" to "1"),
            ),
            preserved = mapOf("future_charge" to "opaque"),
        )
        // Instantane legacy apres coercions des setters a liste fermee.
        val snapshot = mapOf<String, Any?>(
            "style_interface" to "endless_sea",
            "card_style" to "portrait",
            "section_skin_details" to "ambiance",
            "section_skin_library" to "shelf",
            "liquid_glass" to 70,
            "bar_margin" to 16,
        )
        val merged = UiConfigResolver.mergeLegacy(doc, snapshot)
        val resolved = UiConfigResolver.resolve(merged)
        assertThat(resolved.surface).isEqualTo("glass")
        assertThat(resolved.card).isEqualTo("landscape_rich")
        assertThat(resolved.details).isEqualTo("bleed")
        assertThat(resolved.library).isEqualTo("folders")
        assertThat(resolved.background).isEqualTo("aurora")
        assertThat(resolved.home).isEqualTo("board")
        assertThat(resolved.explore).isEqualTo("list")
        assertThat(merged.choices["famille-future"]).isEqualTo("x")
        assertThat(merged.params["home"]).containsEntry("density", "compact")
        assertThat(merged.params["navbar"]).containsEntry("futur", "1")
        // La cle legacy, elle, suit l'instantane.
        assertThat(merged.params["navbar"]).containsEntry("bar_margin", "16")
        assertThat(merged.preserved["future_charge"]).isEqualTo("opaque")
    }

    @Test
    fun `mergeLegacy legacy gagne si changement via ancien ecran`() {
        val doc = UiProfileDocument(choices = mapOf("surface" to "glass"))
        val merged = UiConfigResolver.mergeLegacy(
            doc,
            mapOf("style_interface" to "epure_m3"),
        )
        assertThat(UiConfigResolver.resolve(merged).surface).isEqualTo("epure_m3")
    }

    @Test
    fun `tab_order normalisation pure`() {
        assertThat(UiConfigResolver.TAB_ROUTES)
            .containsExactlyElementsIn(AppPrefs.ALL_TAB_ROUTES).inOrder()
        val normalized = UiConfigResolver.normalizeTabOrder(
            listOf("search", "home", "search", "route-inconnue", " library "),
        )
        assertThat(normalized.take(3)).containsExactly("search", "home", "library").inOrder()
        assertThat(normalized).containsExactlyElementsIn(UiConfigResolver.TAB_ROUTES)
        assertThat(UiConfigResolver.normalizeTabOrder(normalized)).isEqualTo(normalized)
        assertThat(UiConfigResolver.normalizeTabOrder(emptyList()))
            .isEqualTo(UiConfigResolver.TAB_ROUTES)
    }

    @Test
    fun `tab_order migre normalise et miroir type liste`() {
        val doc = UiConfigResolver.migrateLegacy(
            mapOf("tab_order" to listOf("downloads", "home", "downloads")),
        )
        val expected = UiConfigResolver.normalizeTabOrder(listOf("downloads", "home"))
        assertThat(doc.params["navbar"]?.get("tab_order"))
            .isEqualTo(expected.joinToString(","))
        val mirror = UiConfigResolver.legacyMirrorValues(UiConfigResolver.resolve(doc))
        assertThat(mirror["tab_order"]).isEqualTo(expected)
    }

    @Test
    fun `border_strength migre et miroir`() {
        val doc = UiConfigResolver.migrateLegacy(mapOf("border_strength" to 42))
        assertThat(doc.params["surface"]?.get("border_strength")).isEqualTo("42")
        val mirror = UiConfigResolver.legacyMirrorValues(UiConfigResolver.resolve(doc))
        assertThat(mirror["border_strength"]).isEqualTo(42)
    }

    @Test
    fun `presets enrichis variantes P2 coherentes ids inchanges`() {
        // Ids persistés inchangés (tranche 14-M : noms affichés
        // neutres, ids historiques conservés), presets ajoutés ensuite.
        assertThat(UiPresets.all.map { it.id }).containsExactly(
            "builtin:endless-sea", "builtin:atelier-anizen",
            "builtin:cinema-zangetsu", "builtin:board-nuvio",
            "builtin:dense-cloudstream", "builtin:board-stremio",
            "builtin:bibliotheque-aniyomi", "builtin:carrousel-anyme-x",
            "builtin:verre-dartotsu", "builtin:fiche-kotatsu",
            "builtin:expressif-dropsauce", "builtin:liquide-aurora",
            "builtin:neon-nuit", "builtin:lisible-calme",
            "builtin:salon-tv", "builtin:affiche-riche",
            "builtin:onglets-apercu", "builtin:cinematique-titre",
            "builtin:editorial-calme", "builtin:compacte-liste",
            "builtin:carte-verre", "builtin:relations-episodes",
            "builtin:episodes-dabord", "builtin:bibliotheque-sobre",
            "builtin:programme-jour", "builtin:univers-genres",
            "builtin:panneau-lateral",
        ).inOrder()
        for (preset in UiPresets.all) {
            // Chaque preset tranche les nouvelles familles.
            assertThat(preset.choices.keys).containsAtLeast(
                "home", "explore", "search", "downloads",
            )
            for ((familyId, variant) in preset.choices) {
                assertThat(StyleFamilies.byId(familyId)?.ids).contains(variant)
            }
        }
        // Le preset par defaut ne tranche pas le fond (image preservee).
        val defaultChoices = UiPresets.byId(UiPresets.DEFAULT_ID)!!.choices
        assertThat(defaultChoices).doesNotContainKey("background")
        // Passe Unslop : chrome calme par défaut, richesse portée par le contenu.
        assertThat(defaultChoices["surface"]).isEqualTo("minimal")
        assertThat(defaultChoices["navbar"]).isEqualTo("reference")
        assertThat(defaultChoices["downloads"]).isEqualTo("dense_list")
        assertThat(defaultChoices["player"]).isEqualTo("epure")
    }

    @Test
    fun `cles par profil defaut global autres derivees sans collision`() {
        assertThat(UiProfileKeys.normalizeProfileId(null)).isNull()
        assertThat(UiProfileKeys.normalizeProfileId("default")).isNull()
        assertThat(UiProfileKeys.normalizeProfileId("  ")).isNull()
        assertThat(UiProfileKeys.documentKey(null))
            .isEqualTo(UiProfileKeys.GLOBAL_DOCUMENT_KEY)
        assertThat(UiProfileKeys.documentKey("default"))
            .isEqualTo(UiProfileKeys.GLOBAL_DOCUMENT_KEY)
        val a = UiProfileKeys.documentKey("profil/a")
        val b = UiProfileKeys.documentKey("profil_a")
        assertThat(a).isNotEqualTo(b)
        assertThat(a).isNotEqualTo(UiProfileKeys.GLOBAL_DOCUMENT_KEY)
        assertThat(UiProfileKeys.documentKey("profil/a")).isEqualTo(a)
        assertThat(UiProfileKeys.schemaKey("profil/a"))
            .isNotEqualTo(UiProfileKeys.schemaKey(null))
    }
}
