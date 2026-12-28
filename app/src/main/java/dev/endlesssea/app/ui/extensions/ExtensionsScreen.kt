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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.extensions.ExtensionVersions
import dev.endlesssea.app.extensions.SourceHealthStatus
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13e.CatalogFact
import dev.endlesssea.app.max13e.ExtensionsBilanCard
import dev.endlesssea.app.max13e.ExtensionsInsight
import dev.endlesssea.app.max13e.InstalledFact
import dev.endlesssea.app.ui.components.EsErrorCard
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsLocalFilterField
import dev.endlesssea.app.ui.components.EsNavTile
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSkeletonList
import dev.endlesssea.app.ui.components.EsSpace
import dev.endlesssea.app.ui.components.EsTonalCard
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import dev.endlesssea.app.ui.focus.esFocusRestorer
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val EXTENSION_PAGE_STEP = 40

/**
 * Écran Extensions refait (chantier I, demande de Lea : « change
 * complètement… l'extension. C'est difficile »).
 *
 * Avant : une « étagère » horizontale mélangeait la vue Installées, la vue
 * Tous les dépôts et chaque dépôt ; la recherche était cachée derrière une
 * icône ; santé, priorité et dépôt d'origine n'apparaissaient pas sur les
 * lignes. Maintenant, trois onglets nommés dans l'ordre d'usage —
 * Installées, Catalogue, Dépôts — une recherche toujours visible, et
 * chaque ligne dit version, dépôt, priorité et santé. Les états vides
 * expliquent pourquoi et proposent l'action qui débloque.
 *
 * Aucune extension, source, format ou contrat nouveau : mêmes actions,
 * mêmes dépôts, mêmes formats existants (.js/.esx/.json), seul l'écran
 * change. Tri/filtre/santé/priorité vivent dans [ExtensionsListLogic]
 * (logique pure testée).
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
@Composable
fun ExtensionsScreen(
    onExplore: () -> Unit = {},
    onOpenExtension: (String) -> Unit = { onExplore() },
    onTestExtension: (String) -> Unit = {},
    viewModel: ExtensionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selectedLangs by viewModel.languages.collectAsStateWithLifecycle()
    val showNsfw by viewModel.showNsfw.collectAsStateWithLifecycle()
    val autoUpdate by viewModel.autoUpdateExtensions.collectAsStateWithLifecycle()
    val healthReports by viewModel.healthReports.collectAsStateWithLifecycle()
    val healthChecking by viewModel.healthChecking.collectAsStateWithLifecycle()
    val priorityOrder by viewModel.sourcePriority.collectAsStateWithLifecycle()

    var addDialog by remember { mutableStateOf(false) }
    var priorityOpen by remember { mutableStateOf(false) }
    var analyticsOpen by remember { mutableStateOf(false) }
    var extractorsOpen by remember { mutableStateOf(false) }
    var topOverflowOpen by remember { mutableStateOf(false) }
    // §14-I : beauté extensions — défaut magasin (cartes sobres, méta
    // courte, bilan masqué car doublon), params famille extensions.
    val extParams = dev.endlesssea.app.ui.config.LocalUiConfig.current
        .params["extensions"].orEmpty()
    val beautyVariant = EsBeautyLogic.beautyVariant("extensions", null, extParams)
    val headerMode = EsBeautyLogic.headerMode(
        extParams,
        if (beautyVariant == "dense") EsHeaderMode.FIXED_COMPACT
        else EsHeaderMode.COLLAPSING,
    )
    var showFilterSheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var tabChoice by remember { mutableStateOf<ExtensionsTab?>(null) }
    var catalogRepoUrl by remember { mutableStateOf<String?>(null) }
    var visibleCatalogRepos by remember(state.repos.size) {
        mutableStateOf(minOf(8, state.repos.size))
    }
    var lang by remember { mutableStateOf<String?>(null) }
    var installedFilter by remember { mutableStateOf(InstalledFilter.ALL) }
    var repoCatalogFilter by remember { mutableStateOf(RepoCatalogFilter.ALL) }
    var formatFilter by remember { mutableStateOf(PackageFormatFilter.ALL) }
    var sortMode by remember { mutableStateOf(ExtensionSort.PRIORITY) }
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
    LaunchedEffect(tabChoice, debouncedQuery, installedFilter, repoCatalogFilter, lang, sortMode, catalogRepoUrl) {
        visibleLimit = EXTENSION_PAGE_STEP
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
    val installedByPkg = remember(state.extensions) { state.extensions.associateBy { it.pkg } }
    val priorityIndex = remember(priorityOrder) {
        priorityOrder.withIndex().associate { (index, pkg) -> pkg to index }
    }

    fun healthOf(pkg: String): ExtensionHealth = when (healthReports[pkg]?.status) {
        SourceHealthStatus.HEALTHY -> ExtensionHealth.HEALTHY
        SourceHealthStatus.DEGRADED -> ExtensionHealth.DEGRADED
        SourceHealthStatus.DOWN -> ExtensionHealth.DOWN
        SourceHealthStatus.CHECKING -> ExtensionHealth.CHECKING
        else -> ExtensionHealth.UNKNOWN
    }

    val installedList = remember(state.extensions, showNsfw, entryByPkg) {
        // §corpus-J : le drapeau persisté fait foi — avant, supprimer le
        // dépôt rendait les sources adultes installées visibles malgré
        // le réglage « masquer ».
        state.extensions.filter { ext ->
            showNsfw || !(ext.nsfw || entryByPkg[ext.pkg]?.entry?.nsfw == true)
        }
    }
    val updatePkgs = remember(installedList, entryByPkg) {
        installedList.mapNotNull { ext ->
            val meta = entryByPkg[ext.pkg]?.entry ?: return@mapNotNull null
            val newer = ExtensionVersions.isNewer(
                ext.version, ext.versionName, meta.version, meta.versionName,
                ext.packageSha256, meta.sha256,
            )
            if (newer) ext.pkg else null
        }.toSet()
    }
    val updatesCount = updatePkgs.size
    val errorCount = remember(installedList, healthReports) {
        installedList.count {
            !it.lastError.isNullOrBlank() || healthReports[it.pkg]?.status == SourceHealthStatus.DOWN
        }
    }
    val activeCount = remember(installedList) { installedList.count { it.enabled } }

    // Onglet par défaut : les installées s'il y en a, sinon le catalogue.
    val tab = tabChoice ?: when {
        installedList.isNotEmpty() -> ExtensionsTab.INSTALLED
        state.repos.isNotEmpty() -> ExtensionsTab.CATALOG
        else -> ExtensionsTab.INSTALLED
    }

    val shownInstalled = remember(
        installedList, installedFilter, formatFilter, lang, debouncedQuery,
        sortMode, updatePkgs, healthReports, priorityIndex,
    ) {
        val facts = installedList.map { ext ->
            InstalledExtensionFacts(
                pkg = ext.pkg,
                name = ext.name,
                description = ext.description,
                enabled = ext.enabled,
                hasUpdate = ext.pkg in updatePkgs,
                hasError = !ext.lastError.isNullOrBlank(),
                health = healthOf(ext.pkg),
                priorityIndex = priorityIndex[ext.pkg],
                format = ext.format,
                languages = ext.languages,
            )
        }
        val ordered = ExtensionsListLogic.filterAndSortInstalled(
            facts, installedFilter, formatFilter, lang, debouncedQuery, sortMode,
        )
        val byPkg = installedList.associateBy { it.pkg }
        ordered.mapNotNull { byPkg[it.pkg] }
    }

    val catalogScope = remember(state.repoEntries, state.repos, catalogRepoUrl, showNsfw) {
        val enabledUrls = state.repos.filter { it.enabled }.mapTo(hashSetOf()) { it.url }
        val scoped = if (catalogRepoUrl == null) {
            state.repoEntries
                .filter { it.repoUrl in enabledUrls || enabledUrls.isEmpty() }
                .distinctBy { it.entry.id }
        } else {
            state.repoEntries.filter { it.repoUrl == catalogRepoUrl }
        }
        scoped.filter { showNsfw || !it.entry.nsfw }
    }
    val catalog = remember(
        catalogScope, selectedLangs, lang, debouncedQuery, repoCatalogFilter,
        formatFilter, sortMode, installedByPkg, healthReports, priorityIndex,
    ) {
        val facts = catalogScope.map { row ->
            val installed = installedByPkg[row.entry.id]
            CatalogExtensionFacts(
                id = row.entry.id,
                repoUrl = row.repoUrl,
                name = row.entry.name,
                description = descriptionOf(row.entry),
                installed = installed != null,
                installedEnabled = installed?.enabled == true,
                hasUpdate = row.installedVersion > 0 && ExtensionVersions.isNewer(
                    row.installedVersion, row.installedVersionName,
                    row.entry.version, row.entry.versionName,
                    row.installedSha, row.entry.sha256,
                ),
                hasError = !installed?.lastError.isNullOrBlank(),
                health = healthOf(row.entry.id),
                priorityIndex = priorityIndex[row.entry.id],
                format = packageFormatLabel(row.entry),
                languages = row.entry.languages,
            )
        }
        val ordered = ExtensionsListLogic.filterAndSortCatalog(
            facts, repoCatalogFilter, formatFilter, lang, selectedLangs,
            debouncedQuery, sortMode,
        )
        val byKey = catalogScope.associateBy { "${it.repoUrl}|${it.entry.id}" }
        ordered.mapNotNull { byKey["${it.repoUrl}|${it.id}"] }
    }

    val langs = remember(tab, installedList, catalogScope) {
        val source = if (tab == ExtensionsTab.INSTALLED) {
            installedList.flatMap { it.languages }
        } else {
            catalogScope.flatMap { it.entry.languages }
        }
        source.map { it.lowercase() }.distinct().sorted()
    }
    var visibleFilterLanguages by remember(langs.size) {
        mutableStateOf(minOf(10, langs.size))
    }
    val orderedFilterLanguages = langs.sortedByDescending { it == lang }
    val pagedInstalled = remember(shownInstalled, visibleLimit) { shownInstalled.take(visibleLimit) }
    val pagedCatalog = remember(catalog, visibleLimit) { catalog.take(visibleLimit) }
    val selectedRepo = state.repos.firstOrNull { it.url == catalogRepoUrl }

    fun clearFilters() {
        query = ""
        debouncedQuery = ""
        lang = null
        formatFilter = PackageFormatFilter.ALL
        installedFilter = InstalledFilter.ALL
        repoCatalogFilter = RepoCatalogFilter.ALL
    }

    Scaffold(snackbarHost = { SnackbarHost(hostState = snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            PullToRefreshBox(
                isRefreshing = state.busy && state.batchProgress == null,
                onRefresh = {
                    if (tab == ExtensionsTab.CATALOG && selectedRepo != null) {
                        viewModel.syncRepo(selectedRepo.url)
                    } else {
                        viewModel.syncAll()
                    }
                },
                modifier = Modifier.fillMaxSize().testTag("extensions_pull_refresh"),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().imePadding(),
                    contentPadding = PaddingValues(bottom = 112.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // §14-I : en-tête unique collant, titre + résumé,
                    // actions en menu ; contrôles dans l'item suivant.
                    stickyHeader(key = "extensions-header") {
                        EsScreenHeader(
                            title = "Extensions",
                            subtitle = if (installedList.isEmpty()) {
                                t("Aucune source installée pour le moment.")
                            } else {
                                ExtensionsListLogic.summaryLabel(
                                    activeCount, installedList.size,
                                    updatesCount, errorCount,
                                ) + " · ${state.repos.size} " + t("dépôt(s)")
                            },
                            mode = headerMode,
                            actions = {
                    Box {
                        IconButton(
                            onClick = { topOverflowOpen = true },
                            modifier = Modifier.size(48.dp).testTag("ext_overflow_button"),
                        ) {
                            Icon(Icons.Filled.MoreVert, t("Plus d'actions"))
                        }
                        DropdownMenu(
                            expanded = topOverflowOpen,
                            onDismissRequest = { topOverflowOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(t("Tout synchroniser")) },
                                leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                onClick = { topOverflowOpen = false; viewModel.syncAll() },
                                modifier = Modifier.testTag("ext_sync_all_button"),
                            )
                            DropdownMenuItem(
                                text = { Text(t("Priorité des sources")) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, null) },
                                onClick = { topOverflowOpen = false; priorityOpen = true },
                                modifier = Modifier.testTag("ext_priority_menu_button"),
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        t(
                                            if (healthChecking) {
                                                "Test de santé en cours…"
                                            } else {
                                                "Vérifier la santé des sources"
                                            },
                                        ),
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.HealthAndSafety, null) },
                                enabled = installedList.isNotEmpty() && !healthChecking,
                                onClick = {
                                    topOverflowOpen = false
                                    viewModel.checkAllSourcesHealth()
                                },
                                modifier = Modifier.testTag("ext_health_menu_button"),
                            )
                            DropdownMenuItem(
                                text = { Text(t("Installer un fichier (.js / .esx / .json)")) },
                                leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                onClick = {
                                    topOverflowOpen = false
                                    filePicker.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier.testTag("ext_file_button"),
                            )
                            if (installedList.any { it.canMigrateToJs }) {
                                DropdownMenuItem(
                                    text = { Text(t("Migrer .json → .js")) },
                                    leadingIcon = { Icon(Icons.Filled.Science, null) },
                                    onClick = {
                                        topOverflowOpen = false
                                        viewModel.convertAllJsonToJs()
                                    },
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
                            if (installedList.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(t("Tout activer")) },
                                    leadingIcon = { Icon(Icons.Filled.Check, null) },
                                    onClick = {
                                        topOverflowOpen = false
                                        viewModel.setAllExtensionsEnabled(true)
                                    },
                                    modifier = Modifier.testTag("ext_enable_all_button"),
                                )
                                DropdownMenuItem(
                                    text = { Text(t("Tout désactiver")) },
                                    leadingIcon = { Icon(Icons.Filled.Close, null) },
                                    onClick = {
                                        topOverflowOpen = false
                                        viewModel.setAllExtensionsEnabled(false)
                                    },
                                    modifier = Modifier.testTag("ext_disable_all_button"),
                                )
                            }
                        }
                    }
                            },
                        )
                    }
                    item(key = "extensions-controls") {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = EsSpace.LG.dp),
                            verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                        ) {
                            EsLocalFilterField(
                                value = query,
                                onValueChange = { query = it },
                                scope = t("les extensions"),
                                testTag = "ext_search_input",
                            )
                            // Une seule action principale reste visible. Les
                            // outils moins fréquents (priorité et santé) sont
                            // dans le menu de l'en-tête : mêmes fonctions,
                            // beaucoup moins de bruit visuel.
                            EsNavTile(
                                icon = Icons.Filled.Add,
                                label = "Ajouter un dépôt",
                                onClick = { addDialog = true },
                                compact = true,
                                vertical = false,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "ext_add_repo_button",
                            )
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier.fillMaxWidth().testTag("ext_tabs"),
                            ) {
                                ExtensionsTab.entries.forEachIndexed { index, entry ->
                                    val count = when (entry) {
                                        ExtensionsTab.INSTALLED -> installedList.size
                                        ExtensionsTab.CATALOG -> catalogScope.size
                                        ExtensionsTab.REPOS -> state.repos.size
                                    }
                                    SegmentedButton(
                                        selected = tab == entry,
                                        onClick = { tabChoice = entry },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = ExtensionsTab.entries.size,
                                        ),
                                        modifier = Modifier.testTag(
                                            "ext_tab_" + entry.name.lowercase(),
                                        ),
                                    ) {
                                        Text(
                                            t(entry.label) + " ($count)",
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            if (state.busy && state.batchProgress == null &&
                                installedList.isEmpty()
                            ) {
                                EsSkeletonList()
                            } else if (state.busy && state.batchProgress == null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    EsLoadingIndicator()
                                    Text(
                                        t("Synchronisation en cours…"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // §13-E : bilan en mots simples, dérivé de l'état réel.
                    // Bilan = doublon des compteurs (D-24) : masqué en
                    // magasin, visible en dense ou param show_bilan=on.
                    if (beautyVariant == "dense" ||
                        EsBeautyLogic.boolParam(extParams, "show_bilan", false)
                    ) item(key = "extensions-bilan") {
                        val bilan = remember(
                            installedList, state.repoEntries, state.repos, priorityOrder, updatePkgs,
                        ) {
                            val repoUrls = state.repos.mapTo(HashSet()) { it.url }
                            ExtensionsInsight.bilan(
                                installed = installedList.map { ext ->
                                    InstalledFact(
                                        pkg = ext.pkg,
                                        name = ext.name,
                                        enabled = ext.enabled,
                                        hasUpdate = ext.pkg in updatePkgs,
                                        hasError = !ext.lastError.isNullOrBlank(),
                                        originKnown = ext.pkg in entryByPkg ||
                                            state.repos.any { repo -> ext.origin.contains(repo.name) && repo.url in repoUrls },
                                    )
                                },
                                catalog = state.repoEntries.map { row ->
                                    CatalogFact(
                                        id = row.entry.id,
                                        name = row.entry.name,
                                        repoName = row.repoName.ifBlank { row.repoUrl },
                                        version = row.entry.version,
                                        sha256 = row.entry.sha256,
                                    )
                                },
                                repoCount = state.repos.size,
                                priorityOrder = priorityOrder,
                            )
                        }
                        ExtensionsBilanCard(
                            bilan = bilan,
                            onShowUpdates = {
                                tabChoice = ExtensionsTab.INSTALLED
                                installedFilter = InstalledFilter.UPDATES
                            },
                            onShowErrors = {
                                tabChoice = ExtensionsTab.INSTALLED
                                installedFilter = InstalledFilter.ERRORS
                            },
                            onCopyList = {
                                val text = ExtensionsInsight.exportList(
                                    installed = installedList.map {
                                        Triple(it.name, it.versionName, it.enabled)
                                    },
                                    repoUrls = state.repos.map { it.url },
                                )
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("endless-sea-extensions", text))
                                scope.launch {
                                    snackbar.showSnackbar(t("Liste copiée (sans réglages ni mots de passe)."))
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }

                    if (updatesCount > 0 || state.batchProgress != null) {
                        item(key = "extensions-updates") {
                            UpdateHubBanner(
                                updatesCount = updatesCount,
                                batchProgress = state.batchProgress,
                                onUpdateAll = { viewModel.updateAllInstalled() },
                            )
                        }
                    }

                    when (tab) {
                        ExtensionsTab.INSTALLED -> {
                            item(key = "installed-controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EsTonalCard(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        cornerRadius = 16.dp,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    t("Mises à jour automatiques"),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    t("Sur Wi-Fi, lors de la synchronisation des dépôts."),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Switch(
                                                checked = autoUpdate,
                                                onCheckedChange = { viewModel.setAutoUpdateExtensions(it) },
                                                modifier = Modifier.semantics {
                                                    contentDescription =
                                                        t("Mises à jour automatiques des extensions")
                                                },
                                            )
                                        }
                                    }
                                    Box(Modifier.padding(horizontal = EsSpace.LG.dp)) {
                                        EsFilterBar(
                                            activeCount = EsBeautyLogic.activeFilterCount(
                                                installedFilter != InstalledFilter.ALL,
                                                sortMode != ExtensionSort.PRIORITY,
                                                formatFilter != PackageFormatFilter.ALL,
                                                lang != null,
                                            ),
                                            onOpenFilters = { showFilterSheet = true },
                                            filtersTestTag = "ext_filters_button",
                                        ) {
                                        InstalledFilter.entries.forEach { f ->
                                            val suffix = when (f) {
                                                InstalledFilter.UPDATES ->
                                                    if (updatesCount > 0) " ($updatesCount)" else ""
                                                InstalledFilter.ERRORS ->
                                                    if (errorCount > 0) " ($errorCount)" else ""
                                                else -> ""
                                            }
                                            StoreChip(t(f.label) + suffix, installedFilter == f) {
                                                installedFilter = f
                                            }
                                        }
                                        }
                                    }
                                }
                            }
                            val reason = ExtensionsListLogic.installedEmptyReason(
                                installedList.size, shownInstalled.size,
                            )
                            if (reason != null) {
                                item(key = "installed-empty") {
                                    ExtensionsEmptyState(
                                        reason = reason,
                                        query = debouncedQuery,
                                        onClearFilters = ::clearFilters,
                                        onOpenCatalog = { tabChoice = ExtensionsTab.CATALOG },
                                        onAddRepo = { addDialog = true },
                                        onSync = { viewModel.syncAll() },
                                    )
                                }
                            }
                            items(pagedInstalled, key = { it.pkg }) { ext ->
                                val meta = entryByPkg[ext.pkg]
                                val update = ext.pkg in updatePkgs
                                val isInstalling = ext.pkg in state.installingIds
                                val health = healthReports[ext.pkg]
                                // §14-I : santé affichée seulement si testée
                                // (avant : « Santé non testée » partout).
                                val healthLabel = when (health?.status) {
                                    SourceHealthStatus.HEALTHY ->
                                        if (beautyVariant == "dense") {
                                            t("En forme") + " · ${health.latencyMs} ms"
                                        } else {
                                            t("En forme")
                                        }
                                    SourceHealthStatus.DEGRADED ->
                                        t("Lente") + " · ${health.latencyMs} ms"
                                    SourceHealthStatus.DOWN -> t("En panne")
                                    SourceHealthStatus.CHECKING -> t("Test en cours")
                                    else -> null
                                }
                                val repoLabel = meta?.repoName?.takeIf { it.isNotBlank() }
                                    ?: ext.origin.takeIf { it.isNotBlank() }
                                val classifiedLastError = ext.lastError?.let { raw ->
                                    val cat = dev.endlesssea.core.analytics
                                        .ExtensionErrorClassifier.classify(raw)
                                    if (cat == dev.endlesssea.core.analytics
                                            .ExtensionErrorCategory.UNKNOWN
                                    ) raw else "${cat.label} — ${cat.advice}"
                                }
                                val healthErrorLine =
                                    if (health?.status == SourceHealthStatus.DOWN) {
                                        health.detail.takeIf { it.isNotBlank() }
                                    } else null
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    StoreRow(
                                        name = ext.name,
                                        line = meta?.let { descriptionOf(it.entry) } ?: ext.description,
                                        // Magasin : méta courte (version,
                                        // dépôt, santé testée, langues).
                                        // Dense / param : priorité, circuit,
                                        // confiance en plus.
                                        meta = listOfNotNull(
                                            ext.versionName.takeIf { it.isNotBlank() }?.let { "v$it" },
                                            repoLabel,
                                            if (beautyVariant == "dense" ||
                                                EsBeautyLogic.boolParam(
                                                    extParams, "show_meta_detail", false,
                                                )
                                            ) {
                                                t(ExtensionsListLogic.priorityLabel(priorityIndex[ext.pkg]))
                                            } else {
                                                null
                                            },
                                            healthLabel,
                                            if (beautyVariant == "dense") {
                                                ext.circuitLabel?.let { t(it) }
                                            } else {
                                                null
                                            },
                                            if (beautyVariant == "dense") {
                                                ext.trustLabel?.let { t(it) }
                                            } else {
                                                null
                                            },
                                            ext.languages.take(2)
                                                .joinToString(" · ") { it.uppercase() }
                                                .takeIf { it.isNotBlank() },
                                        ).joinToString(" · "),
                                        badge = when {
                                            update -> t("Mise à jour")
                                            !ext.enabled -> t("Désactivée")
                                            else -> null
                                        },
                                        formatTag = ext.format,
                                        enabledDot = ext.enabled,
                                        iconUrl = ext.iconUrl ?: meta?.entry?.iconUrl,
                                        error = classifiedLastError ?: healthErrorLine,
                                        tag = "ext_row_${ext.pkg}",
                                        dense = beautyVariant == "dense" || beautyVariant == "grille",
                                        onClick = { detail = ext },
                                        trailing = {
                                            if (isInstalling) {
                                                CircularProgressIndicator(
                                                    Modifier.size(22.dp).padding(2.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            } else if (update) {
                                                IconButton(
                                                    onClick = {
                                                        meta?.let { viewModel.installEntry(it.entry, it.repoUrl) }
                                                    },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Download,
                                                        t("Mettre à jour") + " " + ext.name,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                            if (ext.enabled) {
                                                IconButton(
                                                    onClick = { onOpenExtension(ext.pkg) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.OpenInNew,
                                                        t("Explorer") + " " + ext.name,
                                                    )
                                                }
                                            }
                                            Switch(
                                                checked = ext.enabled,
                                                onCheckedChange = {
                                                    viewModel.setExtensionEnabled(ext.pkg, it)
                                                },
                                                modifier = Modifier.semantics {
                                                    contentDescription =
                                                        (if (ext.enabled) t("Désactiver")
                                                        else t("Activer")) + " " + ext.name
                                                },
                                            )
                                            Box {
                                                IconButton(
                                                    onClick = { menuFor = ext.pkg },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.MoreVert,
                                                        t("Actions pour") + " " + ext.name,
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = menuFor == ext.pkg,
                                                    onDismissRequest = { menuFor = null },
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(t("Explorer")) },
                                                        onClick = {
                                                            menuFor = null
                                                            onOpenExtension(ext.pkg)
                                                        },
                                                        enabled = ext.enabled,
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(t("Réglages")) },
                                                        onClick = {
                                                            menuFor = null
                                                            viewModel.openExtSettings(ext.pkg, ext.name)
                                                        },
                                                        enabled = ext.enabled,
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(t("Tester")) },
                                                        leadingIcon = { Icon(Icons.Filled.Science, null) },
                                                        onClick = {
                                                            menuFor = null
                                                            onTestExtension(ext.pkg)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text(t("Vérifier la santé")) },
                                                        leadingIcon = {
                                                            Icon(Icons.Filled.HealthAndSafety, null)
                                                        },
                                                        onClick = {
                                                            menuFor = null
                                                            viewModel.checkSingleSourceHealth(ext.pkg)
                                                        },
                                                    )
                                                    if (ext.canMigrateToJs) {
                                                        DropdownMenuItem(
                                                            text = { Text(t("Convertir en .js")) },
                                                            onClick = {
                                                                menuFor = null
                                                                viewModel.convertExtensionToJs(ext.pkg)
                                                            },
                                                        )
                                                    }
                                                    if (!ext.lastError.isNullOrBlank()) {
                                                        DropdownMenuItem(
                                                            text = { Text(t("Effacer l'erreur")) },
                                                            onClick = {
                                                                menuFor = null
                                                                viewModel.clearExtensionError(ext.pkg)
                                                            },
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text(t("Détails")) },
                                                        onClick = { menuFor = null; detail = ext },
                                                    )
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                t("Désinstaller"),
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        },
                                                        onClick = {
                                                            menuFor = null
                                                            viewModel.uninstall(ext.pkg)
                                                        },
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                            if (shownInstalled.size > pagedInstalled.size) {
                                item(key = "ext_installed_more") {
                                    ShowMoreRow(
                                        shown = pagedInstalled.size,
                                        total = shownInstalled.size,
                                        onMore = { visibleLimit += EXTENSION_PAGE_STEP },
                                        onAll = { visibleLimit = shownInstalled.size },
                                    )
                                }
                            }
                        }

                        ExtensionsTab.CATALOG -> {
                            item(key = "catalog-controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.padding(horizontal = EsSpace.LG.dp)) {
                                        EsFilterBar(
                                            activeCount = EsBeautyLogic.activeFilterCount(
                                                catalogRepoUrl != null,
                                                repoCatalogFilter != RepoCatalogFilter.ALL,
                                                sortMode != ExtensionSort.PRIORITY,
                                                formatFilter != PackageFormatFilter.ALL,
                                                lang != null,
                                            ),
                                            onOpenFilters = { showFilterSheet = true },
                                            filtersTestTag = "ext_catalog_filters_button",
                                        ) {
                                        StoreChip(
                                            t("Tous les dépôts"),
                                            catalogRepoUrl == null,
                                        ) { catalogRepoUrl = null }
                                        val orderedRepos = state.repos.sortedByDescending {
                                            it.url == catalogRepoUrl
                                        }
                                        orderedRepos.take(visibleCatalogRepos).forEach { repo ->
                                            StoreChip(
                                                repo.name +
                                                    if (!repo.error.isNullOrBlank()) " · " + t("erreur") else "",
                                                catalogRepoUrl == repo.url,
                                            ) { catalogRepoUrl = repo.url }
                                        }
                                        if (visibleCatalogRepos < orderedRepos.size) {
                                            TextButton(
                                                onClick = {
                                                    visibleCatalogRepos = (visibleCatalogRepos + 8)
                                                        .coerceAtMost(orderedRepos.size)
                                                },
                                                modifier = Modifier.testTag("ext_catalog_repos_show_more"),
                                            ) {
                                                Text(t("Afficher la suite") +
                                                    " (${orderedRepos.size - visibleCatalogRepos})")
                                            }
                                        }
                                        }
                                    }
                                    if (selectedRepo != null) {
                                        EsTonalCard(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                            cornerRadius = 16.dp,
                                            contentPadding = PaddingValues(
                                                start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp,
                                            ),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        selectedRepo.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        when {
                                                            !selectedRepo.enabled -> t("Dépôt désactivé")
                                                            !selectedRepo.error.isNullOrBlank() ->
                                                                selectedRepo.error
                                                            selectedRepo.lastSyncAt > 0L ->
                                                                t("Synchronisé") + " · " +
                                                                    DateUtils.getRelativeTimeSpanString(
                                                                        selectedRepo.lastSyncAt,
                                                                    )
                                                            else -> t("Jamais synchronisé")
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (!selectedRepo.error.isNullOrBlank()) {
                                                            MaterialTheme.colorScheme.error
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.syncRepo(selectedRepo.url) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Refresh,
                                                        t("Synchroniser") + " " + selectedRepo.name,
                                                    )
                                                }
                                            }
                                        }
                                        selectedRepo.error?.takeIf { it.isNotBlank() }?.let { repoErr ->
                                            EsErrorCard(
                                                message = t("Ce dépôt n'a pas pu être synchronisé :") +
                                                    " $repoErr",
                                                onRetry = { viewModel.syncRepo(selectedRepo.url) },
                                                retryLabel = t("Réessayer"),
                                            )
                                        }
                                    }
                                    Row(
                                        Modifier.horizontalScroll(rememberScrollState())
                                            .padding(horizontal = EsSpace.LG.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        RepoCatalogFilter.entries.forEach { f ->
                                            StoreChip(t(f.label), repoCatalogFilter == f) {
                                                repoCatalogFilter = f
                                            }
                                        }
                                    }
                                }
                            }
                            val reason = ExtensionsListLogic.catalogEmptyReason(
                                repoCount = state.repos.size,
                                catalogTotal = catalogScope.size,
                                shown = catalog.size,
                                selectedRepoHasError = !selectedRepo?.error.isNullOrBlank(),
                            )
                            if (reason != null) {
                                item(key = "catalog-empty") {
                                    ExtensionsEmptyState(
                                        reason = reason,
                                        query = debouncedQuery,
                                        onClearFilters = ::clearFilters,
                                        onOpenCatalog = { tabChoice = ExtensionsTab.CATALOG },
                                        onAddRepo = { addDialog = true },
                                        onSync = {
                                            if (selectedRepo != null) {
                                                viewModel.syncRepo(selectedRepo.url)
                                            } else {
                                                viewModel.syncAll()
                                            }
                                        },
                                    )
                                }
                            }
                            items(pagedCatalog, key = { "${it.repoUrl}|${it.entry.id}" }) { row ->
                                val installed = installedByPkg[row.entry.id]
                                val isInstalling = row.entry.id in state.installingIds
                                val update = row.installedVersion > 0 && ExtensionVersions.isNewer(
                                    row.installedVersion, row.installedVersionName,
                                    row.entry.version, row.entry.versionName,
                                    row.installedSha, row.entry.sha256,
                                )
                                val versionDisplay =
                                    if (update && row.installedVersionName.isNotBlank()) {
                                        "v${row.installedVersionName} → v${row.entry.versionName}"
                                    } else {
                                        "v${row.entry.versionName}"
                                    }
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    StoreRow(
                                        name = row.entry.name,
                                        line = descriptionOf(row.entry),
                                        meta = listOfNotNull(
                                            versionDisplay,
                                            row.repoName.takeIf { it.isNotBlank() },
                                            row.entry.languages.take(2)
                                                .joinToString(" · ") { it.uppercase() }
                                                .takeIf { it.isNotBlank() },
                                            formatByteSize(row.entry.size),
                                            when {
                                                installed == null -> t("Non installée")
                                                installed.enabled -> t("Installée · activée")
                                                else -> t("Installée · désactivée")
                                            },
                                        ).joinToString(" · "),
                                        badge = if (update) t("Mise à jour") else null,
                                        formatTag = packageFormatLabel(row.entry),
                                        enabledDot = installed?.enabled,
                                        tag = "ext_row_${row.entry.id}",
                                        dense = beautyVariant == "dense" || beautyVariant == "grille",
                                        iconUrl = row.entry.iconUrl,
                                        onClick = { repoDetail = row },
                                        trailing = {
                                            when {
                                                isInstalling -> CircularProgressIndicator(
                                                    Modifier.size(24.dp), strokeWidth = 2.dp,
                                                )
                                                update -> FilledTonalButton(
                                                    onClick = {
                                                        viewModel.installEntry(row.entry, row.repoUrl)
                                                    },
                                                    contentPadding = PaddingValues(
                                                        horizontal = 12.dp, vertical = 6.dp,
                                                    ),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("ext_install_${row.entry.id}"),
                                                ) {
                                                    Text(
                                                        t("Mettre à jour"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1, softWrap = false,
                                                    )
                                                }
                                                installed == null -> FilledTonalButton(
                                                    onClick = {
                                                        viewModel.installEntry(row.entry, row.repoUrl)
                                                    },
                                                    contentPadding = PaddingValues(
                                                        horizontal = 12.dp, vertical = 6.dp,
                                                    ),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("ext_install_${row.entry.id}"),
                                                ) {
                                                    Text(
                                                        t("Installer"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1, softWrap = false,
                                                    )
                                                }
                                                else -> Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 8.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        t("Installée"),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                            if (catalog.size > pagedCatalog.size) {
                                item(key = "ext_catalog_more") {
                                    ShowMoreRow(
                                        shown = pagedCatalog.size,
                                        total = catalog.size,
                                        onMore = { visibleLimit += EXTENSION_PAGE_STEP },
                                        onAll = { visibleLimit = catalog.size },
                                    )
                                }
                            }
                        }

                        ExtensionsTab.REPOS -> {
                            item(key = "repos-intro") {
                                Column(
                                    Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        t("Un dépôt est une adresse qui liste des extensions. " +
                                            "Le retirer enlève ses extensions du catalogue ; " +
                                            "celles déjà installées restent installées."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { addDialog = true },
                                            modifier = Modifier.testTag("ext_repos_add_button"),
                                        ) {
                                            Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(t("Ajouter un dépôt"))
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.syncAll() },
                                            enabled = state.repos.isNotEmpty() && !state.busy,
                                            modifier = Modifier.testTag("ext_header_sync_all_btn"),
                                        ) {
                                            Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(t("Tout synchroniser"))
                                        }
                                    }
                                }
                            }
                            if (state.repos.isEmpty()) {
                                item(key = "repos-empty") {
                                    Box(Modifier.padding(horizontal = 16.dp)) {
                                        EmptyStore(onAdd = { addDialog = true })
                                    }
                                }
                            }
                            items(state.repos, key = { it.url }) { repo ->
                                val count = state.repoEntries.count { it.repoUrl == repo.url }
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    EsTonalCard(
                                        modifier = Modifier.fillMaxWidth()
                                            .testTag("ext_repo_row_${repo.name}"),
                                        cornerRadius = 16.dp,
                                        contentPadding = PaddingValues(
                                            start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp,
                                        ),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        repo.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        "$count " + t("extension(s)") + " · " +
                                                            when (repo.channel) {
                                                                "STABLE" -> t("Stable vérifié")
                                                                "BETA" -> "Bêta"
                                                                "EXPERIMENTAL" -> t("Expérimental")
                                                                else -> t("Communautaire")
                                                            } + " · " +
                                                            if (repo.enabled) t("activé") else t("désactivé"),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Switch(
                                                    checked = repo.enabled,
                                                    onCheckedChange = {
                                                        viewModel.setRepoEnabled(repo.url, it)
                                                    },
                                                    modifier = Modifier.semantics {
                                                        contentDescription =
                                                            (if (repo.enabled) t("Désactiver le dépôt")
                                                            else t("Activer le dépôt")) + " " + repo.name
                                                    },
                                                )
                                            }
                                            Text(
                                                repo.url,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                when {
                                                    !repo.error.isNullOrBlank() ->
                                                        t("Erreur de synchronisation :") + " " + repo.error
                                                    repo.lastSyncAt > 0L ->
                                                        t("Synchronisé") + " · " +
                                                            DateUtils.getRelativeTimeSpanString(repo.lastSyncAt)
                                                    else -> t("Jamais synchronisé")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (!repo.error.isNullOrBlank()) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (repo.rejectedCount > 0) {
                                                Text(
                                                    t("Entrées d'index écartées :") +
                                                        " ${repo.rejectedCount}" +
                                                        if (repo.rejectedReasons.isNotEmpty()) {
                                                            " — " + repo.rejectedReasons.take(3)
                                                                .joinToString(" ; ")
                                                        } else {
                                                            ""
                                                        },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                TextButton(
                                                    onClick = {
                                                        catalogRepoUrl = repo.url
                                                        tabChoice = ExtensionsTab.CATALOG
                                                    },
                                                ) { Text(t("Voir le catalogue")) }
                                                IconButton(
                                                    onClick = { viewModel.syncRepo(repo.url) },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Refresh,
                                                        t("Synchroniser") + " " + repo.name,
                                                    )
                                                }
                                                val copiedMsg = t("Adresse du dépôt copiée")
                                                IconButton(
                                                    onClick = {
                                                        val cm = context.getSystemService(
                                                            Context.CLIPBOARD_SERVICE,
                                                        ) as? ClipboardManager
                                                        cm?.setPrimaryClip(
                                                            ClipData.newPlainText("repo", repo.url),
                                                        )
                                                        scope.launch { snackbar.showSnackbar(copiedMsg) }
                                                    },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.ContentCopy,
                                                        t("Copier l'adresse de") + " " + repo.name,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { confirmRemove = repo },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        t("Retirer le dépôt") + " " + repo.name,
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                        }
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
        ExtensionDetailDialog(
            title = ext.name,
            version = ext.versionName,
            origin = ext.origin,
            description = ext.description,
            permissions = ext.permissions,
            sourceUrl = ext.sourceUrl,
            formatTag = updateRow?.let { packageFormatLabel(it.entry) },
            primaryActionLabel = if (updateRow != null) "Mettre à jour" else null,
            onPrimaryAction = updateRow?.let { r -> { viewModel.installEntry(r.entry, r.repoUrl) } },
            secondaryActionLabel = "Désinstaller",
            onSecondaryAction = { viewModel.uninstall(ext.pkg) },
            installedVersionLabel = ext.versionName,
            availableVersionLabel = updateRow?.entry?.versionName,
            changelog = updateRow?.entry?.changelog.orEmpty(),
            storeStateLabel = dev.endlesssea.app.ui.plus.extensionStoreStateLabel(
                installed = true,
                updateAvailable = updateRow != null,
                enabled = ext.enabled,
            ),
        ) { detail = null }
    }
    repoDetail?.let { e ->
        val installed = installedByPkg.containsKey(e.entry.id)
        val hasUpdate = e.installedVersion > 0 && ExtensionVersions.isNewer(
            e.installedVersion, e.installedVersionName, e.entry.version, e.entry.versionName,
            e.installedSha, e.entry.sha256,
        )
        ExtensionDetailDialog(
            title = e.entry.name,
            version = e.entry.versionName,
            origin = dev.endlesssea.app.extensions.ExtensionOrigin.label(e.repoUrl, e.entry.author.name),
            description = descriptionOf(e.entry),
            permissions = e.entry.permissions,
            sourceUrl = e.entry.sourceUrl ?: e.repoUrl,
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
            screenshots = e.entry.screenshots,
            installedVersionLabel = e.installedVersionName.takeIf { installed },
            availableVersionLabel = e.entry.versionName,
            changelog = e.entry.changelog,
            storeStateLabel = dev.endlesssea.app.ui.plus.extensionStoreStateLabel(
                installed = installed,
                updateAvailable = hasUpdate,
                enabled = installed,
            ),
        ) { repoDetail = null }
    }
    // §14-I : feuille Filtres (tri, format, langue, 18+) partagée
    // installées/catalogue ; la barre visible ne garde qu'une rangée.
    if (showFilterSheet) {
        EsFilterSheet(
            onDismiss = { showFilterSheet = false },
            onReset = { clearFilters() },
        ) {
            EsFilterGroup(t("Trier")) {
                ExtensionSort.entries.forEach { mode ->
                    EsChoiceChip(
                        label = mode.label,
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                    )
                }
            }
            EsFilterGroup(t("Format")) {
                PackageFormatFilter.entries.forEach { pf ->
                    EsChoiceChip(
                        label = pf.label,
                        selected = formatFilter == pf,
                        onClick = { formatFilter = pf },
                    )
                }
            }
            if (langs.size > 1) {
                EsFilterGroup(t("Langue")) {
                    EsChoiceChip(
                        label = "Toutes langues",
                        selected = lang == null,
                        onClick = { lang = null },
                    )
                    orderedFilterLanguages.take(visibleFilterLanguages).forEach { code ->
                        EsChoiceChip(
                            label = code.uppercase(),
                            selected = lang == code,
                            onClick = { lang = code },
                        )
                    }
                    if (visibleFilterLanguages < orderedFilterLanguages.size) {
                        TextButton(
                            onClick = {
                                visibleFilterLanguages = (visibleFilterLanguages + 10)
                                    .coerceAtMost(orderedFilterLanguages.size)
                            },
                            modifier = Modifier.testTag("ext_filter_languages_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${orderedFilterLanguages.size - visibleFilterLanguages})")
                        }
                    }
                }
            }
            EsFilterGroup(t("Contenu")) {
                EsChoiceChip(
                    label = if (showNsfw) "18+ affichées" else "18+ masquées",
                    selected = showNsfw,
                    onClick = { viewModel.setShowNsfw(!showNsfw) },
                )
            }
        }
    }
    state.editingExt?.let { editing -> ExtensionSettingsDialog(editing, viewModel) }
    if (priorityOpen) {
        val languageOrder by viewModel.languagePriority.collectAsStateWithLifecycle()
        val playbackCriteria by viewModel.playbackPriorityOrder.collectAsStateWithLifecycle()
        val downloadCriteria by viewModel.downloadPriorityOrder.collectAsStateWithLifecycle()
        val preferDirect by viewModel.preferDirectDownload.collectAsStateWithLifecycle()
        SourcePriorityDialog(
            sources = installedList.map { it.pkg to it.name },
            order = priorityOrder,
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
            text = {
                Text(
                    repo.name + "\n" + repo.url + "\n\n" +
                        t("Ses extensions disparaîtront du catalogue. " +
                            "Celles déjà installées restent installées."),
                )
            },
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
        val analyticsSummary by viewModel.analyticsSummary.collectAsStateWithLifecycle()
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
        val contributedExtractors by viewModel.contributedExtractors.collectAsStateWithLifecycle()
        val extractorTestResult by viewModel.extractorTestResult.collectAsStateWithLifecycle()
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

/** Barre tri / format / langue / 18+, commune aux onglets Installées et Catalogue. */
@Composable
private fun ExtensionsToolbar(
    sortMode: ExtensionSort,
    onSort: (ExtensionSort) -> Unit,
    formatFilter: PackageFormatFilter,
    onFormat: (PackageFormatFilter) -> Unit,
    langs: List<String>,
    lang: String?,
    onLang: (String?) -> Unit,
    showNsfw: Boolean,
    onToggleNsfw: () -> Unit,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var formatMenuOpen by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var visibleToolbarLanguages by remember(langs.size) {
        mutableStateOf(minOf(10, langs.size))
    }
    val orderedToolbarLanguages = langs.sortedByDescending { it == lang }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            CompactUtilityButton(
                label = t("Tri :") + " " + t(sortMode.label),
                icon = Icons.Filled.SwapVert,
                active = sortMode != ExtensionSort.PRIORITY,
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
                        onClick = { onSort(mode); sortMenuOpen = false },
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
                        onClick = { onFormat(pf); formatMenuOpen = false },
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
                        onClick = { onLang(null); langMenuOpen = false },
                    )
                    orderedToolbarLanguages.take(visibleToolbarLanguages).forEach { code ->
                        DropdownMenuItem(
                            text = { Text(code.uppercase()) },
                            trailingIcon = if (lang == code) {
                                { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = { onLang(code); langMenuOpen = false },
                        )
                    }
                    if (visibleToolbarLanguages < orderedToolbarLanguages.size) {
                        DropdownMenuItem(
                            text = {
                                Text(t("Afficher la suite") +
                                    " (${orderedToolbarLanguages.size - visibleToolbarLanguages})")
                            },
                            onClick = {
                                visibleToolbarLanguages = (visibleToolbarLanguages + 10)
                                    .coerceAtMost(orderedToolbarLanguages.size)
                            },
                            modifier = Modifier.testTag("ext_toolbar_languages_show_more"),
                        )
                    }
                }
            }
        }
        CompactUtilityButton(
            label = if (showNsfw) t("18+ affichées") else t("18+ masquées"),
            icon = null,
            active = showNsfw,
            hasDropdown = false,
            onClick = onToggleNsfw,
        )
    }
}

/** État vide expliqué : chaque raison dit pourquoi et propose l'action utile. */
@Composable
private fun ExtensionsEmptyState(
    reason: ExtensionsEmptyReason,
    query: String,
    onClearFilters: () -> Unit,
    onOpenCatalog: () -> Unit,
    onAddRepo: () -> Unit,
    onSync: () -> Unit,
) {
    val (title, message, actionLabel, action) = when (reason) {
        ExtensionsEmptyReason.NOTHING_INSTALLED -> EmptyCopy(
            t("Aucune extension installée"),
            t("Ouvrez le catalogue pour installer une source, ou ajoutez un dépôt."),
            t("Ouvrir le catalogue"),
            onOpenCatalog,
        )
        ExtensionsEmptyReason.NO_REPO -> EmptyCopy(
            t("Aucun dépôt"),
            t("Sans dépôt, le catalogue est vide. Ajoutez l'adresse d'un dépôt de confiance."),
            t("Ajouter un dépôt"),
            onAddRepo,
        )
        ExtensionsEmptyReason.EMPTY_CATALOG -> EmptyCopy(
            t("Catalogue vide"),
            t("Ce dépôt ne liste aucune extension pour le moment. " +
                "Synchronisez-le, ou vérifiez qu'il est activé dans l'onglet Dépôts."),
            t("Synchroniser"),
            onSync,
        )
        ExtensionsEmptyReason.REPO_ERROR -> EmptyCopy(
            t("Dépôt injoignable"),
            t("La dernière synchronisation a échoué (réseau ou adresse). " +
                "Vos extensions installées continuent de fonctionner."),
            t("Réessayer"),
            onSync,
        )
        ExtensionsEmptyReason.FILTERED_OUT -> EmptyCopy(
            t("Rien ne correspond"),
            if (query.isNotBlank()) {
                t("Aucun résultat pour « $query » avec les filtres actuels.")
            } else {
                t("Les filtres actuels masquent tout.")
            },
            t("Effacer recherche et filtres"),
            onClearFilters,
        )
    }
    Box(Modifier.padding(horizontal = 16.dp)) {
        EsEmptyBlock(
            title = title,
            message = message,
            icon = Icons.Filled.Extension,
            actionLabel = actionLabel,
            onAction = action,
        )
    }
}

private data class EmptyCopy(
    val title: String,
    val message: String,
    val actionLabel: String,
    val action: () -> Unit,
)

@Composable
private fun ShowMoreRow(shown: Int, total: Int, onMore: () -> Unit, onAll: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            t("$shown sur $total affichées"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onMore) {
                Text(t("Afficher plus") + " (+${(total - shown).coerceAtMost(EXTENSION_PAGE_STEP)})")
            }
            TextButton(onClick = onAll) { Text(t("Tout afficher") + " ($total)") }
        }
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
    // FilterChip : l'état actif (filtre non par défaut) est visible et lu
    // par TalkBack, le libellé porte le choix courant.
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false) },
        leadingIcon = icon?.let {
            { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
    )
}

private fun descriptionOf(entry: RepoExtensionEntry): String =
    entry.description["fr"] ?: entry.description.values.firstOrNull().orEmpty()

internal fun packageFormatLabel(entry: RepoExtensionEntry): String {
    val cleanUrl = entry.apkUrl.substringBefore('?').substringBefore('#')
    return when {
        cleanUrl.endsWith(".js", ignoreCase = true) -> ".js"
        entry.kind.equals("JS", ignoreCase = true) ||
            entry.kind.equals("JAVASCRIPT", ignoreCase = true) -> ".js"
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
