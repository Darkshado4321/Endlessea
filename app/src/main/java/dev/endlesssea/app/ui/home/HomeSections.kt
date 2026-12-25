package dev.endlesssea.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.components.esCardAccessibilityLabel
import dev.endlesssea.app.ui.components.esCardSemantics
import dev.endlesssea.app.ui.details.LanguageMatch
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.app.ui.plus.quickDetailsOnFocus
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Bannière classique de l'accueil. Les axes fins du carrousel
 * (actions, indicateurs, badges, méta, synopsis, délai, pause)
 * viennent de [render] et sont réellement lus ici.
 */
@Composable
internal fun FeaturedBanner(
    items: List<SearchItemUi>,
    autoScroll: Boolean,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit,
    onAdd: (String) -> Unit,
    heightDp: Int = 310,
    render: CarouselRenderParams = carouselRenderParams("classic"),
) {
    val pager = rememberPagerState(pageCount = { items.size })
    var paused by remember { mutableStateOf(false) }
    rememberCarouselAutoScroll(pager, autoScroll, items.size, render.autoDelayMs, paused)
    val (added, markAdded) = rememberAddedIds()

    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(26.dp))
            .testTag("home_carousel_classic"),
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().esFocusMemoryItem(item.id)
                        .esCardSemantics(
                            label = esCardAccessibilityLabel(item, spoiler = false),
                            onClick = { onClick(item.id) },
                        )
                        .clickable { onClick(item.id) },
                ) {
                    SafeAsyncImage(
                        url = item.bannerUrl ?: item.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        targetWidthDp = 900f, targetHeightDp = heightDp.toFloat(),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.14f),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.90f),
                                ),
                            ),
                        ),
                )
                CarouselBadge(
                    item, render,
                    Modifier.align(Alignment.TopEnd).padding(14.dp),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    val meta = carouselMetaLine(item)
                    if (render.showMeta && meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        t(item.title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = render.titleLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val blurb = item.subtitle?.takeIf { LanguageMatch.shortBadge(it) == null }
                    if (render.showSynopsis && !blurb.isNullOrBlank()) {
                        Text(
                            blurb,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (render.showActions) {
                        Spacer(Modifier.height(10.dp))
                        CarouselActions(
                            item, render, item.id in added, onPlay,
                            { id -> markAdded(id); onAdd(id) },
                        )
                    }
                }
            }
        }
        if (render.showPauseButton && items.size > 1) {
            CarouselPauseButton(
                paused, { paused = !paused },
                Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 14.dp),
            )
        }
        CarouselIndicators(
            items.size, pager.currentPage, render,
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
internal fun PosterPeekCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onPlay: (String) -> Unit = onClick,
    onAdd: (String) -> Unit = {},
    render: CarouselRenderParams = carouselRenderParams("affiches"),
    autoScroll: Boolean = false,
) {
    val pager = rememberPagerState(pageCount = { items.size })
    var paused by remember { mutableStateOf(false) }
    rememberCarouselAutoScroll(pager, autoScroll, items.size, render.autoDelayMs, paused)
    val (added, markAdded) = rememberAddedIds()
    Box(Modifier.testTag("home_carousel_affiches")) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 48.dp),
            pageSpacing = 12.dp,
        ) { page ->
            val item = items[page]
            Column(
                Modifier.fillMaxWidth().esFocusMemoryItem(item.id)
                    .esCardSemantics(
                        label = esCardAccessibilityLabel(item, spoiler = false),
                        onClick = { onClick(item.id) },
                    )
                    .clickable { onClick(item.id) },
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(0.72f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    SafeAsyncImage(
                        url = item.posterUrl ?: item.bannerUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 360f, targetHeightDp = 500f,
                    )
                    CarouselBadge(
                        item, render,
                        Modifier.align(Alignment.TopEnd).padding(8.dp),
                    )
                }
                Text(
                    t(item.title),
                    Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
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
                if (render.showActions) {
                    Spacer(Modifier.height(6.dp))
                    CarouselActions(
                        item, render, item.id in added, onPlay,
                        { id -> markAdded(id); onAdd(id) },
                    )
                }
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
            Modifier.align(Alignment.BottomEnd).padding(12.dp),
            onDark = false,
        )
    }
}

@Composable
internal fun PortraitCarousel(
    items: List<SearchItemUi>,
    onClick: (String) -> Unit,
    onAdd: (String) -> Unit = {},
    render: CarouselRenderParams = carouselRenderParams("portrait"),
) {
    val cardGap by UiTuning.cardGap.collectAsStateWithLifecycle()
    val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
    val (added, markAdded) = rememberAddedIds()
    val itemKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        items.map { it.id }, prefix = "portrait",
    )
    LazyRow(
        modifier = Modifier.esFocusRestorer().testTag("home_carousel_portrait"),
        horizontalArrangement = Arrangement.spacedBy(cardGap.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        itemsIndexed(items, key = { index, _ -> itemKeys[index] }) { _, item ->
            Column {
                MediaCard(item = item, onClick = { onClick(item.id) }, resolution = cardResolution)
                if (render.showActions) {
                    Spacer(Modifier.height(6.dp))
                    CarouselActions(
                        item, render.copy(actionsStyle = "icons"),
                        item.id in added, onClick,
                        { id -> markAdded(id); onAdd(id) },
                    )
                }
            }
        }
    }
}

/**
 * Rangée d'accueil. Le style de rangée ([rowStyle], param `row_style`
 * de la famille `home` ou défaut de la variante d'accueil) change
 * réellement la disposition : affiches, paysage, classée, grille,
 * liste dense, éditoriale, étagère, mur, texte seul, collections.
 * [compact] réduit aussi les cartes, pas seulement le titre.
 */
@Composable
fun MediaRow(
    title: String,
    items: List<SearchItemUi>,
    onMediaClick: (String) -> Unit,
    iconUrl: String? = null,
    onSeeAll: (() -> Unit)? = null,
    onHide: (() -> Unit)? = null,
    compact: Boolean = false,
    cardStyle: String? = null,
    cardSpec: dev.endlesssea.app.ui.components.CardStyleSpec? = null,
    onRetry: (() -> Unit)? = null,
    onSearchSource: (() -> Unit)? = null,
    /** Style de rangée (voir [ROW_STYLES]) ; défaut = affiches actuelles. */
    rowStyle: String = "poster_row",
    /** Nombre maximum de titres affichés (0 = tous). */
    maxItems: Int = 0,
    /** Compteur de titres à côté du titre de rangée. */
    showCount: Boolean = true,
    /** §tranche14-O : options propres à cette rangée (épingler, plafond…). */
    onOptions: (() -> Unit)? = null,
    /** Nature typée de la rangée, affichée en pastille si connue. */
    kindLabel: String? = null,
) {
    val rowContext = androidx.compose.ui.platform.LocalContext.current
    var quickItem by remember { mutableStateOf<SearchItemUi?>(null) }
    val style = normalizeRowStyle(rowStyle)
    val shown = if (maxItems > 0) items.take(maxItems) else items
    var visibleDenseItems by remember(shown.size, shown.firstOrNull()?.id, style) {
        mutableStateOf(minOf(6, shown.size))
    }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val showSourceIcons by UiTuning.showRowSourceIcons.collectAsStateWithLifecycle()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (iconUrl != null && showSourceIcons) {
                    SafeAsyncImage(
                        url = iconUrl,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
                        targetWidthDp = 22f, targetHeightDp = 22f,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    t(title),
                    style = if (compact) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!kindLabel.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            t(kindLabel),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                if (showCount && shown.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    ) {
                        Text(
                            "${shown.size}",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (onSeeAll != null) {
                TextButton(
                    onClick = onSeeAll,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(t("Tout voir"), color = MaterialTheme.colorScheme.primary)
                }
            }
            if (onHide != null || onOptions != null) {
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(48.dp).minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = t("Options de la section"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        if (onOptions != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(t("Options de la rangée")) },
                                leadingIcon = { Icon(Icons.Filled.MoreVert, null) },
                                onClick = { menuOpen = false; onOptions() },
                            )
                        }
                        if (onHide != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(t("Masquer cette section")) },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) },
                                onClick = { menuOpen = false; onHide() },
                            )
                        }
                    }
                }
            }
        }
        if (shown.isEmpty() && (onRetry != null || onSearchSource != null)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    t("Rien dans ce flux pour le moment. Essayez de rechercher un titre."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onSearchSource != null) {
                        Button(onClick = onSearchSource) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t("Rechercher"))
                        }
                    }
                    if (onRetry != null) {
                        TextButton(onClick = onRetry) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t("Réessayer"))
                        }
                    }
                }
            }
            return@Column
        }
        val render = carouselRenderParams("landscape")
        when (style) {
            "landscape_row" -> LandscapeCarousel(
                items = shown, onClick = onMediaClick, render = render,
                heightOverride = if (compact) 112 else 148,
            )
            "ranked_row" -> EditorialTopCarousel(
                items = shown, onClick = onMediaClick, onAdd = {},
                render = carouselRenderParams("editorial_top"),
                heightOverride = if (compact) 120 else 158,
            )
            "grid_row" -> PosterWallCarousel(
                items = shown, onClick = onMediaClick,
                render = carouselRenderParams("poster_wall")
                    .copy(showMeta = true, showBadges = true),
                heightOverride = if (compact) 120 else 170,
            )
            "wall_row" -> PosterWallCarousel(
                items = shown, onClick = onMediaClick,
                render = carouselRenderParams("poster_wall"),
                heightOverride = if (compact) 110 else 150,
            )
            "dense_list", "text_list" -> Column(
                Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                shown.take(visibleDenseItems).forEach { item ->
                    RowListItem(
                        item = item,
                        onClick = { onMediaClick(item.id) },
                        withPoster = style == "dense_list",
                        compact = compact,
                    )
                }
                if (visibleDenseItems < shown.size) {
                    TextButton(
                        onClick = {
                            visibleDenseItems =
                                (visibleDenseItems + 6).coerceAtMost(shown.size)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("home_media_row_show_more"),
                    ) {
                        Text(t("Afficher la suite") + " (${shown.size - visibleDenseItems})")
                    }
                }
            }
            "editorial_row" -> EditorialRow(shown, onMediaClick, compact)
            "shelf_row" -> ShelfCarousel(
                items = shown, onClick = onMediaClick, onAdd = {},
                render = carouselRenderParams("shelf"),
                heightOverride = if (compact) 132 else 168,
            )
            "collection_cards" -> CollectionsCarousel(
                items = shown, onClick = onMediaClick,
                render = carouselRenderParams("collections"),
                heightOverride = if (compact) 180 else 220,
            )
            else -> {
                // Rangée d'affiches historique ; en compact, les cartes
                // elles-mêmes rétrécissent (avant : seul le titre).
                if (compact) {
                    val keys = dev.endlesssea.app.ui.components
                        .rememberStableLazyKeys(shown.map { it.id }, prefix = title)
                    LazyRow(
                        modifier = Modifier.esFocusRestorer(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(shown, key = { i, _ -> keys[i] }) { _, item ->
                            CarouselPosterTile(
                                item, widthDp = 92, heightDp = 138,
                                render = carouselRenderParams("shelf"),
                                onClick = onMediaClick,
                            )
                        }
                    }
                } else {
                    val cardResolution =
                        dev.endlesssea.app.ui.components.rememberEsCardResolution()
                    val itemKeys = dev.endlesssea.app.ui.components
                        .rememberStableLazyKeys(shown.map { it.id }, prefix = title)
                    LazyRow(
                        modifier = Modifier.esFocusRestorer(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(
                            UiTuning.cardGap.collectAsStateWithLifecycle().value.dp,
                        ),
                    ) {
                        itemsIndexed(shown, key = { i, _ -> itemKeys[i] }) { _, item ->
                            Box(
                                Modifier.quickDetailsOnFocus(
                                    enabled = dev.endlesssea.app.ui.plus.PlusPrefs
                                        .quickDetailsEnabled(rowContext),
                                ) { quickItem = item },
                            ) {
                                MediaCard(
                                    item = item,
                                    onClick = { onMediaClick(item.id) },
                                    onLongClick = { quickItem = item },
                                    style = cardStyle, spec = cardSpec,
                                    resolution = cardResolution,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    quickItem?.let { item ->
        dev.endlesssea.app.ui.plus.QuickDetailsSheet(
            item = item,
            availability = dev.endlesssea.app.ui.plus.availabilityOf(
                offline = false,
                inLibrary = item.addedAt != null,
                progress = item.progress,
                unseenCount = item.unseenCount,
                sourceHealthy = null,
            ),
            onOpenFull = {
                quickItem = null
                onMediaClick(item.id)
            },
            onDismiss = { quickItem = null },
        )
    }
}

@Composable
private fun RowListItem(
    item: SearchItemUi,
    onClick: () -> Unit,
    withPoster: Boolean,
    compact: Boolean,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
            .height(if (compact) 56.dp else 72.dp)
            .esFocusMemoryItem(item.id),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (withPoster) {
                Box(
                    Modifier.size(width = 40.dp, height = 58.dp)
                        .clip(RoundedCornerShape(8.dp)),
                ) {
                    SafeAsyncImage(
                        url = item.posterUrl ?: item.bannerUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 40f, targetHeightDp = 58f,
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    t(item.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val meta = carouselMetaLine(item)
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item.rating?.let { rating ->
                Text(
                    "★ %.1f".format(rating),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Rangée éditoriale : un grand titre en avant, les suivants en affiches. */
@Composable
private fun EditorialRow(
    items: List<SearchItemUi>,
    onMediaClick: (String) -> Unit,
    compact: Boolean,
) {
    if (items.isEmpty()) return
    val lead = items.first()
    val rest = items.drop(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .height(if (compact) 170.dp else 220.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .esCardSemantics(
                    label = esCardAccessibilityLabel(lead, spoiler = false),
                    onClick = { onMediaClick(lead.id) },
                )
                .clickable { onMediaClick(lead.id) },
        ) {
            SafeAsyncImage(
                url = lead.bannerUrl ?: lead.posterUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthDp = 800f, targetHeightDp = 220f,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                    ),
                ),
            )
            Column(
                Modifier.align(Alignment.BottomStart).padding(16.dp),
            ) {
                val meta = carouselMetaLine(lead)
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    t(lead.title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (rest.isNotEmpty()) {
            val keys = dev.endlesssea.app.ui.components
                .rememberStableLazyKeys(rest.map { it.id }, prefix = "editorial-row")
            LazyRow(
                modifier = Modifier.esFocusRestorer(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(rest, key = { i, _ -> keys[i] }) { _, item ->
                    CarouselPosterTile(
                        item,
                        widthDp = if (compact) 92 else 112,
                        heightDp = if (compact) 138 else 168,
                        render = carouselRenderParams("shelf"),
                        onClick = onMediaClick,
                    )
                }
            }
        }
    }
}

/**
 * §chantier-M : état vide honnête. Avant, « Aucune extension installée »
 * s'affichait aussi quand des extensions existaient mais que le réseau
 * manquait ou que toutes les sources avaient échoué — avec pour seule
 * action Extensions, inutile hors ligne. Ici : cause dite, action locale
 * (téléchargements) toujours proposée.
 */
@Composable
internal fun EmptyHome(
    onBrowseExtensions: () -> Unit,
    extensionCount: Int = 0,
    availability: dev.endlesssea.core.net.NetworkAvailability =
        dev.endlesssea.core.net.NetworkAvailability.ONLINE,
    onOpenDownloads: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val offline = availability != dev.endlesssea.core.net.NetworkAvailability.ONLINE
    val title = when {
        extensionCount == 0 -> "Aucune extension installée"
        offline -> "Vous êtes hors ligne"
        else -> "Aucun catalogue disponible"
    }
    val message = when {
        extensionCount == 0 ->
            "Endless Sea ne contient aucune source en dur. Ajoutez un dépôt " +
                "d'extensions pour commencer — ou regardez vos téléchargements " +
                "et fichiers locaux, qui fonctionnent sans source ni réseau."
        offline -> availability.emptyStateMessage()
        else ->
            "Vos sources n'ont renvoyé aucun catalogue. Réessayez, ou " +
                "continuez avec votre bibliothèque et vos téléchargements."
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                t(title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onOpenDownloads,
                modifier = Modifier.testTag("home_empty_downloads_button"),
            ) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Mes téléchargements"), maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (extensionCount > 0) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("home_empty_retry_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(t("Réessayer"), maxLines = 1, softWrap = false)
                    }
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = onBrowseExtensions,
                    modifier = Modifier.testTag("home_empty_extensions_button"),
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Ouvrir Extensions"), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun ProviderRow(
    title: String,
    subtitle: String,
    iconUrl: String? = null,
    selected: Boolean,
    enabled: Boolean = true,
    health: dev.endlesssea.app.extensions.SourceHealthReport? = null,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconUrl != null) {
                SafeAsyncImage(url = iconUrl, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)), targetWidthDp = 36f, targetHeightDp = 36f)
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.padding(8.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    t(title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                val statusLabel = when (health?.status) {
                    dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> "OK · ${health.latencyMs} ms"
                    dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> t("Dégradé") + " · ${health.detail}"
                    dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> t("Source en panne — inutile d'insister")
                    dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> t("Vérification…")
                    else -> null
                }
                Text(
                    statusLabel ?: t(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = when (health?.status) {
                        dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> MaterialTheme.colorScheme.error
                        dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> MaterialTheme.colorScheme.tertiary
                        else -> if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

/**
 * §chantier H — « Reprendre la lecture » rend la variante de carte
 * historique déclarée ([dev.endlesssea.app.ui.components.HistoryCardSpec])
 * via la carte partagée, comme l'écran historique et les aperçus.
 * Défaut `bootiful` = carte paysage 185 dp actuelle, lecture en bouton
 * plein, retrait par appui long ; `regular`/`frosted` = lignes actuelles.
 * Les variantes nouvelles (reprise riche, ligne compacte, affiche +
 * progression, texte minimal) montrent progression, épisode/saison,
 * temps restant et actions reprendre/retirer selon leur déclaration.
 */
@Composable
internal fun ContinueWatchingRow(
    items: List<ContinueItemUi>,
    onContinue: (ContinueItemUi) -> Unit,
    onOpenDetails: (ContinueItemUi) -> Unit,
    /** (episodeId, mediaId) : le mediaId permet de retirer toute la serie que la carte represente. */
    onDeleteHistory: (String, String?) -> Unit,
    onOpenHistory: (() -> Unit)? = null,
    /** §max13-A : reporter la carte (sans effacer l'historique). */
    onSnooze: ((ContinueItemUi) -> Unit)? = null,
) {
    var pendingDelete by remember { mutableStateOf<ContinueItemUi?>(null) }
    var visibleRows by remember(items.size, items.firstOrNull()?.id) {
        mutableStateOf(minOf(5, items.size))
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                t("Reprendre la lecture"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onOpenHistory != null) {
                TextButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("home_continue_history_button"),
                ) {
                    Text(t("Historique"), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val cardStyle by UiTuning.historyCardStyle.collectAsStateWithLifecycle()
        val spec = dev.endlesssea.app.ui.components.HistoryCardSpec.forVariant(cardStyle)
        val gap by UiTuning.cardGap.collectAsStateWithLifecycle()
        val cardScale by UiTuning.cardScale.collectAsStateWithLifecycle()
        if (spec.isRowLayout(home = true)) {
            Column(
                Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(gap.dp),
            ) {
                items.take(visibleRows).forEach { item ->
                    ContinueWatchingEntry(
                        item = item,
                        variantId = cardStyle,
                        cardWidthDp = null,
                        onOpenDetails = { onOpenDetails(item) },
                        onPlay = { onContinue(item) },
                        onRequestDelete = { pendingDelete = item },
                        onSnooze = onSnooze?.let { snooze -> { snooze(item) } },
                    )
                }
                if (visibleRows < items.size) {
                    Button(
                        onClick = { visibleRows = (visibleRows + 5).coerceAtMost(items.size) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("home_continue_show_more"),
                    ) {
                        Text(t("Afficher la suite") + " (${items.size - visibleRows})")
                    }
                }
            }
        } else {
            val itemKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
                items.map { it.id }, prefix = "continue",
            )
            LazyRow(
                modifier = Modifier.esFocusRestorer(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(gap.dp),
            ) {
                itemsIndexed(items, key = { index, _ -> itemKeys[index] }) { _, item ->
                    ContinueWatchingEntry(
                        item = item,
                        variantId = cardStyle,
                        cardWidthDp = (185f * cardScale).toInt(),
                        onOpenDetails = { onOpenDetails(item) },
                        onPlay = { onContinue(item) },
                        onRequestDelete = { pendingDelete = item },
                        onSnooze = onSnooze?.let { snooze -> { snooze(item) } },
                    )
                }
            }
        }
    }
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(t("Supprimer de l’historique ?")) },
            text = {
                // La carte represente la serie entiere : le dire, sinon
                // l'utilisateur croit ne retirer qu'un episode.
                val whole = item.mediaId.isNotBlank()
                Text(
                    if (whole) {
                        "« ${item.title} » sera retiré de l’historique, avec tous ses épisodes en cours. Aucun fichier ne sera supprimé."
                    } else {
                        "« ${item.title} » sera retiré de l’historique. Le fichier ou l’épisode ne sera pas supprimé."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { onDeleteHistory(item.episodeId, item.mediaId); pendingDelete = null }) {
                    Text(t("Supprimer"))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(t("Annuler")) }
            },
        )
    }
}

@Composable
private fun ContinueWatchingEntry(
    item: ContinueItemUi,
    variantId: String,
    cardWidthDp: Int?,
    onOpenDetails: () -> Unit,
    onPlay: () -> Unit,
    onRequestDelete: () -> Unit,
    onSnooze: (() -> Unit)? = null,
) {
    var menuOpen by remember(item.id) { mutableStateOf(false) }
    val nextReadyText = if (item.nextPreloaded) {
        val label = item.nextEpisodeLabel.orEmpty()
        if (label.isNotBlank()) t("Suivant prêt") + " · $label" else t("Suivant prêt")
    } else {
        null
    }
    Box {
        dev.endlesssea.app.ui.components.HistoryResumeCard(
            variantId = variantId,
            data = dev.endlesssea.app.ui.components.HistoryCardData(
                title = item.title,
                episodeLabel = item.subtitle,
                posterUrl = item.thumbUrl,
                localThumbUri = item.localVideoUri,
                progress = item.progress,
                remainingLabel = item.remainingLabel.ifBlank { item.watchedLabel },
                extraBadge = nextReadyText,
            ),
            modifier = Modifier.esFocusMemoryItem(item.id),
            forHome = true,
            cardWidthDp = cardWidthDp,
            onOpen = onOpenDetails,
            onResume = onPlay,
            resumeLabel = "Lire",
            resumeTestTag = "home_continue_play_${item.episodeId}",
            onRemove = onRequestDelete,
            removeLabel = "Supprimer de l’historique",
            onLongPress = { menuOpen = true },
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (item.mediaId.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(t("Ouvrir la fiche")) },
                    onClick = { menuOpen = false; onOpenDetails() },
                )
            }
            if (onSnooze != null) {
                DropdownMenuItem(
                    text = { Text(t("Reporter 7 jours")) },
                    onClick = { menuOpen = false; onSnooze() },
                )
            }
            DropdownMenuItem(
                text = { Text(t("Supprimer de l’historique")) },
                onClick = { menuOpen = false; onRequestDelete() },
            )
        }
    }
}
