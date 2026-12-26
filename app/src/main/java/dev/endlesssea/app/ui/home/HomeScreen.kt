package dev.endlesssea.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.CatalogLoadingSkeleton
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.LocalSectionMenu
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.config.LocalUiConfig
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.max13a.DiscoveryLogic
import dev.endlesssea.app.max13a.Max13aPrefs
import dev.endlesssea.app.max13a.MaterialPickerSection
import dev.endlesssea.app.max13a.Max13aToggle
import dev.endlesssea.app.max13a.SurpriseCard
import dev.endlesssea.app.max13a.rememberMax13aBool

/**
 * Accueil éditorial en verre dépoli :
 * barre de sources sans recherche dupliquée, bannière dynamique, raccourcis actifs,
 * reprise de lecture et étagères des extensions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onMediaClick: (String) -> Unit,
    onSearch: () -> Unit = {},
    // §nettoyage : « onOpenSettings » a ete retire. L'ecran ne l'appelait
    // nulle part, mais NavGraph le fournissait : un lecteur en deduisait
    // qu'un chemin vers les reglages existait ici, et un futur bouton
    // aurait pu s'y brancher en croyant le cablage fait.
    onSeeAll: (String, String) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = hiltViewModel(),
    onContinue: (ContinueItemUi) -> Unit = { onMediaClick(it.id) },
    onOpenContinueDetails: (ContinueItemUi) -> Unit = { onMediaClick(it.mediaId) },
    onOpenAgenda: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenSavedSearch: (String, String) -> Unit = { _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var providerSheetOpen by remember { mutableStateOf(false) }
    var visibleProviderCount by remember { mutableIntStateOf(10) }
    var sectionEditorOpen by remember { mutableStateOf(false) }
    // §tranche14-O : options par rangée + fond rotatif / écransaver opt-in.
    val plusContext = androidx.compose.ui.platform.LocalContext.current
    var rowOptionsMap by remember {
        mutableStateOf(dev.endlesssea.app.ui.plus.PlusPrefs.allRowOptions(plusContext))
    }
    var rowOptionsFor by remember { mutableStateOf<HomeRowUi?>(null) }
    var screensaverShown by remember { mutableStateOf(false) }
    var screensaverReset by remember { mutableStateOf(0) }
    // Renommage de rangée en cours (clé + texte saisi), dans l'éditeur.
    var renamingKey by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    val carouselStyle by UiTuning.carouselStyle.collectAsStateWithLifecycle()
    val healthReports by viewModel.healthReports.collectAsStateWithLifecycle()
    val sectionPrefs by viewModel.sectionPrefs.collectAsStateWithLifecycle()
    val compassEnabled by viewModel.compassEnabled.collectAsStateWithLifecycle()
    val memoriesEnabled by viewModel.memoriesEnabled.collectAsStateWithLifecycle()
    val weeklyGoalTarget by viewModel.weeklyGoalTarget.collectAsStateWithLifecycle()
    // §max13-A : opt-in découverte/matériau (défaut = accueil actuel).
    val (dedupRowsOn, setDedupRowsOn) = rememberMax13aBool(Max13aPrefs.KEY_DEDUP_ROWS)
    val (surpriseOn, setSurpriseOn) = rememberMax13aBool(Max13aPrefs.KEY_SURPRISE)
    val (reasonsOn, setReasonsOn) = rememberMax13aBool(Max13aPrefs.KEY_REASONS)
    val (heroRotationOn, setHeroRotationOn) = rememberMax13aBool(Max13aPrefs.KEY_HERO_ROTATION)
    val max13aContext = androidx.compose.ui.platform.LocalContext.current
    var max13aRefresh by remember { mutableStateOf(0) }
    val hiddenIds = remember(max13aRefresh) { Max13aPrefs.hiddenIds(max13aContext) }
    val snoozedIds = remember(max13aRefresh) {
        Max13aPrefs.snoozes(max13aContext, System.currentTimeMillis()).keys
    }
    var surpriseSeed by remember { mutableStateOf(0L) }
    var surpriseMood by remember { mutableStateOf(DiscoveryLogic.Mood.ANY) }
    var surpriseAvoid by remember { mutableStateOf<Set<String>>(emptySet()) }
    // §tranche15-C : file, nouveautés à trier, rangées personnalisées.
    var surfacesRefresh by remember { mutableStateOf(0) }
    var customSectionEditorOpen by remember { mutableStateOf(false) }
    var surfacesFeedback by remember { mutableStateOf<String?>(null) }
    val sectionMenu = LocalSectionMenu.current

    val providerRequest by HomeUiBus.providerSheetRequest.collectAsStateWithLifecycle()
    LaunchedEffect(providerRequest) {
        if (providerRequest > 0) providerSheetOpen = true
    }
    LaunchedEffect(state.sourceFilter, state.sources) {
        HomeUiBus.publishProvider(
            state.sources.firstOrNull { it.first == state.sourceFilter }?.second ?: "Toutes mes sources",
            state.sourceFilter,
        )
    }
    // §tranche2 : config composable lue via LocalUiConfig, avec repli legacy
    // pour les variantes que le legacy représente (aucun défaut ne change).
    val uiConfig = LocalUiConfig.current
    val homeVariant = HomeVariants.normalize(uiConfig.choices["home"])
    val homeParams = homeRenderParams(homeVariant, uiConfig.params["home"].orEmpty())
    val carouselParams = uiConfig.params["carousel"].orEmpty()
    val homeRowMaxItems = uiConfig.params["home"]?.get("row_max_items")
        ?.toIntOrNull()?.coerceIn(0, 40) ?: 0
    val homeShowRowCount = when (
        uiConfig.params["home"]?.get("show_row_count")?.trim()?.lowercase()
    ) {
        "off", "false", "0", "non" -> false
        else -> true
    }
    val carouselVariant = CarouselVariants.effective(uiConfig.choices["carousel"], carouselStyle)
    val heroCarousel = effectiveHeroCarousel(homeVariant, carouselVariant)
    val animationsOn = LocalAppMotion.current.loop &&
        uiConfig.choices["motion"] != "disabled"
    val blocks = remember(sectionPrefs, uiConfig.params, homeVariant) {
        // Amorces de variante, seulement si l'utilisateur n'a jamais
        // personnalisé ses blocs (resolve ignore les params sinon) :
        // board = reprises/collections d'abord, minimal = peu de blocs.
        // Amorces portées par la variante (board/minimal historiques
        // inchangées, nouvelles variantes tranche 14) ; un document
        // avec des params de blocs explicites gagne toujours.
        val seed = buildMap {
            homeParams.seedBlocks?.let { put("blocks", it) }
            homeParams.seedHiddenBlocks?.let { put("hidden_blocks", it) }
        }
        HomeBlocks.resolve(
            sectionPrefs,
            uiConfig.params["home"].orEmpty().ifEmpty { seed },
        )
    }
    val collections = remember(sectionPrefs) { HomeCollections.collections(sectionPrefs) }
    val savedSearches = remember(sectionPrefs) { HomeCollections.savedSearches(sectionPrefs) }
    // Actualisation bornée des recherches épinglées (≥ 6 h, voir ViewModel).
    val savedSearchesEnabled = blocks.firstOrNull {
        it.kind == HomeBlockKind.SAVED_SEARCHES
    }?.enabled == true
    LaunchedEffect(savedSearchesEnabled, savedSearches.size) {
        if (savedSearchesEnabled && savedSearches.isNotEmpty()) {
            viewModel.refreshSavedSearches()
        }
    }
    // Style/spec de carte résolus une fois pour toutes les rangées (ES-050).
    val homeCardStyle by UiTuning.cardStyle.collectAsStateWithLifecycle()
    val homeCardSpecJson by UiTuning.cardSpecJson.collectAsStateWithLifecycle()
    val homeCardSpec = remember(homeCardStyle, homeCardSpecJson) {
        UiTuning.cardSpecFor(homeCardStyle)
    }
    // Suggestions du bloc « Pour vous » : même moteur local que l'écran dédié.
    val forYouItems = remember(
        state.remoteRows, state.recent, state.favorites, state.continueWatching,
    ) {
        val pool = state.remoteRows.flatMap { it.items }.distinctBy { it.id }
        val profile = SuggestionEngine.buildTasteProfile(
            watchedGenres = state.recent.map { it.genres },
            favoriteGenres = state.favorites.map { it.genres },
        )
        val seen = buildSet {
            addAll(state.recent.map { it.id })
            addAll(state.favorites.map { it.id })
            addAll(state.continueWatching.map { it.mediaId })
        }
        val ranked = SuggestionEngine.rank(
            candidates = pool.map {
                SuggestionEngine.Candidate(id = it.id, genres = it.genres, rating = it.rating)
            },
            profile = profile,
            excludeIds = seen,
        )
        val byId = pool.associateBy { it.id }
        ranked.mapNotNull { byId[it.id] }.take(12)
    }

    // L'indicateur suivait `state.loading`, vrai aussi pour les chargements de
    // fond et au tout premier affichage : il surgissait sans qu'on ait tire, et
    // se figeait par-dessus la barre du haut. Il ne repond plus qu'a un geste
    // de l'utilisateur, et se place sous la barre d'etat.
    var pullRequested by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) {
        if (!state.loading) pullRequested = false
    }
    val refreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = pullRequested && state.loading,
        state = refreshState,
        onRefresh = {
            pullRequested = true
            viewModel.loadLocalRows()
            viewModel.loadRemote(force = true)
            viewModel.publishSources()
        },
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = pullRequested && state.loading,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        val builtRows = when {
            state.sourceFilter == "LOCAL" -> state.localRows
            state.sourceFilter == "ALL" -> state.remoteRows + state.localRows
            else -> state.remoteRows.filter { it.sourcePkg == state.sourceFilter }
        }
        // §accueil : l'ordre, le masquage et le renommage choisis par
        // l'utilisateur s'appliquent ici, apres la construction des rangees.
        val sectionRows = HomeSectionPrefs.apply(builtRows, sectionPrefs)
        // §max13-A : titres « pas pour moi » toujours retirés ; doublons
        // inter-rangées retirés seulement si l'opt-in est actif.
        val noHiddenRows = if (hiddenIds.isEmpty()) sectionRows else sectionRows
            .map { row -> row.copy(items = row.items.filter { it.id !in hiddenIds }) }
            .filter { it.items.isNotEmpty() }
        val dedupedRows = if (!dedupRowsOn) noHiddenRows else {
            val deduped = DiscoveryLogic.dedupRows(
                rows = noHiddenRows.map { it.items },
                keyOf = { DiscoveryLogic.RowItem(it.id, it.title, it.year) },
                exemptIds = state.pinned.map { it.id }.toSet(),
            )
            // dedupRows peut retirer une rangée vide : réaligner par contenu.
            var cursor = 0
            noHiddenRows.mapNotNull { row ->
                val next = deduped.getOrNull(cursor)
                if (next != null && next.firstOrNull()?.let { first ->
                        row.items.any { it.id == first.id }
                    } == true) {
                    cursor++
                    row.copy(items = next)
                } else null
            }
        }
        // §tranche14-O : rangées épinglées d'abord, ordre relatif conservé.
        val visibleRows = dev.endlesssea.app.ui.plus.applyRowOptions(dedupedRows) { row ->
            rowOptionsMap[HomeSectionPrefs.keyOf(row)]
                ?: dev.endlesssea.app.ui.plus.RowDisplayOptions()
        }
        val continueVisible = state.continueWatching.filter {
            it.mediaId !in snoozedIds && it.id !in snoozedIds
        }
        val featuredItems = if (!heroRotationOn) state.featured else {
            val byId = state.featured.associateBy { it.id }
            DiscoveryLogic.rotateHero(
                state.featured.map {
                    DiscoveryLogic.Candidate(it.id, it.title, it.genres, it.rating, it.year)
                },
                java.time.LocalDate.now().toEpochDay(),
            ).mapNotNull { byId[it.id] }
        }

        // Source/tri du hero (params carousel) : défaut = à la une,
        // ordre d'arrivée, rendu actuel inchangé.
        val heroItems = selectHeroItems(
            params = carouselParams,
            featured = featuredItems,
            collections = collections.filter { it.enabled }
                .flatMap { HomeCollections.evaluate(it, state.libraryPool) },
            savedSearches = savedSearches.filter { it.enabled }
                .flatMap { it.items },
            recent = state.recent,
            favorites = state.favorites,
        )

        // §tranche14-O : fond rotatif opt-in, affiches favorites locales.
        if (dev.endlesssea.app.ui.plus.PlusPrefs.rotatingBackgroundEnabled(plusContext)) {
            dev.endlesssea.app.ui.plus.RotatingPosterBackground(
                posterUrls = state.favorites.mapNotNull { it.bannerUrl ?: it.posterUrl },
                intervalMs = dev.endlesssea.app.ui.plus.PlusPrefs
                    .rotatingBackgroundIntervalMs(plusContext),
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().esFocusRestorer(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(homeParams.sectionSpacingDp.dp),
        ) {
            val immersiveHero = heroItems.isNotEmpty() &&
                carouselIsImmersive(heroCarousel)
            if (immersiveHero) {
                item(key = "home_immersive_hero") {
                    // Les grands carrousels deviennent un vrai hero : image
                    // plein écran en haut, barre d'accueil superposée plutôt
                    // qu'une grosse carte repoussée sous la barre.
                    Box(Modifier.fillMaxWidth()) {
                        HomeHeroCarousel(
                            variant = heroCarousel,
                            items = heroItems,
                            autoScroll = state.bannerAutoScroll && animationsOn,
                            heroScale = homeParams.heroScale,
                            onClick = onMediaClick,
                            onPlay = onMediaClick,
                            onAdd = { viewModel.onAddToLibrary(it) },
                            params = carouselParams,
                            immersive = true,
                        )
                        HomeTopBar(
                            activeExtensionName = state.sources
                                .firstOrNull { it.first == state.sourceFilter }?.second,
                            extensionCount = state.sources.size,
                            onOpenSearch = onSearch,
                            onOpenMenu = { providerSheetOpen = true },
                            compact = homeParams.compactTopBar,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            } else {
                item(key = "home_top_bar") {
                    HomeTopBar(
                        activeExtensionName = state.sources
                            .firstOrNull { it.first == state.sourceFilter }?.second,
                        extensionCount = state.sources.size,
                        onOpenSearch = onSearch,
                        onOpenMenu = { providerSheetOpen = true },
                        compact = homeParams.compactTopBar,
                    )
                }

                item(key = "home_hero") {
                    key(state.sourceFilter) {
                        when {
                            heroCarousel != "none" && heroItems.isNotEmpty() ->
                                HomeHeroCarousel(
                                    variant = heroCarousel,
                                    items = heroItems,
                                    autoScroll = state.bannerAutoScroll && animationsOn,
                                    heroScale = homeParams.heroScale,
                                    onClick = onMediaClick,
                                    onPlay = onMediaClick,
                                    onAdd = { viewModel.onAddToLibrary(it) },
                                    params = carouselParams,
                                )
                            state.loading && visibleRows.isEmpty() ->
                                Box(
                                    Modifier.fillMaxWidth().height(300.dp),
                                    contentAlignment = Alignment.Center,
                                ) { CatalogLoadingSkeleton() }
                            visibleRows.isEmpty() && state.continueWatching.isEmpty() ->
                                EmptyHome(
                                    onBrowseExtensions = sectionMenu.extensions,
                                    extensionCount = state.extensionCount,
                                    availability = state.networkAvailability,
                                    onOpenDownloads = onOpenDownloads,
                                    onRetry = { viewModel.loadRemote(force = true) },
                                )
                            else -> Unit
                        }
                    }
                }
            }

            // §balayage-I : sources indisponibles dites, avec réessai —
            // plus d'accueil vide muet quand tout a échoué.
            if (!state.loading && state.unavailableSources.isNotEmpty()) {
                item(key = "home_unavailable_sources") {
                    // Carte d'erreur partagée : annonce TalkBack, cible
                    // Réessayer 48 dp, même rendu que les autres écrans.
                    dev.endlesssea.app.ui.components.EsErrorCard(
                        message = dev.endlesssea.app.i18n.t("Sources indisponibles : ") +
                            state.unavailableSources.joinToString(", ") +
                            ". " + dev.endlesssea.app.i18n.t(
                                "Votre bibliothèque locale, vos téléchargements et votre historique restent disponibles hors ligne.",
                            ),
                        onRetry = { viewModel.loadRemote(force = true) },
                        retryLabel = dev.endlesssea.app.i18n.t("Réessayer"),
                    )
                }
            }

            // §chantier-L : cartes opt-in (désactivées par défaut).
            if (compassEnabled && state.continueWatching.isNotEmpty()) {
                item(key = "home_compass") {
                    ResumeCompassCard(state.continueWatching, onContinue)
                }
            }
            if (memoriesEnabled && state.memoryEvents.isNotEmpty()) {
                item(key = "home_memories") {
                    WatchMemoriesCard(state.memoryEvents, onMediaClick)
                }
            }
            if (weeklyGoalTarget > 0) {
                item(key = "home_weekly_goal") {
                    WeeklyGoalCard(weeklyGoalTarget, state.weeklyWatchedTitles)
                }
            }
            if (surpriseOn) {
                item(key = "home_max13a_surprise") {
                    val pool = (state.remoteRows.flatMap { it.items } + state.recent)
                        .distinctBy { it.id }
                    val profile = SuggestionEngine.buildTasteProfile(
                        watchedGenres = state.recent.map { it.genres },
                        favoriteGenres = state.favorites.map { it.genres },
                    )
                    val seenIds = buildSet {
                        addAll(state.recent.map { it.id })
                        addAll(state.favorites.map { it.id })
                        addAll(state.continueWatching.map { it.mediaId })
                        addAll(hiddenIds)
                    }
                    val pick = remember(pool, profile, seenIds, surpriseAvoid, surpriseMood, surpriseSeed) {
                        DiscoveryLogic.surprise(
                            candidates = pool.map {
                                DiscoveryLogic.Candidate(it.id, it.title, it.genres, it.rating, it.year)
                            },
                            tasteProfile = profile,
                            excludeIds = seenIds,
                            avoidIds = surpriseAvoid,
                            mood = surpriseMood,
                            seed = surpriseSeed,
                            currentYear = java.time.LocalDate.now().year,
                        )
                    }
                    SurpriseCard(
                        title = pick?.candidate?.title,
                        reasonFr = pick?.reasonFr,
                        mood = surpriseMood,
                        onMood = { surpriseMood = it; surpriseSeed += 1 },
                        onOpen = { pick?.let { onMediaClick(it.candidate.id) } },
                        onAnother = {
                            pick?.let { surpriseAvoid = surpriseAvoid + it.candidate.id }
                            surpriseSeed += 1
                        },
                        onNotForMe = {
                            pick?.let {
                                Max13aPrefs.hideId(max13aContext, it.candidate.id)
                                max13aRefresh += 1
                            }
                            surpriseSeed += 1
                        },
                    )
                }
            }

            // §tranche15-C : surfaces branchées de bout en bout.
            if (state.nextUp.isNotEmpty()) {
                item(key = "home_next_up") {
                    dev.endlesssea.app.ui.surfaces.NextUpRow(
                        items = state.nextUp,
                        onOpen = onMediaClick,
                        onQueue = { item ->
                            val already = dev.endlesssea.app.ui.surfaces.SurfacesStore.enqueue(
                                plusContext,
                                dev.endlesssea.app.crossapp.QueueEntry(
                                    id = "queue:${item.candidate.mediaId}",
                                    titleId = item.candidate.mediaId,
                                    title = item.candidate.title,
                                    episodeLabel = item.reasonFr,
                                    addedAtMs = System.currentTimeMillis(),
                                    origin = "next_up",
                                ),
                            )
                            surfacesFeedback = if (already) {
                                t("Déjà dans votre file, déplacé en fin de file.")
                            } else {
                                t("Ajouté à votre file à suivre.")
                            }
                            surfacesRefresh += 1
                        },
                    )
                }
            }
            item(key = "home_surfaces_queue_inbox") {
                val inboxItems = remember(state.nextUp, surfacesRefresh) {
                    val stored = dev.endlesssea.app.ui.surfaces.SurfacesStore.inbox(plusContext)
                    val storedById = stored.associateBy { it.id }
                    val generated = state.nextUp.map { item ->
                        val id = "inbox:${item.candidate.mediaId}"
                        storedById[id] ?: dev.endlesssea.app.crossapp.InboxItem(
                            id = id,
                            titleId = item.candidate.mediaId,
                            title = item.candidate.title,
                            episodeLabel = item.reasonFr,
                            arrivedAtMs = item.candidate.lastWatchedAtMs
                                .takeIf { it > 0L } ?: System.currentTimeMillis(),
                        )
                    }
                    // Les états stockés (reporté/ignoré/épinglé) survivent ;
                    // les titres qui ne sont plus « à suivre » sortent.
                    generated
                }
                Column {
                    dev.endlesssea.app.ui.surfaces.InboxCard(
                        items = inboxItems,
                        onOpen = onMediaClick,
                        onChange = { next ->
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .saveInbox(plusContext, next)
                            surfacesRefresh += 1
                        },
                        onQueue = { item ->
                            dev.endlesssea.app.ui.surfaces.SurfacesStore.enqueue(
                                plusContext,
                                dev.endlesssea.app.crossapp.QueueEntry(
                                    id = "queue:${item.titleId}",
                                    titleId = item.titleId,
                                    title = item.title,
                                    episodeLabel = item.episodeLabel,
                                    addedAtMs = System.currentTimeMillis(),
                                    origin = "inbox",
                                ),
                            )
                            surfacesFeedback = t("Ajouté à votre file à suivre.")
                        },
                    )
                    if (state.favorites.isNotEmpty()) {
                        dev.endlesssea.app.ui.surfaces.FavoritePickCard(
                            favorites = state.favorites,
                            onOpen = onMediaClick,
                        )
                    }
                    surfacesFeedback?.let { message ->
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            // Rangées personnalisées par genres/tags/requête (aperçu avant création).
            item(key = "home_custom_sections") {
                val sections = remember(surfacesRefresh) {
                    dev.endlesssea.app.ui.surfaces.SurfacesStore.customSections(plusContext)
                }
                val pool = remember(visibleRows, state.recent, state.favorites, state.libraryPool) {
                    (visibleRows.flatMap { it.items } + state.recent + state.favorites +
                        state.libraryPool.map { it.item }).distinctBy { it.id }
                }
                val candidates = pool.map { item ->
                    dev.endlesssea.app.refplus.SectionsPersonnalisees.Candidat(
                        id = item.id, titre = item.title, genres = item.genres,
                        note = item.rating, popularite = ((item.rating ?: 0.0) * 10).toInt(),
                        horodatageMs = item.addedAt ?: 0L,
                    )
                }
                Column {
                    sections.filter { it.active }.forEach { section ->
                        val filled = dev.endlesssea.app.refplus.SectionsPersonnalisees
                            .remplir(section, candidates, max = 24)
                        val byId = pool.associateBy { it.id }
                        val items = filled.mapNotNull { byId[it.id] }
                        if (items.isNotEmpty()) {
                            MediaRow(
                                title = section.titre,
                                items = items,
                                onMediaClick = onMediaClick,
                                compact = homeParams.compactRows,
                                cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = homeRowMaxItems,
                                showCount = homeShowRowCount,
                            )
                        }
                    }
                    // La gestion des rangées ne vit plus au milieu de
                    // l'accueil. Les rangées actives restent rendues ici ;
                    // création, visibilité et suppression sont regroupées dans
                    // l'éditeur de l'accueil, là où l'utilisateur les cherche.
                }
                if (customSectionEditorOpen) {
                    dev.endlesssea.app.ui.surfaces.CustomSectionEditor(
                        existing = sections,
                        previewCount = { section ->
                            dev.endlesssea.app.refplus.SectionsPersonnalisees
                                .remplir(section, candidates, max = 500).size
                        },
                        onSave = { section ->
                            dev.endlesssea.app.ui.surfaces.SurfacesStore.saveCustomSections(
                                plusContext, sections + section,
                            )
                            customSectionEditorOpen = false
                            surfacesFeedback = t("Rangée créée : elle apparaît ci-dessus dès qu'elle contient des titres.")
                            surfacesRefresh += 1
                        },
                        onDismiss = { customSectionEditorOpen = false },
                    )
                }
            }

            // §tranche2 : blocs ordonnables/masquables. Par défaut seuls
            // « Reprendre » et les rangées sont actifs : l'accueil historique
            // est inchangé. Un bloc vide est absent, jamais un placeholder.
            blocks.filter { it.enabled }.forEach { block ->
                when (block.kind) {
                    HomeBlockKind.SHORTCUTS -> item(key = "block_shortcuts") {
                        HomeShortcutsBlock(
                            onSearch = onSearch,
                            onCalendar = { onOpenAgenda("programme") },
                            onDownloads = onOpenDownloads,
                            onForYou = sectionMenu.suggestions,
                            onHistory = sectionMenu.history,
                            onExtensions = sectionMenu.extensions,
                            onSettings = sectionMenu.settings,
                        )
                    }
                    HomeBlockKind.CONTINUE -> if (continueVisible.isNotEmpty()) {
                        item(key = "home_continue") {
                            ContinueWatchingRow(
                                items = continueVisible,
                                onContinue = onContinue,
                                onOpenDetails = onOpenContinueDetails,
                                onDeleteHistory = viewModel::deleteHistoryEntry,
                                onOpenHistory = sectionMenu.history,
                                onSnooze = { item ->
                                    Max13aPrefs.snooze(
                                        max13aContext,
                                        item.mediaId.ifBlank { item.id },
                                        DiscoveryLogic.snoozeUntil(
                                            System.currentTimeMillis(), 7,
                                        ),
                                    )
                                    max13aRefresh += 1
                                },
                            )
                        }
                    }
                    HomeBlockKind.NEW -> if (state.recent.isNotEmpty()) {
                        item(key = "block_nouveautes") {
                            MediaRow(
                                title = "Nouveautés",
                                items = state.recent.distinctBy { it.id }.take(16),
                                onMediaClick = onMediaClick,
                                compact = homeParams.compactRows,
                                cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = homeRowMaxItems,
                                showCount = homeShowRowCount,
                            )
                        }
                    }
                    HomeBlockKind.FOR_YOU -> if (forYouItems.isNotEmpty()) {
                        item(key = "block_pour_vous") {
                            MediaRow(
                                title = "Pour vous",
                                items = if (!reasonsOn) forYouItems else {
                                    val profile = SuggestionEngine.buildTasteProfile(
                                        watchedGenres = state.recent.map { it.genres },
                                        favoriteGenres = state.favorites.map { it.genres },
                                    )
                                    forYouItems.map { item ->
                                        val reason = DiscoveryLogic.suggestionReason(
                                            item.genres, profile, item.rating,
                                        )
                                        if (reason == null) item else item.copy(
                                            subtitle = reason
                                                .replace("Parce que vous regardez : ", "Pour : ")
                                                .take(24),
                                        )
                                    }
                                },
                                onMediaClick = onMediaClick,
                                onSeeAll = sectionMenu.suggestions,
                                compact = homeParams.compactRows,
                                cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = homeRowMaxItems,
                                showCount = homeShowRowCount,
                            )
                        }
                    }
                    HomeBlockKind.CALENDAR -> item(key = "block_calendrier") {
                        HomeCalendarBlock(onOpen = { onOpenAgenda("programme") })
                    }
                    HomeBlockKind.DOWNLOADS -> item(key = "block_telechargements") {
                        HomeDownloadsBlock(
                            active = state.downloadsActive,
                            completed = state.downloadsCompleted,
                            titles = state.downloadTitles,
                            onOpen = onOpenDownloads,
                        )
                    }
                    HomeBlockKind.COLLECTIONS -> collections
                        .map { collection ->
                            // §restes-t2 : règle vivante réévaluée sur la
                            // bibliothèque locale ; instantané inchangé.
                            collection to HomeCollections.evaluate(
                                collection, state.libraryPool,
                            )
                        }
                        .filter { (collection, items) ->
                            collection.enabled && items.isNotEmpty()
                        }
                        .forEach { (collection, items) ->
                            item(key = "block_collection_${collection.id}") {
                                MediaRow(
                                    title = collection.name,
                                    items = items,
                                    onMediaClick = onMediaClick,
                                    onHide = {
                                        viewModel.setCollectionEnabled(collection.id, false)
                                    },
                                    compact = homeParams.compactRows,
                                    cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = homeRowMaxItems,
                                showCount = homeShowRowCount,
                                )
                            }
                        }
                    HomeBlockKind.SAVED_SEARCHES -> savedSearches
                        .filter { it.enabled && it.items.isNotEmpty() }
                        .forEach { search ->
                            item(key = "block_search_${search.id}") {
                                MediaRow(
                                    title = search.query + " · " +
                                        dev.endlesssea.app.ui.surfaces.SurfacesLogic
                                            .freshnessLabel(
                                                search.updatedAtMs,
                                                System.currentTimeMillis(),
                                            ),
                                    items = search.items,
                                    onMediaClick = onMediaClick,
                                    onSeeAll = {
                                        onOpenSavedSearch(search.query, search.sourcePkg)
                                    },
                                    onHide = {
                                        viewModel.setSavedSearchEnabled(search.id, false)
                                    },
                                    compact = homeParams.compactRows,
                                    cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = homeRowMaxItems,
                                showCount = homeShowRowCount,
                                )
                            }
                        }
                    HomeBlockKind.ROWS -> {
                        // « Ma liste » repose sur toute la bibliotheque du
                        // profil, pas uniquement sur les favoris. Elle reste
                        // donc synchronisee avec l'ecran Bibliotheque.
                        val myListItems = state.libraryPool.map { it.item }
                            .distinctBy { it.id }
                        if (myListItems.isNotEmpty()) {
                            item(key = "row-local-my-list") {
                                MediaRow(
                                    title = t("Ma liste"),
                                    items = myListItems,
                                    onMediaClick = onMediaClick,
                                    compact = homeParams.compactRows,
                                    cardStyle = homeCardStyle,
                                    cardSpec = homeCardSpec,
                                    rowStyle = homeParams.rowStyle,
                                    maxItems = homeRowMaxItems,
                                    showCount = homeShowRowCount,
                                )
                            }
                        }
                        visibleRows.forEach { row ->
                        item(key = "row-${row.sourcePkg}-${row.category}") {
                            MediaRow(
                                title = row.title,
                                items = row.items,
                                onMediaClick = onMediaClick,
                                iconUrl = row.iconUrl,
                                onSeeAll = if (row.sourcePkg == "LOCAL") {
                                    null
                                } else {
                                    { onSeeAll(row.sourcePkg, row.category) }
                                },
                                onHide = { viewModel.hideSection(HomeSectionPrefs.keyOf(row)) },
                                compact = homeParams.compactRows ||
                                    (rowOptionsMap[HomeSectionPrefs.keyOf(row)]?.compact == true),
                                cardStyle = homeCardStyle, cardSpec = homeCardSpec,
                                rowStyle = homeParams.rowStyle,
                                maxItems = dev.endlesssea.app.ui.plus.effectiveRowLimit(
                                    rowOptionsMap[HomeSectionPrefs.keyOf(row)]?.maxItems ?: 0,
                                    homeRowMaxItems,
                                ),
                                showCount = homeShowRowCount &&
                                    (rowOptionsMap[HomeSectionPrefs.keyOf(row)]?.showCount != false),
                                onOptions = { rowOptionsFor = row },
                                kindLabel = row.kind.label.takeIf {
                                    row.kind != HomeSectionKind.OTHER
                                },
                                // §chantier-K : rangée de source vide = état
                                // dit + actions, jamais un titre orphelin.
                                onRetry = if (row.sourcePkg == "LOCAL") {
                                    null
                                } else {
                                    { viewModel.loadRemote(force = true) }
                                },
                                onSearchSource = if (row.sourcePkg == "LOCAL") {
                                    null
                                } else {
                                    onSearch
                                },
                            )
                        }
                        }
                    }
                    }
                }
            }
        }

        rowOptionsFor?.let { row ->
            val rowKey = HomeSectionPrefs.keyOf(row)
            dev.endlesssea.app.ui.plus.RowOptionsSheet(
                rowTitle = row.title,
                options = rowOptionsMap[rowKey]
                    ?: dev.endlesssea.app.ui.plus.RowDisplayOptions(),
                onChange = { options ->
                    dev.endlesssea.app.ui.plus.PlusPrefs
                        .setRowOptions(plusContext, rowKey, options)
                    rowOptionsMap = rowOptionsMap + (rowKey to options)
                },
                onDismiss = { rowOptionsFor = null },
            )
        }
        // §tranche14-O : écransaver bibliothèque TV, opt-in strict.
        val formFactor = dev.endlesssea.app.navigation.LocalEsFormFactor.current
        LaunchedEffect(screensaverReset, state.favorites) {
            screensaverShown = false
            if (dev.endlesssea.app.ui.plus.PlusPrefs.screensaverEnabled(plusContext) &&
                formFactor.isTelevision && state.favorites.isNotEmpty()
            ) {
                kotlinx.coroutines.delay(
                    dev.endlesssea.app.ui.plus.PlusPrefs.screensaverIdleMs(plusContext),
                )
                if (dev.endlesssea.app.ui.plus.screensaverDue(
                        enabled = true,
                        isTelevision = true,
                        idleMs = dev.endlesssea.app.ui.plus.PlusPrefs
                            .screensaverIdleMs(plusContext),
                        thresholdMs = dev.endlesssea.app.ui.plus.PlusPrefs
                            .screensaverIdleMs(plusContext),
                        hasPosters = state.favorites.any { !it.posterUrl.isNullOrBlank() },
                    )
                ) {
                    screensaverShown = true
                }
            }
        }
        if (screensaverShown) {
            dev.endlesssea.app.ui.plus.LibraryScreensaver(
                items = state.favorites,
                onDismiss = {
                    screensaverShown = false
                    screensaverReset++
                },
            )
        }
        if (providerSheetOpen) {
            ModalBottomSheet(onDismissRequest = { providerSheetOpen = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(560.dp))
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp),
                ) {
                    Text(t("Choisir le fournisseur"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        t("Quelle source alimente l'accueil « à la une » ?"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))

                    ProviderRow(
                        title = "Toutes mes sources",
                        subtitle = "Les catalogues de chaque extension fusionnés",
                        selected = state.sourceFilter == "ALL",
                        onClick = { viewModel.setSourceFilter("ALL"); providerSheetOpen = false },
                    )

                    state.sources.take(visibleProviderCount).forEach { (pkg, name, iconUrl) ->
                        ProviderRow(
                            title = name,
                            subtitle = "Catalogue de l'extension $name",
                            iconUrl = iconUrl,
                            selected = state.sourceFilter == pkg,
                            health = healthReports[pkg],
                            onClick = { viewModel.setSourceFilter(pkg); providerSheetOpen = false },
                        )
                    }
                    if (visibleProviderCount < state.sources.size) {
                        TextButton(
                            onClick = {
                                visibleProviderCount =
                                    (visibleProviderCount + 10).coerceAtMost(state.sources.size)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_providers_show_more"),
                        ) {
                            Text(
                                t("Afficher la suite") +
                                    " (${state.sources.size - visibleProviderCount})",
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = {
                            providerSheetOpen = false
                            sectionEditorOpen = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(t("Organiser les sections de l'accueil"))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { providerSheetOpen = false; sectionMenu.extensions() }) {
                            Text(t("Gérer les extensions"))
                        }
                        TextButton(onClick = { providerSheetOpen = false; sectionMenu.trackers() }) {
                            Text(t("Comptes & suivi") + " (" + dev.endlesssea.app.tracking.TrackerRegistry.LABELS.size + " " + t("services") + ")")
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        if (sectionEditorOpen) {
            val allRows = (state.remoteRows + state.localRows)
                .distinctBy(HomeSectionPrefs::keyOf)
            val visibleRows = HomeSectionPrefs.apply(allRows, sectionPrefs)
            val visibleKeys = visibleRows.map(HomeSectionPrefs::keyOf)
            val hiddenRows = allRows.filter { sectionPrefs[HomeSectionPrefs.keyOf(it)]?.enabled == false }
            var visibleManagedRows by remember(allRows.size) {
                mutableStateOf(minOf(8, visibleRows.size))
            }
            var visibleHiddenRows by remember(hiddenRows.size) {
                mutableStateOf(minOf(8, hiddenRows.size))
            }

            ModalBottomSheet(onDismissRequest = { sectionEditorOpen = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(640.dp))
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        t("Organiser les sections de l'accueil"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        t("Glissez par la poignée (appui long) ou utilisez les flèches pour choisir l'ordre des rangées."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        t("La bannière « à la une » utilise les deux premières sources activées ci-dessous, dans cet ordre."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    dev.endlesssea.app.ui.components.ReorderableColumn(
                        items = visibleRows.take(visibleManagedRows),
                        key = { HomeSectionPrefs.keyOf(it) },
                        onMove = { from, to ->
                            visibleKeys.getOrNull(from)?.let { movedKey ->
                                viewModel.moveSection(visibleKeys, movedKey, to)
                            }
                        },
                    ) { row, index, _, handle ->
                        val key = HomeSectionPrefs.keyOf(row)
                        Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Menu,
                                contentDescription = t("Glisser pour réordonner"),
                                modifier = handle.testTag("home_row_drag_$key"),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                Text(
                                    row.sourcePkg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            IconButton(
                                enabled = index > 0,
                                onClick = { viewModel.moveSection(visibleKeys, key, index - 1) },
                            ) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = t("Monter"))
                            }
                            IconButton(
                                enabled = index < visibleRows.lastIndex,
                                onClick = { viewModel.moveSection(visibleKeys, key, index + 1) },
                            ) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = t("Descendre"))
                            }
                            TextButton(onClick = { viewModel.hideSection(key) }) {
                                Text(t("Masquer"), maxLines = 1)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(start = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Switch(
                                checked = sectionPrefs[key]?.heroSource ?: true,
                                onCheckedChange = { viewModel.setSectionHeroSource(key, it) },
                                modifier = Modifier.testTag("home_hero_source_$key"),
                            )
                            Text(
                                t("À la une"),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f).padding(start = 8.dp),
                                maxLines = 1,
                            )
                            TextButton(
                                onClick = {
                                    renamingKey = key
                                    renameText = sectionPrefs[key]?.customTitle.orEmpty()
                                },
                                modifier = Modifier.testTag("home_rename_section_$key"),
                            ) {
                                Text(t("Renommer"), maxLines = 1)
                            }
                        }
                        }
                    }
                    if (visibleManagedRows < visibleRows.size) {
                        TextButton(
                            onClick = {
                                visibleManagedRows = (visibleManagedRows + 8)
                                    .coerceAtMost(visibleRows.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("home_managed_rows_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${visibleRows.size - visibleManagedRows})")
                        }
                    }
                    if (visibleRows.isEmpty()) {
                        Text(
                            t("Aucune section disponible."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    hiddenRows.take(visibleHiddenRows).forEach { row ->
                        val key = HomeSectionPrefs.keyOf(row)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                sectionPrefs[key]?.customTitle?.ifBlank { row.title } ?: row.title,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            TextButton(onClick = { viewModel.showSection(key) }) {
                                Text(t("Réafficher"), maxLines = 1)
                            }
                        }
                    }
                    if (visibleHiddenRows < hiddenRows.size) {
                        TextButton(
                            onClick = {
                                visibleHiddenRows = (visibleHiddenRows + 8)
                                    .coerceAtMost(hiddenRows.size)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("home_hidden_rows_show_more"),
                        ) {
                            Text(t("Afficher la suite") +
                                " (${hiddenRows.size - visibleHiddenRows})")
                        }
                    }
                    val customSections = remember(surfacesRefresh) {
                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                            .customSections(plusContext)
                    }
                    var visibleCustomSections by remember(customSections.size) {
                        mutableStateOf(minOf(6, customSections.size))
                    }
                    dev.endlesssea.app.ui.surfaces.SurfacesCard(
                        title = "Rangées personnalisées",
                        subtitle = if (customSections.isEmpty()) {
                            "Aucune rangée créée."
                        } else if (customSections.size == 1) {
                            "1 rangée créée."
                        } else {
                            "${customSections.size} rangées créées."
                        },
                        testTag = "home_custom_sections_manager",
                    ) {
                        customSections.take(visibleCustomSections).forEach { section ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    section.titre,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                )
                                dev.endlesssea.app.ui.components.EsToggleButton(
                                    label = t("Visible"),
                                    selected = section.active,
                                    selectedLabel = t("Visible"),
                                    onClick = {
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .saveCustomSections(
                                                plusContext,
                                                customSections.map {
                                                    if (it.titre == section.titre) {
                                                        it.copy(active = !it.active)
                                                    } else {
                                                        it
                                                    }
                                                },
                                            )
                                        surfacesRefresh += 1
                                    },
                                )
                                TextButton(
                                    onClick = {
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .saveCustomSections(
                                                plusContext,
                                                customSections.filterNot {
                                                    it.titre == section.titre
                                                },
                                            )
                                        surfacesRefresh += 1
                                    },
                                ) { Text(t("Supprimer")) }
                            }
                        }
                        if (visibleCustomSections < customSections.size) {
                            dev.endlesssea.app.ui.components.EsButton(
                                label = t("Afficher la suite") +
                                    " (${customSections.size - visibleCustomSections})",
                                onClick = {
                                    visibleCustomSections = (visibleCustomSections + 6)
                                        .coerceAtMost(customSections.size)
                                },
                                role = dev.endlesssea.app.ui.components.EsButtonRole.Ghost,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("home_custom_sections_show_more"),
                            )
                        }
                        dev.endlesssea.app.ui.components.EsButton(
                            label = t("Nouvelle rangée personnalisée"),
                            onClick = {
                                sectionEditorOpen = false
                                customSectionEditorOpen = true
                            },
                            role = dev.endlesssea.app.ui.components.EsButtonRole.Primary,
                            modifier = Modifier.testTag("home_custom_section_new"),
                        )
                    }
                    HomeBlocksEditorSection(
                        blocks = blocks,
                        collections = collections.map { collection ->
                            collection.copy(
                                items = HomeCollections.evaluate(
                                    collection, state.libraryPool,
                                ),
                            )
                        },
                        savedSearches = savedSearches,
                        favoritesCount = state.favorites.size,
                        recentCount = state.recent.size,
                        onMoveBlock = viewModel::moveBlock,
                        onMoveBlockTo = viewModel::moveBlockTo,
                        onCreateLivingCollection = viewModel::createLivingCollection,
                        availableRuleValues = HomeCollections
                            .availableRuleValues(state.libraryPool),
                        onSetBlockEnabled = viewModel::setBlockEnabled,
                        onCreateCollection = { name, fromFavorites ->
                            viewModel.createCollection(
                                name,
                                if (fromFavorites) state.favorites else state.recent,
                            )
                        },
                        onDeleteCollection = viewModel::deleteCollection,
                        onSetCollectionEnabled = viewModel::setCollectionEnabled,
                        onDuplicateCollection = viewModel::duplicateCollection,
                        libraryPool = state.libraryPool,
                        onAddSavedSearch = { query ->
                            viewModel.addSavedSearch(
                                query,
                                if (state.sourceFilter == "LOCAL") {
                                    "ALL"
                                } else {
                                    state.sourceFilter
                                },
                            )
                        },
                        onDeleteSavedSearch = viewModel::deleteSavedSearch,
                        onSetSavedSearchEnabled = viewModel::setSavedSearchEnabled,
                        onRefreshSavedSearches = { viewModel.refreshSavedSearches(force = true) },
                    )
                    // §max13-A : découverte + matériau, opt-in, aperçus réels.
                    Max13aToggle(
                        "Éviter les doublons entre rangées",
                        "Un même titre n'apparaît qu'à sa première rangée.",
                        dedupRowsOn, setDedupRowsOn, "max13a_dedup_toggle",
                    )
                    Max13aToggle(
                        "Carte « Surprends-moi »",
                        "Un titre tiré dans vos sources, avec son motif.",
                        surpriseOn, setSurpriseOn, "max13a_surprise_toggle",
                    )
                    Max13aToggle(
                        "Motifs des suggestions",
                        "« Pour vous » dit pourquoi chaque titre est là.",
                        reasonsOn, setReasonsOn, "max13a_reasons_toggle",
                    )
                    Max13aToggle(
                        "Bannière qui tourne chaque jour",
                        "Évite de voir toujours le même titre à la une.",
                        heroRotationOn, setHeroRotationOn, "max13a_hero_toggle",
                    )
                    if (hiddenIds.isNotEmpty()) {
                        TextButton(onClick = {
                            Max13aPrefs.unhideAll(max13aContext); max13aRefresh += 1
                        }) { Text(t("Réafficher les titres « pas pour moi »") + " (${hiddenIds.size})") }
                    }
                    if (snoozedIds.isNotEmpty()) {
                        TextButton(onClick = {
                            Max13aPrefs.clearSnoozes(max13aContext); max13aRefresh += 1
                        }) { Text(t("Réafficher les reprises reportées") + " (${snoozedIds.size})") }
                    }
                    MaterialPickerSection()
                    TextButton(onClick = viewModel::resetSections, modifier = Modifier.fillMaxWidth()) {
                        Text(t("Rétablir l'accueil d'origine"))
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }

        renamingKey?.let { key ->
            val originalTitle = (state.remoteRows + state.localRows)
                .firstOrNull { HomeSectionPrefs.keyOf(it) == key }?.title.orEmpty()
            AlertDialog(
                onDismissRequest = { renamingKey = null },
                title = { Text(t("Renommer la rangée")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = {
                                renameText = it.take(HomeSectionPrefs.MAX_CUSTOM_TITLE)
                            },
                            label = { Text(t("Titre de la rangée")) },
                            placeholder = { Text(originalTitle, maxLines = 1) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("home_rename_field"),
                        )
                        Text(
                            t("Laisser vide pour rétablir le titre d'origine."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.renameSection(key, renameText)
                            renamingKey = null
                        },
                    ) { Text(t("Enregistrer")) }
                },
                dismissButton = {
                    TextButton(onClick = { renamingKey = null }) { Text(t("Annuler")) }
                },
            )
        }
    }
}

@Composable
fun ForYouScreen(
    onMediaClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // §suggestions : cet ecran affichait le catalogue A PLAT — la page
    // d'accueil sans ses titres de rangees, rien de personnel malgre son
    // nom. Les titres sont desormais classes par affinite avec ce que
    // l'utilisateur regarde et met en favori.
    val items = remember(state.remoteRows, state.recent, state.favorites, state.continueWatching) {
        val pool = state.remoteRows.flatMap { it.items }.distinctBy { it.id }
        val profile = SuggestionEngine.buildTasteProfile(
            watchedGenres = state.recent.map { it.genres },
            favoriteGenres = state.favorites.map { it.genres },
        )
        // Ne jamais proposer ce qui est deja vu, en favori ou en cours.
        val seen = buildSet {
            addAll(state.recent.map { it.id })
            addAll(state.favorites.map { it.id })
            addAll(state.continueWatching.map { it.mediaId })
        }
        val ranked = SuggestionEngine.rank(
            candidates = pool.map {
                SuggestionEngine.Candidate(id = it.id, genres = it.genres, rating = it.rating)
            },
            profile = profile,
            excludeIds = seen,
        )
        val byId = pool.associateBy { it.id }
        ranked.mapNotNull { byId[it.id] }
    }
    // §max13-A : « pas pour moi » et motifs s'appliquent aussi ici.
    val forYouContext = androidx.compose.ui.platform.LocalContext.current
    val (forYouReasonsOn, _) = rememberMax13aBool(Max13aPrefs.KEY_REASONS)
    val shownItems = remember(items, forYouReasonsOn, state.recent, state.favorites) {
        val hidden = Max13aPrefs.hiddenIds(forYouContext)
        val visible = items.filter { it.id !in hidden }
        if (!forYouReasonsOn) visible else {
            val profile = SuggestionEngine.buildTasteProfile(
                watchedGenres = state.recent.map { it.genres },
                favoriteGenres = state.favorites.map { it.genres },
            )
            visible.map { item ->
                val reason = DiscoveryLogic.suggestionReason(
                    item.genres, profile, item.rating,
                )
                if (reason == null) item else item.copy(
                    subtitle = reason
                        .replace("Parce que vous regardez : ", "Pour : ").take(24),
                )
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("for_you_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Text(
                    t("Pour vous"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
            }
        }
        if (state.loading && shownItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CatalogLoadingSkeleton() }
        } else if (shownItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                dev.endlesssea.app.ui.components.EsEmptyState(
                    title = t("Aucune suggestion pour le moment."),
                    message = t(
                        "Regardez ou ajoutez des titres en favori : les suggestions se construisent à partir de votre activité locale.",
                    ),
                    actionLabel = t("Retour"),
                    onAction = onBack,
                )
            }
        } else {
            // Style/spec résolus une fois pour toute la grille, passés en
            // paramètre à chaque carte (ES-050).
            // Tranche 2 : resolution unique (config + legacy) pour la grille.
            val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
            val itemKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
                shownItems.map { it.id }, prefix = "foryou",
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItemsIndexed(shownItems, key = { index, _ -> itemKeys[index] }) { _, item ->
                    MediaCard(
                        item = item,
                        onClick = { onMediaClick(item.id) },
                        resolution = cardResolution,
                    )
                }
            }
        }
    }
}
