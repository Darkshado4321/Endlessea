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
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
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
    onOpenDownloads: () -> Unit,
    onOpenExtension: (String) -> Unit,
    onOpenDiscoveryCatalogs: () -> Unit,
) {
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var gridView by rememberSaveable { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(48.dp).testTag("explore_settings_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = t("Paramètres"),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Surface(
                    onClick = onSearch,
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("explore_hub_search_pill"),
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            t("Rechercher dans les sources…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box {
                    Surface(
                        onClick = { menuOpen = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(48.dp).testTag("explore_more_menu"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = t("Plus d'options"),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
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
                            text = { Text(t("Téléchargements")) },
                            leadingIcon = { Icon(Icons.Default.Download, null) },
                            onClick = { menuOpen = false; onOpenDownloads() },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Calendrier des sorties")) },
                            leadingIcon = { Icon(Icons.Default.CalendarMonth, null) },
                            onClick = { menuOpen = false; onOpenAgenda("programme") },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Suggestions")) },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, null) },
                            onClick = { menuOpen = false; onOpenForYou() },
                        )
                        DropdownMenuItem(
                            text = { Text(t("Trackers & métadonnées")) },
                            leadingIcon = { Icon(Icons.Default.AccountCircle, null) },
                            onClick = { menuOpen = false; onOpenTrackers() },
                        )
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    icon = Icons.Default.Download,
                    label = t("Téléchargements"),
                    tag = "explore_tile_downloads",
                    onClick = onOpenDownloads,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = false,
                    onClick = onOpenForYou,
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp)) },
                    label = { Text(t("Suggestions")) },
                    modifier = Modifier.testTag("explore_chip_suggestions"),
                )
                FilterChip(
                    selected = false,
                    onClick = { onOpenAgenda("news") },
                    leadingIcon = { Icon(Icons.Default.Newspaper, null, Modifier.size(18.dp)) },
                    label = { Text(t("Actualités")) },
                    modifier = Modifier.testTag("explore_chip_news"),
                )
                FilterChip(
                    selected = false,
                    onClick = onOpenTrackers,
                    leadingIcon = { Icon(Icons.Default.AccountCircle, null, Modifier.size(18.dp)) },
                    label = { Text(t("Trackers")) },
                    modifier = Modifier.testTag("explore_chip_trackers"),
                )
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "ALL" to t("Tout"),
                    "ANIME" to t("Anime"),
                    "MOVIE" to t("Films"),
                    "SERIES" to t("Séries"),
                    "OVA" to "OAV/ONA",
                    "SPECIAL" to t("Autres"),
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = selectedFilter == id,
                        onClick = { selectedFilter = id },
                        label = { Text(label, maxLines = 1, softWrap = false) },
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
                IconButton(
                    onClick = onCheckHealth,
                    enabled = !healthChecking,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("explore_check_health_button"),
                ) {
                    Icon(
                        Icons.Default.HealthAndSafety,
                        contentDescription = t("Tester la santé des sources"),
                        tint = if (healthChecking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Default.Extension,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            if (state.extensionCount == 0) t("Aucune extension active")
                            else t("Aucune source pour ce filtre"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FilledTonalButton(
                            onClick = onOpenExtensions,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(t("Gérer les extensions"))
                        }
                    }
                }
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
                            health = healthReports[meta.id],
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
                    health = healthReports[meta.id],
                    onClick = { onOpenExtension(meta.id) },
                )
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
    GlassCard(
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
    GlassCard(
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
    GlassCard(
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
    if (health == null) return
    val effectiveStatus = dev.endlesssea.app.extensions.effectiveSourceHealthStatus(health)
    val (bg, fg, label) = when (effectiveStatus) {
        dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> Triple(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onPrimaryContainer,
            "OK · ${health.latencyMs}ms",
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
        dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN -> {
            if (!dev.endlesssea.app.extensions.isSourceHealthStale(health)) return
            Triple(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant,
                t("À vérifier"),
            )
        }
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
