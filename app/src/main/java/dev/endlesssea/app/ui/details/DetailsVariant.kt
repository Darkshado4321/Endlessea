package dev.endlesssea.app.ui.details

/**
 * §es-053/054 (tranche 2) — variantes de fiche et blocs d'information
 * ordonnables/masquables, en logique pure testable.
 *
 * Variantes : `ambiance` et `banniere` sont les skins legacy existants ;
 * `bleed`, `framed_halo`, `classic` et `no_background` sont nouvelles
 * et changent fond **et** disposition de l'en-tête. Une nouvelle
 * variante ne peut venir que du document UI : sinon le skin legacy fait
 * foi exactement comme avant.
 *
 * Params de la famille `details` (document UI, persistés sans migration
 * Room ni préférence nouvelle) :
 *  - `block_order`: CSV d'identifiants de blocs (voir [BLOCKS]) ;
 *    les blocs absents de la liste gardent leur place relative après
 *    ceux listés, les inconnus sont ignorés, les doublons dédupliqués.
 *  - `block_hidden`: CSV de blocs masqués.
 *  - `episode_density`: `compact|comfortable|spacious`
 *    (défaut `comfortable` = rendu actuel exact).
 *  - `backdrop_blur`: rayon de flou du fond `ambiance`, borné
 *    0..64 dp (défaut 42 = actuel). Aucune nouvelle variante n'ajoute
 *    de flou plein écran permanent.
 *  - `backdrop_alpha`: opacité de l'image de fond `ambiance`, bornée
 *    0.15..0.9 (défaut 0.56 = actuel).
 */
object DetailsVariant {
    val LEGACY: Set<String> = setOf("ambiance", "banniere")
    val NEW: Set<String> = setOf(
        "bleed", "framed_halo", "classic", "no_background",
        // Tranche 14 (chantier G) : variantes reconstruites en code
        // original, noms neutres décrivant la disposition. Aucun nom
        // d'autre application n'est visible dans l'interface.
        "poster_rich", "tabs_overview", "cinematic_logo", "editorial",
        "compact_list", "glass_card", "tv_wide", "relations_first",
        "episodes_first", "library_sober", "two_blocks", "side_panel",
        "gallery",
    )
    val ALL: Set<String> = LEGACY + NEW

    /** Blocs de l'onglet informations, dans l'ordre actuel exact. */
    val INFO_BLOCKS: List<String> = listOf(
        // « management » retiré en tranche 14 : suivi et paramètres
        // vivent dans la barre haute de la fiche, un seul accès clair.
        // Un ancien block_order le contenant est ignoré proprement.
        "progress", "rating", "synopsis", "genres", "info", "origin",
    )

    /** Blocs extras, dans l'ordre actuel exact. */
    val EXTRA_BLOCKS: List<String> = listOf(
        "trailer", "extras", "characters", "device", "similar",
    )

    val BLOCKS: List<String> = INFO_BLOCKS + EXTRA_BLOCKS

    /** Variante effective : nouvelle du document, sinon skin legacy. */
    fun resolve(configChoice: String?, legacySkin: String?): String = when {
        configChoice in NEW -> configChoice!!
        legacySkin in ALL -> legacySkin!!
        configChoice in ALL -> configChoice!!
        else -> "ambiance"
    }

    /**
     * Ordre effectif des blocs d'un groupe ([INFO_BLOCKS] ou
     * [EXTRA_BLOCKS]) : ordre demandé d'abord (inconnus et doublons
     * écartés), puis les blocs restants dans leur ordre par défaut,
     * moins les masqués. Sans params, rend [group] tel quel.
     */
    fun orderedBlocks(
        group: List<String>,
        orderParam: String?,
        hiddenParam: String?,
    ): List<String> {
        val hidden = parseCsv(hiddenParam).toSet()
        val requested = parseCsv(orderParam)
            .filter { it in group }
            .distinct()
        val rest = group.filter { it !in requested }
        return (requested + rest).filter { it !in hidden }
    }

    fun parseCsv(raw: String?): List<String> =
        raw?.split(',')?.map { it.trim().lowercase() }?.filter { it.isNotEmpty() }
            ?: emptyList()

    /** Densité des rangées d'épisodes. */
    enum class EpisodeDensity(val thumbScale: Float, val rowPaddingDp: Float) {
        COMPACT(0.72f, 5f),
        COMFORTABLE(1f, 8f),
        SPACIOUS(1.18f, 12f),
    }

    fun episodeDensity(raw: String?): EpisodeDensity = when (raw?.trim()?.lowercase()) {
        "compact", "dense" -> EpisodeDensity.COMPACT
        "spacious", "large" -> EpisodeDensity.SPACIOUS
        else -> EpisodeDensity.COMFORTABLE
    }

    /**
     * §chantier-K : cinq dispositions d'épisodes choisissables
     * sur la fiche) — modes d'affichage des épisodes d'une série.
     *
     * EndlessSea n'avait qu'une liste de rangées (densité réglable).
     * [LIST] reste le défaut exact ; [COMPACT] force la densité compacte ;
     * [GRID] tuiles vignette+titre, [BOX] cases numérotées denses pour les
     * longues séries, [COVER] grandes vignettes. Le choix se fait sur la
     * fiche même (barre de modes) et est persisté localement ; le param
     * document `episode_view` sert de valeur initiale si rien n'est choisi.
     * Les films gardent toujours la rangée pleine largeur.
     */
    enum class EpisodeViewMode(val id: String) {
        LIST("list"),
        COMPACT("compact"),
        GRID("grid"),
        BOX("box"),
        COVER("cover"),
        ;

        val isTile: Boolean get() = this == GRID || this == BOX || this == COVER
    }

    fun episodeViewMode(raw: String?): EpisodeViewMode =
        when (raw?.trim()?.lowercase()) {
            "compact", "dense" -> EpisodeViewMode.COMPACT
            "grid", "grille" -> EpisodeViewMode.GRID
            "box", "cases", "numbers" -> EpisodeViewMode.BOX
            "cover", "couverture", "large" -> EpisodeViewMode.COVER
            else -> EpisodeViewMode.LIST
        }

    /**
     * Colonnes selon la largeur disponible du panneau épisodes (dp).
     * Bornées pour garder des cibles tactiles ≥ 48 dp (cases) et des
     * vignettes lisibles (grille/couverture), téléphone comme tablette/TV.
     */
    fun episodeColumns(mode: EpisodeViewMode, widthDp: Float): Int {
        val width = widthDp.takeIf { it.isFinite() && it > 0f } ?: 360f
        return when (mode) {
            EpisodeViewMode.LIST, EpisodeViewMode.COMPACT -> 1
            EpisodeViewMode.GRID -> when {
                width >= 1100f -> 5
                width >= 840f -> 4
                width >= 560f -> 3
                else -> 2
            }
            EpisodeViewMode.BOX -> ((width - 32f) / 58f).toInt().coerceIn(4, 14)
            EpisodeViewMode.COVER -> when {
                width >= 1100f -> 3
                width >= 640f -> 2
                else -> 1
            }
        }
    }

    /** Découpe en rangées de [columns] pour un rendu tuiles dans LazyColumn. */
    fun <T> episodeRows(items: List<T>, columns: Int): List<List<T>> =
        if (columns <= 1) items.map { listOf(it) } else items.chunked(columns)

    /** Flou du fond ambiance borné ; défaut = 42 dp actuels. */
    fun backdropBlurDp(raw: String?): Float =
        raw?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 64f) ?: 42f

    /** Opacité de l'image de fond ambiance bornée ; défaut = 0.56 actuel. */
    fun backdropAlpha(raw: String?): Float =
        raw?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.9f) ?: 0.56f
    // ------------------------------------------------ axes mélangeables
    //
    // Tranche 14 (chantier G) : une variante fiche est un préréglage
    // d'axes ; chaque axe peut ensuite être surchargé par un param de la
    // famille `details` du document UI, sans migration. Sans param, les
    // axes dérivés reproduisent exactement le rendu historique de la
    // variante (défauts = rendu actuel pour les 6 variantes existantes).
    //
    // Params reconnus (valeurs inconnues = axe dérivé de la variante) :
    //  - `header_style`: legacy|centered|framed|classic|text|rich|
    //    cinematic|editorial|compact|glass|tv|gallery
    //  - `backdrop_style`: blurred|sharp|sharp_tall|halo|tonal|none
    //  - `action_style`: dock|stacked|icons|minimal|tv|glass
    //  - `info_style`: glass|flat|list|editorial
    //  - `similar_style`: poster_row|card_row|list|grid|ranked
    //  - `cast_style`: row|grid|list
    //  - `tab_style`: floating|top|overview_episodes|none|episodes_first
    //  - `layout_style`: auto|two_pane|single|side_panel
    //  - `header_align`: start|center|end
    //  - `header_meta`: chips|line|rich|none
    //  - `poster_scale`: 0.7..1.5 (défaut 1, ou dérivé tv_wide)
    //  - `backdrop_scale`: 0.7..1.4, hauteur des bannières nettes
    //  - `anti_spoiler_episodes`: off|titles|images|full — masque
    //    titre et/ou vignette des épisodes non vus (données locales
    //    de progression uniquement, aucun réseau).
    data class DetailsAxes(
        val headerStyle: String,
        val backdropStyle: String,
        val actionStyle: String,
        val infoStyle: String,
        val similarStyle: String,
        val castStyle: String,
        val tabStyle: String,
        val layoutStyle: String,
        val headerAlign: String,
        val headerMeta: String,
        val posterScale: Float,
        val backdropScale: Float,
        val antiSpoilerEpisodes: String,
    )

    private fun derivedAxes(variant: String): DetailsAxes = when (variant) {
        "banniere" -> baseAxes(header = "legacy", backdrop = "sharp")
        "bleed" -> baseAxes(header = "centered", backdrop = "sharp_tall", align = "center")
        "framed_halo" -> baseAxes(header = "framed", backdrop = "halo")
        "classic" -> baseAxes(header = "classic", backdrop = "tonal", meta = "line")
        "no_background" -> baseAxes(header = "text", backdrop = "none")
        "poster_rich" -> baseAxes(
            header = "rich", backdrop = "sharp", meta = "rich",
        )
        "tabs_overview" -> baseAxes(
            header = "classic", backdrop = "sharp", tab = "overview_episodes",
        )
        "cinematic_logo" -> baseAxes(
            header = "cinematic", backdrop = "sharp_tall", meta = "line",
            action = "tv",
        )
        "editorial" -> baseAxes(
            header = "editorial", backdrop = "tonal", info = "editorial",
            meta = "line", similar = "card_row",
        )
        "compact_list" -> baseAxes(
            header = "compact", backdrop = "none", action = "icons", meta = "line",
            info = "list", similar = "list", cast = "list", tab = "top",
        )
        "glass_card" -> baseAxes(
            header = "glass", backdrop = "blurred", action = "glass",
        )
        "tv_wide" -> baseAxes(
            header = "tv", backdrop = "sharp", action = "tv",
            layout = "two_pane", tab = "top", similar = "card_row",
            posterScale = 1.2f,
        )
        "relations_first" -> baseAxes(
            header = "classic", backdrop = "sharp", similar = "poster_row",
        )
        "episodes_first" -> baseAxes(
            header = "classic", backdrop = "sharp", tab = "episodes_first",
        )
        "library_sober" -> baseAxes(
            header = "classic", backdrop = "none", action = "stacked",
            info = "flat", similar = "list",
        )
        "two_blocks" -> baseAxes(
            header = "framed", backdrop = "halo", info = "flat", tab = "none",
        )
        "side_panel" -> baseAxes(
            header = "classic", backdrop = "tonal", info = "list",
            layout = "side_panel",
        )
        "gallery" -> baseAxes(
            header = "gallery", backdrop = "sharp", similar = "grid",
            cast = "grid",
        )
        else -> baseAxes(header = "legacy", backdrop = "blurred")
    }

    private fun baseAxes(
        header: String,
        backdrop: String,
        action: String = "dock",
        info: String = "glass",
        similar: String = "poster_row",
        cast: String = "row",
        tab: String = "floating",
        layout: String = "auto",
        align: String = "start",
        meta: String = "chips",
        posterScale: Float = 1f,
    ): DetailsAxes = DetailsAxes(
        headerStyle = header, backdropStyle = backdrop,
        actionStyle = action, infoStyle = info, similarStyle = similar,
        castStyle = cast, tabStyle = tab, layoutStyle = layout,
        headerAlign = align, headerMeta = meta,
        posterScale = posterScale, backdropScale = 1f,
        antiSpoilerEpisodes = "off",
    )

    /** Axes effectifs : dérivés de la variante, surchargés par les params. */
    fun axes(variant: String?, params: Map<String, String> = emptyMap()): DetailsAxes {
        val base = derivedAxes(variant?.trim()?.lowercase().orEmpty())
        fun pick(key: String, allowed: Set<String>, current: String): String {
            val raw = params[key]?.trim()?.lowercase().orEmpty()
            return if (raw in allowed) raw else current
        }
        fun scale(key: String, min: Float, max: Float, current: Float): Float =
            params[key]?.toFloatOrNull()?.takeIf { it.isFinite() }
                ?.coerceIn(min, max) ?: current
        return base.copy(
            headerStyle = pick(
                "header_style",
                setOf(
                    "legacy", "centered", "framed", "classic", "text", "rich",
                    "cinematic", "editorial", "compact", "glass", "tv", "gallery",
                ),
                base.headerStyle,
            ),
            backdropStyle = pick(
                "backdrop_style",
                setOf("blurred", "sharp", "sharp_tall", "halo", "tonal", "none"),
                base.backdropStyle,
            ),
            actionStyle = pick(
                "action_style",
                setOf("dock", "stacked", "icons", "minimal", "tv", "glass"),
                base.actionStyle,
            ),
            infoStyle = pick(
                "info_style", setOf("glass", "flat", "list", "editorial"),
                base.infoStyle,
            ),
            similarStyle = pick(
                "similar_style",
                setOf("poster_row", "card_row", "list", "grid", "ranked"),
                base.similarStyle,
            ),
            castStyle = pick("cast_style", setOf("row", "grid", "list"), base.castStyle),
            tabStyle = pick(
                "tab_style",
                setOf("floating", "top", "overview_episodes", "none", "episodes_first"),
                base.tabStyle,
            ),
            layoutStyle = pick(
                "layout_style",
                setOf("auto", "two_pane", "single", "side_panel"),
                base.layoutStyle,
            ),
            headerAlign = pick(
                "header_align", setOf("start", "center", "end"), base.headerAlign,
            ),
            headerMeta = pick(
                "header_meta", setOf("chips", "line", "rich", "none"), base.headerMeta,
            ),
            posterScale = scale("poster_scale", 0.7f, 1.5f, base.posterScale),
            backdropScale = scale("backdrop_scale", 0.7f, 1.4f, base.backdropScale),
            antiSpoilerEpisodes = pick(
                "anti_spoiler_episodes",
                setOf("off", "titles", "images", "full"),
                base.antiSpoilerEpisodes,
            ),
        )
    }

    /**
     * Anti-spoiler épisodes : (masquer le titre, masquer la vignette)
     * pour un épisode non vu. Un épisode vu n'est jamais masqué.
     */
    fun spoilerMask(mode: String?, watched: Boolean): Pair<Boolean, Boolean> {
        if (watched) return false to false
        return when (mode?.trim()?.lowercase()) {
            "titles" -> true to false
            "images" -> false to true
            "full" -> true to true
            else -> false to false
        }
    }

    /**
     * Ordre extras dérivé : la variante relations d'abord met les
     * similaires/relations en tête, sauf si l'utilisateur a déjà un
     * `block_order` explicite (son ordre gagne toujours).
     */
    fun extraBlockOrderParam(variant: String?, params: Map<String, String>): String? {
        val explicit = params["block_order"]?.takeIf { it.isNotBlank() }
        if (explicit != null) return explicit
        return if (variant == "relations_first") {
            "similar,characters,trailer,extras,device"
        } else {
            null
        }
    }

}
