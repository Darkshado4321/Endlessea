package dev.endlesssea.app.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.*

private const val EXPLORE_PROGRAMS_KEY = "__endlesssea_programs__"
private const val EXPLORE_NEWS_KEY = "__endlesssea_news__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    onMediaClick: (String) -> Unit,
    onSearch: (String, String) -> Unit = { _, _ -> },
    onSeeAll: (String, String) -> Unit,
    onOpenAgenda: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    initialSource: String = "ALL",
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenExtensions: (() -> Unit)? = null,
    onOpenTrackers: (() -> Unit)? = null,
    onOpenForYou: (() -> Unit)? = null,
    onOpenExtension: ((String) -> Unit)? = null,
    viewModel: ExploreViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val healthReports by viewModel.healthReports.collectAsStateWithLifecycle()
    val healthChecking by viewModel.healthChecking.collectAsStateWithLifecycle()
    val singleExtensionMode = initialSource.isNotBlank() && initialSource != "ALL"
    var source by rememberSaveable { mutableStateOf(initialSource.ifBlank { "ALL" }) }
    var discoveryCatalogMode by rememberSaveable { mutableStateOf(singleExtensionMode) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable(source) { mutableStateOf<String?>(null) }
    var suggested by rememberSaveable { mutableStateOf(false) }
    var sources by remember { mutableStateOf(false) }
    var filters by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf(false) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    // §tranche15-C : décennie + masquer ma bibliothèque (persistés).
    val exploreContext = androidx.compose.ui.platform.LocalContext.current
    var decade by rememberSaveable {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .string(exploreContext, "explore_decade").toIntOrNull(),
        )
    }
    var hideInLibrary by rememberSaveable {
        mutableStateOf(
            dev.endlesssea.app.ui.surfaces.SurfacesStore
                .bool(exploreContext, "explore_hide_library"),
        )
    }
    val libraryKeys by viewModel.libraryKeys.collectAsStateWithLifecycle()
    val visible = state.rows.filter { source == "ALL" || it.pkg == source }
    var visibleCategoryCount by rememberSaveable(source) { mutableIntStateOf(6) }
    val selected = visible.firstOrNull { "${it.pkg}:${it.category}" == category }
    val isPrograms = category == EXPLORE_PROGRAMS_KEY
    val isNews = category == EXPLORE_NEWS_KEY
    val rows = when {
        suggested -> listOf(ExploreRowUi("Suggestions", suggestions.filter { source == "ALL" || it.id.startsWith("$source:") }, source))
        isPrograms -> visible.filter { row ->
            exploreSpecialKind(row.category, row.title.substringAfter(" — ", "")) == ExploreSpecialKind.PROGRAMS
        }
        isNews -> visible.filter { row ->
            exploreSpecialKind(row.category, row.title.substringAfter(" — ", "")) == ExploreSpecialKind.NEWS
        }
        selected != null -> listOf(selected)
        else -> visible
    }
    val baseFilteredRows = filterExploreRows(rows, genre, year, type)
    val filteredRows = remember(baseFilteredRows, decade, hideInLibrary, libraryKeys) {
        baseFilteredRows.map { row ->
            var items = row.items.filter {
                dev.endlesssea.app.ui.surfaces.SurfacesLogic.inDecade(it, decade)
            }
            if (hideInLibrary) {
                items = dev.endlesssea.app.ui.surfaces.SurfacesLogic.hideInLibrary(
                    items, libraryKeys.ids, libraryKeys.titleYears,
                ) { dev.endlesssea.core.util.FileNames.normalizedKey(it) }
            }
            row.copy(items = items)
        }.filter { it.items.isNotEmpty() }
    }
    val decadeCounts = remember(baseFilteredRows) {
        dev.endlesssea.app.ui.surfaces.SurfacesLogic
            .decades(baseFilteredRows.flatMap { it.items }.distinctBy { it.id })
    }
    val hiddenByLibraryCount = remember(baseFilteredRows, libraryKeys) {
        val all = baseFilteredRows.flatMap { it.items }.distinctBy { it.id }
        all.size - dev.endlesssea.app.ui.surfaces.SurfacesLogic.hideInLibrary(
            all, libraryKeys.ids, libraryKeys.titleYears,
        ) { dev.endlesssea.core.util.FileNames.normalizedKey(it) }.size
    }
    val cards = filteredRows.flatMap { it.items }.distinctBy { it.id }
    val cardKeys = dev.endlesssea.app.ui.components.rememberStableLazyKeys(
        cards.map { it.id }, prefix = "explore",
    )
    // §es-062 : disposition explore du document UI (défaut grid = actuel)
    // et résolution carte unique pour toute la grille.
    val uiConfig = dev.endlesssea.app.ui.config.LocalUiConfig.current
    val exploreVariant = ExploreLayout.resolve(uiConfig.choices["explore"])
    val exploreParams = uiConfig.params["explore"].orEmpty()
    val exploreDensity = exploreParams["density"]
    // §14-I : beauté explore — défaut contenu (découverte d'abord),
    // en-tête rétractable ; params document famille explore.
    val beautyVariant = EsBeautyLogic.beautyVariant(
        "explore", uiConfig.choices["explore"], exploreParams,
    )
    val headerMode = EsBeautyLogic.headerMode(
        exploreParams,
        if (beautyVariant == "dense") EsHeaderMode.FIXED_COMPACT
        else EsHeaderMode.COLLAPSING,
    )
    val configuredVariant = when (beautyVariant) {
        "liste" -> "list"
        "rangees" -> "rows_by_source"
        "dense" -> "dense_grid"
        "contenu", "sources", "genres", "calme", "vitrine" -> exploreVariant
        else -> exploreVariant
    }
    // Les suggestions suivent toujours la même grille que les catalogues :
    // jamais une rangée spéciale ni une liste qui change de géométrie.
    val effectiveVariant = if (suggested) "grid" else configuredVariant
    val cardResolution = rememberEsCardResolution()
    val seeAllRow = selected ?: rows.singleOrNull()?.takeIf { isPrograms || isNews }
    val menu = LocalSectionMenu.current
    Column(Modifier.fillMaxSize()) {
        if (discoveryCatalogMode) {
            // Avant, le retour n'existait que lorsqu'on etait entre par le hub
            // (initialSource == "ALL") : ouvert directement sur une extension,
            // l'ecran etait sans issue et sans acces aux reglages.
            val leaveCatalog: () -> Unit = {
                if (initialSource == "ALL") {
                    discoveryCatalogMode = false
                    source = "ALL"
                } else {
                    onBack()
                }
            }
            val extensionLabel = state.extensions.firstOrNull { it.first == source }?.second
            if (singleExtensionMode) {
                // Modele demande : pastille de retour + gelule de recherche.
                ExtensionBrowseHeader(
                    extensionName = extensionLabel ?: source,
                    onBack = leaveCatalog,
                    onOpenSearch = { onSearch("", source) },
                )
            } else {
                EsScreenHeader(
                    title = extensionLabel ?: "Explorer",
                    subtitle = if (extensionLabel != null) {
                        t("Catalogue de cette source")
                    } else {
                        t("Catalogues de vos sources")
                    },
                    mode = headerMode,
                    onBack = leaveCatalog,
                    actions = {
                        EsHeaderIconButton(
                            icon = Icons.Default.Settings,
                            description = t("Paramètres"),
                            onClick = onOpenSettings,
                            testTag = "explore_settings_button",
                        )
                    },
                )
            }
            // Le geste retour du systeme doit faire la meme chose.
            androidx.activity.compose.BackHandler(onBack = leaveCatalog)
        }
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { viewModel.refresh(force = true) },
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("explore_pull_refresh"),
        ) {
            if (!discoveryCatalogMode && source == "ALL") {
                ExploreHubContent(
                    state = state,
                    healthReports = healthReports,
                    healthChecking = healthChecking,
                    onCheckHealth = viewModel::refreshSourceHealth,
                    onSearch = { onSearch("", "ALL") },
                    onOpenSettings = onOpenSettings,
                    onOpenExtensions = onOpenExtensions ?: menu.extensions,
                    onOpenTrackers = onOpenTrackers ?: menu.trackers,
                    onOpenAgenda = onOpenAgenda,
                    onOpenForYou = onOpenForYou ?: menu.suggestions,
                    onOpenExtension = { pkg ->
                        if (onOpenExtension != null) onOpenExtension(pkg)
                        else {
                            source = pkg
                            discoveryCatalogMode = true
                        }
                    },
                    onOpenDiscoveryCatalogs = { discoveryCatalogMode = true },
                    onOpenDownloads = onOpenDownloads,
                    beautyVariant = beautyVariant,
                    headerMode = headerMode,
                    showHealth = EsBeautyLogic.boolParam(
                        exploreParams, "show_health", beautyVariant == "sources",
                    ),
                    onMediaClick = onMediaClick,
                    onOpenGenre = { g -> genre = g; discoveryCatalogMode = true },
                )
            } else {
        LazyVerticalGrid(
            // §personnalisation : la largeur etait figee a 140.dp, donc cet
            // ecran ignorait le style de carte ET le reglage de taille.
            // L'utilisateur elargissait ses cartes et ne voyait rien changer
            // ici, sans savoir pourquoi.
            GridCells.Adaptive(
                when (effectiveVariant) {
                    "dense_grid" -> (96f * EsBeautyLogic.densityFactor(beautyVariant, exploreDensity) *
                        cardResolution.cardScale).dp
                    else -> dev.endlesssea.app.ui.components.CardMetrics.columnWidth(compact = true) *
                        EsBeautyLogic.densityFactor(beautyVariant, exploreDensity)
                },
            ),
            modifier = Modifier.fillMaxSize().esFocusRestorer(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp),
            horizontalArrangement = Arrangement.spacedBy(
                EsBeautyLogic.gridGapDp(beautyVariant, exploreDensity).dp,
            ),
            verticalArrangement = Arrangement.spacedBy(
                when (effectiveVariant) {
                    "dense_grid" -> 8.dp
                    "list" -> 4.dp
                    else -> 12.dp
                },
            ),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(EsSpace.SM.dp)) {
                    val activeHealth = if (source != "ALL") healthReports[source] else null
                    if (activeHealth?.status == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN) {
                        EsErrorBanner(
                            message = t("Cette source est en panne (${activeHealth.detail}). Inutile d'insister pour le moment."),
                            modifier = Modifier.testTag("explore_source_down_banner"),
                        )
                    }
                    // §14-I : champ global libellé comme tel (il lance la
                    // recherche globale, il ne filtre pas ce catalogue),
                    // sans carte verre ; source + actualiser à côté.
                    if (!singleExtensionMode) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().testTag("explore_search_input"),
                            singleLine = true,
                            label = { Text(t("Rechercher partout"), maxLines = 1) },
                            placeholder = { Text(t("Chercher un film, une série…")) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { onSearch(query, source) },
                                    modifier = Modifier.size(48.dp).testTag("explore_search_go"),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = t("Lancer la recherche"))
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearch(query, source) }),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { sources = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("explore_sources_button"),
                            ) {
                                Text(
                                    state.extensions.firstOrNull { it.first == source }?.second
                                        ?: t("Toutes les extensions"),
                                    maxLines = 1, softWrap = false,
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.Default.ExpandMore, contentDescription = null)
                            }
                            EsHeaderIconButton(
                                icon = Icons.Default.Refresh,
                                description = t("Actualiser les catalogues"),
                                onClick = { viewModel.refresh(force = true) },
                                loading = state.loading,
                                testTag = "explore_refresh_button",
                            )
                        }
                    }
                    // Une seule rangée de filtres + feuille Filtres.
                    EsFilterBar(
                        activeCount = EsBeautyLogic.activeFilterCount(
                            genre != null, year != null, type != null,
                        ),
                        onOpenFilters = { filters = true },
                        filtersTestTag = "explore_filters_button",
                    ) {
                        EsHeaderIconButton(
                            icon = Icons.Default.Explore,
                            description = t(if (singleExtensionMode) "Tout afficher" else "Tous les catalogues"),
                            onClick = { suggested = false; category = null },
                            testTag = "explore_discover_button",
                        )
                        if (!singleExtensionMode) {
                            EsChoiceChip(
                                label = "Pour vous",
                                selected = suggested,
                                onClick = { suggested = true; category = null },
                            )
                        }
                        visible.take(visibleCategoryCount).forEach { row ->
                            EsChoiceChip(
                                label = row.title.substringAfter(" — "),
                                selected = !suggested &&
                                    category == "${row.pkg}:${row.category}",
                                onClick = {
                                    suggested = false
                                    category = "${row.pkg}:${row.category}"
                                },
                            )
                        }
                        if (visibleCategoryCount < visible.size) {
                            EsChoiceChip(
                                label = t("Plus") + " (${visible.size - visibleCategoryCount})",
                                selected = false,
                                onClick = {
                                    visibleCategoryCount =
                                        (visibleCategoryCount + 6).coerceAtMost(visible.size)
                                },
                            )
                        }
                        if (singleExtensionMode) {
                            EsHeaderIconButton(
                                icon = Icons.Default.Refresh,
                                description = t("Actualiser les catalogues"),
                                onClick = { viewModel.refresh(force = true) },
                                loading = state.loading,
                                testTag = "explore_refresh_button",
                            )
                            EsHeaderIconButton(
                                icon = Icons.Default.Settings,
                                description = t("Paramètres de l'extension"),
                                onClick = onOpenSettings,
                                testTag = "explore_settings_button",
                            )
                        }
                    }
                    // Les catalogues restent dans Explorer, juste sous le
                    // sélecteur de sources. Les raccourcis éditoriaux viennent après.
                    if (!singleExtensionMode) {
                        // Navigation = tuiles, jamais chips de filtre (D-19).
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                        ) {
                            EsNavTile(
                                icon = Icons.Default.CalendarMonth,
                                label = "Programme",
                                subtitle = "Sorties à venir",
                                onClick = { onOpenAgenda("programme") },
                                compact = true,
                                modifier = Modifier.weight(1f),
                                testTag = "explore_tile_programme",
                            )
                            EsNavTile(
                                icon = Icons.Default.Newspaper,
                                label = "Actualités",
                                subtitle = "Nouvelles des sources",
                                onClick = { onOpenAgenda("news") },
                                compact = true,
                                modifier = Modifier.weight(1f),
                                testTag = "explore_tile_news",
                            )
                        }
                    }
                    // §tranche15-C : décennies comptées + masquer ma bibliothèque.
                    if (decadeCounts.isNotEmpty() || hiddenByLibraryCount > 0) {
                        Row(
                            Modifier.fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(EsSpace.SM.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EsChoiceChip(
                                label = t("Toutes décennies"),
                                selected = decade == null,
                                onClick = {
                                    decade = null
                                    dev.endlesssea.app.ui.surfaces.SurfacesStore
                                        .setString(exploreContext, "explore_decade", "")
                                },
                            )
                            decadeCounts.forEach { (dec, count) ->
                                EsChoiceChip(
                                    label = "${dec}s ($count)",
                                    selected = decade == dec,
                                    onClick = {
                                        decade = if (decade == dec) null else dec
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .setString(
                                                exploreContext, "explore_decade",
                                                decade?.toString() ?: "",
                                            )
                                    },
                                )
                            }
                            if (hiddenByLibraryCount > 0) {
                                dev.endlesssea.app.ui.components.EsToggleButton(
                                    label = t("Masquer ma bibliothèque ($hiddenByLibraryCount)"),
                                    selected = hideInLibrary,
                                    selectedLabel = t("Bibliothèque masquée ($hiddenByLibraryCount)"),
                                    onClick = {
                                        hideInLibrary = !hideInLibrary
                                        dev.endlesssea.app.ui.surfaces.SurfacesStore
                                            .setBool(
                                                exploreContext,
                                                "explore_hide_library", hideInLibrary,
                                            )
                                    },
                                    modifier = Modifier.testTag("explore_hide_library"),
                                )
                            }
                        }
                    }
                    if (state.loading && cards.isEmpty()) {
                        EsSkeletonGrid(modifier = Modifier.padding(horizontal = 0.dp))
                    } else if (state.loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    val relevantErrors = if (singleExtensionMode) {
                        val extName = state.extensions.firstOrNull { it.first == source }?.second
                        if (extName == null) emptyMap()
                        else state.errors.filterKeys { it == extName || it.startsWith("$extName · ") }
                    } else {
                        state.errors
                    }
                    if (relevantErrors.isNotEmpty()) {
                        EsErrorBanner(
                            message = "${relevantErrors.size} " + t("source(s) indisponible(s)"),
                            actionLabel = "Détails",
                            onAction = { errors = true },
                        )
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                suggested -> t("Selon votre activité")
                                isPrograms -> t("Programmes & plannings")
                                isNews -> t("Actualités")
                                else -> selected?.title?.substringAfter(" — ") ?: t("Catalogues")
                            },
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (seeAllRow != null && !suggested) {
                            TextButton(onClick = { onSeeAll(seeAllRow.pkg, seeAllRow.category) }) { Text(t("Tout voir")) }
                        }
                    }
                    if (cards.isEmpty() && !state.loading) {
                        val menu = LocalSectionMenu.current
                        val offline = state.networkAvailability !=
                            dev.endlesssea.core.net.NetworkAvailability.ONLINE
                        EsEmptyBlock(
                            title = when {
                                state.extensionCount == 0 -> "Ajoutez votre première extension"
                                offline -> "Vous êtes hors ligne"
                                isPrograms -> "Aucun programme ou planning fourni"
                                isNews -> "Aucune actualité fournie"
                                else -> "Aucun titre pour cette sélection"
                            },
                            message = when {
                                state.extensionCount == 0 ->
                                    "Les rubriques disponibles dépendent des extensions activées."
                                offline -> state.networkAvailability.emptyStateMessage()
                                isPrograms || isNews ->
                                    "Le calendrier public est dans Programme. Une extension peut aussi proposer sa propre rubrique."
                                suggested ->
                                    "Les suggestions dépendent des catalogues et de votre historique."
                                else -> "Essayez une autre source ou ajustez les filtres."
                            },
                            icon = Icons.Default.Explore,
                            actionLabel = when {
                                state.extensionCount == 0 -> "Ouvrir les extensions"
                                offline -> "Mon historique"
                                else -> null
                            },
                            onAction = when {
                                state.extensionCount == 0 -> menu.extensions
                                offline -> menu.history
                                else -> null
                            },
                            secondaryActionLabel = if (offline) "Réessayer" else null,
                            onSecondaryAction = if (offline) {
                                { viewModel.refresh(force = true) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            if (effectiveVariant == "rows_by_source") {
                val sourceRows = ExploreLayout.rowsBySource(
                    filteredRows,
                    state.extensions.toMap(),
                )
                sourceRows.forEach { sourceRow ->
                    item(key = "src:${sourceRow.sourceKey}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            sourceRow.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    item(key = "row:${sourceRow.sourceKey}", span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(
                            modifier = Modifier.esFocusRestorer(),
                            contentPadding = PaddingValues(horizontal = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val rowKeys = dev.endlesssea.app.ui.components.EsSurfaceLogic
                                .stableLazyKeys(
                                    sourceRow.items.map { it.id },
                                    prefix = sourceRow.sourceKey,
                                )
                            itemsIndexed(
                                sourceRow.items,
                                key = { index, _ -> rowKeys[index] },
                            ) { _, item ->
                                Box(
                                    Modifier.width(
                                        cardResolution.columnWidthDp(compact = true).dp,
                                    ),
                                ) {
                                    CatalogPoster(
                                        item, { onMediaClick(item.id) },
                                        caption = item.year?.toString(),
                                        resolution = cardResolution,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    cards,
                    key = { index, _ -> cardKeys[index] },
                    span = { _, _ ->
                        if (effectiveVariant == "list") GridItemSpan(maxLineSpan)
                        else GridItemSpan(1)
                    },
                ) { _, item ->
                    Box {
                        CatalogPoster(
                            item, { onMediaClick(item.id) },
                            caption = item.year?.toString(),
                            resolution = if (effectiveVariant == "list") {
                                cardResolution.withStyle("list")
                            } else {
                                cardResolution
                            },
                        )
                    }
                }
            }
        }
            }
        }
    }
    if(sources) ModalBottomSheet(onDismissRequest={sources=false}) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(dev.endlesssea.app.i18n.t("Choisir une extension"),style=MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.heightIn(max=420.dp)) {
                item {TextButton(onClick={source="ALL";sources=false}) {Text(dev.endlesssea.app.i18n.t("Toutes les extensions"))}}
                items(state.extensions,key={it.first}) {(id,name)->TextButton(onClick={source=id;sources=false}) {Text((if(source==id) "✓ " else "")+name)}}
            }
        }
    }
    if(filters) FilterDialog({filters=false},genre,year,type,{genre=it},{year=it},{type=it},{genre=null;year=null;type=null})
    if(errors) AlertDialog(onDismissRequest={errors=false},title={Text(dev.endlesssea.app.i18n.t("Sources indisponibles"))},text={LazyColumn(Modifier.heightIn(max=280.dp)) {
        items(state.errors.toList(), key = { it.first }) {(name,error)->
            Column(Modifier.padding(vertical=4.dp)) {
                Text(name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(error, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }},confirmButton={TextButton(onClick={errors=false}) {Text(dev.endlesssea.app.i18n.t("Fermer"))}})
}
