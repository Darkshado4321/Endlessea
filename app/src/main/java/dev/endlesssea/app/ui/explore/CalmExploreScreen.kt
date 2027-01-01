package dev.endlesssea.app.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    initialSource: String = "ALL",
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenExtensions: (() -> Unit)? = null,
    onOpenTrackers: (() -> Unit)? = null,
    onOpenForYou: (() -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    onOpenExtension: ((String) -> Unit)? = null,
    viewModel: ExploreViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val healthReports by viewModel.healthReports.collectAsState()
    val healthChecking by viewModel.healthChecking.collectAsState()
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
    val visible = state.rows.filter { source == "ALL" || it.pkg == source }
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
    val cards = filterExploreRows(rows, genre, year, type).flatMap { it.items }.distinctBy { it.id }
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
                EndlessSeaTopBar(
                    extensionLabel ?: t("Explorer"),
                    icon = Icons.Default.Explore,
                    onBack = leaveCatalog,
                    onSettings = onOpenSettings,
                    backDescription = t("Retour"),
                    settingsDescription = t("Parametres de l'extension"),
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
                    onOpenDownloads = onOpenDownloads ?: {},
                    onOpenExtension = { pkg ->
                        if (onOpenExtension != null) onOpenExtension(pkg)
                        else {
                            source = pkg
                            discoveryCatalogMode = true
                        }
                    },
                    onOpenDiscoveryCatalogs = { discoveryCatalogMode = true },
                )
            } else {
        LazyVerticalGrid(
            // §personnalisation : la largeur etait figee a 140.dp, donc cet
            // ecran ignorait le style de carte ET le reglage de taille.
            // L'utilisateur elargissait ses cartes et ne voyait rien changer
            // ici, sans savoir pourquoi.
            GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth(compact = true)),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 0.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val activeHealth = if (source != "ALL") healthReports[source] else null
                    if (dev.endlesssea.app.extensions.effectiveSourceHealthStatus(activeHealth) == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("explore_source_down_banner"),
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text(
                                    t("Cette source est en panne (${activeHealth?.detail.orEmpty()}). Inutile d'insister pour le moment."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    // En mode extension unique, l'en-tete porte deja la
                    // recherche : cette carte ferait doublon.
                    if (!singleExtensionMode) GlassCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth().testTag("explore_search_input"),
                                singleLine = true,
                                placeholder = { Text(t("Chercher un film, une série…")) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { onSearch(query, source) },
                                        modifier = Modifier.testTag("explore_search_go"),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = t("Lancer la recherche"))
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearch(query, source) }),
                            )
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (!singleExtensionMode) {
                                    FilledTonalButton(
                                        onClick = { sources = true },
                                        modifier = Modifier.weight(1f).testTag("explore_sources_button"),
                                    ) {
                                        Text(
                                            state.extensions.firstOrNull { it.first == source }?.second ?: t("Toutes les extensions"),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Default.ExpandMore, contentDescription = null)
                                    }
                                } else {
                                    Text(
                                        state.extensions.firstOrNull { it.first == source }?.second ?: source,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { filters = true },
                                    modifier = Modifier.testTag("explore_filters_button"),
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = t("Filtres de découverte"))
                                }
                                IconButton(
                                    onClick = { viewModel.refresh(force = true) },
                                    enabled = !state.loading,
                                    modifier = Modifier.testTag("explore_refresh_button"),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = t("Actualiser les catalogues"))
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            !suggested && category == null,
                            { suggested = false; category = null },
                            label = { Text(t(if (singleExtensionMode) "Tout" else "À découvrir"), maxLines = 1, softWrap = false) },
                        )
                        if (!singleExtensionMode) {
                            FilterChip(suggested, { suggested = true; category = null }, label = { Text(t("Pour vous"), maxLines = 1, softWrap = false) })
                            FilterChip(false, { onOpenAgenda("programme") }, label = { Text(t("Programme"), maxLines = 1, softWrap = false) })
                            FilterChip(false, { onOpenAgenda("news") }, label = { Text(t("Actualités"), maxLines = 1, softWrap = false) })
                        }
                        visible.forEach { row ->
                            FilterChip(
                                !suggested && category == "${row.pkg}:${row.category}",
                                { suggested = false; category = "${row.pkg}:${row.category}" },
                                label = { Text(row.title.substringAfter(" — "), maxLines = 1, softWrap = false) },
                            )
                        }
                        if (singleExtensionMode) {
                            // Les icones filtres/actualiser vivaient dans la
                            // carte retiree ci-dessus : elles reviennent ici.
                            IconButton(
                                onClick = { filters = true },
                                modifier = Modifier.testTag("explore_filters_button"),
                            ) { Icon(Icons.Default.Tune, contentDescription = t("Filtres de découverte")) }
                            IconButton(
                                onClick = { viewModel.refresh(force = true) },
                                enabled = !state.loading,
                                modifier = Modifier.testTag("explore_refresh_button"),
                            ) { Icon(Icons.Default.Refresh, contentDescription = t("Actualiser les catalogues")) }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("explore_settings_button"),
                            ) { Icon(Icons.Default.Settings, contentDescription = t("Paramètres de l'extension")) }
                        }
                    }
                    if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    val relevantErrors = if (singleExtensionMode) state.errors.filterKeys { it == source } else state.errors
                    if (relevantErrors.isNotEmpty()) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${relevantErrors.size} source(s) indisponible(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { errors = true }) { Text(t("Détails")) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                suggested -> t("Selon votre activité")
                                isPrograms -> t("Programmes & plannings")
                                isNews -> t("Actualités")
                                else -> selected?.title?.substringAfter(" — ") ?: t("À découvrir")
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
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(24.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Default.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    if (state.extensionCount == 0) t("Ajoutez votre première extension")
                                    else if (isPrograms) t("Aucun programme ou planning fourni")
                                    else if (isNews) t("Aucune actualité fournie")
                                    else t("Aucun titre pour cette sélection"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    when {
                                        state.extensionCount == 0 -> t("Les rubriques disponibles dépendent des extensions activées.")
                                        isPrograms || isNews -> t("Le calendrier public est dans Programme. Une extension peut aussi proposer sa propre rubrique.")
                                        suggested -> t("Les suggestions dépendent des catalogues et de votre historique.")
                                        else -> t("Essayez une autre source ou ajustez les filtres.")
                                    },
                                    Modifier.padding(top = 6.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                val menu = LocalSectionMenu.current
                                if (state.extensionCount == 0) {
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = menu.extensions,
                                        modifier = Modifier.testTag("explore_empty_extensions_button"),
                                    ) {
                                        Text(t("Ouvrir les extensions"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            items(cards, key = { it.id }) { item ->
                Box(Modifier.padding(horizontal = 8.dp)) {
                    CatalogPoster(item, { onMediaClick(item.id) }, caption = item.year?.toString())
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
        items(state.errors.toList()) {(name,error)->
            Column(Modifier.padding(vertical=4.dp)) {
                Text(name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(error, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
    }},confirmButton={TextButton(onClick={errors=false}) {Text(dev.endlesssea.app.i18n.t("Fermer"))}})
}
