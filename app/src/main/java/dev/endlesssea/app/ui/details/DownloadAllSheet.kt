package dev.endlesssea.app.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.downloads.ServerRank
import dev.endlesssea.app.downloads.ServerRanks
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.VideoLink
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadAllSheet(
    sourceName: String,
    movie: Boolean,
    episodes: List<Episode>,
    groups: List<Pair<String, List<Episode>>>,
    linksByEpisode: Map<String, List<VideoLink>>,
    loadingEpisodeId: String?,
    initialSelection: Set<String>?,
    storedOrder: List<String>,
    storedRanks: Map<String, ServerRank>,
    downloadCriteriaIds: List<String> = dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD.map { it.id },
    preferDirectDownloads: Boolean = false,
    scanProgress: String?,
    scheduleHoursLabel: String = "00h–07h",
    isDownloaded: (String) -> Boolean,
    onStartScan: () -> Unit,
    onRescan: () -> Unit,
    onCancelScan: () -> Unit,
    onLoadLinks: (Episode) -> Unit,
    onDismiss: () -> Unit,
    onSaveDownloadCriteria: (List<String>, Boolean) -> Unit = { _, _ -> },
    onConfirm: (
        episodes: List<Episode>,
        order: List<String>,
        excluded: Set<String>,
        ranks: Map<String, ServerRank>,
        language: AudioLang?,
        quality: Quality?,
        redownload: Boolean,
        allAudio: Boolean,
        scheduleOffPeak: Boolean,
    ) -> Unit,
) {
    DisposableEffect(Unit) {
        onStartScan()
        onDispose { onCancelScan() }
    }
    val detected = remember(linksByEpisode) {
        linksByEpisode.values.flatten().mapNotNull { it.server?.takeIf { name -> name.isNotBlank() } }.distinct()
    }
    val resolutions = remember(linksByEpisode) { serverResolutions(linksByEpisode.values.flatten()) }
    val split = remember(storedOrder, detected) { ServerRanks.split(storedOrder, detected) }
    var videoOrder by remember { mutableStateOf(split.first) }
    var rememberedOrder by remember { mutableStateOf(split.second) }
    LaunchedEffect(detected, storedOrder) {
        val next = ServerRanks.split(storedOrder, detected)
        videoOrder = (videoOrder.filter { it in next.first } + next.first.filter { it !in videoOrder }).distinct()
        rememberedOrder = (rememberedOrder.filter { it in next.second } + next.second.filter { it !in rememberedOrder }).distinct()
    }
    var inactive by remember { mutableStateOf(setOf<String>()) }
    var languages by remember {
        mutableStateOf(storedRanks.values.firstOrNull()?.languages ?: ServerRanks.DEFAULT_LANGUAGES)
    }
    var qualities by remember {
        mutableStateOf(storedRanks.values.firstOrNull()?.qualities ?: ServerRanks.DEFAULT_QUALITIES)
    }
    var criteriaOrder by remember(downloadCriteriaIds) {
        mutableStateOf(
            dev.endlesssea.app.downloads.PriorityCriterion.decode(
                downloadCriteriaIds,
                dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
            ),
        )
    }
    var preferDirect by remember(preferDirectDownloads) { mutableStateOf(preferDirectDownloads) }
    var language by remember { mutableStateOf<AudioLang?>(null) }
    var quality by remember { mutableStateOf<Quality?>(null) }
    var redownload by remember { mutableStateOf(false) }
    var allAudio by remember { mutableStateOf(false) }
    var scheduleOffPeak by remember { mutableStateOf(false) }
    var episodeQuery by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var section by remember(groups, initialSelection) {
        mutableStateOf(
            groups.firstOrNull { (_, eps) -> initialSelection != null && eps.any { it.id in initialSelection } }?.first
                ?: groups.firstOrNull()?.first,
        )
    }
    val selected = remember(episodes, initialSelection) {
        mutableStateMapOf<String, Boolean>().apply {
            episodes.forEach { episode ->
                put(episode.id, initialSelection?.let { episode.id in it } ?: true)
            }
        }
    }
    var page by remember(initialSelection) { mutableStateOf("episodes") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(dev.endlesssea.app.ui.components.dialogContentMaxHeight(680.dp))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (movie) dev.endlesssea.app.i18n.t("Télécharger") else sourceName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, dev.endlesssea.app.i18n.t("Fermer")) }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "rank" to Icons.AutoMirrored.Filled.Sort,
                    "servers" to Icons.Filled.Storage,
                    "episodes" to Icons.AutoMirrored.Filled.ViewList,
                ).forEach { (id, icon) ->
                    IconButton(onClick = { page = id }) {
                        Icon(
                            icon,
                            contentDescription = id,
                            tint = if (page == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val sharedRanks = (videoOrder + rememberedOrder).associateWith { ServerRank(languages, qualities) }
                when (page) {
                    "rank" -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Text("Ordre des critères (téléchargement)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            RankLine(criteriaOrder.map { it.label }) { nextLabels ->
                                val nextCriteria = nextLabels.mapNotNull { lbl ->
                                    criteriaOrder.firstOrNull { it.label == lbl }
                                }
                                if (nextCriteria.size == criteriaOrder.size) {
                                    criteriaOrder = nextCriteria
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { preferDirect = !preferDirect }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(dev.endlesssea.app.i18n.t("Prioriser MP4/MKV directs avant HLS"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(checked = preferDirect, onCheckedChange = { preferDirect = it })
                            }
                            Text("Ordre des langues", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                            RankLine(languages) { languages = it }
                            Text("Ordre des qualités", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                            RankLine(qualities.map { qualityLabel(it) }) { next ->
                                qualities = next.map { qualityCode(it) }
                            }
                        }
                        item {
                            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = language == null,
                                    onClick = { language = null },
                                    modifier = Modifier.widthIn(max = 72.dp),
                                    label = { Text(dev.endlesssea.app.i18n.t("Auto"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                )
                                listOf(AudioLang.VF to "VF", AudioLang.VOSTFR to "VOSTFR", AudioLang.VO to "VO", AudioLang.MULTI to "MULTI").forEach { (value, label) ->
                                    FilterChip(
                                        selected = language == value,
                                        onClick = { language = value },
                                        modifier = Modifier.widthIn(max = 72.dp),
                                        label = { Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { allAudio = !allAudio }.padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(dev.endlesssea.app.i18n.t("Télécharger toutes les langues audio"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = allAudio, onCheckedChange = { allAudio = it })
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { scheduleOffPeak = !scheduleOffPeak }.padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(dev.endlesssea.app.i18n.t("Programmer en heures creuses"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        dev.endlesssea.app.i18n.t("Plage WorkManager : $scheduleHoursLabel"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = scheduleOffPeak, onCheckedChange = { scheduleOffPeak = it })
                            }
                        }
                    }
                    "servers" -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Priorité des serveurs", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                                IconButton(onClick = onRescan) { Icon(Icons.Filled.Refresh, dev.endlesssea.app.i18n.t("Rechercher les serveurs")) }
                            }
                            scanProgress?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = onCancelScan) { Text(dev.endlesssea.app.i18n.t("Arrêter"), maxLines = 1, softWrap = false) }
                            }
                        }
                        item {
                            if (videoOrder.isEmpty()) {
                                Text(dev.endlesssea.app.i18n.t("Aucun serveur pour l'instant."), style = MaterialTheme.typography.bodyMedium)
                            } else {
                                ServerOrderBlock(
                                    videoOrder, inactive, sharedRanks, showRanks = false,
                                    resolutions = resolutions,
                                    onMove = { from, to -> videoOrder = videoOrder.toMutableList().apply { add(to, removeAt(from)) } },
                                    onToggle = { server, on -> inactive = if (on) inactive - server else inactive + server },
                                    onRank = { _, rank -> languages = rank.languages; qualities = rank.qualities },
                                )
                            }
                        }
                    }
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                groups.forEach { (title, _) ->
                                    FilterChip(
                                        selected = section == title,
                                        onClick = { section = title },
                                        modifier = Modifier.widthIn(max = 96.dp),
                                        label = { Text(title, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                            if (searchOpen) {
                                androidx.compose.material3.OutlinedTextField(
                                    value = episodeQuery,
                                    onValueChange = { episodeQuery = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val shown = groups.firstOrNull { it.first == section }?.second ?: groups.flatMap { it.second }
                                IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Filled.Search, dev.endlesssea.app.i18n.t("Rechercher")) }
                                IconButton(onClick = { shown.forEach { selected[it.id] = true } }) { Icon(Icons.Filled.DoneAll, dev.endlesssea.app.i18n.t("Tous")) }
                                IconButton(onClick = { shown.forEach { selected[it.id] = false } }) { Icon(Icons.Filled.Close, dev.endlesssea.app.i18n.t("Aucun")) }
                                IconButton(onClick = {
                                    val ids = shown.map { it.id }
                                    val chosen = selected.filterValues { it }.keys
                                    fillSelectionSpan(ids, chosen).forEach { selected[it] = true }
                                }) { Icon(Icons.Filled.LinearScale, dev.endlesssea.app.i18n.t("Intervalle")) }
                                Spacer(Modifier.weight(1f))
                                Switch(checked = redownload, onCheckedChange = { redownload = it })
                            }
                        }
                        val visibleGroups = if (section == null) groups else groups.filter { it.first == section }
                        visibleGroups.forEach { (title, eps) ->
                            val filtered = eps.filter { episode ->
                                val q = episodeQuery.trim()
                                q.isBlank() || (episode.title ?: "").contains(q, true) || episode.number.toString().contains(q)
                            }
                            if (filtered.isEmpty()) return@forEach
                            item(key = "g-$title") {
                                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                            items(filtered, key = { it.id }) { episode ->
                                val links = linksByEpisode[episode.id].orEmpty()
                                Row(
                                    Modifier.fillMaxWidth().clickable { selected[episode.id] = selected[episode.id] != true },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = selected[episode.id] == true, onCheckedChange = { selected[episode.id] = it })
                                    episode.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { thumb ->
                                        dev.endlesssea.app.SafeAsyncImage(
                                            url = thumb,
                                            contentDescription = null,
                                            modifier = Modifier.size(64.dp, 36.dp).clip(RoundedCornerShape(6.dp)),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            episode.title ?: episode.number.toString().removeSuffix(".0"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            when {
                                                loadingEpisodeId == episode.id -> "…"
                                                links.isNotEmpty() -> episodeServerLine(links)
                                                isDownloaded(episode.id) -> "⤓"
                                                else -> ""
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (links.isEmpty()) {
                                        IconButton(onClick = { onLoadLinks(episode) }) {
                                            Icon(Icons.Filled.Refresh, dev.endlesssea.app.i18n.t("Chercher"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
                Button(
                    onClick = {
                        val order = videoOrder + rememberedOrder
                        val ranks = order.associateWith { ServerRank(languages, qualities) }
                        onSaveDownloadCriteria(criteriaOrder.map { it.id }, preferDirect)
                        onConfirm(
                            episodes.filter { selected[it.id] == true },
                            order,
                            inactive,
                            ranks,
                            language,
                            quality,
                            redownload,
                            allAudio,
                            scheduleOffPeak,
                        )
                    },
                    modifier = Modifier.weight(1.4f),
                ) {
                    Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val prefix = if (scheduleOffPeak) "Heures creuses · " else ""
                    Text("$prefix${selected.count { it.value }}", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun qualityLabel(code: String) = when (code) {
    "Q4K" -> "2160p"
    "Q1440" -> "1440p"
    "Q1080" -> "1080p"
    "Q720" -> "720p"
    "Q480" -> "480p"
    "Q360" -> "360p"
    else -> "?"
}

private fun qualityCode(label: String) = when (label) {
    "2160p" -> "Q4K"
    "1440p" -> "Q1440"
    "1080p" -> "Q1080"
    "720p" -> "Q720"
    "480p" -> "Q480"
    "360p" -> "Q360"
    else -> "UNKNOWN"
}
