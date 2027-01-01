package dev.endlesssea.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.esCardAccessibilityLabel
import dev.endlesssea.app.ui.components.esCardSemantics
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.app.ui.search.SearchItemUi
import kotlinx.coroutines.delay

/**
 * Rendus des variantes de carrousel (tranche 14, chantier G).
 *
 * Chaque variante du registre a une branche ici ou dans
 * `HomeSections.kt` (`classic`, `portrait`, `affiches`) ; les axes
 * fins viennent de [CarouselRenderParams] résolu depuis les params de
 * la famille `carousel` et sont réellement lus par les rendus :
 * auto-défilement et délai, actions, indicateurs, nombre de titres,
 * hauteur, badges, méta, synopsis, lignes de titre, bouton pause.
 * Images toujours bornées via [SafeAsyncImage] (cible dp), aucun
 * flou plein écran, listes paresseuses à clés stables, cibles ≥ 48 dp.
 */

@Composable
internal fun HomeHeroCarousel(
    variant: String,
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    heroScale: Float,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    /** Params bruts de la famille `carousel` (document UI). */
    params: Map<String, String> = emptyMap(),
    /** Grand héros plein écran, avec la barre d'accueil superposée. */
    immersive: Boolean = false,
) {
    val render = carouselRenderParams(variant, params)
    val bounded = items.take(render.maxItems.coerceAtLeast(0))
    if (bounded.isEmpty() || render.variant == "none") return
    val scroll = autoScroll && render.autoScroll
    val configuredHeight = (render.heroHeightDp * heroScale).toInt()
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    // Full bleed controls edge treatment, not height. Presets previously
    // expanded some heroes to nearly the whole screen, hiding the first rows.
    val pagerHeight = if (immersive) responsiveHeroMaxHeight(screenHeight) else configuredHeight
    val heroMaxHeight = if (immersive) responsiveHeroMaxHeight(screenHeight) else 560
    // Hauteur explicite seulement : sinon chaque rangée garde sa
    // géométrie propre (défaut = rendu actuel).
    val rowHeight = if ("hero_height" in params) render.heroHeightDp else null
    when (render.variant) {
        "portrait" -> PortraitCarousel(
            items = bounded, onClick = onClick, onAdd = onAdd, render = render,
        )
        "affiches" -> PosterPeekCarousel(
            items = bounded, onClick = onClick, onPlay = onPlay, onAdd = onAdd,
            render = render, autoScroll = scroll,
        )
        "cinematic" -> CinematicCarousel(
            items = bounded, autoScroll = scroll,
            heightDp = pagerHeight.coerceIn(240, heroMaxHeight),
            onClick = onClick, onPlay = onPlay, onAdd = onAdd, render = render,
        )
        "landscape" -> LandscapeCarousel(
            items = bounded, onClick = onClick, onAdd = onAdd,
            render = render, heightOverride = rowHeight,
        )
        "top10" -> Top10Carousel(
            items = bounded, onClick = onClick, onAdd = onAdd,
            render = render, heightOverride = rowHeight,
        )
        "minimal" -> MinimalCarousel(
            items = bounded, autoScroll = scroll, onClick = onClick,
            render = render,
            heightDp = pagerHeight.coerceIn(100, 260),
        )
        "spotlight", "panorama", "ambient", "hero_tv" -> PagerHeroCarousel(
            items = bounded, autoScroll = scroll,
            heightDp = pagerHeight.coerceIn(160, heroMaxHeight),
            onClick = onClick, onPlay = onPlay, onAdd = onAdd, render = render,
        )
        "shelf" -> ShelfCarousel(bounded, onClick, onAdd, render, rowHeight)
        "editorial_top" -> EditorialTopCarousel(bounded, onClick, onAdd, render, rowHeight)
        "collections" -> CollectionsCarousel(bounded, onClick, render, rowHeight)
        "resume_next" -> ResumeNextCarousel(bounded, onClick, onAdd, render, rowHeight)
        "pinned_searches" -> PinnedSearchesCarousel(bounded, onClick, render, rowHeight)
        "poster_wall" -> PosterWallCarousel(bounded, onClick, render, rowHeight)
        "mosaic" -> MosaicCarousel(bounded, onClick, render, rowHeight)
        "genre_hubs" -> GenreHubsCarousel(bounded, onClick, render, rowHeight)
        "queue_next" -> QueueNextCarousel(bounded, onClick, render, rowHeight)
        "calendar_day" -> CalendarDayCarousel(bounded, onClick, onAdd, render, rowHeight)
        else -> FeaturedBanner(
            items = bounded, autoScroll = scroll,
            heightDp = pagerHeight.coerceIn(180, 560),
            onClick = onClick, onPlay = onPlay, onAdd = onAdd, render = render,
        )
    }
}

/**
 * Vrai si la route courante est active (lifecycle RESUMED). Sert à
 * pauser l'auto-défilement hors écran / fiche ouverte / arrière-plan.
 */
@Composable
internal fun rememberRouteResumed(): Boolean {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(
            lifecycle.currentState.isAtLeast(
                androidx.lifecycle.Lifecycle.State.RESUMED,
            ),
        )
    }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(
                androidx.lifecycle.Lifecycle.State.RESUMED,
            )
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return resumed
}

/**
 * Auto-défilement partagé : délai paramétrable (borné par
 * [carouselRenderParams]), pause route inactive, interaction, D-pad
 * et bouton pause ; le délai redémarre après chaque changement de
 * page, swipe manuel compris.
 */
@Composable
internal fun rememberCarouselAutoScroll(
    pager: PagerState,
    enabled: Boolean,
    pageCount: Int,
    delayMs: Long = CAROUSEL_AUTO_SCROLL_MS,
    paused: Boolean = false,
) {
    val routeResumed = rememberRouteResumed()
    val keyboardActive = dev.endlesssea.app.ui.focus.rememberEsKeyboardActive()
    val effectiveEnabled = enabled && !keyboardActive && !paused
    val currentPage = pager.currentPage
    LaunchedEffect(effectiveEnabled, pageCount, routeResumed, currentPage, delayMs) {
        if (!carouselAutoScrollActive(
                effectiveEnabled, pageCount, routeResumed, scrollInProgress = false,
            )
        ) {
            return@LaunchedEffect
        }
        while (true) {
            delay(delayMs.coerceIn(3_000L, 15_000L))
            if (!carouselAutoScrollActive(
                    effectiveEnabled, pageCount, routeResumed, pager.isScrollInProgress,
                )
            ) {
                continue
            }
            pager.animateScrollToPage((pager.currentPage + 1) % pageCount)
            break
        }
    }
}

@Composable
internal fun CarouselIndicators(
    count: Int,
    current: Int,
    render: CarouselRenderParams,
    modifier: Modifier = Modifier,
    onDark: Boolean = true,
) {
    if (!render.showIndicators || count <= 1) return
    val label = "${t("Page")} ${current + 1} / $count"
    val active = if (onDark) Color.White else MaterialTheme.colorScheme.primary
    val inactive = if (onDark) {
        Color.White.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    when (render.indicatorStyle) {
        "bar" -> Box(
            modifier.width(72.dp).height(4.dp)
                .clip(RoundedCornerShape(2.dp)).background(inactive)
                .semantics { contentDescription = label },
        ) {
            Box(
                Modifier.fillMaxWidth((current + 1).toFloat() / count)
                    .height(4.dp).clip(RoundedCornerShape(2.dp)).background(active),
            )
        }
        "dots" -> Row(
            modifier.semantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            dev.endlesssea.app.ui.components.EsSurfaceLogic
                .carouselIndicatorWindow(count, current)
                .forEach { i ->
                    Box(
                        Modifier.size(if (i == current) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (i == current) active else inactive),
                    )
                }
        }
        else -> Row(
            modifier.semantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            dev.endlesssea.app.ui.components.EsSurfaceLogic
                .carouselIndicatorWindow(count, current)
                .forEach { i ->
                    Box(
                        Modifier.width(if (i == current) 18.dp else 7.dp)
                            .height(4.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (i == current) active else inactive),
                    )
                }
        }
    }
}

@Composable
internal fun CarouselPauseButton(
    paused: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = Color(0x990A0E18),
        contentColor = Color.White,
        modifier = modifier,
    ) {
        IconButton(
            onClick = onToggle,
            modifier = Modifier.size(48.dp).minimumInteractiveComponentSize()
                .testTag("home_carousel_pause_button"),
        ) {
            Icon(
                if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = t(
                    if (paused) "Reprendre le défilement" else "Mettre le défilement en pause",
                ),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

internal fun carouselMetaLine(item: SearchItemUi): String = buildList {
    item.year?.let { add(it.toString()) }
    item.rating?.let { add("★ %.1f".format(it)) }
    item.audioLangs.firstOrNull()?.let { add(it) }
    item.genres.firstOrNull()?.let { add(it) }
}.distinct().joinToString(" · ")

internal fun carouselBadgeText(item: SearchItemUi, render: CarouselRenderParams): String? {
    if (!render.showBadges) return null
    return when (render.badgeStyle) {
        "language" -> item.audioLangs.firstOrNull()
            ?: dev.endlesssea.app.ui.details.LanguageMatch.shortBadge(item.subtitle)
        "genre" -> item.genres.firstOrNull()
        "none" -> null
        else -> item.rating?.let { "★ %.1f".format(it) }
    }
}

@Composable
internal fun CarouselBadge(item: SearchItemUi, render: CarouselRenderParams, modifier: Modifier = Modifier) {
    val text = carouselBadgeText(item, render) ?: return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC0A0E18),
        contentColor = Color.White,
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (render.badgeStyle == "rating") {
                Icon(Icons.Filled.Star, null, Modifier.size(13.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    text.removePrefix("★ "),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Text(
                    text,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Actions hero honnêtes : le bouton principal ouvre la fiche (il le
 * dit, et « À voir » bascule réellement l'état de la bibliothèque active.
 * Les actions restent distinctes et conservent des cibles ≥ 48 dp.
 */
@Composable
internal fun CarouselActions(
    item: SearchItemUi,
    render: CarouselRenderParams,
    added: Boolean,
    onOpen: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    if (!render.showActions) return
    val scheme = MaterialTheme.colorScheme
    val height = if (large) 54.dp else 48.dp
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = { onPlay(item.id) },
            modifier = Modifier.height(height).minimumInteractiveComponentSize()
                .testTag("home_carousel_play_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = if (large) 20.dp else 16.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(21.dp))
            Spacer(Modifier.width(6.dp))
            Text(t("Regarder"), maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
        }
        if (render.actionsStyle == "icons") {
            Surface(
                onClick = { onAdd(item.id) },
                shape = RoundedCornerShape(16.dp),
                color = if (added) scheme.primaryContainer else scheme.surfaceContainerHigh.copy(alpha = 0.88f),
                contentColor = if (added) scheme.onPrimaryContainer else scheme.onSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.72f)),
                modifier = Modifier.size(height).minimumInteractiveComponentSize()
                    .testTag("home_carousel_add_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (added) Icons.Filled.Check else Icons.Filled.Bookmark,
                        t(if (added) "Retirer de À voir" else "Ajouter à À voir"),
                        Modifier.size(20.dp),
                    )
                }
            }
        } else {
            Button(
                onClick = { onAdd(item.id) },
                modifier = Modifier.height(height).minimumInteractiveComponentSize()
                    .testTag("home_carousel_add_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (added) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    contentColor = if (added) scheme.onPrimaryContainer else scheme.onSurface,
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.72f)),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Icon(if (added) Icons.Filled.Check else Icons.Filled.Bookmark, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t(if (added) "Ajouté" else "À voir"), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Titres déjà présents dans « À voir », fournis par la bibliothèque du profil actif. */
internal val LocalCarouselSavedIds = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }

/** État synchronisé avec Room, avec bascule optimiste immédiate au toucher. */
@Composable
internal fun rememberAddedIds(): Pair<Set<String>, (String) -> Unit> {
    val persisted = LocalCarouselSavedIds.current
    var overrides by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val visible = remember(persisted, overrides) {
        persisted.toMutableSet().apply {
            overrides.forEach { (id, saved) -> if (saved) add(id) else remove(id) }
        }.toSet()
    }
    return visible to { id: String ->
        val next = id !in visible
        overrides = overrides + (id to next)
    }
}

// ---------------------------------------------------------- pagers hero

/** Cinématique : backdrop plein cadre, titre éditorial, actions. */
@Composable
internal fun CinematicCarousel(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    heightDp: Int = 430,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams = carouselRenderParams("cinematic"),
) {
    PagerHeroCarousel(items, autoScroll, heightDp, onClick, onPlay, onAdd, render)
}

/**
 * Pager hero partagé : cinématique, projecteur, panorama, ambiant et
 * hero TV partagent la mécanique (auto-défilement pausé, indicateurs,
 * actions) mais pas la disposition.
 */
@Composable
internal fun PagerHeroCarousel(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    heightDp: Int,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams,
) {
    val pager = rememberPagerState(pageCount = { items.size })
    var paused by remember { mutableStateOf(false) }
    rememberCarouselAutoScroll(pager, autoScroll, items.size, render.autoDelayMs, paused)
    val (added, markAdded) = rememberAddedIds()
    val panorama = render.variant == "panorama"
    Box(
        Modifier.fillMaxWidth().height(heightDp.dp)
            .padding(horizontal = if (panorama) 16.dp else 0.dp)
            .testTag("home_carousel_${render.variant}"),
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            contentPadding = if (panorama) PaddingValues(horizontal = 28.dp) else PaddingValues(0.dp),
            pageSpacing = if (panorama) 12.dp else 0.dp,
        ) { page ->
            val item = items[page]
            Box(
                Modifier.fillMaxSize()
                    .then(
                        if (panorama) {
                            Modifier.clip(RoundedCornerShape(24.dp))
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .esFocusMemoryItem(item.id)
                        .esCardSemantics(
                            label = esCardAccessibilityLabel(item, spoiler = false),
                            onClick = { onClick(item.id) },
                        )
                        .clickable { onClick(item.id) },
                ) {
                    SafeAsyncImage(
                        url = item.bannerUrl ?: item.posterUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 900f, targetHeightDp = heightDp.toFloat(),
                    )
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.05f),
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            ),
                        ),
                    ),
                )
                if (render.variant == "spotlight") {
                    Surface(
                        modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(
                            t("À la une"),
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                CarouselBadge(
                    item, render,
                    Modifier.align(Alignment.TopEnd).padding(16.dp),
                )
                if (render.variant == "hero_tv") {
                    Row(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 24.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(Modifier.weight(1f)) {
                            HeroTextBlock(item, render, large = true)
                            Spacer(Modifier.height(14.dp))
                            CarouselActions(
                                item, render, item.id in added, onClick, onPlay,
                                { id -> markAdded(id); onAdd(id) }, large = true,
                            )
                        }
                        Spacer(Modifier.width(20.dp))
                        Box(
                            Modifier.size(width = 150.dp, height = 220.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                        ) {
                            SafeAsyncImage(
                                url = item.posterUrl ?: item.bannerUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                targetWidthDp = 150f, targetHeightDp = 220f,
                            )
                        }
                    }
                } else {
                    Column(
                        Modifier.align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                    ) {
                        HeroTextBlock(
                            item, render,
                            large = render.variant == "cinematic" ||
                                render.variant == "spotlight",
                        )
                        if (render.showActions) {
                            Spacer(Modifier.height(12.dp))
                            CarouselActions(
                                item, render, item.id in added, onClick, onPlay,
                                { id -> markAdded(id); onAdd(id) },
                            )
                        }
                    }
                }
            }
        }
        if (render.showPauseButton && items.size > 1) {
            CarouselPauseButton(
                paused = paused,
                onToggle = { paused = !paused },
                modifier = Modifier.align(Alignment.TopEnd)
                    .padding(top = 52.dp, end = 16.dp),
            )
        }
        CarouselIndicators(
            count = items.size, current = pager.currentPage, render = render,
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
        )
    }
}

@Composable
private fun HeroTextBlock(item: SearchItemUi, render: CarouselRenderParams, large: Boolean) {
    val meta = carouselMetaLine(item)
    if (render.showMeta && meta.isNotBlank()) {
        Text(
            meta,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
    }
    Text(
        t(item.title),
        style = if (large) {
            MaterialTheme.typography.headlineMedium
        } else {
            MaterialTheme.typography.titleLarge
        },
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = render.titleLines, overflow = TextOverflow.Ellipsis,
    )
    val synopsis = item.subtitle?.takeIf {
        it.isNotBlank() &&
            dev.endlesssea.app.ui.details.LanguageMatch.shortBadge(it) == null
    }
    if (render.showSynopsis && !synopsis.isNullOrBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            synopsis,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Minimal : bandeau compact, vignette + titre, défilement doux. */
@Composable
internal fun MinimalCarousel(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    onClick: (String) -> Unit,
    render: CarouselRenderParams = carouselRenderParams("minimal"),
    heightDp: Int = 132,
) {
    val pager = rememberPagerState(pageCount = { items.size })
    var paused by remember { mutableStateOf(false) }
    rememberCarouselAutoScroll(pager, autoScroll, items.size, render.autoDelayMs, paused)
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(heightDp.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
            .testTag("home_carousel_minimal"),
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val item = items[page]
            Row(
                Modifier.fillMaxSize()
                    .esCardSemantics(
                        label = esCardAccessibilityLabel(item, spoiler = false),
                        onClick = { onClick(item.id) },
                    )
                    .clickable { onClick(item.id) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(width = 72.dp, height = 104.dp).clip(RoundedCornerShape(12.dp))) {
                    SafeAsyncImage(
                        url = item.posterUrl ?: item.bannerUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 72f, targetHeightDp = 104f,
                    )
                    CarouselBadge(item, render, Modifier.align(Alignment.TopEnd).padding(4.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t(item.title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = render.titleLines, overflow = TextOverflow.Ellipsis,
                    )
                    val meta = carouselMetaLine(item)
                    if (render.showMeta && meta.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    Icons.Filled.Info, contentDescription = t("Voir la fiche"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        if (render.showPauseButton && items.size > 1) {
            CarouselPauseButton(
                paused, { paused = !paused },
                Modifier.align(Alignment.TopEnd).padding(8.dp),
            )
        }
        CarouselIndicators(
            items.size, pager.currentPage, render,
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 10.dp),
            onDark = false,
        )
    }
}

// ------------------------------------------------------------- rangées

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CarouselPosterTile(
    item: SearchItemUi,
    widthDp: Int,
    heightDp: Int,
    render: CarouselRenderParams,
    onClick: (String) -> Unit,
    showTitle: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        Modifier.width(widthDp.dp).esFocusMemoryItem(item.id)
            .esCardSemantics(
                label = esCardAccessibilityLabel(item, spoiler = false),
                onClick = { onClick(item.id) },
                onLongClick = onLongClick,
            )
            .combinedClickable(
                onClick = { onClick(item.id) },
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            Modifier.fillMaxWidth().height(heightDp.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            SafeAsyncImage(
                url = item.posterUrl ?: item.bannerUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthDp = widthDp.toFloat(), targetHeightDp = heightDp.toFloat(),
            )
            CarouselBadge(item, render, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        if (showTitle) {
            Text(
                t(item.title),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = render.titleLines, overflow = TextOverflow.Ellipsis,
            )
            val meta = carouselMetaLine(item)
            if (render.showMeta && meta.isNotBlank()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CarouselLandscapeTile(
    item: SearchItemUi,
    widthDp: Int,
    heightDp: Int,
    render: CarouselRenderParams,
    onClick: (String) -> Unit,
    progress: Boolean = false,
    dateChip: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        Modifier.width(widthDp.dp).esFocusMemoryItem(item.id)
            .esCardSemantics(
                label = esCardAccessibilityLabel(item, spoiler = false),
                onClick = { onClick(item.id) },
                onLongClick = onLongClick,
            )
            .combinedClickable(onClick = { onClick(item.id) }, onLongClick = onLongClick),
    ) {
        Box(
            Modifier.fillMaxWidth().height(heightDp.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            SafeAsyncImage(
                url = item.bannerUrl ?: item.posterUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthDp = widthDp.toFloat(), targetHeightDp = heightDp.toFloat(),
            )
            CarouselBadge(item, render, Modifier.align(Alignment.TopEnd).padding(8.dp))
            if (dateChip) {
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CalendarMonth, null, Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            item.subtitle?.takeIf { it.length <= 18 }
                                ?: item.year?.toString() ?: t("Sortie"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                        )
                    }
                }
            }
            if (progress) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x990A0E18),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, t("Reprendre"), Modifier.size(24.dp))
                    }
                }
                item.progress?.let { value ->
                    LinearProgressIndicator(
                        progress = { value.coerceIn(0f, 1f) },
                        modifier = Modifier.align(Alignment.BottomStart)
                            .fillMaxWidth().height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.35f),
                    )
                }
            }
        }
        Text(
            t(item.title),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = render.titleLines, overflow = TextOverflow.Ellipsis,
        )
        val meta = carouselMetaLine(item)
        if (render.showMeta && meta.isNotBlank()) {
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RowActionsUnder(
    item: SearchItemUi,
    render: CarouselRenderParams,
    added: Set<String>,
    markAdded: (String) -> Unit,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit,
) {
    if (render.showActions) {
        Spacer(Modifier.height(6.dp))
        CarouselActions(
            item, render.copy(actionsStyle = "icons"), item.id in added,
            onClick, onClick, { id -> markAdded(id); onAdd(id) },
        )
    }
}

/** Paysage riche : cartes 16:9 défilantes, note et méta sous l'image. */
@Composable
internal fun LandscapeCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit = {},
    render: CarouselRenderParams = carouselRenderParams("landscape"),
    heightOverride: Int? = null,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
) {
    val height = (heightOverride ?: 148).coerceIn(96, 320)
    val width = (height * 16 / 9).coerceIn(180, 420)
    val (added, markAdded) = rememberAddedIds()
    val itemKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "landscape",
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_landscape"),
    ) {
        itemsIndexed(items, key = { index, _ -> itemKeys[index] }) { _, item ->
            Column {
                CarouselLandscapeTile(item, width, height, render, onClick, onLongClick = { onLongClick?.invoke(item) })
                RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
            }
        }
    }
}

/** Top 10 : grand numéro éditorial + affiche. */
@Composable
internal fun Top10Carousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit = {},
    render: CarouselRenderParams = carouselRenderParams("top10"),
    heightOverride: Int? = null,
) {
    val topItems = items.take(10)
    val posterHeight = (heightOverride ?: 156).coerceIn(110, 300)
    val posterWidth = (posterHeight * 2 / 3).coerceIn(80, 200)
    val (added, markAdded) = rememberAddedIds()
    val itemKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        topItems.map { it.id }, prefix = "top10",
    )
    Column(Modifier.testTag("home_carousel_top10")) {
        Text(
            t("Top 10"),
            Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LazyRow(
            modifier = Modifier.esFocusRestorer(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(topItems, key = { index, _ -> itemKeys[index] }) { index, item ->
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${index + 1}",
                            fontSize = 64.sp, lineHeight = 64.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(4.dp))
                        CarouselPosterTile(item, posterWidth, posterHeight, render, onClick)
                    }
                    RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
                }
            }
        }
    }
}

@Composable
internal fun ShelfCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
) {
    val height = (heightOverride ?: 168).coerceIn(110, 300)
    val width = (height * 2 / 3).coerceIn(80, 200)
    val (added, markAdded) = rememberAddedIds()
    val keys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "shelf",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_shelf"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(items, key = { i, _ -> keys[i] }) { _, item ->
            Column {
                CarouselPosterTile(
                    item, width, height, render, onClick, showTitle = false,
                    onLongClick = { onLongClick?.invoke(item) },
                )
                // Planche d'étagère sous l'affiche.
                Box(
                    Modifier.width((width + 12).dp).height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Text(
                    t(item.title),
                    Modifier.width(width.dp).padding(top = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = render.titleLines, overflow = TextOverflow.Ellipsis,
                )
                RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
            }
        }
    }
}

@Composable
internal fun EditorialTopCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
) {
    val height = (heightOverride ?: 158).coerceIn(100, 300)
    val width = (height * 16 / 9).coerceIn(200, 420)
    val (added, markAdded) = rememberAddedIds()
    val keys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "editorial-top",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_editorial_top"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(items, key = { i, _ -> keys[i] }) { index, item ->
            Column {
                Row(verticalAlignment = Alignment.Top) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${index + 1}",
                            fontSize = 40.sp, lineHeight = 40.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Box(
                            Modifier.width(28.dp).height(3.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    CarouselLandscapeTile(item, width, height, render, onClick, onLongClick = { onLongClick?.invoke(item) })
                }
                RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollectionsCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
) {
    val groups = items.chunked(4)
    val cardHeight = (heightOverride ?: 220).coerceIn(150, 360)
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_collections"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(groups, key = { i, g -> "collection-$i-${g.first().id}" }) { _, group ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier.width(220.dp),
            ) {
                Column(Modifier.padding(10.dp)) {
                    group.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { item ->
                                Box(
                                    Modifier.weight(1f)
                                        .height(((cardHeight - 70) / 2).dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .esCardSemantics(
                                            label = esCardAccessibilityLabel(item, false),
                                            onClick = { onClick(item.id) },
                                            onLongClick = { onLongClick?.invoke(item) },
                                        )
                                        .combinedClickable(
                                            onClick = { onClick(item.id) },
                                            onLongClick = { onLongClick?.invoke(item) },
                                        ),
                                ) {
                                    SafeAsyncImage(
                                        url = item.posterUrl ?: item.bannerUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        targetWidthDp = 100f, targetHeightDp = 90f,
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(
                        t(group.first().title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (render.showMeta && group.size > 1) {
                        Text(
                            "+ ${group.size - 1} ${t("titres")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ResumeNextCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val height = (heightOverride ?: 148).coerceIn(96, 300)
    val width = (height * 16 / 9).coerceIn(200, 420)
    val (added, markAdded) = rememberAddedIds()
    val keys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "resume-next",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_resume_next"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { i, _ -> keys[i] }) { _, item ->
            Column {
                CarouselLandscapeTile(
                    item, width, height, render, onClick, progress = true,
                )
                RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
            }
        }
    }
}

@Composable
internal fun PinnedSearchesCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val cardHeight = (heightOverride ?: 76).coerceIn(64, 160)
    val keys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "pinned-searches",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_pinned_searches"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items, key = { i, _ -> keys[i] }) { _, item ->
            Surface(
                onClick = { onClick(item.id) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier.width(250.dp).height(cardHeight.dp)
                    .esFocusMemoryItem(item.id),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Search, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.size(width = 38.dp, height = 54.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        SafeAsyncImage(
                            url = item.posterUrl ?: item.bannerUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            targetWidthDp = 38f, targetHeightDp = 54f,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            t(item.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = render.titleLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (render.showMeta) {
                                carouselMetaLine(item).ifBlank { t("Épinglé") }
                            } else {
                                t("Épinglé")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PosterWallCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
    onLongClick: ((SearchItemUi) -> Unit)? = null,
) {
    val tileHeight = (heightOverride ?: 150).coerceIn(100, 300)
    var visibleCount by remember(items.size, items.firstOrNull()?.id) {
        mutableStateOf(minOf(9, items.size))
    }
    Column(
        Modifier.padding(horizontal = 16.dp).testTag("home_carousel_poster_wall"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.take(visibleCount).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    Box(
                        Modifier.weight(1f).height(tileHeight.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .esCardSemantics(
                                label = esCardAccessibilityLabel(item, false),
                                onClick = { onClick(item.id) },
                                onLongClick = { onLongClick?.invoke(item) },
                            )
                            .combinedClickable(
                                onClick = { onClick(item.id) },
                                onLongClick = { onLongClick?.invoke(item) },
                            ),
                    ) {
                        SafeAsyncImage(
                            url = item.posterUrl ?: item.bannerUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            targetWidthDp = 140f,
                            targetHeightDp = tileHeight.toFloat(),
                        )
                        CarouselBadge(
                            item, render,
                            Modifier.align(Alignment.TopEnd).padding(5.dp),
                        )
                        if (render.showMeta) {
                            Box(
                                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)),
                                        ),
                                    )
                                    .padding(8.dp),
                            ) {
                                Text(
                                    t(item.title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = render.titleLines,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (visibleCount < items.size) {
            Button(
                onClick = { visibleCount = (visibleCount + 9).coerceAtMost(items.size) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("home_poster_wall_show_more"),
            ) {
                Text(t("Afficher la suite") + " (${items.size - visibleCount})")
            }
        }
    }
}

@Composable
internal fun MosaicCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val bigHeight = (heightOverride ?: 250).coerceIn(170, 380)
    val columns = items.chunked(2)
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_mosaic"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(columns, key = { i, c -> "mosaic-$i-${c.first().id}" }) { index, column ->
            Column(
                Modifier.width(if (index % 2 == 0) 190.dp else 160.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                column.forEachIndexed { position, item ->
                    val height = when {
                        index % 2 == 0 && position == 0 -> bigHeight
                        index % 2 == 0 -> bigHeight / 2
                        else -> (bigHeight * 3) / 4
                    }
                    Box(
                        Modifier.fillMaxWidth().height(height.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .esCardSemantics(
                                label = esCardAccessibilityLabel(item, false),
                                onClick = { onClick(item.id) },
                            )
                            .clickable { onClick(item.id) },
                    ) {
                        SafeAsyncImage(
                            url = if (position == 0) {
                                item.bannerUrl ?: item.posterUrl
                            } else {
                                item.posterUrl ?: item.bannerUrl
                            },
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            targetWidthDp = 190f, targetHeightDp = height.toFloat(),
                        )
                        CarouselBadge(
                            item, render,
                            Modifier.align(Alignment.TopEnd).padding(6.dp),
                        )
                        Box(
                            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                                    ),
                                )
                                .padding(10.dp),
                        ) {
                            Text(
                                t(item.title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = render.titleLines,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GenreHubsCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val groups = items.groupBy { it.genres.firstOrNull() ?: t("Autres") }
        .entries.take(12)
    val height = (heightOverride ?: 240).coerceIn(160, 380)
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_genre_hubs"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(groups, key = { _, e -> "hub-${e.key}" }) { _, entry ->
            val first = entry.value.first()
            Box(
                Modifier.width(200.dp).height(height.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .esCardSemantics(
                        label = "${entry.key} · ${entry.value.size} ${t("titres")}",
                        onClick = { onClick(first.id) },
                    )
                    .clickable { onClick(first.id) },
            ) {
                SafeAsyncImage(
                    url = first.bannerUrl ?: first.posterUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    targetWidthDp = 200f, targetHeightDp = height.toFloat(),
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
                        ),
                    ),
                )
                Column(
                    Modifier.align(Alignment.BottomStart).padding(14.dp),
                ) {
                    Text(
                        entry.key,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (render.showMeta) {
                        Text(
                            "${entry.value.size} ${t("titres")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun QueueNextCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val rowHeight = (heightOverride ?: 76).coerceIn(64, 140)
    var visibleCount by remember(items.size, items.firstOrNull()?.id) {
        mutableStateOf(minOf(5, items.size))
    }
    Column(
        Modifier.padding(horizontal = 16.dp).testTag("home_carousel_queue_next"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.take(visibleCount).forEachIndexed { index, item ->
            Surface(
                onClick = { onClick(item.id) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth().height(rowHeight.dp)
                    .esFocusMemoryItem(item.id),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(34.dp),
                    )
                    Box(
                        Modifier.size(width = 42.dp, height = 60.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        SafeAsyncImage(
                            url = item.posterUrl ?: item.bannerUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            targetWidthDp = 42f, targetHeightDp = 60f,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            t(item.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = render.titleLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = carouselMetaLine(item)
                        if (render.showMeta && meta.isNotBlank()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    CarouselBadge(item, render)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.PlayArrow, t("Ouvrir"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        if (visibleCount < items.size) {
            Button(
                onClick = { visibleCount = (visibleCount + 5).coerceAtMost(items.size) },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("home_queue_show_more"),
            ) {
                Text(t("Afficher la suite") + " (${items.size - visibleCount})")
            }
        }
    }
}

@Composable
internal fun CalendarDayCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit,
    render: CarouselRenderParams,
    heightOverride: Int?,
) {
    val height = (heightOverride ?: 148).coerceIn(96, 300)
    val width = (height * 16 / 9).coerceIn(200, 420)
    val (added, markAdded) = rememberAddedIds()
    val keys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "calendar-day",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_calendar_day"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { i, _ -> keys[i] }) { _, item ->
            Column {
                CarouselLandscapeTile(
                    item, width, height, render, onClick, dateChip = true,
                )
                RowActionsUnder(item, render, added, markAdded, onClick, onAdd)
            }
        }
    }
}
