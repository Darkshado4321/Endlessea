package dev.endlesssea.app.ui.details

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.core.download.DownloadSourceKind
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.torrent.ExtensionTorrent
import dev.endlesssea.app.downloads.ExternalDownload
import dev.endlesssea.app.downloads.ExternalDownloadMethod
import dev.endlesssea.app.downloads.ExternalDownloadSpec
import dev.endlesssea.app.downloads.ExternalDownloadStore
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsButtonState
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.EsSheetHeader
import dev.endlesssea.app.ui.downloads.ExternalDownloadChoiceSheet
import dev.endlesssea.app.ui.downloads.ExternalDownloadRequest
import dev.endlesssea.app.ui.downloads.dedupeKey
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.library.matchesEpisodeSearch
import dev.endlesssea.app.ui.local.LocalVideoThumbnail
import dev.endlesssea.core.download.downloadSourceKind
import dev.endlesssea.core.net.EsNet
import dev.endlesssea.core.net.HttpClients
import dev.endlesssea.downloader.hls.HlsSizeEstimator
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request

@Composable
internal fun WatchSourceHeaderCard(
    sourceName: String,
    isLocal: Boolean,
    title: String?,
    audioLangs: List<String>,
    onSearchSources: () -> Unit,
    onOpenParams: () -> Unit,
    onOpenMetadata: () -> Unit,
    onOpenExtension: () -> Unit,
) {
    FrostedDetailCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DetailsGlassPalette.InnerCardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isLocal) Icons.Default.CloudOff else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = DetailsGlassPalette.SkyAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).clickable(enabled = !isLocal && sourceName.isNotBlank(), onClick = onOpenExtension)) {
                Text(
                    text = if (isLocal) t("Stockage local") else sourceName.ifBlank { "Endless Sea" }.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FrostedTinyChip(if (isLocal) t("Appareil") else t("Extension JS"), accent = true)
                    FrostedTinyChip(audioLangs.firstOrNull() ?: "ALL")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${t("Trouvé")} : ${title ?: "—"}",
                style = MaterialTheme.typography.bodySmall,
                color = DetailsGlassPalette.SkyAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = if (isLocal) onSearchSources else onOpenMetadata)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.SwapHoriz, null, tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = t(if (isLocal) "Autres sources" else "Mauvais titre ?"),
                    style = MaterialTheme.typography.labelMedium,
                    color = DetailsGlassPalette.SoftText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FrostedTinyChip(label: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (accent) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (accent) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
internal fun EpisodesHeaderBlock(
    hasMovies: Boolean,
    hasSeries: Boolean,
    shownCount: Int,
    totalCount: Int,
    downloadedCount: Int = 0,
    isLocal: Boolean = false,
    batchRunning: Boolean = false,
    onBatchDownload: () -> Unit = {},
    offlineOnly: Boolean,
    onToggleOffline: () -> Unit,
    episodeSearchOpen: Boolean,
    onToggleSearch: () -> Unit,
    episodeQuery: String,
    onQueryChange: (String) -> Unit,
    onOpenSeasonList: () -> Unit,
    selectionMode: Boolean,
    selectedCount: Int,
    allVisibleSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    mediaIsMovie: Boolean,
    seasons: List<Int>,
    effectiveSeason: Int?,
    effectiveLang: String?,
    seasonLangs: List<Pair<String, String>>,
    episodeCatalog: EpisodeCatalogView,
    seasonMeta: Map<Int, dev.endlesssea.extensions.api.model.Season>,
    titlePoster: String?,
    onSelectSeason: (Int?) -> Unit,
    onSelectLang: (String?) -> Unit,
) {
    var visibleSeasonCount by remember(seasons, effectiveSeason) {
        val selectedIndex = effectiveSeason?.let(seasons::indexOf) ?: -1
        mutableStateOf(
            minOf(seasons.size, maxOf(12, selectedIndex + 1)),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Segmented Online / Downloaded pill + Batch Download & Search square-rounded frosted buttons
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = DetailsGlassPalette.CardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
            ) {
                Row(Modifier.padding(4.dp)) {
                    Surface(
                        onClick = { if (offlineOnly) onToggleOffline() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (!offlineOnly) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f) else Color.Transparent,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Box(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = t("En ligne"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (!offlineOnly) FontWeight.Bold else FontWeight.Medium,
                                color = if (!offlineOnly) MaterialTheme.colorScheme.onSurface else DetailsGlassPalette.MutedText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Surface(
                        onClick = { if (!offlineOnly) onToggleOffline() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (offlineOnly) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f) else Color.Transparent,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Box(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = t("Téléchargés"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (offlineOnly) FontWeight.Bold else FontWeight.Medium,
                                color = if (offlineOnly) MaterialTheme.colorScheme.onSurface else DetailsGlassPalette.MutedText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
            if (totalCount > 1 && !isLocal) {
                Surface(
                    onClick = onBatchDownload,
                    enabled = !batchRunning,
                    shape = RoundedCornerShape(16.dp),
                    color = DetailsGlassPalette.CardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
                    modifier = Modifier.size(48.dp).testTag("details_batch_download_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (batchRunning) {
                            EsLoadingIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Download, t("Tout télécharger"), tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Surface(
                onClick = onToggleSearch,
                shape = RoundedCornerShape(16.dp),
                color = if (episodeSearchOpen) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else DetailsGlassPalette.CardBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Search,
                        t("Filtrer les épisodes"),
                        tint = if (episodeSearchOpen) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Season picker & episode count row
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!mediaIsMovie && seasons.size > 1) {
                var seasonMenu by remember { mutableStateOf(false) }
                Box {
                    Surface(
                        onClick = { seasonMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = null,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (effectiveSeason == null) {
                                    t("Toutes saisons")
                                } else {
                                    val meta = seasonMeta[effectiveSeason]
                                    seasonDisplayTitle(effectiveSeason, meta?.name, meta?.arcName)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = DetailsGlassPalette.SoftText,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.KeyboardArrowDown, null, tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(18.dp))
                        }
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = seasonMenu,
                        onDismissRequest = { seasonMenu = false },
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(t("Toutes saisons")) },
                            onClick = { seasonMenu = false; onSelectSeason(null) },
                        )
                        seasons.take(visibleSeasonCount).forEach { num ->
                            val meta = seasonMeta[num]
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Text(
                                        seasonDisplayTitle(num, meta?.name, meta?.arcName),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = { seasonMenu = false; onSelectSeason(num) },
                            )
                        }
                        if (visibleSeasonCount < seasons.size) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Text(t("Afficher la suite") +
                                        " (${seasons.size - visibleSeasonCount})")
                                },
                                onClick = {
                                    visibleSeasonCount = (visibleSeasonCount + 12)
                                        .coerceAtMost(seasons.size)
                                },
                                modifier = Modifier.testTag("details_seasons_show_more"),
                            )
                        }
                    }
                }
            } else if (hasSeries) {
                Text(
                    t("Épisodes"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.weight(1f))
            if (seasonLangs.isNotEmpty()) {
                var languageMenu by remember { mutableStateOf(false) }
                Box {
                    Surface(
                        onClick = { if (seasonLangs.size > 1) languageMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        color = DetailsGlassPalette.InnerCardBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val languageLabel = if (effectiveLang == null && seasonLangs.size > 1) t("Tout")
                                else seasonLangs.firstOrNull { it.first == effectiveLang }?.second ?: seasonLangs.first().second
                            Text(languageLabel, style = MaterialTheme.typography.labelMedium,
                                color = DetailsGlassPalette.SoftText, maxLines = 1)
                            if (seasonLangs.size > 1) {
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.KeyboardArrowDown, null,
                                    tint = DetailsGlassPalette.SoftText, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = languageMenu,
                        onDismissRequest = { languageMenu = false },
                    ) {
                        if (seasonLangs.size > 1) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(t("Tout")) },
                                onClick = { languageMenu = false; onSelectLang(null) },
                            )
                        }
                        seasonLangs.forEach { (id, label) ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { languageMenu = false; onSelectLang(id) },
                            )
                        }
                    }
                }
            }
        }

        if (selectionMode) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$selectedCount sélectionné(s)", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    TextButton(onClick = onToggleSelectAll) {
                        Text(t(if (allVisibleSelected) "Désélectionner tout" else "Tout sélectionner"), color = DetailsGlassPalette.SkyAccent)
                    }
                }
                Text(
                    t("Touchez deux épisodes éloignés puis Remplir l'intervalle."),
                    style = MaterialTheme.typography.bodySmall,
                    color = DetailsGlassPalette.MutedText,
                )
            }
        }
        if (episodeSearchOpen) {
            OutlinedTextField(
                value = episodeQuery,
                onValueChange = onQueryChange,
                singleLine = true,
                label = { Text(t("Filtrer · titre ou numéro d'épisode")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        if (shownCount == 0) {
            Text(t("Aucun épisode pour ces filtres."), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = DetailsGlassPalette.MutedText)
        }
    }
}

internal const val EPISODE_RANGE_PAGE_SIZE = 25

@Composable
internal fun EpisodeRangeChips(
    totalEpisodes: Int,
    selectedRangeIndex: Int?,
    onSelectRange: (Int?) -> Unit,
    /**
     * §episodes : numeros reellement affiches, dans l'ordre. L'etiquette
     * etait auparavant calculee sur la POSITION (idx*25+1), ce qui annonce
     * « 26-50 » sur une tranche contenant les episodes 112 a 136.
     */
    episodeNumbers: List<Double?> = emptyList(),
) {
    if (totalEpisodes <= EPISODE_RANGE_PAGE_SIZE) return
    val rangeCount = (totalEpisodes + EPISODE_RANGE_PAGE_SIZE - 1) / EPISODE_RANGE_PAGE_SIZE
    val labels = EpisodeRanges.build(episodeNumbers, EPISODE_RANGE_PAGE_SIZE).map { it.label }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = { onSelectRange(null) },
            shape = RoundedCornerShape(18.dp),
            color = if (selectedRangeIndex == null) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else DetailsGlassPalette.CardBg,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (selectedRangeIndex == null) DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f) else DetailsGlassPalette.Border,
            ),
            modifier = Modifier.testTag("episode_range_all"),
        ) {
            Text(
                t("Tous ($totalEpisodes)"),
                style = MaterialTheme.typography.labelLarge,
                color = if (selectedRangeIndex == null) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                maxLines = 1,
                softWrap = false,
            )
        }
        for (idx in 0 until rangeCount) {
            val start = idx * EPISODE_RANGE_PAGE_SIZE + 1
            val end = minOf((idx + 1) * EPISODE_RANGE_PAGE_SIZE, totalEpisodes)
            val active = selectedRangeIndex == idx
            Surface(
                onClick = { onSelectRange(idx) },
                shape = RoundedCornerShape(18.dp),
                color = if (active) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else DetailsGlassPalette.CardBg,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (active) DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f) else DetailsGlassPalette.Border,
                ),
                modifier = Modifier.testTag("episode_range_$idx"),
            ) {
                Text(
                    labels.getOrNull(idx) ?: "$start–$end",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.SoftText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeRowCard(
    episode: Episode,
    loading: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    isMovie: Boolean = false,
    mediaTitle: String? = null,
    downloaded: Boolean = false,
    watched: Boolean = false,
    localVideo: Boolean = false,
    localThumbUri: String? = null,
    canDownload: Boolean = !localVideo,
    localVideoBytes: Long = 0L,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSelectionToggle: (() -> Unit)? = null,
    onLongSelect: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    sectionLabel: String? = null,
    langBadge: String? = null,
    /** Densité d'épisodes (params details) ; défaut = rendu actuel. */
    density: DetailsVariant.EpisodeDensity = DetailsVariant.EpisodeDensity.COMFORTABLE,
    /** §tranche14-O : fiche d'origine, pour le statut personnel par épisode. */
    mediaId: String? = null,
) {
    val rowClick: () -> Unit = { if (selectionMode) onSelectionToggle?.invoke() else onPlay() }
    val rowLongClick: (() -> Unit)? = onLongSelect ?: onEdit

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .esFocusMemoryItem("episode:${episode.id}")
            .esMenuKeyLongPress(rowLongClick)
            .combinedClickable(onClick = rowClick, onLongClick = rowLongClick),
        shape = RoundedCornerShape(20.dp),
        color = DetailsGlassPalette.CardBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.Border,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(density.rowPaddingDp.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(
                        width = (126f * density.thumbScale).dp,
                        height = (78f * density.thumbScale).dp,
                    )
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                val remoteThumb = episode.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                when {
                    remoteThumb != null -> SafeAsyncImage(url = remoteThumb, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    localVideo -> LocalVideoThumbnail(localThumbUri ?: episode.id, localVideoBytes, Modifier.fillMaxSize())
                    episode.thumbnailUrl != null -> SafeAsyncImage(url = episode.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else -> Box(Modifier.fillMaxSize().background(DetailsGlassPalette.InnerCardBg))
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.Transparent, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.40f)),
                            ),
                        ),
                )
                if (watched) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)),
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                ) {
                    Text(
                        if (episode.number.isFinite()) "EP ${episode.number.toString().removeSuffix(".0")}" else t("Fichier"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                if (watched) {
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = DetailsGlassPalette.SkyAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp),
                    ) {
                        Icon(Icons.Filled.Check, t("Vu"), modifier = Modifier.padding(3.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // §badge-langue : VF / VOSTFR / VO directement sur la carte.
                // La langue est deja deduite par detectDub au moment de
                // construire le catalogue ; elle n'etait affichee que dans la
                // ligne de metadonnees grise, noyee entre la saison et la
                // duree. Sur une liste d'episodes melant doublage et
                // sous-titres, c'est l'information qu'on cherche en premier.
                if (!langBadge.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = DetailsGlassPalette.PillBg,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f),
                        ),
                    ) {
                        Text(
                            langBadge,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = DetailsGlassPalette.SkyAccent,
                        )
                    }
                }
                ExpandableText(
                    text = when {
                        isMovie -> episode.title?.takeIf { it.isNotBlank() } ?: mediaTitle ?: t("Film")
                        else -> episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: t("Épisode")
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface),
                    maxLines = 2,
                    dialogTitle = t("Titre de l'épisode"),
                )
                val meta = buildList {
                    if (watched) add(t("Vu"))
                    if (localVideo && !downloaded) add(t("Local"))
                    episode.durationMs?.let { add("${it / 60_000} min") }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = DetailsGlassPalette.MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!selectionMode) {
                    // §tranche14-O : statut personnel par épisode.
                    dev.endlesssea.app.ui.plus.EpisodeStatusButtons(
                        mediaId = mediaId,
                        episodeId = episode.id,
                    )
                }
            }
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onSelectionToggle?.invoke() })
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loading) {
                        EsLoadingIndicator(Modifier.padding(10.dp).size(22.dp), strokeWidth = 2.dp)
                    } else {
                        if (downloaded || canDownload) {
                            IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (downloaded) Icons.Filled.Delete else Icons.Filled.Download,
                                    t(if (downloaded) "Supprimer le fichier hors ligne" else "Télécharger l'épisode"),
                                    tint = if (downloaded) MaterialTheme.colorScheme.error else DetailsGlassPalette.MutedText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Surface(
                            onClick = onPlay,
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = DetailsGlassPalette.SkyAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(40.dp).minimumInteractiveComponentSize(),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, t("Lire"), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * §chantier-K — barre de choix du mode d'affichage des épisodes
 * (idée de référence `EpisodeViewMode` + sélecteur avec aperçu, réimplémentée
 * en chips icône+libellé). Le libellé reste visible : un mode jamais
 * deviné depuis la seule icône, et chaque chip annonce son état.
 */
@Composable
internal fun EpisodeViewModeBar(
    mode: DetailsVariant.EpisodeViewMode,
    onSelect: (DetailsVariant.EpisodeViewMode) -> Unit,
) {
    val options = listOf(
        Triple(DetailsVariant.EpisodeViewMode.LIST, Icons.AutoMirrored.Filled.ViewList, "Liste"),
        Triple(DetailsVariant.EpisodeViewMode.COMPACT, Icons.AutoMirrored.Filled.List, "Compact"),
        Triple(DetailsVariant.EpisodeViewMode.GRID, Icons.Filled.GridView, "Grille"),
        Triple(DetailsVariant.EpisodeViewMode.BOX, Icons.Filled.Apps, "Cases"),
        Triple(DetailsVariant.EpisodeViewMode.COVER, Icons.Filled.Dashboard, "Couverture"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            t("Affichage"),
            style = MaterialTheme.typography.labelLarge,
            color = DetailsGlassPalette.MutedText,
        )
        options.forEach { (option, icon, label) ->
            FilterChip(
                selected = mode == option,
                onClick = { onSelect(option) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(t(label)) },
                modifier = Modifier.testTag("episode_view_${option.id}"),
            )
        }
    }
}

/**
 * §chantier-K — tuile d'épisode des modes grille/cases/couverture.
 * Même contrat d'actions que [EpisodeRowCard]: toucher = lire (ou
 * sélectionner), appui long = sélection/édition, téléchargement et
 * état vu/hors-ligne restent visibles. En mode cases, seul le numéro
 * est montré (longues séries) mais le libellé d'accessibilité garde le
 * titre complet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeTileCard(
    episode: Episode,
    mode: DetailsVariant.EpisodeViewMode,
    loading: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    downloaded: Boolean = false,
    watched: Boolean = false,
    localVideo: Boolean = false,
    localThumbUri: String? = null,
    canDownload: Boolean = !localVideo,
    localVideoBytes: Long = 0L,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSelectionToggle: (() -> Unit)? = null,
    onLongSelect: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    langBadge: String? = null,
    mediaId: String? = null,
) {
    val rowClick: () -> Unit = { if (selectionMode) onSelectionToggle?.invoke() else onPlay() }
    val rowLongClick: (() -> Unit)? = onLongSelect ?: onEdit
    val numberLabel = if (episode.number.isFinite()) {
        episode.number.toString().removeSuffix(".0")
    } else {
        "?"
    }
    val title = episode.title?.takeIf { it.isNotBlank() }
        ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" }
        ?: t("Épisode")
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (mode == DetailsVariant.EpisodeViewMode.BOX) 14.dp else 18.dp))
            .esFocusMemoryItem("episode:${episode.id}")
            .esMenuKeyLongPress(rowLongClick)
            .combinedClickable(onClick = rowClick, onLongClick = rowLongClick)
            .semantics {
                contentDescription = buildString {
                    append(title)
                    if (watched) append(", ").append(t("Vu"))
                    if (downloaded) append(", ").append(t("Hors-ligne"))
                    if (selected) append(", ").append(t("Sélectionné"))
                }
            }
            .testTag("episode_tile_${episode.id}"),
        shape = RoundedCornerShape(if (mode == DetailsVariant.EpisodeViewMode.BOX) 14.dp else 18.dp),
        color = DetailsGlassPalette.CardBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.Border,
        ),
    ) {
        if (mode == DetailsVariant.EpisodeViewMode.BOX) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    numberLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (watched) DetailsGlassPalette.MutedText else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                when {
                    selectionMode -> Checkbox(
                        checked = selected,
                        onCheckedChange = { onSelectionToggle?.invoke() },
                        modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                    )
                    watched -> Icon(
                        Icons.Filled.Check, t("Vu"),
                        tint = DetailsGlassPalette.SkyAccent,
                        modifier = Modifier.align(Alignment.TopEnd).size(16.dp),
                    )
                    downloaded -> Icon(
                        Icons.Filled.Download, t("Hors-ligne"),
                        tint = DetailsGlassPalette.SkyAccent,
                        modifier = Modifier.align(Alignment.TopEnd).size(14.dp),
                    )
                }
                if (loading) {
                    EsLoadingIndicator(Modifier.align(Alignment.BottomEnd).size(16.dp), strokeWidth = 2.dp)
                }
            }
        } else {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (mode == DetailsVariant.EpisodeViewMode.COVER) 21f / 9f else 16f / 10f)
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                ) {
                    val remoteThumb = episode.thumbnailUrl?.takeIf {
                        it.startsWith("http://") || it.startsWith("https://")
                    }
                    when {
                        remoteThumb != null -> SafeAsyncImage(
                            url = remoteThumb, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        )
                        localVideo -> LocalVideoThumbnail(
                            localThumbUri ?: episode.id, localVideoBytes, Modifier.fillMaxSize(),
                        )
                        episode.thumbnailUrl != null -> SafeAsyncImage(
                            url = episode.thumbnailUrl, contentDescription = null,
                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        )
                        else -> Box(Modifier.fillMaxSize().background(DetailsGlassPalette.InnerCardBg))
                    }
                    if (watched) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = androidx.compose.foundation.BorderStroke(
                            0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f),
                        ),
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                    ) {
                        Text(
                            "EP $numberLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    if (!langBadge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = DetailsGlassPalette.PillBg,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, DetailsGlassPalette.SkyAccent.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                        ) {
                            Text(
                                langBadge,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = DetailsGlassPalette.SkyAccent,
                            )
                        }
                    }
                    when {
                        selectionMode -> Checkbox(
                            checked = selected,
                            onCheckedChange = { onSelectionToggle?.invoke() },
                            modifier = Modifier.align(Alignment.TopEnd),
                        )
                        watched -> Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = DetailsGlassPalette.SkyAccent,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp),
                        ) {
                            Icon(Icons.Filled.Check, t("Vu"), modifier = Modifier.padding(3.dp))
                        }
                    }
                    if (loading) {
                        EsLoadingIndicator(
                            Modifier.align(Alignment.Center).size(26.dp), strokeWidth = 2.dp,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            if (watched) add(t("Vu"))
                            if (downloaded) add(t("Hors-ligne"))
                            else if (localVideo) add(t("Local"))
                            episode.season?.let { add("Saison $it") }
                            episode.durationMs?.let { add("${it / 60_000} min") }
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = DetailsGlassPalette.MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!selectionMode && (downloaded || canDownload)) {
                        IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                            Icon(
                                if (downloaded) Icons.Filled.Delete else Icons.Filled.Download,
                                t(
                                    if (downloaded) "Supprimer le fichier hors ligne"
                                    else "Télécharger l'épisode",
                                ),
                                tint = if (downloaded) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    DetailsGlassPalette.MutedText
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (!selectionMode) {
                    dev.endlesssea.app.ui.plus.EpisodeStatusButtons(
                        mediaId = mediaId,
                        episodeId = episode.id,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun EpisodeSelectionBar(
    selectedCount: Int,
    selectedDownloadCount: Int,
    isLocal: Boolean,
    batchRunning: Boolean,
    onClose: () -> Unit,
    onFillSpan: () -> Unit,
    onMarkWatched: () -> Unit,
    onMarkUnwatched: () -> Unit,
    onDownloadSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$selectedCount sélectionné(s)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, t("Fermer la sélection"))
                }
            }
            Button(onClick = onFillSpan, enabled = selectedCount >= 2, modifier = Modifier.fillMaxWidth()) {
                Text(t("Remplir l'intervalle"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onMarkWatched, enabled = selectedCount > 0, modifier = Modifier.weight(1f)) {
                    Text(t("Vus"), maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = onMarkUnwatched, enabled = selectedCount > 0, modifier = Modifier.weight(1f)) {
                    Text(t("Non vu"), maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = onDownloadSelected, enabled = selectedCount > 0 && !isLocal && !batchRunning, modifier = Modifier.weight(1f)) {
                    Text(t("Télécharger"), maxLines = 1)
                }
                OutlinedButton(onClick = onDeleteSelected, enabled = selectedDownloadCount > 0, modifier = Modifier.weight(1f)) {
                    Text(t("Supprimer"), maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodeDownloadSheet(
    episode: Episode,
    links: List<VideoLink>,
    verification: Map<String, StreamVerification>,
    isLoading: Boolean,
    errorMessage: String?,
    scheduleHoursLabel: String = "00h–07h",
    onDismiss: () -> Unit,
    onReload: () -> Unit,
    onEnqueue: (VideoLink, scheduleOffPeak: Boolean) -> Unit,
    onEnqueueAllAudio: (scheduleOffPeak: Boolean) -> Unit,
    onDownloadSubtitle: (VideoLink, SubtitleTrack) -> Unit = { _, _ -> },
    /** §tranche14-H : clé anti-doublon commune avec la carte téléchargement. */
    mediaId: String? = null,
) {
    LaunchedEffect(episode.id) { if (links.isEmpty()) onReload() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var downloadQuality by remember(episode.id) { mutableStateOf<String?>(null) }
    var scheduleOffPeak by remember(episode.id) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.86f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            EsSheetHeader(
                title = "Télécharger — ${episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode"}",
                subtitle = t("Touchez un serveur, ou ⋯ pour choisir la méthode " +
                    "(EndlessSea, gestionnaire Android, autre application)."),
                onClose = onDismiss,
            )
            EsButton(
                label = t("Relancer"),
                loadingLabel = t("Recherche…"),
                state = if (isLoading) EsButtonState.Loading else EsButtonState.Normal,
                onClick = onReload,
                role = EsButtonRole.Ghost,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { scheduleOffPeak = !scheduleOffPeak }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("Programmer en heures creuses"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        t("Fenêtre WorkManager : $scheduleHoursLabel"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = scheduleOffPeak,
                    onCheckedChange = { scheduleOffPeak = it },
                    modifier = Modifier.testTag("episode_schedule_offpeak_switch"),
                )
            }
            val qualities = links.map { it.quality.label }.filter { it.isNotBlank() && it != "?" }.distinct()
            if (qualities.isNotEmpty()) {
                Text(t("Qualité"), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EsChipAction(
                        label = t("Toutes"),
                        selected = downloadQuality == null,
                        onClick = { downloadQuality = null },
                    )
                    qualities.forEach { label ->
                        EsChipAction(
                            label = t(label),
                            selected = downloadQuality == label,
                            onClick = { downloadQuality = label },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (links.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isLoading) {
                        EsLoadingIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(t("Recherche des serveurs…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(errorMessage ?: t("Aucun serveur trouvé pour cet épisode"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        EsButton(
                            label = t("Relancer la recherche"),
                            onClick = onReload,
                            role = EsButtonRole.Primary,
                        )
                    }
                }
            } else {
                val grouped = links.filter { downloadQuality == null || it.quality.label == downloadQuality }
                    .groupBy { it.audioLang }.toList()
                    .sortedBy { AudioLang.entries.indexOf(it.first) }
                if (grouped.size > 1) {
                    EsButton(
                        label = t(if (scheduleOffPeak) "Programmer toutes les langues audio" else "Télécharger toutes les langues audio"),
                        icon = Icons.Filled.Download,
                        onClick = { onEnqueueAllAudio(scheduleOffPeak) },
                        role = EsButtonRole.Primary,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                grouped.forEach { (lang, langLinks) ->
                    Text(audioSectionLabel(lang), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 6.dp))
                    langLinks.sortedByDescending { it.quality.pixels }.forEach { link ->
                        DownloadLinkRow(
                            link = link,
                            verification = verification[link.url] ?: StreamVerification.EXTRACTED,
                            durationMs = episode.durationMs,
                            episodeTitle = episode.title
                                ?: episode.number.takeIf { it.isFinite() }?.toInt()
                                    ?.let { "Épisode $it" }
                                ?: "Épisode",
                            episodeId = episode.id,
                            mediaId = mediaId,
                            onEnqueue = { onEnqueue(link, scheduleOffPeak) },
                            onDownloadSubtitle = { sub -> onDownloadSubtitle(link, sub) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun DownloadLinkRow(
    link: VideoLink,
    verification: StreamVerification,
    durationMs: Long?,
    episodeTitle: String = "Épisode",
    episodeId: String? = null,
    mediaId: String? = null,
    onEnqueue: () -> Unit,
    onDownloadSubtitle: (SubtitleTrack) -> Unit = {},
) {
    val context = LocalContext.current
    var showMethodChoice by remember(link.url) { mutableStateOf(false) }
    var rowState by remember(link.url) { mutableStateOf(EsButtonState.Normal) }
    var rowMessage by remember(link.url) { mutableStateOf<String?>(null) }
    var visibleHttpSubtitles by remember(link.url, link.subtitles.size) {
        mutableStateOf(minOf(8, link.subtitles.size))
    }

    fun externalRequest() = ExternalDownloadRequest(
        title = episodeTitle,
        description = listOf(link.server, link.quality.label, link.audioLang.name)
            .filter { it.isNotBlank() }.joinToString(" · "),
        url = link.url,
        streamType = link.streamType.name,
        headers = link.headers,
        fileName = buildString {
            append(episodeTitle)
            if (link.quality.label.isNotBlank() && link.quality.label != "?") {
                append(" [").append(link.quality.label).append("]")
            }
            append(" [").append(link.audioLang.name).append("]")
        },
        subtitleCount = link.subtitles.size,
        mediaId = mediaId,
        episodeId = episodeId,
        quality = link.quality.label,
        language = link.audioLang.name,
        onInternal = onEnqueue,
    )

    // §tranche14-H : le tap suit la méthode mémorisée (interne par
    // défaut) ; ⋯ rouvre toujours le choix. Méthode inéligible ou
    // doublon connu = feuille de choix, jamais un envoi silencieux.
    fun handleMainClick() {
        if (rowState == EsButtonState.Loading) return
        val method = ExternalDownloadStore.methodPreference(context).methodOrNull
        if (method == null || method == ExternalDownloadMethod.INTERNAL) {
            onEnqueue()
            return
        }
        val request = externalRequest()
        val spec = ExternalDownloadSpec.spec(
            url = request.url,
            streamType = request.streamType,
            headers = request.headers,
            fileName = request.fileName,
            subtitleCount = request.subtitleCount,
        )
        val key = request.dedupeKey(method)
        if (!spec.isEligible(method) ||
            ExternalDownloadStore.lastSentAtMs(context, key) != null
        ) {
            showMethodChoice = true
            return
        }
        rowState = EsButtonState.Loading
        rowMessage = null
        val result = if (method == ExternalDownloadMethod.SYSTEM) {
            ExternalDownload.system(
                context = context,
                url = request.url,
                spec = spec,
                title = request.title,
                description = request.description,
            )
        } else {
            ExternalDownload.otherApp(
                context = context,
                url = request.url,
                spec = spec,
                title = request.title,
            )
        }
        if (result.success) {
            ExternalDownloadStore.recordSent(context, key, result.systemId)
            rowState = EsButtonState.Success
        } else {
            rowState = EsButtonState.Error
        }
        rowMessage = result.message
        Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
    }

    if (showMethodChoice) {
        ExternalDownloadChoiceSheet(
            request = externalRequest(),
            onDismiss = { showMethodChoice = false },
        )
    }
    val kind = downloadSourceKind(link.streamType.name, link.url)
    val isHttp = link.url.startsWith("http://", ignoreCase = true) ||
        link.url.startsWith("https://", ignoreCase = true) ||
        link.url.startsWith("magnet:", ignoreCase = true)
    val downloadable = kind == DownloadSourceKind.DIRECT ||
        kind == DownloadSourceKind.HLS ||
        kind == DownloadSourceKind.DASH ||
        isHttp
    val usable = downloadable && (verification == StreamVerification.VERIFIED || !isProbeableStream(link))
    var sizeLabel by remember(link) {
        mutableStateOf(if (kind == DownloadSourceKind.HLS) "Estimation de la taille…" else "Vérification de la taille…")
    }
    LaunchedEffect(link) {
        if (downloadable) {
            sizeLabel = withContext(Dispatchers.IO) {
                probeLinkSize(link, durationMs)
                    ?: EsNet.contentLength(link.url, link.headers)?.let { "${formatVideoSize(it)} annoncés" }
                    ?: roughSizeLabel(link.quality.pixels, durationMs)
                    ?: "Taille non annoncée"
            }
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(enabled = usable, onClick = { handleMainClick() })
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${link.server} · ${link.quality.label}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (usable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val extras = buildList {
                    add(
                        when (verification) {
                            StreamVerification.VERIFIED -> "Flux vérifié"
                            StreamVerification.VERIFYING -> "Vérification en cours"
                            StreamVerification.REJECTED -> "Lien extrait · flux non vérifié"
                            StreamVerification.EXTRACTED -> "Lien extrait"
                        },
                    )
                    if (downloadable) add(sizeLabel)
                    if (link.subtitles.isNotEmpty()) add("${link.subtitles.size} sous-titre(s)")
                    add(
                        when {
                            kind == DownloadSourceKind.DIRECT -> "Fichier direct"
                            kind == DownloadSourceKind.HLS -> "Flux HLS"
                            kind == DownloadSourceKind.DASH -> "Flux DASH"
                            isHttp -> "Extraction automatique"
                            else -> "Lien non pris en charge"
                        },
                    )
                }.joinToString(" · ")
                Text(extras, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!usable) {
                    Text(
                        t("Lien non utilisable pour le téléchargement"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                rowMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rowState == EsButtonState.Error) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
            if (usable) {
                EsIconButton(
                    icon = Icons.Filled.Download,
                    contentDescription = t("Télécharger"),
                    onClick = { handleMainClick() },
                    state = rowState,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("episode_download_btn"),
                )
                EsIconButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = t("Choisir la méthode de téléchargement"),
                    onClick = { showMethodChoice = true },
                    modifier = Modifier.testTag("episode_download_method_btn"),
                )
            }
        }
        val httpSubs = link.subtitles.filter {
            it.url.startsWith("http://", ignoreCase = true) || it.url.startsWith("https://", ignoreCase = true)
        }
        if (httpSubs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                httpSubs.take(visibleHttpSubtitles).forEachIndexed { idx, sub ->
                    val labelText = sub.label.ifBlank { sub.lang.ifBlank { "ST ${idx + 1}" } }
                    EsChipAction(
                        label = "${t("Sous-titre")} · $labelText",
                        icon = Icons.Filled.Subtitles,
                        onClick = { onDownloadSubtitle(sub) },
                        modifier = Modifier.testTag("episode_sub_download_btn_$idx"),
                    )
                }
                if (visibleHttpSubtitles < httpSubs.size) {
                    EsChipAction(
                        label = t("Afficher la suite") +
                            " (${httpSubs.size - visibleHttpSubtitles})",
                        onClick = {
                            visibleHttpSubtitles = (visibleHttpSubtitles + 8)
                                .coerceAtMost(httpSubs.size)
                        },
                        modifier = Modifier.testTag("episode_subtitles_show_more"),
                    )
                }
            }
        }
    }
}

private fun audioSectionLabel(lang: AudioLang) = when (lang) {
    AudioLang.VOSTFR -> "VOSTFR"
    AudioLang.VF -> "VF"
    AudioLang.MULTI -> "MULTI"
    AudioLang.VO -> "VO (original)"
    AudioLang.OTHER -> "Langue non indiquée"
}

private val sizeProbeGate = Semaphore(4)
private val hlsSizeEstimator by lazy { HlsSizeEstimator(HttpClients.baseBuilder().build()) }

private fun formatVideoSize(bytes: Long): String {
    val mo = bytes / 1_048_576.0
    return if (mo >= 1024) "%.2f Go".format(mo / 1024) else "%.0f Mo".format(mo)
}

private fun roughSizeLabel(pixels: Int, durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    val mbps = when {
        pixels >= 2000 -> 16.0; pixels >= 1400 -> 10.0; pixels >= 1000 -> 6.0
        pixels >= 700 -> 3.0; pixels >= 400 -> 1.5; pixels > 0 -> 0.8; else -> 2.5
    }
    val bytes = (mbps * 125_000.0 * (durationMs / 1000.0)).toLong()
    return "≈ ${formatVideoSize(bytes)}"
}

private suspend fun probeLinkSize(link: VideoLink, durationMs: Long?): String? = sizeProbeGate.withPermit {
    when (downloadSourceKind(link.streamType.name, link.url)) {
        DownloadSourceKind.DIRECT -> EsNet.contentLength(link.url, link.headers)?.let { "${formatVideoSize(it)} annoncés" }
        DownloadSourceKind.HLS ->
            hlsSizeEstimator.estimate(link.url, link.headers, link.quality.pixels)
                ?.let { "≈ ${formatVideoSize(it.bytes)}" }
            // Beaucoup de CDN ne declarent pas la taille de leurs segments, et
            // la mesure exacte abandonne alors completement. La duree reste
            // lisible dans la playlist : on estime a partir d'elle plutot que
            // de n'afficher aucune taille.
                ?: hlsSizeEstimator.playlistDurationSeconds(link.url, link.headers, link.quality.pixels)
                    ?.let { seconds -> roughSizeLabel(link.quality.pixels, (seconds * 1000).toLong()) }
        DownloadSourceKind.DASH -> {
            val xml = runCatching {
                HttpClients.baseBuilder().build().newCall(Request.Builder().url(link.url).build())
                    .execute().use { if (it.isSuccessful) it.body?.string()?.take(180_000) else null }
            }.getOrNull().orEmpty()
            val bw = Regex("bandwidth=\"(\\d+)\"").findAll(xml).mapNotNull { it.groupValues[1].toLongOrNull() }.maxOrNull()
            if (bw != null && durationMs != null && durationMs > 0L) "≈ ${formatVideoSize(bw / 8 * durationMs / 1000)}" else null
        }
        else -> null
    }
}
