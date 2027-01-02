package dev.endlesssea.app.ui.details

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.filler.fillerLabel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.library.matchesEpisodeSearch
import dev.endlesssea.app.ui.local.LocalDetailsTools
import dev.endlesssea.app.ui.player.PlayConfirm
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailsScreen(
    mediaId: String,
    onBack: () -> Unit,
    onDownloadQueued: () -> Unit,
    onOpenTrackers: () -> Unit = {},
    onSearchRelated: (String) -> Unit = {},
    onOpenExtension: (String) -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel(),
    autoResume: Boolean = false,
) {
    val state by viewModel.uiState.collectAsState()

    // §verre-dynamique : on publie la banniere du titre affiche pour que le
    // fond en verre puisse la reprendre (uniquement si l'option est active,
    // la resolution se fait cote MainActivity).
    androidx.compose.runtime.LaunchedEffect(state.details?.bannerUrl, state.details?.posterUrl) {
        dev.endlesssea.app.ui.components.GlassBackgroundSource.publishBanner(
            state.details?.bannerUrl ?: state.details?.posterUrl,
        )
    }
    val sourceName by viewModel.sourceNameState.collectAsState()
    val watchedIds by viewModel.watchedEpisodeIds.collectAsState()
    val filler by viewModel.insights.filler.collectAsState()
    val extras by viewModel.titleExtras.collectAsState()
    val privateOn by viewModel.privatePlayback.collectAsState()
    val imageDownloaded by viewModel.imageDownloaded.collectAsState()
    var imageViewerOpen by remember { mutableStateOf(false) }
    val linked by viewModel.trackerLink.collectAsState()
    val usePosterColor by viewModel.usePosterColor.collectAsState()
    val followCoverTheme by viewModel.followCoverTheme.collectAsState()
    val scheduleStartHour by viewModel.scheduleStartHour.collectAsState()
    val scheduleEndHour by viewModel.scheduleEndHour.collectAsState()
    val scheduleHoursLabel = "${"%02d".format(scheduleStartHour)}h–${"%02d".format(scheduleEndHour)}h"
    val context = LocalContext.current

    var localTool by remember { mutableStateOf<String?>(null) }
    if (viewModel.isLocal) localTool?.let { mode -> LocalDetailsTools(viewModel, mode, { localTool = null }) }

    val snackbar = remember { SnackbarHostState() }
    var downloadSheetEpisode by remember { mutableStateOf<Episode?>(null) }
    var serverOrderDialog by remember { mutableStateOf(false) }
    var batchSelectionSeed by remember { mutableStateOf<Set<String>?>(null) }
    var selectedSeason by remember { mutableStateOf<Int?>(null) }
    var selectedLang by remember { mutableStateOf<String?>(null) }
    var selectedEpisodeRange by remember(mediaId) { mutableStateOf<Int?>(null) }
    var episodeSelectionMode by remember(mediaId) { mutableStateOf(false) }
    var selectedEpisodeIds by remember(mediaId) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var episodeQuery by rememberSaveable { mutableStateOf("") }
    var episodeSearchOpen by rememberSaveable { mutableStateOf(false) }
    var seasonListOpen by remember { mutableStateOf(false) }
    var offlineOnly by rememberSaveable { mutableStateOf(false) }
    var showMetadata by remember { mutableStateOf(false) }
    var showTracking by remember { mutableStateOf(false) }
    var showParams by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var extrasOpen by remember { mutableStateOf(false) }
    var inAppExtraPlay by remember { mutableStateOf<Pair<String, String>?>(null) }
    var shareDraft by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<DeviceFileUi?>(null) }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        val important = listOf("impossible", "échec", "erreur", "refus", "indisponible", "inaccessible", "sous-titre")
            .any { msg.contains(it, ignoreCase = true) }
        if (important) snackbar.showSnackbar(msg)
        viewModel.clearMessage()
    }

    fun launchPlayer(): () -> Unit = {
        PlayConfirm.request(state.details?.title ?: "Lecture") {
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
    }

    var autoResumeStarted by remember(mediaId) { mutableStateOf(false) }
    LaunchedEffect(autoResume, state.resumeResolved, state.resumeEpisodeId, state.episodes, state.deviceFiles) {
        val resumeId = state.resumeEpisodeId
        val ready = resumeId != null && (state.episodes.any { it.id == resumeId } || state.deviceFiles.any { it.episodeId == resumeId || it.id == resumeId })
        if (autoResume && !autoResumeStarted && state.resumeResolved && ready) {
            autoResumeStarted = true
            viewModel.playResume(onReady = launchPlayer())
        }
    }

    val episodeCatalog = remember(state.episodes, state.details?.seasons, state.details?.title) {
        buildEpisodeCatalog(
            episodes = state.episodes,
            seasonNames = state.details?.seasons?.associate { it.number to it.name }.orEmpty(),
            mediaTitle = state.details?.title,
        )
    }
    var seasonChosen by remember(mediaId) { mutableStateOf(false) }
    var langChosen by remember(mediaId) { mutableStateOf(false) }
    val allSeasons = episodeCatalog.seasons(null)
    val movieNow = state.details?.type == MediaType.MOVIE
    val effectiveSeason = when {
        movieNow || allSeasons.size <= 1 -> null
        seasonChosen -> selectedSeason
        else -> allSeasons.firstOrNull()
    }
    val seasonLangs = episodeCatalog.sectionChipsFor(effectiveSeason)
    val effectiveLang = when {
        seasonLangs.size < 2 -> null
        langChosen -> selectedLang
        else -> seasonLangs.first().first
    }
    val episodesShown = remember(episodeCatalog, effectiveLang, effectiveSeason, episodeQuery, offlineOnly, state.deviceFiles) {
        val offline = state.deviceFiles.mapNotNull { it.episodeId }.toSet()
        episodeCatalog.filter(effectiveLang, effectiveSeason).filter { ep ->
            (!offlineOnly || ep.id in offline) &&
                matchesEpisodeSearch(episodeQuery, ep.number.takeIf { it.isFinite() }?.toString()?.toDoubleOrNull(), ep.title)
        }
    }
    LaunchedEffect(episodesShown.size) {
        val rangeCount = (episodesShown.size + EPISODE_RANGE_PAGE_SIZE - 1) / EPISODE_RANGE_PAGE_SIZE
        val currentRange = selectedEpisodeRange
        if (currentRange != null && currentRange >= rangeCount) selectedEpisodeRange = null
    }
    val selectedEpisodes = episodesShown.filter { it.id in selectedEpisodeIds }
    val selectedVisibleIds = selectedEpisodes.mapTo(hashSetOf()) { it.id }
    val selectedDownloadFiles = state.deviceFiles.filter { it.managedDownload && it.episodeId in selectedVisibleIds }
    val movieEpisodes = remember(episodesShown, movieNow) {
        episodesShown.filter { ep ->
            val alone = episodesShown.size == 1
            val noSeason = ep.season == null || ep.season == 0
            (movieNow && (alone || noSeason)) ||
                ep.title?.contains("film", ignoreCase = true) == true ||
                ep.title?.contains("movie", ignoreCase = true) == true
        }
    }
    val allSerieEpisodes = remember(episodesShown, movieEpisodes) { episodesShown.filterNot { it in movieEpisodes } }
    val serieEpisodes = remember(allSerieEpisodes, selectedEpisodeRange) {
        val range = selectedEpisodeRange
        if (range == null || allSerieEpisodes.size <= EPISODE_RANGE_PAGE_SIZE) {
            allSerieEpisodes
        } else {
            val from = (range * EPISODE_RANGE_PAGE_SIZE).coerceAtMost(allSerieEpisodes.size)
            val to = ((range + 1) * EPISODE_RANGE_PAGE_SIZE).coerceAtMost(allSerieEpisodes.size)
            allSerieEpisodes.subList(from, to)
        }
    }

    var posterGlowExtract by remember { mutableStateOf<Color?>(null) }
    // §3 : cette fiche declare sa couverture. La pile de CoverThemeController
    // fait revenir le theme de l'ecran precedent quand on la quitte ; la
    // porte « followCoverTheme » est posee ici, donc rien n'est empile tant
    // que l'option est eteinte.
    dev.endlesssea.app.ui.theme.CoverThemeController.FollowCover(
        ownerId = "details/$mediaId",
        imageUrl = state.details?.posterUrl,
        enabled = followCoverTheme,
    )
    LaunchedEffect(state.details?.posterUrl, usePosterColor) {
        posterGlowExtract = if (usePosterColor) extractPosterColor(context, state.details?.posterUrl) else null
    }
    val posterGlow = posterGlowExtract ?: MaterialTheme.colorScheme.primary

    var selectedDetailTab by rememberSaveable(mediaId) { mutableStateOf(0) }
    var categoryPickerOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val twoPaneTablet = maxWidth >= 840.dp
        val detailsSkin by viewModel.detailsSkin.collectAsState()
        DetailsHeroBackdrop(details = state.details, posterGlow = posterGlow, skin = detailsSkin)

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true; viewModel.load(keepVisible = true).invokeOnCompletion { refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            fun LazyListScope.emitHeroAndInfoItems() {
                item {
                    DetailsFloatingTopBar(
                        isLocal = viewModel.isLocal,
                        mediaId = mediaId,
                        detailsUrl = state.details?.url,
                        hasTrackerLink = linked != null,
                        privateOn = privateOn,
                        onBack = onBack,
                        onOpenTracking = { showTracking = true },
                        onTogglePrivate = { viewModel.setPrivatePlayback(!privateOn) },
                        onOpenParams = { showParams = true },
                        onShare = { shareDraft = shareDraftText(state.details?.title ?: "EndlessSea", mediaId, state.details?.url) },
                        onOpenImage = { imageViewerOpen = true },
                        onOpenBrowser = { url -> openExternal(context, url) },
                    )
                }

                item {
                    DetailsHeroHeader(state = state, posterGlow = posterGlow, isLocal = viewModel.isLocal)
                }

                if (state.loading && state.details == null) {
                    item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { EsLoadingIndicator(Modifier.size(56.dp)) } }
                } else if (state.error != null && state.details == null) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.error ?: t("Erreur"), color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { viewModel.load() }) { Text(t("Réessayer")) }
                        }
                    }
                } else {
                    if (state.loading) {
                        item {
                            androidx.compose.material3.LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                color = DetailsGlassPalette.SkyAccent,
                            )
                        }
                    }
                    item {
                        val playTarget = state.episodes.firstOrNull { it.id == state.resumeEpisodeId } ?: state.episodes.firstOrNull()
                        DetailsActionBar(
                            state = state,
                            isLocal = viewModel.isLocal,
                            playTargetAvailable = playTarget != null,
                            onToggleLibrary = {
                                if (state.inLibrary) viewModel.toggleLibrary(state.details?.type?.name ?: "ANIME")
                                else categoryPickerOpen = true
                            },
                            onShowMetadata = { showMetadata = true },
                            onShowTracking = { showTracking = true },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenParams = { showParams = true },
                            onPlayMain = {
                                if (state.resumeEpisodeId != null) viewModel.playResume(onReady = launchPlayer())
                                else playTarget?.let { viewModel.playEpisode(it, onReady = launchPlayer()) }
                            },
                            onBatchDownload = {
                                batchSelectionSeed = episodeCatalog.filter(effectiveLang, effectiveSeason).map { it.id }.toSet()
                                serverOrderDialog = true
                            },
                            onSearchSources = { state.details?.title?.let(onSearchRelated) },
                        )
                    }
                    if (twoPaneTablet || selectedDetailTab == 0) {
                        item {
                            val playTarget = state.episodes.firstOrNull { it.id == state.resumeEpisodeId } ?: state.episodes.firstOrNull()
                            val trailerLabel = t("Bande-annonce")
                            DetailsInfoTabContent(
                                state = state,
                                watchedCount = watchedIds.size,
                                sourceName = sourceName,
                                isLocal = viewModel.isLocal,
                                extras = extras,
                                onPlayMain = {
                                    if (state.resumeEpisodeId != null) viewModel.playResume(onReady = launchPlayer())
                                    else playTarget?.let { viewModel.playEpisode(it, onReady = launchPlayer()) }
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenTracking = { showTracking = true },
                                onOpenParams = { showParams = true },
                                onOpenTrailer = { url -> inAppExtraPlay = url to trailerLabel },
                                onOpenExtras = { extrasOpen = true },
                                onOpenExtension = { onOpenExtension(viewModel.extensionPackage()) },
                            )
                        }
                        item {
                            DetailsExtrasTabContent(
                                details = state.details,
                                extras = extras,
                                deviceFiles = if (viewModel.isLocal) emptyList() else state.deviceFiles,
                                onPlayTrailer = { url, label -> inAppExtraPlay = url to label },
                                onDownloadExtra = { l, u -> viewModel.enqueueExtra(l, u) },
                                onDownloadThemes = viewModel::enqueueThemeSongs,
                                onPlayDeviceFile = { f -> viewModel.playDeviceFile(f, launchPlayer()) },
                                onDeleteDeviceFile = { f -> deleteCandidate = f },
                                onOpenCharacter = viewModel::openCharacter,
                            )
                        }
                    }
                }
            }

            fun androidx.compose.foundation.lazy.LazyListScope.emitEpisodesItems() {
                if (state.episodes.isNotEmpty()) {
                    item {
                        val seasonMeta = state.details?.seasons.orEmpty().associateBy { it.number }
                        val visibleIds = episodesShown.mapTo(hashSetOf()) { it.id }
                        val downloadedEpCount = state.episodes.count { viewModel.downloadedFor(it.id) != null }
                        EpisodesHeaderBlock(
                            hasMovies = movieEpisodes.isNotEmpty(),
                            hasSeries = serieEpisodes.isNotEmpty(),
                            shownCount = episodesShown.size,
                            totalCount = state.episodes.size,
                            downloadedCount = downloadedEpCount,
                            isLocal = viewModel.isLocal,
                            batchRunning = state.batchRunning,
                            onBatchDownload = {
                                batchSelectionSeed = episodeCatalog.filter(effectiveLang, effectiveSeason).map { it.id }.toSet()
                                serverOrderDialog = true
                            },
                            offlineOnly = offlineOnly,
                            onToggleOffline = { offlineOnly = !offlineOnly },
                            episodeSearchOpen = episodeSearchOpen,
                            onToggleSearch = { episodeSearchOpen = !episodeSearchOpen },
                            episodeQuery = episodeQuery,
                            onQueryChange = { episodeQuery = it },
                            onOpenSeasonList = { seasonListOpen = true },
                            selectionMode = episodeSelectionMode,
                            selectedCount = selectedEpisodes.size,
                            allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedEpisodeIds },
                            onToggleSelectAll = {
                                selectedEpisodeIds = if (visibleIds.all { it in selectedEpisodeIds }) selectedEpisodeIds - visibleIds else selectedEpisodeIds + visibleIds
                            },
                            mediaIsMovie = movieNow,
                            seasons = allSeasons,
                            effectiveSeason = effectiveSeason,
                            effectiveLang = effectiveLang,
                            seasonLangs = seasonLangs,
                            episodeCatalog = episodeCatalog,
                            seasonMeta = seasonMeta,
                            titlePoster = state.details?.posterUrl,
                            onSelectSeason = { next ->
                                seasonChosen = true
                                selectedSeason = next
                                val langs = episodeCatalog.sectionChipsFor(next)
                                if (langs.size < 2) selectedLang = null
                                else if (selectedLang != null && langs.none { it.first == selectedLang }) {
                                    selectedLang = langs.first().first; langChosen = false
                                }
                            },
                            onSelectLang = { langChosen = true; selectedLang = it },
                        )
                        if (allSerieEpisodes.size > EPISODE_RANGE_PAGE_SIZE) {
                            Spacer(Modifier.height(6.dp))
                            EpisodeRangeChips(
                                totalEpisodes = allSerieEpisodes.size,
                                selectedRangeIndex = selectedEpisodeRange,
                                onSelectRange = { selectedEpisodeRange = it },
                                episodeNumbers = allSerieEpisodes.map { ep ->
                                    // Episode.number est un Float : conversion
                                    // explicite, sinon le type ne colle pas.
                                    ep.number.takeIf { it.isFinite() }?.toDouble()
                                },
                            )
                        }
                    }

                    if (movieEpisodes.isNotEmpty()) {
                        item {
                            Text(t("Film"), style = MaterialTheme.typography.titleSmall, color = DetailsGlassPalette.SkyAccent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                        items(movieEpisodes, key = { "movie-" + it.id }) { ep ->
                            val df = viewModel.downloadedFor(ep.id)
                            EpisodeRowCard(
                                episode = ep,
                                loading = state.linksLoadingEpisode == ep.id,
                                onPlay = { viewModel.openEpisode(ep, launchPlayer()) {} },
                                downloaded = df?.managedDownload == true,
                                watched = ep.id in watchedIds,
                                localVideo = viewModel.isLocal || (df != null && !df.managedDownload),
                                localThumbUri = df?.targetUri,
                                canDownload = !viewModel.isLocal,
                                localVideoBytes = df?.sizeBytes ?: 0L,
                                onEdit = if (viewModel.isLocal) ({ localTool = "episode:${ep.id}" }) else null,
                                onDownload = {
                                    if (df != null && df.managedDownload) deleteCandidate = df else if (!viewModel.isLocal) downloadSheetEpisode = ep
                                },
                                isMovie = true,
                                langBadge = episodeLangBadge(ep),
                                mediaTitle = state.details?.title,
                                selectionMode = episodeSelectionMode,
                                selected = ep.id in selectedEpisodeIds,
                                onSelectionToggle = { selectedEpisodeIds = selectionAfterTap((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds, ep.id) },
                                onLongSelect = { episodeSelectionMode = true; selectedEpisodeIds = selectedEpisodeIds + ep.id },
                            )
                        }
                    }

                    items(serieEpisodes, key = { it.id }) { ep ->
                        val df = viewModel.downloadedFor(ep.id)
                        EpisodeRowCard(
                            episode = ep,
                            loading = state.linksLoadingEpisode == ep.id,
                            onPlay = { viewModel.openEpisode(ep, launchPlayer()) {} },
                            downloaded = df?.managedDownload == true,
                            watched = ep.id in watchedIds,
                            localVideo = viewModel.isLocal || (df != null && !df.managedDownload),
                            localThumbUri = df?.targetUri,
                            canDownload = !viewModel.isLocal,
                            localVideoBytes = df?.sizeBytes ?: 0L,
                            onEdit = if (viewModel.isLocal) ({ localTool = "episode:${ep.id}" }) else null,
                            onDownload = {
                                if (df != null && df.managedDownload) deleteCandidate = df else if (!viewModel.isLocal) downloadSheetEpisode = ep
                            },
                            langBadge = episodeLangBadge(ep),
                            selectionMode = episodeSelectionMode,
                            selected = ep.id in selectedEpisodeIds,
                            onSelectionToggle = { selectedEpisodeIds = selectionAfterTap((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds, ep.id) },
                            onLongSelect = { episodeSelectionMode = true; selectedEpisodeIds = selectedEpisodeIds + ep.id },
                            sectionLabel = listOfNotNull(
                                episodeCatalog.labelFor(ep.id),
                                ep.number.takeIf { it.isFinite() }?.toInt()?.let { fillerLabel(filler[it]) },
                            ).joinToString(" · ").ifBlank { null },
                        )
                    }

                    // §episodes-en-continu : certaines sources ne servent qu'un
                    // premier lot d'episodes (defilement infini cote site). Ce
                    // bouton demande la page suivante et l'AJOUTE a la liste
                    // affichee. Il s'efface de lui-meme des que la source
                    // n'a plus rien a rendre.
                    if (state.canLoadMoreEpisodes && !viewModel.isLocal) {
                        item(key = "episodes-load-more") {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.loadingMoreEpisodes) {
                                    dev.endlesssea.app.ui.components.EsLoadingIndicator()
                                } else {
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = { viewModel.loadMoreEpisodes() },
                                    ) {
                                        Text(t("Charger plus d'épisodes"))
                                    }
                                }
                            }
                        }
                    }
                } else if (!state.loading) {
                    item {
                        dev.endlesssea.app.ui.components.EsEmptyState(
                            title = t("Aucun épisode trouvé"),
                            message = t("Essayez de rafraîchir ou de changer de source pour ce titre."),
                            actionLabel = t("Changer de source"),
                            onAction = { state.details?.title?.let(onSearchRelated) },
                        )
                    }
                }
            }

            if (twoPaneTablet) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.weight(0.45f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        emitHeroAndInfoItems()
                        state.error?.let { err ->
                            item { Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(0.55f).fillMaxHeight().statusBarsPadding(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = if (episodeSelectionMode) 176.dp else 48.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        emitEpisodesItems()
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = if (episodeSelectionMode) 176.dp else 112.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    emitHeroAndInfoItems()
                    if (state.details != null || !state.loading) {
                        if (selectedDetailTab == 1) {
                            emitEpisodesItems()
                        }
                        state.error?.let { err ->
                            item { Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                }
            }
        }

        if (episodeSelectionMode) {
            EpisodeSelectionBar(
                selectedCount = selectedEpisodes.size,
                selectedDownloadCount = selectedDownloadFiles.size,
                isLocal = viewModel.isLocal,
                batchRunning = state.batchRunning,
                onClose = { episodeSelectionMode = false; selectedEpisodeIds = emptySet() },
                onFillSpan = { selectedEpisodeIds = fillSelectionSpan((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds) },
                onMarkWatched = { viewModel.markEpisodesWatched(selectedVisibleIds); selectedEpisodeIds = emptySet(); episodeSelectionMode = false },
                onMarkUnwatched = { viewModel.unmarkEpisodesWatched(selectedVisibleIds); selectedEpisodeIds = emptySet(); episodeSelectionMode = false },
                onDownloadSelected = { batchSelectionSeed = selectedVisibleIds; serverOrderDialog = true },
                onDeleteSelected = { confirmBulkDelete = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        } else if (!twoPaneTablet) {
            DetailsBottomFloatingTabs(
                selectedTab = selectedDetailTab,
                onSelectTab = { selectedDetailTab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 88.dp),
        )
    }

    val characterProfile by viewModel.characterProfile.collectAsState()
    characterProfile?.let { profile ->
        CharacterSheet(
            profile = profile,
            onDismiss = viewModel::closeCharacter,
            onOpenTitle = { title ->
                viewModel.closeCharacter()
                onSearchRelated(title)
            },
            onOpenVoiceActor = viewModel::openVoiceActor,
        )
    }

    if (categoryPickerOpen) {
        val cats by viewModel.customCategories.collectAsState()
        CategoryPickerDialog(
            categories = cats,
            initiallySelected = remember(categoryPickerOpen) { viewModel.categoriesOfThisTitle() },
            onDismiss = { categoryPickerOpen = false },
            onCreateCategory = viewModel::createCategory,
            onConfirm = { chosen ->
                viewModel.applyCategories(chosen, state.details?.type?.name ?: "ANIME")
                categoryPickerOpen = false
            },
        )
    }

    if (showParams) {
        DetailsParamsSheet(
            viewModel = viewModel,
            onDismiss = { showParams = false },
            onOpenMetadataLookup = { showMetadata = true },
            onOpenServerOrder = { serverOrderDialog = true },
            onOpenLocalTool = { mode -> localTool = mode },
        )
    }
    if (showTracking) {
        DetailsTrackerSheet(viewModel = viewModel, onDismiss = { showTracking = false }, onOpenTrackers = onOpenTrackers)
    }
    // §serveur-principal : choix du serveur avant de lancer la lecture.
    val serverResolutionEpisode by viewModel.serverResolutionEpisode.collectAsState()
    serverResolutionEpisode?.let { episode ->
        val emergingLinks = state.linksByEpisode[episode.id].orEmpty()
        val progress = serverResolutionProgress(
            emergingLinks,
            state.streamVerificationByEpisode[episode.id].orEmpty(),
        )
        val phase = serverResolutionPhase(progress)
        var elapsedSeconds by remember(episode.id) { mutableStateOf(0L) }
        LaunchedEffect(episode.id) {
            while (true) {
                kotlinx.coroutines.delay(1_000L)
                elapsedSeconds++
            }
        }
        ModalBottomSheet(onDismissRequest = viewModel::cancelServerResolution) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp))
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EsLoadingIndicator()
                Spacer(Modifier.height(12.dp))
                Text(
                    t("Recherche des serveurs…"),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${t(
                        when (phase) {
                            ServerResolutionPhase.EXTRACTION -> "1 · Extraction des serveurs"
                            ServerResolutionPhase.VERIFICATION -> "2 · Vérification des flux"
                            ServerResolutionPhase.READY -> "3 · Serveur prêt"
                        },
                    )} · ${elapsedSeconds}s",
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (progress.isEmpty()) {
                    Text(
                        t("La source n'a encore annoncé aucun serveur. L'extraction continue."),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                progress.forEach { server ->
                    val details = buildList {
                        if (server.origins.isNotEmpty()) add(server.origins.take(2).joinToString(" · "))
                        if (server.verified > 0) add("${server.verified} ${t("flux vérifié(s)")}")
                        if (server.verifying > 0) add("${server.verifying} ${t("flux en vérification")}")
                        if (server.extracted > 0) add("${server.extracted} ${t("lecteur(s) extrait(s)")}")
                        if (server.rejected > 0) add("${server.rejected} ${t("flux rejeté(s)")}")
                    }.joinToString(" · ")
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(server.server, softWrap = true) },
                        supportingContent = { Text(details, softWrap = true) },
                    )
                }
                TextButton(onClick = viewModel::cancelServerResolution) { Text(t("Annuler")) }
            }
        }
    }

    val declaredServerChoice by viewModel.declaredServerChoice.collectAsState()
    declaredServerChoice?.let { request ->
        var rememberChoice by remember(request) { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = viewModel::dismissDeclaredServerChoice) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp))
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(t("Choisir un serveur"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    t("Choisissez d'abord le serveur à résoudre. Les lecteurs apparaîtront ensuite plus vite."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                request.options.forEach { server ->
                    androidx.compose.material3.ListItem(
                        headlineContent = {
                            Text(declaredServerDisplayName(server, request.options), softWrap = true)
                        },
                        supportingContent = {
                            server.id.takeIf { it.isNotBlank() && !it.equals(server.name, true) }?.let { Text(it) }
                        },
                        modifier = Modifier
                            .clickable { viewModel.chooseDeclaredServer(server, rememberChoice) }
                            .testTag("declared_server_${server.id.ifBlank { server.name }}"),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { rememberChoice = !rememberChoice }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = rememberChoice, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Toujours utiliser ce serveur pour ce titre"))
                }
            }
        }
    }

    val serverChoice by viewModel.serverChoice.collectAsState()
    serverChoice?.let { request ->
        var rememberChoice by remember(request) { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { viewModel.dismissServerChoice() }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp))
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(t("Choisir un serveur"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    t("Classés selon votre priorité de serveurs."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                request.options.forEach { option ->
                    androidx.compose.material3.ListItem(
                        headlineContent = { Text(option.server, softWrap = true) },
                        supportingContent = {
                            val detail = buildList {
                                add("${option.links.size} ${if (option.links.size > 1) t("liens") else t("lien")}")
                                option.origins.take(2).forEach { add(it) }
                                option.qualities.filterNot { it == "UNKNOWN" }.take(3).forEach { add(it) }
                            }.joinToString(" · ")
                            Text(detail)
                        },
                        modifier = Modifier.clickable { viewModel.chooseServer(option, rememberChoice) },
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { rememberChoice = !rememberChoice }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = rememberChoice, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t("Toujours utiliser ce serveur pour ce titre"))
                }
                TextButton(onClick = { serverOrderDialog = true; viewModel.dismissServerChoice() }) {
                    Text(t("Modifier la priorité des serveurs"))
                }
            }
        }
    }
    if (showMetadata) {
        ModalBottomSheet(onDismissRequest = { showMetadata = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(640.dp))
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    t("Métadonnées"),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                MetadataCard(viewModel = viewModel, onOpenAccounts = onOpenTrackers)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    downloadSheetEpisode?.let { ep ->
        val epTitle = ep.title?.takeIf { it.isNotBlank() }
            ?: ep.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" }
            ?: "Épisode"
        EpisodeDownloadSheet(
            episode = ep,
            links = state.linksByEpisode[ep.id].orEmpty(),
            verification = state.streamVerificationByEpisode[ep.id].orEmpty(),
            isLoading = state.linksLoadingEpisode == ep.id,
            errorMessage = state.linksErrorByEpisode[ep.id] ?: state.message,
            scheduleHoursLabel = scheduleHoursLabel,
            onDismiss = { downloadSheetEpisode = null },
            onReload = { viewModel.reloadLinks(ep) },
            onEnqueue = { link, offPeak -> viewModel.enqueue(ep, link, scheduleOffPeak = offPeak); downloadSheetEpisode = null; onDownloadQueued() },
            onEnqueueAllAudio = { offPeak -> viewModel.enqueueAllAudio(ep, scheduleOffPeak = offPeak); downloadSheetEpisode = null; onDownloadQueued() },
            onDownloadSubtitle = { link, track -> viewModel.downloadEpisodeSubtitle(epTitle, track, link.headers) },
        )
    }
    if (serverOrderDialog) {
        val scanProgress by viewModel.batchScanProgress.collectAsState()
        val storedOrder by viewModel.serverOrder.collectAsState()
        val storedRanks by viewModel.serverRanks.collectAsState()
        val downloadCriteria by viewModel.downloadPriorityOrder.collectAsState()
        val preferDirect by viewModel.preferDirectDownload.collectAsState()
        DownloadAllSheet(
            sourceName = sourceName,
            movie = movieNow,
            episodes = state.episodes,
            groups = if (movieNow) listOf("Film" to state.episodes) else episodeCatalog.downloadGroups(),
            linksByEpisode = state.linksByEpisode,
            loadingEpisodeId = state.linksLoadingEpisode,
            initialSelection = batchSelectionSeed,
            storedOrder = storedOrder,
            storedRanks = storedRanks,
            downloadCriteriaIds = downloadCriteria,
            preferDirectDownloads = preferDirect,
            scanProgress = scanProgress,
            scheduleHoursLabel = scheduleHoursLabel,
            isDownloaded = { id -> viewModel.downloadedFor(id) != null },
            onStartScan = viewModel::scanBatchServers,
            onRescan = viewModel::rescanServers,
            onCancelScan = viewModel::cancelBatchScan,
            onLoadLinks = { ep -> viewModel.loadLinks(ep, force = true) },
            onDismiss = { serverOrderDialog = false; batchSelectionSeed = null },
            onSaveDownloadCriteria = viewModel::saveDownloadCriteria,
            onConfirm = { picked, order, excluded, ranks, language, quality, redownload, allAudio, offPeak ->
                viewModel.saveServerOrder(order)
                viewModel.saveServerRanks(ranks)
                ranks.values.firstOrNull()?.languages?.let(viewModel::saveLanguagePriority)
                viewModel.rememberSources(order)
                serverOrderDialog = false
                batchSelectionSeed = null
                if (picked.isNotEmpty()) viewModel.enqueueAll(picked, order.filter { it !in excluded }, excluded, language, quality, redownload, allAudio, offPeak)
            },
        )
    }
    if (seasonListOpen) {
        val seasonEps = episodeCatalog.filter(effectiveLang, effectiveSeason)
        ModalBottomSheet(onDismissRequest = { seasonListOpen = false }) {
            Text(if (effectiveSeason == null) t("Saison") else "Saison $effectiveSeason", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(520.dp)).padding(bottom = 24.dp)) {
                items(seasonEps, key = { it.id }) { ep ->
                    TextButton(onClick = { seasonListOpen = false; viewModel.openEpisode(ep, launchPlayer()) {} }, modifier = Modifier.fillMaxWidth()) {
                        Text(ep.title ?: ep.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode", modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    if (confirmBulkDelete) {
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("Supprimer ${selectedDownloadFiles.size} téléchargement(s) ?") },
            text = { Text(t("Les fichiers hors ligne sélectionnés seront supprimés définitivement.")) },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteDeviceFiles(selectedDownloadFiles)
                    confirmBulkDelete = false; selectedEpisodeIds = emptySet(); episodeSelectionMode = false
                }) { Text(t("Supprimer")) }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text(t("Annuler")) } },
        )
    }
    deleteCandidate?.let { f ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(if (f.managedDownload) t("Supprimer ce téléchargement ?") else t("Supprimer le fichier original ?")) },
            text = { Text(f.label) },
            confirmButton = { Button(onClick = { viewModel.deleteDeviceFile(f); deleteCandidate = null }) { Text(t("Supprimer")) } },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text(t("Annuler")) } },
        )
    }
    shareDraft?.let { draft ->
        val copiedLabel = t("Lien copié")
        val shareChooserTitle = t("Partager")
        AlertDialog(
            onDismissRequest = { shareDraft = null },
            title = { Text(shareChooserTitle) },
            text = {
                Column {
                    Text(draft, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("EndlessSea", draft))
                        Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
                    }) { Text(t("Copier le lien")) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, draft) }, shareChooserTitle)) }
                    shareDraft = null
                }) { Text(t("Envoyer")) }
            },
            dismissButton = { TextButton(onClick = { shareDraft = null }) { Text(t("Fermer")) } },
        )
    }
    if (extrasOpen) {
        Dialog(onDismissRequest = { extrasOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxWidth().padding(12.dp).heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp)), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Génériques"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 16.dp))
                        TextButton(onClick = { extrasOpen = false }) { Text(t("Fermer")) }
                    }
                    TitleExtrasPanel(
                        extras = extras,
                        onPlay = { url, title ->
                            extrasOpen = false
                            inAppExtraPlay = url to title
                        },
                        onDownload = { l, u -> viewModel.enqueueExtra(l, u) },
                        onDownloadThemes = viewModel::enqueueThemeSongs,
                    )
                }
            }
        }
    }

    if (imageViewerOpen) {
        val imageUrl = state.details?.posterUrl ?: state.details?.bannerUrl
        AlertDialog(
            onDismissRequest = { imageViewerOpen = false },
            title = { Text(t("Image de la fiche")) },
            text = {
                Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                    if (imageUrl != null) {
                        SafeAsyncImage(
                            url = imageUrl,
                            contentDescription = t("Image de la fiche"),
                            modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text(t("Aucune image disponible"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val url = state.details?.posterUrl ?: state.details?.bannerUrl
                    val name = (state.details?.title ?: "endlesssea")
                        .replace(Regex("[^A-Za-z0-9._-]"), "_").take(60)
                    viewModel.downloadImage(url, name)
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (imageDownloaded) t("Téléchargé") else t("Télécharger"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { imageViewerOpen = false }) { Text(t("Fermer")) }
            },
        )
    }

    inAppExtraPlay?.let { (url, label) ->
        InAppTrailerDialog(
            url = url,
            title = label,
            subtitle = state.details?.title,
            badge = label,
            backdropUrl = state.details?.bannerUrl ?: state.details?.posterUrl,
            onDismiss = { inAppExtraPlay = null },
        )
    }
}
