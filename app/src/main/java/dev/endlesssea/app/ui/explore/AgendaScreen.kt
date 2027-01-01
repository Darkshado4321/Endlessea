package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.ui.common.safeLaunch

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.tracking.AiringSlot
import dev.endlesssea.app.tracking.NewsArticle
import dev.endlesssea.app.tracking.TrackerHubClient
import dev.endlesssea.app.tracking.TrackerRepository
import dev.endlesssea.app.tracking.formatAiringHour
import dev.endlesssea.app.tracking.groupSchedule
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsErrorBanner
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSkeletonList
import dev.endlesssea.app.ui.components.EsSpace
import dev.endlesssea.app.ui.components.EsTonalCard
import dev.endlesssea.app.i18n.t
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AgendaUiState(
    val loading: Boolean = false,
    val library: List<AiringSlot> = emptyList(),
    val week: List<AiringSlot> = emptyList(),
    val news: List<NewsArticle> = emptyList(),
    val error: String? = null,
    /** §balayage-I : échec des actualités, distinct du programme. */
    val newsError: String? = null,
    val loaded: Boolean = false,
)

@HiltViewModel
class AgendaViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    http: okhttp3.OkHttpClient,
    private val trackers: TrackerRepository,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
) : ViewModel() {
    private val client = TrackerHubClient(http)
    val connected: StateFlow<Boolean> = trackers.accounts
        .map { accounts -> accounts.any { it.enabled && it.userName.isNotBlank() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val scheduleToken: StateFlow<String> = prefs.animeScheduleToken
    val notifyAiring: StateFlow<Boolean> = prefs.airingNotifications
    private val _state = MutableStateFlow(AgendaUiState())
    val state: StateFlow<AgendaUiState> = _state

    fun setScheduleToken(value: String) {
        prefs.setAnimeScheduleToken(value)
        _state.value = _state.value.copy(loaded = false, loading = false)
        load()
    }

    fun setNotifyAiring(enabled: Boolean) {
        prefs.setAiringNotifications(enabled)
        if (!enabled) dev.endlesssea.app.airing.AiringAlerts.cancel(context)
        else if (_state.value.loaded) arm(_state.value.library, _state.value.week)
    }

    fun load() {
        if (_state.value.loading) return
        // §chantier-M : programme/actualités = services publics. Hors
        // ligne, état vide clair immédiat, aucun appel imposé.
        val availability = dev.endlesssea.app.net.MobileData.availability(context)
        if (!availability.allowsAutomaticPublicCall) {
            _state.value = _state.value.copy(
                loading = false,
                loaded = true,
                error = availability.emptyStateMessage(),
                newsError = null,
            )
            return
        }
        safeLaunch {
            _state.value = _state.value.copy(loading = true, error = null)
            val accounts = trackers.accounts.first()
            val active = accounts.filter { it.enabled && it.userName.isNotBlank() }
            val anilist = active.firstOrNull { it.service == "ANILIST" }?.accessToken
            val mal = active.firstOrNull { it.service == "MAL" }?.accessToken
            val tmdb = active.firstOrNull { it.service == "TMDB" }?.accessToken
            val schedule = runCatching {
                client.weekAndLibrary(anilist, mal, tmdbKey = tmdb, scheduleToken = prefs.animeScheduleToken.value)
            }
            val articles = runCatching { client.news() }
            // §balayage-I : annulation propagée, échecs programme et
            // actualités distingués (avant : actualités vides muettes).
            schedule.exceptionOrNull()
                ?.takeIf { it is kotlinx.coroutines.CancellationException }?.let { throw it }
            articles.exceptionOrNull()
                ?.takeIf { it is kotlinx.coroutines.CancellationException }?.let { throw it }
            val (library, week) = schedule.getOrElse { emptyList<AiringSlot>() to emptyList() }
            if (prefs.airingNotifications.value) arm(library, week)
            _state.value = AgendaUiState(
                library = library,
                week = week,
                news = articles.getOrDefault(emptyList()),
                error = schedule.exceptionOrNull()?.let {
                    "Programme indisponible. " +
                        dev.endlesssea.core.net.OfflinePolicy.humanMessage(it)
                },
                newsError = articles.exceptionOrNull()?.let {
                    "Actualités indisponibles. " +
                        dev.endlesssea.core.net.OfflinePolicy.humanMessage(it)
                },
                loaded = true,
            )
        }
    }

    private fun arm(library: List<AiringSlot>, week: List<AiringSlot>) {
        dev.endlesssea.app.airing.AiringAlerts.schedule(context, library + week.filter { it.fromLibrary })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    initialTab: String = "programme",
    onBack: () -> Unit,
    onSearch: (String) -> Unit = {},
    viewModel: AgendaViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(initialTab) }
    var mine = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var kind = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("all") }
    var article by remember { mutableStateOf<NewsArticle?>(null) }
    var activeWeekAnchor by remember { mutableStateOf(LocalDate.now()) }
    var activeMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var calendarMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("week") }
    LaunchedEffect(Unit) { if (!state.loaded) viewModel.load() }
    article?.let { chosen ->
        dev.endlesssea.app.ui.details.InAppWebSheet(chosen.title, chosen.url, chosen.summary) { article = null }
    }
    var showFilterSheet by remember { mutableStateOf(false) }
    val agendaParams = dev.endlesssea.app.ui.config.LocalUiConfig.current
        .params["explore"].orEmpty()
    Column(Modifier.fillMaxSize()) {
        EsScreenHeader(
            title = "Calendrier",
            subtitle = "Dates réelles, sans compte obligatoire",
            mode = EsBeautyLogic.headerMode(agendaParams, EsHeaderMode.COLLAPSING),
            onBack = onBack,
            actions = {
                EsHeaderIconButton(
                    icon = Icons.Filled.Refresh,
                    description = t("Actualiser"),
                    onClick = { viewModel.load() },
                    loading = state.loading,
                    testTag = "agenda_refresh_button",
                )
            },
        )
        // §14-I : une rangée (onglets + vue), le reste en feuille.
        Box(Modifier.padding(horizontal = EsSpace.LG.dp)) {
            EsFilterBar(
                activeCount = EsBeautyLogic.activeFilterCount(
                    mine.value, kind.value != "all",
                ),
                onOpenFilters = { showFilterSheet = true },
                filtersTestTag = "agenda_filters_button",
            ) {
                EsChoiceChip(
                    label = "Programme",
                    selected = tab.value == "programme",
                    onClick = { tab.value = "programme" },
                )
                EsChoiceChip(
                    label = "Actualités",
                    selected = tab.value == "news",
                    onClick = { tab.value = "news" },
                )
                if (tab.value == "programme") {
                    listOf("week" to "Semaine", "month" to "Mois", "hidden" to "Liste seule")
                        .forEach { (mode, label) ->
                            EsChoiceChip(
                                label = label,
                                selected = calendarMode == mode,
                                onClick = {
                                    calendarMode = mode
                                    if (mode == "hidden") selectedDate = null
                                },
                                modifier = Modifier.testTag("agenda_mode_$mode"),
                            )
                        }
                }
            }
        }
        if (showFilterSheet) {
            EsFilterSheet(
                onDismiss = { showFilterSheet = false },
                onReset = { mine.value = false; kind.value = "all" },
            ) {
                EsFilterGroup(t("Portée")) {
                    EsChoiceChip(
                        label = "Cette semaine",
                        selected = !mine.value,
                        onClick = { mine.value = false },
                    )
                    EsChoiceChip(
                        label = "Ma liste",
                        selected = mine.value,
                        onClick = { mine.value = true },
                    )
                }
                EsFilterGroup(t("Type")) {
                    listOf(
                        "all" to "Tout", "anime" to "Anime",
                        "series" to "Séries", "film" to "Films",
                    ).forEach { (id, label) ->
                        EsChoiceChip(
                            label = label,
                            selected = kind.value == id,
                            onClick = { kind.value = id },
                        )
                    }
                }
            }
        }
        if (state.loading && !state.loaded) {
            EsSkeletonList()
        } else if (state.loading) {
            androidx.compose.material3.LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
        // §balayage-I : erreur visible AVEC réessai explicite.
        val visibleError = if (tab.value == "news") state.newsError else state.error
        visibleError?.let {
            Box(Modifier.padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.XS.dp)) {
                EsErrorBanner(
                    message = it,
                    actionLabel = "Réessayer",
                    onAction = { viewModel.load() },
                )
            }
        }
        if (tab.value == "news") {
            NewsList(state.news, state.loaded && !state.loading, onSearch) { chosen -> article = chosen }
        } else {
            val base = if (mine.value) state.library else state.week
            // §tranche14-O : calendrier unifié — le même épisode venu de
            // plusieurs sources n'apparaît qu'une fois (marque
            // bibliothèque conservée), anime/séries/films ensemble.
            val unifiedKeys = dev.endlesssea.app.ui.plus.unifyCalendar(
                base.map { slot ->
                    dev.endlesssea.app.ui.plus.CalendarEntry(
                        mediaId = slot.mediaId,
                        title = slot.title,
                        kind = slot.kind,
                        atEpochSec = slot.airingAtEpochSec,
                        episode = slot.episode,
                        fromLibrary = slot.fromLibrary,
                    )
                },
            ).map { it.mediaId + "|" + it.atEpochSec + "|" + it.episode }.toSet()
            val unified = base.sortedByDescending { it.fromLibrary }.filter { slot ->
                (slot.mediaId + "|" + slot.airingAtEpochSec + "|" + slot.episode) in unifiedKeys
            }.distinctBy {
                dev.endlesssea.app.ui.plus.normalizeForSearch(it.title) +
                    "|" + it.kind + "|" + it.episode + "|" + (it.airingAtEpochSec / 3600L)
            }
            val slots = if (kind.value == "all") unified else unified.filter { it.kind == kind.value }
            when (calendarMode) {
                "week" -> WeeklyScheduleStrip(
                    anchorDate = activeWeekAnchor,
                    selectedDate = selectedDate,
                    slots = slots,
                    onPreviousWeek = { activeWeekAnchor = activeWeekAnchor.minusWeeks(1); selectedDate = null },
                    onNextWeek = { activeWeekAnchor = activeWeekAnchor.plusWeeks(1); selectedDate = null },
                    onSelectDate = { selectedDate = it },
                )
                "month" -> MonthlyScheduleCalendar(
                    month = activeMonth,
                    selectedDate = selectedDate,
                    slots = slots,
                    onPreviousMonth = { activeMonth = activeMonth.minusMonths(1); selectedDate = null },
                    onNextMonth = { activeMonth = activeMonth.plusMonths(1); selectedDate = null },
                    onSelectDate = { selectedDate = it },
                )
            }
            ScheduleTools(viewModel)
            val displayedSlots = filterSlotsForDate(slots, selectedDate)
            ProgrammeList(displayedSlots, state.loaded && !state.loading, mine.value, onSearch, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ScheduleTools(viewModel: AgendaViewModel) {
    val token by viewModel.scheduleToken.collectAsStateWithLifecycle()
    val notify by viewModel.notifyAiring.collectAsStateWithLifecycle()
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var draft by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(token) }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    androidx.compose.runtime.LaunchedEffect(token) { if (draft.isBlank()) draft = token }
    TextButton(onClick = { open = !open }, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text(if (open) "Masquer sub, dub et alertes" else "Sub, dub et alertes")
    }
    if (!open) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(dev.endlesssea.app.i18n.t("Prévenir quand un épisode de ma liste sort"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Switch(checked = notify, onCheckedChange = { enabled ->
                viewModel.setNotifyAiring(enabled)
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33) {
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            })
        }
        Text(
            dev.endlesssea.app.i18n.t("Le programme ne revient pas sur l'accueil. L'alerte est locale, au moment de la sortie."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(dev.endlesssea.app.i18n.t("Jeton AnimeSchedule")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            dev.endlesssea.app.i18n.t("animeschedule.net → réglages API → jeton d'application. Il ajoute le dub, le sub et les retards. Sans jeton, le calendrier actuel reste affiché."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        TextButton(onClick = { viewModel.setScheduleToken(draft) }) { Text(dev.endlesssea.app.i18n.t("Enregistrer le jeton")) }
    }
}

@Composable
private fun ProgrammeList(
    slots: List<AiringSlot>,
    ready: Boolean,
    personal: Boolean,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = groupSchedule(slots)
    if (ready && days.isEmpty()) {
        EmptyAgenda(
            if (personal) "Aucun prochain épisode dans ta liste"
            else "Aucun créneau cette semaine",
            if (personal) "Un compte peut marquer ta liste, mais le calendrier public reste disponible dans Cette semaine."
            else "Aucune date annoncée pour ce filtre. Anime, séries et films viennent de sources publiques.",
        )
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        days.forEach { day ->
            item(key = "day-${day.key}") {
                Text(dev.endlesssea.app.i18n.t(day.label), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            items(day.slots, key = { "${day.key}-${it.mediaId}-${it.episode}" }) { slot ->
                EsTonalCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), cornerRadius = 18.dp, contentPadding = PaddingValues(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(64.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.width(10.dp))
                        if (slot.posterUrl != null) {
                            dev.endlesssea.app.SafeAsyncImage(slot.posterUrl, null, Modifier.size(46.dp, 64.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop, targetWidthDp = 46f, targetHeightDp = 64f)
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(dev.endlesssea.app.i18n.t(slot.title), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(
                                    slot.detail ?: if (slot.kind == "series") "Série" else if (slot.kind == "film") "Film" else "Anime",
                                    if (slot.episode > 0) "Ép. ${slot.episode}" else null,
                                    formatAiringHour(slot.airingAtEpochSec),
                                    if (slot.fromLibrary) "Ma liste" else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { onSearch(slot.title) }) { Text(dev.endlesssea.app.i18n.t("Chercher")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsList(articles: List<NewsArticle>, ready: Boolean, onSearch: (String) -> Unit, onOpen: (NewsArticle) -> Unit) {
    if (ready && articles.isEmpty()) {
        EmptyAgenda("Aucune actualité pour le moment", "Les articles viennent d'Anime News Network. Réessaie dans un instant.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(articles, key = { it.url }) { article ->
            EsTonalCard(Modifier.fillMaxWidth().clickable { onOpen(article) }, cornerRadius = 18.dp, contentPadding = PaddingValues(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    article.imageUrl?.let { imageUrl ->
                        dev.endlesssea.app.SafeAsyncImage(
                            url = imageUrl,
                            contentDescription = null,
                            modifier = Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop,
                            targetWidthDp = 92f,
                            targetHeightDp = 92f,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(dev.endlesssea.app.i18n.t(article.title), fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (article.summary.isNotBlank()) {
                            Text(article.summary, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row {
                            TextButton(onClick = { onOpen(article) }) { Text(dev.endlesssea.app.i18n.t("Lire ici")) }
                            TextButton(onClick = { onSearch(article.title) }) { Text(dev.endlesssea.app.i18n.t("Chercher")) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAgenda(title: String, body: String) {
    EsEmptyBlock(title = title, message = body)
}

@Composable
fun AgendaHomeCard(onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(dev.endlesssea.app.i18n.t("Depuis ton tracker"), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AgendaTile("Programme", "Prochains épisodes", MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { onOpen("programme") }
            AgendaTile("Actualités", "Ce qui sort", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) { onOpen("news") }
        }
    }
}

@Composable
private fun AgendaTile(title: String, subtitle: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    EsTonalCard(modifier.clickable(onClick = onClick), cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
        Column {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(tint))
            Spacer(Modifier.height(10.dp))
            Text(dev.endlesssea.app.i18n.t(title), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(dev.endlesssea.app.i18n.t(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
    }
}
