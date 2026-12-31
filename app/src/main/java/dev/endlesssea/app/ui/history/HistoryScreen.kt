package dev.endlesssea.app.ui.history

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.flatMapLatest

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
                    android.util.Log.e("HistoryViewModel", "Impossible de charger l’historique", error)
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
    fun setCardStyle(v: String) = prefs.setHistoryCardStyle(v)
    val cardStyle = prefs.historyCardStyle
    fun deleteEpisode(id: String) = safeLaunch { dao.deleteEpisode(prefs.activeProfileId.value, id) }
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

private fun formatRelativeClock(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val instant = java.time.Instant.ofEpochMilli(timestampMs).atZone(java.time.ZoneId.systemDefault())
    return instant.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM · HH:mm"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onMediaClick: (String) -> Unit = {},
    viewModel: HistoryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsState()
    val titles by viewModel.titles.collectAsState()
    val posters by viewModel.posters.collectAsState()
    val cardStyle by viewModel.cardStyle.collectAsState()
    val loadError by viewModel.loadError.collectAsState()
    val record by viewModel.recordHistory.collectAsState()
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
    var groupMode by remember { mutableStateOf(HistoryGroupMode.BY_EPISODE) }
    var manageExpanded by remember { mutableStateOf(false) }
    var visibleLimit by remember { mutableIntStateOf(HISTORY_PAGE_STEP) }

    LaunchedEffect(query, statusFilter, groupMode) {
        visibleLimit = HISTORY_PAGE_STEP
    }

    val filteredItems = remember(entries, titles, posters, query, statusFilter, groupMode) {
        val statusFiltered = entries.filter { entry ->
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
        if (query.isBlank()) {
            mapped
        } else {
            val q = query.lowercase()
            mapped.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.episodeLabel.lowercase().contains(q)
            }
        }
    }

    val visibleItems = remember(filteredItems, visibleLimit) {
        filteredItems.take(visibleLimit)
    }
    val remainingCount = (filteredItems.size - visibleItems.size).coerceAtLeast(0)
    val inProgressCount = remember(entries) { entries.count { !it.watched } }

    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("history_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "${t("Historique")} (${entries.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "$inProgressCount ${t("en cours")} · ${entries.size - inProgressCount} ${t("terminé(s)")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = { manageExpanded = !manageExpanded },
                    modifier = Modifier.testTag("history_manage_toggle"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        t(if (manageExpanded) "Masquer" else "Gérer"),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
                placeholder = { Text(t("Rechercher un titre ou épisode dans l'historique…")) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchInput.isNotEmpty()) {
                        IconButton(
                            onClick = { searchInput = "" },
                            modifier = Modifier.size(48.dp).testTag("history_search_clear"),
                        ) {
                            Icon(Icons.Default.Close, contentDescription = t("Effacer"))
                        }
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistoryGroupMode.entries.forEach { mode ->
                    FilterChip(
                        selected = groupMode == mode,
                        onClick = { groupMode = mode },
                        modifier = Modifier.testTag("history_group_${mode.name.lowercase()}"),
                        label = { Text(t(mode.label), maxLines = 1, softWrap = false) },
                    )
                }
                Text("│", color = MaterialTheme.colorScheme.outline)
                HistoryStatusFilter.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        modifier = Modifier.testTag("history_status_${st.name.lowercase()}"),
                        label = { Text(t(st.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // §styles-historique : l'ecart entre fiches est un reglage global ;
        // l'historique l'ignorait et gardait 10 dp en dur.
        val historyGap by UiTuning.cardGap.collectAsState()
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(historyGap.dp),
        ) {
            item(key = "history_management_panel") {
                androidx.compose.animation.AnimatedVisibility(visible = manageExpanded) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf("regular" to "Classique", "frosted" to "Verre", "bootiful" to "Affiche").forEach { (id, label) ->
                                    FilterChip(
                                        selected = cardStyle == id,
                                        onClick = { viewModel.setCardStyle(id) },
                                        modifier = Modifier.testTag("history_style_$id"),
                                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t("Enregistrer l'historique"), modifier = Modifier.weight(1f))
                                Switch(
                                    checked = record,
                                    onCheckedChange = viewModel::setRecord,
                                    modifier = Modifier.testTag("history_record_switch"),
                                )
                            }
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
                                    onClick = { pending = "Tout effacer ?" to { viewModel.clear("all") } },
                                    modifier = Modifier.testTag("history_clear_all"),
                                ) { Text(t("Tout effacer")) }
                                OutlinedButton(
                                    onClick = { pending = "Effacer les épisodes marqués vus ou lus à 95 % ?" to { viewModel.clear("completed") } },
                                ) { Text(t("Effacer les vus")) }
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
                    dev.endlesssea.app.ui.components.EsErrorCard(message = errorText)
                }
            }

            if (filteredItems.isEmpty()) {
                item(key = "history_empty") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(24.dp),
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                t(if (entries.isEmpty()) "Aucun historique pour le moment" else "Aucune entrée ne correspond aux filtres"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            val groupedByDate = visibleItems.groupBy { it.dateBucket }
            HistoryDateBucket.entries.forEach { bucket ->
                val bucketItems = groupedByDate[bucket].orEmpty()
                if (bucketItems.isNotEmpty()) {
                    item(key = "bucket_${bucket.name}") {
                        Text(
                            t(bucket.label).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    items(bucketItems, key = { it.key }) { item ->
                        val entry = item.primaryEntry
                        val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
                            if (value != SwipeToDismissBoxValue.Settled) {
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
                            HistoryEntryCard(
                                style = cardStyle,
                                title = item.title,
                                episode = item.episodeLabel,
                                poster = item.poster,
                                position = dev.endlesssea.app.ui.player.themes.fmtTime(entry.positionMs),
                                duration = dev.endlesssea.app.ui.player.themes.fmtTime(entry.durationMs),
                                progress = if (entry.durationMs > 0L) entry.positionMs.toFloat() / entry.durationMs else 0f,
                                watched = entry.watched,
                                timeLabel = item.timeLabel,
                                seriesSummary = if (groupMode == HistoryGroupMode.BY_SERIES) {
                                    "${item.episodeCount} ${t("épisode(s)")} · ${item.watchedCount} ${t("vu(s)")}"
                                } else null,
                                onOpen = if (entry.mediaId.isNotBlank() && !entry.mediaId.startsWith("local:")) {
                                    { onMediaClick(entry.mediaId) }
                                } else null,
                                onDelete = { pending = "Supprimer cette entrée ?" to { viewModel.deleteEpisode(entry.episodeId) } },
                                onDeleteSeries = if (entry.mediaId.isNotBlank()) {
                                    { pending = "Supprimer l'historique de cette série ?" to { viewModel.deleteMedia(entry.mediaId) } }
                                } else null,
                            )
                        }
                    }
                }
            }

            if (remainingCount > 0) {
                item(key = "history_load_more") {
                    GlassCard(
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
    pending?.let { (label, action) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(t(label)) },
            confirmButton = { TextButton(onClick = { action(); pending = null }) { Text(t("Confirmer")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(t("Annuler")) } },
        )
    }
}

/**
 * Coque d'une carte d'historique.
 *
 * §styles-historique : « Classique » doit etre sobre et plat — une surface
 * pleine, sans verre ni transparence. Les deux autres styles passent par le
 * verre commun. Auparavant les trois empruntaient `GlassCard`, ce qui rendait
 * le choix « Classique » / « Verre depoli » purement decoratif dans les
 * reglages, sans aucun effet a l'ecran.
 */
@Composable
private fun HistoryShell(
    modifier: Modifier = Modifier,
    glass: Boolean,
    cornerRadius: androidx.compose.ui.unit.Dp,
    contentPadding: PaddingValues,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    if (glass) {
        GlassCard(modifier = modifier, cornerRadius = cornerRadius, contentPadding = contentPadding, content = content)
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(cornerRadius),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            tonalElevation = 0.dp,
        ) {
            Box(Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
internal fun HistoryEntryCard(
    style: String,
    title: String,
    episode: String,
    poster: String?,
    position: String,
    duration: String,
    progress: Float,
    watched: Boolean,
    timeLabel: String,
    seriesSummary: String?,
    onOpen: (() -> Unit)?,
    onDelete: () -> Unit,
    onDeleteSeries: (() -> Unit)?,
    showActions: Boolean = true,
) {
    // §styles-historique : les trois styles proposes dans les reglages
    // rendaient exactement la meme carte pour « Classique » et « Verre
    // depoli » — seul « Affiche immersive » changeait quelque chose. Le nom
    // existait, le changement non. Chacun a desormais sa propre mise en page,
    // et toutes suivent l'echelle generale des cartes.
    val bootiful = style == "bootiful"
    val frosted = style == "frosted"
    val scale by UiTuning.cardScale.collectAsState()
    val shape = RoundedCornerShape(16.dp)
    val pct = (progress * 100f).toInt().coerceIn(0, 100)
    val heroHeight = (148f * scale).dp
    val thumbWidth = (46f * scale).dp
    val thumbHeight = (66f * scale).dp
    val clickable = if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier

    HistoryShell(
        modifier = Modifier.fillMaxWidth().then(clickable),
        glass = bootiful || frosted,
        cornerRadius = if (bootiful) 20.dp else 18.dp,
        contentPadding = PaddingValues(if (bootiful) 10.dp else 12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (bootiful) {
                Box(
                    Modifier.fillMaxWidth().height(heroHeight)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    if (!poster.isNullOrBlank()) {
                        SafeAsyncImage(
                            url = poster,
                            contentDescription = title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.align(Alignment.Center).size(42.dp),
                        )
                    }
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = if (watched) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    ) {
                        Text(
                            if (watched) t("Vu") else "$pct%",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (watched) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp).background(MaterialTheme.colorScheme.primary),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!bootiful) {
                    Box(
                        Modifier.size(width = thumbWidth, height = thumbHeight)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!poster.isNullOrBlank()) {
                            SafeAsyncImage(
                                url = poster,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (watched) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    t("Vu"),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    Text(episode, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!seriesSummary.isNullOrBlank()) {
                        Text(seriesSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Text(
                        listOfNotNull("$position / $duration ($pct%)", timeLabel.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (!bootiful && progress > 0f) {
                        Box(
                            Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
                        }
                    }
                }
            }
            if (showActions) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDelete) { Text(t("Supprimer")) }
                    if (onDeleteSeries != null) TextButton(onClick = onDeleteSeries) { Text(t("Toute la série")) }
                    if (onOpen != null) FilledTonalButton(onClick = onOpen) { Text(t("Reprendre")) }
                }
            }
        }
    }
}
