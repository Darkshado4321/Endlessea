package dev.endlesssea.app.ui.config

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Test

class UiConfigResolverTest {

    @Test
    fun `document vide resolu sur les defauts effectifs 2 0 29`() {
        val resolved = UiConfigResolver.resolve(UiProfileDocument())
        assertThat(resolved.surface).isEqualTo("endless_sea")
        // Le registre declare classic, AppPrefs initialise reference :
        // le defaut invisible est celui que voit l'utilisateur 2.0.29.
        assertThat(resolved.navbar).isEqualTo("reference")
        assertThat(resolved.carousel).isEqualTo("classic")
        assertThat(resolved.card).isEqualTo("portrait")
        assertThat(resolved.history).isEqualTo("bootiful")
        assertThat(resolved.details).isEqualTo("ambiance")
        assertThat(resolved.library).isEqualTo("shelf")
        assertThat(resolved.player).isEqualTo("cinema")
        assertThat(resolved.motion).isEqualTo("enabled")
        assertThat(resolved.typography).isEqualTo("system")
        // Familles tranche 2 : defauts = rendus actuels verifies.
        assertThat(resolved.home).isEqualTo("standard")
        assertThat(resolved.explore).isEqualTo("grid")
        assertThat(resolved.search).isEqualTo("grouped")
        assertThat(resolved.downloads).isEqualTo("cards")
        assertThat(resolved.isCustomized).isFalse()
        // Chaque famille connue est resolue, aucune en plus.
        assertThat(resolved.choices.keys)
            .containsExactlyElementsIn(StyleFamilies.all.map { it.familyId })
    }

    @Test
    fun `couches preset puis surcharge axe par axe`() {
        val preset = UiPresets.byId("builtin:dense-cloudstream")!!
        val applied = UiConfigResolver.applyPreset(UiProfileDocument(), preset)
        val resolved = UiConfigResolver.resolve(applied)
        assertThat(resolved.surface).isEqualTo("compact")
        assertThat(resolved.card).isEqualTo("dense_library")
        assertThat(resolved.library).isEqualTo("tabs")
        assertThat(resolved.deviations).isEmpty()
        assertThat(resolved.isCustomized).isFalse()

        // Changer un seul axe : personnalise, le reste du preset survit.
        val tweaked = UiConfigResolver.resolve(applied.withChoice("card", "portrait"))
        assertThat(tweaked.card).isEqualTo("portrait")
        assertThat(tweaked.surface).isEqualTo("compact")
        assertThat(tweaked.library).isEqualTo("tabs")
        assertThat(tweaked.isCustomized).isTrue()
        assertThat(tweaked.deviations).containsExactly(
            UiDeviation("card", presetVariant = "dense_library", currentVariant = "portrait"),
        )
    }

    @Test
    fun `appliquer un preset conserve les axes non specifies`() {
        val before = UiProfileDocument(
            choices = mapOf("background" to "image", "typography" to "lora"),
            params = mapOf("background" to mapOf("bg_dim" to "55")),
        )
        val preset = UiPresets.byId(UiPresets.DEFAULT_ID)!!
        val resolved = UiConfigResolver.resolve(UiConfigResolver.applyPreset(before, preset))
        assertThat(resolved.background).isEqualTo("image")
        assertThat(resolved.typography).isEqualTo("lora")
        assertThat(resolved.paramInt("background", "bg_dim", -1)).isEqualTo(55)
    }

    @Test
    fun `applyAxis ne change pas le preset de base`() {
        val base = UiConfigResolver.applyPreset(
            UiProfileDocument(),
            UiPresets.byId(UiPresets.DEFAULT_ID)!!,
        )
        val other = UiPresets.byId("builtin:board-stremio")!!
        val next = UiConfigResolver.applyAxis(base, other, "player")
        assertThat(next.basePresetId).isEqualTo(UiPresets.DEFAULT_ID)
        assertThat(next.choices["player"]).isEqualTo("epure")
        // L'ecart au preset de base est donc visible sur cet axe.
        val resolved = UiConfigResolver.resolve(next)
        assertThat(resolved.deviations.map { it.familyId }).containsExactly("player")
        // Axe non specifie par le preset : document inchange.
        assertThat(UiConfigResolver.applyAxis(base, other, "background")).isEqualTo(base)
    }

    @Test
    fun `variante inconnue retombe par famille sans toucher aux autres axes`() {
        val doc = UiProfileDocument(
            choices = mapOf(
                "card" to "carte-du-futur",
                "navbar" to "barre-du-futur",
                "player" to "epure",
                "famille-du-futur" to "x",
            ),
        )
        val resolved = UiConfigResolver.resolve(doc)
        assertThat(resolved.card).isEqualTo("portrait")
        assertThat(resolved.navbar).isEqualTo("reference")
        assertThat(resolved.player).isEqualTo("epure")
        assertThat(resolved.choices).doesNotContainKey("famille-du-futur")
        // Le document persiste conserve l'inconnu pour un retour arriere.
        assertThat(doc.choices["famille-du-futur"]).isEqualTo("x")
    }

    @Test
    fun `alias legacy normalises comme avant`() {
        val doc = UiProfileDocument(
            choices = mapOf("card" to "poster", "player" to "zen"),
        )
        val resolved = UiConfigResolver.resolve(doc)
        assertThat(resolved.card).isEqualTo("modern")
        assertThat(resolved.player).isEqualTo("cinema")
    }

    @Test
    fun `preset futur inconnu sans faux ecart`() {
        val future = UiPreset(
            id = "builtin:future",
            name = "Futur",
            choices = mapOf("card" to "hologramme", "navbar" to "classic"),
        )
        val doc = UiProfileDocument(basePresetId = future.id)
        val resolved = UiConfigResolver.resolve(doc, presets = listOf(future))
        assertThat(resolved.card).isEqualTo("portrait")
        assertThat(resolved.navbar).isEqualTo("classic")
        assertThat(resolved.deviations).isEmpty()
    }

    @Test
    fun `presets livres coherents avec les registres`() {
        assertThat(UiPresets.all).hasSize(27)
        assertThat(UiPresets.all.map { it.id }).containsNoDuplicates()
        for (preset in UiPresets.all) {
            for ((familyId, variant) in preset.choices) {
                val family = StyleFamilies.byId(familyId)
                assertThat(family).isNotNull()
                assertThat(family!!.ids).contains(variant)
            }
        }
    }

    @Test
    fun `migration depuis un instantane legacy simule`() {
        val snapshot = mapOf<String, Any?>(
            "style_interface" to "epure_m3",
            "nav_bar_style" to "dynamic",
            "carousel_style" to "affiches",
            "card_style" to "minimal",
            "history_card_style" to "frosted",
            "section_skin_details" to "banniere",
            "section_skin_library" to "tabs",
            "player_theme" to "epure",
            "enable_animation" to false,
            "font_id" to "rubik",
            "bg_image_uri" to "content://media/external/images/42",
            "glass_bg_follow_banner" to true,
            "liquid_glass" to 40,
            "bg_dim" to 55,
            "bg_blur" to 6,
            "bar_tabs" to setOf("home", "library", "search"),
            "tab_order" to listOf("home", "library", "search"),
            "hidden_player_buttons" to setOf("danmaku", "sync_bar"),
            "player_tool_order" to "audio,subtitles,quality",
            "player_progress_thickness" to 9,
            "player_hud_opacity" to 0.6f,
            "card_spec_json" to "{\"preset\":\"minimal_exotic\"}",
            "home_section_prefs" to "[{\"key\":\"a:b\"}]",
            "palette" to "mer",
            "accent" to "lagon",
            "theme_mode" to 3,
        )
        val doc = UiConfigResolver.migrateLegacy(snapshot)
        val resolved = UiConfigResolver.resolve(doc)
        assertThat(doc.basePresetId).isNull()
        assertThat(resolved.surface).isEqualTo("epure_m3")
        assertThat(resolved.navbar).isEqualTo("dynamic")
        assertThat(resolved.carousel).isEqualTo("affiches")
        // Alias 0.12- conserve.
        assertThat(resolved.card).isEqualTo("minimal_exotic")
        assertThat(resolved.history).isEqualTo("frosted")
        assertThat(resolved.details).isEqualTo("banniere")
        assertThat(resolved.library).isEqualTo("tabs")
        assertThat(resolved.player).isEqualTo("epure")
        assertThat(resolved.motion).isEqualTo("disabled")
        assertThat(resolved.typography).isEqualTo("rubik")
        // Image choisie prioritaire sur la banniere suivie, URI non copiee.
        assertThat(resolved.background).isEqualTo("image")
        assertThat(resolved.param("background", "bg_image_present")).isEqualTo("true")
        assertThat(UiProfileDocumentCodec.encode(doc)).doesNotContain("content://")
        assertThat(resolved.paramInt("background", "bg_dim", -1)).isEqualTo(55)
        assertThat(resolved.param("navbar", "bar_tabs")).isEqualTo("home,library,search")
        assertThat(resolved.param("player", "hidden_player_buttons"))
            .isEqualTo("danmaku,sync_bar")
        assertThat(resolved.paramFloat("player", "player_hud_opacity", -1f)).isEqualTo(0.6f)
        assertThat(doc.preserved["card_spec_json"]).isEqualTo("{\"preset\":\"minimal_exotic\"}")
        assertThat(doc.preserved["home_section_prefs"]).isEqualTo("[{\"key\":\"a:b\"}]")
    }

    @Test
    fun `migration instantane vide egale defauts effectifs`() {
        val resolved = UiConfigResolver.resolve(UiConfigResolver.migrateLegacy(emptyMap()))
        assertThat(resolved).isEqualTo(
            UiConfigResolver.resolve(UiProfileDocument()).copy(
                params = resolved.params,
                preserved = resolved.preserved,
            ),
        )
        assertThat(resolved.navbar).isEqualTo("reference")
        assertThat(resolved.background).isEqualTo("liquid")
    }

    @Test
    fun `fond deduit banniere puis uni`() {
        val banner = UiConfigResolver.migrateLegacy(
            mapOf("glass_bg_follow_banner" to true, "liquid_glass" to 70),
        )
        assertThat(UiConfigResolver.resolve(banner).background).isEqualTo("banner")
        val plain = UiConfigResolver.migrateLegacy(
            mapOf("style_interface" to "minimal", "liquid_glass" to 70),
        )
        assertThat(UiConfigResolver.resolve(plain).background).isEqualTo("plain")
    }

    @Test
    fun `mergeLegacy conserve le preset de base et suit le legacy`() {
        val applied = UiConfigResolver.applyPreset(
            UiProfileDocument(),
            UiPresets.byId(UiPresets.DEFAULT_ID)!!,
        )
        val merged = UiConfigResolver.mergeLegacy(
            applied,
            mapOf("card_style" to "list", "nav_bar_style" to "reference"),
        )
        assertThat(merged.basePresetId).isEqualTo(UiPresets.DEFAULT_ID)
        val resolved = UiConfigResolver.resolve(merged)
        assertThat(resolved.card).isEqualTo("dense_library")
        assertThat(resolved.isCustomized).isTrue()
        assertThat(resolved.deviations.map { it.familyId }).containsExactly("card")
    }

    @Test
    fun `miroir legacy type et sans les cles interdites`() {
        val doc = UiConfigResolver.migrateLegacy(
            mapOf<String, Any?>(
                "card_style" to "exotic",
                "enable_animation" to false,
                "bg_image_uri" to "content://media/1",
                "glass_bg_follow_banner" to true,
                "tab_order" to listOf("home", "search"),
                "palette" to "mer",
                "accent" to "lagon",
                "theme_mode" to 2,
                "bar_tabs" to setOf("home", "search"),
                "hidden_player_buttons" to setOf("sync_bar", "quick_fit"),
                "player_progress_thickness" to 9,
                "player_hud_opacity" to 0.6f,
                "card_spec_json" to "{}",
            ),
        )
        val mirror = UiConfigResolver.legacyMirrorValues(UiConfigResolver.resolve(doc))
        assertThat(mirror["card_style"]).isEqualTo("exotic")
        assertThat(mirror["enable_animation"]).isEqualTo(false)
        assertThat(mirror["bar_tabs"]).isEqualTo(setOf("home", "search"))
        assertThat(mirror["hidden_player_buttons"]).isEqualTo(setOf("sync_bar", "quick_fit"))
        assertThat(mirror["player_progress_thickness"]).isEqualTo(9)
        assertThat(mirror["player_hud_opacity"]).isEqualTo(0.6f)
        assertThat(mirror["card_spec_json"]).isEqualTo("{}")
        // Jamais miroirs : image utilisateur et theme. tab_order est
        // miroir depuis la tranche 2, normalise complet.
        assertThat(mirror).doesNotContainKey("bg_image_uri")
        assertThat(mirror["tab_order"]).isEqualTo(
            UiConfigResolver.normalizeTabOrder(listOf("home", "search")),
        )
        assertThat(mirror).doesNotContainKey("palette")
        assertThat(mirror).doesNotContainKey("accent")
        assertThat(mirror).doesNotContainKey("theme_mode")
        // Le suivi de banniere vient du parametre migre, pas de la
        // variante image qui le masque temporairement.
        assertThat(mirror["glass_bg_follow_banner"]).isEqualTo(true)
    }

    @Test
    fun `aller retour migration miroir migration stable`() {
        val snapshot = mapOf<String, Any?>(
            "style_interface" to "minimal",
            "nav_bar_style" to "classic",
            "carousel_style" to "portrait",
            "card_style" to "cover",
            "history_card_style" to "regular",
            "section_skin_details" to "ambiance",
            "section_skin_library" to "shelf",
            "player_theme" to "cinema",
            "enable_animation" to true,
            "font_id" to "outfit",
            "liquid_glass" to 0,
            "bar_tabs" to setOf("home", "explore"),
            "hidden_player_buttons" to setOf("customize"),
        )
        val first = UiConfigResolver.resolve(UiConfigResolver.migrateLegacy(snapshot))
        val mirror = UiConfigResolver.legacyMirrorValues(first)
        val second = UiConfigResolver.resolve(UiConfigResolver.migrateLegacy(mirror))
        assertThat(second.choices).isEqualTo(first.choices)
    }
}
