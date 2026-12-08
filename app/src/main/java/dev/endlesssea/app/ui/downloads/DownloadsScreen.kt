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
import dev.endlesssea.app.ui.components.EndlessSeaTopBar
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.player.PlayConfirm
import dev.endlesssea.app.ui.player.PlayerActivity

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
    val context = LocalContext.current

    var exportTargetId by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<DownloadRowUi?>(null) }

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

    fun languageOf(row: DownloadRowUi): String {
        val name = row.title.uppercase()
        return when {
            "VOSTFR" in name -> "VOSTFR"
            "VF" in name -> "VF"
            "MULTI" in name -> "MULTI"
            "VO" in name -> "VO"
            else -> "Autre"
        }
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
        EndlessSeaTopBar(
            title = t("Téléchargements"),
            subtitle = "${state.totalCount} tâche(s) · ${state.rows.count { it.status == "DOWNLOADING" }} active(s)",
            icon = Icons.Filled.Download,
        )

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("downloads_wifi_banner"),
            cornerRadius = 18.dp,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (strictWifiActive) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = if (strictWifiActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = buildString {
                        append(if (strictWifiActive) t("Wi-Fi strict actif") else t("Données mobiles autorisées"))
                        if (requireCharging) append(" · " + t("En charge"))
                        if (requireBatteryNotLow) append(" · " + t("Batterie OK"))
                        if (requireStorageNotLow) append(" · " + t("Stockage OK"))
                        append(" · ")
                        append(if (torrentMobileData) t("Torrents 4G/5G ON") else t("Torrents Wi-Fi seul"))
                        if (scheduleEnabled) append(" · ${scheduleStart}h–${scheduleEnd}h")
                        when (batteryStatus.pauseReason) {
                            dev.endlesssea.downloader.BatteryPauseReason.POWER_SAVE_MODE ->
                                append(" · " + t("Économiseur d'énergie (pause)"))
                            dev.endlesssea.downloader.BatteryPauseReason.LOW_BATTERY ->
                                append(" · " + t("Batterie faible (${batteryStatus.snapshot.levelPct}%)"))
                            dev.endlesssea.downloader.BatteryPauseReason.CHARGING_REQUIRED ->
                                append(" · " + t("En attente secteur"))
                            dev.endlesssea.downloader.BatteryPauseReason.NONE -> {}
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            leadingIcon = {
                                Icon(
                                    when (f) {
                                        DownloadFilter.TOUS -> Icons.Filled.Apps
                                        DownloadFilter.EN_COURS -> Icons.Filled.Download
                                        DownloadFilter.PAUSE -> Icons.Filled.Pause
                                        DownloadFilter.PLANIFIE -> Icons.Filled.Schedule
                                        DownloadFilter.ECHEC -> Icons.Filled.Error
                                        DownloadFilter.TERMINE -> Icons.Filled.Check
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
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
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.failedCount > 0) {
                        OutlinedButton(
                            onClick = viewModel::retryFailed,
                            modifier = Modifier.testTag("downloads_retry_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(t("Réessayer (${state.failedCount})"), maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { schedulerOpen = true },
                        modifier = Modifier.size(48.dp).testTag("downloads_scheduler_button"),
                    ) {
                        Icon(
                            Icons.Filled.Schedule,
                            t("Planificateur WorkManager"),
                            tint = if (scheduleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onOpenLocalAnalytics,
                        modifier = Modifier.size(48.dp).testTag("downloads_analytics_button"),
                    ) { Icon(Icons.Filled.PieChart, t("Analytics locales")) }
                    IconButton(
                        onClick = { zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                        modifier = Modifier.size(48.dp).testTag("downloads_extract_zip_button"),
                    ) { Icon(Icons.Filled.FolderZip, t("Extraire une archive ZIP")) }
                    IconButton(
                        onClick = { moreOpen = true },
                        modifier = Modifier.size(48.dp).testTag("downloads_more_button"),
                    ) { Icon(Icons.Filled.Tune, t("Tri et filtres")) }
                    IconButton(
                        onClick = onOpenTorrents,
                        modifier = Modifier.size(48.dp).testTag("downloads_torrents_button"),
                    ) { Icon(Icons.Filled.CloudDownload, t("Torrents")) }
                }
                if (state.filter == DownloadFilter.TOUS && qualities.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(selected = qualityFilter == null, onClick = { qualityFilter = null }, label = { Text(t("Toutes"), maxLines = 1, softWrap = false) })
                        qualities.forEach { quality ->
                            FilterChip(selected = qualityFilter == quality, onClick = { qualityFilter = quality }, modifier = Modifier.widthIn(max = 72.dp), label = { Text(quality, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) })
                        }
                    }
                }
                if (state.filter == DownloadFilter.TOUS && servers.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(selected = serverFilter == null, onClick = { serverFilter = null }, label = { Text(t("Tous"), maxLines = 1, softWrap = false) })
                        servers.forEach { server ->
                            FilterChip(selected = serverFilter == server, onClick = { serverFilter = server }, modifier = Modifier.widthIn(max = 88.dp), label = { Text(server, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) })
                        }
                        FilterChip(
                            selected = state.sort == DownloadSort.SERVEUR,
                            onClick = { viewModel.setSort(if (state.sort == DownloadSort.SERVEUR) DownloadSort.DATE else DownloadSort.SERVEUR) },
                            label = { Text(t("Classer"), maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        }

        if (moreOpen) {
            AlertDialog(
                onDismissRequest = { moreOpen = false },
                confirmButton = { TextButton(onClick = { moreOpen = false }) { Text(t("Fermer")) } },
                title = { Text(t("Téléchargements"), maxLines = 1, softWrap = false) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            DownloadSort.entries.forEach { s ->
                                FilterChip(selected = state.sort == s, onClick = { viewModel.setSort(s) }, label = { Text(t(s.label), maxLines = 1, softWrap = false) })
                            }
                        }
                        Text(if (state.ascending) t("Ordre croissant") else t("Plus récent en haut"), modifier = Modifier.clickable { viewModel.toggleOrder() })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { viewModel.verifyIntegrity() }) { Text(t("Intégrité")) }
                            TextButton(onClick = { viewModel.tidy() }) { Text(t("Nettoyer")) }
                            TextButton(onClick = {
                                moreOpen = false
                                zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            }) { Text(t("Extraire .zip")) }
                            TextButton(onClick = { moreOpen = false; onOpenIptv() }) { Text(t("IPTV")) }
                        }
                        if (languages.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(selected = languageFilter == null, onClick = { languageFilter = null }, label = { Text(t("Toutes")) })
                                languages.forEach { lang -> FilterChip(selected = languageFilter == lang, onClick = { languageFilter = lang }, label = { Text(lang) }) }
                            }
                        }
                        if (servers.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(selected = serverFilter == null, onClick = { serverFilter = null }, label = { Text(t("Tous")) })
                                servers.forEach { server -> FilterChip(selected = serverFilter == server, onClick = { serverFilter = server }, modifier = Modifier.widthIn(max = 88.dp), label = { Text(server, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }) }
                            }
                        }
                    }
                },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "workmanager_active_tracker") {
                WorkManagerActiveDownloadsSection(
                    rows = state.rows,
                    onPauseAll = viewModel::pauseAll,
                    onResumeAll = viewModel::resumeAll,
                )
            }
            if (visibleRows.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(24.dp),
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(
                                t(if (state.totalCount == 0) "Aucun téléchargement" else "Aucun élément dans ce filtre"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                t(
                                    if (state.totalCount == 0)
                                        "Aucun téléchargement. Depuis une fiche : « Télécharger » serveur + qualité."
                                    else "Aucun élément dans ce filtre.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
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
}
