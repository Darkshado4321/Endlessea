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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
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
internal fun EpisodesHeaderBlock(
    hasMovies: Boolean,
    hasSeries: Boolean,
    shownCount: Int,
    totalCount: Int,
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
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    !hasSeries && hasMovies -> t("Film")
                    hasMovies -> t("Film & épisodes")
                    else -> t("Épisodes")
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "$shownCount/$totalCount",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(onClick = onToggleOffline, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (offlineOnly) Icons.Filled.Download else Icons.Filled.CloudOff,
                    t("Épisodes hors ligne"),
                    tint = if (offlineOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleSearch, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Search, t("Rechercher un épisode"))
            }
            IconButton(onClick = onOpenSeasonList, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ViewList, t("Tout voir dans cette saison"))
            }
        }
        if (selectionMode) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$selectedCount sélectionné(s)", Modifier.weight(1f))
                    TextButton(onClick = onToggleSelectAll) {
                        Text(t(if (allVisibleSelected) "Désélectionner tout" else "Tout sélectionner"))
                    }
                }
                Text(
                    t("Touchez deux épisodes éloignés puis Remplir l'intervalle."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (episodeSearchOpen) {
            OutlinedTextField(
                value = episodeQuery,
                onValueChange = onQueryChange,
                singleLine = true,
                label = { Text(t("Rechercher un titre ou un numéro d'épisode")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (shownCount == 0) {
            Text(t("Aucun épisode pour ces filtres."), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!mediaIsMovie && seasons.size > 1) {
            val thumbs = episodeCatalog.slots.groupBy { it.displaySeason }.mapValues { (_, slots) ->
                slots.firstNotNullOfOrNull { it.episode.thumbnailUrl }
            }
            SeasonPosterRow(
                seasons = seasons,
                selected = effectiveSeason,
                showAll = seasons.size > 1,
                titleOf = { number ->
                    val raw = episodeCatalog.slots.firstOrNull { it.displaySeason == number }?.rawSeason
                    seasonDisplayTitle(number, raw?.let { seasonMeta[it]?.name } ?: seasonMeta[number]?.name, raw?.let { seasonMeta[it]?.arcName })
                },
                posterOf = { number ->
                    val raw = episodeCatalog.slots.firstOrNull { it.displaySeason == number }?.rawSeason
                    seasonPoster(raw?.let { seasonMeta[it]?.posterUrl } ?: number?.let { seasonMeta[it]?.posterUrl }, number?.let { thumbs[it] }, titlePoster)
                },
                onSelect = onSelectSeason,
            )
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
) {
    if (totalEpisodes <= EPISODE_RANGE_PAGE_SIZE) return
    val rangeCount = (totalEpisodes + EPISODE_RANGE_PAGE_SIZE - 1) / EPISODE_RANGE_PAGE_SIZE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selectedRangeIndex == null,
            onClick = { onSelectRange(null) },
            modifier = Modifier.testTag("episode_range_all"),
            label = { Text(t("Tous ($totalEpisodes)"), maxLines = 1, softWrap = false) },
        )
        for (idx in 0 until rangeCount) {
            val start = idx * EPISODE_RANGE_PAGE_SIZE + 1
            val end = minOf((idx + 1) * EPISODE_RANGE_PAGE_SIZE, totalEpisodes)
            FilterChip(
                selected = selectedRangeIndex == idx,
                onClick = { onSelectRange(idx) },
                modifier = Modifier.testTag("episode_range_$idx"),
                label = { Text("$start–$end", maxLines = 1, softWrap = false) },
            )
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
) {
    val rowClick: () -> Unit = { if (selectionMode) onSelectionToggle?.invoke() else onPlay() }
    val rowLongClick: (() -> Unit)? = onLongSelect ?: onEdit
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 118.dp, height = 66.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(onClick = rowClick, onLongClick = rowLongClick),
            ) {
                val remoteThumb = episode.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                when {
                    remoteThumb != null -> SafeAsyncImage(url = remoteThumb, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    localVideo -> LocalVideoThumbnail(localThumbUri ?: episode.id, localVideoBytes, Modifier.fillMaxSize())
                    episode.thumbnailUrl != null -> SafeAsyncImage(url = episode.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                }
                if (watched) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.74f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
                ) {
                    Text(
                        if (episode.number.isFinite()) "EP ${episode.number.toString().removeSuffix(".0")}" else t("Fichier"),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (watched) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp),
                    ) {
                        Icon(Icons.Filled.Check, t("Vu"), modifier = Modifier.padding(3.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).combinedClickable(onClick = rowClick, onLongClick = rowLongClick)) {
                ExpandableText(
                    text = when {
                        isMovie -> episode.title?.takeIf { it.isNotBlank() } ?: mediaTitle ?: t("Film")
                        else -> episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: t("Épisode")
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = { onSelectionToggle?.invoke() })
            } else {
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.MoreVert, t("Modifier cet épisode"))
                    }
                }
                if (loading) {
                    EsLoadingIndicator(Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp)
                } else if (downloaded || canDownload) {
                    IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (downloaded) Icons.Filled.Delete else Icons.Filled.Download,
                            t(if (downloaded) "Supprimer le fichier hors ligne" else "Télécharger l'épisode"),
                            tint = MaterialTheme.colorScheme.primary,
                        )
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
                .clickable(enabled = downloadable, onClick = onEnqueue)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${link.server} · ${link.quality.label}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (downloadable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val extras = buildList {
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
            }
            if (downloadable) {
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
        DownloadSourceKind.HLS -> hlsSizeEstimator.estimate(link.url, link.headers, link.quality.pixels)?.let { "≈ ${formatVideoSize(it.bytes)}" }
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
