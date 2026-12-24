package dev.endlesssea.app.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.CatalogPoster
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsNavTile
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSectionHeader
import dev.endlesssea.app.ui.components.EsSkeletonGrid
import dev.endlesssea.app.ui.components.EsSpace
import dev.endlesssea.app.ui.components.EsTonalCard
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.width
import dev.endlesssea.extensions.api.model.MediaType

/**
 * Hub Découverte & Sources externes (strictement séparé de la Bibliothèque personnelle).
 */
@Composable
internal fun ExploreHubContent(
    state: ExploreUiState,
    healthReports: Map<String, dev.endlesssea.app.extensions.SourceHealthReport> = emptyMap(),
    healthChecking: Boolean = false,
    onCheckHealth: () -> Unit = {},
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenTrackers: () -> Unit,
    onOpenAgenda: (String) -> Unit,
    onOpenForYou: () -> Unit,
    onOpenExtension: (String) -> Unit,
    onOpenDiscoveryCatalogs: () -> Unit,
    // §14-I : variante beauté + en-tête effectifs (params explore).
    beautyVariant: String = "contenu",
    headerMode: EsHeaderMode = EsHeaderMode.COLLAPSING,
    showHealth: Boolean = false,
    onMediaClick: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
) {
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var gridView by rememberSaveable(beautyVariant) {
        mutableStateOf(beautyVariant != "liste" && beautyVariant != "dense")
    }
    var menuOpen by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    // §tranche14-O : curseurs de découverte configurables (local).
    val plusContext = androidx.compose.ui.platform.LocalContext.current
    var discoverySliders by remember {
        mutableStateOf(dev.endlesssea.app.ui.plus.PlusPrefs.discoverySliders(plusContext))
    }
    var slidersEditorOpen by rememberSaveable { mutableStateOf(false) }
    val discoveryItems = remember(state.rows) {
        state.rows.flatMap { it.items }.distinctBy { it.id }.take(18)
    }
    val discoveryGenres = remember(state.rows) {
        state.rows.flatMap { it.items }.flatMap { it.genres }
            .map { it.trim() }.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }.take(8).map { it.key }
    }

    val filteredSources = remember(state.extensionMetas, selectedFilter) {
        if (selectedFilter == "ALL") state.extensionMetas
        else state.extensionMetas.filter { meta ->
            when (selectedFilter) {
                "ANIME" -> MediaType.ANIME in meta.types || meta.types.isEmpty()
                "MOVIE" -> MediaType.MOVIE in meta.types
                "SERIES" -> MediaType.SERIES in meta.types
                "OVA" -> MediaType.OVA in meta.types || MediaType.ONA in meta.types
                "SPECIAL" -> MediaType.SPECIAL in meta.types || MediaType.OTHER in meta.types
                else -> true
            }
        }
    }

    // §14-I : titre d'écran, découverte d'abord (variante contenu par
    // défaut), navigation en tuiles, une rangée de filtres + feuille.
    // Variante sources = hub assumé : sources d'abord, santé visible.
    Column(Modifier.fillMaxSize()) {
        EsScreenHeader(
            title = "Explorer",
            subtitle = when {
                state.extensionCount == 0 -> t("Ajoutez une extension pour découvrir")
                beautyVariant == "sources" ->
                    "${state.extensionCount} " + t("source(s) installée(s)")
                else -> t("Découvrez sur vos sources")
            },
            mode = headerMode,
            actions = {
                EsHeaderIconButton(
                    icon = Icons.Default.Search,
                    description = t("Rechercher dans les sources"),
                    onClick = onSearch,
                    testTag = "explore_hub_search_pill",
                )
                Box {
                    EsHeaderIconButton(
                        icon = Icons.Default.MoreVert,
                        description = t("Plus d'options"),
                        onClick = { menuOpen = true },
                        testTag = "explore_more_menu",
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(t("Catalogues")) },
                            leadingIcon = { Icon(Icons.Default.Explore, null) },
                            onClick = { menuOpen = false; onOpenDiscoveryCatalogs() },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Extensions")) },
                            leadingIcon = { Icon(Icons.Default.Extension, null) },
                            onClick = { menuOpen = false; onOpenExtensions() },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Paramètres")) },
                            leadingIcon = { Icon(Icons.Default.Settings, null) },
                            onClick = { menuOpen = false; onOpenSettings() },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Comptes & suivi")) },
                            leadingIcon = { Icon(Icons.Default.AccountCircle, null) },
                            onClick = { menuOpen = false; onOpenTrackers() },
                        )
                    }
                }
            },
        )
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth().esFocusRestorer(),
        contentPadding = PaddingValues(
            start = EsSpace.LG.dp, end = EsSpace.LG.dp,
            top = EsSpace.SM.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
    ) {
        if (beautyVariant != "sources" && beautyVariant != "dense") {
            item(key = "explore_discovery") {
                Column {
                    EsSectionHeader(
                        title = t("À découvrir"),
                        subtitle = t("Depuis vos catalogues"),
                        actionLabel = t("Catalogues"),
                        onAction = onOpenDiscoveryCatalogs,
                    )
                    when {
                        state.loading && discoveryItems.isEmpty() -> EsSkeletonGrid()
                        discoveryItems.isEmpty() -> Text(
                            t(
                                if (state.extensionCount == 0) {
                                    "Aucune extension active : les catalogues apparaîtront ici."
                                } else {
                                    "Aucun titre renvoyé pour le moment."
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = EsSpace.LG.dp),
                        )
                        else -> LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
                            contentPadding = PaddingValues(horizontal = EsSpace.LG.dp),
                            modifier = Modifier.esFocusRestorer()
                                .testTag("explore_discovery_row"),
                        ) {
                            itemsIndexed(
                                discoveryItems,
                                key = { index, item -> "disc:$index:${item.id}" },
                            ) { _, item ->
                                Box(
                                    Modifier.width(
                                        if (beautyVariant == "vitrine") 168.dp else 124.dp,
                                    ),
                                ) {
                                    CatalogPoster(
                                        item = item,
                                        onClick = { onMediaClick(item.id) },
                                        caption = item.year?.toString(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // §tranche14-O : rangées de découverte configurables, filtrées
        // sur les catalogues déjà chargés (aucun appel supplémentaire).
        discoverySliders.filter { it.enabled }.forEach { slider ->
            val pool = state.rows.flatMap { it.items }.distinctBy { it.id }
            val matched = pool.filter { item ->
                dev.endlesssea.app.ui.plus.discoveryMatches(
                    slider = slider,
                    genres = item.genres,
                    typeLabel = item.type?.name,
                    year = item.year,
                    rating = item.rating,
                )
            }
            val ordered = when (slider.id) {
                "rating" -> matched.sortedByDescending { it.rating ?: 0.0 }
                "recent", "year" -> matched.sortedByDescending { it.year ?: 0 }
                else -> matched
            }.take(18)
            if (ordered.isNotEmpty()) {
                item(key = "explore_slider_${slider.id}") {
                    Column {
                        EsSectionHeader(
                            title = t(slider.title) +
                                slider.value.takeIf { it.isNotBlank() }
                                    ?.let { " · $it" }.orEmpty(),
                            subtitle = t("Depuis vos catalogues"),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
                            contentPadding = PaddingValues(horizontal = EsSpace.LG.dp),
                            modifier = Modifier.esFocusRestorer()
                                .testTag("explore_slider_row_${slider.id}"),
                        ) {
                            itemsIndexed(
                                ordered,
                                key = { index, item -> "slider:${slider.id}:$index:${item.id}" },
                            ) { _, item ->
                                Box(Modifier.width(124.dp)) {
                                    CatalogPoster(
                                        item = item,
                                        onClick = { onMediaClick(item.id) },
                                        caption = item.year?.toString(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "explore_sliders_config") {
            Column(verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                TextButton(
                    onClick = { slidersEditorOpen = !slidersEditorOpen },
                    modifier = Modifier.testTag("explore_sliders_configure"),
                ) {
                    Text(
                        t(
                            if (slidersEditorOpen) {
                                "Masquer la configuration des curseurs"
                            } else {
                                "Configurer les curseurs de découverte"
                            },
                        ),
                    )
                }
                if (slidersEditorOpen) {
                    dev.endlesssea.app.ui.plus.DiscoverySlidersEditor(
                        sliders = discoverySliders,
                        onChange = { next ->
                            discoverySliders = next
                            dev.endlesssea.app.ui.plus.PlusPrefs
                                .setDiscoverySliders(plusContext, next)
                        },
                    )
                }
            }
        }
        if (beautyVariant == "genres" && discoveryGenres.isNotEmpty()) {
            item(key = "explore_genres") {
                Column(verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                    EsSectionHeader(title = t("Par genre"))
                    discoveryGenres.chunked(2).forEach { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = EsSpace.LG.dp),
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                        ) {
                            pair.forEach { genreName ->
                                EsNavTile(
                                    icon = Icons.Default.Explore,
                                    label = genreName,
                                    onClick = { onOpenGenre(genreName) },
                                    compact = true,
                                    modifier = Modifier.weight(1f),
                                    testTag = "explore_genre_tile",
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item(key = "explore_nav_tiles") {
            Column(verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                ) {
                    ExploreShortcutTile(
                        icon = Icons.Default.Explore,
                        label = t("Catalogues"),
                        tag = "explore_tile_catalogs",
                        onClick = onOpenDiscoveryCatalogs,
                        modifier = Modifier.weight(1f),
                    )
                    ExploreShortcutTile(
                        icon = Icons.Default.Extension,
                        label = t("Extensions"),
                        tag = "explore_tile_extensions",
                        onClick = onOpenExtensions,
                        modifier = Modifier.weight(1f),
                    )
                    ExploreShortcutTile(
                        icon = Icons.Default.CalendarMonth,
                        label = t("Sorties"),
                        tag = "explore_tile_agenda",
                        onClick = { onOpenAgenda("programme") },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Suggestions / Actualités / Suivi : tuiles de navigation,
                // plus des chips déguisés en filtres (D-19).
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                ) {
                    EsNavTile(
                        icon = Icons.Default.AutoAwesome,
                        label = "Suggestions",
                        onClick = onOpenForYou,
                        compact = true, vertical = true,
                        modifier = Modifier.weight(1f),
                        testTag = "explore_chip_suggestions",
                    )
                    EsNavTile(
                        icon = Icons.Default.Newspaper,
                        label = "Actualités",
                        onClick = { onOpenAgenda("news") },
                        compact = true, vertical = true,
                        modifier = Modifier.weight(1f),
                        testTag = "explore_chip_news",
                    )
                    EsNavTile(
                        icon = Icons.Default.AccountCircle,
                        label = "Suivi",
                        onClick = onOpenTrackers,
                        compact = true, vertical = true,
                        modifier = Modifier.weight(1f),
                        testTag = "explore_chip_trackers",
                    )
                }
            }
        }
        item(key = "explore_source_filter") {
            EsFilterBar(
                activeCount = if (selectedFilter == "ALL") 0 else 1,
                onOpenFilters = { showFilterSheet = true },
                filtersTestTag = "explore_hub_filters_button",
            ) {
                listOf(
                    "ALL" to "Tout",
                    "ANIME" to "Anime",
                    "MOVIE" to "Films",
                    "SERIES" to "Séries",
                    "OVA" to "OAV/ONA",
                    "SPECIAL" to "Autres",
                ).forEach { (id, label) ->
                    EsChoiceChip(
                        label = label,
                        selected = selectedFilter == id,
                        onClick = { selectedFilter = id },
                    )
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${t("Sources installées")} (${filteredSources.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (showHealth || healthChecking) {
                    EsHeaderIconButton(
                        icon = Icons.Default.HealthAndSafety,
                        description = t("Tester la santé des sources"),
                        onClick = onCheckHealth,
                        loading = healthChecking,
                        testTag = "explore_check_health_button",
                    )
                }
                IconButton(
                    onClick = { gridView = !gridView },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        if (gridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        contentDescription = if (gridView) t("Vue liste") else t("Vue grille"),
                    )
                }
                TextButton(
                    onClick = onOpenExtensions,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("explore_manage_extensions"),
                ) {
                    Text(t("Gérer"))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }

        if (filteredSources.isEmpty()) {
            item {
                EsEmptyBlock(
                    title = if (state.extensionCount == 0) {
                        "Aucune extension active"
                    } else {
                        "Aucune source pour ce filtre"
                    },
                    message = if (state.extensionCount == 0) {
                        "Installez une extension pour voir ses catalogues ici."
                    } else {
                        "Essayez un autre type de source."
                    },
                    icon = Icons.Default.Extension,
                    actionLabel = "Gérer les extensions",
                    onAction = onOpenExtensions,
                )
            }
        } else if (gridView) {
            items(filteredSources.chunked(2), key = { row -> row.joinToString("|") { it.id } }) { pair ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { meta ->
                        ExploreExtensionGridCard(
                            meta = meta,
                            health = if (showHealth) healthReports[meta.id] else null,
                            onClick = { onOpenExtension(meta.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(filteredSources, key = { it.id }) { meta ->
                ExploreExtensionListCard(
                    meta = meta,
                    health = if (showHealth) healthReports[meta.id] else null,
                    onClick = { onOpenExtension(meta.id) },
                )
            }
        }
    }
    }
    if (showFilterSheet) {
        EsFilterSheet(
            onDismiss = { showFilterSheet = false },
            onReset = { selectedFilter = "ALL" },
        ) {
            EsFilterGroup(t("Type de source")) {
                listOf(
                    "ALL" to "Tout", "ANIME" to "Anime", "MOVIE" to "Films",
                    "SERIES" to "Séries", "OVA" to "OAV/ONA", "SPECIAL" to "Autres",
                ).forEach { (id, label) ->
                    EsChoiceChip(
                        label = label,
                        selected = selectedFilter == id,
                        onClick = { selectedFilter = id },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExploreShortcutTile(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EsTonalCard(
        modifier = modifier
            .defaultMinSize(minHeight = 84.dp)
            .clip(RoundedCornerShape(20.dp))
            .testTag(tag)
            .clickable(onClick = onClick),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExploreExtensionListCard(
    meta: ExploreExtensionMeta,
    health: dev.endlesssea.app.extensions.SourceHealthReport? = null,
    onClick: () -> Unit,
) {
    EsTonalCard(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .testTag("explore_source_${meta.id}")
            .clickable(onClick = onClick),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SafeAsyncImage(
                url = meta.iconUrl,
                contentDescription = meta.name,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
                targetWidthDp = 44f, targetHeightDp = 44f,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    meta.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val langs = meta.languages.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "MULTI"
                val types = meta.types.takeIf { it.isNotEmpty() }?.joinToString(" · ") { it.name } ?: "Catalogue"
                Text(
                    "$langs · $types",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SourceHealthPill(health)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = t("Ouvrir ${meta.name}"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExploreExtensionGridCard(
    meta: ExploreExtensionMeta,
    health: dev.endlesssea.app.extensions.SourceHealthReport? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    EsTonalCard(
        modifier = modifier
            .defaultMinSize(minHeight = 112.dp)
            .clip(RoundedCornerShape(18.dp))
            .testTag("explore_source_${meta.id}")
            .clickable(onClick = onClick),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SafeAsyncImage(
                url = meta.iconUrl,
                contentDescription = meta.name,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop,
                targetWidthDp = 48f, targetHeightDp = 48f,
            )
            Text(
                meta.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                meta.languages.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "MULTI",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            SourceHealthPill(health)
        }
    }
}

@Composable
private fun SourceHealthPill(health: dev.endlesssea.app.extensions.SourceHealthReport?) {
    if (health == null || health.status == dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN) return
    val (bg, fg, label) = when (health.status) {
        dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            t("En forme"),
        )
        dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onTertiaryContainer,
            t("Dégradé"),
        )
        dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.onErrorContainer,
            t("En panne"),
        )
        dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            t("Test…"),
        )
        else -> return
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        contentColor = fg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}
