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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.filler.fillerLabel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.library.matchesEpisodeSearch
import dev.endlesssea.app.ui.local.LocalDetailsTools
import dev.endlesssea.app.ui.player.PlayConfirm
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.app.max13a.DetailsProgressCard
import dev.endlesssea.app.max13a.DetailsProgressLogic
import dev.endlesssea.app.max13a.Max13aPrefs
import dev.endlesssea.app.max13a.rememberMax13aBool

/**
 * Fiche titre, enveloppée dans la palette d'affiche (tranche 14-M,
 * hook du chantier J) : extraction bornée hors fil UI, publication
 * locale et déclaration au thème global. Remplace l'ancien
 * `CoverThemeController.FollowCover` (même ownerId, même pile) ;
 * l'image est la bannière si elle existe, sinon l'affiche.
 * Activation = réglage existant « Thème suivant l'affiche »,
 * intensité = réglage global Apparence (0 = aucune teinte).
 * Historique/collections : pas d'enveloppe, aucune affiche unique
 * ne doit teinter tout l'écran (point non sûr, assumé).
 */
@Composable
fun DetailsScreen(
    mediaId: String,
    onBack: () -> Unit,
    onDownloadQueued: () -> Unit,
    onOpenTrackers: () -> Unit = {},
    onSearchRelated: (String) -> Unit = {},
    onOpenMedia: (String) -> Unit = {},
    onOpenExtension: (String) -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel(),
    autoResume: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val followCoverTheme by viewModel.followCoverTheme.collectAsStateWithLifecycle()
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val animationsEnabled by viewModel.enableAnimation.collectAsStateWithLifecycle()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dark = when (themeConfig.themeMode) {
        dev.endlesssea.app.di.AppPrefs.THEME_LIGHT -> false
        dev.endlesssea.app.di.AppPrefs.THEME_DARK,
        dev.endlesssea.app.di.AppPrefs.THEME_AMOLED -> true
        else -> systemDark
    }
    dev.endlesssea.app.ui.theme.PosterPaletteScope(
        ownerId = "details/$mediaId",
        imageUrl = state.details?.bannerUrl ?: state.details?.posterUrl,
        enabled = followCoverTheme,
        intensity = themeConfig.posterColorIntensity,
        dark = dark,
        amoled = themeConfig.themeMode ==
            dev.endlesssea.app.di.AppPrefs.THEME_AMOLED,
        animationsEnabled = animationsEnabled,
    ) {
        DetailsScreenContent(
            mediaId = mediaId,
            onBack = onBack,
            onDownloadQueued = onDownloadQueued,
            onOpenTrackers = onOpenTrackers,
            onSearchRelated = onSearchRelated,
            onOpenMedia = onOpenMedia,
            onOpenExtension = onOpenExtension,
            viewModel = viewModel,
            autoResume = autoResume,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DetailsScreenContent(
    mediaId: String,
    onBack: () -> Unit,
    onDownloadQueued: () -> Unit,
    onOpenTrackers: () -> Unit = {},
    onSearchRelated: (String) -> Unit = {},
    /** Ouvre la fiche d'un titre déjà connu localement (similaires). */
    onOpenMedia: (String) -> Unit = {},
    onOpenExtension: (String) -> Unit = {},
    viewModel: DetailsViewModel = hiltViewModel(),
    autoResume: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // §verre-dynamique : on publie la banniere du titre affiche pour que le
    // fond en verre puisse la reprendre (uniquement si l'option est active,
    // la resolution se fait cote MainActivity).
    androidx.compose.runtime.LaunchedEffect(state.details?.bannerUrl, state.details?.posterUrl) {
        dev.endlesssea.app.ui.components.GlassBackgroundSource.publishBanner(
            state.details?.bannerUrl ?: state.details?.posterUrl,
        )
    }
    val sourceName by viewModel.sourceNameState.collectAsStateWithLifecycle()
    val watchedIds by viewModel.watchedEpisodeIds.collectAsStateWithLifecycle()
    val filler by viewModel.insights.filler.collectAsStateWithLifecycle()
    val relatedTitles by viewModel.insights.related.collectAsStateWithLifecycle()
    val localSimilar by viewModel.localSimilar.collectAsStateWithLifecycle()
    val sourceRelated = remember(state.details?.related, state.details?.id) {
        DetailsSimilar.sourceRelated(
            state.details?.related.orEmpty(), viewModel.extensionPackage(),
        )
    }
    val similarTitles = remember(sourceRelated, relatedTitles, localSimilar) {
        DetailsSimilar.merge(sourceRelated, relatedTitles, localSimilar)
    }
    val extras by viewModel.titleExtras.collectAsStateWithLifecycle()
    // §max13-A : bilan de progression opt-in (paramètres de la fiche).
    val (detailsProgressOn, _) = rememberMax13aBool(Max13aPrefs.KEY_DETAILS_PROGRESS)
    val privateOn by viewModel.privatePlayback.collectAsStateWithLifecycle()
    val linked by viewModel.trackerLink.collectAsStateWithLifecycle()
    val usePosterColor by viewModel.usePosterColor.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var localTool by remember { mutableStateOf<String?>(null) }
    if (viewModel.isLocal) localTool?.let { mode -> LocalDetailsTools(viewModel, mode, { localTool = null }) }

    val snackbar = remember { SnackbarHostState() }
    var downloadSheetEpisode by remember { mutableStateOf<Episode?>(null) }
    var serverOrderDialog by remember { mutableStateOf(false) }
    val scheduleHoursLabel = if (downloadSheetEpisode != null || serverOrderDialog) {
        val scheduleStartHour by viewModel.scheduleStartHour.collectAsStateWithLifecycle()
        val scheduleEndHour by viewModel.scheduleEndHour.collectAsStateWithLifecycle()
        "${"%02d".format(scheduleStartHour)}h–${"%02d".format(scheduleEndHour)}h"
    } else {
        ""
    }
    var batchSelectionSeed by remember { mutableStateOf<Set<String>?>(null) }
    var selectedSeason by remember { mutableStateOf<Int?>(null) }
    var selectedLang by remember { mutableStateOf<String?>(null) }
    var selectedEpisodeRange by remember(mediaId) { mutableStateOf<Int?>(null) }
    var episodeSelectionMode by remember(mediaId) { mutableStateOf(false) }
    var selectedEpisodeIds by remember(mediaId) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    // §chantier-K : mode d'affichage des épisodes choisi sur la fiche,
    // persisté localement (aucun réglage existant déplacé ni perdu).
    val episodeViewPrefs = remember(context) {
        context.getSharedPreferences("details_episode_view", Context.MODE_PRIVATE)
    }
    var episodeViewModeId by rememberSaveable {
        mutableStateOf(episodeViewPrefs.getString("mode", null))
    }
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

    val episodeCatalog = remember(state.episodes, state.details?.seasons) {
        buildEpisodeCatalog(state.episodes, state.details?.seasons?.associate { it.number to it.name }.orEmpty())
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
    // Tranche 14-M : la déclaration de couverture est faite par
    // PosterPaletteScope dans l'enveloppe DetailsScreen (même ownerId) ;
    // ne pas la déclarer une seconde fois ici.
    LaunchedEffect(state.details?.posterUrl, usePosterColor) {
        posterGlowExtract = if (usePosterColor) extractPosterColor(context, state.details?.posterUrl) else null
    }
    val posterGlow = posterGlowExtract ?: MaterialTheme.colorScheme.primary

    var selectedDetailTab by rememberSaveable(mediaId) { mutableStateOf(0) }
    var categoryPickerOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val detailsSkin by viewModel.detailsSkin.collectAsStateWithLifecycle()
        // Variante et params depuis le document UI ; sinon skin legacy
        // et blocs par défaut, rendu actuel exact. Les axes mélangeables
        // (tranche 14) dérivent de la variante, params en surcharge.
        val uiConfig = dev.endlesssea.app.ui.config.LocalUiConfig.current
        val detailsVariant = DetailsVariant.resolve(uiConfig.choices["details"], detailsSkin)
        val detailsParams = uiConfig.params["details"].orEmpty()
        val axes = DetailsVariant.axes(detailsVariant, detailsParams)
        val twoPaneTablet = when (axes.layoutStyle) {
            "single" -> false
            "two_pane", "side_panel" -> maxWidth >= 600.dp
            else -> maxWidth >= 840.dp
        }
        val singleScroll = !twoPaneTablet &&
            axes.tabStyle in setOf("none", "episodes_first")
        val infoBlocks = DetailsVariant.orderedBlocks(
            DetailsVariant.INFO_BLOCKS, detailsParams["block_order"], detailsParams["block_hidden"],
        ).let { blocks ->
            // Bilan de progression opt-in affiché : pas de doublon
            // avec le bloc progression de l'onglet info.
            if (detailsProgressOn) blocks - "progress" else blocks
        }
        val extraBlocks = DetailsVariant.orderedBlocks(
            DetailsVariant.EXTRA_BLOCKS,
            DetailsVariant.extraBlockOrderParam(detailsVariant, detailsParams),
            detailsParams["block_hidden"],
        )
        // Anti-spoiler épisodes : copie d'affichage seulement, les
        // actions gardent l'épisode original (id/data inchangés).
        fun displayEpisode(ep: Episode): Episode {
            val (hideTitle, hideImage) = DetailsVariant.spoilerMask(
                axes.antiSpoilerEpisodes, watched = ep.id in watchedIds,
            )
            if (!hideTitle && !hideImage) return ep
            return ep.copy(
                title = if (hideTitle) null else ep.title,
                thumbnailUrl = if (hideImage) null else ep.thumbnailUrl,
            )
        }
        val episodeDensity = DetailsVariant.episodeDensity(detailsParams["episode_density"])
        // §chantier-K : choix local d'abord, param document en valeur
        // initiale, liste historique par défaut.
        val episodeViewMode = DetailsVariant.episodeViewMode(
            episodeViewModeId ?: detailsParams["episode_view"],
        )
        val episodePaneWidthDp = if (twoPaneTablet) maxWidth.value * 0.55f else maxWidth.value
        DetailsHeroBackdrop(
            details = state.details,
            posterGlow = posterGlow,
            skin = detailsVariant,
            // Explicites seulement : sans param, fond historique de la
            // variante ; avec param, effet sur tous les fonds.
            blurDp = detailsParams["backdrop_blur"]?.let {
                DetailsVariant.backdropBlurDp(it)
            },
            backdropAlpha = detailsParams["backdrop_alpha"]?.let {
                DetailsVariant.backdropAlpha(it)
            },
            axes = axes,
        )

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true; viewModel.load(keepVisible = true).invokeOnCompletion { refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            fun LazyListScope.emitInfoItems() {
                item {
                    DetailsInfoTabContent(
                        state = state,
                        watchedCount = watchedIds.size,
                        sourceName = sourceName,
                        isLocal = viewModel.isLocal,
                        extras = extras,
                        onOpenExtension = {
                            onOpenExtension(viewModel.extensionPackage())
                        },
                        blocks = infoBlocks,
                        axes = axes,
                    )
                }
                // §tranche15-C : fil du titre, récap, notes, suites
                // manquées, sub/dub, file, couleur d'affiche vérifiée.
                item(key = "details_surfaces") {
                    val surfacesContext = LocalContext.current
                    var surfacesRefresh by remember(mediaId) { mutableStateOf(0) }
                    val homeSectionPrefs by viewModel.homeSectionPrefs
                        .collectAsStateWithLifecycle()
                    val lastWatchedAtMs by viewModel.lastWatchedAtMs
                        .collectAsStateWithLifecycle()
                    val lastProgress by viewModel.lastEpisodeProgress
                        .collectAsStateWithLifecycle()
                    val detailsTitle = state.details?.title ?: mediaId
                    val episodeTotal = state.episodes
                        .map { (it.season ?: 0) to it.number }.distinct().size
                        .takeIf { it > 0 }
                    val noteCount = remember(mediaId, surfacesRefresh) {
                        dev.endlesssea.app.crossapp.TitleNotes.forTitle(
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .notes(surfacesContext),
                            mediaId,
                        ).size
                    }
                    val collectionNames = remember(homeSectionPrefs, mediaId) {
                        dev.endlesssea.app.ui.home.HomeCollections
                            .collections(homeSectionPrefs)
                            .filter { collection ->
                                collection.items.any { it.id == mediaId }
                            }
                            .map { it.name }
                    }
                    val queued = remember(mediaId, surfacesRefresh) {
                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                            .isQueued(surfacesContext, mediaId)
                    }
                    Column {
                        // Les outils personnels étaient tous affichés les uns
                        // sous les autres dès l'ouverture de la fiche (fil,
                        // file à suivre, sub/dub, preuve couleur, notes…). Cela
                        // surchargeait fortement l'écran principal. Ils restent
                        // tous disponibles, mais derrière un résumé unique.
                        var personalToolsExpanded by rememberSaveable(mediaId) {
                            mutableStateOf(false)
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .testTag("details_personal_tools_summary"),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (personalToolsExpanded) {
                                Text(
                                    t("Votre espace"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { personalToolsExpanded = !personalToolsExpanded },
                                modifier = Modifier.testTag("details_personal_tools_toggle"),
                            ) {
                                Icon(
                                    Icons.Filled.Tune,
                                    contentDescription = t(
                                        if (personalToolsExpanded) {
                                            "Masquer votre espace"
                                        } else {
                                            "Ouvrir votre espace"
                                        },
                                    ),
                                    tint = if (personalToolsExpanded) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                        if (personalToolsExpanded) {
                        dev.endlesssea.app.ui.surfaces.TitleThreadCard(
                            thread = dev.endlesssea.app.ui.surfaces.SurfacesLogic.titleThread(
                                watchedCount = watchedIds.size,
                                episodeCount = episodeTotal,
                                favorite = state.favorite,
                                inLibrary = state.inLibrary,
                                status = state.libraryStatus,
                                noteCount = noteCount,
                                inQueue = queued,
                                collectionNames = collectionNames,
                            ),
                            recapFacts = if (lastWatchedAtMs > 0L) {
                                dev.endlesssea.app.inedit.WhereWasIFacts(
                                    title = detailsTitle,
                                    lastEpisodeLabel = state.resumeLabel,
                                    episodeProgress = lastProgress,
                                    lastWatchedAtMs = lastWatchedAtMs,
                                    nextEpisodeLabel = null, // pas de donnée fiable distincte
                                    episodesLeft = dev.endlesssea.app.ui.surfaces
                                        .SurfacesLogic.exactUnseen(
                                            episodeTotal, watchedIds.size,
                                        ),
                                    userNotes = dev.endlesssea.app.crossapp.TitleNotes
                                        .forTitle(
                                            dev.endlesssea.app.ui.surfaces
                                                .SurfacesStore.notes(surfacesContext),
                                            mediaId,
                                        ).take(3).map { it.text },
                                )
                            } else null,
                        )
                        // File « À suivre » depuis la fiche.
                        dev.endlesssea.app.ui.surfaces.SurfacesCard(
                            title = "File à suivre",
                            subtitle = if (queued) {
                                "Ce titre est dans votre file."
                            } else {
                                "Gardez ce titre pour la prochaine séance."
                            },
                            testTag = "details_queue_card",
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                dev.endlesssea.app.ui.components.EsToggleButton(
                                    label = t("Mettre en file"),
                                    selected = queued,
                                    selectedLabel = t("Dans ma file"),
                                    onClick = {
                                        if (queued) {
                                            val queue = dev.endlesssea.app.ui.surfaces
                                                .SurfacesStore.queue(surfacesContext)
                                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                                .saveQueue(
                                                    surfacesContext,
                                                    queue.copy(
                                                        entries = queue.entries
                                                            .filterNot { it.titleId == mediaId },
                                                    ),
                                                )
                                        } else {
                                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                                .enqueue(
                                                    surfacesContext,
                                                    dev.endlesssea.app.crossapp.QueueEntry(
                                                        id = "queue:$mediaId",
                                                        titleId = mediaId,
                                                        title = detailsTitle,
                                                        episodeLabel = state.resumeLabel,
                                                        addedAtMs = System.currentTimeMillis(),
                                                        origin = "details",
                                                    ),
                                                )
                                        }
                                        surfacesRefresh += 1
                                    },
                                )
                            }
                        }
                        // Sub / dub séparés, depuis les langues réelles des épisodes.
                        val subCount = episodeCatalog.slots.count {
                            it.language?.id?.startsWith("vost") == true || it.language?.id == "vo"
                        }
                        val dubCount = episodeCatalog.slots.count {
                            it.language?.id in setOf("vf", "vfq", "multi")
                        }
                        if (subCount > 0 || dubCount > 0) {
                            val etat = dev.endlesssea.app.refplus.SubDubSuivi.EtatSerie(
                                episodesSub = subCount,
                                episodesDub = dubCount,
                                dubPartiel = dubCount in 1 until subCount,
                                enCours = state.details?.status?.name
                                    ?.contains("cours", ignoreCase = true) == true,
                            )
                            var preferDub by remember(mediaId) {
                                mutableStateOf(
                                    dev.endlesssea.app.ui.surfaces.SurfacesStore.bool(
                                        surfacesContext, "prefer_dub:$mediaId",
                                    ),
                                )
                            }
                            dev.endlesssea.app.ui.surfaces.SurfacesCard(
                                title = "Versions sous-titrée et doublée",
                                subtitle = listOfNotNull(
                                    "Sous-titré : $subCount épisode(s)",
                                    "Doublé : $dubCount épisode(s)",
                                    dev.endlesssea.app.refplus.SubDubSuivi
                                        .libelleRetard(etat),
                                    "Étiquette : " + when (
                                        dev.endlesssea.app.refplus.SubDubSuivi.etiquette(etat)
                                    ) {
                                        dev.endlesssea.app.refplus.SubDubSuivi
                                            .EtiquetteAudio.DUAL -> "les deux versions"
                                        dev.endlesssea.app.refplus.SubDubSuivi
                                            .EtiquetteAudio.DUB -> "doublée"
                                        dev.endlesssea.app.refplus.SubDubSuivi
                                            .EtiquetteAudio.SUB -> "sous-titrée"
                                        else -> "inconnue"
                                    },
                                ).joinToString(" · "),
                                testTag = "details_sub_dub",
                            ) {
                                dev.endlesssea.app.ui.components.EsToggleButton(
                                    label = t("Je préfère le doublage"),
                                    selected = preferDub,
                                    selectedLabel = t("Doublage préféré"),
                                    onClick = {
                                        preferDub = !preferDub
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .setBool(
                                                surfacesContext,
                                                "prefer_dub:$mediaId", preferDub,
                                            )
                                    },
                                )
                                val visible = dev.endlesssea.app.refplus.SubDubSuivi
                                    .visibleDansContinuer(
                                        etat, watchedIds.size, preferDub,
                                        System.currentTimeMillis(),
                                    )
                                Text(
                                    t(
                                        if (visible) {
                                            "Ce titre reste visible dans « À suivre » avec votre préférence."
                                        } else {
                                            "Avec votre préférence, ce titre attendra le prochain doublage pour réapparaître dans « À suivre »."
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // Suites et histoires manquées (titre terminé).
                        val completedHere = state.libraryStatus == "COMPLETED" ||
                            (episodeTotal != null && watchedIds.size >= episodeTotal)
                        if (completedHere && similarTitles.isNotEmpty()) {
                            fun relationOf(raw: String) = when (raw.uppercase()) {
                                "SEQUEL" -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.SUITE
                                "PREQUEL" -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.PREQUELLE
                                "SIDE_STORY" -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.HISTOIRE_PARALLELE
                                "SPIN_OFF" -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.SPIN_OFF
                                "ALTERNATIVE", "ADAPTATION" ->
                                    dev.endlesssea.app.refplus.SuitesManquees
                                        .Relation.ADAPTATION
                                "CHARACTER" -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.PERSONNAGE
                                else -> dev.endlesssea.app.refplus.SuitesManquees
                                    .Relation.AUTRE
                            }
                            val titres = listOf(
                                dev.endlesssea.app.refplus.SuitesManquees.Titre(
                                    id = mediaId,
                                    nom = detailsTitle,
                                    statut = dev.endlesssea.app.refplus.SuitesManquees
                                        .Statut.TERMINE,
                                    relations = similarTitles.map {
                                        relationOf(it.relationType) to
                                            (it.localMediaId ?: "related:${it.title}")
                                    },
                                ),
                            ) + similarTitles.map {
                                dev.endlesssea.app.refplus.SuitesManquees.Titre(
                                    id = it.localMediaId ?: "related:${it.title}",
                                    nom = it.title,
                                    statut = if (it.localMediaId != null) {
                                        dev.endlesssea.app.refplus.SuitesManquees
                                            .Statut.EN_COURS
                                    } else {
                                        dev.endlesssea.app.refplus.SuitesManquees
                                            .Statut.ABSENT
                                    },
                                    popularite = ((it.rating ?: 0.0) * 10).toInt(),
                                )
                            }
                            val suites = dev.endlesssea.app.refplus.SuitesManquees
                                .propositions(titres, suites = true)
                            val histoires = dev.endlesssea.app.refplus.SuitesManquees
                                .propositions(titres, suites = false)
                            val propositions = suites + histoires
                            var visiblePropositions by remember(propositions.size) {
                                mutableStateOf(minOf(8, propositions.size))
                            }
                            if (propositions.isNotEmpty()) {
                                dev.endlesssea.app.ui.surfaces.SurfacesCard(
                                    title = "Suites et histoires manquées",
                                    subtitle = "Vous avez terminé ce titre : voici ce qui le prolonge et que vous n'avez pas encore.",
                                    testTag = "details_missing_sequels",
                                ) {
                                    propositions.take(visiblePropositions).forEach { proposition ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    proposition.nom,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                Text(
                                                    t(proposition.explication),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme
                                                        .onSurfaceVariant,
                                                )
                                            }
                                            dev.endlesssea.app.ui.components.EsButton(
                                                label = t("Chercher"),
                                                onClick = { onSearchRelated(proposition.nom) },
                                                role = dev.endlesssea.app.ui.components
                                                    .EsButtonRole.Secondary,
                                            )
                                        }
                                    }
                                    if (visiblePropositions < propositions.size) {
                                        dev.endlesssea.app.ui.components.EsButton(
                                            label = t("Afficher la suite") +
                                                " (${propositions.size - visiblePropositions})",
                                            onClick = {
                                                visiblePropositions = (visiblePropositions + 8)
                                                    .coerceAtMost(propositions.size)
                                            },
                                            role = dev.endlesssea.app.ui.components
                                                .EsButtonRole.Ghost,
                                            modifier = Modifier.fillMaxWidth()
                                                .testTag("details_missing_sequels_show_more"),
                                        )
                                    }
                                }
                            }
                        }
                        // Couleur par affiche : preuve de contraste visible.
                        val posterSpec = dev.endlesssea.app.ui.theme
                            .LocalPosterPalette.current
                        if (posterSpec != null) {
                            dev.endlesssea.app.ui.surfaces.SurfacesCard(
                                title = "Couleurs de l'affiche",
                                subtitle = "Palette tirée de cette affiche, contrastes vérifiés par calcul.",
                                testTag = "details_poster_color_proof",
                            ) {
                                dev.endlesssea.app.ui.surfaces
                                    .PosterContrastProof(posterSpec)
                            }
                        }
                        dev.endlesssea.app.ui.surfaces.TitleNotesCard(
                            mediaId = mediaId,
                            title = detailsTitle,
                            onNotesChanged = { surfacesRefresh += 1 },
                        )
                        }
                    }
                }
                item {
                    DetailsExtrasTabContent(
                        details = state.details,
                        extras = extras,
                        deviceFiles = if (viewModel.isLocal) {
                            emptyList()
                        } else {
                            state.deviceFiles
                        },
                        onPlayTrailer = { url, label ->
                            inAppExtraPlay = url to label
                        },
                        onDownloadExtra = { l, u -> viewModel.enqueueExtra(l, u) },
                        onDownloadThemes = viewModel::enqueueThemeSongs,
                        onPlayDeviceFile = { f ->
                            viewModel.playDeviceFile(f, launchPlayer())
                        },
                        onDeleteDeviceFile = { f -> deleteCandidate = f },
                        onOpenCharacter = viewModel::openCharacter,
                        blocks = extraBlocks,
                        similar = similarTitles,
                        onOpenSimilar = { item ->
                            val directId = item.sourceMediaId ?: item.localMediaId
                            if (directId != null) onOpenMedia(directId)
                            else onSearchRelated(item.title)
                        },
                        axes = axes,
                    )
                }
            }

            fun LazyListScope.emitHeroAndInfoItems(includeInfo: Boolean = true) {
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
                        onOpenBrowser = { url -> openExternal(context, url) },
                    )
                }

                item {
                    DetailsHeroHeader(
                        state = state, posterGlow = posterGlow,
                        isLocal = viewModel.isLocal, skin = detailsVariant,
                        axes = axes,
                    )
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
                            onToggleFavorite = viewModel::toggleFavorite,
                            onPlayMain = {
                                if (state.resumeEpisodeId != null) viewModel.playResume(onReady = launchPlayer())
                                else playTarget?.let { viewModel.playEpisode(it, onReady = launchPlayer()) }
                            },
                            onSearchSources = { state.details?.title?.let(onSearchRelated) },
                            axes = axes,
                        )
                    }
                    item(key = "details_availability") {
                        // §tranche14-O : état de disponibilité sur la fiche,
                        // calculé localement (hors-ligne, bibliothèque, à voir).
                        val downloadedCount = state.episodes.count {
                            viewModel.downloadedFor(it.id) != null
                        }
                        val unseen = state.episodes.count { it.id !in watchedIds }
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement =
                                androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            dev.endlesssea.app.ui.plus.AvailabilityBadge(
                                state = dev.endlesssea.app.ui.plus.availabilityOf(
                                    offline = viewModel.isLocal || downloadedCount > 0,
                                    inLibrary = state.inLibrary,
                                    progress = if (state.episodes.isEmpty()) {
                                        null
                                    } else {
                                        watchedIds.size.toFloat() /
                                            state.episodes.size.toFloat()
                                    },
                                    unseenCount = unseen.takeIf { state.inLibrary },
                                    sourceHealthy = null,
                                ),
                            )
                            if (downloadedCount > 0) {
                                androidx.compose.material3.Text(
                                    t("$downloadedCount épisode(s) hors-ligne"),
                                    style = androidx.compose.material3.MaterialTheme
                                        .typography.bodySmall,
                                    color = DetailsGlassPalette.MutedText,
                                )
                            }
                        }
                    }
                    if (!twoPaneTablet && axes.tabStyle in
                        setOf("top", "overview_episodes")
                    ) {
                        item(key = "details_top_tabs") {
                            DetailsTopTabs(
                                selectedTab = selectedDetailTab,
                                onSelectTab = { selectedDetailTab = it },
                                overviewLabels =
                                    axes.tabStyle == "overview_episodes",
                            )
                        }
                    }
                    if (detailsProgressOn && state.episodes.isNotEmpty()) {
                        item(key = "details_max13a_progress") {
                            val summary = remember(state.episodes, watchedIds, state.details?.durationMin) {
                                val durations = state.episodes.mapNotNull { ep ->
                                    ep.durationMs?.takeIf { it > 0L }?.div(60_000L)
                                }.ifEmpty {
                                    listOfNotNull(
                                        state.details?.durationMin?.toLong()
                                            ?.takeIf { it > 0L },
                                    )
                                }
                                DetailsProgressLogic.summarize(
                                    episodeIds = state.episodes.map { it.id },
                                    watchedIds = watchedIds,
                                    knownDurationsMinutes = durations,
                                )
                            }
                            summary?.let { sum ->
                                val nextEp = sum.nextUnwatchedIndex
                                    ?.let { state.episodes.getOrNull(it) }
                                DetailsProgressCard(
                                    summary = sum,
                                    nextEpisodeLabel = nextEp?.let { ep ->
                                        val num = if (ep.number.isFinite()) {
                                            ep.number.toInt().toString()
                                        } else "?"
                                        "Épisode $num" +
                                            (ep.title?.takeIf { it.isNotBlank() }
                                                ?.let { " · $it" } ?: "")
                                    },
                                )
                            }
                        }
                    }
                    if (includeInfo &&
                        (twoPaneTablet || singleScroll || selectedDetailTab == 0)
                    ) {
                        emitInfoItems()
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
                        if (allSerieEpisodes.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            EpisodeViewModeBar(
                                mode = episodeViewMode,
                                onSelect = { chosen ->
                                    episodeViewModeId = chosen.id
                                    episodeViewPrefs.edit()
                                        .putString("mode", chosen.id).apply()
                                },
                            )
                        }
                    }

                    if (movieEpisodes.isNotEmpty()) {
                        item {
                            Text(t("Film"), style = MaterialTheme.typography.titleSmall, color = DetailsGlassPalette.SkyAccent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        }
                        val movieKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                            .stableLazyKeys(movieEpisodes.map { it.id }, prefix = "movie")
                        itemsIndexed(
                            movieEpisodes,
                            key = { index, _ -> movieKeys[index] },
                        ) { _, ep ->
                            val df = viewModel.downloadedFor(ep.id)
                            EpisodeRowCard(
                                episode = displayEpisode(ep),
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
                                mediaId = mediaId,
                                langBadge = episodeLangBadge(ep),
                                density = episodeDensity,
                                mediaTitle = state.details?.title,
                                selectionMode = episodeSelectionMode,
                                selected = ep.id in selectedEpisodeIds,
                                onSelectionToggle = { selectedEpisodeIds = selectionAfterTap((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds, ep.id) },
                                onLongSelect = { episodeSelectionMode = true; selectedEpisodeIds = selectedEpisodeIds + ep.id },
                            )
                        }
                    }

                    if (episodeViewMode.isTile) {
                        // §chantier-K : grille/cases/couverture — rangées de
                        // tuiles dans la même LazyColumn (clés stables par
                        // premier épisode de rangée, sélection inchangée).
                        val columns = DetailsVariant.episodeColumns(
                            episodeViewMode, episodePaneWidthDp,
                        )
                        val rows = DetailsVariant.episodeRows(serieEpisodes, columns)
                        val rowKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                            .stableLazyKeys(
                                rows.map { it.firstOrNull()?.id.orEmpty() },
                                prefix = "ep-row",
                            )
                        itemsIndexed(rows, key = { index, _ -> rowKeys[index] }) { _, row ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                row.forEach { ep ->
                                    val df = viewModel.downloadedFor(ep.id)
                                    Box(Modifier.weight(1f)) {
                                        EpisodeTileCard(
                                            episode = displayEpisode(ep),
                                            mode = episodeViewMode,
                                            loading = state.linksLoadingEpisode == ep.id,
                                            onPlay = { viewModel.openEpisode(ep, launchPlayer()) {} },
                                            downloaded = df?.managedDownload == true,
                                            watched = ep.id in watchedIds,
                                            localVideo = viewModel.isLocal ||
                                                (df != null && !df.managedDownload),
                                            localThumbUri = df?.targetUri,
                                            canDownload = !viewModel.isLocal,
                                            localVideoBytes = df?.sizeBytes ?: 0L,
                                            onEdit = if (viewModel.isLocal) {
                                                ({ localTool = "episode:${ep.id}" })
                                            } else {
                                                null
                                            },
                                            onDownload = {
                                                if (df != null && df.managedDownload) {
                                                    deleteCandidate = df
                                                } else if (!viewModel.isLocal) {
                                                    downloadSheetEpisode = ep
                                                }
                                            },
                                            langBadge = episodeLangBadge(ep),
                                            mediaId = mediaId,
                                            selectionMode = episodeSelectionMode,
                                            selected = ep.id in selectedEpisodeIds,
                                            onSelectionToggle = {
                                                selectedEpisodeIds = selectionAfterTap(
                                                    (movieEpisodes + serieEpisodes).map { it.id },
                                                    selectedEpisodeIds, ep.id,
                                                )
                                            },
                                            onLongSelect = {
                                                episodeSelectionMode = true
                                                selectedEpisodeIds = selectedEpisodeIds + ep.id
                                            },
                                        )
                                    }
                                }
                                repeat(columns - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        val episodeKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                            .stableLazyKeys(serieEpisodes.map { it.id }, prefix = "ep")
                        itemsIndexed(
                            serieEpisodes,
                            key = { index, _ -> episodeKeys[index] },
                        ) { _, ep ->
                        val df = viewModel.downloadedFor(ep.id)
                        EpisodeRowCard(
                            episode = displayEpisode(ep),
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
                            mediaId = mediaId,
                            density = if (episodeViewMode ==
                                DetailsVariant.EpisodeViewMode.COMPACT
                            ) {
                                DetailsVariant.EpisodeDensity.COMPACT
                            } else {
                                episodeDensity
                            },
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
                        modifier = Modifier.weight(
                            if (axes.layoutStyle == "side_panel") 0.38f else 0.45f,
                        ).fillMaxHeight().esFocusRestorer(),
                        contentPadding = PaddingValues(bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        emitHeroAndInfoItems()
                        state.error?.let { err ->
                            item { Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(
                            if (axes.layoutStyle == "side_panel") 0.62f else 0.55f,
                        ).fillMaxHeight().statusBarsPadding().esFocusRestorer(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = if (episodeSelectionMode) 176.dp else 48.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        emitEpisodesItems()
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.esFocusRestorer(),
                    contentPadding = PaddingValues(
                        bottom = when {
                            episodeSelectionMode -> 176.dp
                            axes.tabStyle == "floating" -> 112.dp
                            else -> 48.dp
                        },
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    emitHeroAndInfoItems(
                        includeInfo = axes.tabStyle != "episodes_first",
                    )
                    if (state.details != null || !state.loading) {
                        when {
                            axes.tabStyle == "episodes_first" -> {
                                emitEpisodesItems()
                                emitInfoItems()
                            }
                            singleScroll -> emitEpisodesItems()
                            selectedDetailTab == 1 -> emitEpisodesItems()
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
        } else if (!twoPaneTablet && axes.tabStyle == "floating") {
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

    val characterProfile by viewModel.characterProfile.collectAsStateWithLifecycle()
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
        val cats by viewModel.customCategories.collectAsStateWithLifecycle()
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
    val serverChoice by viewModel.serverChoice.collectAsStateWithLifecycle()
    serverChoice?.let { request ->
        var rememberChoice by remember(request) { mutableStateOf(false) }
        ModalBottomSheet(onDismissRequest = { viewModel.dismissServerChoice() }) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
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
                        headlineContent = { Text(option.server) },
                        supportingContent = {
                            val detail = buildList {
                                add("${option.links.size} ${if (option.links.size > 1) t("liens") else t("lien")}")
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
            Text(t("Métadonnées"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            MetadataCard(viewModel = viewModel, onOpenAccounts = onOpenTrackers)
            Spacer(Modifier.height(24.dp))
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
            errorMessage = state.message,
            scheduleHoursLabel = scheduleHoursLabel,
            onDismiss = { downloadSheetEpisode = null },
            onReload = { viewModel.reloadLinks(ep) },
            onEnqueue = { link, offPeak -> viewModel.enqueue(ep, link, scheduleOffPeak = offPeak); downloadSheetEpisode = null; onDownloadQueued() },
            onEnqueueAllAudio = { offPeak -> viewModel.enqueueAllAudio(ep, scheduleOffPeak = offPeak); downloadSheetEpisode = null; onDownloadQueued() },
            onDownloadSubtitle = { link, track -> viewModel.downloadEpisodeSubtitle(epTitle, track, link.headers) },
            // §tranche14-O : clé anti-doublon commune fiche/carte.
            mediaId = mediaId,
        )
    }
    if (serverOrderDialog) {
        val scanProgress by viewModel.batchScanProgress.collectAsStateWithLifecycle()
        val storedOrder by viewModel.serverOrder.collectAsStateWithLifecycle()
        val storedRanks by viewModel.serverRanks.collectAsStateWithLifecycle()
        val downloadCriteria by viewModel.downloadPriorityOrder.collectAsStateWithLifecycle()
        val preferDirect by viewModel.preferDirectDownload.collectAsStateWithLifecycle()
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
