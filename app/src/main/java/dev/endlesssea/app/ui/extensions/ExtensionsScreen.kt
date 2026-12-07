package dev.endlesssea.app.ui.extensions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val SHELF_INSTALLED = "installed"

private enum class InstalledFilter(val label: String) {
    ALL("Toutes"),
    ACTIVE("Actives"),
    UPDATES("Mises à jour"),
    ERRORS("En erreur"),
}

/**
 * Hub CloudStream-style des extensions : dépôts parallélisés, mises à jour en un clic,
 * filtres rapides, copie/rafraîchissement par dépôt et installation directe .esx/.json.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    onExplore: () -> Unit = {},
    onOpenExtension: (String) -> Unit = { onExplore() },
    onTestExtension: (String) -> Unit = {},
    viewModel: ExtensionsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selectedLangs by viewModel.languages.collectAsState()
    val showNsfw by viewModel.showNsfw.collectAsState()
    val autoUpdate by viewModel.autoUpdateExtensions.collectAsState()
    val analyticsSummary by viewModel.analyticsSummary.collectAsState()

    var addDialog by remember { mutableStateOf(false) }
    var priorityOpen by remember { mutableStateOf(false) }
    var analyticsOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf<String?>(null) }
    var lang by remember { mutableStateOf<String?>(null) }
    var installedFilter by remember { mutableStateOf(InstalledFilter.ALL) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<RepoUi?>(null) }
    var detail by remember { mutableStateOf<ExtensionUi?>(null) }
    var repoDetail by remember { mutableStateOf<RepoEntryUi?>(null) }

    LaunchedEffect(state.repos) {
        val current = shelf
        if (current == null || (current != SHELF_INSTALLED && state.repos.none { it.url == current })) {
            shelf = state.repos.firstOrNull { it.enabled }?.url
                ?: state.repos.firstOrNull()?.url
                ?: SHELF_INSTALLED
            lang = null
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); viewModel.clearMessage() }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tmp = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(context.cacheDir, "picked-${System.currentTimeMillis()}.esx")
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    }
                    out
                }.getOrNull()
            }
            if (tmp != null) viewModel.installFromFile(tmp)
            else snackbar.showSnackbar("Impossible de lire ce fichier")
        }
    }

    val installedList = state.extensions.filter { ext ->
        showNsfw || state.repoEntries.firstOrNull { it.entry.id == ext.pkg }?.entry?.nsfw != true
    }
    val updatesCount = installedList.count { ext -> newerThanInstalled(state.repoEntries, ext) }
    val openRepo = state.repos.firstOrNull { it.url == shelf }
    val catalog = state.repoEntries
        .filter { shelf != null && shelf != SHELF_INSTALLED && it.repoUrl == shelf }
        .filter { showNsfw || !it.entry.nsfw }
        .filter { entryLangs(it.entry, selectedLangs, lang) }
        .filter { matches(it.entry.name, descriptionOf(it.entry), query) }
    val shownInstalled = installedList
        .filter {
            when (installedFilter) {
                InstalledFilter.ALL -> true
                InstalledFilter.ACTIVE -> it.enabled
                InstalledFilter.UPDATES -> newerThanInstalled(state.repoEntries, it)
                InstalledFilter.ERRORS -> !it.lastError.isNullOrBlank()
            }
        }
        .filter { lang == null || it.languages.any { c -> c.equals(lang, true) } }
        .filter { matches(it.name, it.description, query) || it.pkg.contains(query, true) }
    val langs = if (shelf == SHELF_INSTALLED) {
        installedList.flatMap { it.languages }.map { it.lowercase() }.distinct().sorted()
    } else {
        catalog.flatMap { it.entry.languages }.map { it.lowercase() }.distinct().sorted()
    }

    Scaffold(snackbarHost = { SnackbarHost(hostState = snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("Extensions"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { searchOpen = !searchOpen }, modifier = Modifier.testTag("ext_search_button")) {
                    Icon(Icons.Filled.Search, t("Rechercher"))
                }
                IconButton(onClick = { filePicker.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("ext_file_button")) {
                    Icon(Icons.Filled.FolderOpen, t("Installer un fichier"))
                }
                IconButton(onClick = { addDialog = true }, modifier = Modifier.testTag("ext_add_repo_button")) {
                    Icon(Icons.Filled.Add, t("Ajouter un dépôt"))
                }
                IconButton(onClick = { viewModel.syncAll() }, modifier = Modifier.testTag("ext_sync_all_button")) {
                    Icon(Icons.Filled.Refresh, t("Synchroniser"))
                }
                IconButton(onClick = { priorityOpen = true }, modifier = Modifier.testTag("ext_priority_button")) {
                    Icon(Icons.Filled.Sort, t("Priorité des sources"))
                }
                IconButton(onClick = { analyticsOpen = true }, modifier = Modifier.testTag("ext_analytics_button")) {
                    Icon(Icons.Filled.Assessment, t("Diagnostics des extensions"))
                }
            }
            if (state.busy && state.batchProgress == null) {
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    dev.endlesssea.app.ui.components.EsLoadingIndicator()
                }
            }
            if (searchOpen) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(t("Rechercher une extension"), maxLines = 1) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("ext_search_input"),
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, t("Effacer")) }
                    },
                )
            }
            if (updatesCount > 0 || state.batchProgress != null) {
                UpdateHubBanner(
                    updatesCount = updatesCount,
                    batchProgress = state.batchProgress,
                    onUpdateAll = { viewModel.updateAllInstalled() },
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ShelfCard(
                    title = t("Installées"),
                    count = installedList.size,
                    selected = shelf == SHELF_INSTALLED,
                    badge = updatesCount,
                    onClick = { shelf = SHELF_INSTALLED; lang = null },
                )
                state.repos.forEach { repo ->
                    val repoEntries = state.repoEntries.filter { it.repoUrl == repo.url }
                    val repoUpdates = repoEntries.count { row ->
                        row.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                            row.installedVersion, row.installedVersionName,
                            row.entry.version, row.entry.versionName,
                            row.installedSha, row.entry.sha256,
                        )
                    }
                    ShelfCard(
                        title = repo.name,
                        count = repoEntries.size,
                        iconUrl = repo.iconUrl,
                        selected = shelf == repo.url,
                        badge = repoUpdates,
                        dimmed = !repo.enabled,
                        hasError = !repo.error.isNullOrBlank(),
                        onClick = { shelf = repo.url; lang = null },
                    )
                }
            }
            if (shelf == SHELF_INSTALLED) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t("Installées"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    Text(
                        if (autoUpdate) t("Mises à jour auto") else t("Mises à jour manuelles"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Switch(checked = autoUpdate, onCheckedChange = { viewModel.setAutoUpdateExtensions(it) })
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InstalledFilter.entries.forEach { f ->
                        val countSuffix = when (f) {
                            InstalledFilter.UPDATES -> if (updatesCount > 0) " ($updatesCount)" else ""
                            InstalledFilter.ERRORS -> installedList.count { !it.lastError.isNullOrBlank() }.let { if (it > 0) " ($it)" else "" }
                            else -> ""
                        }
                        StoreChip(t(f.label) + countSuffix, installedFilter == f) { installedFilter = f }
                    }
                }
            } else if (openRepo != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(openRepo.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val syncText = when {
                            !openRepo.error.isNullOrBlank() -> openRepo.error
                            openRepo.lastSyncAt > 0L -> t("Synchro") + " · " + DateUtils.getRelativeTimeSpanString(openRepo.lastSyncAt)
                            else -> openRepo.url
                        }
                        Text(
                            syncText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!openRepo.error.isNullOrBlank()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { viewModel.syncRepo(openRepo.url) }) {
                        Icon(Icons.Filled.Refresh, t("Synchroniser ce dépôt"))
                    }
                    val repoCopiedMsg = t("Adresse du dépôt copiée")
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("repo", openRepo.url))
                        scope.launch { snackbar.showSnackbar(repoCopiedMsg) }
                    }) {
                        Icon(Icons.Filled.ContentCopy, t("Copier l'adresse"))
                    }
                    Switch(checked = openRepo.enabled, onCheckedChange = { viewModel.setRepoEnabled(openRepo.url, it) })
                    IconButton(onClick = { confirmRemove = openRepo }) {
                        Icon(Icons.Filled.Delete, t("Retirer"), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StoreChip(if (showNsfw) "18+ ON" else "18+ OFF", showNsfw) { viewModel.setShowNsfw(!showNsfw) }
                if (langs.size > 1) {
                    StoreChip(t("Toutes"), lang == null) { lang = null }
                    langs.forEach { code -> StoreChip(code.uppercase(), lang == code) { lang = code } }
                }
            }
            PullToRefreshBox(
                isRefreshing = state.busy && state.batchProgress == null,
                onRefresh = {
                    if (shelf == SHELF_INSTALLED || openRepo == null) viewModel.syncAll()
                    else viewModel.syncRepo(openRepo.url)
                },
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("extensions_pull_refresh"),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                if (shelf == null && state.repos.isNotEmpty()) {
                    item { Spacer(Modifier.size(1.dp)) }
                } else if (shelf == SHELF_INSTALLED) {
                    if (shownInstalled.isEmpty()) {
                        item {
                            Text(
                                if (installedList.isEmpty()) t("Aucune extension installée. Ouvrez un dépôt ou importez un fichier.")
                                else t("Aucune extension ne correspond aux filtres."),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(shownInstalled, key = { it.pkg }) { ext ->
                        val meta = state.repoEntries.firstOrNull { it.entry.id == ext.pkg }?.entry
                        val update = newerThanInstalled(state.repoEntries, ext)
                        val isInstalling = ext.pkg in state.installingIds
                        StoreRow(
                            name = ext.name,
                            line = meta?.let { descriptionOf(it) } ?: ext.description,
                            meta = listOfNotNull(
                                ext.versionName.takeIf { it.isNotBlank() }?.let { "v$it" },
                                ext.languages.take(2).joinToString(" · ") { it.uppercase() }.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            badge = if (update) t("Mise à jour") else null,
                            iconUrl = ext.iconUrl ?: meta?.iconUrl,
                            error = ext.lastError?.let { raw ->
                                val cat = dev.endlesssea.core.analytics.ExtensionErrorClassifier.classify(raw)
                                if (cat == dev.endlesssea.core.analytics.ExtensionErrorCategory.UNKNOWN) raw
                                else "${cat.label} — ${cat.advice}"
                            },
                            onClick = { detail = ext },
                            trailing = {
                                if (isInstalling) {
                                    CircularProgressIndicator(Modifier.size(22.dp).padding(2.dp), strokeWidth = 2.dp)
                                } else if (update) {
                                    IconButton(onClick = {
                                        state.repoEntries.firstOrNull { it.entry.id == ext.pkg }?.let { viewModel.installEntry(it.entry) }
                                    }) { Icon(Icons.Filled.Download, t("Mettre à jour"), tint = MaterialTheme.colorScheme.primary) }
                                }
                                if (ext.enabled) {
                                    IconButton(onClick = { onOpenExtension(ext.pkg) }) { Icon(Icons.Filled.OpenInNew, t("Explorer")) }
                                }
                                IconButton(onClick = { onTestExtension(ext.pkg) }) { Icon(Icons.Filled.Science, t("Tester")) }
                                Switch(checked = ext.enabled, onCheckedChange = { viewModel.setExtensionEnabled(ext.pkg, it) })
                                Box {
                                    IconButton(onClick = { menuFor = ext.pkg }) { Icon(Icons.Filled.MoreVert, t("Actions")) }
                                    DropdownMenu(expanded = menuFor == ext.pkg, onDismissRequest = { menuFor = null }) {
                                        DropdownMenuItem(text = { Text(t("Explorer")) }, onClick = { menuFor = null; onOpenExtension(ext.pkg) }, enabled = ext.enabled)
                                        DropdownMenuItem(text = { Text(t("Réglages")) }, onClick = { menuFor = null; viewModel.openExtSettings(ext.pkg, ext.name) }, enabled = ext.enabled)
                                        DropdownMenuItem(text = { Text(t("Tester")) }, onClick = { menuFor = null; onTestExtension(ext.pkg) })
                                        if (!ext.lastError.isNullOrBlank()) {
                                            DropdownMenuItem(text = { Text(t("Effacer l'erreur")) }, onClick = { menuFor = null; viewModel.clearExtensionError(ext.pkg) })
                                        }
                                        DropdownMenuItem(text = { Text(t("Détails")) }, onClick = { menuFor = null; detail = ext })
                                        DropdownMenuItem(text = { Text(t("Désinstaller"), color = MaterialTheme.colorScheme.error) }, onClick = { menuFor = null; viewModel.uninstall(ext.pkg) })
                                    }
                                }
                            },
                        )
                    }
                } else if (openRepo == null) {
                    item { EmptyStore(onAdd = { addDialog = true }) }
                } else if (catalog.isEmpty()) {
                    item {
                        Text(
                            if (state.repoEntries.none { it.repoUrl == openRepo.url }) t("Ce dépôt n'a encore aucune extension. Synchronisez-le.")
                            else t("Aucune extension ne correspond."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(catalog, key = { "${it.repoUrl}|${it.entry.id}" }) { row ->
                        val installed = installedList.any { it.pkg == row.entry.id }
                        val isInstalling = row.entry.id in state.installingIds
                        val update = row.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                            row.installedVersion, row.installedVersionName, row.entry.version, row.entry.versionName, row.installedSha, row.entry.sha256,
                        )
                        StoreRow(
                            name = row.entry.name,
                            line = descriptionOf(row.entry),
                            meta = listOfNotNull(
                                row.entry.languages.take(2).joinToString(" · ") { it.uppercase() }.takeIf { it.isNotBlank() },
                                "v${row.entry.versionName}",
                            ).joinToString(" · "),
                            badge = if (update) t("Mise à jour") else null,
                            iconUrl = row.entry.iconUrl,
                            onClick = { repoDetail = row },
                            trailing = {
                                when {
                                    isInstalling -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    update || !installed -> IconButton(onClick = { viewModel.installEntry(row.entry) }) {
                                        Icon(Icons.Filled.Download, if (update) t("Mettre à jour") else t("Installer"), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    else -> Icon(Icons.Filled.Check, t("Installée"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                                }
                            },
                        )
                    }
                }
            }
            }
        }
    }

    detail?.let { ext ->
        ExtensionDetailDialog(ext.name, ext.versionName, ext.origin, ext.description, ext.permissions, ext.sourceUrl) { detail = null }
    }
    repoDetail?.let { e ->
        ExtensionDetailDialog(
            e.entry.name,
            e.entry.versionName,
            dev.endlesssea.app.extensions.ExtensionOrigin.label(e.repoUrl, e.entry.author.name),
            descriptionOf(e.entry),
            e.entry.permissions,
            e.repoUrl,
        ) { repoDetail = null }
    }
    state.editingExt?.let { editing -> ExtensionSettingsDialog(editing, viewModel) }
    if (priorityOpen) {
        val order by viewModel.sourcePriority.collectAsState()
        val languageOrder by viewModel.languagePriority.collectAsState()
        SourcePriorityDialog(installedList.map { it.pkg to it.name }, order, languageOrder, viewModel::saveSourcePriority) { priorityOpen = false }
    }
    confirmRemove?.let { repo ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text(t("Retirer ce dépôt ?")) },
            text = { Text(repo.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = { viewModel.removeRepo(repo.url); confirmRemove = null }) {
                    Text(t("Retirer"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text(t("Annuler")) } },
        )
    }
    if (addDialog) {
        AddRepoDialog(
            hasDemoRepo = state.repos.any { it.url == ExtensionsViewModel.DEMO_REPO_URL },
            onAdd = viewModel::addRepo,
            onDismiss = { addDialog = false },
        )
    }
    if (analyticsOpen) {
        val copiedMsg = t("Rapport anonymisé copié")
        ExtensionAnalyticsDialog(
            summary = analyticsSummary,
            onToggleOptIn = viewModel::setAnalyticsOptIn,
            onCopyJson = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("extension-analytics", viewModel.exportAnalyticsJson()))
                scope.launch { snackbar.showSnackbar(copiedMsg) }
            },
            onPurge = viewModel::purgeAnalytics,
            onDismiss = { analyticsOpen = false },
        )
    }
}

private fun descriptionOf(entry: RepoExtensionEntry): String =
    entry.description["fr"] ?: entry.description.values.firstOrNull().orEmpty()

private fun matches(name: String, description: String, query: String): Boolean =
    query.isBlank() || name.contains(query, true) || description.contains(query, true)

private fun entryLangs(entry: RepoExtensionEntry, saved: Set<String>, picked: String?): Boolean {
    if (entry.languages.isEmpty()) return true
    val codes = entry.languages.map { it.lowercase() }
    if (picked != null && picked !in codes) return false
    return saved.isEmpty() || codes.any { it in saved }
}

private fun newerThanInstalled(entries: List<RepoEntryUi>, ext: ExtensionUi): Boolean {
    val entry = entries.firstOrNull { it.entry.id == ext.pkg }?.entry ?: return false
    return dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
        ext.version, ext.versionName, entry.version, entry.versionName, ext.packageSha256, entry.sha256,
    )
}
