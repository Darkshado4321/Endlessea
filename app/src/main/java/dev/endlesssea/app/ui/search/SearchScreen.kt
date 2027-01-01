@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package dev.endlesssea.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.derivedStateOf
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsEmptyBlock
import dev.endlesssea.app.ui.components.EsErrorBanner
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSectionHeader
import dev.endlesssea.app.ui.components.EsSkeletonGrid
import dev.endlesssea.app.ui.components.EsSpace
import dev.endlesssea.app.ui.components.EsTrendPosterTile
import dev.endlesssea.app.ui.components.EsTonalCard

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
    /** Une facette (genre, chaîne, interprète, studio) ouvre un catalogue filtré. */
    val resultKind: dev.endlesssea.extensions.api.model.SearchResultKind =
        dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA,
    val actionQuery: String? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val type: dev.endlesssea.extensions.api.model.MediaType? = null,
    /** Titres source alternatifs, utilises pour retrouver la meme oeuvre. */
    val altTitles: List<String> = emptyList(),
    /**
     * Progression de lecture, 0f..1f, ou null quand elle est inconnue.
     *
     * §personnalisation : `CardStyleSpec.progress` decrivait depuis le
     * depart quatre formes de barre (aucune, barre, pastille, dessous),
     * mais `MediaCard` ne lisait jamais ce champ et aucune carte ne portait
     * de progression. Le reglage existait sans effet possible.
     */
    val progress: Float? = null,
    /**
     * §es-051 (tranche 2) : champs additifs optionnels pour les badges
     * par coin et les tris de bibliothèque. Tous à défaut neutre : un
     * item qui ne les porte pas s'affiche exactement comme avant, et
     * aucun écran ne fait de fetch pour les remplir.
     */
    /** Statut lisible déjà connu (« En cours », « Terminé »…). */
    val statusLabel: String? = null,
    /** Épisodes restants annoncés par la source, si connus. */
    val remainingCount: Int? = null,
    /** Épisodes non vus calculés localement (bibliothèque). */
    val unseenCount: Int? = null,
    /** Date d'ajout à la bibliothèque (epoch ms), pour le tri. */
    val addedAt: Long? = null,
    /** Item marqué spoiler par sa source ; masqué si anti-spoiler actif. */
    val spoiler: Boolean = false,
    /** §tranche15-C : total d'épisodes connu (null = inconnu, jamais estimé). */
    val episodeCount: Int? = null,
    /** §tranche15-C : favori du profil actif, quand l'écran le sait. */
    val favorite: Boolean = false,
)

/**
 * Recherche multi-extensions (spec §12) : une requête interroge tous les providers
 * activés, les résultats sont regroupés/dédupliqués, les erreurs isolées par source.
 */
@Composable
fun SearchScreen(
    onMediaClick: (String) -> Unit,
    /** §tranche14-O : actions locales de la recherche globale. */
    onOpenSettings: () -> Unit = {},
    onOpenExtensions: () -> Unit = {},
    /** §recherche-source : source imposée par l'appelant (bouton de la barre du haut). */
    initialSource: String = "ALL",
    initialQuery: String = "",
    viewModel: SearchViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val openResult: (SearchItemUi) -> Unit = { item ->
        if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) {
            onMediaClick(item.id)
        } else {
            viewModel.openSearchEntity(item)
        }
    }
    androidx.compose.runtime.LaunchedEffect(initialQuery) { if (initialQuery.isNotBlank()) viewModel.onQueryChange(initialQuery) }
    val focusRequester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    // ES-160 : sur TV, clavier à l'écran D-pad ci-dessous ; on ne force ni
    // le focus du champ ni l'IME système (disponible au clic du champ).
    val formFactor = dev.endlesssea.app.navigation.LocalEsFormFactor.current
    var showTvKeyboard by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(true)
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!formFactor.isTelevision) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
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
        val excluded by viewModel.searchExcluded.collectAsStateWithLifecycle()
        val resultsOnly by viewModel.resultsOnly.collectAsStateWithLifecycle()
        val sourceItems by viewModel.sourceItems.collectAsStateWithLifecycle()
        var visibleFilterSources by androidx.compose.runtime.remember(sourceItems.size) {
            androidx.compose.runtime.mutableStateOf(minOf(8, sourceItems.size))
        }
        var showSourcePicker by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(false)
        }
        var imageSearch by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var showDiscoveryDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        var showBlacklistDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        val blockedKeywords by viewModel.blockedKeywords.collectAsStateWithLifecycle()
        // §max13b : raffinement local opt-in (défaut inchangé).
        val max13bContext = androidx.compose.ui.platform.LocalContext.current
        var max13bCluster by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(
                dev.endlesssea.app.max13b.Max13bPrefs.clusterEnabled(max13bContext),
            )
        }
        var max13bSelection by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(
                dev.endlesssea.app.max13b.ResultRefine.Selection(),
            )
        }
        val max13bDisplay = androidx.compose.runtime.remember(
            state.results, max13bSelection, max13bCluster,
        ) {
            val filtered = dev.endlesssea.app.max13b.ResultRefine.apply(
                state.results, max13bSelection,
            )
            if (max13bCluster) {
                dev.endlesssea.app.max13b.ResultRefine.clusteredItems(filtered)
            } else {
                filtered
            }
        }

        val needsHistory = state.query.isBlank() ||
            (state.results.isEmpty() && state.localHits.isEmpty())
        val history = if (needsHistory) {
            viewModel.searchHistory.collectAsStateWithLifecycle().value
        } else {
            emptyList()
        }
        val searchMemory = if (state.query.isBlank()) {
            val searchMemoryVersion =
                viewModel.searchMemoryVersion.collectAsStateWithLifecycle().value
            androidx.compose.runtime.remember(searchMemoryVersion, history) {
                viewModel.searchMemoryEntries().associateBy { it.query.lowercase() }
            }
        } else {
            emptyMap()
        }
        val activeSource = state.selectedSources.singleOrNull()
            ?.let { id -> sourceItems.firstOrNull { it.id == id } }
        // §14-I : socle beauté — params document famille search, lus ici.
        // Défaut calme : en-tête rétractable, page vide éditoriale,
        // une rangée de filtres + feuille, récents au focus.
        val uiConfigTop = dev.endlesssea.app.ui.config.LocalUiConfig.current
        val searchParams = uiConfigTop.params["search"].orEmpty()
        val beautyVariant = EsBeautyLogic.beautyVariant(
            "search", uiConfigTop.choices["search"], searchParams,
        )
        val headerMode = EsBeautyLogic.headerMode(
            searchParams,
            if (beautyVariant == "dense") {
                dev.endlesssea.app.ui.components.EsHeaderMode.FIXED_COMPACT
            } else {
                dev.endlesssea.app.ui.components.EsHeaderMode.COLLAPSING
            },
        )
        var fieldFocused by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(false)
        }
        var showFilterSheet by androidx.compose.runtime.remember {
            androidx.compose.runtime.mutableStateOf(false)
        }
        val searchGridState = rememberLazyGridState()
        val headerCollapsed by androidx.compose.runtime.remember(headerMode) {
            derivedStateOf {
                EsBeautyLogic.headerCollapsed(
                    headerMode,
                    searchGridState.firstVisibleItemIndex,
                    searchGridState.firstVisibleItemScrollOffset,
                )
            }
        }
        val catalogFiltersActive = state.discoveryFilter.run {
            format.isNotBlank() || status.isNotBlank() || season.isNotBlank() ||
                year != null || includeGenres.isNotEmpty() || excludeGenres.isNotEmpty() ||
                minScorePercent > 0 || sort != "POPULARITY_DESC"
        }
        val activeFilterCount = EsBeautyLogic.activeFilterCount(
            state.selTypes.size,
            state.selLangs.size,
            state.selectedSources.size,
            excluded.size,
            blockedKeywords.size,
            if (catalogFiltersActive) 1 else 0,
        )
        // §14-I : en-tête unique titré (avant : aucun titre, carte verre
        // fixe ~190 dp, 3 rangées de chips). Champ + une rangée de
        // filtres ; type/langue/source/actions dans la feuille Filtres.
        EsScreenHeader(
            title = "Recherche",
            subtitle = when {
                state.results.isNotEmpty() ->
                    "${state.results.size} " + t("résultat(s)") +
                        if (activeSource != null) " · ${activeSource.name}" else ""
                activeSource != null -> t("Dans") + " ${activeSource.name}"
                sourceItems.isNotEmpty() ->
                    "${sourceItems.size - excluded.size} " + t("source(s) interrogée(s)")
                else -> t("Anime, films et séries, sur vos sources")
            },
            mode = headerMode,
            collapsed = headerCollapsed,
            inset = false,
            modifier = Modifier.widthIn(max = 880.dp),
            actions = {
                EsHeaderIconButton(
                    icon = Icons.Filled.Extension,
                    description = t("Extensions"),
                    onClick = onOpenExtensions,
                    testTag = "search_extensions_button",
                )
                EsHeaderIconButton(
                    icon = Icons.Filled.Image,
                    description = t("Depuis une image"),
                    onClick = { imageSearch = true },
                    testTag = "search_image_button",
                )
                EsHeaderIconButton(
                    icon = Icons.Filled.AutoAwesome,
                    description = t("Découverte"),
                    onClick = { showDiscoveryDialog = true },
                    selected = showDiscoveryDialog || state.discoveryResults.isNotEmpty(),
                    loading = state.discoveryLoading,
                    testTag = "search_discovery_button",
                )
            },
        )
        if (imageSearch) {
            dev.endlesssea.app.scene.ImageSearchSheet(onDismiss = { imageSearch = false }) { title ->
                viewModel.onQueryChange(title)
            }
        }
        Column(
            Modifier.widthIn(max = 880.dp).fillMaxWidth()
                .padding(top = EsSpace.SM.dp),
            verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .testTag("search_query_input"),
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
            EsFilterBar(
                activeCount = activeFilterCount,
                onOpenFilters = { showFilterSheet = true },
                filtersTestTag = "search_filters_button",
            ) {
                EsChoiceChip(
                    label = "Résultats seuls",
                    selected = resultsOnly,
                    onClick = { viewModel.setResultsOnly(!resultsOnly) },
                    modifier = Modifier.testTag("search_results_only_chip"),
                )
                // Source courante lisible sans ouvrir la feuille.
                EsChoiceChip(
                    label = when {
                        state.selectedSources.isEmpty() -> "Toutes les sources"
                        state.selectedSources.size == 1 -> activeSource?.name ?: "1 source"
                        else -> "${state.selectedSources.size} sources"
                    },
                    selected = state.selectedSources.isNotEmpty(),
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.testTag("search_source_current_chip"),
                )
                state.selTypes.forEach { key ->
                    EsChoiceChip(
                        label = when (key) {
                            "ANIME" -> "Anime"
                            "MOVIE" -> "Film"
                            else -> "Série"
                        },
                        selected = true,
                        onClick = { viewModel.toggleType(key) },
                    )
                }
            }
        }
        if (showFilterSheet) {
            EsFilterSheet(
                onDismiss = { showFilterSheet = false },
                onReset = {
                    viewModel.setSourceFilter("ALL")
                    viewModel.clearLangs()
                    state.selTypes.forEach { viewModel.toggleType(it) }
                    viewModel.resetDiscoveryFilter()
                },
            ) {
                EsFilterGroup(t("Type")) {
                    listOf("ANIME" to "Anime", "MOVIE" to "Film", "SERIES" to "Série")
                        .forEach { (key, label) ->
                            EsChoiceChip(
                                label = label,
                                selected = key in state.selTypes,
                                onClick = { viewModel.toggleType(key) },
                            )
                        }
                }
                EsFilterGroup(t("Langue audio")) {
                    EsChoiceChip(
                        label = "Toutes",
                        selected = state.selLangs.isEmpty(),
                        onClick = { viewModel.clearLangs() },
                    )
                    dev.endlesssea.app.ui.details.AudioLanguageChoices.search
                        .filter { it.first != "all" }.forEach { (key, label) ->
                            EsChoiceChip(
                                label = label,
                                selected = key in state.selLangs,
                                onClick = { viewModel.toggleLang(key) },
                            )
                        }
                }
                EsFilterGroup(t("Filtres du catalogue")) {
                    androidx.compose.material3.AssistChip(
                        onClick = {
                            showFilterSheet = false
                            showDiscoveryDialog = true
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("search_catalog_filters_chip"),
                        label = {
                            Text(
                                if (catalogFiltersActive) {
                                    t("Genre, année, statut… actifs")
                                } else {
                                    t("Genre, année, statut…")
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
                if (sourceItems.isNotEmpty()) {
                    EsFilterGroup(t("Source")) {
                        EsChoiceChip(
                            label = "Toutes",
                            selected = state.selectedSources.isEmpty(),
                            onClick = { viewModel.setSourceFilter("ALL") },
                            modifier = Modifier.testTag("search_source_chip_ALL"),
                        )
                        val selectableSources = sourceItems
                            .filter { it.id !in excluded }
                            .sortedByDescending { it.id in state.selectedSources }
                        selectableSources.take(visibleFilterSources).forEach { src ->
                            EsChoiceChip(
                                label = src.name,
                                selected = src.id in state.selectedSources,
                                onClick = { viewModel.toggleSourceFilter(src.id) },
                                modifier = Modifier.testTag("search_source_chip_${src.id}"),
                            )
                        }
                        if (visibleFilterSources < selectableSources.size) {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    visibleFilterSources = (visibleFilterSources + 8)
                                        .coerceAtMost(selectableSources.size)
                                },
                                modifier = Modifier.testTag("search_filter_sources_show_more"),
                            ) {
                                Text(t("Afficher la suite") +
                                    " (${selectableSources.size - visibleFilterSources})")
                            }
                        }
                    }
                }
                EsFilterGroup(t("Actions")) {
                    androidx.compose.material3.AssistChip(
                        onClick = { showFilterSheet = false; showSourcePicker = true },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("search_sources_chip"),
                        label = {
                            Text(
                                if (excluded.isEmpty()) t("Sources : toutes")
                                else "${t("Sources")} : ${excluded.size} désactivée(s)",
                                maxLines = 1, softWrap = false,
                            )
                        },
                    )
                    if (state.query.trim().length >= 2) {
                        androidx.compose.material3.AssistChip(
                            onClick = { viewModel.saveCurrentSearch() },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("search_save_chip"),
                            label = { Text(t("Épingler"), maxLines = 1, softWrap = false) },
                        )
                    }
                    androidx.compose.material3.AssistChip(
                        onClick = { showFilterSheet = false; showBlacklistDialog = true },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Block,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("search_blacklist_chip"),
                        label = {
                            Text(
                                if (blockedKeywords.isEmpty()) t("Mots bloqués")
                                else "${t("Mots bloqués")} (${blockedKeywords.size})",
                                maxLines = 1, softWrap = false,
                            )
                        },
                    )
                }
            }
        }

        if (formFactor.isTelevision) {
            if (showTvKeyboard) {
                TvKeyboard(
                    query = state.query,
                    onQueryChange = viewModel::onQueryChange,
                    onSearch = { viewModel.submitQuery() },
                    onHide = { showTvKeyboard = false },
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .padding(vertical = 6.dp),
                )
            } else {
                androidx.compose.material3.TextButton(
                    onClick = { showTvKeyboard = true },
                    modifier = Modifier.testTag("tv_keyboard_show"),
                ) { Text(dev.endlesssea.app.i18n.t("Afficher le clavier TV")) }
            }
        }

        // §es-072 : suggestions locales (historique/tendances/résultats).
        if (state.query.isNotBlank() && state.suggestions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.suggestions.forEach { suggestion ->
                    androidx.compose.material3.SuggestionChip(
                        onClick = {
                            viewModel.onQueryChange(suggestion.text)
                            viewModel.submitQuery(suggestion.text)
                            keyboard?.hide()
                        },
                        label = { Text(suggestion.text, maxLines = 1) },
                        modifier = Modifier.testTag("search_suggestion_chip"),
                    )
                }
            }
        }

        // §max13b : requête comprise, proposée jamais imposée.
        if (state.query.isNotBlank()) {
            dev.endlesssea.app.max13b.UnderstoodQueryChip(
                understood = dev.endlesssea.app.max13b.SearchBrain.understand(state.query),
                onApply = { understood ->
                    understood.types.forEach { type ->
                        if (type !in state.selTypes) viewModel.toggleType(type)
                    }
                    understood.langs.forEach { lang ->
                        if (lang !in state.selLangs) viewModel.toggleLang(lang)
                    }
                    understood.excludedWords.forEach { viewModel.addBlockedKeyword(it) }
                    // Année comprise : appliquée comme facette décennie locale.
                    understood.year?.let { year ->
                        val decade = "${year / 10 * 10}s"
                        max13bSelection = dev.endlesssea.app.max13b.ResultRefine.Selection(
                            max13bSelection.keys + "DECADE:$decade",
                        )
                    }
                    viewModel.onQueryChange(understood.cleaned)
                    viewModel.submitQuery(understood.cleaned)
                },
            )
        }

        // §es-034 : retour visible de l'épinglage.
        state.savedSearchFeedback?.let { feedback ->
            EsTonalCard(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        t(
                            when (feedback) {
                                "saved" -> "Recherche épinglée sur l'accueil, filtres compris."
                                "exists" -> "Cette recherche est déjà épinglée."
                                else -> "Limite de recherches épinglées atteinte."
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::clearSavedSearchFeedback) {
                        Text(t("OK"))
                    }
                }
            }
        }

        // §es-230 : gestion de la liste noire locale.
        if (showBlacklistDialog) {
            var newKeyword by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf("")
            }
            var visibleBlockedCount by androidx.compose.runtime.remember(blockedKeywords.size) {
                androidx.compose.runtime.mutableStateOf(minOf(8, blockedKeywords.size))
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showBlacklistDialog = false },
                confirmButton = {
                    TextButton(onClick = { showBlacklistDialog = false }) { Text(t("Fermer")) }
                },
                dismissButton = {
                    if (blockedKeywords.isNotEmpty()) {
                        TextButton(
                            onClick = { viewModel.clearBlockedKeywords() },
                            modifier = Modifier.testTag("search_blacklist_clear_all"),
                        ) { Text(t("Tout effacer")) }
                    }
                },
                title = { Text(t("Mots-clés bloqués")) },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp))
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            t("Les titres contenant un mot bloqué sont masqués des résultats. Liste locale, rien n'est envoyé."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = newKeyword,
                                onValueChange = { newKeyword = it.take(40) },
                                label = { Text(t("Mot à bloquer")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("search_blacklist_input"),
                            )
                            TextButton(
                                enabled = newKeyword.trim().length >= 2,
                                onClick = {
                                    if (viewModel.addBlockedKeyword(newKeyword)) newKeyword = ""
                                },
                                modifier = Modifier.testTag("search_blacklist_add"),
                            ) { Text(t("Bloquer")) }
                        }
                        blockedKeywords.take(visibleBlockedCount).forEach { keyword ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(keyword, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { viewModel.removeBlockedKeyword(keyword) }) {
                                    Icon(Icons.Filled.Close, contentDescription = t("Retirer"))
                                }
                            }
                        }
                        if (visibleBlockedCount < blockedKeywords.size) {
                            TextButton(
                                onClick = {
                                    visibleBlockedCount =
                                        (visibleBlockedCount + 8).coerceAtMost(blockedKeywords.size)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_blacklist_show_more"),
                            ) {
                                Text(
                                    t("Afficher la suite") +
                                        " (${blockedKeywords.size - visibleBlockedCount})",
                                )
                            }
                        }
                    }
                },
            )
        }

        // §es-133 : même titre sur d'autres sources existantes (appui long).
        state.alternativesFor?.let { targetTitle ->
            var visibleAlternatives by androidx.compose.runtime.remember(
                targetTitle,
                state.alternatives.size,
            ) {
                androidx.compose.runtime.mutableStateOf(minOf(8, state.alternatives.size))
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = viewModel::dismissAlternatives,
                confirmButton = {
                    TextButton(onClick = viewModel::dismissAlternatives) { Text(t("Fermer")) }
                },
                title = { Text(t("Autres sources")) },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp))
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            targetTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        when {
                            state.alternativesLoading ->
                                dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.padding(8.dp))
                            state.alternatives.isEmpty() -> Text(
                                t("Aucune autre source ne propose ce titre."),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            else -> {
                                state.alternatives.take(visibleAlternatives).forEach { alt ->
                                    Row(
                                    modifier = Modifier.fillMaxWidth()
                                        .clickable {
                                            viewModel.dismissAlternatives()
                                            onMediaClick(alt.item.id)
                                        }
                                        .padding(vertical = 6.dp)
                                        .testTag("search_alternative_${alt.item.sourcePkg}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            alt.item.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            listOfNotNull(
                                                alt.item.sourceName,
                                                alt.item.year?.toString(),
                                                if (alt.confident) t("même titre")
                                                else t("à vérifier"),
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    Text(
                                        "${(alt.score * 100).toInt()} %",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            if (visibleAlternatives < state.alternatives.size) {
                                TextButton(
                                    onClick = {
                                        visibleAlternatives =
                                            (visibleAlternatives + 8)
                                                .coerceAtMost(state.alternatives.size)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("search_alternatives_show_more"),
                                ) {
                                    Text(
                                        t("Afficher la suite") +
                                            " (${state.alternatives.size - visibleAlternatives})",
                                    )
                                }
                            }
                            }
                        }
                    }
                },
            )
        }

        if (showSourcePicker) {
            val sources by viewModel.availableSources.collectAsStateWithLifecycle()
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showSourcePicker = false },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showSourcePicker = false }) {
                        Text(t("Fermer"))
                    }
                },
                title = { Text(t("Sources interrogées")) },
                text = {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(380.dp)),
                    ) {
                        if (sources.isEmpty()) {
                            item { Text(t("Aucune extension activée.")) }
                        }
                        itemsIndexed(sources, key = { _, source -> source.first }) { _, source ->
                            val (id, name) = source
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

        // §es-071/076 : échec ou pause visibles par source, reprise manuelle.
        val pausedSources = state.perSource.values.filter { it.paused }
        val sourceIssueCount = state.perExtensionErrors.size + pausedSources.size
        var visibleSourceIssues by androidx.compose.runtime.remember(
            sourceIssueCount,
            state.perExtensionErrors.keys.firstOrNull(),
            pausedSources.firstOrNull()?.sourcePkg,
        ) {
            androidx.compose.runtime.mutableStateOf(minOf(3, sourceIssueCount))
        }
        val visibleErrors = state.perExtensionErrors.entries.take(visibleSourceIssues)
        val visiblePaused = pausedSources.take(
            (visibleSourceIssues - visibleErrors.size).coerceAtLeast(0),
        )
        if (sourceIssueCount > 0) {
            // §14-I : bandeaux fins réessayables, état par source (pas de
            // carte verre empilée). L'en-tête de groupe porte aussi l'état.
            Column(
                Modifier.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
            ) {
                visibleErrors.forEach { (pkg, msg) ->
                    val name = state.perSource[pkg]?.sourceName
                        ?: sourceItems.firstOrNull { it.id == pkg }?.name ?: pkg
                    EsErrorBanner(
                        message = "$name : ${t(msg)}",
                        actionLabel = "Réessayer",
                        onAction = { viewModel.retrySource(pkg) },
                        actionTestTag = "search_retry_$pkg",
                    )
                }
                visiblePaused.forEach { paused ->
                    EsErrorBanner(
                        message = "${paused.sourceName} : " +
                            t("en pause après des échecs répétés"),
                        isError = false,
                        actionLabel = "Essayer quand même",
                        onAction = { viewModel.retrySource(paused.sourcePkg) },
                        actionTestTag = "search_retry_${paused.sourcePkg}",
                    )
                }
                if (visibleSourceIssues < sourceIssueCount) {
                    TextButton(
                        onClick = {
                            visibleSourceIssues =
                                (visibleSourceIssues + 3).coerceAtMost(sourceIssueCount)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_source_issues_show_more"),
                    ) {
                        Text(
                            t("Afficher la suite") +
                                " (${sourceIssueCount - visibleSourceIssues})",
                        )
                    }
                }
            }
        }

        // §es-230 : masquage compté, jamais silencieux.
        if (state.hiddenByBlacklist > 0) {
            Text(
                "${state.hiddenByBlacklist} ${t("résultat(s) masqué(s) par vos mots bloqués")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp).testTag("search_blacklist_hidden"),
            )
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
            message = state.discoveryMessage,
            onSelectTitle = { title ->
                viewModel.onQueryChange(title)
                viewModel.submitQuery(title)
                keyboard?.hide()
            },
            onClear = viewModel::clearDiscoveryResults,
        )

        if (state.loading) {
            if (state.results.isEmpty() && state.localHits.isEmpty()) {
                EsSkeletonGrid()
            } else {
                dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.padding(8.dp))
            }
        }

        // §tranche14-O : recherche globale instantanée multi-type.
        // Titres locaux, épisodes connus, réglages, extensions et
        // actions locales — tout est déjà sur l'appareil, aucun appel.
        if (state.query.trim().length >= 2) {
            val globalHits = androidx.compose.runtime.remember(
                state.query, state.localHits, state.results, sourceItems,
            ) {
                val hits = mutableListOf<dev.endlesssea.app.ui.plus.GlobalHit>()
                state.localHits.forEach { hit ->
                    hits += dev.endlesssea.app.ui.plus.GlobalHit(
                        kind = dev.endlesssea.app.ui.plus.GlobalHitKind.TITLE,
                        title = hit.candidate.title,
                        subtitle = hit.candidate.kind.labelFr +
                            (hit.candidate.subtitle?.takeIf { it.isNotBlank() }
                                ?.let { " · $it" } ?: ""),
                        actionId = "media:" + hit.candidate.mediaId,
                        score = hit.score,
                    )
                }
                state.results.take(30).forEach { item ->
                    hits += dev.endlesssea.app.ui.plus.GlobalHit(
                        kind = dev.endlesssea.app.ui.plus.GlobalHitKind.TITLE,
                        title = item.title,
                        subtitle = listOfNotNull(
                            item.year?.toString(),
                            item.sourceName.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        actionId = "media:" + item.id,
                    )
                    item.unseenCount?.takeIf { it > 0 }?.let { unseen ->
                        hits += dev.endlesssea.app.ui.plus.GlobalHit(
                            kind = dev.endlesssea.app.ui.plus.GlobalHitKind.EPISODE,
                            title = item.title,
                            subtitle = "$unseen épisode(s) à voir",
                            actionId = "media:" + item.id,
                        )
                    }
                }
                sourceItems.forEach { source ->
                    hits += dev.endlesssea.app.ui.plus.GlobalHit(
                        kind = dev.endlesssea.app.ui.plus.GlobalHitKind.EXTENSION,
                        title = source.name,
                        subtitle = "Chercher dans cette source",
                        actionId = "source:" + source.id,
                    )
                }
                dev.endlesssea.app.ui.settings.SettingsSearchIndex.entries.forEach { entry ->
                    hits += dev.endlesssea.app.ui.plus.GlobalHit(
                        kind = dev.endlesssea.app.ui.plus.GlobalHitKind.SETTING,
                        title = entry.title,
                        subtitle = entry.categoryLabel + " · " + entry.keywords,
                        actionId = "setting:" + entry.id,
                    )
                }
                hits += listOf(
                    dev.endlesssea.app.ui.plus.GlobalHit(
                        dev.endlesssea.app.ui.plus.GlobalHitKind.ACTION,
                        "Découverte avancée", "Filtres genre, année, note",
                        "action:discovery",
                    ),
                    dev.endlesssea.app.ui.plus.GlobalHit(
                        dev.endlesssea.app.ui.plus.GlobalHitKind.ACTION,
                        "Chercher depuis une image", "Reconnaissance locale d'affiche",
                        "action:image",
                    ),
                    dev.endlesssea.app.ui.plus.GlobalHit(
                        dev.endlesssea.app.ui.plus.GlobalHitKind.ACTION,
                        "Enregistrer cette recherche", "La retrouver sur l'accueil",
                        "action:save",
                    ),
                    dev.endlesssea.app.ui.plus.GlobalHit(
                        dev.endlesssea.app.ui.plus.GlobalHitKind.ACTION,
                        "Gérer les extensions", "Sources installées et dépôts",
                        "action:extensions",
                    ),
                )
                dev.endlesssea.app.ui.plus.rankGlobalHits(state.query, hits)
                    .filter { hit ->
                        // Les titres locaux ont déjà leur carte ci-dessous :
                        // ici on garde surtout réglages/extensions/actions
                        // et les titres de sources.
                        hit.kind != dev.endlesssea.app.ui.plus.GlobalHitKind.TITLE ||
                            state.localHits.none {
                                "media:" + it.candidate.mediaId == hit.actionId
                            }
                    }
                    .take(14)
            }
            if (globalHits.isNotEmpty()) {
                dev.endlesssea.app.ui.plus.GlobalSearchHits(
                    hits = globalHits,
                    onHit = { hit ->
                        when {
                            hit.actionId.startsWith("media:") -> {
                                keyboard?.hide()
                                onMediaClick(hit.actionId.removePrefix("media:"))
                            }
                            hit.actionId.startsWith("source:") ->
                                viewModel.setSourceFilter(
                                    hit.actionId.removePrefix("source:"),
                                )
                            hit.actionId.startsWith("setting:") -> onOpenSettings()
                            hit.actionId == "action:discovery" ->
                                showDiscoveryDialog = true
                            hit.actionId == "action:image" -> imageSearch = true
                            hit.actionId == "action:save" ->
                                viewModel.saveCurrentSearch()
                            hit.actionId == "action:extensions" ->
                                onOpenExtensions()
                        }
                    },
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }

        // §chantier-M : résultats déjà sur l'appareil, avant les sources —
        // seuls résultats possibles sans source ni réseau.
        if (state.query.isNotBlank() && state.localHits.isNotEmpty()) {
            EsTonalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("search_local_card"),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        t("Sur cet appareil"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    state.localHits.forEachIndexed { index, hit ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant
                                    .copy(alpha = 0.45f),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    keyboard?.hide()
                                    onMediaClick(hit.candidate.mediaId)
                                }
                                .padding(vertical = 8.dp)
                                .testTag("search_local_item_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    hit.candidate.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    t(hit.candidate.kind.labelFr) +
                                        (hit.candidate.subtitle
                                            ?.takeIf { it.isNotBlank() }
                                            ?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // §14-I : page vide éditoriale — tendances en affiches
        // typographiques (la source ne fournit que des titres, aucune
        // URL d'affiche : pas de fausse affiche), pas en chips texte.
        // Param `empty_page`: affiches (défaut) | chips | rien.
        val needsTrending = state.query.isBlank() ||
            (state.results.isEmpty() && state.localHits.isEmpty() && !state.loading)
        val trending = if (needsTrending) {
            viewModel.trending.collectAsStateWithLifecycle().value
        } else {
            emptyList()
        }
        if (state.query.isBlank()) {
        val emptyPage = searchParams["empty_page"]?.trim()?.lowercase()
        if (trending.isNotEmpty() && emptyPage != "rien" &&
            emptyPage != "none" && beautyVariant != "dense"
        ) {
            Column(Modifier.padding(vertical = EsSpace.SM.dp)) {
                EsSectionHeader(
                    title = t("Tendances"),
                    subtitle = t("Titres les plus cherchés en ce moment"),
                )
                if (emptyPage == "chips") {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                        verticalArrangement = Arrangement.spacedBy(EsSpace.XS.dp),
                        modifier = Modifier.testTag("search_trending_card"),
                    ) {
                        trending.forEach { title ->
                            androidx.compose.material3.SuggestionChip(
                                onClick = {
                                    viewModel.onQueryChange(title)
                                    keyboard?.hide()
                                },
                                label = { Text(title, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("search_trending_chip"),
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(EsSpace.MD.dp),
                        modifier = Modifier.esFocusRestorer()
                            .testTag("search_trending_card"),
                    ) {
                        itemsIndexed(trending, key = { index, title -> "trend:$index:$title" }) { index, title ->
                            EsTrendPosterTile(
                                title = title,
                                rank = index + 1,
                                onClick = {
                                    viewModel.onQueryChange(title)
                                    viewModel.submitQuery(title)
                                    keyboard?.hide()
                                },
                                testTag = "search_trending_chip",
                            )
                        }
                    }
                }
            }
        }
        }

        // §14-I : récents au focus du champ (param `recents`), page vide
        // éditoriale sinon ; sur TV le clavier à l'écran vaut focus.
        if (EsBeautyLogic.showRecents(
                searchParams,
                fieldFocused = fieldFocused ||
                    (formFactor.isTelevision && showTvKeyboard),
                queryBlank = state.query.isBlank(),
                hasRecents = history.isNotEmpty(),
            )
        ) {
            var showAllHistory by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            val visibleHistory = if (showAllHistory) history else history.take(6)
            EsTonalCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .testTag("search_history_card"),
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Column(
                    Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                            Column(Modifier.weight(1f)) {
                                Text(
                                    pastQuery,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val memory = searchMemory[pastQuery.lowercase()]
                                val memoryLabel = dev.endlesssea.app.ui.surfaces
                                    .SurfacesLogic.searchMemoryLabel(
                                        memory?.count ?: 1, memory?.pinned ?: false,
                                    )
                                if (memoryLabel.isNotBlank()) {
                                    Text(
                                        t(memoryLabel),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.toggleSearchPin(pastQuery) },
                                modifier = Modifier.size(48.dp)
                                    .testTag("search_history_pin_$index"),
                            ) {
                                Icon(
                                    Icons.Filled.PushPin,
                                    contentDescription = t(
                                        if (searchMemory[pastQuery.lowercase()]?.pinned == true) {
                                            "Désépingler cette recherche"
                                        } else {
                                            "Épingler cette recherche"
                                        },
                                    ),
                                    tint = if (searchMemory[pastQuery.lowercase()]?.pinned == true) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(16.dp),
                                )
                            }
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

        if (state.results.isEmpty() && state.localHits.isEmpty() &&
            state.query.isNotBlank() && !state.loading
        ) {
            EsEmptyBlock(
                title = "Aucun résultat",
                // §chantier-M : cause dite (aucune source / hors ligne)
                // au lieu d'un vague « essayez un autre titre ».
                message = t(
                    when {
                        state.networkAvailability !=
                            dev.endlesssea.core.net.NetworkAvailability.ONLINE ->
                            state.networkAvailability.emptyStateMessage() +
                                " Rien ne correspond non plus sur cet appareil."
                        state.searchedSourceCount == 0 ->
                            "Aucune source activée à interroger, et rien ne " +
                                "correspond sur cet appareil. Activez une " +
                                "extension dans Extensions, ou cherchez un " +
                                "titre de votre bibliothèque."
                        else -> "Essayez un autre titre ou vérifiez vos filtres."
                    },
                ),
                icon = Icons.Filled.Search,
                modifier = Modifier.fillMaxWidth(),
                actionLabel = t("Effacer la recherche"),
                onAction = { viewModel.onQueryChange("") },
                secondaryActionLabel = if (state.sourceFilter != "ALL" ||
                    state.selTypes.isNotEmpty() || state.selLangs.isNotEmpty()
                ) {
                    t("Réinitialiser les filtres")
                } else {
                    null
                },
                onSecondaryAction = {
                    viewModel.setSourceFilter("ALL")
                    viewModel.clearLangs()
                    state.selTypes.forEach { viewModel.toggleType(it) }
                },
            )
        }

        // §max13b : secours zéro-résultat (candidats 100 % locaux).
        if (state.results.isEmpty() && state.localHits.isEmpty() &&
            state.query.isNotBlank() && !state.loading
        ) {
            dev.endlesssea.app.max13b.ZeroResultRescue(
                rescues = dev.endlesssea.app.max13b.SearchBrain.rescue(
                    state.query,
                    history + trending,
                ),
                onPick = { picked ->
                    viewModel.onQueryChange(picked)
                    viewModel.submitQuery(picked)
                },
            )
        }

        // §max13b : facettes + regroupement, appliqués à la grille ci-dessous.
        if (state.results.isNotEmpty()) {
            dev.endlesssea.app.max13b.ResultRefineBar(
                items = state.results,
                selection = max13bSelection,
                onSelectionChange = { max13bSelection = it },
                clusterOn = max13bCluster,
                onClusterChange = { value ->
                    max13bCluster = value
                    dev.endlesssea.app.max13b.Max13bPrefs
                        .setClusterEnabled(max13bContext, value)
                },
            )
            if (max13bDisplay.isEmpty()) {
                Text(
                    t("Aucun résultat avec ces filtres locaux."),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 6.dp)
                        .testTag("max13b_facet_empty"),
                )
            }
        }

        // §defilement-recherche : la grille demandait `fillMaxSize` alors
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
        val cardGapNow by dev.endlesssea.app.ui.components.UiTuning.cardGap.collectAsStateWithLifecycle()
        // §es-062 : disposition recherche du document UI (défaut grouped
        // = en-têtes par source actuels) + résolution carte unique.
        val searchVariant = SearchLayout.resolve(uiConfigTop.choices["search"])
        val searchDensity = searchParams["density"]
        // §14-I : variante beauté effective sur la disposition.
        // calme/dense/vitrine = groupé (densité différente), grille =
        // plate, liste = rangées, source = rangées par source.
        val effectiveVariant = when (beautyVariant) {
            "liste" -> "list"
            "source" -> "rows_by_source"
            "grille" -> "grid"
            "calme", "dense", "vitrine" -> "grouped"
            else -> searchVariant
        }
        val groupHeaderStyle = searchParams["group_header"]?.trim()?.lowercase()
        val gridGap = minOf(
            cardGapNow,
            EsBeautyLogic.gridGapDp(beautyVariant, searchDensity),
        ).coerceAtLeast(4)
        val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
        // Clés uniques même si une source renvoie deux fois le même id,
        // et regroupement calculé une fois (avant : dans chaque branche).
        val resultKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
            max13bDisplay.map { it.id }, prefix = "search",
        )
        val searchGroups = androidx.compose.runtime.remember(max13bDisplay, resultsOnly) {
            SearchLayout.groupBySourcePkg(max13bDisplay, resultsOnly)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(
                dev.endlesssea.app.ui.components.CardMetrics.columnWidth() *
                    EsBeautyLogic.densityFactor(beautyVariant, searchDensity),
            ),
            state = searchGridState,
            contentPadding = PaddingValues(
                top = EsSpace.SM.dp,
                bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(gridGap.dp),
            verticalArrangement = Arrangement.spacedBy(gridGap.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().esFocusRestorer(),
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
                    EsTonalCard(
                        selected = selected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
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
                                    targetWidthDp = 34f, targetHeightDp = 34f,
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
            // quelle source a renvoyé quelle vignette. Les autres
            // dispositions (grid/list/rows_by_source) partagent les mêmes
            // résultats, clés stables et ordre de tri existant.
            // §es-070/071 : en-têtes par source (nom + compteur + état),
            // « Plus de résultats » par source quand elle annonce une suite.
            // Appui long sur une fiche : même titre sur d'autres sources.
            val loadMoreSources = state.perSource.values
                .filter { it.hasNext || it.loadingMore || it.error != null }
                .sortedBy { it.sourceName.lowercase() }
            when (effectiveVariant) {
                "grid" -> {
                    itemsIndexed(
                        max13bDisplay,
                        key = { index, _ -> resultKeys[index] },
                    ) { _, item ->
                        // Appui long porté par la carte elle-même : avant, un
                        // Box cliquable sans libellé doublait chaque arrêt
                        // de focus D-pad/TalkBack autour de la carte.
                        SearchResultTile(
                            item = item, onClick = { openResult(item) },
                            onLongClick = { if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) viewModel.findAlternatives(item) },
                            resolution = cardResolution,
                        )
                    }
                    loadMoreSources.forEach { source ->
                        item(key = "more:${source.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                            SearchLoadMoreRow(source) { if (source.page == 0) viewModel.retrySource(source.sourcePkg) else viewModel.loadMore(source.sourcePkg) }
                        }
                    }
                }
                "list" -> {
                    itemsIndexed(
                        max13bDisplay,
                        key = { index, _ -> resultKeys[index] },
                        span = { _, _ -> GridItemSpan(maxLineSpan) },
                    ) { _, item ->
                        SearchResultTile(
                            item = item, onClick = { openResult(item) },
                            onLongClick = { if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) viewModel.findAlternatives(item) },
                            resolution = cardResolution.withStyle("list"),
                        )
                    }
                    loadMoreSources.forEach { source ->
                        item(key = "more:${source.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                            SearchLoadMoreRow(source) { if (source.page == 0) viewModel.retrySource(source.sourcePkg) else viewModel.loadMore(source.sourcePkg) }
                        }
                    }
                }
                "rows_by_source" -> {
                    searchGroups.forEach { group ->
                            if (group.sourceName.isNotBlank()) {
                                item(key = "hdr:${group.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                                    SearchGroupHeader(
                                        name = group.sourceName,
                                        count = group.items.size,
                                        pageState = state.perSource[group.sourcePkg],
                                    )
                                }
                            }
                            item(key = "row:${group.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                                LazyRow(
                                    modifier = Modifier.esFocusRestorer(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val rowKeys = dev.endlesssea.app.ui.components
                                        .EsSurfaceLogic.stableLazyKeys(
                                            group.items.map { it.id },
                                            prefix = group.sourcePkg,
                                        )
                                    itemsIndexed(
                                        group.items,
                                        key = { index, _ -> rowKeys[index] },
                                    ) { _, item ->
                                        Box(
                                            Modifier.width(
                                                cardResolution.columnWidthDp().dp,
                                            ),
                                        ) {
                                            SearchResultTile(
                                                item = item,
                                                onClick = { openResult(item) },
                                                onLongClick = {
                                                    if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) {
                                                        viewModel.findAlternatives(item)
                                                    }
                                                },
                                                resolution = cardResolution,
                                            )
                                        }
                                    }
                                }
                            }
                            state.perSource[group.sourcePkg]
                                ?.takeIf { it.hasNext || it.loadingMore || it.error != null }
                                ?.let { source ->
                                    item(key = "more:${source.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                                        SearchLoadMoreRow(source) { if (source.page == 0) viewModel.retrySource(source.sourcePkg) else viewModel.loadMore(source.sourcePkg) }
                                    }
                                }
                        }
                }
                else -> {
                    // grouped : en-têtes par source, saines d'abord (ordre VM).
                    searchGroups.forEach { group ->
                            // §14-I : en-tête de groupe en texte (défaut),
                            // carte tonale ou aucun via param group_header.
                            // Jamais verre sur verre.
                            if (group.sourceName.isNotBlank() &&
                                groupHeaderStyle != "none" && groupHeaderStyle != "aucun"
                            ) {
                                item(key = "hdr:${group.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                                    if (groupHeaderStyle == "card" ||
                                        groupHeaderStyle == "carte"
                                    ) {
                                        EsTonalCard(
                                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                            cornerRadius = 14.dp,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            SearchGroupHeader(
                                                name = group.sourceName,
                                                count = group.items.size,
                                                pageState = state.perSource[group.sourcePkg],
                                            )
                                        }
                                    } else {
                                        Box(Modifier.padding(top = 12.dp, bottom = 2.dp)) {
                                            SearchGroupHeader(
                                                name = group.sourceName,
                                                count = group.items.size,
                                                pageState = state.perSource[group.sourcePkg],
                                            )
                                        }
                                    }
                                }
                            }
                            // Clés préfixées par source : le même id venu de
                            // deux extensions ne fait plus tomber la grille.
                            val groupKeys = dev.endlesssea.app.ui.components
                                .EsSurfaceLogic.stableLazyKeys(
                                    group.items.map { it.id },
                                    prefix = group.sourcePkg,
                                )
                            itemsIndexed(
                                group.items,
                                key = { index, _ -> groupKeys[index] },
                            ) { _, item ->
                                SearchResultTile(
                                    item = item, onClick = { openResult(item) },
                                    onLongClick = { if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) viewModel.findAlternatives(item) },
                                    resolution = cardResolution,
                                )
                            }
                            state.perSource[group.sourcePkg]
                                ?.takeIf { it.hasNext || it.loadingMore || it.error != null }
                                ?.let { source ->
                                    item(key = "more:${source.sourcePkg}", span = { GridItemSpan(maxLineSpan) }) {
                                        SearchLoadMoreRow(source) { if (source.page == 0) viewModel.retrySource(source.sourcePkg) else viewModel.loadMore(source.sourcePkg) }
                                    }
                                }
                        }
                }
            }
        }
    }
}

/**
 * Une facette de site n'est pas une affiche vide : elle reçoit une carte
 * compacte et typée, tandis qu'un média conserve le rendu de catalogue.
 */
@Composable
private fun SearchResultTile(
    item: SearchItemUi,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    resolution: dev.endlesssea.app.ui.components.EsCardResolution,
) {
    if (item.resultKind == dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA) {
        dev.endlesssea.app.ui.components.CatalogPoster(
            item = item,
            onClick = onClick,
            onLongClick = onLongClick,
            resolution = resolution,
        )
        return
    }
    val icon = when (item.resultKind) {
        dev.endlesssea.extensions.api.model.SearchResultKind.CHANNEL -> Icons.Filled.LiveTv
        dev.endlesssea.extensions.api.model.SearchResultKind.PERFORMER -> Icons.Filled.Person
        dev.endlesssea.extensions.api.model.SearchResultKind.STUDIO -> Icons.Filled.Extension
        else -> Icons.Filled.Tune
    }
    EsTonalCard(
        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).clickable(onClick = onClick),
        cornerRadius = 12.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Icons.Filled.ArrowForward,
                contentDescription = t("Ouvrir le catalogue"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** §es-071 : en-tête de groupe — source, compteur, page/état si pertinent. */
@Composable
private fun SearchGroupHeader(
    name: String,
    count: Int,
    pageState: SearchPagination.SourcePageState?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            buildString {
                append(count)
                if (pageState != null && pageState.page > 1) {
                    append(" · ${t("page")} ${pageState.page}")
                }
                if (pageState?.hasNext == true) append(" · ${t("suite disponible")}")
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** §es-070 : « Plus de résultats » d'une source, ou son erreur réessayable. */
@Composable
private fun SearchLoadMoreRow(
    source: SearchPagination.SourcePageState,
    onLoadMore: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        when {
            source.loadingMore -> {
                dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "${t("Chargement")} — ${source.sourceName}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            source.error != null -> {
                Text(
                    "${source.sourceName} : ${t(source.error)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = onLoadMore,
                    modifier = Modifier.testTag("search_more_retry_${source.sourcePkg}"),
                ) { Text(t("Réessayer")) }
            }
            source.canLoadMore -> {
                androidx.compose.material3.OutlinedButton(
                    onClick = onLoadMore,
                    modifier = Modifier.testTag("search_more_${source.sourcePkg}"),
                ) {
                    Text("${t("Plus de résultats")} — ${source.sourceName}", maxLines = 1)
                }
            }
        }
    }
}
