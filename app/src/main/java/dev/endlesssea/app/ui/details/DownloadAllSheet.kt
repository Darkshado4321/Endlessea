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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import dev.endlesssea.app.downloads.DownloadMethodPreference
import dev.endlesssea.app.downloads.ExternalDownload
import dev.endlesssea.app.downloads.ExternalDownloadMethod
import dev.endlesssea.app.downloads.ExternalDownloadSpec
import dev.endlesssea.app.downloads.ExternalDownloadStore
import dev.endlesssea.app.downloads.ExternalStreamKind
import dev.endlesssea.app.downloads.ServerRank
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsButtonState
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsConfirmDialog
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.EsSheetHeader
import dev.endlesssea.app.ui.components.LocalEsFeedback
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
    val context = LocalContext.current
    val feedback = LocalEsFeedback.current
    var batchSystemConfirm by remember { mutableStateOf(false) }
    var batchSystemState by remember { mutableStateOf(EsButtonState.Normal) }
    var batchSystemMessage by remember { mutableStateOf<String?>(null) }
    val methodPreference = remember {
        ExternalDownloadStore.methodPreference(context)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            EsSheetHeader(
                title = if (movie) t("Télécharger") else sourceName,
                subtitle = t("Lot dans EndlessSea par défaut : reprise, " +
                    "sous-titres et flux segmentés gérés."),
                onClose = onDismiss,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Triple("rank", Icons.AutoMirrored.Filled.Sort, t("Critères")),
                    Triple("servers", Icons.Filled.Storage, t("Serveurs")),
                    Triple("episodes", Icons.AutoMirrored.Filled.ViewList, t("Épisodes")),
                ).forEach { (id, icon, label) ->
                    EsIconButton(
                        icon = icon,
                        contentDescription = label,
                        onClick = { page = id },
                        selected = page == id,
                        modifier = Modifier.testTag("download_all_page_$id"),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(420.dp)) {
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
                                EsChipAction(
                                    label = t("Auto"),
                                    selected = language == null,
                                    onClick = { language = null },
                                )
                                listOf(AudioLang.VF to "VF", AudioLang.VOSTFR to "VOSTFR", AudioLang.VO to "VO", AudioLang.MULTI to "MULTI").forEach { (value, label) ->
                                    EsChipAction(
                                        label = label,
                                        selected = language == value,
                                        onClick = { language = value },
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
                                EsIconButton(
                                    icon = Icons.Filled.Refresh,
                                    contentDescription = t("Rechercher les serveurs"),
                                    onClick = onRescan,
                                )
                            }
                            scanProgress?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                EsButton(
                                    label = t("Arrêter"),
                                    onClick = onCancelScan,
                                    role = EsButtonRole.Ghost,
                                )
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
                                    EsChipAction(
                                        label = title,
                                        selected = section == title,
                                        onClick = { section = title },
                                        modifier = Modifier.widthIn(max = 160.dp),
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
                                EsIconButton(
                                    icon = Icons.Filled.Search,
                                    contentDescription = t("Filtrer les épisodes"),
                                    onClick = { searchOpen = !searchOpen },
                                    selected = searchOpen,
                                )
                                EsIconButton(
                                    icon = Icons.Filled.DoneAll,
                                    contentDescription = t("Tous"),
                                    onClick = { shown.forEach { selected[it.id] = true } },
                                )
                                EsIconButton(
                                    icon = Icons.Filled.Close,
                                    contentDescription = t("Aucun"),
                                    onClick = { shown.forEach { selected[it.id] = false } },
                                )
                                EsIconButton(
                                    icon = Icons.Filled.LinearScale,
                                    contentDescription = t("Intervalle"),
                                    onClick = {
                                        val ids = shown.map { it.id }
                                        val chosen = selected.filterValues { it }.keys
                                        fillSelectionSpan(ids, chosen).forEach { selected[it] = true }
                                    },
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    t("Re-télécharger"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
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
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { selected[episode.id] = selected[episode.id] != true },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = selected[episode.id] == true, onCheckedChange = { selected[episode.id] = it })
                                    episode.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { thumb ->
                                        dev.endlesssea.app.SafeAsyncImage(
                                            url = thumb,
                                            contentDescription = null,
                                            modifier = Modifier.size(64.dp, 36.dp).clip(RoundedCornerShape(6.dp)),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                            targetWidthDp = 64f, targetHeightDp = 36f,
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
                                                // §feedback : un épisode sans serveur ne peut pas être mis en
                                                // file. On l'annonce explicitement au lieu de laisser un
                                                // statut vide qui laisse croire qu'il sera téléchargé.
                                                else -> t("Aucun serveur")
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (links.isEmpty() && !isDownloaded(episode.id)) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                    if (links.isEmpty()) {
                                        EsIconButton(
                                            icon = Icons.Filled.Refresh,
                                            contentDescription = t("Chercher les serveurs"),
                                            onClick = { onLoadLinks(episode) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // §tranche14-H : lot extérieur seulement si la méthode
            // mémorisée est le gestionnaire Android, avec compte chiffré
            // (fichiers directs connus seulement, jamais de playlist).
            val selectedIds = selected.filterValues { it }.keys
            val batchCounts = ExternalDownloadSpec.batchCounts(
                selectedEpisodeIds = selectedIds,
                kindsByEpisode = linksByEpisode.mapValues { (_, links) ->
                    links.map { ExternalDownloadSpec.classify(it.url, it.streamType.name) }
                },
            )
            when (methodPreference) {
                DownloadMethodPreference.SYSTEM -> {
                    EsButton(
                        label = t("Lot par le gestionnaire Android") +
                            " · ${batchCounts.eligible} " + t("direct(s)") +
                            if (batchCounts.ignored > 0) {
                                ", ${batchCounts.ignored} " + t("ignoré(s) (HLS/DASH/page)")
                            } else {
                                ""
                            },
                        icon = Icons.Filled.Download,
                        state = batchSystemState,
                        enabled = batchCounts.eligible > 0,
                        disabledReason = if (batchCounts.eligible == 0) {
                            t("Aucun lien direct connu pour la sélection")
                        } else {
                            null
                        },
                        onClick = { batchSystemConfirm = true },
                        role = EsButtonRole.Secondary,
                        modifier = Modifier.fillMaxWidth()
                            .testTag("download_all_system_batch"),
                    )
                }
                DownloadMethodPreference.OTHER_APP -> {
                    Text(
                        t("Lot vers une autre application : non proposé " +
                            "(un sélecteur par épisode serait ingérable). " +
                            "Le lot reste dans EndlessSea."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                else -> Unit
            }
            batchSystemMessage?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (batchSystemState == EsButtonState.Error) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (batchSystemConfirm) {
                EsConfirmDialog(
                    title = t("Envoyer le lot au gestionnaire Android ?"),
                    message = "${batchCounts.eligible} " +
                        t("fichier(s) direct(s) vers Downloads/EndlessSea") +
                        if (batchCounts.ignored > 0) {
                            ", ${batchCounts.ignored} " +
                                t("épisode(s) ignoré(s) car HLS/DASH/page.")
                        } else {
                            "."
                        } + " " + t("Sous-titres et reprise ne sont gérés " +
                            "que dans EndlessSea."),
                    confirmLabel = t("Envoyer le lot"),
                    onConfirm = {
                        batchSystemConfirm = false
                        batchSystemState = EsButtonState.Loading
                        var sent = 0
                        var failed = 0
                        episodes.filter { it.id in selectedIds }.forEach { episode ->
                            val link = linksByEpisode[episode.id].orEmpty()
                                .filter {
                                    ExternalDownloadSpec.classify(
                                        it.url,
                                        it.streamType.name,
                                    ) == ExternalStreamKind.DIRECT
                                }
                                .maxByOrNull { it.quality.pixels }
                                ?: return@forEach
                            val title = episode.title
                                ?: episode.number.toString().removeSuffix(".0")
                            val spec = ExternalDownloadSpec.spec(
                                url = link.url,
                                streamType = link.streamType.name,
                                headers = link.headers,
                                fileName = title,
                                subtitleCount = link.subtitles.size,
                            )
                            val result = ExternalDownload.system(
                                context = context,
                                url = link.url,
                                spec = spec,
                                title = title,
                                description = listOf(
                                    link.server,
                                    link.quality.label,
                                    link.audioLang.name,
                                ).filter { it.isNotBlank() }.joinToString(" · "),
                            )
                            if (result.success) {
                                sent++
                                ExternalDownloadStore.recordSent(
                                    context = context,
                                    dedupeKey = ExternalDownloadSpec.dedupeKey(
                                        mediaId = null,
                                        episodeId = episode.id,
                                        quality = link.quality.label,
                                        language = link.audioLang.name,
                                        method = ExternalDownloadMethod.SYSTEM,
                                        url = link.url,
                                    ),
                                    systemId = result.systemId,
                                )
                            } else {
                                failed++
                            }
                        }
                        batchSystemState = if (failed == 0) {
                            EsButtonState.Success
                        } else {
                            EsButtonState.Error
                        }
                        batchSystemMessage = "$sent " +
                            t("envoyé(s) au gestionnaire Android") +
                            if (failed > 0) ", $failed " + t("échec(s)") else ""
                        if (feedback != null) {
                            feedback.success(batchSystemMessage.orEmpty())
                        } else {
                            Toast.makeText(
                                context,
                                batchSystemMessage,
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    onDismiss = { batchSystemConfirm = false },
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EsButton(
                    label = t("Annuler"),
                    onClick = onDismiss,
                    role = EsButtonRole.Ghost,
                    modifier = Modifier.weight(1f),
                )
                val selectedCount = selected.count { it.value }
                // §feedback : annonce combien des épisodes sélectionnés n'ont pas de
                // serveur, pour que l'utilisateur comprenne pourquoi certains ne
                // seront pas mis en file sans avoir à deviner.
                val noServerSelected = selectedIds.count { linksByEpisode[it].orEmpty().isEmpty() }
                EsButton(
                    label = (if (scheduleOffPeak) t("Heures creuses") + " · " else "") +
                        t("Télécharger") + " · $selectedCount" +
                        (if (noServerSelected > 0) " (${noServerSelected} sans serveur)" else ""),
                    icon = Icons.Filled.Download,
                    enabled = selectedCount > 0,
                    disabledReason = if (selectedCount == 0) {
                        t("Sélectionnez au moins un épisode")
                    } else {
                        null
                    },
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
                    role = EsButtonRole.Primary,
                    modifier = Modifier.weight(1.4f)
                        .testTag("download_all_confirm"),
                )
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
