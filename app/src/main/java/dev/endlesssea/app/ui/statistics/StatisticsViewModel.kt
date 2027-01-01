package dev.endlesssea.app.ui.statistics

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.tracking.TrackerRepository
import dev.endlesssea.data.db.EpisodeDao
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.data.db.WatchHistoryDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val trackerRepository: TrackerRepository,
    private val historyDao: WatchHistoryDao,
    private val mediaDao: MediaDao,
    private val episodeDao: EpisodeDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
) : ViewModel() {
    val allowMobileData = prefs.allowMobileData
    fun setAllowMobileData(v: Boolean) = prefs.setAllowMobileData(v)

    /** §p6-stats : année du bilan affiché (défaut : année courante). */
    private val _reviewYear = MutableStateFlow(java.time.LocalDate.now().year)
    val reviewYear: StateFlow<Int> = _reviewYear
    fun setReviewYear(year: Int) {
        _reviewYear.value = year
        refresh()
    }

    /** Efface les statistiques du profil actif (historique), sur confirmation UI. */
    fun clearStatistics() {
        safeLaunch {
            historyDao.deleteAll(prefs.activeProfileId.value)
            refresh()
        }
    }

    private val _uiState = MutableStateFlow(StatisticsState(loading = true))
    val uiState: StateFlow<StatisticsState> = _uiState.asStateFlow()
    private var statisticsJob: Job? = null

    init { refresh() }

    fun refresh() {
        statisticsJob?.cancel()
        statisticsJob = safeLaunch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            try {
                // Both Room flows are long-lived : sequential collect calls never reach the UI update.
                combine(
                    trackerRepository.links,
                    prefs.activeProfileId.flatMapLatest { historyDao.observeAll(it) },
                ) { links, history ->
                    val byService = links.groupBy { it.service }.mapValues { (_, entries) ->
                        ServiceStats(entries.sumOf { it.progress }, entries.size)
                    }
                    val recent = history.sortedByDescending { it.updatedAt }.take(10).map { entry ->
                        val media = mediaDao.byId(entry.mediaId)
                        val episode = episodeDao.byId(entry.episodeId)
                        RecentActivity(
                            title = media?.customTitle ?: media?.title ?: episode?.title ?: entry.mediaId,
                            episodeNumber = episode?.number?.toInt() ?: 0,
                            timestamp = entry.updatedAt,
                        )
                    }
                    val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                    val started = history.count { it.positionMs > 0 }
                    val finished = history.count { it.watched }
                    val top = history.groupBy { it.mediaId }.entries
                        .sortedByDescending { (_, rows) -> rows.sumOf { it.positionMs.coerceAtLeast(0) } }
                        .take(5)
                        .map { (id, _) -> mediaDao.byId(id)?.customTitle ?: mediaDao.byId(id)?.title ?: id }
                    // §p6-stats : bilan annuel local (genres/types des fiches).
                    val mediaById = history.map { it.mediaId }.distinct()
                        .chunked(400)
                        .flatMap { batch -> mediaDao.byIds(batch) }
                        .associateBy { it.id }
                    fun genresOf(mediaId: String): List<String> =
                        runCatching {
                            val array = org.json.JSONArray(
                                mediaById[mediaId]?.genresJson ?: "[]",
                            )
                            (0 until array.length()).map { array.optString(it) }
                                .filter { it.isNotBlank() }
                        }.getOrDefault(emptyList())
                    val review = YearReview.compute(
                        events = history.map { entry ->
                            YearReview.Event(
                                mediaId = entry.mediaId,
                                title = mediaById[entry.mediaId]?.customTitle
                                    ?: mediaById[entry.mediaId]?.title
                                    ?: entry.mediaId,
                                type = mediaById[entry.mediaId]?.type,
                                genres = genresOf(entry.mediaId),
                                positionMs = entry.positionMs,
                                watched = entry.watched,
                                updatedAtMs = entry.updatedAt,
                            )
                        },
                        year = _reviewYear.value,
                    )
                    StatisticsState(
                        totalEpisodesWatched = finished,
                        totalSeriesTracked = byService.values.sumOf { it.seriesTracked },
                        totalWatchTimeMs = history.sumOf { it.positionMs.coerceAtLeast(0) },
                        startedCount = started,
                        weekWatchTimeMs = history.filter { it.updatedAt >= weekAgo }.sumOf { it.positionMs.coerceAtLeast(0) },
                        completionPercent = if (started == 0) 0 else (finished * 100 / started),
                        topTitles = top,
                        statsByService = byService,
                        recentActivity = recent,
                        yearReview = review,
                        availableYears = YearReview.availableYears(
                            history.map { it.updatedAt },
                        ),
                        // §chantier H : données locales des regards inédits.
                        finishedThisWeek = history.count {
                            it.watched && it.updatedAt >= weekAgo
                        },
                        finishedLastWeek = history.count {
                            it.watched && it.updatedAt >= weekAgo - 7L * 24 * 60 * 60 * 1000 &&
                                it.updatedAt < weekAgo
                        },
                        genresByTitle = mediaById.keys.map { genresOf(it) }
                            .filter { it.isNotEmpty() },
                        spacedResumeCandidates = history
                            .filter { !it.watched && it.positionMs > 0 }
                            .groupBy { it.mediaId }
                            .values
                            .map { rows -> rows.maxByOrNull { it.updatedAt } }
                            .filterNotNull()
                            .map { entry ->
                                Triple(
                                    mediaById[entry.mediaId]?.customTitle
                                        ?: mediaById[entry.mediaId]?.title
                                        ?: entry.mediaId,
                                    entry.positionMs,
                                    entry.updatedAt,
                                )
                            },
                    )
                }.collect { _uiState.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    loading = false, error = "Erreur lors du chargement : ${e.message}",
                )
            }
        }
    }
}
