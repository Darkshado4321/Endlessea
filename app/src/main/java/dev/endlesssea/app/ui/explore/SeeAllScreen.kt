package dev.endlesssea.app.ui.explore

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsErrorBanner
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsLocalFilterField
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSkeletonGrid
import dev.endlesssea.app.ui.components.EsSpace

/** Grille « Tout voir » paginée : catalogue complet d'une extension. */
@Composable
fun SeeAllScreen(
    onMediaClick: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: SeeAllViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    // §es-062 : même disposition/densité que explore, résolution unique.
    // La pagination (shouldLoadMore) est inchangée quelle que soit la vue.
    val uiConfig = dev.endlesssea.app.ui.config.LocalUiConfig.current
    val exploreVariant = ExploreLayout.resolve(uiConfig.choices["explore"])
    val exploreParams = uiConfig.params["explore"].orEmpty()
    val exploreDensity = exploreParams["density"]
    val beautyVariant = EsBeautyLogic.beautyVariant(
        "explore", uiConfig.choices["explore"], exploreParams,
    )
    val headerMode = EsBeautyLogic.headerMode(
        exploreParams, EsHeaderMode.COLLAPSING,
    )
    val headerCollapsed = EsBeautyLogic.headerCollapsed(
        headerMode, gridState.firstVisibleItemIndex,
        gridState.firstVisibleItemScrollOffset,
    )
    val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()

    // Pagination automatique quand on approche du bas
    val shouldLoadMore by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= info.totalItemsCount - 6 && last >= 0
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.hasNextPage && !state.loadingMore) viewModel.loadNext()
    }

    var searchOpen by remember { mutableStateOf(false) }
    // §max13b : index alphabétique sur les pages déjà chargées (opt-in).
    var max13bLetter by remember { mutableStateOf<Char?>(null) }
    var query by remember { mutableStateOf("") }
    // Le filtre ne porte que sur les pages deja chargees : il ne relance pas
    // de recherche serveur, et le dire evite de le prendre pour une recherche
    // globale muette.
    val shownItems = remember(state.items, query, max13bLetter) {
        val q = query.trim()
        // Même recherche locale tolérante que la bibliothèque (accents,
        // multi-mots) au lieu d'un contains sensible aux accents.
        val byLetter = dev.endlesssea.app.max13b.LibraryBrain
            .filterByLetter(state.items, max13bLetter)
        if (q.isEmpty()) {
            byLetter
        } else {
            byLetter.filter {
                dev.endlesssea.app.ui.common.TextSearch.matches(q, it.title, it.subtitle)
            }
        }
    }
    val shownKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        shownItems.map { it.id }, prefix = "seeall",
    )

    Column(Modifier.fillMaxSize()) {
        // §14-I : même en-tête que le catalogue parent, filtre local
        // libellé « Filtrer » (il ne relance aucune recherche globale).
        EsScreenHeader(
            title = state.extensionName.ifBlank { "Catalogue" },
            subtitle = if (state.items.isNotEmpty()) {
                "${state.items.size} " + t("titre(s) chargé(s)")
            } else {
                t("Catalogue complet")
            },
            mode = headerMode,
            collapsed = headerCollapsed,
            onBack = onBack,
            actions = {
                if (state.items.isNotEmpty()) {
                    EsHeaderIconButton(
                        icon = Icons.Filled.Shuffle,
                        description = t("Au hasard"),
                        onClick = { state.items.randomOrNull()?.let { onMediaClick(it.id) } },
                    )
                    EsHeaderIconButton(
                        icon = Icons.Filled.Search,
                        description = t("Filtrer ce catalogue"),
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        },
                        selected = searchOpen,
                        testTag = "see_all_filter_toggle",
                    )
                }
            },
        )
        if (searchOpen) {
            EsLocalFilterField(
                value = query,
                onValueChange = { query = it },
                scope = t("ce catalogue chargé"),
                modifier = Modifier.padding(horizontal = EsSpace.LG.dp, vertical = EsSpace.XS.dp),
                testTag = "see_all_filter_input",
            )
        }
        if (state.items.isNotEmpty()) {
            dev.endlesssea.app.max13b.LibraryLetterRail(
                items = state.items,
                selected = max13bLetter,
                onSelect = { max13bLetter = it },
            )
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EsSkeletonGrid()
            }
            state.error != null && state.items.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(EsSpace.XL.dp),
                contentAlignment = Alignment.Center,
            ) {
                EsEmptyBlock(
                    title = "Erreur de chargement",
                    message = state.error ?: "",
                    actionLabel = "Réessayer",
                    onAction = { viewModel.loadNext() },
                )
            }
            // §balayage-I : catalogue vide et filtre sans résultat ont
            // désormais un état explicite (avant : grille blanche muette).
            state.items.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EsEmptyBlock(
                    title = "Catalogue vide",
                    message = "Cette source n'a renvoyé aucun titre pour cette rubrique.",
                    actionLabel = "Réessayer",
                    onAction = { viewModel.loadNext() },
                )
            }
            shownItems.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                EsEmptyBlock(
                    title = "Aucun résultat",
                    message = "Aucun titre chargé ne correspond à ce filtre.",
                    actionLabel = "Effacer le filtre",
                    onAction = { query = ""; max13bLetter = null },
                )
            }
            else -> LazyVerticalGrid(
                modifier = Modifier.fillMaxSize().esFocusRestorer(),
                state = gridState,
                columns = GridCells.Adaptive(
                    when (exploreVariant) {
                        "dense_grid" -> (96f * EsBeautyLogic.densityFactor(beautyVariant, exploreDensity) *
                            cardResolution.cardScale).dp
                        else -> dev.endlesssea.app.ui.components.CardMetrics.columnWidth() *
                            EsBeautyLogic.densityFactor(beautyVariant, exploreDensity)
                    },
                ),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp),
                horizontalArrangement = Arrangement.spacedBy(EsBeautyLogic.gridGapDp(beautyVariant, exploreDensity).dp),
                verticalArrangement = Arrangement.spacedBy(EsBeautyLogic.gridGapDp(beautyVariant, exploreDensity).dp),
            ) {
                itemsIndexed(
                    shownItems,
                    key = { index, _ -> shownKeys[index] },
                    span = { _, _ ->
                        if (exploreVariant == "list") {
                            androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan)
                        } else {
                            androidx.compose.foundation.lazy.grid.GridItemSpan(1)
                        }
                    },
                ) { _, item ->
                    dev.endlesssea.app.ui.components.CatalogPoster(
                        item = item,
                        onClick = { onMediaClick(item.id) },
                        resolution = if (exploreVariant == "list") {
                            cardResolution.withStyle("list")
                        } else {
                            cardResolution
                        },
                    )
                }
                if (state.loadingMore) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.height(28.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                // §balayage-I : échec de page suivante visible et réessayable,
                // au lieu d'une fin de liste silencieuse.
                if (state.error != null && state.items.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        EsErrorBanner(
                            message = state.error ?: "",
                            actionLabel = "Réessayer",
                            onAction = { viewModel.loadNext() },
                            actionTestTag = "see_all_retry_more_button",
                        )
                    }
                }
                if (!state.hasNextPage && state.error == null && state.items.isNotEmpty()) {
                    item {
                        Text(
                            t("— Fin du catalogue —"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
