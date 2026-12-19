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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.UiTuning
import dev.endlesssea.app.ui.motion.LocalAppMotion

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
    onOpenSettings: () -> Unit = {},
    onSeeAll: (String, String) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = hiltViewModel(),
    onContinue: (ContinueItemUi) -> Unit = { onMediaClick(it.id) },
    onOpenContinueDetails: (ContinueItemUi) -> Unit = { onMediaClick(it.mediaId) },
    onOpenAgenda: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    var providerSheetOpen by remember { mutableStateOf(false) }
    var forYouOpen by remember { mutableStateOf(false) }
    val carouselStyle by UiTuning.carouselStyle.collectAsState()
    val forYouPlace by viewModel.forYouPlace.collectAsState()
    val healthReports by viewModel.healthReports.collectAsState()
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
    val animationsOn = LocalAppMotion.current.loop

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
            item(key = "home_top_bar") {
                HomeTopBar(
                    activeExtensionName = state.sources.firstOrNull { it.first == state.sourceFilter }?.second,
                    extensionCount = state.sources.size,
                    onOpenSettings = onOpenSettings,
                    onOpenMenu = { providerSheetOpen = true },
                )
            }

            item(key = "home_hero") {
                key(state.sourceFilter) {
                    if (state.featured.isNotEmpty()) {
                        when (carouselStyle) {
                            "portrait" -> PortraitCarousel(items = state.featured, onClick = onMediaClick)
                            "affiches" -> PosterPeekCarousel(items = state.featured, onClick = onMediaClick)
                            else -> FeaturedBanner(
                                items = state.featured,
                                autoScroll = state.bannerAutoScroll && animationsOn,
                                onClick = onMediaClick,
                                onPlay = onMediaClick,
                                onAdd = { viewModel.onAddToLibrary(it) },
                            )
                        }
                    } else if (state.loading) {
                        Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                            CatalogLoadingSkeleton()
                        }
                    } else if (state.localRows.isEmpty()) {
                        EmptyHome(onBrowseExtensions = sectionMenu.extensions)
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

            val forYouItems = state.remoteRows.flatMap { it.items }.distinctBy { it.id }.take(20)
            if ((forYouPlace == "home" || forYouPlace == "both") && forYouItems.isNotEmpty() && state.sourceFilter != "LOCAL") {
                item(key = "home_foryou") {
                    MediaRow(
                        title = "Pour vous",
                        items = forYouItems,
                        onMediaClick = onMediaClick,
                        onSeeAll = { forYouOpen = true },
                    )
                }
            }

            val visibleRows = when {
                state.sourceFilter == "LOCAL" -> state.localRows
                state.sourceFilter == "ALL" -> state.remoteRows + state.localRows
                else -> state.remoteRows.filter { it.sourcePkg == state.sourceFilter }
            }
            visibleRows.forEach { row ->
                item(key = "row-${row.sourcePkg}-${row.category}") {
                    MediaRow(
                        title = row.title,
                        items = row.items,
                        onMediaClick = onMediaClick,
                        iconUrl = row.iconUrl,
                        onSeeAll = if (row.sourcePkg == "LOCAL") null else { { onSeeAll(row.sourcePkg, row.category) } },
                    )
                }
            }
        }

        if (providerSheetOpen) {
            ModalBottomSheet(onDismissRequest = { providerSheetOpen = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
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

        if (forYouOpen) {
            val mixed = state.remoteRows.flatMap { it.items }.distinctBy { it.id }.take(40)
            ModalBottomSheet(onDismissRequest = { forYouOpen = false }) {
                Text(
                    t("Pour vous"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    maxLines = 1,
                )
                Text(
                    t("Suggestions de toutes les extensions, pas d'une seule source."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth().height(560.dp),
                ) {
                    gridItems(mixed, key = { it.id }) { item ->
                        MediaCard(
                            item = item,
                            onClick = { forYouOpen = false; onMediaClick(item.id) },
                        )
                    }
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
    val items = state.remoteRows.flatMap { it.items }.distinctBy { it.id }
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
    }
}
