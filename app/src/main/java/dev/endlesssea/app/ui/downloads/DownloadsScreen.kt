package dev.endlesssea.app.ui.downloads

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Download
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.core.model.DownloadStatus

/** Onglet Téléchargements : file live, filtres par statut, tri, réorganisation. */
@Composable
fun DownloadsScreen(
    onOpenTorrents: () -> Unit = {},
    onOpenIptv: () -> Unit = {},
    viewModel: DownloadsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    /** §deplacer-téléchargement : id de la tâche en cours de déplacement SAF. */
    var exportTargetId by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    // §appui-long : confirmation avant suppression
    var deleteCandidate by remember {
        androidx.compose.runtime.mutableStateOf<DownloadRowUi?>(null)
    }
    deleteCandidate?.let { row ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.cancel(row.id)
                    deleteCandidate = null
                }) { Text(dev.endlesssea.app.i18n.t("Supprimer")) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { deleteCandidate = null }) {
                    Text(dev.endlesssea.app.i18n.t("Annuler"))
                }
            },
            title = { Text(dev.endlesssea.app.i18n.t("Supprimer ce téléchargement ?")) },
            text = { Text(dev.endlesssea.app.i18n.t(row.title)) },
        )
    }
    val treeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        uri?.let { u ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    u,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            exportTargetId?.let { viewModel.exportToTree(it, u.toString()) }
            exportTargetId = null
        }
    }
    // §retrouver-téléchargements : confirmations/erreurs (toast simple)
    androidx.compose.runtime.LaunchedEffect(state.notice) {
        state.notice?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            viewModel.clearNotice()
        }
    }

    var collapsedSeries by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(setOf<String>()) }
    var moreOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var languageFilter by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var serverFilter by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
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
    var qualityFilter by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val visibleRows = state.rows.filter { row ->
        (languageFilter == null || languageOf(row) == languageFilter) &&
            (serverFilter == null || serverOf(row) == serverFilter) &&
            (qualityFilter == null || qualityOf(row) == qualityFilter)
    }
    val languages = state.rows.map { languageOf(it) }.distinct().sorted()
    val servers = state.rows.map { serverOf(it) }.distinct().sorted()
    val qualities = state.rows.map { qualityOf(it) }.filter { it.isNotBlank() && it != "?" }.distinct()
        .sortedByDescending { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
    Column(Modifier.fillMaxSize()) {
        // §barre-haut (conversation 4) : verre liquide — nombre de téléchargements.
        dev.endlesssea.app.ui.components.EndlessSeaTopBar(
            title = t("Téléchargements"),
            subtitle = "${state.totalCount} tâche(s) · ${state.rows.count { it.status == "DOWNLOADING" }} active(s)",
            icon = Icons.Filled.Download,
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DownloadFilter.entries.forEach { f ->
                        IconButton(
                            onClick = { viewModel.setFilter(f) },
                            modifier = Modifier.testTag("downloads_filter_${f.name}"),
                        ) {
                            Icon(
                                when (f) {
                                    DownloadFilter.TOUS -> Icons.Filled.Apps
                                    DownloadFilter.EN_COURS -> Icons.Filled.Download
                                    DownloadFilter.PAUSE -> Icons.Filled.Pause
                                    DownloadFilter.ECHEC -> Icons.Filled.Error
                                    DownloadFilter.TERMINE -> Icons.Filled.Check
                                },
                                contentDescription = t(f.label),
                                tint = if (state.filter == f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (state.failedCount > 0) {
                        IconButton(
                            onClick = viewModel::retryFailed,
                            modifier = Modifier.testTag("downloads_retry_button"),
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = t("Réessayer les échecs"),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { moreOpen = true },
                        modifier = Modifier.testTag("downloads_more_button"),
                    ) { Icon(Icons.Filled.Tune, t("Tri et filtres")) }
                    IconButton(
                        onClick = onOpenTorrents,
                        modifier = Modifier.testTag("downloads_torrents_button"),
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
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { moreOpen = false },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { moreOpen = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
                title = { Text(dev.endlesssea.app.i18n.t("Téléchargements"), maxLines = 1, softWrap = false) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            DownloadSort.entries.forEach { s ->
                                FilterChip(selected = state.sort == s, onClick = { viewModel.setSort(s) }, label = { Text(dev.endlesssea.app.i18n.t(s.label), maxLines = 1, softWrap = false) })
                            }
                        }
                        Text(if (state.ascending) "Ordre croissant" else "Plus récent en haut", modifier = Modifier.clickable { viewModel.toggleOrder() })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.TextButton(onClick = { viewModel.verifyIntegrity() }) { Text(dev.endlesssea.app.i18n.t("Intégrité")) }
                            androidx.compose.material3.TextButton(onClick = { viewModel.tidy() }) { Text(dev.endlesssea.app.i18n.t("Nettoyer")) }
                            androidx.compose.material3.TextButton(onClick = { moreOpen = false; onOpenIptv() }) { Text(dev.endlesssea.app.i18n.t("IPTV")) }
                        }
                        if (languages.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(selected = languageFilter == null, onClick = { languageFilter = null }, label = { Text(dev.endlesssea.app.i18n.t("Toutes")) })
                                languages.forEach { lang -> FilterChip(selected = languageFilter == lang, onClick = { languageFilter = lang }, label = { Text(lang) }) }
                            }
                        }
                        if (servers.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                FilterChip(selected = serverFilter == null, onClick = { serverFilter = null }, label = { Text(dev.endlesssea.app.i18n.t("Tous")) })
                                servers.forEach { server -> FilterChip(selected = serverFilter == server, onClick = { serverFilter = server }, modifier = Modifier.widthIn(max = 88.dp), label = { Text(server, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }) }
                            }
                        }
                    }
                },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "workmanager_active_tracker") {
                WorkManagerActiveDownloadsSection(
                    rows = state.rows,
                    onPauseAll = viewModel::pauseAll,
                    onResumeAll = viewModel::resumeAll,
                )
            }
            item {
                Text(
                    dev.endlesssea.app.i18n.t("Magnet ou fichier à toi. Avertissements avant le premier envoi. Aucun catalogue n'est ajouté."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (visibleRows.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(24.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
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
                    modifier = if (dev.endlesssea.app.ui.motion.LocalAppMotion.current.enabled) Modifier.animateItem() else Modifier,
                    onPause = { viewModel.pause(task.id) },
                    onResume = { viewModel.resume(task.id) },
                    onCancel = { viewModel.cancel(task.id) },
                    onMoveUp = { viewModel.reorder(task.id, up = true) },
                    onMoveDown = { viewModel.reorder(task.id, up = false) },
                    onPlay = {
                        viewModel.play(task.id) {
                            dev.endlesssea.app.ui.player.PlayConfirm.request(task.title) {
                                context.startActivity(
                                    android.content.Intent(
                                        context,
                                        dev.endlesssea.app.ui.player.PlayerActivity::class.java,
                                    ),
                                )
                            }
                        }
                    },
                    onMove = { exportTargetId = task.id; treeLauncher.launch(null) },
                    // §appui-long : supprimer un téléchargement
                    onLongPress = { deleteCandidate = task },
                )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DownloadCard(
    row: DownloadRowUi,
    modifier: Modifier = Modifier,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlay: () -> Unit = {},
    onMove: () -> Unit = {},
    onLongPress: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val motion = dev.endlesssea.app.ui.motion.LocalAppMotion.current
    val visualProgress = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (row.fraction.isFinite()) row.fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = androidx.compose.animation.core.tween(motion.duration(220)), label = "downloadProgress",
    )
    // Conteneur « verre » (liquid glass sur toutes les surfaces, avec LocalContentColor garanti)
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongPress,
            ),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!row.thumbUrl.isNullOrBlank()) {
                    dev.endlesssea.app.SafeAsyncImage(
                        url = row.thumbUrl,
                        contentDescription = row.title,
                        modifier = Modifier.size(72.dp, 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    Spacer(Modifier.width(10.dp))
                } else if (row.targetUri.isNotBlank()) {
                    dev.endlesssea.app.ui.local.LocalVideoThumbnail(
                        uri = row.targetUri,
                        bytes = row.totalBytes,
                        modifier = Modifier.size(72.dp, 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(dev.endlesssea.app.i18n.t(row.title), style = MaterialTheme.typography.bodyLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(
                        row.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Réorganisation de la file (priorité moteur)
                if (row.status == DownloadStatus.QUEUED.name) {
                    IconButton(onClick = onMoveUp) {
                        Icon(
                            Icons.Filled.ArrowUpward, "Monter dans la file",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onMoveDown) {
                        Icon(
                            Icons.Filled.ArrowDownward, "Descendre dans la file",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when (row.status) {
                    DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name ->
                        IconButton(onClick = onPause) { Icon(Icons.Filled.Pause, "Pause") }
                    DownloadStatus.PAUSED.name ->
                        IconButton(onClick = onResume) { Icon(Icons.Filled.PlayArrow, "Reprendre") }
                    DownloadStatus.FAILED.name ->
                        IconButton(onClick = onResume) {
                            Icon(Icons.Filled.Refresh, "Réessayer", tint = MaterialTheme.colorScheme.error)
                        }
                    DownloadStatus.COMPLETED.name -> {
                        IconButton(onClick = onPlay) {
                            Icon(
                                Icons.Filled.PlayArrow, "Lire le fichier",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = onMove) {
                            Icon(
                                Icons.Filled.Folder, "Déplacer dans un dossier (carte SD…)",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {}
                }
                if (dev.endlesssea.app.downloads.ExternalDownload.canHandle(row.sourceUrl)) {
                    IconButton(onClick = {
                        val ok = dev.endlesssea.app.downloads.ExternalDownload.system(context, row.sourceUrl, row.title)
                        android.widget.Toast.makeText(context, if (ok) "Téléchargement système lancé" else "Lien non téléchargeable hors de l'application", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.Download, "Télécharger hors de l'application") }
                }
                IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, "Annuler") }
            }
            if (row.status == DownloadStatus.DOWNLOADING.name || row.status == DownloadStatus.QUEUED.name ||
                row.status == DownloadStatus.PAUSED.name ||
                (row.status == DownloadStatus.FAILED.name && row.fraction > 0f)
            ) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { visualProgress.value },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    row.progressLabel.ifBlank { statusLabel(row.status) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (row.error != null) {
                Text(row.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun statusLabel(status: String) = when (status) {
    DownloadStatus.QUEUED.name -> "En file"
    DownloadStatus.PROBING.name -> "Analyse du lien…"
    DownloadStatus.DOWNLOADING.name -> "Téléchargement…"
    DownloadStatus.PAUSED.name -> "En pause"
    DownloadStatus.FAILED.name -> "Échec"
    DownloadStatus.COMPLETED.name -> "Terminé"
    else -> status
}

data class DownloadRowUi(
    val id: String,
    val title: String,
    val detail: String,
    val status: String,
    val fraction: Float,
    val progressLabel: String,
    val error: String?,
    val createdAt: Long = 0,
    val totalBytes: Long = 0,
    /** Cible actuelle (file:// ou SAF content://) — lecture & « Déplacer ». */
    val targetUri: String = "",
    val seriesKey: String = "",
    val seriesTitle: String = "Téléchargements",
    val thumbUrl: String? = null,
    val sourceUrl: String = "",
    val server: String = "",
    val quality: String = "",
)
