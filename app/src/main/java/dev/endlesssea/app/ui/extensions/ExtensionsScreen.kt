package dev.endlesssea.app.ui.extensions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val SHELF_INSTALLED = "installed"
private const val SHELF_ALL_REPOS = "__all_repos__"

private enum class InstalledFilter(val label: String) {
    ALL("Toutes"),
    ACTIVE("Actives"),
    HEALTHY("Opérationnelles"),
    WATCH("À surveiller"),
    UPDATES("Mises à jour"),
    ERRORS("En erreur"),
}

private enum class RepoCatalogFilter(val label: String) {
    ALL("Toutes"),
    FAVORITES("Favoris"),
    AVAILABLE("Disponibles"),
    UPDATES("Mises à jour"),
    INSTALLED("Installées"),
}

private enum class ExtensionSort(val label: String) {
    NAME("Nom"),
    ACTIVE_FIRST("Actives d'abord"),
    HEALTH_FIRST("À surveiller d'abord"),
    UPDATES_FIRST("Mises à jour"),
    ERRORS_FIRST("Erreurs"),
}

private enum class PackageFormatFilter(val label: String) {
    ALL("Tous formats"),
    JS(".js"),
    ESX(".esx"),
    JSON(".json"),
}

private const val EXTENSION_PAGE_STEP = 40

/**
 * Hub des extensions : dépôts parallélisés, mises à jour en un clic,
 * barre de contrôle structurée (catégories, tri, format, langue) et installation directe .js/.esx/.json.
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
    val favoriteExtensions by viewModel.favoriteExtensions.collectAsState()
    val analyticsSummary by viewModel.analyticsSummary.collectAsState()
    val contributedExtractors by viewModel.contributedExtractors.collectAsState()
    val extractorTestResult by viewModel.extractorTestResult.collectAsState()
    val healthReports by viewModel.healthReports.collectAsState()
    val healthChecking by viewModel.healthChecking.collectAsState()

    var addDialog by remember { mutableStateOf(false) }
    var priorityOpen by remember { mutableStateOf(false) }
    var analyticsOpen by remember { mutableStateOf(false) }
    var extractorsOpen by remember { mutableStateOf(false) }
    var topOverflowOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var formatMenuOpen by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var shelf by remember { mutableStateOf<String?>(null) }
    var lang by remember { mutableStateOf<String?>(null) }
    var installedFilter by remember { mutableStateOf(InstalledFilter.ALL) }
    var repoCatalogFilter by remember { mutableStateOf(RepoCatalogFilter.ALL) }
    var formatFilter by remember { mutableStateOf(PackageFormatFilter.ALL) }
    var sortMode by remember { mutableStateOf(ExtensionSort.NAME) }
    var visibleLimit by remember { mutableStateOf(EXTENSION_PAGE_STEP) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<RepoUi?>(null) }
    var detail by remember { mutableStateOf<ExtensionUi?>(null) }
    var repoDetail by remember { mutableStateOf<RepoEntryUi?>(null) }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            kotlinx.coroutines.delay(160)
            debouncedQuery = query.trim()
        }
    }

    LaunchedEffect(shelf, debouncedQuery, installedFilter, repoCatalogFilter, lang, sortMode) {
        visibleLimit = EXTENSION_PAGE_STEP
    }

    LaunchedEffect(state.repos) {
        val current = shelf
        val validSpecial = current == SHELF_INSTALLED || current == SHELF_ALL_REPOS
        if (current == null || (!validSpecial && state.repos.none { it.url == current })) {
            shelf = if (state.repos.isNotEmpty()) SHELF_ALL_REPOS else SHELF_INSTALLED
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
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Fichier illisible : l'application qui l'a fourni ne le partage plus.")
                    val bytes = input.use { it.readBytes() }
                    val head = runCatching { String(bytes.take(4096).toByteArray(), Charsets.UTF_8) }.getOrDefault("")
                    val isZip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
                    val isJson = bytes.firstOrNull { !it.toInt().toChar().isWhitespace() }?.toInt()?.toChar() == '{'
                    val isJs = !isZip && !isJson && (uri.toString().endsWith(".js", true) || head.contains("@manifest"))
                    val ext = when {
                        isJs -> "js"
                        isJson -> "json"
                        else -> "esx"
                    }
                    File(context.cacheDir, "picked-${System.currentTimeMillis()}.$ext").apply { writeBytes(bytes) }
                }.getOrNull()
            }
            if (tmp != null) viewModel.installFromFile(tmp)
            else snackbar.showSnackbar("Impossible de lire ce fichier")
        }
    }

    val entryByPkg = remember(state.repoEntries) { state.repoEntries.associateBy { it.entry.id } }
    val entriesByRepo = remember(state.repoEntries) { state.repoEntries.groupBy { it.repoUrl } }
    val installedByPkg = remember(state.extensions) { state.extensions.associateBy { it.pkg } }

    val installedList = remember(state.extensions, showNsfw, entryByPkg) {
        state.extensions.filter { ext ->
            showNsfw || entryByPkg[ext.pkg]?.entry?.nsfw != true
        }
    }
    val updatePkgs = remember(installedList, entryByPkg) {
        installedList.mapNotNull { ext ->
            val meta = entryByPkg[ext.pkg]?.entry ?: return@mapNotNull null
            val newer = dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                ext.version, ext.versionName, meta.version, meta.versionName, ext.packageSha256, meta.sha256,
            )
            if (newer) ext.pkg else null
        }.toSet()
    }
    val updatesCount = updatePkgs.size
    val errorCount = remember(installedList) { installedList.count { !it.lastError.isNullOrBlank() } }
    val activeCount = remember(installedList) { installedList.count { it.enabled } }
    val healthStatusByPkg = remember(healthReports) {
        val now = System.currentTimeMillis()
        healthReports.mapValues { (_, report) ->
            dev.endlesssea.app.extensions.effectiveSourceHealthStatus(report, now)
        }
    }
    val healthyCount = remember(installedList, healthStatusByPkg) {
        installedList.count { healthStatusByPkg[it.pkg] == dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY }
    }
    val watchCount = remember(installedList, healthStatusByPkg) {
        installedList.count {
            val status = healthStatusByPkg[it.pkg]
            status == dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED ||
                status == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN
        }
    }
    val openRepo = remember(state.repos, shelf) { state.repos.firstOrNull { it.url == shelf } }

    val allRepoCatalog = remember(state.repoEntries, shelf, showNsfw, entriesByRepo) {
        val enabledUrls = state.repos.filter { it.enabled }.mapTo(hashSetOf()) { it.url }
        when (shelf) {
            null, SHELF_INSTALLED -> emptyList()
            SHELF_ALL_REPOS -> state.repoEntries
                .filter { it.repoUrl in enabledUrls || enabledUrls.isEmpty() }
                .distinctBy { it.entry.id }
            else -> entriesByRepo[shelf].orEmpty()
        }.filter { showNsfw || !it.entry.nsfw }
    }

    val catalog = remember(allRepoCatalog, selectedLangs, lang, debouncedQuery, repoCatalogFilter, formatFilter, sortMode, installedByPkg, healthStatusByPkg, favoriteExtensions) {
        val filtered = allRepoCatalog
            .filter { entryLangs(it.entry, selectedLangs, lang) }
            .filter {
                extensionSearchScore(
                    name = it.entry.name,
                    description = descriptionOf(it.entry),
                    id = it.entry.id,
                    languages = it.entry.languages,
                    query = debouncedQuery,
                ) != null
            }
            .filter { row ->
                val fmt = packageFormatLabel(row.entry)
                when (formatFilter) {
                    PackageFormatFilter.ALL -> true
                    PackageFormatFilter.JS -> fmt == ".js"
                    PackageFormatFilter.ESX -> fmt == ".esx"
                    PackageFormatFilter.JSON -> fmt == ".json"
                }
            }
            .filter { row ->
                val isInstalled = installedByPkg.containsKey(row.entry.id)
                val hasUpdate = row.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                    row.installedVersion, row.installedVersionName,
                    row.entry.version, row.entry.versionName,
                    row.installedSha, row.entry.sha256,
                )
                when (repoCatalogFilter) {
                    RepoCatalogFilter.ALL -> true
                    RepoCatalogFilter.FAVORITES -> row.entry.id in favoriteExtensions
                    RepoCatalogFilter.AVAILABLE -> !isInstalled
                    RepoCatalogFilter.UPDATES -> hasUpdate
                    RepoCatalogFilter.INSTALLED -> isInstalled
                }
            }
        when (sortMode) {
            ExtensionSort.NAME -> if (debouncedQuery.isBlank()) {
                filtered.sortedBy { it.entry.name.lowercase() }
            } else {
                filtered.sortedWith(
                    compareByDescending<RepoEntryUi> {
                        extensionSearchScore(
                            it.entry.name,
                            descriptionOf(it.entry),
                            it.entry.id,
                            it.entry.languages,
                            debouncedQuery,
                        ) ?: 0
                    }.thenBy { it.entry.name.lowercase() },
                )
            }
            ExtensionSort.ACTIVE_FIRST -> filtered.sortedWith(
                compareByDescending<RepoEntryUi> { installedByPkg[it.entry.id]?.enabled == true }
                    .thenByDescending { installedByPkg.containsKey(it.entry.id) }
                    .thenBy { it.entry.name.lowercase() },
            )
            ExtensionSort.HEALTH_FIRST -> filtered.sortedWith(
                compareBy<RepoEntryUi> { healthRank(healthStatusByPkg[it.entry.id]) }
                    .thenBy { it.entry.name.lowercase() },
            )
            ExtensionSort.UPDATES_FIRST -> filtered.sortedWith(
                compareByDescending<RepoEntryUi> {
                    it.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                        it.installedVersion, it.installedVersionName,
                        it.entry.version, it.entry.versionName,
                        it.installedSha, it.entry.sha256,
                    )
                }.thenBy { it.entry.name.lowercase() },
            )
            ExtensionSort.ERRORS_FIRST -> filtered.sortedWith(
                compareByDescending<RepoEntryUi> { !installedByPkg[it.entry.id]?.lastError.isNullOrBlank() }
                    .thenBy { it.entry.name.lowercase() },
            )
        }
    }

    val shownInstalled = remember(installedList, installedFilter, formatFilter, lang, debouncedQuery, sortMode, updatePkgs, healthStatusByPkg) {
        val filtered = installedList
            .filter {
                when (installedFilter) {
                    InstalledFilter.ALL -> true
                    InstalledFilter.ACTIVE -> it.enabled
                    InstalledFilter.HEALTHY -> healthStatusByPkg[it.pkg] == dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY
                    InstalledFilter.WATCH -> {
                        val status = healthStatusByPkg[it.pkg]
                        status == dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED ||
                            status == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN
                    }
                    InstalledFilter.UPDATES -> it.pkg in updatePkgs
                    InstalledFilter.ERRORS -> !it.lastError.isNullOrBlank()
                }
            }
            .filter {
                when (formatFilter) {
                    PackageFormatFilter.ALL -> true
                    PackageFormatFilter.JS -> it.format == ".js"
                    PackageFormatFilter.ESX -> it.format == ".esx"
                    PackageFormatFilter.JSON -> it.format == ".json"
                }
            }
            .filter { lang == null || it.languages.any { c -> c.equals(lang, true) } }
            .filter {
                extensionSearchScore(
                    name = it.name,
                    description = it.description,
                    id = it.pkg,
                    languages = it.languages,
                    query = debouncedQuery,
                ) != null
            }
        when (sortMode) {
            ExtensionSort.NAME -> if (debouncedQuery.isBlank()) {
                filtered.sortedBy { it.name.lowercase() }
            } else {
                filtered.sortedWith(
                    compareByDescending<ExtensionUi> {
                        extensionSearchScore(it.name, it.description, it.pkg, it.languages, debouncedQuery) ?: 0
                    }.thenBy { it.name.lowercase() },
                )
            }
            ExtensionSort.ACTIVE_FIRST -> filtered.sortedWith(compareByDescending<ExtensionUi> { it.enabled }.thenBy { it.name.lowercase() })
            ExtensionSort.HEALTH_FIRST -> filtered.sortedWith(
                compareBy<ExtensionUi> { healthRank(healthStatusByPkg[it.pkg]) }.thenBy { it.name.lowercase() },
            )
            ExtensionSort.UPDATES_FIRST -> filtered.sortedWith(compareByDescending<ExtensionUi> { it.pkg in updatePkgs }.thenBy { it.name.lowercase() })
            ExtensionSort.ERRORS_FIRST -> filtered.sortedWith(compareByDescending<ExtensionUi> { !it.lastError.isNullOrBlank() }.thenBy { it.name.lowercase() })
        }
    }

    val langs = remember(shelf, installedList, catalog) {
        if (shelf == SHELF_INSTALLED) {
            installedList.flatMap { it.languages }.map { it.lowercase() }.distinct().sorted()
        } else {
            catalog.flatMap { it.entry.languages }.map { it.lowercase() }.distinct().sorted()
        }
    }

    val pagedInstalled = remember(shownInstalled, visibleLimit) { shownInstalled.take(visibleLimit) }
    val pagedCatalog = remember(catalog, visibleLimit) { catalog.take(visibleLimit) }

    Scaffold(snackbarHost = { SnackbarHost(hostState = snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            PullToRefreshBox(
                isRefreshing = state.busy && state.batchProgress == null,
                onRefresh = {
                    if (shelf == SHELF_INSTALLED || openRepo == null) viewModel.syncAll()
                    else viewModel.syncRepo(openRepo.url)
                },
                modifier = Modifier.fillMaxSize().testTag("extensions_pull_refresh"),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 112.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // §defilement : l'en-tete fait desormais partie de la
                    // liste. Pose au-dessus d'elle, il mangeait presque toute
                    // la hauteur sur un telephone et ne laissait qu'une bande
                    // de defilement minuscule, parfois nulle.
                    item(key = "extensions-header") {
                        Column(Modifier.fillMaxWidth()) {
                    // En-tête verre dépoli : titre + KPI + actions rapides
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        t("Extensions"),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    Text(
                                        "${state.repos.size} " + t("dépôt(s)"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    onClick = { searchOpen = !searchOpen },
                                    modifier = Modifier.size(48.dp).testTag("ext_search_button"),
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        t("Rechercher"),
                                        tint = if (searchOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                IconButton(
                                    onClick = { priorityOpen = true },
                                    modifier = Modifier.size(48.dp).testTag("ext_priority_button"),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Sort, t("Priorité des sources"))
                                }
                                IconButton(
                                    onClick = { addDialog = true },
                                    modifier = Modifier.size(48.dp).testTag("ext_add_repo_button"),
                                ) {
                                    Icon(Icons.Filled.Add, t("Ajouter un dépôt"))
                                }
                                Box {
                                    IconButton(
                                        onClick = { topOverflowOpen = true },
                                        modifier = Modifier.size(48.dp).testTag("ext_overflow_button"),
                                    ) {
                                        Icon(Icons.Filled.MoreVert, t("Plus d'actions"))
                                    }
                                    DropdownMenu(expanded = topOverflowOpen, onDismissRequest = { topOverflowOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(t("Tout synchroniser")) },
                                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                            onClick = { topOverflowOpen = false; viewModel.syncAll() },
                                            modifier = Modifier.testTag("ext_sync_all_button"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(t("Installer un fichier (.js / .esx / .json)")) },
                                            leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                            onClick = { topOverflowOpen = false; filePicker.launch(arrayOf("*/*")) },
                                            modifier = Modifier.testTag("ext_file_button"),
                                        )
                                        if (installedList.any { it.canMigrateToJs }) {
                                            DropdownMenuItem(
                                                text = { Text(t("Migrer .json → .js")) },
                                                leadingIcon = { Icon(Icons.Filled.Science, null) },
                                                onClick = { topOverflowOpen = false; viewModel.convertAllJsonToJs() },
                                                modifier = Modifier.testTag("ext_migrate_js_button"),
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(t("Extracteurs partagés")) },
                                            leadingIcon = { Icon(Icons.Filled.Hub, null) },
                                            onClick = {
                                                topOverflowOpen = false
                                                viewModel.refreshContributedExtractors()
                                                extractorsOpen = true
                                            },
                                            modifier = Modifier.testTag("ext_extractors_button"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(t("Diagnostics des extensions")) },
                                            leadingIcon = { Icon(Icons.Filled.Assessment, null) },
                                            onClick = { topOverflowOpen = false; analyticsOpen = true },
                                            modifier = Modifier.testTag("ext_analytics_button"),
                                        )
                                        DropdownMenuItem(
                                            text = { Text(if (healthChecking) t("Santé des sources (test…)") else t("Vérifier la santé des sources")) },
                                            leadingIcon = { Icon(Icons.Filled.HealthAndSafety, null) },
                                            enabled = !healthChecking,
                                            onClick = { topOverflowOpen = false; viewModel.checkAllSourcesHealth() },
                                            modifier = Modifier.testTag("ext_health_check_button"),
                                        )
                                        if (installedList.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(t("Tout activer")) },
                                                leadingIcon = { Icon(Icons.Filled.Check, null) },
                                                onClick = { topOverflowOpen = false; viewModel.setAllExtensionsEnabled(true) },
                                                modifier = Modifier.testTag("ext_enable_all_button"),
                                            )
                                            DropdownMenuItem(
                                                text = { Text(t("Tout désactiver")) },
                                                leadingIcon = { Icon(Icons.Filled.Close, null) },
                                                onClick = { topOverflowOpen = false; viewModel.setAllExtensionsEnabled(false) },
                                                modifier = Modifier.testTag("ext_disable_all_button"),
                                            )
                                        }
                                    }
                                }
                            }
                            if (installedList.isNotEmpty() || updatesCount > 0 || errorCount > 0) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ExtensionKpiPill(
                                        label = "$activeCount/${installedList.size} " + t("actives"),
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    if (updatesCount > 0) {
                                        ExtensionKpiPill(
                                            label = "$updatesCount MAJ",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    if (errorCount > 0) {
                                        ExtensionKpiPill(
                                            label = "$errorCount " + t("erreur(s)"),
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.busy && state.batchProgress == null) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            dev.endlesssea.app.ui.components.EsLoadingIndicator()
                        }
                    }

                    AnimatedVisibility(
                        visible = searchOpen,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text(t("Filtrer par nom, description ou ID"), maxLines = 1) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .testTag("ext_search_input"),
                            leadingIcon = { Icon(Icons.Filled.Search, null) },
                            trailingIcon = {
                                if (query.isNotBlank()) {
                                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, t("Effacer")) }
                                }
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

                    // Étagère horizontale des vues & dépôts
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ShelfCard(
                            title = t("Installées"),
                            count = installedList.size,
                            selected = shelf == SHELF_INSTALLED,
                            fallbackIcon = Icons.Filled.Extension,
                            badge = updatesCount,
                            hasError = errorCount > 0,
                            tag = "ext_shelf_installed",
                            onClick = { shelf = SHELF_INSTALLED; lang = null },
                        )
                        if (state.repos.isNotEmpty()) {
                            val uniqueAllCount = state.repoEntries
                                .filter { showNsfw || !it.entry.nsfw }
                                .distinctBy { it.entry.id }
                                .size
                            ShelfCard(
                                title = t("Tous les dépôts"),
                                count = uniqueAllCount,
                                selected = shelf == SHELF_ALL_REPOS,
                                fallbackIcon = Icons.Filled.Public,
                                badge = updatesCount,
                                hasError = state.repos.any { !it.error.isNullOrBlank() },
                                tag = "ext_shelf_all_repos",
                                onClick = { shelf = SHELF_ALL_REPOS; lang = null },
                            )
                        }
                        state.repos.forEachIndexed { idx, repo ->
                            val repoEntries = entriesByRepo[repo.url].orEmpty()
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
                                fallbackIcon = Icons.Filled.Dns,
                                selected = shelf == repo.url,
                                badge = repoUpdates,
                                dimmed = !repo.enabled,
                                hasError = !repo.error.isNullOrBlank(),
                                tag = "ext_shelf_repo_$idx",
                                onClick = { shelf = repo.url; lang = null },
                            )
                        }
                    }

                    // Carte contextuelle de l'étagère sélectionnée
                    if (shelf == SHELF_INSTALLED) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(t("Installées"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (autoUpdate) t("Mises à jour auto") else t("Mises à jour manuelles"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = autoUpdate, onCheckedChange = { viewModel.setAutoUpdateExtensions(it) })
                            }
                        }
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InstalledFilter.entries.forEach { f ->
                                val countSuffix = when (f) {
                                    InstalledFilter.ACTIVE -> if (activeCount > 0) " ($activeCount)" else ""
                                    InstalledFilter.HEALTHY -> if (healthyCount > 0) " ($healthyCount)" else ""
                                    InstalledFilter.WATCH -> if (watchCount > 0) " ($watchCount)" else ""
                                    InstalledFilter.UPDATES -> if (updatesCount > 0) " ($updatesCount)" else ""
                                    InstalledFilter.ERRORS -> if (errorCount > 0) " ($errorCount)" else ""
                                    else -> ""
                                }
                                StoreChip(t(f.label) + countSuffix, installedFilter == f) { installedFilter = f }
                            }
                        }
                    } else {
                        if (shelf == SHELF_ALL_REPOS) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            t("Catalogue des dépôts (.js / .esx / .json)"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${state.repos.count { it.enabled }}/${state.repos.size} " + t("dépôt(s) actif(s)"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.syncAll() },
                                        modifier = Modifier.size(48.dp).testTag("ext_header_sync_all_btn"),
                                    ) {
                                        Icon(Icons.Filled.Refresh, t("Tout synchroniser"))
                                    }
                                }
                            }
                        } else if (openRepo != null) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            openRepo.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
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
                                    IconButton(
                                        onClick = { viewModel.syncRepo(openRepo.url) },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Filled.Refresh, t("Synchroniser ce dépôt"))
                                    }
                                    val repoCopiedMsg = t("Adresse du dépôt copiée")
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("repo", openRepo.url))
                                            scope.launch { snackbar.showSnackbar(repoCopiedMsg) }
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, t("Copier l'adresse"))
                                    }
                                    Switch(checked = openRepo.enabled, onCheckedChange = { viewModel.setRepoEnabled(openRepo.url, it) })
                                    IconButton(
                                        onClick = { confirmRemove = openRepo },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(Icons.Filled.Delete, t("Retirer"), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            openRepo.error?.takeIf { it.isNotBlank() }?.let { repoErr ->
                                dev.endlesssea.app.ui.components.EsErrorCard(
                                    message = repoErr,
                                    onRetry = { viewModel.syncRepo(openRepo.url) },
                                    retryLabel = t("Réessayer"),
                                )
                            }
                        }
                        if (allRepoCatalog.isNotEmpty()) {
                            val availCount = allRepoCatalog.count { !installedByPkg.containsKey(it.entry.id) }
                            val upCount = allRepoCatalog.count { row ->
                                row.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                                    row.installedVersion, row.installedVersionName,
                                    row.entry.version, row.entry.versionName,
                                    row.installedSha, row.entry.sha256,
                                )
                            }
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RepoCatalogFilter.entries.forEach { f ->
                                    val suffix = when (f) {
                                        RepoCatalogFilter.FAVORITES -> {
                                            val count = allRepoCatalog.count { it.entry.id in favoriteExtensions }
                                            if (count > 0) " ($count)" else ""
                                        }
                                        RepoCatalogFilter.AVAILABLE -> if (availCount > 0) " ($availCount)" else ""
                                        RepoCatalogFilter.UPDATES -> if (upCount > 0) " ($upCount)" else ""
                                        else -> ""
                                    }
                                    StoreChip(t(f.label) + suffix, repoCatalogFilter == f) { repoCatalogFilter = f }
                                }
                            }
                        }
                    }

                    // Barre compacte de tri, format, langue & 18+
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            CompactUtilityButton(
                                label = t(sortMode.label),
                                icon = Icons.Filled.SwapVert,
                                active = sortMode != ExtensionSort.NAME,
                                hasDropdown = true,
                                onClick = { sortMenuOpen = true },
                            )
                            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                ExtensionSort.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = { Text(t(mode.label)) },
                                        trailingIcon = if (sortMode == mode) {
                                            { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = { sortMode = mode; sortMenuOpen = false },
                                    )
                                }
                            }
                        }

                        Box {
                            CompactUtilityButton(
                                label = t(formatFilter.label),
                                icon = Icons.Filled.FilterList,
                                active = formatFilter != PackageFormatFilter.ALL,
                                hasDropdown = true,
                                onClick = { formatMenuOpen = true },
                            )
                            DropdownMenu(expanded = formatMenuOpen, onDismissRequest = { formatMenuOpen = false }) {
                                PackageFormatFilter.entries.forEach { pf ->
                                    DropdownMenuItem(
                                        text = { Text(t(pf.label)) },
                                        trailingIcon = if (formatFilter == pf) {
                                            { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = { formatFilter = pf; formatMenuOpen = false },
                                    )
                                }
                            }
                        }

                        if (langs.size > 1) {
                            Box {
                                CompactUtilityButton(
                                    label = lang?.uppercase() ?: t("Toutes langues"),
                                    icon = Icons.Filled.Language,
                                    active = lang != null,
                                    hasDropdown = true,
                                    onClick = { langMenuOpen = true },
                                )
                                DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text(t("Toutes langues")) },
                                        trailingIcon = if (lang == null) {
                                            { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                        } else null,
                                        onClick = { lang = null; langMenuOpen = false },
                                    )
                                    langs.forEach { code ->
                                        DropdownMenuItem(
                                            text = { Text(code.uppercase()) },
                                            trailingIcon = if (lang == code) {
                                                { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                                            } else null,
                                            onClick = { lang = code; langMenuOpen = false },
                                        )
                                    }
                                }
                            }
                        }

                        CompactUtilityButton(
                            label = if (showNsfw) "18+ ON" else "18+ OFF",
                            icon = null,
                            active = showNsfw,
                            hasDropdown = false,
                            onClick = { viewModel.setShowNsfw(!showNsfw) },
                        )
                    }
                        }
                    }

                    if (shelf == null && state.repos.isNotEmpty()) {
                        item { Spacer(Modifier.size(1.dp)) }
                    } else if (shelf == SHELF_INSTALLED) {
                        if (shownInstalled.isEmpty()) {
                            item {
                                dev.endlesssea.app.ui.components.EsEmptyState(
                                    title = t("Aucune extension"),
                                    message = if (installedList.isEmpty()) t("Ouvrez un dépôt ou importez un fichier (.esx / .json).")
                                    else t("Aucune extension ne correspond aux filtres."),
                                    icon = Icons.Default.Extension,
                                )
                            }
                        }
                        items(pagedInstalled, key = { it.pkg }) { ext ->
                            val meta = entryByPkg[ext.pkg]?.entry
                            val update = ext.pkg in updatePkgs
                            val isInstalling = ext.pkg in state.installingIds
                            val health = healthReports[ext.pkg]
                            val effectiveHealth = healthStatusByPkg[ext.pkg]
                                ?: dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN
                            val healthBadge = when (effectiveHealth) {
                                dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> "OK · ${health?.latencyMs ?: 0L}ms"
                                dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> t("Lent") + " · ${health?.latencyMs ?: 0L}ms"
                                dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> t("En panne")
                                dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> t("Test…")
                                dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN -> if (health != null) t("À vérifier") else null
                            }
                            val healthErrorLine = if (effectiveHealth == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN) {
                                health?.detail?.takeIf { it.isNotBlank() }
                            } else null
                            val classifiedLastError = ext.lastError?.let { raw ->
                                val cat = dev.endlesssea.core.analytics.ExtensionErrorClassifier.classify(raw)
                                if (cat == dev.endlesssea.core.analytics.ExtensionErrorCategory.UNKNOWN) raw
                                else "${cat.label} — ${cat.advice}"
                            }
                            StoreRow(
                                name = ext.name,
                                line = meta?.let { descriptionOf(it) } ?: ext.description,
                                meta = listOfNotNull(
                                    ext.versionName.takeIf { it.isNotBlank() }?.let { "v$it" },
                                    ext.languages.take(2).joinToString(" · ") { it.uppercase() }.takeIf { it.isNotBlank() },
                                    if (update) healthBadge else null,
                                ).joinToString(" · "),
                                badge = if (update) t("Mise à jour") else healthBadge,
                                formatTag = ext.format,
                                enabledDot = ext.enabled,
                                iconUrl = ext.iconUrl ?: meta?.iconUrl,
                                error = classifiedLastError ?: healthErrorLine,
                                onClick = { detail = ext },
                                trailing = {
                                    if (isInstalling) {
                                        CircularProgressIndicator(Modifier.size(22.dp).padding(2.dp), strokeWidth = 2.dp)
                                    } else if (update) {
                                        IconButton(
                                            onClick = {
                                                entryByPkg[ext.pkg]?.let { viewModel.installEntry(it.entry) }
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.Filled.Download, t("Mettre à jour"), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    if (ext.enabled) {
                                        IconButton(
                                            onClick = { onOpenExtension(ext.pkg) },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.OpenInNew, t("Explorer"))
                                        }
                                    }
                                    Switch(checked = ext.enabled, onCheckedChange = { viewModel.setExtensionEnabled(ext.pkg, it) })
                                    Box {
                                        IconButton(
                                            onClick = { menuFor = ext.pkg },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(Icons.Filled.MoreVert, t("Actions"))
                                        }
                                        DropdownMenu(expanded = menuFor == ext.pkg, onDismissRequest = { menuFor = null }) {
                                            DropdownMenuItem(text = { Text(t("Explorer")) }, onClick = { menuFor = null; onOpenExtension(ext.pkg) }, enabled = ext.enabled)
                                            DropdownMenuItem(text = { Text(t("Réglages")) }, onClick = { menuFor = null; viewModel.openExtSettings(ext.pkg, ext.name) }, enabled = ext.enabled)
                                            DropdownMenuItem(text = { Text(t("Tester")) }, leadingIcon = { Icon(Icons.Filled.Science, null) }, onClick = { menuFor = null; onTestExtension(ext.pkg) })
                                            DropdownMenuItem(
                                                text = { Text(t("Vérifier la santé")) },
                                                leadingIcon = { Icon(Icons.Filled.HealthAndSafety, null) },
                                                onClick = { menuFor = null; viewModel.checkSingleSourceHealth(ext.pkg) },
                                            )
                                            if (ext.canMigrateToJs) {
                                                DropdownMenuItem(text = { Text(t("Convertir en .js")) }, onClick = { menuFor = null; viewModel.convertExtensionToJs(ext.pkg) })
                                            }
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
                        if (shownInstalled.size > pagedInstalled.size) {
                            item(key = "ext_installed_more") {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                ) {
                                    TextButton(onClick = { visibleLimit += EXTENSION_PAGE_STEP }) {
                                        Text("+${(shownInstalled.size - pagedInstalled.size).coerceAtMost(EXTENSION_PAGE_STEP)}")
                                    }
                                    TextButton(onClick = { visibleLimit = shownInstalled.size }) {
                                        Text(t("Tout afficher") + " (${shownInstalled.size})")
                                    }
                                }
                            }
                        }
                    } else if (shelf != SHELF_ALL_REPOS && openRepo == null) {
                        item { EmptyStore(onAdd = { addDialog = true }) }
                    } else if (catalog.isEmpty()) {
                        item {
                            val isEmptySource = if (shelf == SHELF_ALL_REPOS) state.repoEntries.isEmpty() else openRepo != null && entriesByRepo[openRepo.url].isNullOrEmpty()
                            dev.endlesssea.app.ui.components.EsEmptyState(
                                title = t("Catalogue vide"),
                                message = when {
                                    isEmptySource -> t("Aucune extension trouvée dans ce dépôt. Synchronisez-le.")
                                    repoCatalogFilter == RepoCatalogFilter.FAVORITES -> t("Ajoutez une étoile aux extensions que vous souhaitez retrouver ici.")
                                    else -> t("Aucune extension ne correspond aux filtres.")
                                },
                                icon = Icons.Default.Extension,
                            )
                        }
                    } else {
                        items(pagedCatalog, key = { "${it.repoUrl}|${it.entry.id}" }) { row ->
                            val installed = installedByPkg.containsKey(row.entry.id)
                            val isInstalling = row.entry.id in state.installingIds
                            val update = row.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
                                row.installedVersion, row.installedVersionName, row.entry.version, row.entry.versionName, row.installedSha, row.entry.sha256,
                            )
                            val formatBadge = packageFormatLabel(row.entry)
                            val versionDisplay = if (update && row.installedVersionName.isNotBlank()) {
                                "v${row.installedVersionName} → v${row.entry.versionName}"
                            } else {
                                "v${row.entry.versionName}"
                            }
                            StoreRow(
                                name = row.entry.name,
                                line = descriptionOf(row.entry),
                                meta = listOfNotNull(
                                    if (shelf == SHELF_ALL_REPOS) row.repoName.takeIf { it.isNotBlank() } else null,
                                    row.entry.languages.take(2).joinToString(" · ") { it.uppercase() }.takeIf { it.isNotBlank() },
                                    versionDisplay,
                                    formatByteSize(row.entry.size),
                                ).joinToString(" · "),
                                badge = if (update) t("Mise à jour") else null,
                                formatTag = formatBadge,
                                enabledDot = if (installed) installedByPkg[row.entry.id]?.enabled else null,
                                tag = "ext_row_${row.entry.id}",
                                iconUrl = row.entry.iconUrl,
                                onClick = { repoDetail = row },
                                trailing = {
                                    val favorite = row.entry.id in favoriteExtensions
                                    IconButton(
                                        onClick = { viewModel.toggleFavoriteExtension(row.entry.id) },
                                        modifier = Modifier.size(44.dp).testTag("ext_favorite_${row.entry.id}"),
                                    ) {
                                        Icon(
                                            imageVector = if (favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                            contentDescription = if (favorite) t("Retirer des favoris") else t("Ajouter aux favoris"),
                                            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    when {
                                        isInstalling -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                        update -> FilledTonalButton(
                                            onClick = { viewModel.installEntry(row.entry, row.repoUrl) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("ext_install_${row.entry.id}"),
                                        ) {
                                            Text(t("MàJ"), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                        }
                                        !installed -> FilledTonalButton(
                                            onClick = { viewModel.installEntry(row.entry, row.repoUrl) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("ext_install_${row.entry.id}"),
                                        ) {
                                            Text(t("Installer"), style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                        }
                                        else -> Icon(Icons.Filled.Check, t("Installée"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                                    }
                                },
                            )
                        }
                        if (catalog.size > pagedCatalog.size) {
                            item(key = "ext_catalog_more") {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                ) {
                                    TextButton(onClick = { visibleLimit += EXTENSION_PAGE_STEP }) {
                                        Text("+${(catalog.size - pagedCatalog.size).coerceAtMost(EXTENSION_PAGE_STEP)}")
                                    }
                                    TextButton(onClick = { visibleLimit = catalog.size }) {
                                        Text(t("Tout afficher") + " (${catalog.size})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detail?.let { ext ->
        val updateRow = entryByPkg[ext.pkg]?.takeIf { ext.pkg in updatePkgs }
        val health = healthReports[ext.pkg]
        val effectiveHealth = dev.endlesssea.app.extensions.effectiveSourceHealthStatus(health)
        val healthLabel = health?.let { report ->
            val stateLabel = when (effectiveHealth) {
                dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> t("Opérationnelle")
                dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> t("Dégradée")
                dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> t("En panne")
                dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> t("Vérification en cours")
                dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN -> t("À vérifier")
            }
            if (report.checkedAtMs > 0L && effectiveHealth != dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING) {
                "$stateLabel · ${t("Dernier contrôle")} ${DateUtils.getRelativeTimeSpanString(report.checkedAtMs)}"
            } else {
                stateLabel
            }
        }
        ExtensionDetailDialog(
            title = ext.name,
            version = ext.versionName,
            origin = ext.origin,
            description = ext.description,
            permissions = ext.permissions,
            sourceUrl = ext.sourceUrl,
            formatTag = updateRow?.let { packageFormatLabel(it.entry) },
            statusLabel = healthLabel,
            primaryActionLabel = if (updateRow != null) "Mettre à jour" else null,
            onPrimaryAction = updateRow?.let { r -> { viewModel.installEntry(r.entry, r.repoUrl) } },
            secondaryActionLabel = "Désinstaller",
            onSecondaryAction = { viewModel.uninstall(ext.pkg) },
        ) { detail = null }
    }
    repoDetail?.let { e ->
        val installed = installedByPkg.containsKey(e.entry.id)
        val hasUpdate = e.installedVersion > 0 && dev.endlesssea.app.extensions.ExtensionVersions.isNewer(
            e.installedVersion, e.installedVersionName, e.entry.version, e.entry.versionName, e.installedSha, e.entry.sha256,
        )
        ExtensionDetailDialog(
            title = e.entry.name,
            version = e.entry.versionName,
            origin = dev.endlesssea.app.extensions.ExtensionOrigin.label(e.repoUrl, e.entry.author.name),
            description = descriptionOf(e.entry),
            permissions = e.entry.permissions,
            sourceUrl = e.repoUrl,
            formatTag = packageFormatLabel(e.entry),
            sizeLabel = formatByteSize(e.entry.size),
            primaryActionLabel = when {
                hasUpdate -> "Mettre à jour"
                !installed -> "Installer"
                else -> null
            },
            onPrimaryAction = when {
                hasUpdate || !installed -> { { viewModel.installEntry(e.entry, e.repoUrl) } }
                else -> null
            },
            secondaryActionLabel = if (installed) "Désinstaller" else null,
            onSecondaryAction = if (installed) { { viewModel.uninstall(e.entry.id) } } else null,
        ) { repoDetail = null }
    }
    state.editingExt?.let { editing -> ExtensionSettingsDialog(editing, viewModel) }
    if (priorityOpen) {
        val order by viewModel.sourcePriority.collectAsState()
        val languageOrder by viewModel.languagePriority.collectAsState()
        val playbackCriteria by viewModel.playbackPriorityOrder.collectAsState()
        val downloadCriteria by viewModel.downloadPriorityOrder.collectAsState()
        val preferDirect by viewModel.preferDirectDownload.collectAsState()
        SourcePriorityDialog(
            sources = installedList.map { it.pkg to it.name },
            order = order,
            languages = languageOrder,
            playbackCriteriaIds = playbackCriteria,
            downloadCriteriaIds = downloadCriteria,
            preferDirectDownloads = preferDirect,
            onSave = viewModel::saveSourcePriority,
            onSaveCriteria = viewModel::savePriorityCriteria,
        ) { priorityOpen = false }
    }
    confirmRemove?.let { repo ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            shape = RoundedCornerShape(24.dp),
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
    if (extractorsOpen) {
        val sharePackSubject = t("Pack d'extracteurs partagés Endless Sea (.js)")
        val shareResultSubject = t("Flux résolus Endless Sea")
        SharedExtractorsDialog(
            extractors = contributedExtractors,
            testResult = extractorTestResult,
            onTestUrl = viewModel::testSharedExtractor,
            onSharePack = {
                val script = viewModel.exportSharedExtractorPackScript()
                val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_SUBJECT, sharePackSubject)
                    putExtra(android.content.Intent.EXTRA_TEXT, script)
                }
                runCatching {
                    context.startActivity(android.content.Intent.createChooser(sendIntent, sharePackSubject))
                }
            },
            onShareResult = { resultText ->
                val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_SUBJECT, shareResultSubject)
                    putExtra(android.content.Intent.EXTRA_TEXT, resultText)
                }
                runCatching {
                    context.startActivity(android.content.Intent.createChooser(sendIntent, shareResultSubject))
                }
            },
            onDismiss = {
                viewModel.clearExtractorTestResult()
                extractorsOpen = false
            },
        )
    }
}

@Composable
private fun ExtensionKpiPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun CompactUtilityButton(
    label: String,
    icon: ImageVector?,
    active: Boolean,
    hasDropdown: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = shape,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (hasDropdown) {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun descriptionOf(entry: RepoExtensionEntry): String =
    entry.description["fr"] ?: entry.description.values.firstOrNull().orEmpty()

internal fun healthRank(status: dev.endlesssea.app.extensions.SourceHealthStatus?): Int = when (status) {
    dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> 0
    dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> 1
    dev.endlesssea.app.extensions.SourceHealthStatus.CHECKING -> 2
    null, dev.endlesssea.app.extensions.SourceHealthStatus.UNKNOWN -> 3
    dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> 4
}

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

internal fun packageFormatLabel(entry: RepoExtensionEntry): String {
    val cleanUrl = entry.apkUrl.substringBefore('?').substringBefore('#')
    return when {
        cleanUrl.endsWith(".js", ignoreCase = true) -> ".js"
        entry.kind.equals("JS", ignoreCase = true) || entry.kind.equals("JAVASCRIPT", ignoreCase = true) -> ".js"
        cleanUrl.endsWith(".esx", ignoreCase = true) -> ".esx"
        cleanUrl.endsWith(".json", ignoreCase = true) -> ".json"
        entry.kind.equals("DECLARATIVE", ignoreCase = true) -> ".json"
        else -> ".esx"
    }
}

internal fun formatByteSize(bytes: Long): String? {
    if (bytes <= 0L) return null
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${kb.toInt().coerceAtLeast(1)} Ko"
    return String.format(java.util.Locale.US, "%.1f Mo", kb / 1024.0)
}
