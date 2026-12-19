package dev.endlesssea.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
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
    val skin by viewModel.librarySkin.collectAsState()
    if (skin == "tabs") {
        LegacyLibraryScreen(
            onMediaClick = onMediaClick,
            onLocalFolderClick = onLocalFolderClick,
            onDownloadedFolderClick = onDownloadedFolderClick,
            viewModel = viewModel,
        )
        return
    }

    val state by viewModel.uiState.collectAsState()
    val categories by viewModel.customCategories.collectAsState()
    val directories by viewModel.localDirectories.collectAsState()
    val categoryTick by viewModel.categoryItemsTick.collectAsState()
    val mergeLocal by viewModel.mergeLocal.collectAsState()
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
    var newCategory by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<SearchItemUi?>(null) }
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
    val downloadedIds = state.downloadedGroups.mapNotNull { it.mediaId }.toSet()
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
    val local = viewModel.folderCards(if (selectedUris == null) state.localFiles else state.localFiles.filter {
        it.uri in selectedUris || "folder:${it.parentUri}" in selectedUris
    })
    val downloadedCards = if (origin != "LOCAL" && folderCategory == null) state.downloadedGroups.map { it.toCard() } else emptyList()
    val onlineTitles = downloadedCards.filter { !it.id.startsWith("downloaded:") }.map { normKey(it.title) }.toSet()
    val localKept = local.filter { normKey(it.title) !in onlineTitles }
    val downloadKept = downloadedCards.mapNotNull { card ->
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
    val candidates = when (tab) {
        0 -> when (listOrigin) {
            "ONLINE" -> onlineItemsEnriched
            "OFFLINE" -> onlineItemsEnriched.filter {
                val k = normKey(it.title)
                it.id in downloadedIds || k in localByTitle || k in downloadByTitle
            } + offlineMergedUnique
            "LOCAL" -> local
            else -> if (mergeLocal) onlineItemsEnriched + offlineMergedUnique else onlineItemsEnriched
        }
        1 -> onlineItemsEnriched
        else -> (downloadKept + localKept)
    }
    val cards = candidates.distinctBy { it.id }.filter { it.title.contains(query, true) }.sortedBy { it.title.lowercase() }
    Column(Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (tab == 1) Icons.Default.Favorite else Icons.Default.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            t(if (tab == 1) "Favoris" else "Bibliothèque"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            t(
                                when (tab) {
                                    1 -> "${cards.size} favoris"
                                    2 -> "Fichiers & téléchargements"
                                    3 -> "Synchronisation AniList"
                                    else -> "Votre collection locale et suivie"
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Surface(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) query = ""
                        },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(40.dp).testTag("library_search_toggle"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = t("Rechercher"),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = { showFilters = true },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(40.dp).testTag("library_filter_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = t("Filtrer"),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { manage = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(34.dp).testTag("library_manage_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = t("Gérer mes dossiers et catégories"),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    listOf(
                        "Par défaut (${cards.size})",
                        "Favoris",
                        "Hors ligne",
                        "AniList",
                    ).forEachIndexed { i, label ->
                        val selected = tab == i
                        Surface(
                            onClick = { tab = i },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("library_tab_$i"),
                        ) {
                            Text(
                                t(label),
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                if (showSearch) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().testTag("library_search_input"),
                        singleLine = true,
                        placeholder = { Text(t("Rechercher un titre")) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.testTag("library_search_clear"),
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = t("Effacer"))
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            }
        }
        if (tab == 3) {
            dev.endlesssea.app.ui.tracking.AniListLibraryPanel(query, onMediaClick, onFindSource)
        } else {
            if ((tab == 2 || (tab == 0 && state.localScanning)) && state.localScanning) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            if (cards.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            "(─‿─)",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            t(
                                when {
                                    query.isNotBlank() -> "Aucun résultat"
                                    tab == 1 -> "Aucun favori pour le moment"
                                    tab == 2 -> "Aucun fichier hors-ligne"
                                    else -> "Votre bibliothèque est vide"
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (tab == 2 || listOrigin == "LOCAL") {
                            OutlinedButton(
                                onClick = { picker.launch(null) },
                                modifier = Modifier.padding(top = 4.dp).testTag("library_add_folder_button"),
                            ) {
                                Text(t("Ajouter un dossier"))
                            }
                        }
                    }
                }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(dev.endlesssea.app.ui.components.CardMetrics.columnWidth(compact = true)),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 112.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cards, key = { it.id }) { item ->
                    val k = normKey(item.title)
                    val isFolderItem = item.id.startsWith("local-folder:") || item.id.startsWith("local:")
                    val isDownloadedItem = item.id in downloadedIds || item.id.startsWith("downloaded:") || k in downloadByTitle
                    val hasLocalMatch = isFolderItem || k in localByTitle
                    val isOnlineItem = !isFolderItem && !item.id.startsWith("downloaded:") && k in onlineTitleKeys
                    val badge = when {
                        isOnlineItem && (isDownloadedItem || hasLocalMatch) -> t("Mixte")
                        isFolderItem -> t("Local")
                        isDownloadedItem -> t("Téléchargé")
                        else -> null
                    }
                    CatalogPoster(
                        item = item,
                        onClick = { open(item) },
                        local = tab == 2 || isFolderItem,
                        offline = tab == 2 || isDownloadedItem || hasLocalMatch,
                        videoPoster = item.posterUrl in localVideoUris,
                        originLabel = badge,
                        onLongClick = { editing = item },
                    )
                }
            }
        }
    }
    if(showFilters) ModalBottomSheet(onDismissRequest={showFilters=false}) {
        Column(Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState())) {
            Text(dev.endlesssea.app.i18n.t("Afficher"),style=MaterialTheme.typography.titleLarge)
            if(tab==0) (listOf("Tous les titres" to "ALL") + LIBRARY_TABS.filter{it.second!="LOCAL"}).forEach { (label,id) ->
                TextButton(onClick={savedCollection=id;category=id;showFilters=false}) { Text((if(savedCollection==id) "✓ " else "")+label) }
            } else {
                listOf("Tout sur l'appareil" to "ALL","Téléchargements" to "DOWNLOADS","Mes dossiers" to "LOCAL").forEach { (label,id) ->
                    TextButton(onClick={origin=id;folderCategory=null;showFilters=false}) {Text((if(origin==id&&folderCategory==null) "✓ " else "")+label)}
                }
                categories.forEach { name -> TextButton(onClick={folderCategory=name;origin="LOCAL";showFilters=false}) {Text(dev.endlesssea.app.i18n.t(name))} }
            }
        }
    }
    if(manage) ModalBottomSheet(onDismissRequest={manage=false}) {
        Column(Modifier.padding(20.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(dev.endlesssea.app.i18n.t("Organiser ma bibliothèque"),style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={manage=false;tab=2;picker.launch(null)}) {Text(dev.endlesssea.app.i18n.t("Ajouter un dossier vidéo"))}
            directories.forEach { uri -> Row(verticalAlignment=Alignment.CenterVertically) {
                Text(dev.endlesssea.app.local.LocalNames.pretty(uri),Modifier.weight(1f),maxLines=2)
                TextButton(onClick={viewModel.removeLocalDir(uri)}) {Text(dev.endlesssea.app.i18n.t("Retirer"))}
            } }
            Text(dev.endlesssea.app.i18n.t("Retirer un dossier ne supprime aucun fichier."),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(newCategory,{newCategory=it},label={Text(dev.endlesssea.app.i18n.t("Nouvelle catégorie"))},modifier=Modifier.padding(top=16.dp))
            TextButton(enabled=newCategory.isNotBlank(),onClick={viewModel.addCategory(newCategory.trim());newCategory=""}) {Text(dev.endlesssea.app.i18n.t("Créer"))}
            categories.forEach { name -> Row(verticalAlignment=Alignment.CenterVertically) {
                Text(dev.endlesssea.app.i18n.t(name),Modifier.weight(1f));TextButton(onClick={viewModel.removeCategory(name)}) {Text(dev.endlesssea.app.i18n.t("Retirer la catégorie"))}
            } }
        }
    }
    editing?.let { item ->
        val folder=item.id.takeIf{it.startsWith("local-folder:")}?.removePrefix("local-folder:")
            ?: item.id.takeIf{it.startsWith("local:")}?.removePrefix("local:")
        var editedTitle by remember(item.id) { mutableStateOf(item.title) }
        var editedPoster by remember(item.id) { mutableStateOf(item.posterUrl.orEmpty()) }
        AlertDialog(onDismissRequest={editing=null},title={Text(dev.endlesssea.app.i18n.t(item.title))},text={Column(Modifier.heightIn(max=380.dp).verticalScroll(rememberScrollState())) {
            if(folder==null && !item.id.startsWith("downloaded:")) {
                OutlinedTextField(editedTitle,{editedTitle=it},label={Text(dev.endlesssea.app.i18n.t("Titre personnel"))})
                OutlinedTextField(editedPoster,{editedPoster=it},label={Text(dev.endlesssea.app.i18n.t("Affiche : URL"))})
                TextButton(onClick={viewModel.saveCustomMediaMeta(item.id,editedTitle,editedPoster);editing=null}) {Text(dev.endlesssea.app.i18n.t("Enregistrer"))}
            }
            TextButton(onClick={editing=null; val key = downloadedKey(item); if (key != null) onDownloadedFolderClick(key) else open(item)}) {Text(dev.endlesssea.app.i18n.t("Ouvrir la liste"))}
            // §retrait : l'onglet « Par défaut » n'offrait aucun moyen de
            // retirer une fiche. viewModel.removeFromLibrary() existait deja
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
            if(folder!=null) categories.forEach { name ->
                val members=viewModel.categoryItems(name)
                val included="folder:$folder" in members
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(included,{viewModel.setFolderCategory(name,folder,it)});Text(dev.endlesssea.app.i18n.t(name))
                }
            }
        }},confirmButton={TextButton(onClick={editing=null}) {Text(dev.endlesssea.app.i18n.t("Fermer"))}})
    }
}
