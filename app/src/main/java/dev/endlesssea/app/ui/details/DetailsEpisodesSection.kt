package dev.endlesssea.app.ui.details

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.core.download.DownloadSourceKind
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.torrent.ExtensionTorrent
import dev.endlesssea.app.ui.components.EsLoadingIndicator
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
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FrostedTinyChip(if (isLocal) t("Appareil") else t("Extension JS"), accent = true)
                    FrostedTinyChip(audioLangs.firstOrNull() ?: "ALL")
                }
            }
            IconButton(onClick = onOpenParams, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Tune, t("Paramètres de la fiche"), tint = DetailsGlassPalette.SkyAccent)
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
        color = if (accent) DetailsGlassPalette.SkyAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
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
                        color = if (!offlineOnly) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Box(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "${t("En ligne")} $totalCount",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (!offlineOnly) FontWeight.Bold else FontWeight.Medium,
                                color = if (!offlineOnly) Color.White else DetailsGlassPalette.MutedText,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Surface(
                        onClick = { if (!offlineOnly) onToggleOffline() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (offlineOnly) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Box(Modifier.padding(vertical = 10.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "${t("Téléchargés")} $downloadedCount",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (offlineOnly) FontWeight.Bold else FontWeight.Medium,
                                color = if (offlineOnly) Color.White else DetailsGlassPalette.MutedText,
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
                        t("Rechercher un épisode"),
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
                        shape = RoundedCornerShape(18.dp),
                        color = DetailsGlassPalette.CardBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, DetailsGlassPalette.Border),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (effectiveSeason == null) {
                                    t(if (episodeCatalog.usesNamedGroups) "Tous les arcs" else "Toutes saisons")
                                } else episodeCatalog.seasonDisplayLabel(effectiveSeason),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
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
                            text = { Text(t(if (episodeCatalog.usesNamedGroups) "Tous les arcs" else "Toutes saisons")) },
                            onClick = { seasonMenu = false; onSelectSeason(null) },
                        )
                        seasons.forEach { num ->
                            androidx.compose.material3.DropdownMenuItem(
                                // §arc-count : le nombre d'episodes evite de croire
                                // qu'un arc est vide ou tronque quand la source en
                                // annonce 222 et que la tranche n'en montre que 25.
                                text = {
                                    val count = episodeCatalog.seasonCount(num)
                                    Text(
                                        if (count > 0) "${episodeCatalog.seasonDisplayLabel(num)} · $count ép."
                                        else episodeCatalog.seasonDisplayLabel(num),
                                    )
                                },
                                onClick = { seasonMenu = false; onSelectSeason(num) },
                            )
                        }
                    }
                }
            } else {
                Text(
                    when {
                        !hasSeries && hasMovies -> t("Film")
                        hasMovies -> t("Film & épisodes")
                        else -> t("Épisodes")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "$shownCount ${t(if (shownCount > 1) "épisodes" else "épisode")}",
                style = MaterialTheme.typography.labelLarge,
                color = DetailsGlassPalette.SkyAccent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onOpenSeasonList),
            )
        }

        if (selectionMode) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$selectedCount sélectionné(s)", color = Color.White, modifier = Modifier.weight(1f))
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
                label = { Text(t("Rechercher un titre ou un numéro d'épisode")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        if (shownCount == 0) {
            Text(t("Aucun épisode pour ces filtres."), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = DetailsGlassPalette.MutedText)
        }
        if (seasonLangs.size > 1) {
            DubSectionRow(seasonLangs, effectiveLang, onSelectLang)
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
) {
    val rowClick: () -> Unit = { if (selectionMode) onSelectionToggle?.invoke() else onPlay() }
    val rowLongClick: (() -> Unit)? = onLongSelect ?: onEdit

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = rowClick, onLongClick = rowLongClick),
        shape = RoundedCornerShape(20.dp),
        color = DetailsGlassPalette.CardBg,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) DetailsGlassPalette.SkyAccent else DetailsGlassPalette.Border,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 126.dp, height = 78.dp)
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
                                listOf(Color.Transparent, Color(0x660B1821)),
                            ),
                        ),
                )
                if (watched) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC09131B),
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, Color.White.copy(alpha = 0.20f)),
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                ) {
                    Text(
                        if (episode.number.isFinite()) "EP ${episode.number.toString().removeSuffix(".0")}" else t("Fichier"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                if (watched) {
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = DetailsGlassPalette.SkyAccent,
                        contentColor = Color(0xFF071E2C),
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp),
                    ) {
                        Icon(Icons.Filled.Check, t("Vu"), modifier = Modifier.padding(3.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // §badge-langue : VF / VOSTFR / VO directement sur la carte.
                // La langue est deja deduite par detectDub() au moment de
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
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = Color.White),
                    maxLines = 2,
                    dialogTitle = t("Titre de l'épisode"),
                )
                val meta = buildList {
                    if (watched) add(t("Vu"))
                    if (downloaded) add(t("Hors-ligne"))
                    else if (localVideo) add(t("Local"))
                    sectionLabel?.let { add(it) } ?: if (isMovie) add(t("Film")) else episode.season?.let { add("Saison $it") }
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
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onSelectionToggle?.invoke() })
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onEdit != null) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.MoreVert, t("Modifier cet épisode"), tint = DetailsGlassPalette.MutedText)
                        }
                    }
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
                            contentColor = Color(0xFF071E2C),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.White.copy(alpha = 0.42f),
                            ),
                            shadowElevation = 5.dp,
                            modifier = Modifier.size(44.dp).minimumInteractiveComponentSize(),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, t("Lire"), modifier = Modifier.size(23.dp))
                            }
                        }
                    }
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
            Text(
                "Télécharger — ${episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode"}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onReload, enabled = !isLoading) {
                Text(t(if (isLoading) "Recherche…" else "Relancer"))
            }
            Row(
                Modifier
                    .fillMaxWidth()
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
                    FilterChip(selected = downloadQuality == null, onClick = { downloadQuality = null }, label = { Text(t("Toutes")) })
                    qualities.forEach { label ->
                        FilterChip(selected = downloadQuality == label, onClick = { downloadQuality = label }, label = { Text(t(label)) })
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
                        Button(onClick = onReload) { Text(t("Relancer la recherche")) }
                    }
                }
            } else {
                val grouped = links.filter { downloadQuality == null || it.quality.label == downloadQuality }
                    .groupBy { it.audioLang }.toList()
                    .sortedBy { AudioLang.entries.indexOf(it.first) }
                if (grouped.size > 1) {
                    Button(onClick = { onEnqueueAllAudio(scheduleOffPeak) }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Text(t(if (scheduleOffPeak) "Programmer toutes les langues audio" else "Télécharger toutes les langues audio"))
                    }
                }
                grouped.forEach { (lang, langLinks) ->
                    Text(audioSectionLabel(lang), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 6.dp))
                    langLinks.sortedByDescending { it.quality.pixels }.forEach { link ->
                        DownloadLinkRow(
                            link = link,
                            verification = verification[link.url] ?: StreamVerification.EXTRACTED,
                            durationMs = episode.durationMs,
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
    onEnqueue: () -> Unit,
    onDownloadSubtitle: (SubtitleTrack) -> Unit = {},
) {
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
    var octetsMesures by remember(link) { mutableStateOf<Long?>(null) }
    LaunchedEffect(link) {
        if (downloadable) {
            sizeLabel = withContext(Dispatchers.IO) {
                probeLinkSize(link, durationMs) { octetsMesures = it }
                    ?: EsNet.contentLength(link.url, link.headers)?.let {
                        octetsMesures = it
                        "${formatVideoSize(it)} annoncés"
                    }
                    ?: roughSizeLabel(link.quality.pixels, durationMs)
                    ?: "Taille non annoncée"
            }
        }
    }
    // Un fichier de moins de deux mégaoctets pour un épisode de plus de deux
    // minutes n'est pas l'épisode : c'est un extrait ou une démo. On le dit,
    // on ne le cache pas — la source reste proposée.
    val extraitProbable = octetsMesures?.let { n ->
        n in 1 until 2_000_000 && (durationMs ?: 0L) > 120_000L
    } == true
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(enabled = usable, onClick = onEnqueue)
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
                    if (extraitProbable) add("extrait probable, pas l'épisode entier")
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
            }
            if (usable) {
                Icon(Icons.Filled.Download, t("Télécharger"), tint = MaterialTheme.colorScheme.primary)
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
                httpSubs.forEachIndexed { idx, sub ->
                    val labelText = sub.label.ifBlank { sub.lang.ifBlank { "ST ${idx + 1}" } }
                    AssistChip(
                        onClick = { onDownloadSubtitle(sub) },
                        modifier = Modifier.testTag("episode_sub_download_btn_$idx"),
                        leadingIcon = {
                            Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                "${t("Sous-titre")} · $labelText",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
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

/** §tailles : sous le mégaoctet, on affiche des kilo-octets.
 *  Signalé par l'utilisateur : « Sendvid 0 Mo sur animesama ». Le fichier
 *  faisait 36 789 octets — un extrait de cinq secondes — et « %.0f Mo »
 *  arrondissait à « 0 Mo », ce qui ressemble à une mesure cassée. Une taille
 *  inconnue garde son propre libellé (« Taille non annoncée ») : ici on ne
 *  formate que ce qui est réellement mesuré. */
private fun formatVideoSize(bytes: Long): String {
    val mo = bytes / 1_048_576.0
    return when {
        mo >= 1024 -> "%.2f Go".format(mo / 1024)
        mo >= 1 -> "%.0f Mo".format(mo)
        bytes >= 1024 -> "%.0f Ko".format(bytes / 1024.0)
        else -> "$bytes o"
    }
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

/** §taille-mesuree : `onBytes` reçoit la taille réellement mesurée, quand il y
 *  en a une. L'écran s'en sert pour signaler un extrait (« 34 Ko » alors que
 *  l'épisode dure 24 minutes) sans jamais retirer le serveur de la liste :
 *  SendVid sert bel et bien ses fichiers, même courts. */
private suspend fun probeLinkSize(
    link: VideoLink,
    durationMs: Long?,
    onBytes: (Long) -> Unit = {},
): String? = sizeProbeGate.withPermit {
    // §abyss : la taille vient du flux lui-même (le CDN l'annonce au premier
    // `Range`), pas d'un HEAD HTTP sur un schéma qui n'en est pas un.
    if (dev.endlesssea.core.abyss.EsAbyss.estLien(link.url)) {
        val taille = runCatching {
            dev.endlesssea.core.abyss.EsAbyss.ouvrir(
                lien = link.url,
                position = 0L,
                entetes = link.headers,
                client = dev.endlesssea.core.net.HttpClients.baseBuilder().build(),
            ).use { flux -> flux.longueur }
        }.getOrNull()
        return@withPermit taille?.takeIf { it > 0 }?.let {
            onBytes(it)
            "${formatVideoSize(it)} annoncés"
        }
    }
    when (downloadSourceKind(link.streamType.name, link.url)) {
        DownloadSourceKind.DIRECT -> EsNet.contentLength(link.url, link.headers)?.let {
            onBytes(it)
            "${formatVideoSize(it)} annoncés"
        }
        DownloadSourceKind.HLS ->
            hlsSizeEstimator.estimate(link.url, link.headers, link.quality.pixels)
                ?.let { est -> onBytes(est.bytes); "≈ ${formatVideoSize(est.bytes)}" }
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
