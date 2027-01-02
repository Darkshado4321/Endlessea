@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.endlesssea.app.ui.search

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard

/** Shared light UI model for catalog rows across screens. */
data class SearchItemUi(
    val id: String,
    val title: String,
    val posterUrl: String? = null,
    val bannerUrl: String? = null,
    val subtitle: String? = null,
    /** Note sur 10 fournie par la source (badge ⭐). */
    val rating: Double? = null,
    /** Langues audio annoncées par la source (« VF », « VOSTFR »…). */
    val audioLangs: List<String> = emptyList(),
    /** §recherche-groupée : extension d'origine (pkg + nom affiché). */
    val sourcePkg: String = "",
    val sourceName: String = "",
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val type: dev.endlesssea.extensions.api.model.MediaType? = null,
    /**
     * Progression de lecture, 0f..1f, ou null quand elle est inconnue.
     *
     * §personnalisation : `CardStyleSpec.progress` decrivait depuis le
     * depart quatre formes de barre (aucune, barre, pastille, dessous),
     * mais `MediaCard` ne lisait jamais ce champ et aucune carte ne portait
     * de progression. Le reglage existait sans effet possible.
     */
    val progress: Float? = null,
)

/**
 * Recherche multi-extensions (spec §12) : une requête interroge tous les providers
 * activés, les résultats sont regroupés/dédupliqués, les erreurs isolées par source.
 */
@Composable
fun SearchScreen(
    onMediaClick: (String) -> Unit,
    /** §recherche-source : source imposée par l'appelant (bouton de la barre du haut). */
    initialSource: String = "ALL",
    initialQuery: String = "",
    viewModel: SearchViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    androidx.compose.runtime.LaunchedEffect(initialQuery) { if (initialQuery.isNotBlank()) viewModel.onQueryChange(initialQuery) }
    val focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(Unit) { focusRequester.requestFocus(); keyboard?.show() }
    androidx.compose.runtime.LaunchedEffect(initialSource) {
        // §recherche-persistence : une source imposee par la route (différente
        // d'ALL) est appliquee. « ALL » = aucune restriction demandee : on ne
        // force pas le filtre à « ALL », sinon on écraserait la source
        // restauree par le ViewModel (session persistante) à chaque entree.
        if (initialSource.isNotBlank() && initialSource != "ALL") {
            viewModel.setSourceFilter(initialSource)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val excluded by viewModel.searchExcluded.collectAsState()
        val resultsOnly by viewModel.resultsOnly.collectAsState()
        val sourceItems by viewModel.sourceItems.collectAsState()
        var showSourcePicker by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(false)
        }
        var imageSearch by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var showDiscoveryDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

        val history by viewModel.searchHistory.collectAsState()
        val activeSource = sourceItems.firstOrNull { it.id == state.sourceFilter }
        val globalEnabledSourceCount = sourceItems.count { it.id !in excluded }
        // §maintenir : menu contextuel au long-press d'une carte (ouvert/supprimer).
        var longPressItem by androidx.compose.runtime.remember {
            mutableStateOf<dev.endlesssea.app.search.SearchItemUi?>(null)
        }
        // §miyomi : tri des résultats (pertinence / note / titre / année).
        var sortBy by androidx.compose.runtime.remember {
            mutableStateOf("relevance")
        }
        var sortMenuOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("search_query_input"),
                    placeholder = {
                        Text(
                            if (activeSource != null) "${t("Chercher dans")} ${activeSource.name}…"
                            else t("One Piece, Naruto, un film…"),
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.onQueryChange("") },
                                modifier = Modifier.size(48.dp).testTag("search_clear_button"),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = t("Effacer"))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            viewModel.submitQuery()
                            keyboard?.hide()
                        },
                    ),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                )

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = { imageSearch = true },
                        modifier = Modifier.size(48.dp).testTag("search_image_button"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = t("Depuis une image"))
                    }
                    if (imageSearch) {
                        dev.endlesssea.app.scene.ImageSearchSheet(onDismiss = { imageSearch = false }) { title ->
                            viewModel.onQueryChange(title)
                            viewModel.submitQuery(title)
                        }
                    }
                    androidx.compose.material3.FilterChip(
                        selected = showDiscoveryDialog || state.discoveryResults.isNotEmpty(),
                        onClick = { showDiscoveryDialog = true },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("search_discovery_button"),
                        label = { Text(t("Découverte"), maxLines = 1, softWrap = false) },
                    )
                    androidx.compose.material3.AssistChip(
                        onClick = { showSourcePicker = true },
                        modifier = Modifier.testTag("search_sources_chip"),
                        label = {
                            Text(
                                if (sourceItems.isNotEmpty() && globalEnabledSourceCount == sourceItems.size) {
                                    t("Sources : toutes")
                                } else {
                                    "${t("Sources")} : $globalEnabledSourceCount / ${sourceItems.size}"
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                    androidx.compose.material3.FilterChip(
                        selected = resultsOnly,
                        onClick = { viewModel.setResultsOnly(!resultsOnly) },
                        modifier = Modifier.testTag("search_results_only_chip"),
                        label = { Text(t("Résultats seuls"), maxLines = 1, softWrap = false) },
                    )
                    // §miyomi : tri des résultats (pertinence / note / titre / année).
                    androidx.compose.material3.AssistChip(
                        onClick = { sortMenuOpen = true },
                        label = { Text(t("Trier")) },
                        modifier = Modifier.testTag("search_sort_button"),
                    )
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        listOf(
                            "relevance" to t("Pertinence"),
                            "rating" to t("Note"),
                            "title" to t("Titre"),
                            "year" to t("Année"),
                        ).forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = { sortBy = key; sortMenuOpen = false },
                            )
                        }
                    }
                }

                // ---- Filtres transmis aux extensions (FilterSet : type + langue)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("ANIME" to "Anime", "MOVIE" to "Film", "SERIES" to "Série").forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = key in state.selTypes,
                            onClick = { viewModel.toggleType(key) },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                    Text(
                        "│",
                        color = MaterialTheme.colorScheme.outline,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    androidx.compose.material3.FilterChip(
                        selected = state.selLangs.isEmpty(),
                        onClick = { viewModel.clearLangs() },
                        label = { Text(t("Toutes"), maxLines = 1, softWrap = false) },
                    )
                    dev.endlesssea.app.ui.details.AudioLanguageChoices.search.filter { it.first != "all" }.forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = key in state.selLangs,
                            onClick = { viewModel.toggleLang(key) },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                if (sourceItems.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.FilterChip(
                            selected = state.sourceFilter == "ALL",
                            onClick = { viewModel.setSourceFilter("ALL") },
                            modifier = Modifier.testTag("search_source_chip_ALL"),
                            label = { Text(t("Toutes"), maxLines = 1, softWrap = false) },
                        )
                        sourceItems.filter { it.id !in excluded || it.id == state.sourceFilter }.forEach { src ->
                            androidx.compose.material3.FilterChip(
                                selected = state.sourceFilter == src.id,
                                onClick = { viewModel.setSourceFilter(src.id) },
                                modifier = Modifier.testTag("search_source_chip_${src.id}"),
                                label = { Text(src.name, maxLines = 1, softWrap = false) },
                            )
                        }
                    }
                }
            }
        }

        if (showSourcePicker) {
            val sources by viewModel.availableSources.collectAsState()
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSourcePicker = false },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showSourcePicker = false }) {
                        Text(t("Fermer"))
                    }
                },
                title = { Text(t("Sources interrogées")) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(380.dp))
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (sources.isEmpty()) {
                            Text(t("Aucune extension activée."))
                        } else {
                            val enabledCount = sources.count { (id, _) -> id !in excluded }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "$enabledCount / ${sources.size} ${t("sources")}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = viewModel::enableAllSearchSources,
                                    enabled = enabledCount < sources.size,
                                ) { Text(t("Toutes")) }
                                TextButton(
                                    onClick = viewModel::disableAllSearchSources,
                                    enabled = enabledCount > 0,
                                ) { Text(t("Aucune")) }
                            }
                            if (enabledCount == 0) {
                                Text(
                                    t("Sélectionnez au moins une source pour la recherche globale."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                        sources.forEach { (id, name) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.toggleSearchSource(id) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = id !in excluded,
                                    onCheckedChange = { viewModel.toggleSearchSource(id) },
                                )
                                Text(t(name))
                            }
                        }
                    }
                },
            )
        }

        if (state.perExtensionErrors.isNotEmpty()) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.perExtensionErrors.forEach { (ext, msg) ->
                        Text(
                            "$ext : $msg",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        if (showDiscoveryDialog) {
            SearchDiscoveryDialog(
                filter = state.discoveryFilter,
                onUpdateFilter = viewModel::updateDiscoveryFilter,
                onDiscover = { viewModel.discoverCatalog() },
                onReset = viewModel::clearDiscoveryResults,
                onDismiss = { showDiscoveryDialog = false },
            )
        }

        SearchDiscoveryResultsStrip(
            loading = state.discoveryLoading,
            hits = state.discoveryResults,
            onSelectTitle = { title ->
                viewModel.onQueryChange(title)
                viewModel.submitQuery(title)
                keyboard?.hide()
            },
            onClear = viewModel::clearDiscoveryResults,
        )

        if (state.loading) {
            if (state.results.isEmpty()) dev.endlesssea.app.ui.components.CatalogLoadingSkeleton()
            else dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.padding(8.dp))
        }

        // Tendances : l'ecran vide n'offrait que l'historique.
        val trending by viewModel.trending.collectAsState()
        if (state.query.isBlank() && trending.isNotEmpty()) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("search_trending_card"),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    t("Tendances"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    trending.forEach { title ->
                        androidx.compose.material3.SuggestionChip(
                            onClick = {
                                viewModel.onQueryChange(title)
                                viewModel.submitQuery(title)
                                keyboard?.hide()
                            },
                            label = { Text(title, maxLines = 1) },
                            modifier = Modifier.testTag("search_trending_chip"),
                        )
                    }
                }
            }
        }

        if (state.query.isBlank() && history.isNotEmpty()) {
            var showAllHistory by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val visibleHistory = if (showAllHistory) history else history.take(6)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("search_history_card"),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                "${t("Recherches récentes")} (${history.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(
                            onClick = viewModel::clearSearchHistory,
                            modifier = Modifier.testTag("search_history_clear_all"),
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(t("Tout effacer"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    visibleHistory.forEachIndexed { index, pastQuery ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.onQueryChange(pastQuery)
                                    viewModel.submitQuery(pastQuery)
                                    keyboard?.hide()
                                }
                                .padding(vertical = 6.dp)
                                .testTag("search_history_item_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                pastQuery,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { viewModel.onQueryChange(pastQuery) },
                                modifier = Modifier.size(48.dp).testTag("search_history_fill_$index"),
                            ) {
                                Icon(
                                    Icons.Filled.NorthWest,
                                    contentDescription = t("Compléter"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeHistoryQuery(pastQuery) },
                                modifier = Modifier.size(48.dp).testTag("search_history_remove_$index"),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = t("Supprimer"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    if (history.size > 6) {
                        TextButton(
                            onClick = { showAllHistory = !showAllHistory },
                            modifier = Modifier.align(Alignment.End).testTag("search_history_expand_toggle"),
                        ) {
                            Text(
                                if (showAllHistory) t("Réduire") else "${t("Afficher tout")} (${history.size})",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        if (state.results.isEmpty() && state.query.isNotBlank() && !state.loading) {
            dev.endlesssea.app.ui.components.EsEmptyState(
                title = t("Aucun résultat"),
                message = t("Essayez un autre titre ou vérifiez vos filtres."),
                icon = Icons.Filled.Search,
                modifier = Modifier.fillMaxWidth().height(260.dp),
            )
        }

        // §defilement-recherche : la grille demandait `fillMaxSize()` alors
        // qu'elle est le dernier enfant d'une Column deja occupee par la barre
        // de recherche, les bandeaux d'erreur, les tendances et l'historique.
        // Elle reclamait donc TOUTE la hauteur du parent, poussant son propre
        // bas hors de l'ecran : les dernieres fiches etaient inatteignables et
        // le defilement semblait bloque. Meme cause que sur l'ecran des
        // extensions. `weight(1f)` lui donne l'espace restant, pas davantage.
        //
        // La largeur de colonne vient de CardMetrics, comme pour toutes les
        // autres grilles : une cellule fait la largeur de la carte qu'elle
        // contient, quel que soit le style et l'echelle choisis.
        val cardGapNow by dev.endlesssea.app.ui.components.UiTuning.cardGap.collectAsState()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth()),
            contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(cardGapNow.dp),
            verticalArrangement = Arrangement.spacedBy(cardGapNow.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            if (state.query.isBlank() && sourceItems.isNotEmpty()) {
                item(key = "search_sources_direct_header", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        t("Chercher directement dans une source"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                items(sourceItems, key = { "direct:${it.id}" }, span = { GridItemSpan(1) }) { src ->
                    val selected = state.sourceFilter == src.id
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_direct_source_${src.id}")
                            .clickable {
                                viewModel.setSourceFilter(if (selected) "ALL" else src.id)
                                focusRequester.requestFocus()
                                keyboard?.show()
                            },
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (!src.iconUrl.isNullOrBlank()) {
                                dev.endlesssea.app.SafeAsyncImage(
                                    url = src.iconUrl,
                                    contentDescription = src.name,
                                    modifier = Modifier.size(34.dp),
                                )
                            } else {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                src.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            // §recherche-groupée : un en-tête PAR extension — on sait toujours
            // quelle source a renvoyé quelle vignette.
            // §miyomi : tri des résultats (pertinence/note/titre/année).
            val sortedResults = when (sortBy) {
                "rating" -> state.results.sortedByDescending { it.rating ?: 0.0 }
                "title" -> state.results.sortedBy { it.title.lowercase() }
                "year" -> state.results.sortedByDescending { it.year ?: 0 }
                else -> state.results
            }
            val groups = if (resultsOnly) mapOf("" to sortedResults)
            else sortedResults.groupBy { it.sourceName.ifBlank { "Source" } }
            groups.forEach { (srcName, rows) ->
                if (srcName.isNotBlank()) item(key = "hdr:$srcName", span = { GridItemSpan(maxLineSpan) }) {
                    GlassCard(
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            srcName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
                items(rows, key = { it.id }) { item ->
                    dev.endlesssea.app.ui.components.CatalogPoster(
                        item = item,
                        onClick = { onMediaClick(item.id) },
                        onLongClick = { longPressItem = item },
                    )
                }
            }
        }

        // §maintenir : menu contextuel au long-press d'une carte de résultat.
        val lp = longPressItem
        if (lp != null) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { longPressItem = null },
            ) {
                DropdownMenuItem(
                    text = { Text(dev.endlesssea.app.i18n.t("Ouvrir")) },
                    onClick = { longPressItem = null; onMediaClick(lp.id) },
                )
                DropdownMenuItem(
                    text = { Text(dev.endlesssea.app.i18n.t("Supprimer")) },
                    onClick = { longPressItem = null; viewModel.removeMedia(lp.id) },
                )
            }
        }
    }
}
