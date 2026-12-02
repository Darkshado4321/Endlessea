package dev.endlesssea.app.ui.history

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
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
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
        viewModelScope.launch {
            dao.observeAll()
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
    fun deleteEpisode(id: String) = viewModelScope.launch { dao.deleteEpisode(id) }
    fun deleteMedia(id: String) = viewModelScope.launch { dao.deleteMedia(id) }
    fun clear(action: String) = viewModelScope.launch {
        when (action) {
            "all" -> dao.deleteAll()
            "completed" -> dao.deleteCompleted()
            else -> action.toLongOrNull()?.takeIf { it in listOf(7L, 30L, 90L) }?.let {
                dao.deleteOlderThan(System.currentTimeMillis() - it * 86_400_000L)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, viewModel: HistoryViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val entries by viewModel.entries.collectAsState()
    val titles by viewModel.titles.collectAsState()
    val posters by viewModel.posters.collectAsState()
    val cardStyle by viewModel.cardStyle.collectAsState()
    val loadError by viewModel.loadError.collectAsState()
    val record by viewModel.recordHistory.collectAsState()
    var pending by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("history_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Text(
                    "${t("Historique")} (${entries.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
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
                        loadError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
            if (entries.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(24.dp),
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(t("Aucun historique pour le moment"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        items(entries, key = { it.episodeId }) { entry ->
            val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
                if (value != SwipeToDismissBoxValue.Settled) {
                    pending = "Supprimer cette entrée ?" to { viewModel.deleteEpisode(entry.episodeId) }
                }
                false
            })
            SwipeToDismissBox(
                modifier = if (dev.endlesssea.app.ui.motion.LocalAppMotion.current.enabled) Modifier.animateItem() else Modifier,
                state = dismissState, backgroundContent = {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
                    contentAlignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = MaterialTheme.colorScheme.onErrorContainer)
                }
            }) {
                HistoryEntry(
                    style = cardStyle,
                    title = titles[entry.mediaId] ?: "Vidéo locale",
                    episode = entry.episodeId.substringAfterLast('/'),
                    poster = posters[entry.mediaId],
                    position = dev.endlesssea.app.ui.player.themes.fmtTime(entry.positionMs),
                    duration = dev.endlesssea.app.ui.player.themes.fmtTime(entry.durationMs),
                    progress = if (entry.durationMs > 0L) entry.positionMs.toFloat() / entry.durationMs else 0f,
                    onDelete = { pending = "Supprimer cette entrée ?" to { viewModel.deleteEpisode(entry.episodeId) } },
                    onDeleteSeries = if (entry.mediaId.isNotBlank()) {
                        { pending = "Supprimer l'historique de cette série ?" to { viewModel.deleteMedia(entry.mediaId) } }
                    } else null,
                )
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

@Composable
private fun HistoryEntry(
    style: String,
    title: String,
    episode: String,
    poster: String?,
    position: String,
    duration: String,
    progress: Float,
    onDelete: () -> Unit,
    onDeleteSeries: (() -> Unit)?,
) {
    val bootiful = style == "bootiful"
    val shape = RoundedCornerShape(16.dp)
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = if (bootiful) 20.dp else 18.dp,
        contentPadding = PaddingValues(if (bootiful) 10.dp else 12.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (bootiful) {
                Box(
                    Modifier.fillMaxWidth().height(148.dp)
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
                    }
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp).background(MaterialTheme.colorScheme.primary),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!bootiful && !poster.isNullOrBlank()) {
                    SafeAsyncImage(
                        url = poster,
                        contentDescription = title,
                        modifier = Modifier.size(width = 46.dp, height = 66.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(episode, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$position / $duration", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDelete) { Text(t("Supprimer")) }
                if (onDeleteSeries != null) TextButton(onClick = onDeleteSeries) { Text(t("Toute la série")) }
            }
        }
    }
}
