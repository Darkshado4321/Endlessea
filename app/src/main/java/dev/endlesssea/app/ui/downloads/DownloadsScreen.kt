package dev.endlesssea.app.ui.downloads

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsConfirmDialog
import dev.endlesssea.app.ui.components.EsFeedbackHost
import dev.endlesssea.app.ui.components.EsFeedbackKind
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.LocalEsFeedback
import dev.endlesssea.app.ui.components.rememberEsFeedbackController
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
    offlineResumeViewModel: OfflineResumeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    val allowMobileData by viewModel.allowMobileData.collectAsStateWithLifecycle()
    val requireCharging by viewModel.requireCharging.collectAsStateWithLifecycle()
    val scheduleEnabled by viewModel.scheduleEnabled.collectAsStateWithLifecycle()
    val autoSeries by viewModel.autoDownloadSeries.collectAsStateWithLifecycle()
    val strictOffline by viewModel.strictOffline.collectAsStateWithLifecycle()
    val autoCleanDays by viewModel.downloadAutoCleanDays.collectAsStateWithLifecycle()
    val activeStorageRoot by viewModel.storageRoot.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // §tranche14-H : retour post-clic unifié de l'écran (succès jamais jetés).
    val feedback = rememberEsFeedbackController()
    var externalRequest by remember { mutableStateOf<ExternalDownloadRequest?>(null) }
    var externalRequestRowId by remember { mutableStateOf<String?>(null) }
    var externalRefreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStorageSummary(force = true)
                // Suivi système : état « envoyé » relu au retour sur l'écran.
                externalRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // §tranche14-H : fin d'un téléchargement du gestionnaire Android.
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                externalRefreshTick++
                feedback.success(
                    t("Téléchargement Android terminé · Downloads/EndlessSea"),
                )
            }
        }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
        }.isSuccess
        onDispose {
            if (registered) runCatching { context.unregisterReceiver(receiver) }
        }
    }

    var exportTargetId by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<DownloadRowUi?>(null) }
    var permissionsSheetOpen by remember { mutableStateOf(false) }

    deleteCandidate?.let { row ->
        EsConfirmDialog(
            title = t(DownloadsUi15Logic.cancelLabel(row.status) + " ?"),
            message = row.title + "\n" +
                t("Le fichier et sa progression seront supprimés."),
            confirmLabel = t(DownloadsUi15Logic.cancelLabel(row.status)),
            destructive = true,
            onConfirm = {
                viewModel.cancel(row.id)
                deleteCandidate = null
                feedback.success(t("Élément supprimé ou annulé"))
            },
            onDismiss = { deleteCandidate = null },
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
        state.notice?.let { notice ->
            val lower = notice.lowercase()
            feedback.show(
                notice,
                if ("échec" in lower || "erreur" in lower || "impossible" in lower) {
                    EsFeedbackKind.Error
                } else {
                    EsFeedbackKind.Success
                },
            )
            viewModel.clearNotice()
        }
    }

    var collapsedSeries by remember { mutableStateOf(setOf<String>()) }
    var moreOpen by remember { mutableStateOf(false) }
    var schedulerOpen by remember { mutableStateOf(false) }
    var languageFilter by remember { mutableStateOf<String?>(null) }
    var serverFilter by remember { mutableStateOf<String?>(null) }
    var qualityFilter by remember { mutableStateOf<String?>(null) }
    // §tranche15-B : recherche locale, prêts hors-ligne, sélection multiple.
    var query by remember { mutableStateOf("") }
    var readyOnly by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detailsRow by remember { mutableStateOf<DownloadRowUi?>(null) }
    var bulkDeleteConfirm by remember { mutableStateOf(false) }
    var tidyConfirm by remember { mutableStateOf(false) }
    // Les réglages d'automatisation, de quota et le suivi WorkManager sont
    // utiles mais secondaires. Ils ne doivent plus repousser la vraie liste
    // des téléchargements sous plusieurs grandes cartes à chaque ouverture.
    var toolsExpanded by remember { mutableStateOf(false) }
    val selecting = selectedIds.isNotEmpty()

    fun languageOf(row: DownloadRowUi): String = row.language.ifBlank {
        DownloadsViewModel.detectLanguageBadge(row.title, row.server)
    }

    fun serverOf(row: DownloadRowUi) = row.server.ifBlank { row.detail.substringBefore(" ·").ifBlank { "Source" } }
    fun qualityOf(row: DownloadRowUi) = row.quality.ifBlank { "?" }

    val visibleRows = state.rows.filter { row ->
        (languageFilter == null || languageOf(row) == languageFilter) &&
            (serverFilter == null || serverOf(row) == serverFilter) &&
            (qualityFilter == null || qualityOf(row) == qualityFilter) &&
            DownloadsUi15Logic.matchesQuery(row, query) &&
            (!readyOnly || DownloadsUi15Logic.offlineReady(row))
    }
    val selectionSummary = DownloadsUi15Logic.selectionSummary(state.allRows, selectedIds)
    val languages = state.rows.map { languageOf(it) }.distinct().sorted()
    val servers = state.rows.map { serverOf(it) }.distinct().sorted()
    // §es-063 : disposition téléchargements du document UI (défaut cards
    // = rendu actuel exact).
    val downloadsVariant = DownloadsLayout.resolve(
        dev.endlesssea.app.ui.config.LocalUiConfig.current.choices["downloads"],
    )
    val qualities = state.rows.map { qualityOf(it) }.filter { it.isNotBlank() && it != "?" }.distinct()
        .sortedByDescending { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
    var visibleLanguages by remember(languages.size) { mutableStateOf(minOf(8, languages.size)) }
    var visibleServers by remember(servers.size) { mutableStateOf(minOf(8, servers.size)) }
    var visibleQualities by remember(qualities.size) { mutableStateOf(minOf(8, qualities.size)) }
    val orderedLanguages = languages.sortedByDescending { it == languageFilter }
    val orderedServers = servers.sortedByDescending { it == serverFilter }
    val orderedQualities = qualities.sortedByDescending { it == qualityFilter }

    val strictWifiActive = wifiOnly && !allowMobileData

    // §tranche14-H : feuille de choix extérieur depuis une carte (toutes
    // variantes). Ouverte immédiatement ; les en-têtes sont relus par le
    // ViewModel puis injectés, jamais affichés.
    fun openExternal(row: DownloadRowUi) {
        externalRequestRowId = row.id
        externalRequest = ExternalDownloadRequest(
            title = row.title,
            description = listOf(row.seriesTitle, row.server, row.quality)
                .filter { it.isNotBlank() }.joinToString(" · "),
            url = row.sourceUrl,
            streamType = row.streamType,
            headers = emptyMap(),
            fileName = row.title,
            mediaId = row.mediaId,
            episodeId = row.episodeId,
            quality = row.quality,
            language = row.language,
            internalStatus = row.status,
            hasCustomFolder = !activeStorageRoot.isNullOrBlank(),
            wifiOnly = strictWifiActive,
            requireCharging = requireCharging,
            onInternal = null,
            onPauseInternal = { viewModel.pause(row.id) },
        )
        viewModel.loadExternalHeaders(row.id) { headers ->
            if (externalRequestRowId == row.id) {
                externalRequest = externalRequest?.copy(headers = headers)
            }
        }
    }

    // §tranche15-B : une seule construction de carte pour toutes les
    // variantes (avant : trois copies qui divergeaient).
    val renderCard: @Composable (DownloadRowUi) -> Unit = { task ->
        DownloadCard(
            row = task,
            onPause = { viewModel.pause(task.id) },
            onResume = { viewModel.resume(task.id) },
            onCancel = { deleteCandidate = task },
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
            onScheduleOffPeak = { viewModel.scheduleTaskOffPeak(task.id) },
            onLongPress = { selectedIds = DownloadsUi15Logic.toggle(selectedIds, task.id) },
            onExternal = { openExternal(task) },
            externalRefreshTick = externalRefreshTick,
            selected = task.id in selectedIds,
            selecting = selecting,
            onDetails = { detailsRow = task },
        )
    }

    Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalEsFeedback provides feedback) {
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
                            EsButton(
                                label = t("Réinitialiser"),
                                onClick = { languageFilter = null; serverFilter = null; qualityFilter = null },
                                role = EsButtonRole.Ghost,
                            )
                        }
                    }

                    Text(t("Trier par"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        DownloadSort.entries.forEach { s ->
                            EsChipAction(
                                label = t(s.label),
                                selected = state.sort == s,
                                onClick = { viewModel.setSort(s) },
                            )
                        }
                        EsButton(
                            label = if (state.ascending) t("Croissant") else t("Récent d'abord"),
                            icon = Icons.Filled.SwapVert,
                            onClick = viewModel::toggleOrder,
                            role = EsButtonRole.Secondary,
                        )
                    }

                    if (languages.isNotEmpty()) {
                        Text(t("Langue"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            EsChipAction(label = t("Toutes"), selected = languageFilter == null, onClick = { languageFilter = null })
                            orderedLanguages.take(visibleLanguages).forEach { lang ->
                                EsChipAction(
                                    label = lang,
                                    selected = languageFilter == lang,
                                    onClick = { languageFilter = if (languageFilter == lang) null else lang },
                                )
                            }
                            if (visibleLanguages < orderedLanguages.size) {
                                EsButton(
                                    label = t("Afficher la suite") +
                                        " (${orderedLanguages.size - visibleLanguages})",
                                    onClick = {
                                        visibleLanguages = (visibleLanguages + 8)
                                            .coerceAtMost(orderedLanguages.size)
                                    },
                                    role = EsButtonRole.Ghost,
                                )
                            }
                        }
                    }

                    if (servers.isNotEmpty()) {
                        Text(t("Serveur"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            EsChipAction(label = t("Tous"), selected = serverFilter == null, onClick = { serverFilter = null })
                            orderedServers.take(visibleServers).forEach { server ->
                                EsChipAction(
                                    label = server,
                                    selected = serverFilter == server,
                                    onClick = { serverFilter = if (serverFilter == server) null else server },
                                    modifier = Modifier.widthIn(max = 160.dp),
                                )
                            }
                            if (visibleServers < orderedServers.size) {
                                EsButton(
                                    label = t("Afficher la suite") +
                                        " (${orderedServers.size - visibleServers})",
                                    onClick = {
                                        visibleServers = (visibleServers + 8)
                                            .coerceAtMost(orderedServers.size)
                                    },
                                    role = EsButtonRole.Ghost,
                                )
                            }
                        }
                    }

                    if (qualities.isNotEmpty()) {
                        Text(t("Qualité"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            EsChipAction(label = t("Toutes"), selected = qualityFilter == null, onClick = { qualityFilter = null })
                            orderedQualities.take(visibleQualities).forEach { q ->
                                EsChipAction(
                                    label = q,
                                    selected = qualityFilter == q,
                                    onClick = { qualityFilter = if (qualityFilter == q) null else q },
                                )
                            }
                            if (visibleQualities < orderedQualities.size) {
                                EsButton(
                                    label = t("Afficher la suite") +
                                        " (${orderedQualities.size - visibleQualities})",
                                    onClick = {
                                        visibleQualities = (visibleQualities + 8)
                                            .coerceAtMost(orderedQualities.size)
                                    },
                                    role = EsButtonRole.Ghost,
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
                        EsButton(
                            label = t("Vérifier SHA-256"),
                            icon = Icons.Filled.VerifiedUser,
                            onClick = { viewModel.verifyIntegrity(); moreOpen = false },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("downloads_verify_sha_btn"),
                        )
                        EsButton(
                            label = t("Extraire .zip"),
                            icon = Icons.Filled.FolderZip,
                            onClick = {
                                moreOpen = false
                                zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("downloads_extract_zip_btn"),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 18.dp).horizontalScroll(rememberScrollState()),
                    ) {
                        EsButton(
                            label = t("Torrents"),
                            onClick = { moreOpen = false; onOpenTorrents() },
                            role = EsButtonRole.Secondary,
                        )
                        EsButton(
                            label = t("IPTV"),
                            onClick = { moreOpen = false; onOpenIptv() },
                            role = EsButtonRole.Secondary,
                        )
                        EsButton(
                            label = t("Statistiques"),
                            icon = Icons.Filled.PieChart,
                            onClick = { moreOpen = false; onOpenLocalAnalytics() },
                            role = EsButtonRole.Secondary,
                        )
                    }
                    // §tranche15-B : notifications et envois extérieurs visibles.
                    HorizontalDivider()
                    val notifState = DownloadsUi15Logic.notificationState(
                        android.os.Build.VERSION.SDK_INT,
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.POST_NOTIFICATIONS,
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
                        androidx.core.app.NotificationManagerCompat.from(context)
                            .areNotificationsEnabled(),
                    )
                    Text(
                        t(DownloadsUi15Logic.notificationLabel(notifState)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (notifState == DownloadsUi15Logic.NotificationState.BLOCKED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("downloads_notification_state"),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 18.dp).horizontalScroll(rememberScrollState()),
                    ) {
                        EsButton(
                            label = t("Réglages des notifications"),
                            icon = Icons.Filled.Notifications,
                            onClick = {
                                moreOpen = false
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(
                                                android.provider.Settings.EXTRA_APP_PACKAGE,
                                                context.packageName,
                                            ),
                                    )
                                }.onFailure {
                                    feedback.show(
                                        t("Réglages des notifications introuvables sur cet appareil."),
                                        EsFeedbackKind.Error,
                                    )
                                }
                            },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("downloads_notification_settings_btn"),
                        )
                        EsButton(
                            label = t("Téléchargements Android"),
                            icon = Icons.Filled.Download,
                            onClick = {
                                moreOpen = false
                                runCatching {
                                    context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                }.onFailure {
                                    feedback.show(
                                        t("Aucun gestionnaire de téléchargements Android visible."),
                                        EsFeedbackKind.Error,
                                    )
                                }
                            },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("downloads_system_downloads_btn"),
                        )
                    }
                    val externalSends = dev.endlesssea.app.downloads.ExternalDownloadStore
                        .recentSends(context)
                    Text(
                        if (externalSends.isEmpty()) {
                            t("Aucun envoi hors de l'app pour l'instant.")
                        } else {
                            t("Envois hors de l'app") + " : ${externalSends.size} · " +
                                t("dernier le") + " " +
                                java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE)
                                    .format(java.util.Date(externalSends.first().atMs))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 18.dp).testTag("downloads_external_sends"),
                    )
                }
            }
        }

        // §defilement : derniere enfant d'une Column deja occupee par l'en-tete,
        // la rangee d'onglets et la barre d'actions. Avec fillMaxSize elle
        // reclamait toute la hauteur en plus de ses freres, donc le bas de la
        // liste tombait hors de l'ecran. weight(1f) lui donne la place restante.
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().esFocusRestorer(),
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
                            EsIconButton(
                                icon = Icons.Filled.Schedule,
                                contentDescription = t("Planification"),
                                onClick = { schedulerOpen = true },
                                selected = scheduleEnabled,
                                modifier = Modifier.testTag("downloads_scheduler_button"),
                            )
                            EsIconButton(
                                icon = Icons.Filled.Tune,
                                contentDescription = t("Options et filtres"),
                                onClick = { moreOpen = true },
                                modifier = Modifier.testTag("downloads_more_button"),
                            )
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
                                            EsButton(
                                                label = t("Tout mettre en pause"),
                                                icon = Icons.Filled.Pause,
                                                onClick = viewModel::pauseAll,
                                                role = EsButtonRole.Secondary,
                                                modifier = Modifier.testTag("downloads_pause_all_btn"),
                                            )
                                        }
                                        if (state.pausedCount > 0) {
                                            EsButton(
                                                label = t("Tout reprendre (${state.pausedCount})"),
                                                icon = Icons.Filled.PlayArrow,
                                                onClick = viewModel::resumeAll,
                                                role = EsButtonRole.Secondary,
                                                modifier = Modifier.testTag("downloads_resume_all_btn"),
                                            )
                                        }
                                        if (state.failedCount > 0) {
                                            EsButton(
                                                label = t("Relancer les échecs (${state.failedCount})"),
                                                icon = Icons.Filled.Refresh,
                                                onClick = viewModel::retryFailed,
                                                role = EsButtonRole.Danger,
                                                modifier = Modifier.testTag("downloads_retry_button"),
                                            )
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
                                EsChipAction(
                                    label = if (count > 0 || f == DownloadFilter.TOUS) {
                                        "${t(f.label)} ($count)"
                                    } else {
                                        t(f.label)
                                    },
                                    selected = selected,
                                    onClick = { viewModel.setFilter(f) },
                                    modifier = Modifier.testTag("downloads_filter_${f.name}"),
                                )
                            }
                        }
                        // §tranche15-B : recherche locale + prêts hors-ligne.
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(t("Filtrer ces téléchargements")) },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("downloads_local_search"),
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EsChipAction(
                                label = t("Prêts hors ligne") +
                                    " (${DownloadsUi15Logic.readyCount(state.allRows)})",
                                icon = Icons.Filled.CheckCircle,
                                selected = readyOnly,
                                onClick = { readyOnly = !readyOnly },
                                modifier = Modifier.testTag("downloads_ready_only"),
                            )
                            EsChipAction(
                                label = if (selecting) {
                                    t("Sélection") + " (${selectionSummary.count})"
                                } else {
                                    t("Sélectionner")
                                },
                                selected = selecting,
                                onClick = {
                                    selectedIds = if (selecting) {
                                        emptySet()
                                    } else {
                                        visibleRows.firstOrNull()?.let { setOf(it.id) }
                                            ?: emptySet()
                                    }
                                },
                                modifier = Modifier.testTag("downloads_select_toggle"),
                            )
                        }
                        if (strictOffline || state.networkStateLabel == "Hors ligne") {
                            Text(
                                t("Hors ligne") + " · " +
                                    "${DownloadsUi15Logic.readyCount(state.allRows)} " +
                                    t("fichier(s) prêt(s) à lire sans réseau"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("downloads_offline_banner"),
                            )
                        }
                    }
                }
            }
            if (selecting) {
                item(key = "downloads_selection_bar") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("downloads_selection_bar"),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "${selectionSummary.count} " + t("sélectionné(s)") + " · " +
                                    DownloadsViewModel.formatBytes(selectionSummary.totalBytes) +
                                    if (selectionSummary.releasableBytes > 0L) {
                                        " · " + DownloadsViewModel.formatBytes(
                                            selectionSummary.releasableBytes,
                                        ) + " " + t("libérable(s)")
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EsButton(
                                    label = t("Tout sélectionner"),
                                    onClick = { selectedIds = visibleRows.map { it.id }.toSet() },
                                    role = EsButtonRole.Secondary,
                                    modifier = Modifier.testTag("downloads_select_all"),
                                )
                                EsButton(
                                    label = t("Pause") + " (${selectionSummary.pausable})",
                                    icon = Icons.Filled.Pause,
                                    onClick = {
                                        viewModel.pauseGroup(
                                            state.allRows.filter { it.id in selectedIds },
                                        )
                                    },
                                    enabled = selectionSummary.canPause,
                                    disabledReason = if (selectionSummary.canPause) null
                                    else t("Rien à mettre en pause dans la sélection"),
                                    role = EsButtonRole.Secondary,
                                    modifier = Modifier.testTag("downloads_selection_pause"),
                                )
                                EsButton(
                                    label = t("Reprendre") + " (${selectionSummary.resumable})",
                                    icon = Icons.Filled.PlayArrow,
                                    onClick = {
                                        viewModel.resumeGroup(
                                            state.allRows.filter { it.id in selectedIds },
                                        )
                                    },
                                    enabled = selectionSummary.canResume,
                                    disabledReason = if (selectionSummary.canResume) null
                                    else t("Rien à reprendre dans la sélection"),
                                    role = EsButtonRole.Secondary,
                                    modifier = Modifier.testTag("downloads_selection_resume"),
                                )
                                EsButton(
                                    label = t("Vérifier que ça tient"),
                                    onClick = {
                                        val plan = dev.endlesssea.app.inedit.DownloadBudgetPlanner.plan(
                                            candidates = state.allRows
                                                .filter { it.id in selectedIds }
                                                .map { row ->
                                                    dev.endlesssea.app.inedit.BudgetDownloadCandidate(
                                                        id = row.id,
                                                        title = row.title,
                                                        sizeBytes = row.totalBytes,
                                                        alreadyDownloaded =
                                                            row.status == "COMPLETED",
                                                    )
                                                },
                                            freeBytes = state.storageSummary.freeBytes,
                                            reserveBytes = 512L * 1024 * 1024,
                                        )
                                        feedback.show(
                                            t("Tient dans l'espace libre") + " : " +
                                                "${plan.selected.size} · " +
                                                DownloadsViewModel.formatBytes(plan.plannedBytes) +
                                                " · " + t("reporté(s)") + " : ${plan.deferred.size}",
                                            if (plan.deferred.isEmpty()) {
                                                EsFeedbackKind.Success
                                            } else {
                                                EsFeedbackKind.Error
                                            },
                                        )
                                    },
                                    role = EsButtonRole.Secondary,
                                    modifier = Modifier.testTag("downloads_selection_budget"),
                                )
                                EsButton(
                                    label = t("Supprimer la sélection"),
                                    icon = Icons.Filled.Delete,
                                    onClick = { bulkDeleteConfirm = true },
                                    role = EsButtonRole.Danger,
                                    modifier = Modifier.testTag("downloads_selection_delete"),
                                )
                                EsButton(
                                    label = t("Fermer la sélection"),
                                    onClick = { selectedIds = emptySet() },
                                    role = EsButtonRole.Ghost,
                                    modifier = Modifier.testTag("downloads_selection_close"),
                                )
                            }
                        }
                    }
                }
            }
            item(key = "downloads_storage_progress") {
                DownloadsStorageProgressCard(
                    summary = state.storageSummary,
                    destinationLabel = DownloadsUi15Logic.destinationLabel(activeStorageRoot),
                    onPickFolder = { sdFolderLauncher.launch(null) },
                    onOpenPermissions = { permissionsSheetOpen = true },
                    onCleanOld = { tidyConfirm = true },
                )
            }
            item(key = "downloads_tools_summary") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag("downloads_tools_summary"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                t("Automatisation et espace"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                t("Téléchargement automatique, quotas, nettoyage et diagnostic."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { toolsExpanded = !toolsExpanded }) {
                            Text(t(if (toolsExpanded) "Masquer" else "Gérer"))
                        }
                    }
                }
            }
            if (toolsExpanded) item(key = "downloads_auto_card") {
                ActiveDownloadsAutoCard(
                    viewModel = viewModel,
                    state = state,
                    strictOffline = strictOffline,
                )
            }
            if (toolsExpanded) item(key = "downloads_max13d_card") {
                ActiveDownloadsMax13dCard(
                    viewModel = viewModel,
                    state = state,
                    strictOffline = strictOffline,
                    wifiOnly = wifiOnly,
                )
            }
            if (toolsExpanded) item(key = "workmanager_active_tracker") {
                WorkManagerActiveDownloadsSection(rows = state.rows)
            }
            // §file-glisser : ordre réel de la file d'attente, glisser-déposer
            // (appui long sur la poignée) branché sur moveInQueue ; les
            // flèches des cartes restent le repli accessible.
            if (state.queueRows.size >= 2) {
                item(key = "downloads_queue_drag") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                        modifier = Modifier.fillMaxWidth().testTag("downloads_queue_drag"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                t("File d'attente — glisser pour réordonner"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            dev.endlesssea.app.ui.components.ReorderableColumn(
                                items = state.queueRows,
                                key = { it.id },
                                onMove = { from, to ->
                                    state.queueRows.getOrNull(from)?.let { row ->
                                        viewModel.moveInQueue(row.id, to)
                                    }
                                },
                            ) { row, index, dragging, handle ->
                                Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${index + 1}.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Text(
                                        row.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (dragging) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        Icons.Filled.Menu,
                                        contentDescription = t("Glisser pour réordonner"),
                                        modifier = handle,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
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
                        // Vide à cause d'un filtre : l'action qui débloque,
                        // au lieu d'un message sans issue.
                        actionLabel = if (state.totalCount == 0) {
                            null
                        } else {
                            t("Réinitialiser les filtres")
                        },
                        onAction = if (state.totalCount == 0) {
                            null
                        } else {
                            {
                                languageFilter = null
                                serverFilter = null
                                qualityFilter = null
                                query = ""
                                readyOnly = false
                                viewModel.setFilter(DownloadFilter.TOUS)
                            }
                        },
                    )
                }
            }
            if (downloadsVariant == "poster_grid") {
                items(visibleRows.chunked(3), key = { chunk -> chunk.first().id }) { chunk ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        chunk.forEach { task ->
                            DownloadPosterCell(
                                row = task,
                                selected = task.id in selectedIds,
                                selecting = selecting,
                                modifier = Modifier.weight(1f),
                                onTap = {
                                    when (DownloadsUi15Logic.cardTap(task.status, selecting)) {
                                        DownloadsUi15Logic.CardTap.PLAY -> viewModel.play(task.id) {
                                            PlayConfirm.request(task.title) {
                                                context.startActivity(
                                                    Intent(context, PlayerActivity::class.java),
                                                )
                                            }
                                        }
                                        DownloadsUi15Logic.CardTap.DETAILS -> detailsRow = task
                                        DownloadsUi15Logic.CardTap.TOGGLE_SELECTION ->
                                            selectedIds = DownloadsUi15Logic.toggle(selectedIds, task.id)
                                    }
                                },
                                onLongPress = {
                                    selectedIds = DownloadsUi15Logic.toggle(selectedIds, task.id)
                                },
                            )
                        }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else if (downloadsVariant == "queue_offline") {
                val queue = DownloadsUi15Logic.queueRows(visibleRows)
                val offline = DownloadsUi15Logic.offlineRows(visibleRows)
                item(key = "downloads_section_queue") {
                    Text(
                        t("File") + " (${queue.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("downloads_section_queue"),
                    )
                }
                if (queue.isEmpty()) {
                    item(key = "downloads_section_queue_empty") {
                        Text(
                            t("Rien en file. Tout est prêt hors ligne."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(queue, key = { it.id }) { task -> renderCard(task) }
                item(key = "downloads_section_offline") {
                    Text(
                        t("Prêts hors ligne") + " (${offline.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("downloads_section_offline"),
                    )
                }
                if (offline.isEmpty()) {
                    item(key = "downloads_section_offline_empty") {
                        Text(
                            t("Aucun fichier terminé pour l'instant."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(offline, key = { it.id }) { task -> renderCard(task) }
            } else if (downloadsVariant == "dense_list") {
                items(visibleRows, key = { it.id }) { task ->
                    DownloadDenseRow(
                        row = task,
                        modifier = if (LocalAppMotion.current.enabled) Modifier.animateItem() else Modifier,
                        onPause = { viewModel.pause(task.id) },
                        onResume = { viewModel.resume(task.id) },
                        onPlay = {
                            viewModel.play(task.id) {
                                PlayConfirm.request(task.title) {
                                    context.startActivity(Intent(context, PlayerActivity::class.java))
                                }
                            }
                        },
                        onRetry = { viewModel.resume(task.id) },
                        onLongPress = { selectedIds = DownloadsUi15Logic.toggle(selectedIds, task.id) },
                        onExternal = { openExternal(task) },
                        selected = task.id in selectedIds,
                        selecting = selecting,
                        onDetails = { detailsRow = task },
                        externalRefreshTick = externalRefreshTick,
                    )
                }
            } else if (downloadsVariant == "grouped_title" || downloadsVariant == "grouped_season" || downloadsVariant == "grouped_profile") {
                DownloadsGrouping.group(visibleRows, downloadsVariant).forEach { group ->
                    item(key = "group:${group.key}") {
                        val groupMediaId = group.rows.firstNotNullOfOrNull { it.mediaId }
                        DownloadGroupHeader(
                            group = group,
                            collapsed = group.key in collapsedSeries,
                            onToggle = {
                                collapsedSeries = if (group.key in collapsedSeries) {
                                    collapsedSeries - group.key
                                } else {
                                    collapsedSeries + group.key
                                }
                            },
                            onPauseGroup = { viewModel.pauseGroup(group.rows) },
                            onResumeGroup = { viewModel.resumeGroup(group.rows) },
                            onResumeOffline = groupMediaId?.let { mediaId ->
                                {
                                    offlineResumeViewModel.play(mediaId) {
                                        feedback.show(
                                            t("Aucun épisode téléchargé lisible pour ce titre."),
                                            EsFeedbackKind.Error,
                                        )
                                    }
                                }
                            },
                            autoOptIn = groupMediaId?.let { it in autoSeries },
                            onAutoOptIn = groupMediaId?.let { mediaId ->
                                { enabled: Boolean -> viewModel.setAutoDownloadSeries(mediaId, enabled) }
                            },
                        )
                    }
                    if (group.key !in collapsedSeries) items(group.rows, key = { it.id }) { task ->
                    renderCard(task)
                    }
                }
            } else {
                val byServer = state.sort == DownloadSort.SERVEUR
                visibleRows.groupBy { if (byServer) "server:" + serverOf(it) else it.seriesKey }.forEach { (seriesKey, episodes) ->
                    item(key = "series:$seriesKey") {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics {
                                    stateDescription = t(
                                        if (seriesKey in collapsedSeries) {
                                            "Replié"
                                        } else {
                                            "Déployé"
                                        },
                                    )
                                }
                                .clickable {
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
                        renderCard(task)
                    }
                }
            }
        }
    }

    if (bulkDeleteConfirm) {
        EsConfirmDialog(
            title = t("Supprimer la sélection ?"),
            message = "${selectionSummary.count} " + t("élément(s)") + " · " +
                DownloadsViewModel.formatBytes(selectionSummary.releasableBytes) + " " +
                t("libérable(s). Les téléchargements en cours seront annulés."),
            confirmLabel = t("Supprimer la sélection"),
            destructive = true,
            onConfirm = {
                viewModel.deleteSelected(selectedIds)
                selectedIds = emptySet()
                bulkDeleteConfirm = false
            },
            onDismiss = { bulkDeleteConfirm = false },
        )
    }
    if (tidyConfirm) {
        EsConfirmDialog(
            title = t("Nettoyer anciens + temporaires ?"),
            message = if (autoCleanDays > 0) {
                t("Les fichiers terminés depuis plus de") + " $autoCleanDays " +
                    t("jours seront supprimés, ainsi que les temporaires orphelins. " +
                        "Les pauses et échecs reprenables sont conservés.")
            } else {
                t("Aucun délai de nettoyage automatique n'est réglé : seuls les " +
                    "temporaires orphelins partiront. Les pauses et échecs " +
                    "reprenables sont conservés.")
            },
            confirmLabel = t("Nettoyer maintenant"),
            destructive = autoCleanDays > 0,
            onConfirm = { viewModel.tidy(); tidyConfirm = false },
            onDismiss = { tidyConfirm = false },
        )
    }
    detailsRow?.let { row ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { detailsRow = null },
            sheetState = sheetState,
            modifier = Modifier.testTag("download_details_sheet"),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    listOf(
                        row.seriesTitle,
                        row.server,
                        row.quality,
                        row.language,
                        DownloadsUi15Logic.offlineBadge(row)?.let { t(it) } ?: "",
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    t("État") + " : " + t(
                        when (row.status) {
                            "COMPLETED" -> "Terminé, prêt hors ligne"
                            "DOWNLOADING" -> "En cours"
                            "PAUSED" -> "En pause"
                            "FAILED" -> "Échec"
                            "QUEUED" -> "En file"
                            else -> row.status
                        },
                    ) + if (row.totalBytes > 0L) {
                        " · " + DownloadsViewModel.formatBytes(row.totalBytes)
                    } else {
                        ""
                    } + if (row.createdAt > 0L) {
                        " · " + java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE)
                            .format(java.util.Date(row.createdAt))
                    } else {
                        ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    t(DownloadsUi15Logic.destinationLabel(activeStorageRoot)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (row.hasLocalSubtitles || row.hasSha256) {
                    Text(
                        listOfNotNull(
                            if (row.hasLocalSubtitles) t("Sous-titres sur l'appareil") else null,
                            if (row.hasSha256) t("Empreinte SHA-256 enregistrée") else null,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                row.error?.takeIf { it != "off_peak_wait" }?.let { error ->
                    Text(
                        formatFriendlyDownloadError(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    val code = Regex("\\b(429|503)\\b").find(error)?.groupValues?.get(1)?.toIntOrNull()
                    if (code != null) {
                        val wait = dev.endlesssea.app.refplus.TelechargementAvance
                            .delaiReessaiMs(
                                1,
                                dev.endlesssea.app.refplus.TelechargementAvance
                                    .limitationDebit(code, null, System.currentTimeMillis()),
                            )
                        if (wait != null) {
                            Text(
                                t("Serveur saturé : attendre environ") + " ${wait / 1000} " +
                                    t("secondes avant de réessayer."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (row.status == "COMPLETED") {
                        EsButton(
                            label = t("Lire hors ligne"),
                            icon = Icons.Filled.PlayArrow,
                            onClick = {
                                detailsRow = null
                                viewModel.play(row.id) {
                                    PlayConfirm.request(row.title) {
                                        context.startActivity(
                                            Intent(context, PlayerActivity::class.java),
                                        )
                                    }
                                }
                            },
                            role = EsButtonRole.Primary,
                            modifier = Modifier.testTag("download_details_play"),
                        )
                    }
                    if (row.mediaId != null && row.status == "COMPLETED") {
                        EsButton(
                            label = t("Reprendre la série hors ligne"),
                            onClick = {
                                val mediaId = row.mediaId
                                detailsRow = null
                                offlineResumeViewModel.play(mediaId, row.episodeId) {
                                    feedback.show(
                                        t("Aucun épisode téléchargé lisible pour ce titre."),
                                        EsFeedbackKind.Error,
                                    )
                                }
                            },
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("download_details_resume_series"),
                        )
                    }
                    EsButton(
                        label = t("Hors de l'app"),
                        onClick = { detailsRow = null; openExternal(row) },
                        role = EsButtonRole.Secondary,
                        modifier = Modifier.testTag("download_details_external"),
                    )
                    EsButton(
                        label = t("Partager le fichier"),
                        icon = Icons.Filled.Share,
                        onClick = {
                            val uri = android.net.Uri.parse(row.targetUri)
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "video/*"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        },
                                        t("Partager le fichier"),
                                    ),
                                )
                            }.onFailure {
                                feedback.show(
                                    t("Aucune application ne peut recevoir ce fichier."),
                                    EsFeedbackKind.Error,
                                )
                            }
                        },
                        enabled = row.status == "COMPLETED" && row.targetUri.isNotBlank(),
                        disabledReason = if (row.status == "COMPLETED") null
                        else t("Fichier pas encore terminé"),
                        role = EsButtonRole.Secondary,
                        modifier = Modifier.testTag("download_details_share"),
                    )
                    EsButton(
                        label = t("Ouvrir avec une autre application"),
                        onClick = {
                            val uri = android.net.Uri.parse(row.targetUri)
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "video/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        },
                                        t("Ouvrir avec une autre application"),
                                    ),
                                )
                            }.onFailure {
                                feedback.show(
                                    t("Aucune autre application ne peut lire ce fichier."),
                                    EsFeedbackKind.Error,
                                )
                            }
                        },
                        enabled = row.status == "COMPLETED" && row.targetUri.isNotBlank(),
                        disabledReason = if (row.status == "COMPLETED") null
                        else t("Fichier pas encore terminé"),
                        role = EsButtonRole.Secondary,
                        modifier = Modifier.testTag("download_details_open_with"),
                    )
                    EsButton(
                        label = t(DownloadsUi15Logic.cancelLabel(row.status)),
                        icon = Icons.Filled.Delete,
                        onClick = { detailsRow = null; deleteCandidate = row },
                        role = EsButtonRole.Danger,
                        modifier = Modifier.testTag("download_details_delete"),
                    )
                }
                Spacer(Modifier.size(18.dp))
            }
        }
    }
    externalRequest?.let { request ->
        ExternalDownloadChoiceSheet(
            request = request,
            onDismiss = {
                externalRequest = null
                externalRequestRowId = null
                externalRefreshTick++
            },
        )
    }
    EsFeedbackHost(controller = feedback)
    }
    }

    if (schedulerOpen) {
        val scheduleStart by viewModel.scheduleStartHour.collectAsStateWithLifecycle()
        val scheduleEnd by viewModel.scheduleEndHour.collectAsStateWithLifecycle()
        val requireBatteryNotLow by viewModel.requireBatteryNotLow.collectAsStateWithLifecycle()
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
                        EsChipAction(
                            label = lbl,
                            selected = draftStart == s && draftEnd == e,
                            onClick = { draftStart = s; draftEnd = e; draftEnabled = true },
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
                                EsButton(
                                    label = "-",
                                    onClick = { draftStart = (draftStart + 23) % 24 },
                                    role = EsButtonRole.Ghost,
                                )
                                Text("%02dh".format(draftStart), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                EsButton(
                                    label = "+",
                                    onClick = { draftStart = (draftStart + 1) % 24 },
                                    role = EsButtonRole.Ghost,
                                )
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
                                EsButton(
                                    label = "-",
                                    onClick = { draftEnd = (draftEnd + 23) % 24 },
                                    role = EsButtonRole.Ghost,
                                )
                                Text("%02dh".format(draftEnd), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                EsButton(
                                    label = "+",
                                    onClick = { draftEnd = (draftEnd + 1) % 24 },
                                    role = EsButtonRole.Ghost,
                                )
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
                    EsButton(
                        label = t("Fermer"),
                        onClick = { schedulerOpen = false },
                        role = EsButtonRole.Ghost,
                        modifier = Modifier.weight(1f),
                    )
                    EsButton(
                        label = t("Appliquer"),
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
                            feedback.success(t("Planification appliquée"))
                        },
                        role = EsButtonRole.Primary,
                        modifier = Modifier.weight(1.4f).testTag("scheduler_apply_button"),
                    )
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
                viewModel.refreshStorageSummary(force = true)
            },
        )
    }
}

@Composable
private fun ActiveDownloadsAutoCard(
    viewModel: DownloadsViewModel,
    state: DownloadsUiState,
    strictOffline: Boolean,
) {
    val autoCategories by viewModel.autoDownloadCategories.collectAsStateWithLifecycle()
    val autoWifiOnly by viewModel.autoDownloadWifiOnly.collectAsStateWithLifecycle()
    val autoCap by viewModel.autoDownloadCap.collectAsStateWithLifecycle()
    val autoAhead by viewModel.preDownloadNextCount.collectAsStateWithLifecycle()
    val autoDelete by viewModel.autoDeleteWatched.collectAsStateWithLifecycle()
    val autoDeleteDelay by viewModel.autoDeleteDelayHours.collectAsStateWithLifecycle()
    val autoDeleteThreshold by viewModel.autoDeleteThresholdPct.collectAsStateWithLifecycle()
    val autoExcluded by viewModel.autoDownloadExcludedSeries.collectAsStateWithLifecycle()
    val autoBackground by viewModel.autoDownloadBackground.collectAsStateWithLifecycle()

    DownloadsAutoCard(
        autoCategories = autoCategories,
        wifiOnly = autoWifiOnly,
        cap = autoCap,
        aheadCount = autoAhead,
        autoDelete = autoDelete,
        autoDeleteDelayHours = autoDeleteDelay,
        pendingAutoDelete = state.pendingAutoDelete,
        rows = state.rows,
        onCategory = viewModel::setAutoDownloadCategory,
        onWifiOnly = viewModel::setAutoDownloadWifiOnly,
        onCap = viewModel::setAutoDownloadCap,
        onAheadCount = viewModel::setPreDownloadNextCount,
        onAutoDelete = viewModel::setAutoDeleteWatched,
        onAutoDeleteDelayHours = viewModel::setAutoDeleteDelayHours,
        onCancelAutoDelete = viewModel::cancelAutoDelete,
        onCheckNow = viewModel::runAutoChecks,
        backgroundPass = autoBackground,
        onBackgroundPass = viewModel::setAutoDownloadBackground,
        strictOffline = strictOffline,
        onStrictOffline = viewModel::setStrictOffline,
        autoDeleteThresholdPct = autoDeleteThreshold,
        onAutoDeleteThresholdPct = viewModel::setAutoDeleteThresholdPct,
        excludedSeries = autoExcluded,
        onExcludedSeries = viewModel::setAutoDownloadExcluded,
    )
}

@Composable
private fun ActiveDownloadsMax13dCard(
    viewModel: DownloadsViewModel,
    state: DownloadsUiState,
    strictOffline: Boolean,
    wifiOnly: Boolean,
) {
    val settings by viewModel.max13d.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val feedback = LocalEsFeedback.current
    DownloadsMax13dCard(
        settings = settings,
        rows = state.allRows,
        freeBytes = state.storageSummary.freeBytes,
        strictOffline = strictOffline,
        wifiOnly = wifiOnly,
        networkConnected = dev.endlesssea.app.net.MobileData.isNetworkConnected(context),
        unmeteredWifi = dev.endlesssea.app.net.MobileData.isUnmeteredWifi(context),
        onEnabled = viewModel::setMax13dEnabled,
        onQuotaGb = viewModel::setMax13dQuotaGb,
        onKeepPerSeries = viewModel::setMax13dKeepPerSeries,
        onStaleDays = viewModel::setMax13dStaleDays,
        onPinned = viewModel::setMax13dPinned,
        onDeleteProposal = viewModel::applyMax13dDeletion,
        onApplyTripPack = viewModel::applyMax13dTripPack,
        onClearJournal = viewModel::clearMax13dJournal,
        inventoryText = viewModel::max13dInventoryText,
        onInventoryCopied = {
            feedback?.success(
                context.getString(dev.endlesssea.app.R.string.max13d_inventory_copied),
            )
        },
    )
}

@Composable
private fun DownloadsStorageProgressCard(
    summary: DownloadStorageSummaryUi,
    destinationLabel: String = "",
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
                EsButton(
                    label = if (summary.hasSdCardVolume) t("SD / Droits") else t("Droits"),
                    icon = Icons.Filled.Security,
                    onClick = onOpenPermissions,
                    role = EsButtonRole.Secondary,
                    modifier = Modifier.testTag("downloads_permissions_button"),
                )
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

            if (destinationLabel.isNotBlank()) {
                Text(
                    t(destinationLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("downloads_destination_label"),
                )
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
                EsButton(
                    label = t("Choisir un dossier (SD…)"),
                    icon = Icons.Filled.FolderOpen,
                    onClick = onPickFolder,
                    role = EsButtonRole.Secondary,
                    modifier = Modifier.testTag("downloads_pick_sd_btn"),
                )
                EsButton(
                    label = t("Nettoyer anciens + temp."),
                    icon = Icons.Filled.CleaningServices,
                    onClick = onCleanOld,
                    role = EsButtonRole.Secondary,
                    modifier = Modifier.testTag("downloads_clean_temp_btn"),
                )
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



/** §tranche15-B : cellule de la variante grille d'affiches. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DownloadPosterCell(
    row: DownloadRowUi,
    selected: Boolean,
    selecting: Boolean,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        },
        modifier = modifier
            .combinedClickable(onClick = onTap, onLongClick = onLongPress)
            .testTag("download_poster_${row.id}"),
    ) {
        Column(
            Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (!row.thumbUrl.isNullOrBlank()) {
                    dev.endlesssea.app.SafeAsyncImage(
                        url = row.thumbUrl,
                        contentDescription = row.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        targetWidthDp = 120f,
                        targetHeightDp = 110f,
                    )
                } else {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (selecting) {
                    androidx.compose.material3.Checkbox(
                        checked = selected,
                        onCheckedChange = { onLongPress() },
                        modifier = Modifier.align(Alignment.TopStart)
                            .testTag("download_poster_select_${row.id}"),
                    )
                }
            }
            Text(
                row.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                DownloadsUi15Logic.offlineBadge(row)?.let { t(it) }
                    ?: row.progressLabel.ifBlank { t("En file") },
                style = MaterialTheme.typography.labelSmall,
                color = if (row.status == "COMPLETED") {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.status != "COMPLETED" && row.fraction > 0f) {
                LinearProgressIndicator(
                    progress = { row.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}
