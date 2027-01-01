package dev.endlesssea.app.ui.history

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.data.db.WatchHistoryDao
import dev.endlesssea.data.db.MediaDao
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsErrorBanner
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsLocalFilterField
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSkeletonList
import dev.endlesssea.app.ui.components.EsSpace
import dev.endlesssea.app.ui.components.EsTonalCard
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import dev.endlesssea.app.ui.components.UiTuning
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.flatMapLatest
import dev.endlesssea.app.max13a.HistoryLogic
import dev.endlesssea.app.max13a.HistoryStatsCard
import dev.endlesssea.app.max13a.MaterialPickerSection
import dev.endlesssea.app.max13a.Max13aPrefs
import dev.endlesssea.app.max13a.Max13aToggle
import dev.endlesssea.app.max13a.rememberMax13aBool

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val dao: WatchHistoryDao,
    private val mediaDao: MediaDao,
    private val prefs: AppPrefs,
) : ViewModel() {
    private val _entries = MutableStateFlow<List<dev.endlesssea.data.db.WatchHistoryEntity>>(emptyList())
    val entries: StateFlow<List<dev.endlesssea.data.db.WatchHistoryEntity>> = _entries
    val recordHistory = prefs.recordHistory
    private val _titles = MutableStateFlow<Map<String, String>>(emptyMap())
    val titles: StateFlow<Map<String, String>> = _titles
    private val _posters = MutableStateFlow<Map<String, String?>>(emptyMap())
    val posters: StateFlow<Map<String, String?>> = _posters
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError

    /** Resolved titles are cached between progress updates, avoiding N SQL lookups per emission. */
    private val titleCache = mutableMapOf<String, Triple<String, String?, Long>>()

    init {
        // One Room observer feeds both the list and labels. Previously the screen opened
        // two full-table flows and issued one media query per distinct title on every update.
        safeLaunch {
            prefs.activeProfileId
                .flatMapLatest { dao.observeAll(it) }
                .map { rows -> resolveSnapshot(rows) }
                .catch { error ->
                    dev.endlesssea.core.diag.EsLog.e("History", "HistoryViewModel", "Impossible de charger l’historique", error.javaClass.simpleName)
                    _loadError.value = "Impossible de charger l’historique. Réessayez plus tard."
                }
                .collect { (rows, titles, posters) ->
                    _entries.value = rows
                    _titles.value = titles
                    _posters.value = posters
                    _loadError.value = null
                }
        }
    }

    private suspend fun resolveSnapshot(
        rows: List<dev.endlesssea.data.db.WatchHistoryEntity>,
    ): Triple<List<dev.endlesssea.data.db.WatchHistoryEntity>, Map<String, String>, Map<String, String?>> {
        val mediaIds = rows.asSequence()
            .map { it.mediaId }
            .filter { it.isNotBlank() && !it.startsWith("local:") }
            .distinct()
            .toList()
        val now = System.currentTimeMillis()
        val refreshBefore = now - 60_000L
        val needingLookup = mediaIds.filter { id -> titleCache[id]?.third?.let { it >= refreshBefore } != true }

        // SQLite bind-variable limits vary by Android release. Keep each IN query small.
        needingLookup.chunked(400).forEach { batch ->
            mediaDao.byIds(batch).forEach { media ->
                titleCache[media.id] = Triple(media.customTitle?.takeIf { it.isNotBlank() } ?: media.title, media.posterUrl, now)
            }
        }
        needingLookup.forEach { id -> if (id !in titleCache) titleCache[id] = Triple(id, null, now) }
        titleCache.keys.retainAll(mediaIds.toSet())

        val titles = rows.asSequence()
            .map { it.mediaId }
            .filter { it.isNotBlank() }
            .distinct()
            .associateWith { id ->
                if (id.startsWith("local:")) {
                    val seriesId = id.removePrefix("local:")
                    dev.endlesssea.app.local.LocalVideos.seriesMeta[seriesId]?.title
                        ?: dev.endlesssea.app.local.LocalNames.pretty(seriesId)
                } else titleCache[id]?.first ?: id
            }
        val posters = mediaIds.associateWith { titleCache[it]?.second }
        return Triple(rows, titles, posters)
    }

    fun setRecord(v: Boolean) = prefs.setRecordHistory(v)

    /** §p6-historique (ES-134) : source d'une entrée = préfixe d'extension de l'id média. */
    fun sourceOf(mediaId: String): String = when {
        mediaId.startsWith("local:") -> "Local"
        ':' in mediaId -> mediaId.substringBefore(':').ifBlank { "Sans source" }
        else -> "Sans source"
    }

    /** Efface les entrées d'une source, profil actif seulement. */
    fun deleteBySource(source: String) = safeLaunch {
        val profileId = prefs.activeProfileId.value
        _entries.value.filter { sourceOf(it.mediaId) == source }
            .forEach { dao.deleteEpisode(profileId, it.episodeId) }
    }

    /** Export JSON de l'historique du profil actif (titres résolus inclus). */
    fun exportJson(): String {
        val array = org.json.JSONArray()
        _entries.value.forEach { entry ->
            array.put(
                org.json.JSONObject()
                    .put("mediaId", entry.mediaId)
                    .put("title", _titles.value[entry.mediaId] ?: entry.mediaId)
                    .put("episodeId", entry.episodeId)
                    .put("source", sourceOf(entry.mediaId))
                    .put("positionMs", entry.positionMs)
                    .put("durationMs", entry.durationMs)
                    .put("watched", entry.watched)
                    .put("updatedAtMs", entry.updatedAt),
            )
        }
        return org.json.JSONObject()
            .put("format", "endlesssea_history_export")
            .put("entries", array)
            .toString(2)
    }
    /**
     * §tranche15-C : import de l'export historique EndlessSea, fusion
     * seulement dans le profil actif, doublons jamais écrasés (le plan est
     * calculé par SurfacesLogic et confirmé par l'utilisateur avant appel).
     */
    fun importHistory(plan: dev.endlesssea.app.ui.surfaces.SurfacesLogic.HistoryImportPlan) =
        safeLaunch {
            if (plan.toInsert.isEmpty()) return@safeLaunch
            val profileId = prefs.activeProfileId.value
            plan.toInsert.chunked(400).forEach { batch ->
                dao.upsertAll(batch.map { entry ->
                    dev.endlesssea.data.db.WatchHistoryEntity(
                        episodeId = entry.episodeId,
                        mediaId = entry.mediaId,
                        positionMs = entry.positionMs,
                        durationMs = entry.durationMs,
                        watched = entry.watched,
                        updatedAt = if (entry.updatedAtMs > 0L) entry.updatedAtMs
                        else System.currentTimeMillis(),
                        profileId = profileId,
                    )
                })
            }
        }

    fun setCardStyle(v: String) = prefs.setHistoryCardStyle(v)
    val cardStyle = prefs.historyCardStyle
    val historyInsightsEnabled = prefs.historyInsightsEnabled
    fun deleteEpisode(id: String) = safeLaunch { dao.deleteEpisode(prefs.activeProfileId.value, id) }
    /** §max13-A : annulation de suppression (instantané restauré tel quel). */
    fun restoreEntries(snapshot: List<dev.endlesssea.data.db.WatchHistoryEntity>) =
        safeLaunch { if (snapshot.isNotEmpty()) dao.upsertAll(snapshot) }
    fun deleteMedia(id: String) = safeLaunch { dao.deleteMedia(prefs.activeProfileId.value, id) }
    fun clear(action: String) = safeLaunch {
        // §profils : un nettoyage n'efface jamais l'historique d'un autre profil.
        val profileId = prefs.activeProfileId.value
        when (action) {
            "all" -> dao.deleteAll(profileId)
            "completed" -> dao.deleteCompleted(profileId)
            else -> action.toLongOrNull()?.takeIf { it in listOf(7L, 30L, 90L) }?.let {
                dao.deleteOlderThan(profileId, System.currentTimeMillis() - it * 86_400_000L)
            }
        }
    }
}

private const val HISTORY_PAGE_STEP = 50

private enum class HistoryStatusFilter(val label: String) {
    ALL("Tous"),
    IN_PROGRESS("En cours"),
    COMPLETED("Terminés"),
}

private enum class HistoryGroupMode(val label: String) {
    BY_EPISODE("Par épisode"),
    BY_SERIES("Par série"),
}

private enum class HistoryDateBucket(val label: String) {
    TODAY("Aujourd'hui"),
    YESTERDAY("Hier"),
    THIS_WEEK("Cette semaine"),
    OLDER("Plus ancien"),
}

private data class HistoryDisplayItem(
    val key: String,
    val primaryEntry: dev.endlesssea.data.db.WatchHistoryEntity,
    val title: String,
    val episodeLabel: String,
    val poster: String?,
    val timeLabel: String,
    val dateBucket: HistoryDateBucket,
    val episodeCount: Int = 1,
    val watchedCount: Int = if (primaryEntry.watched) 1 else 0,
)

private fun bucketForTimestamp(
    timestampMs: Long,
    today: java.time.LocalDate = java.time.LocalDate.now(),
    zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
): HistoryDateBucket {
    val date = java.time.Instant.ofEpochMilli(timestampMs.coerceAtLeast(0L)).atZone(zone).toLocalDate()
    return when {
        !date.isBefore(today) -> HistoryDateBucket.TODAY
        date == today.minusDays(1) -> HistoryDateBucket.YESTERDAY
        !date.isBefore(today.minusDays(7)) -> HistoryDateBucket.THIS_WEEK
        else -> HistoryDateBucket.OLDER
    }
}

// §optimisation : DateTimeFormatter immuable & thread-safe, hoist top-level
// pour éviter une allocation (ofPattern coûteuse) à chaque appel.
private val RELATIVE_CLOCK_FMT = java.time.format.DateTimeFormatter.ofPattern("dd/MM · HH:mm")

private fun formatRelativeClock(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val instant = java.time.Instant.ofEpochMilli(timestampMs).atZone(java.time.ZoneId.systemDefault())
    return instant.format(RELATIVE_CLOCK_FMT)
}

@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onMediaClick: (String) -> Unit = {},
    viewModel: HistoryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val titles by viewModel.titles.collectAsStateWithLifecycle()
    val posters by viewModel.posters.collectAsStateWithLifecycle()
    val cardStyle by viewModel.cardStyle.collectAsStateWithLifecycle()
    val historyInsightsEnabled by viewModel.historyInsightsEnabled.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val record by viewModel.recordHistory.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    var searchInput by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(searchInput) {
        if (searchInput.isBlank()) {
            query = ""
        } else {
            kotlinx.coroutines.delay(160)
            query = searchInput.trim()
        }
    }
    var statusFilter by remember { mutableStateOf(HistoryStatusFilter.ALL) }
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    val historyContext = androidx.compose.ui.platform.LocalContext.current
    var exportMessage by remember { mutableStateOf<String?>(null) }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
            "application/json",
        ),
    ) { uri ->
        if (uri != null) {
            exportMessage = runCatching {
                historyContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(viewModel.exportJson().toByteArray(Charsets.UTF_8))
                } ?: error("Écriture impossible")
                "Historique exporté"
            }.getOrElse { "Export impossible : ${it.message}" }
        }
    }
    // §tranche15-C : import historique avec aperçu avant écriture.
    var importPlan by remember {
        mutableStateOf<dev.endlesssea.app.ui.surfaces.SurfacesLogic.HistoryImportPlan?>(null)
    }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                historyContext.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    require(bytes.size <= 8 * 1024 * 1024) { "Fichier trop volumineux" }
                    bytes.toString(Charsets.UTF_8)
                } ?: error("Lecture impossible")
            }.getOrElse {
                importMessage = "Import impossible : ${it.message}"
                null
            }
            if (text != null) {
                val parsed = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                    .parseHistoryExport(text)
                if (parsed == null) {
                    importMessage =
                        "Fichier non reconnu : export historique EndlessSea attendu."
                } else {
                    importPlan = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                        .planHistoryImport(
                            parsed,
                            entries.map { it.episodeId }.toSet(),
                        )
                }
            }
        }
    }
    var groupMode by remember { mutableStateOf(HistoryGroupMode.BY_EPISODE) }
    // §max13-A : tri, focus, sélection multiple, annulation, stats opt-in.
    var sortMode by remember { mutableStateOf(HistoryLogic.Sort.RECENT) }
    var focusMode by remember { mutableStateOf(HistoryLogic.Focus.ALL) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedEpisodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var undoSnapshot by remember {
        mutableStateOf<Pair<List<dev.endlesssea.data.db.WatchHistoryEntity>, Long>?>(null)
    }
    var pendingSnapshot by remember {
        mutableStateOf<List<dev.endlesssea.data.db.WatchHistoryEntity>>(emptyList())
    }
    val (historyStatsOn, setHistoryStatsOn) =
        rememberMax13aBool(Max13aPrefs.KEY_HISTORY_STATS)
    var manageExpanded by remember { mutableStateOf(false) }
    // §chantier H : variante candidate en aperçu, pas encore appliquée.
    var candidateStyle by remember { mutableStateOf<String?>(null) }
    var visibleLimit by remember { mutableIntStateOf(HISTORY_PAGE_STEP) }
    // §14-I : beauté historique — défaut reprendre (en-tête compact,
    // filtres en feuille, dates collantes), params famille history.
    val historyParams = dev.endlesssea.app.ui.config.LocalUiConfig.current
        .params["history"].orEmpty()
    val beautyVariant = EsBeautyLogic.beautyVariant(
        "history", null, historyParams,
    )
    val headerMode = EsBeautyLogic.headerMode(
        historyParams,
        if (beautyVariant == "dense") EsHeaderMode.FIXED_COMPACT
        else EsHeaderMode.COLLAPSING,
    )
    var showFilterSheet by remember { mutableStateOf(false) }
    val historyListState = rememberLazyListState()
    val headerCollapsed by remember(headerMode) {
        derivedStateOf {
            EsBeautyLogic.headerCollapsed(
                headerMode,
                historyListState.firstVisibleItemIndex,
                historyListState.firstVisibleItemScrollOffset,
            )
        }
    }

    LaunchedEffect(query, statusFilter, groupMode, sourceFilter, sortMode, focusMode) {
        visibleLimit = HISTORY_PAGE_STEP
    }

    val filteredItems = remember(
        entries, titles, posters, query, statusFilter, groupMode, sourceFilter,
        sortMode, focusMode,
    ) {
        val sourceFiltered = if (sourceFilter == null) {
            entries
        } else {
            entries.filter { viewModel.sourceOf(it.mediaId) == sourceFilter }
        }
        val statusFiltered = sourceFiltered.filter { entry ->
            when (statusFilter) {
                HistoryStatusFilter.ALL -> true
                HistoryStatusFilter.IN_PROGRESS -> !entry.watched
                HistoryStatusFilter.COMPLETED -> entry.watched
            }
        }
        val mapped = if (groupMode == HistoryGroupMode.BY_SERIES) {
            statusFiltered
                .groupBy { it.mediaId.ifBlank { it.episodeId } }
                .values
                .mapNotNull { group ->
                    val latest = group.maxByOrNull { it.updatedAt } ?: return@mapNotNull null
                    val seriesTitle = titles[latest.mediaId] ?: "Vidéo locale"
                    val watchedTotal = group.count { it.watched }
                    HistoryDisplayItem(
                        key = "series:${latest.mediaId.ifBlank { latest.episodeId }}",
                        primaryEntry = latest,
                        title = seriesTitle,
                        episodeLabel = latest.episodeId.substringAfterLast('/'),
                        poster = posters[latest.mediaId],
                        timeLabel = formatRelativeClock(latest.updatedAt),
                        dateBucket = bucketForTimestamp(latest.updatedAt),
                        episodeCount = group.size,
                        watchedCount = watchedTotal,
                    )
                }
                .sortedByDescending { it.primaryEntry.updatedAt }
        } else {
            statusFiltered
                .sortedByDescending { it.updatedAt }
                .map { entry ->
                    val seriesTitle = titles[entry.mediaId] ?: "Vidéo locale"
                    HistoryDisplayItem(
                        key = entry.episodeId,
                        primaryEntry = entry,
                        title = seriesTitle,
                        episodeLabel = entry.episodeId.substringAfterLast('/'),
                        poster = posters[entry.mediaId],
                        timeLabel = formatRelativeClock(entry.updatedAt),
                        dateBucket = bucketForTimestamp(entry.updatedAt),
                    )
                }
        }
        val searched = if (query.isBlank()) {
            mapped
        } else {
            // Recherche locale tolérante (accents/multi-mots), comme la
            // bibliothèque, au lieu d'un contains sensible aux accents.
            mapped.filter { item ->
                dev.endlesssea.app.ui.common.TextSearch.matches(
                    query, item.title, item.episodeLabel,
                )
            }
        }
        // §max13-A : focus + tri (logique pure). En mode série, le focus
        // juge l'épisode le plus récent de la série (dit dans le rapport).
        fun logicEntry(item: HistoryDisplayItem) = HistoryLogic.Entry(
            episodeId = item.key,
            mediaId = item.primaryEntry.mediaId,
            title = item.title,
            positionMs = item.primaryEntry.positionMs,
            durationMs = item.primaryEntry.durationMs,
            watched = item.primaryEntry.watched,
            updatedAtMs = item.primaryEntry.updatedAt,
        )
        val focusedKeys = HistoryLogic.focus(searched.map(::logicEntry), focusMode)
            .map { it.episodeId }.toSet()
        val focused = searched.filter { it.key in focusedKeys }
        if (sortMode == HistoryLogic.Sort.RECENT) focused else {
            val order = HistoryLogic.sort(focused.map(::logicEntry), sortMode)
                .map { it.episodeId }
            val byKey = focused.associateBy { it.key }
            order.mapNotNull { byKey[it] }
        }
    }

    val visibleItems = remember(filteredItems, visibleLimit) {
        filteredItems.take(visibleLimit)
    }
    val remainingCount = (filteredItems.size - visibleItems.size).coerceAtLeast(0)
    val inProgressCount = remember(entries) { entries.count { !it.watched && it.positionMs > 0L } }
    val completedCount = remember(entries) { entries.count { it.watched } }

    // Sources présentes (filtre feuille) : calculé avant l'en-tête.
    val historySources = remember(entries) {
        entries.map { viewModel.sourceOf(it.mediaId) }.distinct().sorted()
    }
    var visibleHistorySources by remember(historySources.size, historySources.firstOrNull()) {
        mutableStateOf(minOf(8, historySources.size))
    }
    Column(Modifier.fillMaxSize()) {
        // §14-I : en-tête unique compact, champ « Filtrer », une rangée
        // de filtres + feuille (avant : ~230 dp fixes, 3 rangées, « │ »).
        EsScreenHeader(
            title = "Historique",
            subtitle = "${entries.size} " + t("entrée(s)") +
                " · $inProgressCount " + t("en cours") +
                " · $completedCount " + t("terminé(s)"),
            mode = headerMode,
            collapsed = headerCollapsed,
            onBack = onBack,
            actions = {
                FilledTonalButton(
                    onClick = { manageExpanded = !manageExpanded },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("history_manage_toggle"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        t(if (manageExpanded) "Masquer" else "Gérer"),
                        maxLines = 1, softWrap = false,
                    )
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = EsSpace.LG.dp),
            verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) {
            EsLocalFilterField(
                value = searchInput,
                onValueChange = { searchInput = it },
                scope = t("votre historique"),
                testTag = "history_search_input",
                clearTestTag = "history_search_clear",
            )
            EsFilterBar(
                activeCount = EsBeautyLogic.activeFilterCount(
                    statusFilter != HistoryStatusFilter.ALL,
                    groupMode != HistoryGroupMode.BY_EPISODE,
                    sortMode != HistoryLogic.Sort.RECENT,
                    focusMode != HistoryLogic.Focus.ALL,
                    sourceFilter != null,
                ),
                onOpenFilters = { showFilterSheet = true },
                filtersTestTag = "history_filters_button",
            ) {
                HistoryStatusFilter.entries.forEach { st ->
                    EsChoiceChip(
                        label = st.label,
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        modifier = Modifier.testTag(
                            "history_status_${st.name.lowercase()}",
                        ),
                    )
                }
                EsChoiceChip(
                    label = "Sélection",
                    selected = selectionMode,
                    onClick = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedEpisodeIds = emptySet()
                    },
                    modifier = Modifier.testTag("history_selection_toggle"),
                )
                if (selectionMode && selectedEpisodeIds.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            pendingSnapshot = entries.filter {
                                it.episodeId in selectedEpisodeIds
                            }
                            pending = "Supprimer les entrées sélectionnées ?" to {
                                selectedEpisodeIds.forEach { viewModel.deleteEpisode(it) }
                                selectedEpisodeIds = emptySet()
                                selectionMode = false
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("history_delete_selected"),
                    ) {
                        Text(
                            t("Supprimer") + " (${selectedEpisodeIds.size})",
                            maxLines = 1,
                        )
                    }
                }
            }
            undoSnapshot?.let { (snapshot, deletedAt) ->
                if (HistoryLogic.undoStillValid(deletedAt, System.currentTimeMillis())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            t("Suppression effectuée") + " (${snapshot.size})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                viewModel.restoreEntries(snapshot)
                                undoSnapshot = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("history_undo_delete"),
                        ) { Text(t("Annuler")) }
                        TextButton(
                            onClick = { undoSnapshot = null },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(t("OK"))
                        }
                    }
                }
            }
            exportMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (showFilterSheet) {
            EsFilterSheet(
                onDismiss = { showFilterSheet = false },
                onReset = {
                    statusFilter = HistoryStatusFilter.ALL
                    groupMode = HistoryGroupMode.BY_EPISODE
                    sortMode = HistoryLogic.Sort.RECENT
                    focusMode = HistoryLogic.Focus.ALL
                    sourceFilter = null
                },
            ) {
                EsFilterGroup(t("Regrouper")) {
                    HistoryGroupMode.entries.forEach { mode ->
                        EsChoiceChip(
                            label = mode.label,
                            selected = groupMode == mode,
                            onClick = { groupMode = mode },
                            modifier = Modifier.testTag(
                                "history_group_${mode.name.lowercase()}",
                            ),
                        )
                    }
                }
                EsFilterGroup(t("Statut")) {
                    HistoryStatusFilter.entries.forEach { st ->
                        EsChoiceChip(
                            label = st.label,
                            selected = statusFilter == st,
                            onClick = { statusFilter = st },
                        )
                    }
                }
                EsFilterGroup(t("Trier")) {
                    HistoryLogic.Sort.entries.forEach { mode ->
                        EsChoiceChip(
                            label = mode.labelFr,
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            modifier = Modifier.testTag(
                                "history_sort_${mode.name.lowercase()}",
                            ),
                        )
                    }
                }
                EsFilterGroup(t("Focus")) {
                    HistoryLogic.Focus.entries.forEach { mode ->
                        EsChoiceChip(
                            label = mode.labelFr,
                            selected = focusMode == mode,
                            onClick = { focusMode = mode },
                            modifier = Modifier.testTag(
                                "history_focus_${mode.name.lowercase()}",
                            ),
                        )
                    }
                }
                if (historySources.size > 1) {
                    EsFilterGroup(t("Source")) {
                        EsChoiceChip(
                            label = "Toutes sources",
                            selected = sourceFilter == null,
                            onClick = { sourceFilter = null },
                        )
                        historySources.take(visibleHistorySources).forEach { source ->
                            EsChoiceChip(
                                label = source,
                                selected = sourceFilter == source,
                                onClick = { sourceFilter = source },
                                modifier = Modifier.testTag("history_source_$source"),
                            )
                        }
                        if (visibleHistorySources < historySources.size) {
                            EsChoiceChip(
                                label = t("Plus") +
                                    " (${historySources.size - visibleHistorySources})",
                                selected = false,
                                onClick = {
                                    visibleHistorySources =
                                        (visibleHistorySources + 8)
                                            .coerceAtMost(historySources.size)
                                },
                                modifier = Modifier.testTag("history_sources_show_more"),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // §styles-historique : l'ecart entre fiches est un reglage global ;
        // l'historique l'ignorait et gardait 10 dp en dur.
        val historyGap by UiTuning.cardGap.collectAsStateWithLifecycle()
        LazyColumn(
            Modifier.weight(1f),
            state = historyListState,
            contentPadding = PaddingValues(
                start = EsSpace.LG.dp, end = EsSpace.LG.dp,
                top = 2.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(
                if (beautyVariant == "dense") 4.dp else historyGap.dp,
            ),
        ) {
            if ((historyStatsOn || beautyVariant == "journal") &&
                beautyVariant != "dense" && beautyVariant != "calme" &&
                entries.isNotEmpty()
            ) {
                item(key = "history_max13a_stats") {
                    val stats = remember(entries, titles) {
                        val zone = java.time.ZoneId.systemDefault()
                        val offset = zone.rules.getOffset(java.time.Instant.now())
                            .totalSeconds * 1000L
                        HistoryLogic.stats(
                            entries.map { e ->
                                HistoryLogic.Entry(
                                    episodeId = e.episodeId,
                                    mediaId = e.mediaId,
                                    title = titles[e.mediaId] ?: e.mediaId,
                                    positionMs = e.positionMs,
                                    durationMs = e.durationMs,
                                    watched = e.watched,
                                    updatedAtMs = e.updatedAt,
                                )
                            },
                            zoneOffsetMs = offset,
                        )
                    }
                    HistoryStatsCard(stats)
                }
            }
            if (historyInsightsEnabled && beautyVariant != "dense" &&
                beautyVariant != "calme" && entries.isNotEmpty()
            ) {
                item(key = "history_streak") {
                    val streak = remember(entries) {
                        val zone = java.time.ZoneId.systemDefault()
                        val offset = zone.rules.getOffset(java.time.Instant.now())
                            .totalSeconds * 1000L
                        dev.endlesssea.app.transposable.HistoryInsights.streak(
                            events = entries.map {
                                dev.endlesssea.app.transposable.HistoryEvent(
                                    mediaId = it.mediaId,
                                    title = titles[it.mediaId] ?: it.mediaId,
                                    watchedAtMs = it.updatedAt,
                                    finished = it.watched,
                                )
                            },
                            nowMs = System.currentTimeMillis(),
                            zoneOffsetMs = offset,
                        )
                    }
                    EsTonalCard(
                        modifier = Modifier.fillMaxWidth().testTag("history_streak_card"),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                t("Série de visionnage"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "${streak.currentDays} " + t("jour(s) de suite") +
                                    " · " + t("record") + " ${streak.longestDays}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                streak.last7Days.forEach { active ->
                                    Surface(
                                        shape = androidx.compose.foundation.shape.CircleShape,
                                        color = if (active) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        modifier = Modifier.size(14.dp),
                                    ) {}
                                }
                            }
                        }
                    }
                }
            }
            item(key = "history_management_panel") {
                androidx.compose.animation.AnimatedVisibility(visible = manageExpanded) {
                    EsTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // §chantier H : variantes générées depuis le
                            // registre `history`; toucher = aperçu dédié
                            // (vraie carte, données factices), appliquer
                            // seulement via le bouton — avant/après visible.
                            Text(
                                t("Cartes d'historique"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(
                                Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                dev.endlesssea.app.ui.styles.StyleFamilies.HISTORY.styles.forEach { style ->
                                    val shown = candidateStyle ?: cardStyle
                                    FilterChip(
                                        selected = shown == style.id,
                                        onClick = {
                                            candidateStyle =
                                                if (style.id == cardStyle) null else style.id
                                        },
                                        modifier = Modifier.testTag("history_style_${style.id}"),
                                        label = {
                                            Text(
                                                t(style.label) + when {
                                                    style.id == cardStyle -> " · " + t("actuel")
                                                    style.id == dev.endlesssea.app.ui.styles.StyleFamilies.HISTORY.defaultId ->
                                                        " · " + t("défaut")
                                                    else -> ""
                                                },
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        },
                                    )
                                }
                            }
                            val previewStyle = candidateStyle ?: cardStyle
                            dev.endlesssea.app.ui.components.HistoryCardPreview(
                                variantId = previewStyle,
                                cardWidthDp = null,
                            )
                            Text(
                                t("Aperçu") + " : " +
                                    t(
                                        dev.endlesssea.app.ui.styles.StyleFamilies.HISTORY
                                            .definition(previewStyle).label,
                                    ) +
                                    if (candidateStyle != null) {
                                        " (" + t("pas encore appliqué") + ")"
                                    } else {
                                        " (" + t("actuel") + ")"
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (candidateStyle != null) {
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.setCardStyle(candidateStyle!!)
                                        candidateStyle = null
                                    },
                                    modifier = Modifier.testTag("history_style_apply"),
                                ) { Text(t("Appliquer cette carte")) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t("Enregistrer l'historique"), modifier = Modifier.weight(1f))
                                Switch(
                                    checked = record,
                                    onCheckedChange = viewModel::setRecord,
                                    modifier = Modifier.testTag("history_record_switch"),
                                )
                            }
                            Max13aToggle(
                                "Statistiques d'historique",
                                "Temps regardé, jours actifs et titre le plus présent, en local.",
                                historyStatsOn, setHistoryStatsOn,
                                "max13a_history_stats_toggle",
                            )
                            MaterialPickerSection()
                            Text(
                                t("Effacer l'historique ne supprime ni les vidéos ni le suivi envoyé aux trackers."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = { pendingSnapshot = entries; pending = "Tout effacer ?" to { viewModel.clear("all") } },
                                    modifier = Modifier.testTag("history_clear_all"),
                                ) { Text(t("Tout effacer")) }
                                OutlinedButton(
                                    onClick = { pendingSnapshot = entries.filter { it.watched }; pending = "Effacer les épisodes marqués vus ou lus à 95 % ?" to { viewModel.clear("completed") } },
                                ) { Text(t("Effacer les vus")) }
                                OutlinedButton(
                                    onClick = {
                                        exportLauncher.launch("endlesssea_historique.json")
                                    },
                                    modifier = Modifier.testTag("history_export"),
                                ) { Text(t("Exporter")) }
                                OutlinedButton(
                                    onClick = {
                                        importLauncher.launch(
                                            arrayOf("application/json", "text/plain"),
                                        )
                                    },
                                    modifier = Modifier.testTag("history_import"),
                                ) { Text(t("Importer")) }
                                if (sourceFilter != null) {
                                    TextButton(
                                        onClick = {
                                            val source = sourceFilter!!
                                            pending =
                                                "Effacer l'historique de la source $source ?" to
                                                    { viewModel.deleteBySource(source) }
                                        },
                                    ) {
                                        Text(
                                            t("Effacer cette source"),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                listOf(7, 30, 90).forEach { days ->
                                    TextButton(onClick = { pending = "Effacer les entrées de plus de $days jours ?" to { viewModel.clear(days.toString()) } }) {
                                        Text("$days ${t("jours")}")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            loadError?.let { errorText ->
                item(key = "history_error") {
                    EsErrorBanner(message = errorText)
                }
            }

            if (filteredItems.isEmpty()) {
                item(key = "history_empty") {
                    EsEmptyBlock(
                        title = (
                            if (entries.isEmpty()) {
                                "Aucun historique pour le moment"
                            } else {
                                "Aucune entrée ne correspond aux filtres"
                            }
                        ),
                        message = (
                            if (entries.isEmpty()) {
                                "Les titres que vous regardez apparaîtront ici pour reprendre où vous vous étiez arrêté."
                            } else {
                                "Effacez la recherche et les filtres pour tout réafficher."
                            }
                        ),
                        icon = Icons.Default.History,
                        actionLabel = if (entries.isEmpty()) null else t("Réinitialiser les filtres"),
                        onAction = if (entries.isEmpty()) {
                            null
                        } else {
                            {
                                searchInput = ""
                                statusFilter = HistoryStatusFilter.ALL
                                sourceFilter = null
                                sortMode = HistoryLogic.Sort.RECENT
                                focusMode = HistoryLogic.Focus.ALL
                            }
                        },
                    )
                }
            }

            // §max13-A : les en-têtes de date n'ont de sens qu'en tri
            // chronologique ; les autres tris affichent une liste unique.
            val groupedByDate = if (sortMode == HistoryLogic.Sort.RECENT) {
                visibleItems.groupBy { it.dateBucket }
            } else {
                mapOf(HistoryDateBucket.TODAY to visibleItems)
            }
            HistoryDateBucket.entries.forEach { bucket ->
                val bucketItems = groupedByDate[bucket].orEmpty()
                if (bucketItems.isNotEmpty()) {
                    if (sortMode == HistoryLogic.Sort.RECENT) {
                        // §14-I : en-tête de date collant, lisible.
                        stickyHeader(key = "bucket_${bucket.name}") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                            ) {
                                Text(
                                    t(bucket.label),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp, vertical = 8.dp,
                                    ),
                                )
                            }
                        }
                    }
                    val bucketKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                        .stableLazyKeys(bucketItems.map { it.key }, prefix = bucket.name)
                    itemsIndexed(
                        bucketItems,
                        key = { index, _ -> bucketKeys[index] },
                    ) { _, item ->
                        val entry = item.primaryEntry
                        val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
                            if (value != SwipeToDismissBoxValue.Settled) {
                                pendingSnapshot = if (groupMode == HistoryGroupMode.BY_SERIES && entry.mediaId.isNotBlank()) {
                                    entries.filter { it.mediaId == entry.mediaId }
                                } else {
                                    entries.filter { it.episodeId == entry.episodeId }
                                }
                                pending = if (groupMode == HistoryGroupMode.BY_SERIES && entry.mediaId.isNotBlank()) {
                                    "Supprimer l'historique de cette série ?" to { viewModel.deleteMedia(entry.mediaId) }
                                } else {
                                    "Supprimer cette entrée ?" to { viewModel.deleteEpisode(entry.episodeId) }
                                }
                            }
                            false
                        })
                        SwipeToDismissBox(
                            modifier = if (dev.endlesssea.app.ui.motion.LocalAppMotion.current.enabled) Modifier.animateItem() else Modifier,
                            state = dismissState,
                            backgroundContent = {
                                Box(
                                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                                    contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = t("Supprimer"), tint = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            },
                        ) {
                            Column {
                                if (selectionMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = entry.episodeId in selectedEpisodeIds,
                                            onCheckedChange = {
                                                selectedEpisodeIds = HistoryLogic
                                                    .toggleSelection(
                                                        selectedEpisodeIds, entry.episodeId,
                                                    )
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("history_select_${entry.episodeId}"),
                                        )
                                        Text(
                                            item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            HistoryEntry(
                                style = cardStyle,
                                title = item.title,
                                episode = item.episodeLabel,
                                poster = item.poster,
                                positionMs = entry.positionMs,
                                durationMs = entry.durationMs,
                                progress = if (entry.durationMs > 0L) entry.positionMs.toFloat() / entry.durationMs else 0f,
                                watched = entry.watched,
                                timeLabel = item.timeLabel,
                                seriesSummary = if (groupMode == HistoryGroupMode.BY_SERIES) {
                                    "${item.episodeCount} ${t("épisode(s)")} · ${item.watchedCount} ${t("vu(s)")}"
                                } else null,
                                onOpen = if (entry.mediaId.isNotBlank() && !entry.mediaId.startsWith("local:")) {
                                    { onMediaClick(entry.mediaId) }
                                } else null,
                                onDelete = {
                                    pendingSnapshot = entries.filter { it.episodeId == entry.episodeId }
                                    pending = "Supprimer cette entrée ?" to { viewModel.deleteEpisode(entry.episodeId) }
                                },
                                onDeleteSeries = if (entry.mediaId.isNotBlank()) {
                                    {
                                        pendingSnapshot = entries.filter { it.mediaId == entry.mediaId }
                                        pending = "Supprimer l'historique de cette série ?" to { viewModel.deleteMedia(entry.mediaId) }
                                    }
                                } else null,
                            )
                            }
                        }
                    }
                }
            }

            if (remainingCount > 0) {
                item(key = "history_load_more") {
                    EsTonalCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "${visibleItems.size} / ${filteredItems.size} ${t("affichées")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { visibleLimit += HISTORY_PAGE_STEP },
                                    modifier = Modifier.testTag("history_show_more"),
                                ) { Text("+${minOf(HISTORY_PAGE_STEP, remainingCount)}") }
                                FilledTonalButton(
                                    onClick = { visibleLimit = filteredItems.size },
                                    modifier = Modifier.testTag("history_show_all"),
                                ) { Text(t("Tout")) }
                            }
                        }
                    }
                }
            }
        }
    }
    importPlan?.let { plan ->
        AlertDialog(
            onDismissRequest = { importPlan = null },
            title = { Text(t("Importer l'historique ?")) },
            text = {
                Text(
                    t(plan.summaryFr) + "\n" + t(
                        "Fusion seulement, dans le profil actif : rien d'existant n'est écrasé.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.importHistory(plan)
                        importMessage = plan.summaryFr
                        importPlan = null
                    },
                    enabled = plan.toInsert.isNotEmpty(),
                    modifier = Modifier.testTag("history_import_confirm"),
                ) { Text(t("Importer")) }
            },
            dismissButton = {
                TextButton(onClick = { importPlan = null }) { Text(t("Annuler")) }
            },
        )
    }
    importMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { importMessage = null },
            title = { Text(t("Historique")) },
            text = { Text(t(message)) },
            confirmButton = {
                TextButton(onClick = { importMessage = null }) { Text(t("OK")) }
            },
        )
    }

    pending?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(t(label)) },
            confirmButton = {
                TextButton(onClick = {
                    if (pendingSnapshot.isNotEmpty()) {
                        undoSnapshot = pendingSnapshot to System.currentTimeMillis()
                    }
                    action(); pending = null; pendingSnapshot = emptyList()
                }) { Text(t("Confirmer")) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null; pendingSnapshot = emptyList() }) {
                    Text(t("Annuler"))
                }
            },
        )
    }
}

/**
 * §chantier H — entrée d'historique rendue par la carte partagée
 * ([dev.endlesssea.app.ui.components.HistoryResumeCard]) selon la
 * variante déclarée du registre `history`: même rendu que l'accueil
 * et que les aperçus. Défaut `bootiful` = héros affiche actuel.
 * Reprendre = ouvrir la fiche (reprendre la lecture s'y fait),
 * retirer = supprimer l'entrée, « Toute la série » en action extra.
 */
@Composable
private fun HistoryEntry(
    style: String,
    title: String,
    episode: String,
    poster: String?,
    positionMs: Long,
    durationMs: Long,
    progress: Float,
    watched: Boolean,
    timeLabel: String,
    seriesSummary: String?,
    onOpen: (() -> Unit)?,
    onDelete: () -> Unit,
    onDeleteSeries: (() -> Unit)?,
) {
    val remainingMinutes =
        dev.endlesssea.app.ui.components.historyRemainingMinutes(positionMs, durationMs)
    dev.endlesssea.app.ui.components.HistoryResumeCard(
        variantId = style,
        data = dev.endlesssea.app.ui.components.HistoryCardData(
            title = title,
            episodeLabel = episode,
            posterUrl = poster,
            progress = progress,
            remainingLabel = when {
                watched || remainingMinutes == null -> ""
                remainingMinutes <= 1L -> t("moins d'une minute restante")
                else -> "$remainingMinutes " + t("min restantes")
            },
            positionLabel = dev.endlesssea.app.ui.player.themes.fmtTime(positionMs) +
                " / " + dev.endlesssea.app.ui.player.themes.fmtTime(durationMs),
            watched = watched,
            timeLabel = timeLabel,
            seriesSummary = seriesSummary,
        ),
        onOpen = onOpen,
        onResume = onOpen,
        resumeLabel = "Ouvrir",
        onRemove = onDelete,
        removeLabel = "Supprimer",
        extraActions = {
            if (onDeleteSeries != null) {
                TextButton(onClick = onDeleteSeries) { Text(t("Toute la série")) }
            }
        },
    )
}
