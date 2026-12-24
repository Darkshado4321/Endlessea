package dev.endlesssea.app.ui.config

import dev.endlesssea.app.ui.styles.StyleFamilies
import dev.endlesssea.app.ui.styles.StyleRegistry

/**
 * §es-020/021/022 — resolution **pure** du modele composable, migration
 * depuis les cles 2.0.29 et calcul du miroir legacy. Aucune dependance
 * Android, aucun acces preferences : les entrees sont des [Map] et les
 * sorties des valeurs, donc tout est testable en unitaire pur.
 *
 * Couches de resolution, de la plus faible a la plus forte :
 * `defauts effectifs des familles` -> `preset de base` -> `surcharges du
 * document`. Chaque couche est eparse. Une variante inconnue (document
 * importe d'une version future, reglage corrompu) retombe **par famille**
 * sur le defaut effectif via [StyleRegistry.normalize] et ses alias ;
 * une famille inconnue est ignoree a la resolution mais conservee dans le
 * document persiste.
 *
 * Migration : [migrateLegacy] lit un instantane des cles legacy
 * (`Map<String, Any?>`, cle = cle de preference 2.0.29) et produit un
 * document dont la resolution reproduit exactement l'etat courant —
 * aucun reglage perdu, aucun changement visuel. [legacyMirrorValues]
 * fait le chemin inverse : les valeurs a reecrire dans les anciennes
 * cles pour que le rollback vers 2.0.29 retrouve l'interface choisie.
 * L'ecriture effective passe par [LegacyUiMirror] (setters publics
 * existants), jamais par un acces direct aux preferences ici.
 */
object UiConfigResolver {

    /**
     * Defauts **effectifs** quand ils different du defaut du registre.
     *
     * `navbar`: le registre declare `classic` mais AppPrefs initialise
     * `nav_bar_style` a `reference` — c'est `reference` que voit un
     * utilisateur 2.0.29 sans choix explicite. Le repli invisible doit
     * donc etre `reference` tant que l'alignement registre/AppPrefs
     * (tranche navbar) n'a pas tranche. Changer cette ligne changerait
     * l'interface sans que l'utilisateur l'ait demande.
     */
    private val EFFECTIVE_DEFAULT_OVERRIDES = mapOf("navbar" to "reference")

    fun effectiveDefault(family: StyleRegistry): String =
        EFFECTIVE_DEFAULT_OVERRIDES[family.familyId] ?: family.defaultId

    /** Normalise une variante, repli sur le defaut effectif de la famille. */
    fun normalize(family: StyleRegistry, stored: String?): String {
        val raw = stored?.trim().orEmpty()
        if (raw.isEmpty()) return effectiveDefault(family)
        val normalized = family.normalize(raw)
        // normalize retombe sur defaultId pour l'inconnu ; si ce defaut
        // n'est pas le defaut effectif, l'inconnu doit suivre l'effectif.
        val known = family.ids.contains(raw) || normalized != family.defaultId ||
            raw == family.defaultId
        return if (known) normalized else effectiveDefault(family)
    }

    fun resolve(
        document: UiProfileDocument,
        presets: List<UiPreset> = UiPresets.all,
    ): ResolvedUiConfig {
        val preset = presets.firstOrNull { it.id == document.basePresetId }
        val choices = LinkedHashMap<String, String>()
        for (family in StyleFamilies.all) {
            val layered = document.choices[family.familyId]
                ?: preset?.choices?.get(family.familyId)
            choices[family.familyId] = normalize(family, layered)
        }
        val params = LinkedHashMap<String, Map<String, String>>()
        val families = (preset?.params?.keys.orEmpty() + document.params.keys)
        for (familyId in families) {
            val merged = LinkedHashMap<String, String>()
            preset?.params?.get(familyId)?.let { merged.putAll(it) }
            document.params[familyId]?.let { merged.putAll(it) }
            if (merged.isNotEmpty()) params[familyId] = merged
        }
        val resolved = ResolvedUiConfig(
            choices = choices,
            params = params,
            preserved = document.preserved,
            basePresetId = document.basePresetId,
        )
        return if (preset == null) {
            resolved
        } else {
            resolved.copy(deviations = deviationsFrom(resolved, preset))
        }
    }

    /**
     * Ecarts entre une config resolue et un preset : un par axe que le
     * preset specifies et dont la variante courante differe (variante du
     * preset normalisee, donc un preset futur inconnu ne cree pas de faux
     * ecart). Les axes non specifies par le preset ne comptent pas.
     */
    fun deviationsFrom(resolved: ResolvedUiConfig, preset: UiPreset): List<UiDeviation> =
        preset.choices.entries.mapNotNull { (familyId, variant) ->
            val family = StyleFamilies.byId(familyId) ?: return@mapNotNull null
            val expected = normalize(family, variant)
            val current = resolved.choices[familyId] ?: return@mapNotNull null
            if (current == expected) {
                null
            } else {
                UiDeviation(familyId = familyId, presetVariant = expected, currentVariant = current)
            }
        }.sortedBy { it.familyId }

    /** Applique tout un preset : ses axes ecrasent, le reste est conserve. */
    fun applyPreset(document: UiProfileDocument, preset: UiPreset): UiProfileDocument {
        val params = LinkedHashMap<String, Map<String, String>>()
        (document.params.keys + preset.params.keys).forEach { familyId ->
            val merged = LinkedHashMap<String, String>()
            document.params[familyId]?.let { merged.putAll(it) }
            preset.params[familyId]?.let { merged.putAll(it) }
            if (merged.isNotEmpty()) params[familyId] = merged
        }
        return document.copy(
            basePresetId = preset.id,
            choices = document.choices + preset.choices,
            params = params,
        )
    }

    /**
     * Applique un seul axe d'un preset, sans changer le preset de base :
     * l'ecart eventuel au preset de base reste donc visible et honnete.
     * Rend le document inchange si le preset ne specifies pas cet axe.
     */
    fun applyAxis(
        document: UiProfileDocument,
        preset: UiPreset,
        familyId: String,
    ): UiProfileDocument {
        val variant = preset.choices[familyId] ?: return document
        var next = document.withChoice(familyId, variant)
        preset.params[familyId]?.forEach { (k, v) -> next = next.withParam(familyId, k, v) }
        return next
    }

    // ------------------------------------------------------------------
    // Migration depuis les cles 2.0.29
    // ------------------------------------------------------------------

    /**
     * Construit le document depuis un instantane legacy. Cles lues
     * (toutes optionnelles, types toleres : String/Number/Boolean/
     * Set/List) : `style_interface`, `nav_bar_style`, `carousel_style`,
     * `card_style`, `history_card_style`, `section_skin_details`,
     * `section_skin_library`, `player_theme`, `enable_animation`,
     * `font_id`, `bg_image_uri`, `glass_bg_follow_banner`, `liquid_glass`
     * et les parametres listes dans [PARAM_KEYS], plus les charges
     * opaques `card_spec_json` et `home_section_prefs`.
     *
     * `basePresetId` reste `null`: on ne pretend pas savoir de quel
     * preset vient l'etat migre. L'image de fond n'est pas copiee, seule
     * sa presence est notee.
     */
    fun migrateLegacy(snapshot: Map<String, Any?>): UiProfileDocument {
        fun str(key: String): String? = (snapshot[key] as? String)?.trim()?.ifBlank { null }
        fun bool(key: String): Boolean? = when (val v = snapshot[key]) {
            is Boolean -> v
            is String -> v.toBooleanStrictOrNull()
            else -> null
        }
        fun num(key: String): Double? = when (val v = snapshot[key]) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }

        val surface = normalize(StyleFamilies.SURFACE, str("style_interface"))
        val background = when {
            str("bg_image_uri") != null -> "image"
            bool("glass_bg_follow_banner") == true -> "banner"
            // Liquide seulement si le verre liquide est actif sur la
            // surface Endless Sea, comme le rendu de MainActivity.
            (num("liquid_glass") ?: 70.0) > 0.0 && surface == "endless_sea" -> "liquid"
            else -> "plain"
        }
        val choices = linkedMapOf(
            "surface" to surface,
            "background" to background,
            "navbar" to normalize(StyleFamilies.NAVBAR, str("nav_bar_style")),
            "carousel" to normalize(StyleFamilies.CAROUSEL, str("carousel_style")),
            "card" to normalize(StyleFamilies.CARDS, str("card_style")),
            "history" to normalize(StyleFamilies.HISTORY, str("history_card_style")),
            "details" to normalize(StyleFamilies.DETAILS, str("section_skin_details")),
            "library" to normalize(StyleFamilies.LIBRARY, str("section_skin_library")),
            "player" to normalize(StyleFamilies.PLAYER, str("player_theme")),
            "motion" to if (bool("enable_animation") == false) "disabled" else "enabled",
            "typography" to normalize(StyleFamilies.TYPOGRAPHY, str("font_id")),
        )

        val params = LinkedHashMap<String, Map<String, String>>()
        for ((familyId, keys) in PARAM_KEYS) {
            val values = LinkedHashMap<String, String>()
            for (key in keys) {
                val raw = snapshot[key] ?: continue
                values[key] = encodeParam(raw) ?: continue
            }
            if (values.isNotEmpty()) params[familyId] = values
        }
        // tab_order normalise complet des la migration (routes connues,
        // dedup, manquantes en fin) : le miroir peut le reecrire tel quel.
        params["navbar"]?.let { navbarParams ->
            navbarParams["tab_order"]?.let { raw ->
                val normalized = normalizeTabOrder(raw.split(','))
                params["navbar"] = navbarParams + ("tab_order" to normalized.joinToString(","))
            }
        }
        // Presence de l'image de fond, jamais son URI.
        val bgParams = LinkedHashMap(params["background"].orEmpty())
        bgParams["bg_image_present"] = (str("bg_image_uri") != null).toString()
        params["background"] = bgParams

        val preserved = LinkedHashMap<String, String>()
        for (key in PRESERVED_KEYS) {
            (snapshot[key] as? String)?.let { preserved[key] = it }
        }

        return UiProfileDocument(
            id = "user:current",
            basePresetId = null,
            choices = choices,
            params = params,
            preserved = preserved,
        )
    }

    /**
     * Rafraichit un document depuis l'etat legacy courant (les anciens
     * ecrans de reglage restent la source visible en tranche 1) en
     * conservant identite, nom et preset de base : l'ecart au preset
     * reflete ainsi aussi les changements faits hors galerie.
     */
    fun mergeLegacy(document: UiProfileDocument, snapshot: Map<String, Any?>): UiProfileDocument {
        val migrated = migrateLegacy(snapshot)
        // Tranche 2 : le legacy ne sait pas representer toutes les
        // variantes (setters a liste fermee : surface/details/library,
        // relecture card via migrateCardStyle, fond deduit, familles
        // home/explore/search/downloads sans cle legacy). Ecraser le
        // document par l'instantane legacy effacerait ces choix a chaque
        // refreshFromLegacy. Regle : si le choix du document est une
        // variante connue non representable et que le legacy affiche
        // exactement sa coercion, le document gagne ; si le legacy
        // affiche autre chose, l'utilisateur a change via l'ancien
        // ecran et le legacy gagne.
        val choices = LinkedHashMap<String, String>()
        for (family in StyleFamilies.all) {
            val docChoice = document.choices[family.familyId]
            val migratedChoice = migrated.choices[family.familyId]
            val normalizedDoc = docChoice?.let { normalize(family, it) }
            val coercion = LEGACY_COERCIONS[family.familyId]
            when {
                migratedChoice == null -> docChoice?.let { choices[family.familyId] = it }
                normalizedDoc != null && coercion != null &&
                    normalizedDoc in coercion &&
                    (coercion[normalizedDoc] == null ||
                        coercion[normalizedDoc] == migratedChoice) ->
                    choices[family.familyId] = normalizedDoc
                else -> choices[family.familyId] = migratedChoice
            }
        }
        // Familles inconnues du document (version future) : conservees.
        for ((familyId, variant) in document.choices) {
            if (StyleFamilies.byId(familyId) == null) choices[familyId] = variant
        }
        // Parametres : le legacy ecrase ses cles, le reste du document
        // (familles sans cle legacy, parametres futurs) est conserve.
        val params = LinkedHashMap<String, Map<String, String>>()
        for (familyId in document.params.keys + migrated.params.keys) {
            val legacyKeys = PARAM_KEYS[familyId].orEmpty().toSet()
            val merged = LinkedHashMap<String, String>()
            document.params[familyId]?.forEach { (k, v) ->
                if (k !in legacyKeys) merged[k] = v
            }
            migrated.params[familyId]?.let { merged.putAll(it) }
            if (merged.isNotEmpty()) params[familyId] = merged
        }
        val preserved = LinkedHashMap<String, String>()
        document.preserved.forEach { (k, v) ->
            if (k !in PRESERVED_KEYS) preserved[k] = v
        }
        preserved.putAll(migrated.preserved)
        return document.copy(choices = choices, params = params, preserved = preserved)
    }

    /**
     * Variantes tranche 2 que les cles legacy ne savent pas representer,
     * famille -> (variante -> valeur legacy affichee apres coercion).
     * `null` = aucune deduction legacy fiable (fond) : le document gagne
     * toujours pour ces variantes. Verifie dans AppPrefs/SectionSkins :
     * setInterfaceStyle (3 valeurs), setSectionSkin (SectionSkins),
     * relecture card_style via migrateCardStyle, fond deduit.
     * navbar/carousel/history passent par le registre : representables.
     */
    private val LEGACY_COERCIONS: Map<String, Map<String, String?>> = mapOf(
        "surface" to mapOf(
            "glass" to "endless_sea", "m3_expressive" to "endless_sea",
            "amoled" to "endless_sea", "compact" to "endless_sea",
        ),
        "card" to mapOf(
            "landscape_rich" to "portrait", "dense_library" to "portrait",
            "m3_expressive" to "portrait", "glass" to "portrait",
            "poster_meta" to "portrait",
        ),
        "details" to mapOf(
            "bleed" to "ambiance", "framed_halo" to "ambiance",
            "classic" to "ambiance", "no_background" to "ambiance",
        ),
        "library" to mapOf(
            "dense_grid" to "shelf", "list" to "shelf", "folders" to "shelf",
        ),
        "background" to mapOf(
            "mesh" to null, "cover_halo" to null,
            "profile_gradient" to null, "amoled" to null, "aurora" to null,
        ),
    )

    // ------------------------------------------------------------------
    // Miroir legacy (rollback)
    // ------------------------------------------------------------------

    /**
     * Valeurs a reecrire dans les anciennes cles pour une config resolue.
     * Cle = cle de preference 2.0.29, valeur typee (String/Int/Float/
     * Boolean/Set<String>).
     *
     * Volontairement **absents**:
     *  - `bg_image_uri`: on ne touche jamais a l'image choisie ;
     * `tab_order` est miroir depuis la tranche 2 (setter public valide
     * `AppPrefs.setTabOrder`, ordre normalise complet par
     * [normalizeTabOrder]). Restent volontairement absents :
     *  - `palette` / `accent` / `theme_mode`: propriete du DataStore
     *    theme (tranche theme), le document ne fait que les referencer
     *    en parametres de la famille `theme`.
     *
     * `glass_bg_follow_banner` n'est reecrit que depuis le parametre
     * migre, jamais deduit de la variante de fond : deduire effacerait le
     * reglage quand une image personnalisee masque temporairement la
     * banniere suivie.
     */
    fun legacyMirrorValues(resolved: ResolvedUiConfig): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        out["style_interface"] = resolved.surface
        out["nav_bar_style"] = resolved.navbar
        out["carousel_style"] = resolved.carousel
        out["card_style"] = resolved.card
        out["history_card_style"] = resolved.history
        out["section_skin_details"] = resolved.details
        out["section_skin_library"] = resolved.library
        out["player_theme"] = resolved.player
        out["enable_animation"] = resolved.motion != "disabled"
        out["font_id"] = resolved.typography

        for ((familyId, keys) in PARAM_KEYS) {
            val values = resolved.params[familyId].orEmpty()
            for (key in keys) {
                val raw = values[key] ?: continue
                decodeParam(key, raw)?.let { out[key] = it }
            }
        }
        for (key in PRESERVED_KEYS) {
            resolved.preserved[key]?.let { out[key] = it }
        }
        return out
    }

    /**
     * Routes d'onglets connues, copie de `AppPrefs.ALL_TAB_ROUTES`
     * (le resolver reste pur, sans dependance Android ; un test verrouille
     * l'egalite des deux listes).
     */
    val TAB_ROUTES: List<String> = listOf(
        "home", "explore", "library", "favorites", "forYou", "agenda",
        "statistics", "downloads", "settings", "search",
    )

    /**
     * Normalisation pure de l'ordre des onglets : routes connues
     * seulement, doublons retires (premiere occurrence), routes
     * manquantes ajoutees en fin dans l'ordre canonique. Idempotente,
     * meme semantique que `normalizeTabOrder` d'AppPrefs.
     */
    fun normalizeTabOrder(saved: List<String>): List<String> {
        val kept = saved.map { it.trim() }.filter { it in TAB_ROUTES }.distinct()
        return kept + TAB_ROUTES.filter { it !in kept }
    }

    /** Parametres migres/miroirs, famille -> cles legacy. */
    val PARAM_KEYS: Map<String, List<String>> = linkedMapOf(
        "surface" to listOf(
            "glass_enabled", "glass_overlay", "glass_scrim", "glass_variant",
            "liquid_glass", "accent_glass_link", "bloom_enabled", "grain_enabled",
            "glow_mult", "radius_mult", "blur_mult", "border_strength",
        ),
        "background" to listOf("bg_dim", "bg_blur", "glass_bg_follow_banner"),
        "navbar" to listOf(
            "bar_tabs", "tab_order", "start_tab", "bar_margin", "bar_scale",
            "bar_lift", "bar_wide", "floating_bar", "hide_floating_bar",
            "nav_label_mode", "translucent_nav",
        ),
        "card" to listOf(
            "card_scale", "card_gap", "poster_shape", "season_poster_shape",
            "local_poster_shape", "card_roundness", "card_animation",
        ),
        "player" to listOf(
            "hidden_player_buttons", "player_tool_order",
            "player_progress_thickness", "player_progress_round",
            "seek_thumb", "seek_buffer", "seek_hide_thumb",
            "player_hud_opacity", "player_hud_compact", "player_persistent_hud",
        ),
        // Reference seulement, jamais miroir (voir legacyMirrorValues) :
        // ces cles sont exclues par NOT_MIRRORED ci-dessous.
        "theme" to listOf("palette", "accent", "theme_mode"),
    )

    private val NOT_MIRRORED = setOf("palette", "accent", "theme_mode")

    val PRESERVED_KEYS: List<String> = listOf("card_spec_json", "home_section_prefs")

    private val BOOLEAN_KEYS = setOf(
        "glass_enabled", "accent_glass_link", "bloom_enabled", "grain_enabled",
        "glass_bg_follow_banner", "bar_wide", "floating_bar", "hide_floating_bar",
        "translucent_nav", "card_animation", "player_progress_round",
        "seek_hide_thumb", "player_hud_compact", "player_persistent_hud",
    )
    private val FLOAT_KEYS = setOf(
        "glow_mult", "radius_mult", "blur_mult", "bar_scale", "card_scale",
        "card_roundness", "player_hud_opacity",
    )
    private val INT_KEYS = setOf(
        "glass_overlay", "glass_scrim", "liquid_glass", "bg_dim", "bg_blur",
        "bar_margin", "bar_lift", "card_gap", "player_progress_thickness",
        "border_strength",
        "seek_thumb", "seek_buffer", "theme_mode",
    )
    private val SET_KEYS = setOf("bar_tabs", "hidden_player_buttons")

    private fun encodeParam(raw: Any): String? = when (raw) {
        is String -> raw
        is Boolean -> raw.toString()
        is Float -> raw.toString()
        is Double -> raw.toString()
        is Number -> raw.toString()
        is Set<*> -> raw.filterIsInstance<String>().sorted().joinToString(",")
        is List<*> -> raw.filterIsInstance<String>().joinToString(",")
        else -> null
    }

    private fun decodeParam(key: String, raw: String): Any? {
        if (key in NOT_MIRRORED) return null
        if (key == "tab_order") {
            return normalizeTabOrder(raw.split(','))
        }
        return when {
            key in SET_KEYS ->
                raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            key in BOOLEAN_KEYS -> raw.toBooleanStrictOrNull()
            key in FLOAT_KEYS -> raw.toFloatOrNull()
            key in INT_KEYS -> raw.toIntOrNull()
            else -> raw
        }
    }
}

/** Source d'instantane legacy (lecture des preferences existantes). */
interface LegacyUiSnapshotProvider {
    fun snapshot(): Map<String, Any?>
}

/**
 * Ecriture du miroir legacy. L'implementation reelle passe par les
 * setters publics d'AppPrefs (et le DataStore theme pour la police) ;
 * les tests utilisent un faux qui enregistre les valeurs.
 */
interface LegacyUiMirror {
    fun write(values: Map<String, Any?>)
}
