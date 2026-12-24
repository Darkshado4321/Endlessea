package dev.endlesssea.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.TabRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.endlesssea.app.ui.focus.esFocusRestorer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.components.MediaCard
import dev.endlesssea.app.ui.components.EsBeautyLogic
import dev.endlesssea.app.ui.components.EsChoiceChip
import dev.endlesssea.app.ui.components.EsFilterBar
import dev.endlesssea.app.ui.components.EsFilterGroup
import dev.endlesssea.app.ui.components.EsFilterSheet
import dev.endlesssea.app.ui.components.EsHeaderIconButton
import dev.endlesssea.app.ui.components.EsHeaderMode
import dev.endlesssea.app.ui.components.EsScreenHeader
import dev.endlesssea.app.ui.components.EsSpace
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import dev.endlesssea.app.ui.search.SearchItemUi

// Onglet → catégorie de stockage (identifiants MediaType de l'API extensions)
val LIBRARY_TABS = listOf(
    "Favoris" to "FAV",
    "Anime" to "ANIME",
    "Films" to "MOVIE",
    "Séries" to "SERIES",
    "OVA" to "OVA",
    "ONA" to "ONA",
    "Fichiers" to "LOCAL",
)

/**
 * Bibliothèque locale (spec §8) : fonctionne hors ligne, catégories, favoris,
 * progression par titre, tailles/qualités/langues affichées sur les fiches.
 */
@Composable
fun LegacyLibraryScreen(
    onMediaClick: (String) -> Unit,
    /** §fiche-locale : ouverture de la fiche d'un dossier de vidéos locales. */
    onLocalFolderClick: (String) -> Unit = {},
    /** §telecharges-bibliotheque : fiche d'une « série » de fichiers téléchargés. */
    onDownloadedFolderClick: (String) -> Unit = {},
    viewModel: LibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Résolution carte unique pour les grilles de cet écran (ES-050).
    val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
    // §catégories-perso : onglets = catégories natives + celles créées par l'utilisateur
    val customCats by viewModel.customCategories.collectAsStateWithLifecycle()
    val catTick by viewModel.categoryItemsTick.collectAsStateWithLifecycle()
    var showNewCategory by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    var showLegacyFilters by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf(false)
    }
    val legacyParams = dev.endlesssea.app.ui.config.LocalUiConfig.current
        .params["library"].orEmpty()
    var newCategoryName by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf("")
    }
    // Les categories creees par l'utilisateur sont des onglets a part entiere,
    // dans les DEUX modes : auparavant elles n'apparaissaient qu'en mode
    // fichiers, si bien qu'une categorie creee depuis la collection restait
    // introuvable.
    val tabs = remember(customCats, state.localMode) {
        val base =
            if (state.localMode) listOf("Tous les dossiers" to "LOCAL")
            else LIBRARY_TABS.filter { it.second != "LOCAL" }
        base + customCats.map { it to "CUSTOM:$it" }
    }
    val currentKey = state.navigation.destination
    val currentLabel = when {
        state.downloadsOnly -> "Téléchargements"
        else -> tabs.firstOrNull { it.second == currentKey }?.first ?: "Bibliothèque"
    }
    androidx.compose.runtime.LaunchedEffect(currentKey, customCats) {
        if (currentKey.startsWith("CUSTOM:") && currentKey.removePrefix("CUSTOM:") !in customCats) {
            viewModel.navigate("LOCAL")
        }
    }
    // §bibliotheque-locale-fusion : les fichiers locaux apparaissent dans la grille
    // normale (même affichage que les titres suivis), activable d'un chip.
    val mergeLocal by viewModel.mergeLocal.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(mergeLocal) { if (mergeLocal) viewModel.scanLocal() }
    val localCards = if (mergeLocal) viewModel.folderCards() else emptyList()
    /** §métadonnées-éditées : fiche en cours d'édition (appui long dans la grille). */
    var editMediaMeta by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<SearchItemUi?>(null)
    }
    /** §suppression-bibliotheque : fiche dont on confirme le retrait. */
    var confirmRemoval by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<SearchItemUi?>(null)
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize()) {
        // §barre-haut (conversation 4) : verre liquide — titre, sous-titre
        // (nombre de titres et de fichiers locaux), menu = nouvelle catégorie.
        // §14-I : même en-tête que la bibliothèque calme (la variante
        // legacy ne change plus d'application).
        EsScreenHeader(
            title = "Bibliothèque",
            subtitle = when (state.navigation.area) {
                LibraryArea.COLLECTION -> "${state.items.size} titre(s) dans la collection"
                LibraryArea.DOWNLOADS -> "${state.downloadedGroups.size} titre(s) · ${state.downloadedEpisodes.size} épisode(s)"
                LibraryArea.FOLDERS -> "${state.localFiles.size} fichier(s) local(aux)"
            },
            mode = EsBeautyLogic.headerMode(legacyParams, EsHeaderMode.COLLAPSING),
            actions = {
                EsHeaderIconButton(
                    icon = Icons.Filled.Add,
                    description = dev.endlesssea.app.i18n.t("Nouvelle catégorie"),
                    onClick = { showNewCategory = true },
                    testTag = "library_legacy_new_category",
                )
            },
        )
        LibraryWorkspaceNavigation(
            navigation = state.navigation,
            destinations = tabs,
            onArea = viewModel::openArea,
            onDestination = viewModel::navigate,
            onAddCategory = { newCategoryName = ""; showNewCategory = true },
        )

        if (showNewCategory) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showNewCategory = false },
                confirmButton = {
                    androidx.compose.material3.Button(onClick = {
                        viewModel.addCategory(newCategoryName)
                        showNewCategory = false
                    }) { Text(dev.endlesssea.app.i18n.t("Créer")) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showNewCategory = false }) {
                        Text(dev.endlesssea.app.i18n.t("Annuler"))
                    }
                },
                title = { Text(dev.endlesssea.app.i18n.t("Nouvelle catégorie")) },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Nom (ex. « À revoir »)")) },
                        singleLine = true,
                    )
                },
            )
        }

        // ---- Onglet « Fichiers » : panneau vidéos locales et on s'arrête là
        if (currentKey == "LOCAL") {
            LocalFilesPanel(viewModel, onLocalFolderClick, state)
            return@Column
        }

        // ---- Onglet catégorie perso : les fichiers locaux rangés dedans
        if (currentKey.startsWith("CUSTOM:")) {
            val catName = currentKey.removePrefix("CUSTOM:")
            val uris = remember(catName, catTick) { viewModel.categoryItems(catName).toSet() }
            val picked = state.localFiles.filter { it.uri in uris || "folder:${it.parentUri}" in uris }
            // Une categorie peut contenir des fichiers locaux ET des titres
            // ranges depuis une fiche (« Ajouter a ma liste »), qui sont
            // enregistres sous leur mediaId.
            val pickedTitles = state.items.filter { it.id in uris }
            CustomCategoryPanel(viewModel, catName, picked, pickedTitles, onLocalFolderClick, onMediaClick)
            return@Column
        }

        // §14-I : une rangée de filtres + feuille (statut, source,
        // visionnage), au lieu d'une rangée sans fin.
        if (!state.downloadsOnly) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = EsSpace.LG.dp, vertical = 4.dp),
            ) {
                EsFilterBar(
                    activeCount = EsBeautyLogic.activeFilterCount(
                        state.filterStatus != "ALL",
                        state.sourceFilter != LibrarySource.ALL,
                        state.watchFilter != "ALL",
                    ),
                    onOpenFilters = { showLegacyFilters = true },
                    filtersTestTag = "library_legacy_filters_button",
                ) {
                    SymbolFilter(
                        selected = !state.onDeviceOnly,
                        icon = Icons.Filled.Apps,
                        label = "Tous",
                        onClick = { viewModel.setOnDeviceOnly(false) },
                    )
                    SymbolFilter(
                        selected = state.onDeviceOnly,
                        icon = Icons.Filled.Download,
                        label = "Appareil",
                        onClick = { viewModel.setOnDeviceOnly(true) },
                    )
                    SymbolFilter(
                        selected = mergeLocal,
                        icon = Icons.Filled.Folder,
                        label = "Locaux",
                        onClick = { viewModel.setMergeLocal(!mergeLocal) },
                    )
                }
            }
            if (showLegacyFilters) {
                EsFilterSheet(
                    onDismiss = { showLegacyFilters = false },
                    onReset = {
                        viewModel.setFilterStatus("ALL")
                        viewModel.setSourceFilter(LibrarySource.ALL)
                        viewModel.setWatchFilter("ALL")
                    },
                ) {
                    EsFilterGroup(dev.endlesssea.app.i18n.t("Statut de suivi")) {
                        listOf(
                            "WISHLIST" to "À regarder",
                            "WATCHING" to "En cours",
                            "COMPLETED" to "Terminés",
                            "DROPPED" to "Abandonnés",
                        ).forEach { (st, label) ->
                            EsChoiceChip(
                                label = label,
                                selected = state.filterStatus == st,
                                onClick = {
                                    viewModel.setFilterStatus(
                                        if (state.filterStatus == st) "ALL" else st,
                                    )
                                },
                            )
                        }
                    }
                    val availableSources = viewModel.presentSources()
                    if (availableSources.isNotEmpty()) {
                        EsFilterGroup(dev.endlesssea.app.i18n.t("Source")) {
                            EsChoiceChip(
                                label = "Toutes sources",
                                selected = state.sourceFilter == LibrarySource.ALL,
                                onClick = { viewModel.setSourceFilter(LibrarySource.ALL) },
                            )
                            availableSources.forEach { kind ->
                                EsChoiceChip(
                                    label = LibrarySource.label(kind),
                                    selected = state.sourceFilter == kind,
                                    onClick = { viewModel.setSourceFilter(kind) },
                                )
                            }
                        }
                    }
                    EsFilterGroup(dev.endlesssea.app.i18n.t("Visionnage")) {
                        EsChoiceChip(
                            label = "En cours",
                            selected = state.watchFilter == "WATCHING",
                            onClick = {
                                viewModel.setWatchFilter(
                                    if (state.watchFilter == "WATCHING") "ALL" else "WATCHING",
                                )
                            },
                        )
                        EsChoiceChip(
                            label = "Terminés",
                            selected = state.watchFilter == "COMPLETED",
                            onClick = {
                                viewModel.setWatchFilter(
                                    if (state.watchFilter == "COMPLETED") "ALL" else "COMPLETED",
                                )
                            },
                        )
                    }
                }
            }
        }
        // §multi-sources (conversation 6) : on ne garde que ce qui vient de la
        // source choisie (mémoire interne, carte SD, téléchargements).
        val source = if (state.downloadsOnly) LibrarySource.ALL else state.sourceFilter
        val sourceLocal = when (source) {
            LibrarySource.ALL -> localCards
            LibrarySource.DOWNLOADS -> emptyList()
            else -> if (mergeLocal) viewModel.folderCards(state.localFiles.filter { it.storageKind == source }) else emptyList()
        }
        val sourceDownloads = if (source == LibrarySource.ALL || source == LibrarySource.DOWNLOADS) {
            state.downloadedGroups.map { it.toCard() }
        } else {
            emptyList()
        }
        // §telecharges-bibliotheque : en mode « Téléchargés », la grille ne montre
        // que les séries présentes sur l'appareil (fiches virtuelles incluses).
        // Le filtre « Sur l'appareil » les ajoute aux titres suivis.
        val shownItems = when {
            state.downloadsOnly -> sourceDownloads
            state.onDeviceOnly -> {
                val followed = state.items.map { it.id }.toSet()
                state.items + sourceLocal +
                    state.downloadedGroups
                        .filter {
                            it.key !in followed &&
                                (source == LibrarySource.ALL || source == LibrarySource.DOWNLOADS)
                        }
                        .map { it.toCard() }
            }
            else -> state.items + sourceLocal
        }.distinctBy { it.id }
        if (shownItems.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "« $currentLabel » est vide",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    if (state.downloadsOnly) "Vos téléchargements terminés apparaîtront ici, regroupés par titre."
                    else "Ajoutez des titres depuis une fiche (boutons « Ajouter à ma liste » / cœur) ou la bannière d'accueil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        } else {
            // §balayage-I : un seul modifier (le doublon empêchait la
            // compilation) et écart de cartes collecté une seule fois.
            val cardGapDp = dev.endlesssea.app.ui.components.UiTuning.cardGap
                .collectAsStateWithLifecycle().value.dp
            LazyVerticalGrid(
                modifier = Modifier.fillMaxSize().esFocusRestorer(),
                columns = GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth(compact = true)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = EsSpace.BOTTOM_NAV_CLEARANCE.dp),
                horizontalArrangement = Arrangement.spacedBy(cardGapDp),
                verticalArrangement = Arrangement.spacedBy(cardGapDp),
            ) {
                // ---- §bibliotheque-sections (conversation 6) : « Reprendre la lecture »
                // puis « Récemment ajoutés », au-dessus de la grille, et seulement
                // dans la vue principale (pas en mode fichiers ni téléchargements).
                if (!state.localMode && !state.downloadsOnly && state.continueWatching.isNotEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(
                            dev.endlesssea.app.i18n.t("Reprendre la lecture"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                    }
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(state.continueWatching, key = { it.episodeId }) { card ->
                                ContinueCard(
                                    card = card,
                                    onClick = {
                                        if (card.mediaId.startsWith("local:")) onLocalFolderClick(card.mediaId.removePrefix("local:"))
                                        else if (card.mediaId.isNotBlank()) onMediaClick(card.mediaId)
                                    },
                                )
                            }
                        }
                    }
                }
                items(shownItems, key = { it.id }) { item ->
                    MediaCard(
                        item = item,
                        onClick = {
                            when {
                                item.id.startsWith("local-folder:") ->
                                    onLocalFolderClick(item.id.removePrefix("local-folder:"))
                                // §telecharges-bibliotheque : un groupe téléchargé
                                // ouvre sa fiche (liste des épisodes sur l'appareil)
                                item.id.startsWith("downloaded:") ->
                                    onDownloadedFolderClick(item.id.removePrefix("downloaded:"))
                                else -> onMediaClick(item.id)
                            }
                        },
                        onLongClick = {
                            if (item.id.startsWith("local-folder:")) onLocalFolderClick(item.id.removePrefix("local-folder:"))
                            else if (item.id.startsWith("downloaded:")) onDownloadedFolderClick(item.id.removePrefix("downloaded:"))
                            else editMediaMeta = item
                        },
                        resolution = cardResolution,
                    )
                }
            }
        }

        // ---- §suppression-bibliotheque : confirmation avant retrait
        confirmRemoval?.let { target ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmRemoval = null },
                title = { Text(dev.endlesssea.app.i18n.t("Retirer de la bibliothèque ?")) },
                text = {
                    Text(
                        dev.endlesssea.app.i18n.t(target.title) + "\n\n" +
                            dev.endlesssea.app.i18n.t(
                                "Le titre quitte votre bibliothèque. Vos épisodes téléchargés " +
                                    "et votre progression de lecture sont conservés.",
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    androidx.compose.material3.Button(
                        onClick = {
                            viewModel.removeFromLibrary(target.id)
                            confirmRemoval = null
                            editMediaMeta = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                    ) { Text(dev.endlesssea.app.i18n.t("Retirer")) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { confirmRemoval = null }) {
                        Text(dev.endlesssea.app.i18n.t("Annuler"))
                    }
                },
            )
        }

        // ---- §métadonnées-éditées : appui long sur une carte de bibliothèque
        editMediaMeta?.let { mediaItem ->
            var editedTitle by androidx.compose.runtime.remember(mediaItem.id) {
                androidx.compose.runtime.mutableStateOf(mediaItem.title)
            }
            var editedCover by androidx.compose.runtime.remember(mediaItem.id) {
                androidx.compose.runtime.mutableStateOf(mediaItem.posterUrl ?: "")
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editMediaMeta = null },
                confirmButton = {
                    androidx.compose.material3.Button(onClick = {
                        viewModel.saveCustomMediaMeta(
                            mediaItem.id,
                            editedTitle.takeIf { it.isNotBlank() }?.takeIf { it != mediaItem.title },
                            editedCover.takeIf { it.isNotBlank() }?.takeIf { it != mediaItem.posterUrl },
                        )
                        editMediaMeta = null
                    }) { Text(dev.endlesssea.app.i18n.t("Enregistrer")) }
                },
                dismissButton = {
                    // §suppression-bibliotheque : le retrait vit a cote de
                    // l'edition, la ou l'appui long amene deja l'utilisateur.
                    androidx.compose.material3.TextButton(
                        onClick = { confirmRemoval = mediaItem },
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text(dev.endlesssea.app.i18n.t("Retirer"))
                    }
                    androidx.compose.material3.TextButton(onClick = { editMediaMeta = null }) {
                        Text(dev.endlesssea.app.i18n.t("Annuler"))
                    }
                },
                title = { Text(dev.endlesssea.app.i18n.t("Titre et affiche perso")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            dev.endlesssea.app.i18n.t(mediaItem.title),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = editedTitle, onValueChange = { editedTitle = it },
                            label = { Text(dev.endlesssea.app.i18n.t("Titre affiché"), maxLines = 1, softWrap = false) }, singleLine = true,
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = editedCover, onValueChange = { editedCover = it },
                            label = { Text(dev.endlesssea.app.i18n.t("Affiche (URL ou content://)")) }, singleLine = true,
                        )
                        Text(
                            dev.endlesssea.app.i18n.t("S’applique aussi aux vidéos téléchargées depuis l'app. ") +
                                "Vide les champs et enregistre pour restaurer les informations de la source.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
    }
}

/**
 * §bibliotheque-sections (conversation 6) — carte « Reprendre » : miniature 16:9,
 * barre de progression, temps restant et date relative. Même langage visuel que
 * les cartes d'historique de l'accueil (conversation 9).
 */
@Composable
private fun SymbolFilter(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        leadingIcon = {
            androidx.compose.material3.Icon(icon, null, Modifier.height(16.dp))
        },
        label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
    )
}

@Composable
private fun ContinueCard(
    card: dev.endlesssea.app.ui.library.ContinueCardUi,
    onClick: () -> Unit,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Column(Modifier.width(112.dp)) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(shape)
                .clickable(onClick = onClick),
        ) {
            dev.endlesssea.app.SafeAsyncImage(
                url = card.thumbUrl,
                contentDescription = card.title,
                modifier = Modifier.fillMaxSize(),
                placeholderModifier = Modifier.fillMaxSize(),
            )
            val percent = (card.progress * 100).toInt().coerceIn(0, 100)
            if (percent in 1..99) {
                Text(
                    "$percent %",
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = androidx.compose.ui.graphics.Color.White,
                )
            }
            androidx.compose.foundation.layout.Box(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomStart)
                    .fillMaxWidth(card.progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            dev.endlesssea.app.i18n.t(card.title),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        androidx.compose.material3.Button(
            onClick = onClick,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        ) {
            androidx.compose.material3.Icon(
                Icons.Filled.PlayArrow,
                dev.endlesssea.app.i18n.t("Lire"),
                Modifier.height(16.dp),
            )
        }
    }
}

// ================================================================  FICHIERS LOCAUX

/**
 * §bibliothèque-locale : panneau de l'onglet « 🎬 Fichiers ». Multi-répertoires SAF,
 * lecture hors-ligne via le lecteur interne, métadonnées éditables (titre + affiche).
 */
@Composable
private fun LocalFilesPanel(viewModel: LibraryViewModel, onLocalFolderClick: (String) -> Unit, state: LibraryUiState) {
    LocalFolderLibrary(viewModel, state, onLocalFolderClick)
}

@Composable
private fun CustomCategoryPanel(
    viewModel: LibraryViewModel,
    name: String,
    files: List<LocalVideoUi>,
    titles: List<SearchItemUi>,
    onFolder: (String) -> Unit,
    onMedia: (String) -> Unit,
) {
    val cardResolution = dev.endlesssea.app.ui.components.rememberEsCardResolution()
    Column(Modifier.fillMaxSize()) {
        if (titles.isNotEmpty()) {
            Text(
                dev.endlesssea.app.i18n.t("Titres") + " (${titles.size})",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 6.dp),
            )
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(titles, key = { it.id }) { item ->
                    androidx.compose.foundation.layout.Box(Modifier.width(118.dp)) {
                        MediaCard(
                            item = item,
                            onClick = {
                                if (item.id.startsWith("local-folder:")) onFolder(item.id.removePrefix("local-folder:"))
                                else onMedia(item.id)
                            },
                            resolution = cardResolution,
                        )
                    }
                }
            }
        } else if (files.isEmpty()) {
            Text(
                dev.endlesssea.app.i18n.t("Cette catégorie est vide."),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            Text(
                dev.endlesssea.app.i18n.t(
                    "Rangez-y un titre depuis sa fiche (« Ajouter à ma liste »), " +
                        "ou cochez des fichiers de l'appareil ci-dessous.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        LocalFolderLibrary(viewModel, viewModel.uiState.collectAsStateWithLifecycle().value, onFolder,
            files = files, categoryName = name)
    }
}

/** §lecture-locale : prépare la file (tout le lot affiché) puis ouvre le lecteur. */
internal fun playLocal(
    context: android.content.Context,
    all: List<LocalVideoUi>,
    video: LocalVideoUi,
) {
    val queue = dev.endlesssea.app.local.localPlaybackQueue(all, video)
    fun link(f: LocalVideoUi) = dev.endlesssea.extensions.api.model.VideoLink(
        url = f.uri,
        streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
        quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
        server = "Fichier local",
    )
    dev.endlesssea.app.ui.player.PlayerLaunchStore.resolver = null
    dev.endlesssea.app.ui.player.PlayerLaunchStore.setQueue(
        queue.map {
            dev.endlesssea.app.ui.player.PlayerLaunchStore.QueueItem(
                title = it.displayName, episodeId = it.uri, links = listOf(link(it)),
                thumbnailUrl = it.customCoverUri ?: it.uri,
                durationMs = it.durationMs ?: 0L, episodeNumber = it.matchedNumber ?: it.episodeNumber?.toFloat(),
                season = it.matchedSeason ?: dev.endlesssea.app.local.LocalVideos.episodeSeason(it.name),
                mediaId = it.parentUri.takeIf { parent -> parent.isNotBlank() }?.let(dev.endlesssea.app.local.LocalMediaIds::series), downloaded = true,
                markers = dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(it.introStartSec, it.introEndSec, it.outroStartSec),
            )
        },
        queue.indexOfFirst { it.uri == video.uri },
    )
    dev.endlesssea.app.ui.player.PlayerLaunchStore.set(
        title = video.displayName,
        mediaId = video.parentUri.takeIf { it.isNotBlank() }?.let(dev.endlesssea.app.local.LocalMediaIds::series), episodeId = video.uri,
        links = listOf(link(video)),
        startIndex = 0,
        markers = dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(
            introStartSec = video.introStartSec,
            introEndSec = video.introEndSec,
            outroStartSec = video.outroStartSec,
        ),
    )
    dev.endlesssea.app.ui.player.PlayConfirm.request(video.displayName) {
        context.startActivity(
            android.content.Intent(context, dev.endlesssea.app.ui.player.PlayerActivity::class.java),
        )
    }
}
