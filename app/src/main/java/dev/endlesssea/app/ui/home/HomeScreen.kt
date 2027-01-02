package dev.endlesssea.app.ui.home

import android.text.format.DateUtils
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.CatalogLoadingSkeleton
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.components.LocalSectionMenu
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.components.MediaCard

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
) {
    val state by viewModel.uiState.collectAsState()
    var providerSheetOpen by remember { mutableStateOf(false) }
    var sectionEditorOpen by remember { mutableStateOf(false) }
    var addToLibraryTarget by remember { mutableStateOf<String?>(null) }
    val carouselEnabled by viewModel.carouselEnabled.collectAsState()
    val carouselStyle by UiTuning.carouselStyle.collectAsState()
    val healthReports by viewModel.healthReports.collectAsState()
    val sectionPrefs by viewModel.sectionPrefs.collectAsState()
    val sectionMenu = LocalSectionMenu.current

    val providerRequest by HomeUiBus.providerSheetRequest.collectAsState()
    LaunchedEffect(providerRequest) {
        if (providerRequest > 0) providerSheetOpen = true
    }
    LaunchedEffect(state.sourceFilter, state.sources) {
        HomeUiBus.publishProvider(
            state.sources.firstOrNull { it.first == state.sourceFilter }?.second ?: "Toutes mes sources",
            state.sourceFilter,
        )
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // §maintenir : menu contextuel au long-press d'une carte d'accueil.
            var homeLongPressItem by androidx.compose.runtime.remember {
                mutableStateOf<dev.endlesssea.app.search.SearchItemUi?>(null)
            }
            val hasCarousel = carouselEnabled && state.featured.isNotEmpty()
            val largeHero = hasCarousel && isLargeHeroStyle(carouselStyle)
            if (largeHero) {
                item(key = "home_large_hero_${state.sourceFilter}_$carouselStyle") {
                    Box(Modifier.fillMaxWidth()) {
                        FeaturedBanner(
                            items = state.featured,
                            autoScroll = state.bannerAutoScroll,
                            style = carouselStyle,
                            onClick = onMediaClick,
                            onPlay = onMediaClick,
                            onAdd = { addToLibraryTarget = it },
                            onLongClick = { homeLongPressItem = it },
                        )
                        HomeTopBar(
                            activeExtensionName = state.sources.firstOrNull { it.first == state.sourceFilter }?.second,
                            extensionCount = state.sources.size,
                            onOpenSearch = onSearch,
                            onOpenMenu = { providerSheetOpen = true },
                        )
                    }
                }
            } else {
                item(key = "home_top_bar") {
                    HomeTopBar(
                        activeExtensionName = state.sources.firstOrNull { it.first == state.sourceFilter }?.second,
                        extensionCount = state.sources.size,
                        onOpenSearch = onSearch,
                        onOpenMenu = { providerSheetOpen = true },
                    )
                }
                if (hasCarousel) {
                    item(key = "home_carousel_${state.sourceFilter}_$carouselStyle") {
                        when (carouselStyle) {
                            "portrait" -> PortraitCarousel(state.featured, onMediaClick)
                            "affiches" -> PosterPeekCarousel(state.featured, onMediaClick)
                            else -> FeaturedBanner(
                                items = state.featured,
                                autoScroll = state.bannerAutoScroll,
                                style = "classic",
                                onClick = onMediaClick,
                                onPlay = onMediaClick,
                                onAdd = { addToLibraryTarget = it },
                                onLongClick = { homeLongPressItem = it },
                            )
                        }
                    }
                }
            }

            if (state.continueWatching.isNotEmpty()) {
                item(key = "home_continue") {
                    ContinueWatchingRow(
                        items = state.continueWatching,
                        onContinue = onContinue,
                        onOpenDetails = onOpenContinueDetails,
                        onDeleteHistory = viewModel::deleteHistoryEntry,
                        onOpenHistory = sectionMenu.history,
                    )
                }
            }

            if (state.cachedSourcePkgs.isNotEmpty()) {
                item(key = "home_cached_catalog_notice") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("home_cached_catalog_notice"),
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    t("Catalogue enregistré"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val savedAt = state.catalogSnapshotAtMs
                                Text(
                                    if (savedAt > 0L) {
                                        t("Certaines sources affichent leur dernière copie locale") + " · " +
                                            DateUtils.getRelativeTimeSpanString(savedAt)
                                    } else {
                                        t("Certaines sources affichent leur dernière copie locale")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { viewModel.loadRemote(force = true) },
                                enabled = !state.loading,
                            ) { Text(t("Actualiser")) }
                        }
                    }
                }
            }

            // §accueil : la rangee « Pour vous » a ete retiree de l'accueil a la
            // demande de l'utilisateur. Les suggestions restent accessibles par
            // l'ecran dedie, qui sera enrichi (oeuvres similaires, meme studio,
            // personnages et doubleurs).

            val builtRows = when {
                state.sourceFilter == "LOCAL" -> state.localRows
                state.sourceFilter == "ALL" -> state.remoteRows + state.localRows
                else -> state.remoteRows.filter { it.sourcePkg == state.sourceFilter }
            }
            // §accueil : l'ordre, le masquage et le renommage choisis par
            // l'utilisateur s'appliquent ici, apres la construction des rangees.
            val visibleRows = HomeSectionPrefs.apply(builtRows, sectionPrefs)
            if (!state.loading && visibleRows.isEmpty() && state.continueWatching.isEmpty()) {
                item(key = "home_empty") { EmptyHome(onBrowseExtensions = sectionMenu.extensions) }
            }
            visibleRows.forEach { row ->
                item(key = "row-${row.sourcePkg}-${row.category}") {
                    MediaRow(
                        title = row.title,
                        items = row.items,
                        onMediaClick = onMediaClick,
                        iconUrl = row.iconUrl,
                        onSeeAll = if (row.sourcePkg == "LOCAL") null else { { onSeeAll(row.sourcePkg, row.category) } },
                        onHide = { viewModel.hideSection(HomeSectionPrefs.keyOf(row)) },
                    )
                }
            }
        }

        addToLibraryTarget?.let { mediaId ->
            val categories by viewModel.customCategories.collectAsState()
            dev.endlesssea.app.ui.details.CategoryPickerDialog(
                categories = categories,
                initiallySelected = remember(mediaId) { viewModel.categoriesOf(mediaId) },
                onDismiss = { addToLibraryTarget = null },
                onCreateCategory = viewModel::createCategory,
                onConfirm = { chosen ->
                    viewModel.addToCategories(mediaId, chosen)
                    addToLibraryTarget = null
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
                        t("Quelle source alimente les sections de l'accueil ?"),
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

                    state.sources.forEach { (pkg, name, iconUrl) ->
                        ProviderRow(
                            title = name,
                            subtitle = "Catalogue de l'extension $name",
                            iconUrl = iconUrl,
                            selected = state.sourceFilter == pkg,
                            health = healthReports[pkg],
                            onClick = { viewModel.setSourceFilter(pkg); providerSheetOpen = false },
                        )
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
                            Text(t("Trackers (11 services)"))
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
                        t("Utilisez les flèches pour choisir l'ordre des rangées."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    visibleRows.forEachIndexed { index, row ->
                        val key = HomeSectionPrefs.keyOf(row)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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
                    }
                    if (visibleRows.isEmpty()) {
                        Text(
                            t("Aucune section disponible."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    hiddenRows.forEach { row ->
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
                    TextButton(onClick = viewModel::resetSections, modifier = Modifier.fillMaxWidth()) {
                        Text(t("Rétablir l'accueil d'origine"))
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
fun ForYouScreen(
    onMediaClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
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
        if (state.loading && items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CatalogLoadingSkeleton() }
        } else if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                GlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(24.dp)) {
                    Text(t("Aucune suggestion pour le moment."), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                gridItems(items, key = { it.id }) { item ->
                    MediaCard(item = item, onClick = { onMediaClick(item.id) })
                }
            }
        }

        // §maintenir : menu contextuel au long-press d'une carte d'accueil.
        val hp = homeLongPressItem
        if (hp != null) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { homeLongPressItem = null },
            ) {
                DropdownMenuItem(
                    text = { Text(dev.endlesssea.app.i18n.t("Ouvrir")) },
                    onClick = { homeLongPressItem = null; onMediaClick(hp.id) },
                )
                DropdownMenuItem(
                    text = { Text(dev.endlesssea.app.i18n.t("Ajouter à la bibliothèque")) },
                    onClick = { homeLongPressItem = null; addToLibraryTarget = hp.id },
                )
            }
        }
    }
}
