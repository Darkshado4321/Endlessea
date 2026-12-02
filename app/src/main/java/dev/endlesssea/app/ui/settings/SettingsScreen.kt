package dev.endlesssea.app.ui.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.glass
import dev.endlesssea.app.ui.motion.motionReveal
import dev.endlesssea.app.ui.player.CustomSkipDialog
import dev.endlesssea.app.update.UpdateProgressDialog

private data class SettingsDoorMeta(
    val id: String,
    val title: String,
    val subtitle: String,
    val keywords: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
fun SettingsScreen(
    onOpenExtensions: () -> Unit = {},
    onOpenTrackers: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    var settingsQuery by remember { mutableStateOf("") }
    var openCategoryFull by remember { mutableStateOf<String?>(null) }
    var lookPart by remember { mutableStateOf("look") }
    var playPart by remember { mutableStateOf("lecture") }

    var showNumbersDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showGenreManager by remember { mutableStateOf(false) }
    var showSkipDialog by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmCache by remember { mutableStateOf(false) }
    var confirmParts by remember { mutableStateOf(false) }
    var editLock by remember { mutableStateOf(false) }
    var lockDraft by remember { mutableStateOf("") }

    val bgImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.setBgImage(it.toString())
        }
    }
    val storagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.onStorageChosen(it.toString())
        } ?: viewModel.onStorageChosen(null)
    }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.clearMessage() }
    }

    val doorTitle = when (openCategoryFull) {
        "look" -> "Interface & Thème"
        "playback" -> "Lecteur, HDR & Image"
        "downloads" -> "Téléchargements & Réseau"
        "library" -> "Bibliothèque & Historique"
        "data" -> "Confidentialité & Maintenance"
        "about" -> "À propos & Diagnostic"
        else -> "Paramètres"
    }

    BackHandler(enabled = openCategoryFull != null) { openCategoryFull = null }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().motionReveal(openCategoryFull),
            contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (openCategoryFull != null) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("settings_back_button")
                            .clickable { openCategoryFull = null }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = t("Retour"),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            t(doorTitle),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .glass(cornerRadius = 20.dp),
                        color = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Endless Sea v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                t("Centre de configuration : apparence liquide, lecteur HDR/CAS, scrapers, extensions et suivi."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = settingsQuery,
                        onValueChange = { settingsQuery = it },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (settingsQuery.isNotEmpty()) {
                                IconButton(onClick = { settingsQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = t("Effacer"))
                                }
                            }
                        },
                        placeholder = { Text(t("Rechercher un réglage…")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("settings_search_input"),
                    )
                }
                item {
                    val doors = listOf(
                        SettingsDoorMeta(
                            "look", "Interface & Thème",
                            "Palettes, couleurs, verre liquide, cartes, barre flottante, logo et langue",
                            "theme palette accent couleur oled amoled verre liquide police logo langue barre",
                            Icons.Filled.Dashboard,
                        ),
                        SettingsDoorMeta(
                            "playback", "Lecteur, HDR & Image",
                            "HDR natif, FPS auto, upscale CAS 4K, MegaSkip, AniSkip, gestes et sous-titres",
                            "hdr fps hz upscale cas megaskip aniskip intro outro gestes pip audio jimaku vitesse",
                            Icons.Filled.PlayCircle,
                        ),
                        SettingsDoorMeta(
                            "downloads", "Téléchargements & Réseau",
                            "Dossier SAF/SD, Wi-Fi, segments parallèles, débit, nettoyage auto et DNS DoH",
                            "dossier stockage wifi donnees batterie segments debit nettoyage dns cloudflare doh",
                            Icons.Filled.Download,
                        ),
                        SettingsDoorMeta(
                            "library", "Bibliothèque & Historique",
                            "Fusion locale/en ligne Aniyomi, genres, historique, statistiques et TMDB",
                            "fusion local aniyomi historique statistiques genres tmdb notifications fichiers caches",
                            Icons.Filled.Label,
                        ),
                        SettingsDoorMeta(
                            "sources", "Extensions & Sources",
                            "Catalogue style CloudStream, dépôts, mises à jour en un tap et options de sources",
                            "extensions depots sources cloudstream mise a jour scraper",
                            Icons.Filled.Extension,
                        ),
                        SettingsDoorMeta(
                            "trackers", "Comptes & suivi",
                            "AniList, MyAnimeList (OAuth2), Shikimori, Simkl et AnimeSchedule",
                            "anilist mal myanimelist shikimori simkl animeschedule oauth tracker",
                            Icons.Filled.Person,
                        ),
                        SettingsDoorMeta(
                            "data", "Confidentialité & Maintenance",
                            "Code PIN, captures d'écran, 18+, caches et réinitialisation",
                            "pin verrouillage capture ecran nsfw 18+ cache reset maintenance",
                            Icons.Filled.Save,
                        ),
                        SettingsDoorMeta(
                            "about", "À propos & Diagnostic",
                            "Mises à jour GitHub, journal d'erreurs et informations v${BuildConfig.VERSION_NAME}",
                            "version mise a jour github journal log erreur licence",
                            Icons.Filled.Info,
                        ),
                    )
                    val shown = doors.filter { matchesSettingsQuery(settingsQuery, it.title, it.subtitle, it.keywords) }
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (shown.isEmpty()) {
                            Text(t("Aucun réglage"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        shown.forEach { door ->
                            val badge = when (door.id) {
                                "sources" -> state.extWithSettings.size.takeIf { it > 0 }?.let { "$it actives" }
                                "library" -> "${state.genres.size} genres"
                                else -> null
                            }
                            SettingsCategoryDoor(
                                tag = door.id,
                                icon = door.icon,
                                title = door.title,
                                subtitle = door.subtitle,
                                badge = badge,
                            ) {
                                when (door.id) {
                                    "trackers" -> onOpenTrackers()
                                    "sources" -> onOpenExtensions()
                                    else -> {
                                        lookPart = "look"
                                        playPart = "lecture"
                                        openCategoryFull = door.id
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (openCategoryFull) {
                "look" -> item {
                    AppearanceSettingsContent(
                        viewModel = viewModel,
                        state = state,
                        lookPart = lookPart,
                        onSelectPart = { lookPart = it },
                        onPickBgImage = { bgImagePicker.launch("image/*") },
                    )
                }
                "playback" -> item {
                    PlayerSettingsContent(
                        viewModel = viewModel,
                        state = state,
                        playPart = playPart,
                        onSelectPart = { playPart = it },
                        onOpenSpeedDialog = { showSpeedDialog = true },
                        onOpenSkipDialog = { showSkipDialog = true },
                    )
                }
                "downloads" -> item {
                    DownloadsSettingsContent(
                        viewModel = viewModel,
                        state = state,
                        onPickStorage = { storagePicker.launch(null) },
                        onOpenConnections = { showNumbersDialog = true },
                    )
                }
                "library" -> item {
                    LibrarySettingsContent(
                        viewModel = viewModel,
                        state = state,
                        onOpenHistory = onOpenHistory,
                        onOpenStatistics = onOpenStatistics,
                        onOpenGenres = { showGenreManager = true },
                    )
                }
                "data" -> item {
                    DataAndSecuritySettingsContent(
                        viewModel = viewModel,
                        onEditLock = { lockDraft = ""; editLock = true },
                        onConfirmReset = { confirmReset = true },
                        onConfirmCache = { confirmCache = true },
                        onConfirmParts = { confirmParts = true },
                    )
                }
                "about" -> item {
                    AboutSettingsContent(viewModel = viewModel, state = state)
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    SettingsDialogsOverlay(
        viewModel = viewModel,
        state = state,
        showNumbersDialog = showNumbersDialog,
        onDismissNumbers = { showNumbersDialog = false },
        showSpeedDialog = showSpeedDialog,
        onDismissSpeed = { showSpeedDialog = false },
        showGenreManager = showGenreManager,
        onDismissGenres = { showGenreManager = false },
        showSkipDialog = showSkipDialog,
        onDismissSkip = { showSkipDialog = false },
        confirmReset = confirmReset,
        onDismissReset = { confirmReset = false },
        confirmCache = confirmCache,
        onDismissCache = { confirmCache = false },
        confirmParts = confirmParts,
        onDismissParts = { confirmParts = false },
        editLock = editLock,
        lockDraft = lockDraft,
        onLockDraftChange = { lockDraft = it },
        onDismissLock = { editLock = false },
    )
}

@Composable
private fun SettingsDialogsOverlay(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    showNumbersDialog: Boolean,
    onDismissNumbers: () -> Unit,
    showSpeedDialog: Boolean,
    onDismissSpeed: () -> Unit,
    showGenreManager: Boolean,
    onDismissGenres: () -> Unit,
    showSkipDialog: Boolean,
    onDismissSkip: () -> Unit,
    confirmReset: Boolean,
    onDismissReset: () -> Unit,
    confirmCache: Boolean,
    onDismissCache: () -> Unit,
    confirmParts: Boolean,
    onDismissParts: () -> Unit,
    editLock: Boolean,
    lockDraft: String,
    onLockDraftChange: (String) -> Unit,
    onDismissLock: () -> Unit,
) {
    val context = LocalContext.current

    if (editLock) {
        AlertDialog(
            onDismissRequest = onDismissLock,
            title = { Text(t("Code de l'application")) },
            text = {
                Column {
                    Text(
                        t("Laisse vide pour retirer le code. Quatre caractères minimum. Rien n'est exécuté."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = lockDraft,
                        onValueChange = { onLockDraftChange(it.take(64)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = lockDraft.isBlank() || lockDraft.trim().length >= 4,
                    onClick = { viewModel.setAppLockCode(lockDraft); onDismissLock() },
                ) { Text(if (lockDraft.isBlank()) t("Retirer le code") else t("Enregistrer")) }
            },
            dismissButton = { TextButton(onClick = onDismissLock) { Text(t("Annuler")) } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = onDismissReset,
            title = { Text(t("Revenir aux paramètres par défaut ?")) },
            text = { Text(t("Tous les réglages d'affichage, de lecture et de téléchargement reviendront à l'origine. Les comptes, les jetons, la bibliothèque et les vidéos restent. L'application redémarre.")) },
            confirmButton = { TextButton(onClick = { onDismissReset(); viewModel.resetAllSettings() }) { Text(t("Réinitialiser")) } },
            dismissButton = { TextButton(onClick = onDismissReset) { Text(t("Annuler")) } },
        )
    }

    if (confirmCache) {
        AlertDialog(
            onDismissRequest = onDismissCache,
            title = { Text(t("Vider les caches ?")) },
            text = { Text(t("Les images et fichiers temporaires seront supprimés. Les vidéos téléchargées restent.")) },
            confirmButton = { TextButton(onClick = { onDismissCache(); viewModel.clearAllCaches() }) { Text(t("Vider")) } },
            dismissButton = { TextButton(onClick = onDismissCache) { Text(t("Annuler")) } },
        )
    }

    if (confirmParts) {
        AlertDialog(
            onDismissRequest = onDismissParts,
            title = { Text(t("Supprimer les fichiers incomplets ?")) },
            text = { Text(t("Les téléchargements terminés ne sont pas supprimés.")) },
            confirmButton = { TextButton(onClick = { onDismissParts(); viewModel.clearIncompleteDownloads() }) { Text(t("Supprimer")) } },
            dismissButton = { TextButton(onClick = onDismissParts) { Text(t("Annuler")) } },
        )
    }

    UpdateProgressDialog(
        onRetry = state.lastFailedUpdate?.let { info -> { viewModel.retryUpdateDownload(context, info) } },
    )

    if (showNumbersDialog) {
        AlertDialog(
            onDismissRequest = onDismissNumbers,
            confirmButton = { TextButton(onClick = onDismissNumbers) { Text(t("Fermer")) } },
            title = { Text(t("Connexions")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(t("Segments par fichier"), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 4, 8, 16).forEach { n ->
                            FilterChip(
                                selected = state.partsPerTask == n,
                                onClick = { viewModel.setPartsPerTask(n) },
                                label = { Text("$n", maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                    Text(t("Tâches simultanées"), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4).forEach { n ->
                            FilterChip(
                                selected = state.parallelTasks == n,
                                onClick = { viewModel.setParallelTasks(n) },
                                label = { Text("$n", maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                }
            },
        )
    }

    state.editingExt?.let { editing ->
        ExtensionSettingsDialog(
            editing = editing,
            onSave = viewModel::saveExtSetting,
            onDismiss = viewModel::closeExtSettings,
        )
    }

    state.availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdate() },
            confirmButton = {
                Button(onClick = { viewModel.startUpdate(context) }) { Text(t("Télécharger ici")) }
            },
            dismissButton = { TextButton(onClick = { viewModel.dismissUpdate() }) { Text(t("Plus tard")) } },
            title = { Text("Mise à jour ${update.tag}") },
            text = {
                Text(
                    update.notes.take(600).ifBlank { "Nouvelle version disponible sur GitHub Releases." },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }

    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = onDismissSpeed,
            confirmButton = { TextButton(onClick = onDismissSpeed) { Text(t("Fermer")) } },
            title = { Text(t("Vitesse de lecture par défaut")) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                        FilterChip(
                            selected = state.defaultSpeed == s,
                            onClick = { viewModel.setDefaultSpeed(s) },
                            label = { Text("${s}×", maxLines = 1, softWrap = false) },
                        )
                    }
                }
            },
        )
    }

    if (showGenreManager) {
        GenreManagerDialog(state.genres, viewModel, onDismissGenres)
    }

    if (showSkipDialog) {
        val buttons by viewModel.skipButtons.collectAsState(initial = emptyList())
        CustomSkipDialog(
            buttons = buttons,
            onAdd = { label, seconds -> viewModel.addSkipButton(label, seconds) },
            onUpdate = { viewModel.updateSkipButton(it) },
            onDelete = { viewModel.deleteSkipButton(it) },
            onDismiss = onDismissSkip,
        )
    }
}
