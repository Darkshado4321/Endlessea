package dev.endlesssea.app.ui.downloads

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.i18n.t
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.endlesssea.app.ui.components.EndlessSeaTopBar
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.player.PlayConfirm
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.app.ui.settings.PermissionsAndSdModalSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onOpenTorrents: () -> Unit = {},
    onOpenIptv: () -> Unit = {},
    onOpenLocalAnalytics: () -> Unit = {},
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val wifiOnly by viewModel.wifiOnly.collectAsState()
    val allowMobileData by viewModel.allowMobileData.collectAsState()
    val torrentMobileData by viewModel.torrentMobileData.collectAsState()
    val requireCharging by viewModel.requireCharging.collectAsState()
    val requireBatteryNotLow by viewModel.requireBatteryNotLow.collectAsState()
    val requireStorageNotLow by viewModel.requireStorageNotLow.collectAsState()
    val scheduleEnabled by viewModel.scheduleEnabled.collectAsState()
    val scheduleStart by viewModel.scheduleStartHour.collectAsState()
    val scheduleEnd by viewModel.scheduleEndHour.collectAsState()
    val batteryStatus by viewModel.batteryStatus.collectAsState()
    val activeStorageRoot by viewModel.storageRoot.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshStorageSummary()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var exportTargetId by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<DownloadRowUi?>(null) }
    var permissionsSheetOpen by remember { mutableStateOf(false) }

    deleteCandidate?.let { row ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.cancel(row.id)
                    deleteCandidate = null
                }) { Text(t("Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(t("Annuler")) }
            },
            title = { Text(t("Supprimer ce téléchargement ?")) },
            text = { Text(t(row.title)) },
        )
    }

    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            exportTargetId?.let { viewModel.exportToTree(it, u.toString()) }
            exportTargetId = null
        }
    }

    val sdFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.onStorageFolderAuthorized(u.toString())
        }
    }

    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.extractZipUri(it.toString()) }
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearNotice()
        }
    }

    var collapsedSeries by remember { mutableStateOf(setOf<String>()) }
    var moreOpen by remember { mutableStateOf(false) }
    var schedulerOpen by remember { mutableStateOf(false) }
    var languageFilter by remember { mutableStateOf<String?>(null) }
    var serverFilter by remember { mutableStateOf<String?>(null) }
    var qualityFilter by remember { mutableStateOf<String?>(null) }

    fun languageOf(row: DownloadRowUi): String = row.language.ifBlank {
        DownloadsViewModel.detectLanguageBadge(row.title, row.server)
    }

    fun serverOf(row: DownloadRowUi) = row.server.ifBlank { row.detail.substringBefore(" ·").ifBlank { "Source" } }
    fun qualityOf(row: DownloadRowUi) = row.quality.ifBlank { "?" }

    val visibleRows = state.rows.filter { row ->
        (languageFilter == null || languageOf(row) == languageFilter) &&
            (serverFilter == null || serverOf(row) == serverFilter) &&
            (qualityFilter == null || qualityOf(row) == qualityFilter)
    }
    val languages = state.rows.map { languageOf(it) }.distinct().sorted()
    val servers = state.rows.map { serverOf(it) }.distinct().sorted()
    val qualities = state.rows.map { qualityOf(it) }.filter { it.isNotBlank() && it != "?" }.distinct()
        .sortedByDescending { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }

    val strictWifiActive = wifiOnly && !allowMobileData

    Column(Modifier.fillMaxSize()) {

        if (moreOpen) {
            val filterSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { moreOpen = false },
                sheetState = filterSheetState,
                modifier = Modifier.testTag("downloads_filter_sheet"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            t("Filtres, tri & outils"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (languageFilter != null || serverFilter != null || qualityFilter != null) {
                            TextButton(
                                onClick = { languageFilter = null; serverFilter = null; qualityFilter = null },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text(t("Réinitialiser")) }
                        }
                    }

                    Text(t("Trier par"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        DownloadSort.entries.forEach { s ->
                            FilterChip(
                                selected = state.sort == s,
                                onClick = { viewModel.setSort(s) },
                                label = { Text(t(s.label), maxLines = 1, softWrap = false) },
                            )
                        }
                        FilledTonalButton(
                            onClick = viewModel::toggleOrder,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(if (state.ascending) t("Croissant") else t("Récent d'abord"), maxLines = 1, softWrap = false)
                        }
                    }

                    if (languages.isNotEmpty()) {
                        Text(t("Langue"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChip(selected = languageFilter == null, onClick = { languageFilter = null }, label = { Text(t("Toutes"), maxLines = 1, softWrap = false) })
                            languages.forEach { lang ->
                                FilterChip(
                                    selected = languageFilter == lang,
                                    onClick = { languageFilter = if (languageFilter == lang) null else lang },
                                    label = { Text(lang, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }

                    if (servers.isNotEmpty()) {
                        Text(t("Serveur"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChip(selected = serverFilter == null, onClick = { serverFilter = null }, label = { Text(t("Tous"), maxLines = 1, softWrap = false) })
                            servers.forEach { server ->
                                FilterChip(
                                    selected = serverFilter == server,
                                    onClick = { serverFilter = if (serverFilter == server) null else server },
                                    modifier = Modifier.widthIn(max = 160.dp),
                                    label = { Text(server, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }

                    if (qualities.isNotEmpty()) {
                        Text(t("Qualité"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            FilterChip(selected = qualityFilter == null, onClick = { qualityFilter = null }, label = { Text(t("Toutes"), maxLines = 1, softWrap = false) })
                            qualities.forEach { q ->
                                FilterChip(
                                    selected = qualityFilter == q,
                                    onClick = { qualityFilter = if (qualityFilter == q) null else q },
                                    label = { Text(q, maxLines = 1, softWrap = false) },
                                )
                            }
                        }
                    }

                    HorizontalDivider()
                    Text(t("Maintenance & modules"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.verifyIntegrity(); moreOpen = false },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_verify_sha_btn"),
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(t("Vérifier SHA-256"), maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = { viewModel.tidyTempFiles(); moreOpen = false },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(t("Nettoyer temp."), maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = {
                                moreOpen = false
                                zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_extract_zip_btn"),
                        ) {
                            Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(t("Extraire .zip"), maxLines = 1, softWrap = false)
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 18.dp).horizontalScroll(rememberScrollState()),
                    ) {
                        OutlinedButton(
                            onClick = { moreOpen = false; onOpenTorrents() },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text(t("Torrents"), maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { moreOpen = false; onOpenIptv() },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) { Text(t("IPTV"), maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = { moreOpen = false; onOpenLocalAnalytics() },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Icon(Icons.Filled.PieChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(t("Statistiques"), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // §defilement : derniere enfant d'une Column deja occupee par l'en-tete,
        // la rangee d'onglets et la barre d'actions. Avec fillMaxSize() elle
        // reclamait toute la hauteur en plus de ses freres, donc le bas de la
        // liste tombait hors de l'ecran. weight(1f) lui donne la place restante.
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "downloads_streaming_header") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.size(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    t("Téléchargements"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                                Text(
                                    buildString {
                                        val taskActive = state.activeCount + state.queuedCount
                                        append("${state.totalCount} ${t("élément(s)")}")
                                        if (taskActive > 0) append(" · $taskActive ${t("actif(s)")}")
                                        if (state.totalSpeedBytesPerSec > 0L) {
                                            append(" · ${DownloadsViewModel.formatBytes(state.totalSpeedBytesPerSec)}/s")
                                        }
                                        append(" · ")
                                        append(state.networkStateLabel)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { schedulerOpen = true },
                                modifier = Modifier.size(48.dp).testTag("downloads_scheduler_button"),
                            ) {
                                Icon(
                                    Icons.Filled.Schedule,
                                    contentDescription = t("Planification"),
                                    tint = if (scheduleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { moreOpen = true },
                                modifier = Modifier.size(48.dp).testTag("downloads_more_button"),
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = t("Options et filtres"))
                            }
                        }

                        // Tableau de bord de file active + actions groupées
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                            modifier = Modifier.fillMaxWidth().testTag("downloads_queue_dashboard"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = when (state.networkStateLabel) {
                                                "Wi-Fi" -> Icons.Filled.Wifi
                                                "Hors ligne" -> Icons.Filled.WifiOff
                                                else -> Icons.Filled.SignalCellularAlt
                                            },
                                            contentDescription = null,
                                            tint = if (state.networkStateLabel == "Hors ligne") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = "${state.networkStateLabel} (${if (strictWifiActive) t("Wi-Fi seul") else t("Wi-Fi + mobile")})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Text(
                                        text = if (state.totalSpeedBytesPerSec > 0L) {
                                            "${DownloadsViewModel.formatBytes(state.totalSpeedBytesPerSec)}/s"
                                        } else {
                                            "${state.activeCount + state.queuedCount} ${t("en file")}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (state.activeCount + state.queuedCount > 0 || state.pausedCount > 0 || state.failedCount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (state.activeCount + state.queuedCount > 0) {
                                            FilledTonalButton(
                                                onClick = viewModel::pauseAll,
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_pause_all_btn"),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text(t("Tout mettre en pause"), maxLines = 1, softWrap = false)
                                            }
                                        }
                                        if (state.pausedCount > 0) {
                                            FilledTonalButton(
                                                onClick = viewModel::resumeAll,
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_resume_all_btn"),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text(t("Tout reprendre (${state.pausedCount})"), maxLines = 1, softWrap = false)
                                            }
                                        }
                                        if (state.failedCount > 0) {
                                            OutlinedButton(
                                                onClick = viewModel::retryFailed,
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_retry_button"),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text(t("Relancer les échecs (${state.failedCount})"), maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DownloadFilter.entries.forEach { f ->
                                val count = state.filterCounts[f] ?: if (f == DownloadFilter.TOUS) state.totalCount else 0
                                val selected = state.filter == f
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.setFilter(f) },
                                    modifier = Modifier.testTag("downloads_filter_${f.name}"),
                                    label = {
                                        Text(
                                            if (count > 0 || f == DownloadFilter.TOUS) "${t(f.label)} ($count)" else t(f.label),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "downloads_storage_progress") {
                DownloadsStorageProgressCard(
                    summary = state.storageSummary,
                    onPickFolder = { sdFolderLauncher.launch(null) },
                    onOpenPermissions = { permissionsSheetOpen = true },
                    onCleanOld = { viewModel.tidy() },
                )
            }
            item(key = "workmanager_active_tracker") {
                WorkManagerActiveDownloadsSection(
                    rows = state.rows,
                    onPauseAll = viewModel::pauseAll,
                    onResumeAll = viewModel::resumeAll,
                )
            }
            if (visibleRows.isEmpty()) {
                item {
                    dev.endlesssea.app.ui.components.EsEmptyState(
                        title = t(if (state.totalCount == 0) "Aucun téléchargement" else "Aucun élément dans ce filtre"),
                        message = t(
                            if (state.totalCount == 0)
                                "Depuis une fiche : « Télécharger » puis choisis le serveur et la qualité."
                            else "Aucun élément ne correspond à ce filtre.",
                        ),
                        icon = Icons.Filled.Download,
                    )
                }
            }
            val byServer = state.sort == DownloadSort.SERVEUR
            visibleRows.groupBy { if (byServer) "server:" + serverOf(it) else it.seriesKey }.forEach { (seriesKey, episodes) ->
                item(key = "series:$seriesKey") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth().clickable {
                            collapsedSeries = if (seriesKey in collapsedSeries) collapsedSeries - seriesKey else collapsedSeries + seriesKey
                        },
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        val heading = if (byServer) serverOf(episodes.first()) else episodes.first().seriesTitle
                        Text(
                            "${if (seriesKey in collapsedSeries) "▸" else "▾"} $heading · ${episodes.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (seriesKey !in collapsedSeries) items(episodes, key = { it.id }) { task ->
                    DownloadCard(
                        row = task,
                        modifier = if (LocalAppMotion.current.enabled) Modifier.animateItem() else Modifier,
                        onPause = { viewModel.pause(task.id) },
                        onResume = { viewModel.resume(task.id) },
                        onCancel = { viewModel.cancel(task.id) },
                        onMoveUp = { viewModel.reorder(task.id, up = true) },
                        onMoveDown = { viewModel.reorder(task.id, up = false) },
                        onPlay = {
                            viewModel.play(task.id) {
                                PlayConfirm.request(task.title) {
                                    context.startActivity(Intent(context, PlayerActivity::class.java))
                                }
                            }
                        },
                        onMove = { exportTargetId = task.id; treeLauncher.launch(null) },
                        onExtractArchive = { viewModel.extractArchive(task.id) },
                        onUpdateLink = { newUrl -> viewModel.updateTaskLink(task.id, newUrl) },
                        onRefreshLink = { viewModel.refreshTaskLink(task.id) },
                        onSwitchAlternativeServer = { viewModel.switchToAlternativeServer(task.id) },
                        onLongPress = { deleteCandidate = task },
                    )
                }
            }
        }
    }

    if (schedulerOpen) {
        var draftEnabled by remember(scheduleEnabled) { mutableStateOf(scheduleEnabled) }
        var draftStart by remember(scheduleStart) { mutableIntStateOf(scheduleStart.coerceIn(0, 23)) }
        var draftEnd by remember(scheduleEnd) { mutableIntStateOf(scheduleEnd.coerceIn(0, 23)) }
        var draftWifi by remember(wifiOnly) { mutableStateOf(wifiOnly) }
        var draftCharging by remember(requireCharging) { mutableStateOf(requireCharging) }
        var draftBatteryOk by remember(requireBatteryNotLow) { mutableStateOf(requireBatteryNotLow) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { schedulerOpen = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    t("Planificateur WorkManager"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    t("Programmez les téléchargements automatiques sur votre plage horaire et selon l'état du réseau ou de la batterie."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth().clickable { draftEnabled = !draftEnabled },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Activer la fenêtre horaire"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = draftEnabled,
                        onCheckedChange = { draftEnabled = it },
                        modifier = Modifier.testTag("scheduler_enable_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(Triple("00h–07h", 0, 7), Triple("23h–06h", 23, 6), Triple("01h–08h", 1, 8)).forEach { (lbl, s, e) ->
                        FilterChip(
                            selected = draftStart == s && draftEnd == e,
                            onClick = { draftStart = s; draftEnd = e; draftEnabled = true },
                            label = { Text(lbl, maxLines = 1, softWrap = false) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(t("Début"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { draftStart = (draftStart + 23) % 24 },
                                    modifier = Modifier.size(48.dp),
                                ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                Text("%02dh".format(draftStart), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { draftStart = (draftStart + 1) % 24 },
                                    modifier = Modifier.size(48.dp),
                                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                            }
                        }
                    }
                    GlassCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(10.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(t("Fin"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { draftEnd = (draftEnd + 23) % 24 },
                                    modifier = Modifier.size(48.dp),
                                ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                                Text("%02dh".format(draftEnd), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { draftEnd = (draftEnd + 1) % 24 },
                                    modifier = Modifier.size(48.dp),
                                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().clickable { draftWifi = !draftWifi },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Wi-Fi uniquement (réseau illimité)"), modifier = Modifier.weight(1f))
                    Switch(checked = draftWifi, onCheckedChange = { draftWifi = it }, modifier = Modifier.testTag("scheduler_wifi_switch"))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { draftCharging = !draftCharging },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Uniquement en charge"), modifier = Modifier.weight(1f))
                    Switch(checked = draftCharging, onCheckedChange = { draftCharging = it }, modifier = Modifier.testTag("scheduler_charging_switch"))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { draftBatteryOk = !draftBatteryOk },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Pause automatique si batterie faible"), modifier = Modifier.weight(1f))
                    Switch(checked = draftBatteryOk, onCheckedChange = { draftBatteryOk = it }, modifier = Modifier.testTag("scheduler_battery_switch"))
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = { schedulerOpen = false }, modifier = Modifier.weight(1f)) {
                        Text(t("Fermer"))
                    }
                    Button(
                        onClick = {
                            viewModel.updateGlobalSchedule(
                                enabled = draftEnabled,
                                startHour = draftStart,
                                endHour = draftEnd,
                                wifiOnly = draftWifi,
                                requireCharging = draftCharging,
                                requireBatteryNotLow = draftBatteryOk,
                            )
                            schedulerOpen = false
                        },
                        modifier = Modifier.weight(1.4f).testTag("scheduler_apply_button"),
                    ) {
                        Text(t("Appliquer"))
                    }
                }
            }
        }
    }

    if (permissionsSheetOpen) {
        PermissionsAndSdModalSheet(
            activeStorageUri = activeStorageRoot,
            onStorageAuthorized = { uri -> viewModel.onStorageFolderAuthorized(uri) },
            onDismiss = {
                permissionsSheetOpen = false
                viewModel.refreshStorageSummary()
            },
        )
    }
}

@Composable
private fun DownloadsStorageProgressCard(
    summary: DownloadStorageSummaryUi,
    onPickFolder: () -> Unit,
    onOpenPermissions: () -> Unit,
    onCleanOld: () -> Unit,
) {
    val total = summary.totalBytes.coerceAtLeast(1L)
    val usedDeviceFrac = ((summary.totalBytes - summary.freeBytes).toFloat() / total).coerceIn(0f, 1f)
    val downloadsFrac = ((summary.completedDownloadsBytes + summary.queuedRemainingBytes).toFloat() / total)
        .coerceIn(0f, 1f)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("downloads_storage_progress_card"),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (summary.hasSdCardVolume) Icons.Filled.SdCard else Icons.Filled.Storage,
                        contentDescription = null,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = summary.volumeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val breakdown = buildString {
                        append("${DownloadsViewModel.formatBytes(summary.freeBytes)} libres")
                        if (summary.totalBytes > 0L) append(" / ${DownloadsViewModel.formatBytes(summary.totalBytes)}")
                        if (summary.completedDownloadsBytes > 0L) {
                            append(" · ${DownloadsViewModel.formatBytes(summary.completedDownloadsBytes)} acquis")
                        }
                    }
                    Text(
                        text = breakdown,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_permissions_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = if (summary.hasSdCardVolume) t("SD / Droits") else t("Droits"),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (summary.totalBytes > 0L) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .testTag("downloads_storage_progress_bar"),
                ) {
                    LinearProgressIndicator(
                        progress = { usedDeviceFrac },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    if (downloadsFrac > 0f) {
                        LinearProgressIndicator(
                            progress = { downloadsFrac.coerceAtMost(usedDeviceFrac.coerceAtLeast(downloadsFrac)) },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = if (summary.freeBytes < (1L shl 30)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            trackColor = androidx.compose.ui.graphics.Color.Transparent,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val queueInfo = buildString {
                    if (summary.queuedRemainingBytes > 0L) {
                        append("${DownloadsViewModel.formatBytes(summary.queuedRemainingBytes)} restants en file")
                    } else if (summary.safAuthorizedCount > 0) {
                        append("${summary.safAuthorizedCount} dossier(s) autorisé(s)")
                    } else {
                        append(t("Stockage public Movies/EndlessSea"))
                    }
                    if (summary.pausedCount > 0) append(" · ${summary.pausedCount} en pause")
                }
                Text(
                    text = queueInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPickFolder,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_pick_sd_btn"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(t("Dossier SD / SAF"), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onCleanOld,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("downloads_clean_temp_btn"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(t("Nettoyer temp."), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                }
            }
            if (summary.hasMissingCriticalPermission) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPermissions),
                ) {
                    Text(
                        text = t("Certaines autorisations manquent (carte SD, notifications ou batterie). Touchez pour tout activer."),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}


