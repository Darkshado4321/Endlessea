package dev.endlesssea.app.ui.config

/**
 * §es-022 — preset d'interface : un **bundle de choix** melangeable axe
 * par axe, pas un theme monolithique. Appliquer un preset puis changer un
 * seul axe donne « personnalise » (ecart detecte par [UiConfigResolver])
 * sans perdre le reste.
 *
 * Regles :
 *  - variantes rendues par l'application (tranche 1 : variantes 2.0.29 ;
 *    tranche 2 : variantes P2 des familles home/explore/search/downloads
 *    et extensions carousel/background/navbar/card/details/library/
 *    surface, composees de facon coherente par preset) ;
 *  - aucun asset, aucun code, aucun texte repris d'ailleurs : les
 *    noms sont neutres et décrivent le style ou la fonction, aucun
 *    nom d'autre application n'est visible dans l'interface, la
 *    composition est originale (tranche 14, chantier G) ;
 *  - les axes non specifies (typographie, mouvement, parametres fins,
 *    fond du preset par defaut) heritent de l'etat courant : appliquer
 *    un preset ne detruit ni la police ni les outils du lecteur. Les
 *    presets qui specifies un fond remplacent la variante de fond, mais
 *    jamais l'image choisie par l'utilisateur (URI legacy intacte,
 *    reselectable) ;
 *  - anime, films et series uniquement : seules des idees d'interface
 *    generales sont reprises des references.
 */
data class UiPreset(
    val id: String,
    val name: String,
    val description: String = "",
    /** famille -> variante. Epars : l'absence = heriter de l'etat courant. */
    val choices: Map<String, String> = emptyMap(),
    val params: Map<String, Map<String, String>> = emptyMap(),
)

object UiPresets {

    const val DEFAULT_ID = "builtin:endless-sea"

    val all: List<UiPreset> = listOf(
        UiPreset(
            id = DEFAULT_ID,
            name = "Endless Sea",
            description = "Cinémathèque calme : contenu en avant, navigation discrète et surfaces nettes.",
            choices = mapOf(
                "surface" to "minimal", "navbar" to "reference",
                "carousel" to "cinematic", "card" to "portrait",
                "history" to "regular", "details" to "bleed",
                "library" to "shelf", "player" to "epure",
                "home" to "standard", "explore" to "rows_by_source", "search" to "grouped", "downloads" to "dense_list",
            ),
        ),
        UiPreset(
            id = "builtin:atelier-anizen",
            name = "Atelier net",
            description = "Surfaces nettes, fiche a banniere, lecteur epure et disposition editable.",
            choices = mapOf(
                "surface" to "epure_m3", "navbar" to "docked_m3",
                "carousel" to "minimal", "card" to "m3_expressive",
                "history" to "regular", "details" to "banniere",
                "library" to "folders", "player" to "epure",
                "background" to "profile_gradient", "home" to "minimal", "explore" to "dense_grid", "search" to "grid", "downloads" to "dense_list",
            ),
        ),
        UiPreset(
            id = "builtin:cinema-zangetsu",
            name = "Cinéma bannière",
            description = "Banniere cinématique bord à bord, barre flottante orbe, historique en verre depoli.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "reference",
                "carousel" to "spotlight", "card" to "modern",
                "history" to "frosted", "details" to "bleed",
                "library" to "shelf", "player" to "cinema",
                "background" to "cover_halo", "home" to "cinematic", "explore" to "rows_by_source", "search" to "rows_by_source", "downloads" to "grouped_season",
            ),
        ),
        UiPreset(
            id = "builtin:board-nuvio",
            name = "Tableau collections",
            description = "Grande banniere cinématique pleine largeur, collections en vitrine, verre liquide.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "reference",
                "carousel" to "cinematic", "card" to "modern",
                "history" to "resume_rich", "details" to "framed_halo",
                "library" to "folders", "player" to "cinema",
                "background" to "mesh", "home" to "board", "explore" to "rows_by_source", "search" to "grouped", "downloads" to "grouped_title",
            ),
        ),
        UiPreset(
            id = "builtin:dense-cloudstream",
            name = "Dense panorama",
            description = "Bandeau panorama large arrondi, navigation sobre, cartes en liste dense.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "classic",
                "carousel" to "panorama", "card" to "list",
                "history" to "regular", "details" to "classic",
                "library" to "list", "player" to "cinema",
                "background" to "plain", "home" to "compact", "explore" to "list", "search" to "list", "downloads" to "dense_list",
            ),
        ),
        UiPreset(
            id = "builtin:board-stremio",
            name = "Tableau reprise",
            description = "Reprendre d'abord, surfaces calmes, lecteur epure.",
            choices = mapOf(
                "surface" to "minimal", "navbar" to "top_bar",
                "carousel" to "landscape", "card" to "poster_meta",
                "history" to "resume_rich", "details" to "no_background",
                "library" to "dense_grid", "player" to "epure",
                "home" to "board", "explore" to "grid", "search" to "grouped", "downloads" to "grouped_title",
            ),
        ),
        UiPreset(
            id = "builtin:bibliotheque-aniyomi",
            name = "Bibliothèque dense",
            description = "Bibliotheque et categories d'abord, cartes denses, theme sobre.",
            choices = mapOf(
                "surface" to "epure_m3", "navbar" to "rail",
                "carousel" to "portrait", "card" to "dense_library",
                "history" to "regular", "details" to "classic",
                "library" to "dense_grid", "player" to "cinema",
                "home" to "compact", "explore" to "dense_grid", "search" to "list", "downloads" to "grouped_season",
            ),
        ),
        UiPreset(
            id = "builtin:carrousel-anyme-x",
            name = "Carrousel affiches",
            description = "Carrousels d'affiches, cartes vitrine, barre flottante en verre.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "liquid_glass",
                "carousel" to "affiches", "card" to "poster_meta",
                "history" to "frosted", "details" to "ambiance",
                "library" to "folders", "player" to "cinema",
                "background" to "aurora", "home" to "cinematic", "explore" to "dense_grid", "search" to "grid", "downloads" to "cards",
            ),
        ),
        UiPreset(
            id = "builtin:verre-dartotsu",
            name = "Verre affiches",
            description = "Cartes vitrine epurees, verre partout, lecteur epure.",
            choices = mapOf(
                "surface" to "glass", "navbar" to "liquid_glass",
                "carousel" to "affiches", "card" to "glass",
                "history" to "frosted", "details" to "framed_halo",
                "library" to "shelf", "player" to "epure",
                "background" to "cover_halo", "home" to "minimal", "explore" to "grid", "search" to "grouped", "downloads" to "cards",
            ),
        ),
        UiPreset(
            id = "builtin:fiche-kotatsu",
            name = "Fiche bannière sombre",
            description = "Fiche a banniere nette, surfaces nettes, lecteur epure.",
            choices = mapOf(
                "surface" to "amoled", "navbar" to "docked_m3",
                "carousel" to "classic", "card" to "portrait",
                "history" to "minimal_text", "details" to "bleed",
                "library" to "list", "player" to "epure",
                "background" to "amoled", "home" to "standard", "explore" to "list", "search" to "grouped", "downloads" to "dense_list",
            ),
        ),
        UiPreset(
            id = "builtin:expressif-dropsauce",
            name = "Expressif aurore",
            description = "Surfaces expressives, grandes affiches, historique immersif.",
            choices = mapOf(
                "surface" to "m3_expressive", "navbar" to "orb_pill",
                "carousel" to "cinematic", "card" to "m3_expressive",
                "history" to "poster_progress", "details" to "framed_halo",
                "library" to "folders", "player" to "cinema",
                "background" to "aurora", "home" to "cinematic", "explore" to "dense_grid", "search" to "grid", "downloads" to "grouped_title",
            ),
        ),
        // §13-E : compositions « matériaux » originales (verre, néon,
        // lisible, TV). Aperçu avant/après par la galerie existante.
        UiPreset(
            id = "builtin:liquide-aurora",
            name = "Liquide Aurora",
            description = "Verre liquide sur fond aurora, cartes vitrine, historique dépoli.",
            choices = mapOf(
                "surface" to "glass", "navbar" to "liquid_glass",
                "carousel" to "cinematic", "card" to "glass",
                "history" to "frosted", "details" to "framed_halo",
                "library" to "shelf", "player" to "liquide_verre",
                "background" to "aurora", "home" to "cinematic", "explore" to "grid", "search" to "grouped", "downloads" to "cards",
            ),
        ),
        UiPreset(
            id = "builtin:neon-nuit",
            name = "Néon Nuit",
            description = "Fond sombre à halo, liserés lumineux, grandes affiches.",
            choices = mapOf(
                "surface" to "amoled", "navbar" to "orb_pill",
                "carousel" to "cinematic", "card" to "poster_meta",
                "history" to "poster_progress", "details" to "bleed",
                "library" to "dense_grid", "player" to "cinema",
                "background" to "cover_halo", "home" to "cinematic", "explore" to "dense_grid", "search" to "grid", "downloads" to "grouped_title",
            ),
        ),
        UiPreset(
            id = "builtin:lisible-calme",
            name = "Lisible Calme",
            description = "Surfaces nettes presque opaques, texte d'abord, peu d'effets.",
            choices = mapOf(
                "surface" to "minimal", "navbar" to "docked_m3",
                "carousel" to "minimal", "card" to "list",
                "history" to "minimal_text", "details" to "no_background",
                "library" to "list", "player" to "epure",
                "background" to "plain", "home" to "minimal", "explore" to "list", "search" to "list", "downloads" to "dense_list",
                "motion" to "disabled",
            ),
        ),
        UiPreset(
            id = "builtin:salon-tv",
            name = "Salon TV",
            description = "Grandes cartes, lecteur pensé pour la télécommande, fond calme.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "rail",
                "carousel" to "landscape", "card" to "landscape_rich",
                "history" to "resume_rich", "details" to "ambiance",
                "library" to "shelf", "player" to "tv_focus",
                "background" to "mesh", "home" to "board", "explore" to "grid", "search" to "grouped", "downloads" to "cards",
            ),
        ),

        // Tranche 14 (chantier G) : compositions neutres utilisant les
        // nouvelles variantes fiche/carrousel/accueil et leurs params
        // mélangeables (réellement lus par les rendus).
        UiPreset(
            id = "builtin:affiche-riche",
            name = "Affiche riche",
            description = "Fiche à grande affiche et métadonnées, projecteur à la une, rangées éditoriales.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "liquid_glass",
                "carousel" to "spotlight", "card" to "poster_meta",
                "history" to "resume_rich", "details" to "poster_rich",
                "library" to "shelf", "player" to "cinema",
                "background" to "cover_halo", "home" to "editorial_home",
                "explore" to "grid", "search" to "grouped", "downloads" to "cards",
            ),
            params = mapOf(
                "details" to mapOf(
                    "similar_style" to "card_row",
                    "anti_spoiler_episodes" to "titles",
                ),
                "carousel" to mapOf(
                    "auto_delay_s" to "8", "pause_button" to "on",
                ),
                "home" to mapOf("row_style" to "editorial_row"),
            ),
        ),
        UiPreset(
            id = "builtin:onglets-apercu",
            name = "Onglets aperçu",
            description = "Fiche à onglets Aperçu / Épisodes, étagère d'affiches, accueil personnel.",
            choices = mapOf(
                "surface" to "epure_m3", "navbar" to "docked_m3",
                "carousel" to "shelf", "card" to "portrait",
                "history" to "regular", "details" to "tabs_overview",
                "library" to "folders", "player" to "epure",
                "home" to "personal", "explore" to "grid",
                "search" to "grouped", "downloads" to "dense_list",
            ),
            params = mapOf(
                "details" to mapOf("cast_style" to "grid"),
                "home" to mapOf("row_style" to "shelf_row"),
            ),
        ),
        UiPreset(
            id = "builtin:cinematique-titre",
            name = "Cinématique titre",
            description = "Titre en très grand sur bannière, hero TV, accueil salon.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "rail",
                "carousel" to "hero_tv", "card" to "landscape_rich",
                "history" to "resume_rich", "details" to "cinematic_logo",
                "library" to "shelf", "player" to "tv_focus",
                "background" to "mesh", "home" to "tv_home",
                "explore" to "rows_by_source", "search" to "grouped",
                "downloads" to "cards",
            ),
            params = mapOf(
                "carousel" to mapOf("auto_delay_s" to "10"),
                "home" to mapOf("row_style" to "landscape_row"),
            ),
        ),
        UiPreset(
            id = "builtin:editorial-calme",
            name = "Éditorial calme",
            description = "Fiche magazine, hero ambiant lent, très peu de blocs.",
            choices = mapOf(
                "surface" to "minimal", "navbar" to "docked_m3",
                "carousel" to "ambient", "card" to "poster_meta",
                "history" to "minimal_text", "details" to "editorial",
                "library" to "list", "player" to "epure",
                "background" to "plain", "home" to "calm",
                "explore" to "list", "search" to "list",
                "downloads" to "dense_list",
            ),
            params = mapOf(
                "carousel" to mapOf("auto_delay_s" to "12"),
                "home" to mapOf("section_spacing" to "20"),
            ),
        ),
        UiPreset(
            id = "builtin:compacte-liste",
            name = "Compacte liste",
            description = "Fiche compacte en liste, file à suivre, mur dense.",
            choices = mapOf(
                "surface" to "compact", "navbar" to "drawer",
                "carousel" to "queue_next", "card" to "dense_library",
                "history" to "compact_line", "details" to "compact_list",
                "library" to "dense_grid", "player" to "cinema",
                "background" to "plain", "home" to "dense_wall",
                "explore" to "dense_grid", "search" to "list",
                "downloads" to "dense_list",
            ),
            params = mapOf(
                "details" to mapOf("episode_density" to "compact"),
                "home" to mapOf("row_style" to "dense_list"),
            ),
        ),
        UiPreset(
            id = "builtin:carte-verre",
            name = "Carte verre",
            description = "Fiche en carte verre sur fond flouté, mosaïque découverte.",
            choices = mapOf(
                "surface" to "glass", "navbar" to "liquid_glass",
                "carousel" to "mosaic", "card" to "glass",
                "history" to "frosted", "details" to "glass_card",
                "library" to "shelf", "player" to "liquide_verre",
                "background" to "aurora", "home" to "discovery",
                "explore" to "grid", "search" to "grid",
                "downloads" to "cards",
            ),
            params = mapOf(
                "details" to mapOf("action_style" to "glass"),
            ),
        ),
        UiPreset(
            id = "builtin:relations-episodes",
            name = "Relations et épisodes",
            description = "Relations d'abord sur la fiche, classement éditorial à l'accueil.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "reference",
                "carousel" to "editorial_top", "card" to "landscape_rich",
                "history" to "poster_progress", "details" to "relations_first",
                "library" to "shelf", "player" to "cinema",
                "home" to "standard", "explore" to "rows_by_source",
                "search" to "grouped", "downloads" to "grouped_title",
            ),
            params = mapOf(
                "details" to mapOf("similar_style" to "ranked"),
                "home" to mapOf("row_style" to "ranked_row"),
            ),
        ),
        UiPreset(
            id = "builtin:episodes-dabord",
            name = "Épisodes d'abord",
            description = "Épisodes juste après les actions, reprendre à la une.",
            choices = mapOf(
                "surface" to "epure_m3", "navbar" to "reference",
                "carousel" to "resume_next", "card" to "portrait",
                "history" to "resume_rich", "details" to "episodes_first",
                "library" to "folders", "player" to "cinema",
                "home" to "personal", "explore" to "grid",
                "search" to "grouped", "downloads" to "grouped_season",
            ),
            params = mapOf(
                "details" to mapOf("anti_spoiler_episodes" to "full"),
                "carousel" to mapOf("hero_source" to "recent"),
            ),
        ),
        UiPreset(
            id = "builtin:bibliotheque-sobre",
            name = "Bibliothèque sobre",
            description = "Aucun hero, étagères de collections, fiche sans fond.",
            choices = mapOf(
                "surface" to "minimal", "navbar" to "rail",
                "carousel" to "none", "card" to "dense_library",
                "history" to "regular", "details" to "library_sober",
                "library" to "dense_grid", "player" to "epure",
                "background" to "plain", "home" to "library_first",
                "explore" to "dense_grid", "search" to "list",
                "downloads" to "dense_list",
            ),
            params = mapOf(
                "home" to mapOf("row_style" to "shelf_row"),
            ),
        ),
        UiPreset(
            id = "builtin:programme-jour",
            name = "Programme du jour",
            description = "Sorties du jour et calendrier d'abord, galerie sur la fiche.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "orb_pill",
                "carousel" to "calendar_day", "card" to "m3_expressive",
                "history" to "poster_progress", "details" to "gallery",
                "library" to "shelf", "player" to "cinema",
                "background" to "mesh", "home" to "agenda",
                "explore" to "grid", "search" to "grouped",
                "downloads" to "cards",
            ),
            params = mapOf(
                "details" to mapOf("similar_style" to "grid"),
                "carousel" to mapOf("badge_style" to "language"),
            ),
        ),
        UiPreset(
            id = "builtin:univers-genres",
            name = "Univers par genre",
            description = "Grandes cartes par genre, collections en mosaïque, deux blocs sur la fiche.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "liquid_glass",
                "carousel" to "genre_hubs", "card" to "poster_meta",
                "history" to "frosted", "details" to "two_blocks",
                "library" to "folders", "player" to "cinema",
                "background" to "aurora", "home" to "board",
                "explore" to "rows_by_source", "search" to "grouped",
                "downloads" to "cards",
            ),
            params = mapOf(
                "home" to mapOf("row_style" to "collection_cards"),
            ),
        ),
        UiPreset(
            id = "builtin:panneau-lateral",
            name = "Panneau latéral",
            description = "Infos en panneau sur grand écran, panorama et recherches épinglées.",
            choices = mapOf(
                "surface" to "epure_m3", "navbar" to "top_bar",
                "carousel" to "panorama", "card" to "landscape_rich",
                "history" to "resume_rich", "details" to "side_panel",
                "library" to "tabs", "player" to "epure",
                "home" to "standard", "explore" to "rows_by_source",
                "search" to "rows_by_source", "downloads" to "grouped_title",
            ),
            params = mapOf(
                "carousel" to mapOf(
                    "hero_source" to "saved_search",
                    "indicator_style" to "bar",
                ),
            ),
        ),
        UiPreset(
            id = "builtin:arvio",
            name = "Arvio",
            description = "Bannière hero ambiante en grand, cartes modernes, barre flottante, ambiance cinéma.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "reference",
                "carousel" to "cinematic", "card" to "modern",
                "history" to "frosted", "details" to "bleed",
                "library" to "shelf", "player" to "cinema",
                "background" to "cover_halo", "home" to "cinematic", "explore" to "rows_by_source", "search" to "grouped", "downloads" to "grouped_title",
            ),
        ),
        UiPreset(
            id = "builtin:sozo",
            name = "Sozo",
            description = "Hero panorama large, cartes en liste dense, navigation sobre, ambiance plaine.",
            choices = mapOf(
                "surface" to "endless_sea", "navbar" to "classic",
                "carousel" to "panorama", "card" to "list",
                "history" to "regular", "details" to "classic",
                "library" to "list", "player" to "cinema",
                "background" to "plain", "home" to "compact", "explore" to "list", "search" to "list", "downloads" to "dense_list",
            ),
        ),
    )

    fun byId(id: String?): UiPreset? = all.firstOrNull { it.id == id }
}

/**
 * §es-022 — resolut le preset d'interface actif a partir de la config courante.
 *
 * Un preset est « actif » si tous ses axes explicites correspondent a la
 * config courante. Sinon (ecart sur un seul axe) -> « personnalise » : la config
 * est une composition libre, aucun preset ne la decrit entierement.
 */
object UiConfigResolver {

    /** Axes compares pour la detection. */
    private fun axisKey(axis: String): String? = when (axis) {
        "surface", "interfaceStyle" -> "interfaceStyle"
        "navbar", "navBarStyle" -> "navbar"
        "carousel" -> "carousel"
        "card" -> "card"
        "history" -> "history"
        "player" -> "player"
        else -> null
    }

    private fun normalizeValue(axis: String, value: String): String = when (axis) {
        "surface", "interfaceStyle" -> when (value) {
            "epure_m3", "minimal" -> value
            else -> "endless_sea"
        }
        else -> value
    }

    private fun normalizeCurrent(current: Map<String, String>): Map<String, String> {
        val out = mutableMapOf<String, String>()
        current.forEach { (k, v) ->
            out[k] = when (k) {
                "interfaceStyle", "surface" -> normalizeValue("surface", v)
                else -> v
            }
        }
        return out
    }

    /** @return le preset correspondant, ou null si la config est « personnalise ». */
    fun resolveActive(current: Map<String, String>): UiPreset? {
        val normalized = normalizeCurrent(current)
        for (preset in UiPresets.all) {
            val matches = preset.choices.all { (axis, value) ->
                val key = axisKey(axis) ?: return@all false
                normalized[key] == normalizeValue(axis, value)
            }
            if (matches) return preset
        }
        return null
    }

    /** true si la config courante ne correspond a aucun preset -> personnalisee. */
    fun isPersonalized(current: Map<String, String>): Boolean = resolveActive(current) == null
}

