package dev.endlesssea.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.i18n.t
import kotlinx.coroutines.launch
import dev.endlesssea.app.ui.components.*
import dev.endlesssea.app.ui.search.SearchItemUi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onMediaClick: (String) -> Unit,
    onLocalFolderClick: (String) -> Unit = {},
    onDownloadedFolderClick: (String) -> Unit = {},
    onFindSource: (String) -> Unit = {},
    onPlayDownloaded: (String) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    onOpenForYou: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    initialDestination: String = "ALL",
    viewModel: LibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    // §presentations-modulaires : aiguillage vers la presentation choisie.
    // Les deux ecrans partagent le meme LibraryViewModel, donc aucune donnee
    // n'est rechargee et aucune fonctionnalite n'est perdue en changeant.
    val skin by viewModel.librarySkin.collectAsStateWithLifecycle()
    // §es-060 : nouvelle variante du document UI, sinon skin legacy exact.
    val uiConfig = dev.endlesssea.app.ui.config.LocalUiConfig.current
    val libraryParams = uiConfig.params["library"].orEmpty()
    val globalVariant = LibraryLayout.resolve(uiConfig.choices["library"], skin)
    // §14-I : beauté bibliothèque — défaut étagère (en-tête collant
    // allégé, onglets clarifiés), params document famille library.
    val beautyVariant = EsBeautyLogic.beautyVariant(
        "library", uiConfig.choices["library"], libraryParams,
    )
    val headerMode = EsBeautyLogic.headerMode(
        libraryParams,
        if (beautyVariant == "dense") EsHeaderMode.FIXED_COMPACT
        else EsHeaderMode.COLLAPSING,
    )
    if (globalVariant == "tabs") {
        LegacyLibraryScreen(
            onMediaClick = onMediaClick,
            onLocalFolderClick = onLocalFolderClick,
            onDownloadedFolderClick = onDownloadedFolderClick,
            viewModel = viewModel,
        )
        return
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.customCategories.collectAsStateWithLifecycle()
    val directories by viewModel.localDirectories.collectAsStateWithLifecycle()
    val categoryTick by viewModel.categoryItemsTick.collectAsStateWithLifecycle()
    val mergeLocal by viewModel.mergeLocal.collectAsStateWithLifecycle()
    val forYouPlace by viewModel.forYouPlace.collectAsStateWithLifecycle()
    val dynamicCategoriesEnabled by viewModel.dynamicCategoriesEnabled.collectAsStateWithLifecycle()
    var selectedDynamicId by rememberSaveable { mutableStateOf<String?>(null) }
    // §max13b : index alphabétique opt-in (null = tout, défaut inchangé).
    var max13bLetterRaw by rememberSaveable { mutableStateOf("") }
    val max13bLetter: Char? = max13bLetterRaw.firstOrNull()
    val context = LocalContext.current
    var tab by rememberSaveable(initialDestination) {
        mutableIntStateOf(
            when (initialDestination.uppercase()) {
                "FAV" -> 1
                "DOWNLOADS", "LOCAL" -> 2
                else -> 0
            },
        )
    }
    var query by rememberSaveable { mutableStateOf("") }
    var savedCollection by rememberSaveable { mutableStateOf("ALL") }
    var category by rememberSaveable(initialDestination) {
        mutableStateOf(if (initialDestination.equals("FAV", ignoreCase = true)) "FAV" else "ALL")
    }
    var origin by rememberSaveable(initialDestination) {
        mutableStateOf(if (initialDestination.equals("LOCAL", ignoreCase = true)) "LOCAL" else "ALL")
    }
    var listOrigin by rememberSaveable { mutableStateOf("ALL") }
    var folderCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var visibleFilterCategories by remember(categories.size) {
        mutableIntStateOf(minOf(10, categories.size))
    }
    var visibleManagedDirectories by remember(directories.size) {
        mutableIntStateOf(minOf(8, directories.size))
    }
    var visibleManagedCategories by remember(categories.size) {
        mutableIntStateOf(minOf(10, categories.size))
    }
    var newCategory by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<SearchItemUi?>(null) }
    // §p6 : profils, sync, tris/vues par catégorie, verrous, migration.
    val libraryPrefs = remember { LibraryPrefs(context) }
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val profileExtras = viewModel.profileExtras(activeProfileId)
    val accentColor = activeProfile?.accentColor?.let { Color(it) }
    var showProfiles by remember { mutableStateOf(false) }
    var showSync by remember { mutableStateOf(false) }
    var sortTick by remember { mutableIntStateOf(0) }
    val hiddenIds = remember(activeProfileId, sortTick) { libraryPrefs.hiddenIds(activeProfileId) }
    var unlockedCategories by remember(activeProfileId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var lockPinFor by remember { mutableStateOf<String?>(null) }
    var lockPinInput by remember { mutableStateOf("") }
    var migrationCandidates by remember {
        mutableStateOf<List<LibraryViewModel.MigrationCandidate>>(emptyList())
    }
    var migrationMessage by remember { mutableStateOf<String?>(null) }
    val panelScope = rememberCoroutineScope()
    // Onglet d'ouverture du profil (espace complet), sauf destination explicite.
    LaunchedEffect(activeProfileId) {
        if (initialDestination.equals("ALL", ignoreCase = true)) {
            tab = when (profileExtras.startTab) {
                "FAV" -> 1
                "LOCAL" -> 2
                else -> 0
            }
        }
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.addLocalDir(uri.toString())
        }
    }
    LaunchedEffect(tab, savedCollection) {
        category = if (tab == 1) "FAV" else savedCollection
    }
    LaunchedEffect(category) {
        viewModel.setOnDeviceOnly(false); viewModel.setSourceFilter("ALL"); viewModel.setWatchFilter("ALL"); viewModel.setFilterStatus("ALL")
        viewModel.navigate(category)
    }
    LaunchedEffect(tab, mergeLocal) {
        if (tab == 2 || (tab == 0 && mergeLocal && state.localFiles.isEmpty())) {
            viewModel.scanLocal()
        }
    }
    val downloadedIds = remember(state.downloadedGroups) {
        state.downloadedGroups.mapNotNull { it.mediaId }.toSet()
    }
    fun downloadedKey(item: SearchItemUi): String? = when {
        item.id.startsWith("downloaded:") -> item.id.removePrefix("downloaded:")
        item.id in downloadedIds -> item.id
        else -> state.downloadedGroups.firstOrNull { it.mediaId == item.id || it.key == item.id }?.key
    }
    fun open(item: SearchItemUi) {
        when {
            item.id.startsWith("local-folder:") -> onLocalFolderClick(item.id.removePrefix("local-folder:"))
            item.id.startsWith("downloaded:") -> {
                val key = item.id.removePrefix("downloaded:")
                val folder = state.localFiles.firstOrNull { file ->
                    state.downloadedEpisodes.any { it.groupKey == key && it.uri == file.uri }
                }?.parentUri
                val mediaId = state.downloadedGroups.firstOrNull { it.key == key }?.mediaId
                when {
                    !mediaId.isNullOrBlank() -> onMediaClick(mediaId)
                    !folder.isNullOrBlank() -> onLocalFolderClick(folder)
                    else -> onDownloadedFolderClick(key)
                }
            }
            else -> onMediaClick(item.id)
        }
    }
    fun normKey(title: String) = dev.endlesssea.core.util.FileNames.normalizedKey(title)
    val localVideoUris = remember(state.localFiles) { state.localFiles.map { it.uri }.toSet() }
    val selectedUris = remember(folderCategory, categoryTick) { folderCategory?.let { viewModel.categoryItems(it).toSet() } }
    val local = remember(folderCategory, categoryTick, state.localFiles, selectedUris) {
        viewModel.folderCards(if (selectedUris == null) state.localFiles else state.localFiles.filter {
            it.uri in selectedUris || "folder:${it.parentUri}" in selectedUris
        })
    }
    // §p6-profils : téléchargements partagés ; masqués si le profil le demande
    // (enfant par défaut), signalés sinon. Les fichiers ne sont jamais supprimés.
    val downloadsVisible = profileExtras.downloadsVisible()
    val downloadedCards = remember(downloadsVisible, origin, folderCategory, state.downloadedGroups) {
        if (downloadsVisible && origin != "LOCAL" && folderCategory == null) {
            state.downloadedGroups.map { it.toCard() }
        } else {
            emptyList()
        }
    }
    val onlineTitles = remember(downloadedCards) {
        downloadedCards.filter { !it.id.startsWith("downloaded:") }.map { normKey(it.title) }.toSet()
    }
    val localKept = remember(local, onlineTitles) {
        local.filter { normKey(it.title) !in onlineTitles }
    }
    val downloadKept = remember(
        downloadedCards, onlineTitles, state.localFiles, state.downloadedEpisodes,
    ) {
        downloadedCards.mapNotNull { card ->
            if (!card.id.startsWith("downloaded:")) card
            else {
                val key = card.id.removePrefix("downloaded:")
                val mediaId = state.downloadedGroups.firstOrNull { it.key == key }?.mediaId
                val folder = state.localFiles.firstOrNull { file ->
                    state.downloadedEpisodes.any { it.groupKey == key && it.uri == file.uri }
                }?.parentUri
                when {
                    !mediaId.isNullOrBlank() -> card.copy(id = mediaId)
                    !folder.isNullOrBlank() && normKey(card.title) !in onlineTitles -> card.copy(id = "local-folder:$folder")
                    else -> null
                }
            }
        }.filter { normKey(it.title) !in onlineTitles || !it.id.startsWith("local-folder:") }
    }

    val localByTitle = remember(local) { local.associateBy { normKey(it.title) } }
    val downloadByTitle = remember(downloadKept) { downloadKept.associateBy { normKey(it.title) } }
    val onlineItemsEnriched = remember(state.items, localByTitle, downloadByTitle) {
        state.items.map { item ->
            val key = normKey(item.title)
            val fallbackPoster = item.posterUrl
                ?: downloadByTitle[key]?.posterUrl
                ?: localByTitle[key]?.posterUrl?.takeIf { it !in localVideoUris }
            item.copy(posterUrl = fallbackPoster)
        }
    }
    val onlineTitleKeys = remember(onlineItemsEnriched) { onlineItemsEnriched.map { normKey(it.title) }.toSet() }
    val offlineMergedUnique = remember(downloadKept, localKept, onlineTitleKeys) {
        (downloadKept + localKept).distinctBy { normKey(it.title) }.filter { normKey(it.title) !in onlineTitleKeys }
    }
    val candidates = remember(
        tab, listOrigin, mergeLocal, onlineItemsEnriched, offlineMergedUnique,
        local, downloadKept, localKept, downloadedIds, localByTitle, downloadByTitle,
    ) {
        when (tab) {
            0 -> when (listOrigin) {
                "ONLINE" -> onlineItemsEnriched
                "OFFLINE" -> onlineItemsEnriched.filter {
                    val k = normKey(it.title)
                    it.id in downloadedIds || k in localByTitle || k in downloadByTitle
                } + offlineMergedUnique
                "LOCAL" -> local
                else -> if (mergeLocal) {
                    onlineItemsEnriched + offlineMergedUnique
                } else {
                    onlineItemsEnriched
                }
            }
            1 -> onlineItemsEnriched
            else -> (downloadKept + localKept)
        }
    }
    val categoryKey = when (tab) {
        1 -> "FAV"
        2 -> "LOCAL"
        else -> category
    }
    // §p6 : tri et vue persistés par profil + catégorie (magasin dédié),
    // repli sur les params du document UI puis les défauts historiques.
    val effectiveSort = remember(activeProfileId, categoryKey, sortTick) {
        libraryPrefs.sortFor(activeProfileId, categoryKey)
            ?: LibraryLayout.parseSort(libraryParams["sort"])
    }
    val effectiveSortDesc = remember(activeProfileId, categoryKey, sortTick) {
        libraryPrefs.sortDescending(activeProfileId, categoryKey)
            ?: libraryParams["sort_desc"]?.toBooleanStrictOrNull()
    }
    val randomSeed = remember(activeProfileId, sortTick) {
        libraryPrefs.randomSeed(activeProfileId)
    }
    val cards = remember(
        candidates, query, effectiveSort, effectiveSortDesc,
        state.lastWatchedById, randomSeed, showHidden, hiddenIds,
    ) {
        LibraryLayout.sortItems(
        LibraryLayout.deduplicate(candidates.distinctBy { it.id })
            .filter { item -> showHidden || item.id !in hiddenIds }
            .filter { item ->
            // §chantier-L/K : opérateurs locaux (genre:, année:, is:téléchargé…)
            // quand la requête en contient, sinon recherche tolérante existante.
            if (query.contains(':')) {
                val hits = dev.endlesssea.app.crossapp.InstantLocalSearch.search(
                    candidates.map {
                        dev.endlesssea.app.crossapp.LocalSearchItem(
                            id = it.id,
                            kind = dev.endlesssea.app.crossapp.LocalHitKind.LIBRARY,
                            title = it.title,
                            subtitle = it.subtitle,
                            year = it.year,
                            genres = it.genres,
                            downloaded = it.id in downloadedIds,
                            watched = (it.progress ?: 0f) >= 0.9f,
                            lastTouchedMs = state.lastWatchedById[it.id] ?: 0L,
                        )
                    },
                    query,
                )
                hits.any { it.item.id == item.id }
            } else {
                dev.endlesssea.app.ui.common.TextSearch.matches(
                    query, item.title, item.subtitle, item.sourceName,
                    item.year?.toString(), item.genres.joinToString(" "),
                )
            }
        },
        effectiveSort,
        effectiveSortDesc,
            lastWatchedById = state.lastWatchedById,
            randomSeed = randomSeed,
        )
    }
    // §chantier-L/G : catégories dynamiques (opt-in) sur les cartes affichées.
    val dynamicGroups = remember(cards, dynamicCategoriesEnabled, downloadedIds, state.lastWatchedById) {
        if (!dynamicCategoriesEnabled) {
            emptyList()
        } else {
            val snapshot = cards.map { item ->
                dev.endlesssea.app.transposable.LibrarySnapshotItem(
                    mediaId = item.id,
                    title = item.title,
                    type = item.type?.name ?: "",
                    sourceId = item.sourcePkg,
                    genres = item.genres.toSet(),
                    year = item.year,
                    rating = item.rating,
                    unseenCount = item.unseenCount ?: item.remainingCount ?: 0,
                    downloadedCount = if (item.id in downloadedIds) 1 else 0,
                    started = (item.progress ?: 0f) > 0f || state.lastWatchedById.containsKey(item.id),
                    addedAtMs = item.addedAt ?: 0L,
                    lastWatchedAtMs = state.lastWatchedById[item.id],
                )
            }
            dev.endlesssea.app.transposable.DynamicCategories.group(
                snapshot,
                dev.endlesssea.app.transposable.DynamicCategories.presets(),
                mode = dev.endlesssea.app.transposable.DynamicGroupingMode.ALL,
                nowMs = System.currentTimeMillis(),
            )
        }
    }
    val baseVisibleCards = remember(cards, dynamicGroups, selectedDynamicId, max13bLetter) {
        val group = dynamicGroups.firstOrNull { it.category?.id == selectedDynamicId }
        val base = if (group == null) cards else cards.filter { it.id in group.items.map { g -> g.mediaId }.toSet() }
        dev.endlesssea.app.max13b.LibraryBrain.filterByLetter(base, max13bLetter)
    }
    // §tranche15-C : filtres trois états + sélection multiple + mur justifié.
    var surfacesRefresh by remember { mutableStateOf(0) }
    var triFilters by remember(activeProfileId) {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .libraryFilters(context, activeProfileId),
        )
    }
    var savedTriFilters by remember(activeProfileId, surfacesRefresh) {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .savedLibraryFilters(context, activeProfileId),
        )
    }
    var selection by remember {
        mutableStateOf(dev.endlesssea.app.crossapp.SelectionState())
    }
    var wallOn by rememberSaveable {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .bool(context, "library_justified_wall"),
        )
    }
    var wallColumns by rememberSaveable {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .string(context, "library_wall_columns", "3").toIntOrNull()
                ?.coerceIn(2, 6) ?: 3,
        )
    }
    var wallVisibleCount by remember { mutableIntStateOf(30) }
    LaunchedEffect(query, tab, triFilters, sortTick) { wallVisibleCount = 30 }
    var libraryFeedback by remember { mutableStateOf<String?>(null) }
    // Les statistiques, filtres avancés, actions en masse, mur d'affiches
    // et file de lecture formaient un second écran complet avant la grille.
    // Ils restent disponibles dans un panneau replié par défaut.
    var libraryToolsExpanded by rememberSaveable { mutableStateOf(false) }
    var undoEntries by remember {
        mutableStateOf<List<dev.endlesssea.data.db.LibraryEntity>>(emptyList())
    }
    val snapshotItems = remember(baseVisibleCards, downloadedIds, state.lastWatchedById) {
        baseVisibleCards.map { item ->
            dev.endlesssea.app.transposable.LibrarySnapshotItem(
                mediaId = item.id,
                title = item.title,
                type = item.type?.name ?: "",
                sourceId = item.sourcePkg,
                status = when {
                    item.statusLabel == "Terminé" || (item.progress ?: 0f) >= 0.9f -> "COMPLETED"
                    item.statusLabel == "En cours" -> "WATCHING"
                    item.statusLabel == "À regarder" -> "WISHLIST"
                    item.statusLabel == "Abandonné" -> "DROPPED"
                    else -> "NONE"
                },
                favorite = item.favorite || tab == 1,
                genres = item.genres.toSet(),
                year = item.year,
                rating = item.rating,
                unseenCount = item.unseenCount ?: item.remainingCount ?: 0,
                downloadedCount = if (item.id in downloadedIds) 1 else 0,
                started = (item.progress ?: 0f) > 0f ||
                    state.lastWatchedById.containsKey(item.id),
                tracked = item.statusLabel != null,
                addedAtMs = item.addedAt ?: 0L,
                lastWatchedAtMs = state.lastWatchedById[item.id],
            )
        }
    }
    val visibleCards = remember(baseVisibleCards, snapshotItems, triFilters) {
        if (!triFilters.isActive) {
            baseVisibleCards
        } else {
            val kept = triFilters.apply(snapshotItems).map { it.mediaId }.toSet()
            baseVisibleCards.filter { it.id in kept }
        }
    }
    // §chantier-L/F : rangée « Pour vous » réelle en bibliothèque, expliquée.
    val forYouRow = remember(cards, state.lastWatchedById, forYouPlace) {
        if (forYouPlace != "library") {
            emptyList()
        } else {
            val watchedIds = state.lastWatchedById.keys
            val seeds = cards.filter { it.id in watchedIds && it.genres.isNotEmpty() }.take(12)
            val graines = seeds.map { seed ->
                dev.endlesssea.app.refplus.SuggestionsExpliquees.Graine(
                    id = seed.id,
                    nom = seed.title,
                    poids = dev.endlesssea.app.refplus.SuggestionsExpliquees.poidsGraine(
                        termine = (seed.progress ?: 0f) >= 0.9f,
                        favori = false,
                        fractionVue = (seed.progress ?: 0f).toDouble(),
                    ).coerceAtLeast(0.6),
                    recommande = cards.filter { candidate ->
                        candidate.id != seed.id && candidate.id !in watchedIds &&
                            candidate.genres.any { g -> seed.genres.any { it.equals(g, true) } }
                    }.map { it.id },
                    termine = (seed.progress ?: 0f) >= 0.9f,
                )
            }
            val suggestions = dev.endlesssea.app.refplus.SuggestionsExpliquees.classer(
                graines = graines,
                candidats = cards.map {
                    dev.endlesssea.app.refplus.SuggestionsExpliquees.Candidat(
                        id = it.id, nom = it.title, genres = it.genres,
                    )
                },
                dejaConnus = watchedIds,
                max = 12,
            )
            val byId = cards.associateBy { it.id }
            suggestions.mapNotNull { suggestion ->
                byId[suggestion.candidat.id]?.copy(subtitle = suggestion.explication)
            }
        }
    }
    val layoutVariant = (
        libraryPrefs.viewFor(activeProfileId, categoryKey)
            ?: LibraryLayout.variantForCategory(
                globalVariant, categoryKey,
                LibraryLayout.parseViewByCategory(libraryParams["view_by_category"]),
            )
        ).takeIf { it != "tabs" } ?: "shelf"
    // §14-I : la variante beauté explicite pilote la disposition ;
    // sinon le choix par catégorie existant reste maître.
    val beautyExplicit = libraryParams["beauty"] != null ||
        libraryParams["variante_beaute"] != null ||
        libraryParams["presentation"] != null
    val effectiveLayoutVariant = if (!beautyExplicit) {
        layoutVariant
    } else {
        when (beautyVariant) {
            "dense" -> "dense_grid"
            "liste" -> "list"
            "dossiers" -> "folders"
            else -> layoutVariant
        }
    }
    val libraryDensityFactor = EsBeautyLogic.densityFactor(
        beautyVariant, libraryParams["density"],
    )
    val libraryGap = EsBeautyLogic.gridGapDp(beautyVariant, libraryParams["density"])
    var headerMenuOpen by remember { mutableStateOf(false) }
    val grouping = remember(activeProfileId, sortTick) {
        libraryPrefs.grouping(activeProfileId)
    }
    val categoryLocks = remember(activeProfileId, sortTick) {
        libraryPrefs.categoryLocks(activeProfileId)
    }
    // Résolution carte unique pour toute la grille (ES-050/165).
    val cardResolution = rememberEsCardResolution()
    var collapsedFolders by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        // §14-I : en-tête cockpit allégé — titre stable, sous-titre qui
        // clarifie l'onglet (favoris/hors ligne/suivi), 2 actions
        // visibles (filtrer, chercher), le reste en menu libellé.
        EsScreenHeader(
            title = "Bibliothèque",
            subtitle = EsBeautyLogic.libraryTabSubtitle(tab, cards.size),
            mode = headerMode,
            applyStatusBarPadding = true,
            actions = {
                EsHeaderIconButton(
                    icon = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                    description = t("Filtrer la bibliothèque"),
                    onClick = {
                        showSearch = !showSearch
                        if (!showSearch) query = ""
                    },
                    selected = showSearch,
                    testTag = "library_search_toggle",
                )
                FilledTonalButton(
                    onClick = { showFilters = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("library_filter_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Filtres"), maxLines = 1, softWrap = false)
                }
                Box {
                    EsHeaderIconButton(
                        icon = Icons.Default.MoreVert,
                        description = t("Plus d'actions bibliothèque"),
                        onClick = { headerMenuOpen = true },
                        testTag = "library_more_button",
                    )
                    DropdownMenu(
                        expanded = headerMenuOpen,
                        onDismissRequest = { headerMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(t("Profils")) },
                            leadingIcon = { Icon(Icons.Default.Person, null) },
                            onClick = { headerMenuOpen = false; showProfiles = true },
                            modifier = Modifier.testTag("library_profiles_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t("Synchronisation et import")) },
                            leadingIcon = { Icon(Icons.Default.Sync, null) },
                            onClick = { headerMenuOpen = false; showSync = true },
                            modifier = Modifier.testTag("library_sync_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t("Organiser dossiers et catégories")) },
                            leadingIcon = { Icon(Icons.Default.Settings, null) },
                            onClick = { headerMenuOpen = false; manage = true },
                            modifier = Modifier.testTag("library_manage_button"),
                        )
                        DropdownMenuItem(
                            text = { Text(t("Outils avancés de la bibliothèque")) },
                            leadingIcon = { Icon(Icons.Default.Tune, null) },
                            onClick = {
                                headerMenuOpen = false
                                libraryToolsExpanded = true
                            },
                            modifier = Modifier.testTag("library_tools_menu_button"),
                        )
                    }
                }
            },
        )
        // Onglets clarifiés : Collection (pas « Par défaut (N) » au
        // compteur trompeur), Favoris, Hors ligne, Suivi.
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.SM.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) {
            (0..3).forEach { i ->
                val selected = tab == i
                Surface(
                    onClick = { tab = i },
                    shape = RoundedCornerShape(EsRadius.PILL.dp),
                    color = if (selected) {
                        accentColor ?: MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (selected) {
                        if (accentColor != null) Color.White
                        else MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics {
                            stateDescription = t(
                                if (selected) "Sélectionné" else "Non sélectionné",
                            )
                        }
                        .testTag("library_tab_$i"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            when (i) {
                                1 -> Icons.Default.Favorite
                                2 -> Icons.Default.Download
                                3 -> Icons.Default.Sync
                                else -> Icons.Default.VideoLibrary
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            t(EsBeautyLogic.libraryTabLabel(i)),
                            maxLines = 1, softWrap = false,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
        if (showSearch) {
            EsLocalFilterField(
                value = query,
                onValueChange = { query = it },
                scope = t(
                    when (tab) {
                        1 -> "vos favoris"
                        2 -> "vos fichiers hors ligne"
                        3 -> "votre suivi"
                        else -> "votre collection"
                    },
                ),
                modifier = Modifier.padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.XS.dp),
                testTag = "library_search_input",
                clearTestTag = "library_search_clear",
            )
        }
        if (downloadsVisible &&
            profileExtras.downloadsVisibility ==
            dev.endlesssea.app.profiles.DownloadsVisibility.SIGNALED &&
            state.downloadedGroups.isNotEmpty() && tab != 3
        ) {
            Text(
                t("Téléchargements partagés entre profils"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        if (!downloadsVisible && tab == 2) {
            Text(
                t("Téléchargements masqués dans ce profil (fichiers conservés)"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        migrationMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp)
                    .testTag("library_migration_message"),
            )
        }
        if (tab == 3) {
            dev.endlesssea.app.ui.tracking.AniListLibraryPanel(query, onMediaClick, onFindSource)
        } else {
            if (state.localScanning && cards.isEmpty()) {
                // §14-I : squelette de grille au premier scan local.
                EsSkeletonGrid()
            } else if ((tab == 2 || (tab == 0 && state.localScanning)) && state.localScanning) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            // Variante calme : affiches seules, ni Pour vous ni audit.
            if (tab == 0 && query.isBlank() && forYouRow.isNotEmpty() &&
                beautyVariant != "calme" &&
                EsBeautyLogic.boolParam(libraryParams, "show_for_you", true)
            ) {
                dev.endlesssea.app.ui.home.MediaRow(
                    title = "Pour vous",
                    items = forYouRow,
                    onMediaClick = { id -> onMediaClick(id) },
                    onSeeAll = onOpenForYou,
                )
            }
            // §max13b : lettre + audit local opt-in, sur les cartes affichées.
            if (tab != 3 && cards.isNotEmpty()) {
                if (cards.size >= 24 &&
                    EsBeautyLogic.boolParam(libraryParams, "show_letter_index", true)
                ) {
                    dev.endlesssea.app.max13b.LibraryLetterRail(
                        items = cards,
                        selected = max13bLetter,
                        onSelect = { max13bLetterRaw = it?.toString() ?: "" },
                    )
                }
                if (beautyVariant != "calme" &&
                    EsBeautyLogic.boolParam(libraryParams, "show_audit", false)
                ) {
                    dev.endlesssea.app.max13b.LibraryHealthCard(
                        items = cards,
                        lastWatchedById = state.lastWatchedById,
                    )
                }
            }
            if (dynamicCategoriesEnabled && dynamicGroups.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedDynamicId == null,
                        onClick = { selectedDynamicId = null },
                        label = { Text(t("Tout"), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("library_dynamic_all"),
                    )
                    dynamicGroups.forEach { group ->
                        val gid = group.category?.id ?: return@forEach
                        FilterChip(
                            selected = selectedDynamicId == gid,
                            onClick = {
                                selectedDynamicId = if (selectedDynamicId == gid) null else gid
                            },
                            label = {
                                Text(
                                    t(group.label) + " · ${group.count}",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("library_dynamic_$gid"),
                        )
                    }
                }
            }
            // §tranche15-C : panneau surfaces (filtres précis, sélection,
            // mur justifié, file, favori du jour, bilan de collection).
            if (tab != 3 && baseVisibleCards.isNotEmpty()) {
                if (libraryToolsExpanded) Column(
                    Modifier.fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = { libraryToolsExpanded = false },
                            modifier = Modifier.testTag("library_tools_collapse"),
                        ) { Text(t("Masquer les outils avancés")) }
                    }
                    if (tab == 1) {
                        dev.endlesssea.app.ui.surfaces.FavoritePickCard(
                            favorites = baseVisibleCards,
                            onOpen = { id -> onMediaClick(id) },
                        )
                    }
                    dev.endlesssea.app.ui.surfaces.SurfacesCard(
                        title = when (tab) {
                            1 -> "Mes favoris"
                            2 -> "Hors ligne"
                            else -> "Ma collection"
                        },
                        subtitle = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                            .collectionStats(visibleCards).summaryFr,
                        testTag = "library_collection_stats",
                    ) {
                        dev.endlesssea.app.ui.surfaces
                            .CollectionCoverMosaic(visibleCards)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            dev.endlesssea.app.ui.components.EsButton(
                                label = t("Partager la liste"),
                                onClick = {
                                    val text = dev.endlesssea.app.ui.surfaces
                                        .SurfacesLogic.exportCollectionText(
                                            when (tab) {
                                                1 -> "Mes favoris"
                                                2 -> "Hors ligne"
                                                else -> "Ma collection"
                                            },
                                            visibleCards,
                                        )
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_SEND,
                                    ).apply {
                                        type = "text/plain"
                                        putExtra(
                                            android.content.Intent.EXTRA_TEXT, text,
                                        )
                                    }
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(
                                                intent, t("Partager la liste"),
                                            ),
                                        )
                                    }
                                },
                                role = dev.endlesssea.app.ui.components
                                    .EsButtonRole.Secondary,
                            )
                            dev.endlesssea.app.ui.components.EsToggleButton(
                                label = t("Mur d'affiches"),
                                selected = wallOn,
                                selectedLabel = t("Mur d'affiches"),
                                onClick = {
                                    wallOn = !wallOn
                                    dev.endlesssea.app.ui.surfaces.SurfacesStore
                                        .setBool(
                                            context,
                                            "library_justified_wall", wallOn,
                                        )
                                },
                                modifier = Modifier.testTag("library_wall_toggle"),
                            )
                            if (wallOn) {
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Colonnes : $wallColumns"),
                                    onClick = {
                                        wallColumns = if (wallColumns >= 6) 2
                                        else wallColumns + 1
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .setString(
                                                context, "library_wall_columns",
                                                wallColumns.toString(),
                                            )
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Ghost,
                                )
                            }
                            dev.endlesssea.app.ui.components.EsToggleButton(
                                label = t("Sélectionner"),
                                selected = selection.active,
                                selectedLabel = t(
                                    "Sélection (${selection.count})",
                                ),
                                onClick = {
                                    selection = if (selection.active) {
                                        selection.clear()
                                    } else {
                                        selection.copy(active = true)
                                    }
                                },
                                modifier = Modifier.testTag("library_selection_toggle"),
                            )
                        }
                        if (selection.active) {
                            val summary = selection.summary(
                                visibleCards.map { item ->
                                    dev.endlesssea.app.crossapp.SelectableItem(
                                        id = item.id,
                                        downloaded = item.id in downloadedIds,
                                        watched = (item.progress ?: 0f) >= 0.9f,
                                    )
                                },
                            )
                            Text(
                                t(summary.labelFr()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Tout sélectionner"),
                                    onClick = {
                                        selection = selection.selectAll(
                                            visibleCards.map { it.id },
                                        )
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Ghost,
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Inverser"),
                                    onClick = {
                                        selection = selection.invert(
                                            visibleCards.map { it.id },
                                        )
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Ghost,
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Favori"),
                                    onClick = {
                                        viewModel.bulkSetFavorite(
                                            selection.selectedIds, true,
                                        )
                                        libraryFeedback =
                                            t("${selection.count} titre(s) en favori.")
                                        selection = selection.clear()
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Secondary,
                                    enabled = selection.count > 0,
                                    disabledReason = t("Sélectionnez d'abord des titres."),
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("En cours"),
                                    onClick = {
                                        viewModel.bulkSetStatus(
                                            selection.selectedIds, "WATCHING",
                                        )
                                        libraryFeedback =
                                            t("${selection.count} titre(s) en cours.")
                                        selection = selection.clear()
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Secondary,
                                    enabled = selection.count > 0,
                                    disabledReason = t("Sélectionnez d'abord des titres."),
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Terminé"),
                                    onClick = {
                                        viewModel.bulkSetStatus(
                                            selection.selectedIds, "COMPLETED",
                                        )
                                        libraryFeedback =
                                            t("${selection.count} titre(s) terminé(s).")
                                        selection = selection.clear()
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Secondary,
                                    enabled = selection.count > 0,
                                    disabledReason = t("Sélectionnez d'abord des titres."),
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Mettre en file"),
                                    onClick = {
                                        visibleCards
                                            .filter { it.id in selection.selectedIds }
                                            .forEach { item ->
                                                dev.endlesssea.app.ui.surfaces
                                                    .SurfacesStore.enqueue(
                                                        context,
                                                        dev.endlesssea.app.crossapp
                                                            .QueueEntry(
                                                                id = "queue:${item.id}",
                                                                titleId = item.id,
                                                                title = item.title,
                                                                addedAtMs = System
                                                                    .currentTimeMillis(),
                                                                origin = "library",
                                                            ),
                                                    )
                                            }
                                        libraryFeedback =
                                            t("${selection.count} titre(s) en file.")
                                        selection = selection.clear()
                                        surfacesRefresh += 1
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Secondary,
                                    enabled = selection.count > 0,
                                    disabledReason = t("Sélectionnez d'abord des titres."),
                                )
                                dev.endlesssea.app.ui.components.EsButton(
                                    label = t("Retirer"),
                                    onClick = {
                                        val ids = selection.selectedIds
                                        panelScope.launch {
                                            undoEntries = viewModel
                                                .libraryEntriesFor(ids)
                                            viewModel.bulkRemoveFromLibrary(ids)
                                            libraryFeedback = t(
                                                "${ids.size} titre(s) retiré(s) de la bibliothèque. Historique et fichiers conservés.",
                                            )
                                        }
                                        selection = selection.clear()
                                    },
                                    role = dev.endlesssea.app.ui.components
                                        .EsButtonRole.Danger,
                                    enabled = selection.count > 0,
                                    disabledReason = t("Sélectionnez d'abord des titres."),
                                )
                            }
                            Text(
                                t("Touchez les affiches pour cocher. Appui long : sélectionner jusqu'ici (plage)."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (undoEntries.isNotEmpty()) {
                            dev.endlesssea.app.ui.components.EsButton(
                                label = t("Annuler le retrait (${undoEntries.size})"),
                                onClick = {
                                    viewModel.bulkRestoreLibrary(undoEntries)
                                    undoEntries = emptyList()
                                    libraryFeedback = t("Retrait annulé.")
                                },
                                role = dev.endlesssea.app.ui.components
                                    .EsButtonRole.Primary,
                            )
                        }
                        libraryFeedback?.let { message ->
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    dev.endlesssea.app.ui.surfaces.LibraryFiltersBar(
                        filters = triFilters,
                        counts = triFilters.facetCounts(snapshotItems),
                        saved = savedTriFilters,
                        onChange = { next ->
                            triFilters = next
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .saveLibraryFilters(context, activeProfileId, next)
                        },
                        onSaveCurrent = { label ->
                            val next = (savedTriFilters.filterNot {
                                it.label.equals(label, ignoreCase = true)
                            } + dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .SavedFilter(label, triFilters))
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .saveSavedLibraryFilters(
                                    context, activeProfileId, next,
                                )
                            surfacesRefresh += 1
                            libraryFeedback = t("Filtre « $label » enregistré.")
                        },
                        onDeleteSaved = { label ->
                            val next = savedTriFilters.filterNot { it.label == label }
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .saveSavedLibraryFilters(
                                    context, activeProfileId, next,
                                )
                            surfacesRefresh += 1
                        },
                    )
                    val queue = remember(surfacesRefresh) {
                        dev.endlesssea.app.ui.surfaces.SurfacesStore.queue(context)
                    }
                    dev.endlesssea.app.ui.surfaces.WatchQueueCard(
                        queue = queue,
                        onOpen = { id -> onMediaClick(id) },
                        onChange = { next ->
                            dev.endlesssea.app.ui.surfaces.SurfacesStore
                                .saveQueue(context, next)
                            surfacesRefresh += 1
                        },
                    )
                }
            }
            if (cards.isEmpty()) {
                // État vide actionnable (avant : kaomoji + titre, aucune
                // issue sauf hors-ligne) et grille non composée à vide.
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    EsEmptyBlock(
                        title = (
                            when {
                                query.isNotBlank() -> "Aucun résultat"
                                tab == 1 -> "Aucun favori pour le moment"
                                tab == 2 -> "Aucun fichier hors-ligne"
                                else -> "Votre bibliothèque est vide"
                            }
                        ),
                        message = (
                            when {
                                query.isNotBlank() ->
                                    "Essayez un autre titre ou effacez la recherche."
                                tab == 1 ->
                                    "Ajoutez un titre en favori depuis sa fiche pour le retrouver ici."
                                tab == 2 || listOrigin == "LOCAL" ->
                                    "Ajoutez un dossier de l'appareil : aucun fichier ne sera copié ni supprimé."
                                else ->
                                    "Ajoutez des titres depuis Explorer ou un dossier local de l'appareil."
                            }
                        ),
                        icon = if (tab == 1) Icons.Default.Favorite else Icons.Default.VideoLibrary,
                        actionLabel = when {
                            query.isNotBlank() -> t("Effacer la recherche")
                            tab == 2 || listOrigin == "LOCAL" -> t("Ajouter un dossier")
                            tab == 1 -> t("Bibliothèque")
                            else -> t("Pour vous")
                        },
                        onAction = {
                            when {
                                query.isNotBlank() -> query = ""
                                tab == 2 || listOrigin == "LOCAL" -> picker.launch(null)
                                tab == 1 -> tab = 0
                                else -> onOpenForYou()
                            }
                        },
                        secondaryActionLabel = if (query.isBlank() && tab != 2 &&
                            listOrigin != "LOCAL"
                        ) {
                            t("Ajouter un dossier")
                        } else {
                            null
                        },
                        onSecondaryAction = { picker.launch(null) },
                    )
                }
            }
            // §es-060 : shelf = grille actuelle ; dense_grid/list/folders
            // sont les nouvelles dispositions. Même carte, même résolution.
            val renderCard: @Composable (SearchItemUi) -> Unit = { item ->
                val k = normKey(item.title)
                val isFolderItem = item.id.startsWith("local-folder:") || item.id.startsWith("local:")
                val isDownloadedItem = item.id in downloadedIds || item.id.startsWith("downloaded:") || k in downloadByTitle
                val hasLocalMatch = isFolderItem || k in localByTitle
                val isOnlineItem = !isFolderItem && !item.id.startsWith("downloaded:") && k in onlineTitleKeys
                val badge = if (!EsBeautyLogic.boolParam(
                        libraryParams, "show_origin_badge", true,
                    )
                ) {
                    null
                } else when {
                    isOnlineItem && (isDownloadedItem || hasLocalMatch) -> t("Mixte")
                    isFolderItem -> t("Local")
                    isDownloadedItem -> t("Téléchargé")
                    else -> null
                }
                Box(
                    Modifier.then(
                        if (selection.active && selection.isSelected(item.id)) {
                            Modifier.border(
                                3.dp, MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(16.dp),
                            )
                        } else Modifier,
                    ),
                ) {
                CatalogPoster(
                    item = item,
                    onClick = {
                        if (selection.active) {
                            selection = selection.toggle(item.id)
                        } else {
                            open(item)
                        }
                    },
                    local = tab == 2 || isFolderItem,
                    offline = tab == 2 || isDownloadedItem || hasLocalMatch,
                    videoPoster = item.posterUrl in localVideoUris,
                    originLabel = badge,
                    onLongClick = {
                        if (selection.active) {
                            selection = selection.selectRange(
                                visibleCards.map { it.id }, item.id,
                            )
                        } else {
                            editing = item
                        }
                    },
                    resolution = if (effectiveLayoutVariant == "list") {
                        cardResolution.withStyle("list")
                    } else {
                        cardResolution
                    },
                )
                if (selection.active && selection.isSelected(item.id)) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp)
                            .size(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = t("Sélectionné"),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                }
            }
            if (wallOn && visibleCards.isNotEmpty() && tab != 3) {
                Column(
                    Modifier.fillMaxWidth().weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp),
                ) {
                    dev.endlesssea.app.ui.surfaces.JustifiedPosterWall(
                        items = visibleCards.take(wallVisibleCount),
                        onOpen = { item ->
                            if (selection.active) {
                                selection = selection.toggle(item.id)
                            } else {
                                open(item)
                            }
                        },
                        selectedIds = if (selection.active) {
                            selection.selectedIds
                        } else {
                            emptySet()
                        },
                        columns = wallColumns,
                    )
                    if (wallVisibleCount < visibleCards.size) {
                        TextButton(
                            onClick = {
                                wallVisibleCount =
                                    (wallVisibleCount + 30).coerceAtMost(visibleCards.size)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("library_wall_show_more"),
                        ) {
                            Text(
                                t("Afficher la suite") +
                                    " (${visibleCards.size - wallVisibleCount})",
                            )
                        }
                    }
                }
            } else             if (visibleCards.isNotEmpty() && effectiveLayoutVariant == "folders") {
                val folderGroups = when (grouping) {
                    LibraryLayout.Grouping.SOURCE -> LibraryLayout.groupBySource(visibleCards)
                    LibraryLayout.Grouping.SMART ->
                        LibraryLayout.smartGroups(visibleCards, state.lastWatchedById)
                    LibraryLayout.Grouping.CATEGORIES -> LibraryLayout.groupByFolders(
                        items = visibleCards,
                        categories = categories,
                        membersOf = { name -> viewModel.categoryItems(name) },
                        ungroupedLabel = t("Sans dossier"),
                    )
                }
                val currentHour = java.time.LocalTime.now().hour
                fun lockedGroup(name: String): Boolean {
                    if (grouping != LibraryLayout.Grouping.CATEGORIES) return false
                    val lock = categoryLocks.firstOrNull { it.category == name }
                        ?: return false
                    return lock.isActiveAt(currentHour) && name !in unlockedCategories
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(
                        dev.endlesssea.app.ui.components.CardMetrics.columnWidth(compact = true) *
                            libraryDensityFactor,
                    ),
                    modifier = Modifier.esFocusRestorer(),
                    contentPadding = PaddingValues(
                        start = EsSpace.LG.dp, end = EsSpace.LG.dp,
                        top = 6.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(libraryGap.dp),
                    verticalArrangement = Arrangement.spacedBy(libraryGap.dp),
                ) {
                    folderGroups.forEach { group ->
                        item(key = "folder:${group.name}", span = { GridItemSpan(maxLineSpan) }) {
                            val collapsed = group.name in collapsedFolders
                            Surface(
                                onClick = {
                                    collapsedFolders = if (collapsed) {
                                        collapsedFolders - group.name
                                    } else {
                                        collapsedFolders + group.name
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .semantics {
                                        stateDescription = t(
                                            if (collapsed) "Replié" else "Déployé",
                                        )
                                    }
                                    .testTag("library_folder_${group.name}"),
                            ) {
                                Text(
                                    buildString {
                                        append(if (collapsed) "▸ " else "▾ ")
                                        if (lockedGroup(group.name)) append("Verrouillé · ")
                                        append(group.name)
                                        append(" · ${group.count}")
                                        if (group.unseenTotal > 0) {
                                            append(" · ${group.unseenTotal} ${t("non vus")}")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                        if (lockedGroup(group.name)) {
                            item(
                                key = "locked:${group.name}",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                TextButton(
                                    onClick = {
                                        if (activeProfile?.pinHash?.isNotEmpty() == true) {
                                            lockPinFor = group.name
                                            lockPinInput = ""
                                        } else {
                                            migrationMessage =
                                                "Verrou inerte : définissez un code PIN " +
                                                    "sur le profil pour protéger cette catégorie"
                                        }
                                    },
                                    modifier = Modifier.testTag(
                                        "library_unlock_${group.name}",
                                    ),
                                ) {
                                    Text(t("Déverrouiller avec le code du profil"))
                                }
                            }
                        } else if (group.name !in collapsedFolders) {
                            val groupKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                                .stableLazyKeys(
                                    group.items.map { it.id },
                                    prefix = group.name,
                                )
                            itemsIndexed(
                                group.items,
                                key = { index, _ -> groupKeys[index] },
                            ) { _, item ->
                                renderCard(item)
                            }
                        }
                    }
                }
            } else if (visibleCards.isNotEmpty()) {
                // §14-I : densité réelle pour toutes les vues (colonne +
                // écart), variante statuts = sections En cours / À voir /
                // Terminés dans la même grille.
                val cardKeys = rememberStableLazyKeys(visibleCards.map { it.id }, prefix = "library")
                LazyVerticalGrid(
                    if (effectiveLayoutVariant == "dense_grid") {
                        GridCells.Adaptive(
                            LibraryLayout.denseColumnWidthDp(
                                libraryParams["density"], cardResolution.cardScale,
                            ).dp,
                        )
                    } else {
                        GridCells.Adaptive(
                            dev.endlesssea.app.ui.components.CardMetrics
                                .columnWidth(compact = true) * libraryDensityFactor,
                        )
                    },
                    modifier = Modifier.esFocusRestorer(),
                    contentPadding = PaddingValues(
                        start = EsSpace.LG.dp, end = EsSpace.LG.dp,
                        top = 6.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(libraryGap.dp),
                    verticalArrangement = Arrangement.spacedBy(libraryGap.dp),
                ) {
                    // §tranche14-O : étagères intelligentes locales
                    // (à reprendre, à voir, hors-ligne, genres dominants).
                    if (query.isBlank() && tab == 0 && beautyVariant != "statuts") {
                        val shelves = dev.endlesssea.app.ui.plus.smartShelves(
                            visibleCards.map { item ->
                                dev.endlesssea.app.ui.plus.ShelfCandidate(
                                    id = item.id,
                                    title = item.title,
                                    genres = item.genres,
                                    progress = item.progress,
                                    unseenCount = item.unseenCount,
                                    rating = item.rating,
                                    year = item.year,
                                    offline = item.id in downloadedIds,
                                    addedAtMs = item.addedAt,
                                )
                            },
                        )
                        val byId = visibleCards.associateBy { it.id }
                        shelves.forEach { shelf ->
                            item(
                                key = "shelf:${shelf.id}",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        t(shelf.title) + " · ${shelf.itemIds.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 8.dp)
                                            .testTag("library_shelf_${shelf.id}"),
                                    )
                                    val shelfItems = shelf.itemIds.mapNotNull { byId[it] }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(shelfItems, key = { "${shelf.id}:${it.id}" }) { item ->
                                            Box(Modifier.width(112.dp)) {
                                                renderCard(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (beautyVariant == "statuts") {
                        val byStatus = visibleCards.groupBy {
                            EsBeautyLogic.statusGroup(it.progress, it.unseenCount)
                        }
                        EsBeautyLogic.STATUS_GROUP_ORDER.forEach { status ->
                            val groupItems = byStatus[status].orEmpty()
                            if (groupItems.isNotEmpty()) {
                                item(
                                    key = "status:$status",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Text(
                                        t(status) + " · ${groupItems.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                                val groupKeys = dev.endlesssea.app.ui.components
                                    .EsSurfaceLogic.stableLazyKeys(
                                        groupItems.map { it.id }, prefix = status,
                                    )
                                itemsIndexed(
                                    groupItems,
                                    key = { index, _ -> groupKeys[index] },
                                ) { _, item -> renderCard(item) }
                            }
                        }
                    } else {
                        itemsIndexed(
                            visibleCards,
                            key = { index, _ -> cardKeys[index] },
                            span = { _, _ ->
                                if (effectiveLayoutVariant == "list") {
                                    GridItemSpan(maxLineSpan)
                                } else {
                                    GridItemSpan(1)
                                }
                            },
                        ) { _, item ->
                            if (effectiveLayoutVariant == "list") {
                                // §tranche14-O : actions par balayage.
                                dev.endlesssea.app.ui.plus.SwipeActionRow(
                                    rightLabel = "Ouvrir",
                                    leftLabel = "Actions",
                                    onSwipeRight = { open(item) },
                                    onSwipeLeft = { editing = item },
                                ) {
                                    renderCard(item)
                                }
                            } else {
                                renderCard(item)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showProfiles) ModalBottomSheet(onDismissRequest = { showProfiles = false }) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            dev.endlesssea.app.profiles.ProfilePanel()
        }
    }
    if (showSync) ModalBottomSheet(onDismissRequest = { showSync = false }) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            LibrarySyncPanel()
        }
    }
    lockPinFor?.let { lockedCategory ->
        AlertDialog(
            onDismissRequest = { lockPinFor = null },
            title = { Text(t("Catégorie verrouillée")) },
            text = {
                OutlinedTextField(
                    value = lockPinInput,
                    onValueChange = { lockPinInput = it.filter { c -> c.isDigit() } },
                    label = { Text(t("Code PIN du profil")) },
                    singleLine = true,
                    visualTransformation =
                        androidx.compose.ui.text.input.PasswordVisualTransformation(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    panelScope.launch {
                        val ok = viewModel.profileRepositoryForLock()
                            .checkPin(activeProfileId, lockPinInput)
                        if (ok) {
                            unlockedCategories = unlockedCategories + lockedCategory
                            lockPinFor = null
                        } else {
                            migrationMessage = "Code incorrect"
                        }
                    }
                }) { Text(t("Déverrouiller")) }
            },
            dismissButton = {
                TextButton(onClick = { lockPinFor = null }) { Text(t("Annuler")) }
            },
        )
    }
    // §14-I : feuille Filtres unique (tri, sens, vue, regroupement,
    // portée), réinitialisation visible. Choix persistés par profil.
    if (showFilters) EsFilterSheet(
        onDismiss = { showFilters = false },
        onReset = {
            libraryPrefs.setSort(activeProfileId, categoryKey, LibraryLayout.Sort.TITLE)
            libraryPrefs.setSortDescending(activeProfileId, categoryKey, null)
            libraryPrefs.setView(activeProfileId, categoryKey, null)
            sortTick++
        },
    ) {
            Text(t("Trier"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    LibraryLayout.Sort.TITLE to "Titre",
                    LibraryLayout.Sort.RATING to "Note",
                    LibraryLayout.Sort.YEAR to "Année",
                    LibraryLayout.Sort.ADDED to "Ajout",
                    LibraryLayout.Sort.PROGRESS to "Progression",
                    LibraryLayout.Sort.UNSEEN to "Non vus",
                    LibraryLayout.Sort.LAST_WATCHED to "Dernier vu",
                    LibraryLayout.Sort.RANDOM to "Aléatoire",
                ).forEach { (sort, label) ->
                    FilterChip(
                        selected = effectiveSort == sort,
                        onClick = {
                            libraryPrefs.setSort(activeProfileId, categoryKey, sort)
                            sortTick++
                        },
                        label = { Text(t(label)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag(
                            "library_sort_${LibraryLayout.sortId(sort)}",
                        ),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = effectiveSortDesc == false,
                    onClick = {
                        libraryPrefs.setSortDescending(activeProfileId, categoryKey, false)
                        sortTick++
                    },
                    label = { Text(t("Croissant")) },
                )
                FilterChip(
                    selected = effectiveSortDesc == true,
                    onClick = {
                        libraryPrefs.setSortDescending(activeProfileId, categoryKey, true)
                        sortTick++
                    },
                    label = { Text(t("Décroissant")) },
                )
                if (effectiveSort == LibraryLayout.Sort.RANDOM) {
                    TextButton(onClick = {
                        libraryPrefs.reshuffle(activeProfileId)
                        sortTick++
                    }) { Text(t("Mélanger")) }
                }
            }
            Text(t("Vue de cette catégorie"), style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "shelf" to "Grille",
                    "dense_grid" to "Grille dense",
                    "list" to "Liste",
                    "folders" to "Dossiers",
                ).forEach { (variant, label) ->
                    FilterChip(
                        selected = effectiveLayoutVariant == variant,
                        onClick = {
                            libraryPrefs.setView(activeProfileId, categoryKey, variant)
                            sortTick++
                        },
                        label = { Text(t(label)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("library_view_$variant"),
                    )
                }
            }
            if (effectiveLayoutVariant == "folders") {
                Text(t("Regrouper par"), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        LibraryLayout.Grouping.CATEGORIES to "Catégories",
                        LibraryLayout.Grouping.SOURCE to "Source",
                        LibraryLayout.Grouping.SMART to "Dynamique",
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = grouping == mode,
                            onClick = {
                                libraryPrefs.setGrouping(activeProfileId, mode)
                                sortTick++
                            },
                            label = { Text(t(label)) },
                        )
                    }
                }
            }
            FilterChip(
                selected = showHidden,
                onClick = { showHidden = !showHidden },
                label = { Text(t("Afficher les titres masqués") + " (${hiddenIds.size})") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("library_show_hidden"),
            )
            Text(dev.endlesssea.app.i18n.t("Afficher"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            if(tab==0) (listOf("Tous les titres" to "ALL") + LIBRARY_TABS.filter{it.second!="LOCAL"}).forEach { (label,id) ->
                TextButton(onClick={savedCollection=id;category=id;showFilters=false}) { Text((if(savedCollection==id) "✓ " else "")+label) }
            } else {
                listOf("Tout sur l'appareil" to "ALL","Téléchargements" to "DOWNLOADS","Mes dossiers" to "LOCAL").forEach { (label,id) ->
                    TextButton(onClick={origin=id;folderCategory=null;showFilters=false}) {Text((if(origin==id&&folderCategory==null) "✓ " else "")+label)}
                }
                categories.take(visibleFilterCategories).forEach { name ->
                    TextButton(onClick={folderCategory=name;origin="LOCAL";showFilters=false}) {
                        Text(dev.endlesssea.app.i18n.t(name))
                    }
                }
                if (visibleFilterCategories < categories.size) {
                    TextButton(
                        onClick = {
                            visibleFilterCategories =
                                (visibleFilterCategories + 10).coerceAtMost(categories.size)
                        },
                        modifier = Modifier.fillMaxWidth()
                            .testTag("library_filter_categories_show_more"),
                    ) {
                        Text(t("Afficher la suite") + " (${categories.size - visibleFilterCategories})")
                    }
                }
            }
    }
    if(manage) ModalBottomSheet(onDismissRequest={manage=false}) {
        Column(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(dev.endlesssea.app.i18n.t("Organiser ma bibliothèque"),style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={manage=false;tab=2;picker.launch(null)}) {Text(dev.endlesssea.app.i18n.t("Ajouter un dossier vidéo"))}
            directories.take(visibleManagedDirectories).forEach { uri ->
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(dev.endlesssea.app.local.LocalNames.pretty(uri),Modifier.weight(1f),maxLines=2)
                    TextButton(onClick={viewModel.removeLocalDir(uri)}) {Text(dev.endlesssea.app.i18n.t("Retirer"))}
                }
            }
            if (visibleManagedDirectories < directories.size) {
                TextButton(
                    onClick = {
                        visibleManagedDirectories =
                            (visibleManagedDirectories + 8).coerceAtMost(directories.size)
                    },
                    modifier = Modifier.fillMaxWidth()
                        .testTag("library_directories_show_more"),
                ) {
                    Text(t("Afficher la suite") + " (${directories.size - visibleManagedDirectories})")
                }
            }
            Text(dev.endlesssea.app.i18n.t("Retirer un dossier ne supprime aucun fichier."),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(newCategory,{newCategory=it},label={Text(dev.endlesssea.app.i18n.t("Nouvelle catégorie"))},modifier=Modifier.padding(top=16.dp))
            TextButton(enabled=newCategory.isNotBlank(),onClick={viewModel.addCategory(newCategory.trim());newCategory=""}) {Text(dev.endlesssea.app.i18n.t("Créer"))}
            categories.take(visibleManagedCategories).forEach { name -> Row(verticalAlignment=Alignment.CenterVertically) {
                Text(dev.endlesssea.app.i18n.t(name),Modifier.weight(1f))
                // §es-221 : verrou de catégorie (toujours / nuit 22h-7h / aucun),
                // déverrouillage par le code PIN du profil.
                val lock = categoryLocks.firstOrNull { it.category == name }
                TextButton(onClick = {
                    when {
                        lock == null -> libraryPrefs.setCategoryLock(
                            activeProfileId, CategoryLock(name, 0, 0),
                        )
                        lock.startHour == lock.endHour -> libraryPrefs.setCategoryLock(
                            activeProfileId, CategoryLock(name, 22, 7),
                        )
                        else -> libraryPrefs.removeCategoryLock(activeProfileId, name)
                    }
                    sortTick++
                }) {
                    Text(
                        t(
                            when {
                                lock == null -> "Verrouiller"
                                lock.startHour == lock.endHour -> "Verrou : toujours"
                                else -> "Verrou : 22h-7h"
                            },
                        ),
                    )
                }
                TextButton(onClick={viewModel.removeCategory(name)}) {Text(dev.endlesssea.app.i18n.t("Retirer la catégorie"))}
            } }
            if (visibleManagedCategories < categories.size) {
                TextButton(
                    onClick = {
                        visibleManagedCategories =
                            (visibleManagedCategories + 10).coerceAtMost(categories.size)
                    },
                    modifier = Modifier.fillMaxWidth()
                        .testTag("library_managed_categories_show_more"),
                ) {
                    Text(t("Afficher la suite") + " (${categories.size - visibleManagedCategories})")
                }
            }
        }
    }
    editing?.let { item ->
        val folder=item.id.takeIf{it.startsWith("local-folder:")}?.removePrefix("local-folder:")
            ?: item.id.takeIf{it.startsWith("local:")}?.removePrefix("local:")
        var editedTitle by remember(item.id) { mutableStateOf(item.title) }
        var editedPoster by remember(item.id) { mutableStateOf(item.posterUrl.orEmpty()) }
        var visibleMigrationCandidates by remember(item.id, migrationCandidates.size) {
            mutableStateOf(minOf(8, migrationCandidates.size))
        }
        var visibleFolderCategories by remember(item.id, categories.size) {
            mutableStateOf(minOf(10, categories.size))
        }
        AlertDialog(onDismissRequest={editing=null},title={Text(dev.endlesssea.app.i18n.t(item.title))},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())) {
            if(folder==null && !item.id.startsWith("downloaded:")) {
                OutlinedTextField(editedTitle,{editedTitle=it},label={Text(dev.endlesssea.app.i18n.t("Titre personnel"))})
                OutlinedTextField(editedPoster,{editedPoster=it},label={Text(dev.endlesssea.app.i18n.t("Affiche : URL"))})
                TextButton(onClick={viewModel.saveCustomMediaMeta(item.id,editedTitle,editedPoster);editing=null}) {Text(dev.endlesssea.app.i18n.t("Enregistrer"))}
            }
            TextButton(onClick={editing=null; val key = downloadedKey(item); if (key != null) onDownloadedFolderClick(key) else open(item)}) {Text(dev.endlesssea.app.i18n.t("Ouvrir la liste"))}
            // §p6 : migration de source choisie (progression/catégories suivent,
            // téléchargements signalés, conflit de suivi présenté dans l'aperçu).
            if (folder == null && !item.id.startsWith("downloaded:")) {
                TextButton(
                    onClick = {
                        panelScope.launch {
                            migrationCandidates =
                                viewModel.migrationCandidates(item.id)
                            if (migrationCandidates.isEmpty()) {
                                migrationMessage =
                                    "Aucune autre source locale pour ce titre"
                            }
                        }
                    },
                    modifier = Modifier.testTag("library_migrate_source"),
                ) { Text(t("Changer de source")) }
                migrationCandidates.take(visibleMigrationCandidates).forEach { candidate ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(
                            "${candidate.title} · ${candidate.sourceLabel}",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            candidate.planSummary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = {
                            viewModel.migrateSource(item.id, candidate.mediaId) { result ->
                                migrationMessage = result
                            }
                            migrationCandidates = emptyList()
                            editing = null
                        }) { Text(t("Migrer vers cette source")) }
                    }
                }
                if (visibleMigrationCandidates < migrationCandidates.size) {
                    TextButton(
                        onClick = {
                            visibleMigrationCandidates = (visibleMigrationCandidates + 8)
                                .coerceAtMost(migrationCandidates.size)
                        },
                        modifier = Modifier.fillMaxWidth()
                            .testTag("library_migration_candidates_show_more"),
                    ) {
                        Text(t("Afficher la suite") +
                            " (${migrationCandidates.size - visibleMigrationCandidates})")
                    }
                }
            }
            val categoryMemberKey = folder?.let { "folder:$it" } ?: item.id
            if (categories.isNotEmpty()) {
                Text(t("Catégories"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val orderedCategories = categories.sortedByDescending { name ->
                    categoryMemberKey in viewModel.categoryItems(name)
                }
                orderedCategories.take(visibleFolderCategories).forEach { name ->
                    val included = categoryMemberKey in viewModel.categoryItems(name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            included,
                            { checked ->
                                if (folder != null) viewModel.setFolderCategory(name, folder, checked)
                                else if (checked != included) viewModel.toggleCategoryItem(name, item.id)
                            },
                        )
                        Text(t(name))
                    }
                }
                if (visibleFolderCategories < orderedCategories.size) {
                    TextButton(onClick = {
                        visibleFolderCategories = (visibleFolderCategories + 10)
                            .coerceAtMost(orderedCategories.size)
                    }) { Text(t("Afficher la suite") + " (${orderedCategories.size - visibleFolderCategories})") }
                }
            }
            TextButton(
                onClick = {
                    libraryPrefs.setHidden(activeProfileId, item.id, item.id !in hiddenIds)
                    sortTick++
                    editing = null
                },
                modifier = Modifier.testTag("library_hide_item"),
            ) {
                Text(t(if (item.id in hiddenIds) "Réafficher" else "Masquer ce titre"))
            }

            // §retrait : l'onglet « Par défaut » n'offrait aucun moyen de
            // retirer une fiche. viewModel.removeFromLibrary existait deja
            // mais n'etait appele que par l'ancien ecran LibraryScreen, qui
            // n'est plus affiche — la fonction etait donc injoignable.
            // Reserve aux fiches de bibliotheque : un dossier local se retire
            // par « Gérer », un telechargement par l'ecran Téléchargements.
            if (folder == null && !item.id.startsWith("downloaded:")) {
                TextButton(
                    onClick = { viewModel.removeFromLibrary(item.id); editing = null },
                    modifier = Modifier.testTag("library_remove_item"),
                ) {
                    Text(
                        dev.endlesssea.app.i18n.t("Retirer de la bibliothèque"),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }},confirmButton={TextButton(onClick={editing=null}) {Text(dev.endlesssea.app.i18n.t("Fermer"))}})
    }
}
