package dev.endlesssea.app.ui.home

import dev.endlesssea.app.ui.search.SearchItemUi
import org.json.JSONArray
import org.json.JSONObject

/**
 * §tranche2 — variantes accueil/carrousel et blocs ordonnables (logique pure).
 *
 * Aucune dépendance Compose/Android ici : le mapping variante → paramètres de
 * rendu, l'ordre des blocs et le codec collections/recherches sauvegardées
 * sont testables en unitaire pur. Les rendus vivent dans `HomeCarousels.kt`
 * et `HomeScreen.kt`.
 *
 * Rétrocompatibilité : tout est persisté dans le JSON existant
 * `home_section_prefs` (voir [HomeSectionPrefs]) sous des clés préfixées
 * [ES2_PREFIX]. Une ancienne version relit ces entrées comme des préférences
 * de rangées inconnues : inertes, jamais appliquées à une rangée réelle.
 * Un ancien JSON (sans entrée préfixée) est relu à l'identique et donne
 * l'accueil par défaut inchangé (reprendre + rangées catalogue).
 */

// ---------------------------------------------------------------- carrousel

/** Identifiants canoniques du carrousel (registre étendu côté cœur). */
object CarouselVariants {
    val ALL: List<String> = listOf(
        "classic", "portrait", "affiches",
        "cinematic", "landscape", "top10", "minimal", "none",
        // Tranche 14 (chantier G) : dispositions reconstruites en code
        // original, noms neutres. Aucun nom d'autre application visible.
        "spotlight", "shelf", "editorial_top", "collections",
        "resume_next", "pinned_searches", "panorama", "hero_tv",
        "poster_wall", "mosaic", "genre_hubs", "queue_next",
        "calendar_day", "ambient",
    )
    /** Variantes déjà représentables par le réglage legacy `carousel_style`. */
    val LEGACY: Set<String> = setOf("classic", "portrait", "affiches")
    const val DEFAULT: String = "classic"

    fun normalize(stored: String?): String {
        val raw = stored?.trim()?.lowercase().orEmpty()
        return if (raw in ALL) raw else DEFAULT
    }

    /**
     * Variante effective : la config composable ne gagne que pour les
     * variantes que le legacy ne sait pas représenter. Pour les trois
     * variantes legacy, le réglage existant reste la source (la config vaut
     * alors les défauts de migration, ou son miroir legacy est à jour) —
     * aucun rendu par défaut ne change.
     */
    fun effective(configChoice: String?, legacyStyle: String?): String {
        val config = configChoice?.trim()?.lowercase().orEmpty()
        if (config in ALL && config !in LEGACY) return config
        return normalize(legacyStyle)
    }
}

/** Paramètres de rendu d'une variante de carrousel (bornés, sans parsing). */
data class CarouselRenderParams(
    val variant: String,
    /** Hauteur du hero en dp (0 = pas de hero). */
    val heroHeightDp: Int,
    val fullBleed: Boolean,
    val autoScroll: Boolean,
    val showActions: Boolean,
    val showIndicators: Boolean,
    val numbered: Boolean,
    val maxItems: Int,
    /** Délai d'auto-défilement (ms), borné 3..15 s par les params. */
    val autoDelayMs: Long = CAROUSEL_AUTO_SCROLL_MS,
    /** Badges note/langue/genre sur les visuels. */
    val showBadges: Boolean = true,
    /** `rating` | `language` | `genre` | `none`. */
    val badgeStyle: String = "rating",
    /** `segments` | `dots` | `bar` | `none` (variantes paginées). */
    val indicatorStyle: String = "segments",
    /** `buttons` | `icons` | `none`; [showActions] reste le maître. */
    val actionsStyle: String = "buttons",
    val showMeta: Boolean = true,
    val showSynopsis: Boolean = true,
    val titleLines: Int = 2,
    /** Bouton pause/reprise visible sur les variantes paginées. */
    val showPauseButton: Boolean = false,
)

/** Délai d'auto-scroll du hero, redémarré après chaque swipe/page. */
const val CAROUSEL_AUTO_SCROLL_MS: Long = 5_000L

/** Les grands héros occupent le haut de l'écran derrière la barre d'accueil. */
fun carouselIsImmersive(variant: String?): Boolean =
    CarouselVariants.normalize(variant) in setOf("cinematic", "spotlight", "hero_tv", "ambient")

/**
 * A preset may make the hero visually immersive, but it must never turn it
 * into an almost full-screen wall. The cap is responsive and leaves at least
 * 44% of a phone screen for the first real content row.
 */
fun responsiveHeroMaxHeight(screenHeightDp: Int): Int =
    (screenHeightDp.coerceAtLeast(480) * 56 / 100).coerceIn(320, 500)

/**
 * §restes-t2 — l'auto-scroll ne tourne que route active (lifecycle
 * RESUMED : onglet courant, application au premier plan), hors
 * interaction, avec au moins deux pages. Logique pure testée ; le rendu
 * redémarre le délai à chaque changement de page (swipe manuel compris).
 */
fun carouselAutoScrollActive(
    enabled: Boolean,
    pageCount: Int,
    routeResumed: Boolean,
    scrollInProgress: Boolean,
): Boolean = enabled && pageCount >= 2 && routeResumed && !scrollInProgress

fun carouselRenderParams(
    variant: String?,
    params: Map<String, String> = emptyMap(),
): CarouselRenderParams {
    val base = when (CarouselVariants.normalize(variant)) {
        "portrait" -> CarouselRenderParams(
            "portrait", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
        )
        "affiches" -> CarouselRenderParams(
            "affiches", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 8,
        )
        "cinematic" -> CarouselRenderParams(
            "cinematic", heroHeightDp = 430, fullBleed = true, autoScroll = true,
            showActions = true, showIndicators = true, numbered = false, maxItems = 8,
        )
        "landscape" -> CarouselRenderParams(
            "landscape", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
        )
        "top10" -> CarouselRenderParams(
            "top10", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = true, maxItems = 10,
        )
        "minimal" -> CarouselRenderParams(
            "minimal", heroHeightDp = 132, fullBleed = false, autoScroll = true,
            showActions = false, showIndicators = true, numbered = false, maxItems = 8,
            indicatorStyle = "dots",
        )
        "none" -> CarouselRenderParams(
            "none", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 0,
        )
        // Projecteur : peu de titres, segments, défilement plus lent.
        "spotlight" -> CarouselRenderParams(
            "spotlight", heroHeightDp = 380, fullBleed = true, autoScroll = true,
            showActions = true, showIndicators = true, numbered = false, maxItems = 6,
            autoDelayMs = 8_000L, badgeStyle = "genre", showPauseButton = true,
        )
        "shelf" -> CarouselRenderParams(
            "shelf", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
        )
        "editorial_top" -> CarouselRenderParams(
            "editorial_top", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = true, maxItems = 10,
        )
        "collections" -> CarouselRenderParams(
            "collections", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 16,
        )
        "resume_next" -> CarouselRenderParams(
            "resume_next", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
        )
        "pinned_searches" -> CarouselRenderParams(
            "pinned_searches", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 10,
            showBadges = false,
        )
        "panorama" -> CarouselRenderParams(
            "panorama", heroHeightDp = 220, fullBleed = false, autoScroll = true,
            showActions = false, showIndicators = true, numbered = false, maxItems = 8,
            indicatorStyle = "dots",
        )
        "hero_tv" -> CarouselRenderParams(
            "hero_tv", heroHeightDp = 480, fullBleed = true, autoScroll = true,
            showActions = true, showIndicators = true, numbered = false, maxItems = 8,
            autoDelayMs = 10_000L, titleLines = 3,
        )
        "poster_wall" -> CarouselRenderParams(
            "poster_wall", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
            showMeta = false,
        )
        "mosaic" -> CarouselRenderParams(
            "mosaic", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
        )
        "genre_hubs" -> CarouselRenderParams(
            "genre_hubs", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
            badgeStyle = "genre",
        )
        "queue_next" -> CarouselRenderParams(
            "queue_next", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = true, maxItems = 8,
        )
        "calendar_day" -> CarouselRenderParams(
            "calendar_day", heroHeightDp = 0, fullBleed = false, autoScroll = false,
            showActions = false, showIndicators = false, numbered = false, maxItems = 12,
            badgeStyle = "language",
        )
        "ambient" -> CarouselRenderParams(
            "ambient", heroHeightDp = 420, fullBleed = true, autoScroll = true,
            showActions = false, showIndicators = false, numbered = false, maxItems = 8,
            autoDelayMs = 12_000L, showSynopsis = false, titleLines = 1,
        )
        else -> CarouselRenderParams(
            "classic", heroHeightDp = 310, fullBleed = false, autoScroll = true,
            showActions = true, showIndicators = true, numbered = false, maxItems = 8,
        )
    }
    if (params.isEmpty() || base.variant == "none") return base
    // Params de la famille `carousel` (document UI) : chaque clé a un
    // consommateur réel dans les rendus ; inconnue/invalide = dérivé.
    fun bool(key: String, current: Boolean): Boolean =
        when (params[key]?.trim()?.lowercase()) {
            "on", "true", "1", "oui" -> true
            "off", "false", "0", "non" -> false
            else -> current
        }
    fun pick(key: String, allowed: Set<String>, current: String): String {
        val raw = params[key]?.trim()?.lowercase().orEmpty()
        return if (raw in allowed) raw else current
    }
    val indicator = pick(
        "indicator_style", setOf("segments", "dots", "bar", "none"),
        base.indicatorStyle,
    )
    val actions = pick(
        "actions_style", setOf("buttons", "icons", "none"), base.actionsStyle,
    )
    val badge = pick(
        "badge_style", setOf("rating", "language", "genre", "none"),
        base.badgeStyle,
    )
    return base.copy(
        heroHeightDp = params["hero_height"]?.toIntOrNull()
            ?.coerceIn(120, 640) ?: base.heroHeightDp,
        autoScroll = bool("auto_scroll", base.autoScroll),
        autoDelayMs = (params["auto_delay_ms"]?.toLongOrNull()
            ?: params["auto_delay_s"]?.toLongOrNull()?.times(1000L))
            ?.coerceIn(3_000L, 15_000L) ?: base.autoDelayMs,
        showActions = bool("show_actions", base.showActions) && actions != "none",
        showIndicators = bool("show_indicators", base.showIndicators) &&
            indicator != "none",
        maxItems = params["max_items"]?.toIntOrNull()?.coerceIn(1, 24)
            ?: base.maxItems,
        showBadges = bool("show_badges", base.showBadges) && badge != "none",
        badgeStyle = badge,
        indicatorStyle = indicator,
        actionsStyle = actions,
        showMeta = bool("show_meta", base.showMeta),
        showSynopsis = bool("show_synopsis", base.showSynopsis),
        titleLines = params["title_lines"]?.toIntOrNull()?.coerceIn(1, 3)
            ?: base.titleLines,
        showPauseButton = bool("pause_button", base.showPauseButton),
    )
}

/**
 * Sélection/tri des titres du hero (params `hero_source` / `hero_sort`
 * de la famille `carousel`). Défaut = titres à la une existants, ordre
 * d'arrivée : aucun changement sans param. Aucune source réseau
 * nouvelle : collections/recherches/récents/favoris sont locaux.
 */
fun selectHeroItems(
    params: Map<String, String>,
    featured: List<SearchItemUi>,
    collections: List<SearchItemUi> = emptyList(),
    savedSearches: List<SearchItemUi> = emptyList(),
    recent: List<SearchItemUi> = emptyList(),
    favorites: List<SearchItemUi> = emptyList(),
): List<SearchItemUi> {
    val pool = when (params["hero_source"]?.trim()?.lowercase()) {
        "collections" -> collections.ifEmpty { featured }
        "saved_search" -> savedSearches.ifEmpty { featured }
        "recent" -> recent.ifEmpty { featured }
        "favorites" -> favorites.ifEmpty { featured }
        else -> featured
    }.distinctBy { it.id }
    return when (params["hero_sort"]?.trim()?.lowercase()) {
        "rating" -> pool.sortedByDescending { it.rating ?: -1.0 }
        "recent" -> pool.sortedByDescending { it.year ?: 0 }
        "title" -> pool.sortedBy { it.title.lowercase() }
        else -> pool
    }
}

// ------------------------------------------------------------------- accueil

/** Identifiants canoniques de la variante d'accueil (famille `home`). */
object HomeVariants {
    val ALL: List<String> = listOf(
        "standard", "cinematic", "compact", "board", "minimal",
        // Tranche 14 (chantier G), noms neutres.
        "personal", "calm", "library_first", "editorial_home",
        "tv_home", "dense_wall", "discovery", "agenda",
    )
    const val DEFAULT: String = "standard"

    fun normalize(stored: String?): String {
        val raw = stored?.trim()?.lowercase().orEmpty()
        return if (raw in ALL) raw else DEFAULT
    }
}

/**
 * Paramètres de rendu d'une variante d'accueil : densité, échelle du hero,
 * présence du hero et de la barre supérieure. Le choix de carrousel reste
 * prioritaire ; [heroCarouselOverride] ne s'applique que lorsque le
 * carrousel effectif est le défaut legacy `classic`.
 */
data class HomeRenderParams(
    val variant: String,
    val sectionSpacingDp: Int,
    val heroScale: Float,
    val showHero: Boolean,
    val heroCarouselOverride: String?,
    val compactTopBar: Boolean,
    val compactRows: Boolean,
    /** Style de rangée par défaut de la variante (param `row_style`). */
    val rowStyle: String = "poster_row",
    /** Amorces de blocs si l'utilisateur n'a jamais personnalisé. */
    val seedBlocks: String? = null,
    val seedHiddenBlocks: String? = null,
)

fun homeRenderParams(
    variant: String?,
    params: Map<String, String> = emptyMap(),
): HomeRenderParams {
    val base = when (HomeVariants.normalize(variant)) {
        "cinematic" -> HomeRenderParams(
            "cinematic", sectionSpacingDp = 18, heroScale = 1.35f, showHero = true,
            heroCarouselOverride = "cinematic", compactTopBar = false, compactRows = false,
        )
        "compact" -> HomeRenderParams(
            "compact", sectionSpacingDp = 6, heroScale = 0.62f, showHero = true,
            heroCarouselOverride = null, compactTopBar = true, compactRows = true,
        )
        "board" -> HomeRenderParams(
            // Tableau de rangées : pas de hero, les rangées d'abord.
            "board", sectionSpacingDp = 10, heroScale = 0f, showHero = false,
            heroCarouselOverride = null, compactTopBar = false, compactRows = false,
            seedBlocks = "continue,collections,recherches,rangees",
            seedHiddenBlocks = "shortcuts,nouveautes,pour_vous,calendrier,telechargements",
        )
        "minimal" -> HomeRenderParams(
            "minimal", sectionSpacingDp = 8, heroScale = 0.55f, showHero = true,
            heroCarouselOverride = "minimal", compactTopBar = true, compactRows = true,
            seedBlocks = "rangees,continue",
            seedHiddenBlocks =
                "shortcuts,nouveautes,pour_vous,calendrier,telechargements,collections,recherches",
        )
        // Personnel d'abord : reprendre, collections et recherches avant
        // le catalogue ; hero discret.
        "personal" -> HomeRenderParams(
            "personal", sectionSpacingDp = 12, heroScale = 0.7f, showHero = true,
            heroCarouselOverride = "resume_next", compactTopBar = false,
            compactRows = false, rowStyle = "landscape_row",
            seedBlocks = "continue,collections,recherches,rangees",
            seedHiddenBlocks = "shortcuts,nouveautes,pour_vous,calendrier,telechargements",
        )
        // Calme : peu de blocs, grandes respirations.
        "calm" -> HomeRenderParams(
            "calm", sectionSpacingDp = 20, heroScale = 0.6f, showHero = true,
            heroCarouselOverride = "ambient", compactTopBar = true,
            compactRows = false, rowStyle = "editorial_row",
            seedBlocks = "continue,rangees",
            seedHiddenBlocks =
                "shortcuts,nouveautes,pour_vous,calendrier,telechargements,collections,recherches",
        )
        // Bibliothèque d'abord : aucun hero, collections et reprise.
        "library_first" -> HomeRenderParams(
            "library_first", sectionSpacingDp = 10, heroScale = 0f, showHero = false,
            heroCarouselOverride = null, compactTopBar = false, compactRows = false,
            rowStyle = "shelf_row",
            seedBlocks = "continue,collections,rangees",
            seedHiddenBlocks = "shortcuts,nouveautes,pour_vous,calendrier,telechargements,recherches",
        )
        "editorial_home" -> HomeRenderParams(
            "editorial_home", sectionSpacingDp = 20, heroScale = 1.15f, showHero = true,
            heroCarouselOverride = "spotlight", compactTopBar = false,
            compactRows = false, rowStyle = "editorial_row",
            seedBlocks = "nouveautes,pour_vous,rangees,continue",
            seedHiddenBlocks = "shortcuts,calendrier,telechargements,collections,recherches",
        )
        "tv_home" -> HomeRenderParams(
            "tv_home", sectionSpacingDp = 20, heroScale = 1.2f, showHero = true,
            heroCarouselOverride = "hero_tv", compactTopBar = false,
            compactRows = false, rowStyle = "landscape_row",
        )
        "dense_wall" -> HomeRenderParams(
            "dense_wall", sectionSpacingDp = 6, heroScale = 0.8f, showHero = true,
            heroCarouselOverride = "poster_wall", compactTopBar = true,
            compactRows = true, rowStyle = "grid_row",
        )
        "discovery" -> HomeRenderParams(
            "discovery", sectionSpacingDp = 14, heroScale = 1f, showHero = true,
            heroCarouselOverride = "mosaic", compactTopBar = false,
            compactRows = false, rowStyle = "poster_row",
            seedBlocks = "nouveautes,pour_vous,rangees,continue",
            seedHiddenBlocks = "shortcuts,calendrier,telechargements,collections,recherches",
        )
        "agenda" -> HomeRenderParams(
            "agenda", sectionSpacingDp = 12, heroScale = 0.8f, showHero = true,
            heroCarouselOverride = "calendar_day", compactTopBar = false,
            compactRows = false, rowStyle = "landscape_row",
            seedBlocks = "calendrier,continue,rangees",
            seedHiddenBlocks = "shortcuts,nouveautes,pour_vous,telechargements,collections,recherches",
        )
        else -> HomeRenderParams(
            "standard", sectionSpacingDp = 12, heroScale = 1f, showHero = true,
            heroCarouselOverride = null, compactTopBar = false, compactRows = false,
        )
    }
    if (params.isEmpty()) return base
    // Params famille `home` réellement consommés par HomeScreen/MediaRow.
    val rowStyle = params["row_style"]?.trim()?.lowercase()
        ?.takeIf { it in ROW_STYLES } ?: base.rowStyle
    return base.copy(
        sectionSpacingDp = params["section_spacing"]?.toIntOrNull()
            ?.coerceIn(4, 28) ?: base.sectionSpacingDp,
        heroScale = params["hero_scale"]?.toFloatOrNull()
            ?.takeIf { it.isFinite() }?.coerceIn(0.4f, 1.6f) ?: base.heroScale,
        rowStyle = rowStyle,
    )
}

/** Styles de rangée d'accueil rendus par `MediaRow` (param `row_style`). */
val ROW_STYLES: Set<String> = setOf(
    "poster_row", "landscape_row", "ranked_row", "grid_row",
    "dense_list", "editorial_row", "shelf_row", "wall_row",
    "text_list", "collection_cards",
)

/** Normalise un style de rangée ; inconnu = rangée d'affiches actuelle. */
fun normalizeRowStyle(raw: String?): String =
    raw?.trim()?.lowercase()?.takeIf { it in ROW_STYLES } ?: "poster_row"

/**
 * Carrousel réellement rendu : variante `none` ou accueil `board` = pas de
 * hero (les rangées restent) ; sinon le carrousel choisi, avec l'override
 * d'accueil uniquement sur le défaut legacy `classic`.
 */
fun effectiveHeroCarousel(homeVariant: String?, carouselVariant: String?): String {
    val home = homeRenderParams(homeVariant)
    val carousel = CarouselVariants.normalize(carouselVariant)
    if (!home.showHero || carousel == "none") return "none"
    if (carousel == CarouselVariants.DEFAULT && home.heroCarouselOverride != null) {
        return home.heroCarouselOverride
    }
    return carousel
}

// --------------------------------------------------------------------- blocs

/** Préfixe des entrées tranche 2 dans le JSON `home_section_prefs`. */
const val ES2_PREFIX: String = "__es2__:"

/** Blocs d'accueil ordonnables/masquables. */
enum class HomeBlockKind(val id: String, val label: String, val defaultEnabled: Boolean) {
    SHORTCUTS("shortcuts", "Raccourcis", false),
    CONTINUE("continue", "Reprendre la lecture", true),
    NEW("nouveautes", "Nouveautés", false),
    FOR_YOU("pour_vous", "Pour vous", false),
    CALENDAR("calendrier", "Calendrier", false),
    DOWNLOADS("telechargements", "Téléchargements", false),
    COLLECTIONS("collections", "Collections", false),
    SAVED_SEARCHES("recherches", "Recherches sauvegardées", false),
    ROWS("rangees", "Rangées des sources", true),
    ;

    companion object {
        fun of(id: String?): HomeBlockKind? = entries.firstOrNull { it.id == id?.trim()?.lowercase() }
    }
}

data class HomeBlockPref(
    val kind: HomeBlockKind,
    val enabled: Boolean,
    val order: Int,
)

object HomeBlocks {

    private fun keyOf(kind: HomeBlockKind): String = "${ES2_PREFIX}block:${kind.id}"

    /** Ordre/visibilité par défaut : l'accueil 2.0.29 (reprendre + rangées). */
    fun defaults(): List<HomeBlockPref> =
        HomeBlockKind.entries.mapIndexed { index, kind ->
            HomeBlockPref(kind, kind.defaultEnabled, index)
        }

    /**
     * Résout les blocs depuis les préférences persistées. Entrée inconnue
     * ignorée, doublon dédupliqué (la première gagne), bloc absent = défaut.
     * [configParams] (params de la famille `home`, clés `blocks` /
     * `hidden_blocks`, listes CSV d'ids) ne sert d'amorce que si aucune
     * entrée de bloc n'est persistée : l'éditeur local reste ensuite maître.
     */
    fun resolve(
        prefs: Map<String, HomeSectionPref>,
        configParams: Map<String, String> = emptyMap(),
    ): List<HomeBlockPref> {
        val stored = LinkedHashMap<HomeBlockKind, HomeBlockPref>()
        for (pref in prefs.values) {
            if (!pref.key.startsWith("${ES2_PREFIX}block:")) continue
            val kind = HomeBlockKind.of(pref.key.removePrefix("${ES2_PREFIX}block:")) ?: continue
            if (kind !in stored) stored[kind] = HomeBlockPref(kind, pref.enabled, pref.order)
        }
        if (stored.isEmpty()) {
            fromConfigParams(configParams)?.let { return it }
            return defaults()
        }
        val merged = defaults().map { stored[it.kind] ?: it }
        return merged.sortedWith(compareBy<HomeBlockPref> { it.order }.thenBy { it.kind.ordinal })
    }

    private fun fromConfigParams(params: Map<String, String>): List<HomeBlockPref>? {
        val orderIds = params["blocks"]?.split(',')?.mapNotNull { HomeBlockKind.of(it) }
            ?.distinct().orEmpty()
        val hidden = params["hidden_blocks"]?.split(',')?.mapNotNull { HomeBlockKind.of(it) }
            ?.toSet().orEmpty()
        if (orderIds.isEmpty() && hidden.isEmpty()) return null
        val ordered = (orderIds + HomeBlockKind.entries.filter { it !in orderIds })
        return ordered.mapIndexed { index, kind ->
            HomeBlockPref(
                kind = kind,
                enabled = if (kind in hidden) false else kind.defaultEnabled || kind in orderIds,
                order = index,
            )
        }
    }

    /** Écrit les blocs dans la map de préférences (autres entrées intactes). */
    fun encode(
        prefs: Map<String, HomeSectionPref>,
        blocks: List<HomeBlockPref>,
    ): Map<String, HomeSectionPref> {
        val out = prefs.toMutableMap()
        blocks.forEachIndexed { index, block ->
            val key = keyOf(block.kind)
            out[key] = HomeSectionPref(
                key = key, customTitle = "", enabled = block.enabled,
                heroSource = false, order = index,
            )
        }
        return out
    }

    /** Déplace un bloc d'un cran ; renumérote 0..n-1. Inconnu = inchangé. */
    fun move(blocks: List<HomeBlockPref>, kind: HomeBlockKind, delta: Int): List<HomeBlockPref> {
        val sorted = blocks.sortedBy { it.order }.toMutableList()
        val from = sorted.indexOfFirst { it.kind == kind }
        if (from < 0) return blocks
        val to = (from + delta).coerceIn(0, sorted.lastIndex)
        if (to == from) return sorted.mapIndexed { i, b -> b.copy(order = i) }
        sorted.add(to, sorted.removeAt(from))
        return sorted.mapIndexed { i, b -> b.copy(order = i) }
    }

    fun withEnabled(
        blocks: List<HomeBlockPref>,
        kind: HomeBlockKind,
        enabled: Boolean,
    ): List<HomeBlockPref> = blocks.map { if (it.kind == kind) it.copy(enabled = enabled) else it }

    /**
     * Déplace un bloc à un index cible (glisser-déposer) ; renumérote
     * 0..n-1. Index borné, inconnu = inchangé. Les flèches ([move])
     * restent le repli accessible.
     */
    fun moveTo(blocks: List<HomeBlockPref>, kind: HomeBlockKind, targetIndex: Int): List<HomeBlockPref> {
        val sorted = blocks.sortedBy { it.order }.toMutableList()
        val from = sorted.indexOfFirst { it.kind == kind }
        if (from < 0) return blocks
        val to = targetIndex.coerceIn(0, sorted.lastIndex)
        if (to != from) sorted.add(to, sorted.removeAt(from))
        return sorted.mapIndexed { i, b -> b.copy(order = i) }
    }
}

// ------------------------------------------- collections & recherches sauvées

/**
 * Règle d'une **collection vivante** (§restes-t2, ES-035 local) : la
 * rangée est réévaluée à chaque affichage depuis la bibliothèque locale
 * déjà présente (aucun appel réseau, aucun contenu par défaut), au lieu
 * du seul instantané figé. `snapshot` = collection historique tranche 2.
 */
data class HomeCollectionRule(
    /** `snapshot` | `category` | `genre` | `status`. */
    val kind: String = SNAPSHOT,
    /** Valeur cherchée (catégorie, genre ou statut), insensible à la casse. */
    val value: String = "",
) {
    val isLiving: Boolean get() = kind in LIVING_KINDS && value.isNotBlank()

    /** Libellé lisible de la règle, pour l'éditeur. */
    fun label(): String = when (kind) {
        "category" -> "Catégorie : $value"
        "genre" -> "Genre : $value"
        "status" -> "Statut : $value"
        else -> "Instantané figé"
    }

    companion object {
        const val SNAPSHOT: String = "snapshot"
        val LIVING_KINDS: Set<String> = setOf("category", "genre", "status")

        /** Normalise une règle relue/importée ; inconnue = instantané. */
        fun of(kind: String?, value: String?): HomeCollectionRule {
            val k = kind?.trim()?.lowercase().orEmpty()
            val v = value?.trim()?.take(80).orEmpty()
            return if (k in LIVING_KINDS && v.isNotBlank()) {
                HomeCollectionRule(k, v)
            } else {
                HomeCollectionRule()
            }
        }
    }
}

/** Candidat local d'évaluation d'une règle : item + métadonnées locales. */
data class LivingCandidate(
    val item: SearchItemUi,
    /** Catégorie bibliothèque (`ANIME`, catégorie perso…). */
    val category: String = "",
    /** Statut de suivi (`WATCHING`, `COMPLETED`…) ou statut du titre. */
    val status: String = "",
    val favorite: Boolean = false,
)

/**
 * Collection locale minimale : instantané borné de titres choisis par
 * l'utilisateur, ou collection vivante ([rule]) réévaluée depuis la
 * bibliothèque locale. Le `CollectionRepository` du module data est en
 * mémoire, non branché et ne porte que des clés canoniques sans
 * résolution média : il ne permet pas une rangée sans migration. Ce
 * modèle local versionné (payload JSON v1 dans `customTitle` de
 * l'entrée préfixée ; la règle est un champ optionnel additif qu'une
 * ancienne version ignore en relisant l'instantané) rend la rangée
 * hors-ligne, sans contenu par défaut.
 */
data class HomeCollection(
    val id: String,
    val name: String,
    val items: List<SearchItemUi>,
    val enabled: Boolean = true,
    val order: Int = 0,
    val rule: HomeCollectionRule = HomeCollectionRule(),
)

/**
 * Recherche sauvegardée épinglée : requête + source + filtres figés
 * (§es-034 tranche 3 : types/langues capturés à la création, transmis à
 * chaque actualisation), instantané de résultats borné, actualisation
 * bornée (voir [isStale]). Payloads anciens sans filtres = aucun filtre.
 */
data class HomeSavedSearch(
    val id: String,
    val query: String,
    val sourcePkg: String = "ALL",
    val items: List<SearchItemUi> = emptyList(),
    val updatedAtMs: Long = 0L,
    val enabled: Boolean = true,
    val order: Int = 0,
    /** Types figés (« ANIME », « MOVIE », « SERIES »), vide = tous. */
    val types: Set<String> = emptySet(),
    /** Langues figées (« vf », « vostfr », « vo »), vide = toutes. */
    val langs: Set<String> = emptySet(),
) {
    /** Résumé lisible des filtres figés, vide si aucun. */
    fun filterSummary(): String =
        (types.sorted() + langs.map { it.uppercase() }.sorted()).joinToString(" · ")
    /** Actualisation au plus toutes les [REFRESH_INTERVAL_MS], jamais en rafale. */
    fun isStale(nowMs: Long): Boolean =
        enabled && query.isNotBlank() && nowMs - updatedAtMs >= REFRESH_INTERVAL_MS

    companion object {
        const val REFRESH_INTERVAL_MS: Long = 6L * 60 * 60 * 1000
        const val MAX_SAVED_SEARCHES: Int = 5
        const val MAX_ITEMS: Int = 16
    }
}

object HomeCollections {
    const val MAX_COLLECTIONS: Int = 12
    const val MAX_ITEMS: Int = 24
    private const val PAYLOAD_VERSION = 1

    private fun collectionKey(id: String): String = "${ES2_PREFIX}collection:$id"
    private fun searchKey(id: String): String = "${ES2_PREFIX}search:$id"

    fun collections(prefs: Map<String, HomeSectionPref>): List<HomeCollection> =
        prefs.values.mapNotNull { pref ->
            if (!pref.key.startsWith("${ES2_PREFIX}collection:")) return@mapNotNull null
            val id = pref.key.removePrefix("${ES2_PREFIX}collection:")
            val payload = parsePayload(pref.customTitle) ?: return@mapNotNull null
            val name = payload.optString("name").trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val ruleObj = payload.optJSONObject("rule")
            HomeCollection(
                id = id, name = name.take(80),
                items = decodeItems(payload.optJSONArray("items")).take(MAX_ITEMS),
                enabled = pref.enabled, order = pref.order,
                rule = HomeCollectionRule.of(
                    ruleObj?.optString("kind"), ruleObj?.optString("value"),
                ),
            )
        }.sortedWith(compareBy<HomeCollection> { it.order }.thenBy { it.name.lowercase() })

    fun savedSearches(prefs: Map<String, HomeSectionPref>): List<HomeSavedSearch> =
        prefs.values.mapNotNull { pref ->
            if (!pref.key.startsWith("${ES2_PREFIX}search:")) return@mapNotNull null
            val id = pref.key.removePrefix("${ES2_PREFIX}search:")
            val payload = parsePayload(pref.customTitle) ?: return@mapNotNull null
            val query = payload.optString("query").trim().takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            HomeSavedSearch(
                id = id, query = query.take(120),
                sourcePkg = payload.optString("source", "ALL").ifBlank { "ALL" },
                items = decodeItems(payload.optJSONArray("items"))
                    .take(HomeSavedSearch.MAX_ITEMS),
                updatedAtMs = payload.optLong("updatedAt", 0L),
                enabled = pref.enabled, order = pref.order,
                types = decodeStringSet(payload.optJSONArray("types")),
                langs = decodeStringSet(payload.optJSONArray("langs")),
            )
        }.sortedWith(compareBy<HomeSavedSearch> { it.order }.thenBy { it.query.lowercase() })

    fun putCollection(
        prefs: Map<String, HomeSectionPref>,
        collection: HomeCollection,
    ): Map<String, HomeSectionPref> {
        val key = collectionKey(collection.id)
        val payload = JSONObject()
            .put("v", PAYLOAD_VERSION)
            .put("name", collection.name.trim().take(80))
            .put("items", encodeItems(collection.items.take(MAX_ITEMS)))
        if (collection.rule.isLiving) {
            payload.put(
                "rule",
                JSONObject()
                    .put("kind", collection.rule.kind)
                    .put("value", collection.rule.value.take(80)),
            )
        }
        return prefs + (key to HomeSectionPref(
            key = key, customTitle = payload.toString(),
            enabled = collection.enabled, heroSource = false, order = collection.order,
        ))
    }

    fun putSavedSearch(
        prefs: Map<String, HomeSectionPref>,
        search: HomeSavedSearch,
    ): Map<String, HomeSectionPref> {
        val key = searchKey(search.id)
        val payload = JSONObject()
            .put("v", PAYLOAD_VERSION)
            .put("query", search.query.trim().take(120))
            .put("source", search.sourcePkg.ifBlank { "ALL" })
            .put("updatedAt", search.updatedAtMs)
            .put("types", JSONArray(search.types.sorted()))
            .put("langs", JSONArray(search.langs.sorted()))
            .put("items", encodeItems(search.items.take(HomeSavedSearch.MAX_ITEMS)))
        return prefs + (key to HomeSectionPref(
            key = key, customTitle = payload.toString(),
            enabled = search.enabled, heroSource = false, order = search.order,
        ))
    }

    fun removeCollection(prefs: Map<String, HomeSectionPref>, id: String) =
        prefs - collectionKey(id)

    fun removeSavedSearch(prefs: Map<String, HomeSectionPref>, id: String) =
        prefs - searchKey(id)

    fun setCollectionEnabled(prefs: Map<String, HomeSectionPref>, id: String, enabled: Boolean) =
        prefs[collectionKey(id)]?.let { prefs + (collectionKey(id) to it.copy(enabled = enabled)) }
            ?: prefs

    fun setSavedSearchEnabled(prefs: Map<String, HomeSectionPref>, id: String, enabled: Boolean) =
        prefs[searchKey(id)]?.let { prefs + (searchKey(id) to it.copy(enabled = enabled)) }
            ?: prefs

    /**
     * Évalue une collection : règle vivante = filtre borné sur les
     * candidats locaux (catégorie/genre/statut, insensible à la casse et
     * aux accents simples via minuscules), dédupliqué, plafonné
     * [MAX_ITEMS]; aucun repli sur l'instantané si la règle ne donne
     * rien (rangée absente plutôt que figée en silence). Instantané =
     * items stockés, inchangé.
     */
    fun evaluate(
        collection: HomeCollection,
        candidates: List<LivingCandidate>,
    ): List<SearchItemUi> {
        if (!collection.rule.isLiving) return collection.items.take(MAX_ITEMS)
        val wanted = collection.rule.value.trim().lowercase()
        fun matches(candidate: LivingCandidate): Boolean = when (collection.rule.kind) {
            "category" -> candidate.category.trim().lowercase() == wanted ||
                (wanted == "favoris" && candidate.favorite)
            "genre" -> candidate.item.genres.any { it.trim().lowercase() == wanted }
            "status" -> candidate.status.trim().lowercase() == wanted ||
                candidate.item.statusLabel?.trim()?.lowercase() == wanted
            else -> false
        }
        return candidates.filter(::matches)
            .map { it.item }
            .distinctBy { it.id }
            .take(MAX_ITEMS)
    }

    /** Valeurs de règle réellement présentes localement (pour l'éditeur). */
    fun availableRuleValues(
        candidates: List<LivingCandidate>,
    ): Map<String, List<String>> {
        fun clean(values: List<String>): List<String> = values
            .map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
            .take(24)
        return mapOf(
            "category" to clean(candidates.map { it.category }),
            "genre" to clean(candidates.flatMap { it.item.genres }),
            "status" to clean(candidates.map { it.status }),
        )
    }

    /** Vrai si l'entrée est une entrée tranche 2 (bloc/collection/recherche). */
    fun isEs2Entry(key: String): Boolean = key.startsWith(ES2_PREFIX)

    private fun parsePayload(raw: String): JSONObject? {
        if (raw.isBlank()) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        // Version future inconnue : on ignore proprement, sans crash.
        if (obj.optInt("v", PAYLOAD_VERSION) > PAYLOAD_VERSION) return null
        return obj
    }

    /** Ensemble de chaînes borné ; payload ancien/absent = vide (compat). */
    private fun decodeStringSet(array: JSONArray?): Set<String> {
        if (array == null) return emptySet()
        val out = linkedSetOf<String>()
        for (i in 0 until minOf(array.length(), 8)) {
            array.optString(i).trim().take(24).takeIf { it.isNotEmpty() }?.let { out += it }
        }
        return out
    }

    private fun encodeItems(items: List<SearchItemUi>): JSONArray {
        val array = JSONArray()
        items.distinctBy { it.id }.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title.take(160))
                    .put("poster", item.posterUrl ?: JSONObject.NULL)
                    .put("banner", item.bannerUrl ?: JSONObject.NULL)
                    .put("subtitle", item.subtitle?.take(160) ?: JSONObject.NULL)
                    .put("rating", item.rating ?: JSONObject.NULL)
                    .put("source", item.sourcePkg)
                    .put("year", item.year ?: JSONObject.NULL),
            )
        }
        return array
    }

    private fun decodeItems(array: JSONArray?): List<SearchItemUi> {
        if (array == null) return emptyList()
        val out = ArrayList<SearchItemUi>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
            out += SearchItemUi(
                id = id, title = title,
                posterUrl = obj.optString("poster").takeIf { it.isNotBlank() && it != "null" },
                bannerUrl = obj.optString("banner").takeIf { it.isNotBlank() && it != "null" },
                subtitle = obj.optString("subtitle").takeIf { it.isNotBlank() && it != "null" },
                rating = if (obj.has("rating") && !obj.isNull("rating")) {
                    obj.optDouble("rating").takeIf { it.isFinite() }
                } else {
                    null
                },
                sourcePkg = obj.optString("source"),
                year = if (obj.has("year") && !obj.isNull("year")) obj.optInt("year") else null,
            )
        }
        return out.distinctBy { it.id }
    }
}
