package dev.endlesssea.app.ui.local

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.local.LocalLibraryCache
import dev.endlesssea.app.local.LocalVideos
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.library.LibraryViewModel
import dev.endlesssea.app.ui.library.playLocal

/**
 * §fiche-locale : un dossier de vidéos locales s'ouvre comme une fiche de source.
 *
 * Même structure qu'une fiche d'extension : affiche, titre, description et
 * métadonnées (lues dans `details.json`), puis la liste des
 * épisodes. Les repères d'intro/outro réglés ici s'appliquent à TOUT le dossier.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
@Deprecated("Local folders now use the common DetailsScreen; retained only as historical implementation")
fun LocalDetailsScreen(
    folderUri: String,
    onBack: () -> Unit,
    viewModel: LibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val history by viewModel.localHistory.collectAsState()
    var confirmAllWatched by remember(folderUri) { mutableStateOf(false) }
    val cached by LocalLibraryCache.files.collectAsState()
    androidx.compose.runtime.LaunchedEffect(folderUri) { viewModel.scanLocal() }
    var episodeQuery by androidx.compose.runtime.saveable.rememberSaveable(folderUri) { mutableStateOf("") }
    var selectedSeason by androidx.compose.runtime.saveable.rememberSaveable(folderUri) { mutableStateOf<Int?>(null) }

    // La fiche fonctionne que l'on vienne de la bibliothèque (état chargé) ou
    // d'un lien direct (cache du dernier scan).
    val files = remember(state.localFiles, cached, folderUri, state.localMetaTick) {
        val candidates = (state.localFiles.takeIf { it.isNotEmpty() } ?: cached).filter { it.parentUri == folderUri }
        candidates.firstOrNull()?.let { dev.endlesssea.app.local.localPlaybackQueue(candidates, it) }.orEmpty()
    }
    val seasons = remember(files) { files.mapNotNull { it.matchedSeason ?: LocalVideos.episodeSeason(it.name) }.distinct().sorted() }
    val meta = viewModel.folderMetadata(folderUri)
    val visibleEpisodes = remember(files, episodeQuery, selectedSeason, meta) {
        files.filter { video ->
            (selectedSeason == null || (video.matchedSeason ?: LocalVideos.episodeSeason(video.name)) == selectedSeason) &&
                dev.endlesssea.app.ui.library.matchesEpisodeSearch(episodeQuery,
                    video.matchedNumber?.toString()?.toDoubleOrNull() ?: dev.endlesssea.app.local.playbackEpisodeOrder(video.name), video.name, video.displayName, video.matchedTitle,
                    LocalVideos.episodeNumber(video.name)?.let { meta.episodeTitles[it] })
        }
    }
    val first = files.firstOrNull()
    val title = meta?.title ?: first?.let {
        dev.endlesssea.app.local.LocalNames.pretty(folderUri)
    } ?: "Dossier"
    val cover = viewModel.folderCover(folderUri) ?: meta.coverUri ?: files.firstOrNull { it.customCoverUri != null }?.customCoverUri
        ?: first?.uri

    val seriesHistory = history.filter { entry -> files.any { it.uri == entry.episodeId } }
    val watchedCount = seriesHistory.count { it.watched }
    if (confirmAllWatched) {
        AlertDialog(onDismissRequest = { confirmAllWatched = false },
            title = { Text(dev.endlesssea.app.i18n.t("Tout marquer vu ?")) },
            text = { Text("Les ${files.size} vidéos de ce dossier seront marquées vues dans l'historique local, sans modifier le tracker.") },
            confirmButton = { TextButton(onClick = { viewModel.markLocalFolderWatched(folderUri, files); confirmAllWatched = false }) { Text(dev.endlesssea.app.i18n.t("Confirmer")) } },
            dismissButton = { TextButton(onClick = { confirmAllWatched = false }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } })
    }

    // Series defaults stay distinct from episode-owned overrides.
    var introStart by remember(folderUri, meta.introStartSec) {
        mutableStateOf(meta.introStartSec?.toString() ?: "")
    }
    var introEnd by remember(folderUri, meta.introEndSec) {
        mutableStateOf(meta.introEndSec?.toString() ?: "")
    }
    var outroStart by remember(folderUri, meta.outroStartSec) {
        mutableStateOf(meta.outroStartSec?.toString() ?: "")
    }
    val coverPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.importFolderCover(folderUri, it.toString()) } }
    var editTitle by remember { mutableStateOf(false) }
    var titleDraft by remember(title) { mutableStateOf(title) }
    /** §metadonnees-fichier : édition des métadonnées écrites dans details.json. */
    var editSeriesMeta by remember { mutableStateOf(false) }
    var showSourceMatch by remember(folderUri) { mutableStateOf(false) }
    var editEpisode by remember { mutableStateOf<dev.endlesssea.app.ui.library.LocalVideoUi?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ---- En-tête : affiche + métadonnées, comme une fiche de source
        item {
            Box(Modifier.fillMaxWidth()) {
                coil.compose.AsyncImage(
                    model = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(230.dp),
                )
                Box(
                    Modifier.fillMaxWidth().height(230.dp).background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.25f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
                )
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(12.dp)
                        .size(48.dp)
                        .testTag("local_details_back_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = dev.endlesssea.app.i18n.t("Retour"),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                coil.compose.AsyncImage(
                    model = cover,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(110.dp).height(160.dp)
                        .clip(dev.endlesssea.app.ui.details.posterShapeOf(
                            dev.endlesssea.app.ui.components.UiTuning.localPosterShape.collectAsState().value,
                        )),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.titleLarge, maxLines = 3)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${files.size} vidéo(s) · " +
                            LocalVideos.humanSize(files.sumOf { it.sizeBytes }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    meta?.author?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            "Auteur : $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val genres = meta?.genres.orEmpty()
                    if (genres.isNotEmpty()) {
                        Text(
                            genres.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            files.firstOrNull()?.let { playLocal(context, files, it) }
                        }) { Text(dev.endlesssea.app.i18n.t("Lire")) }
                        TextButton(onClick = { editTitle = true }) { Text(dev.endlesssea.app.i18n.t("Renommer")) }
                        // §metadonnees-fichier : écrit details.json dans le dossier
                        TextButton(onClick = { editSeriesMeta = true }) { Text(dev.endlesssea.app.i18n.t("Métadonnées")) }
                    }
                    TextButton(onClick = { coverPicker.launch(arrayOf("image/*")) }) { Text(dev.endlesssea.app.i18n.t("Choisir la couverture")) }
                    TextButton(onClick = { showSourceMatch = true }) { Text(dev.endlesssea.app.i18n.t("Associer à une fiche en ligne")) }
                    state.localScanLabel.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        meta?.description?.takeIf { it.isNotBlank() }?.let { d ->
            item {
                dev.endlesssea.app.ui.components.ExpandableText(
                    text = d,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    dialogTitle = "Synopsis",
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text("${dev.endlesssea.app.i18n.t("Progression")} : $watchedCount / ${files.size}", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { confirmAllWatched = true }, enabled = files.isNotEmpty()) { Text(dev.endlesssea.app.i18n.t("Tout marquer vu")) }
                    LocalTrackerCard(folderUri = folderUri, title = title, files = files)
                }
            }
        }

        // ---- Valeurs par défaut de la série ; un repère propre à l'épisode reste prioritaire
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column {
                    Text(dev.endlesssea.app.i18n.t("Repères par défaut de la série"), style = MaterialTheme.typography.titleSmall)
                    Text(
                        dev.endlesssea.app.i18n.t("Hérités par les épisodes sans repère propre (en secondes). Les valeurs d'épisode restent prioritaires."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = introStart,
                            onValueChange = { introStart = it.filter(Char::isDigit).take(5) },
                            label = { Text(dev.endlesssea.app.i18n.t("Début intro")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = introEnd,
                            onValueChange = { introEnd = it.filter(Char::isDigit).take(5) },
                            label = { Text(dev.endlesssea.app.i18n.t("Fin intro")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = outroStart,
                        onValueChange = { outroStart = it.filter(Char::isDigit).take(5) },
                        label = { Text(dev.endlesssea.app.i18n.t("Début outro")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.saveFolderMeta(
                                folderUri,
                                null,
                                introStart.toIntOrNull(),
                                introEnd.toIntOrNull(),
                                outroStart.toIntOrNull(),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(dev.endlesssea.app.i18n.t("Enregistrer les repères de la série")) }
                }
            }
        }

        item {
            Text(
                dev.endlesssea.app.i18n.t("Épisodes · appui long pour modifier"),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                OutlinedTextField(value = episodeQuery, onValueChange = { episodeQuery = it }, singleLine = true,
                    label = { Text(dev.endlesssea.app.i18n.t("Rechercher un épisode, un numéro ou un nom")) }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(selected = selectedSeason == null,
                        onClick = { selectedSeason = null }, label = { Text(dev.endlesssea.app.i18n.t("Toutes les saisons")) })
                    seasons.forEach { season ->
                        androidx.compose.material3.FilterChip(selected = selectedSeason == season,
                            onClick = { selectedSeason = season }, label = { Text("Saison $season") })
                    }
                }
                Text("${visibleEpisodes.size} / ${files.size} épisodes", style = MaterialTheme.typography.labelMedium)
            }
        }
        items(visibleEpisodes, key = { it.uri }) { video ->
            androidx.compose.runtime.LaunchedEffect(video.uri) { viewModel.loadLocalDuration(video.uri) }
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().combinedClickable(onClick = { playLocal(context, files, video) },
                        onLongClick = { editEpisode = video }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LocalVideoThumbnail(uri = video.uri, bytes = video.sizeBytes,
                        modifier = Modifier.width(88.dp).height(50.dp).clip(dev.endlesssea.app.ui.details.posterShapeOf(
                            dev.endlesssea.app.ui.components.UiTuning.localPosterShape.collectAsState().value,
                        )))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        // §episodes-json : « Ép. 3 · Le début » quand le dossier
                        // publie episodes.json, sinon le nom de fichier nettoyé.
                        val number = LocalVideos.episodeNumber(video.name)
                        val metaTitle = number?.let { meta?.episodeTitles?.get(it) }
                        val shownTitle = video.customTitle?.takeUnless { it == title } ?: metaTitle ?: video.matchedTitle
                            ?: LocalVideos.episodeTitleFromFileName(video.name)
                                .ifBlank { video.displayName }
                        Text(
                            (video.matchedNumber?.toString()?.removeSuffix(".0") ?: number?.toString())?.let { "Ép. $it · $shownTitle" } ?: shownTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            LocalVideos.humanSize(video.sizeBytes) +
                                (video.durationMs?.let { " · " + formatDuration(it) } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val watched = seriesHistory.any { it.episodeId == video.uri && it.watched }
                    androidx.compose.material3.Icon(
                        if (watched) androidx.compose.material.icons.Icons.Default.Check
                        else androidx.compose.material.icons.Icons.Default.PlayArrow,
                        contentDescription = if (watched) "Vu" else "Lire",
                    )
                }
            }
        }
    }

    // §metadonnees-fichier : les métadonnées de la série sont écrites DANS le
    // dossier (details.json) — elles suivent donc la carte SD, pas l'application.
    if (showSourceMatch) {
        LocalSourceMatchDialog(folderUri, title, files,
            onDismiss = { showSourceMatch = false }, onApplied = { viewModel.scanLocal() })
    }

    editEpisode?.let { video ->
        var episodeTitle by remember(video.uri) { mutableStateOf(video.customTitle ?: video.name) }
        var episodeCover by remember(video.uri) { mutableStateOf(video.customCoverUri.orEmpty()) }
        var episodeIntroStart by remember(video.uri) { mutableStateOf(video.episodeIntroStartSec?.toString().orEmpty()) }
        var episodeIntroEnd by remember(video.uri) { mutableStateOf(video.episodeIntroEndSec?.toString().orEmpty()) }
        var episodeOutro by remember(video.uri) { mutableStateOf(video.episodeOutroStartSec?.toString().orEmpty()) }
        AlertDialog(onDismissRequest = { editEpisode = null }, title = { Text(dev.endlesssea.app.i18n.t("Métadonnées de l'épisode")) },
            text = { Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = episodeTitle, onValueChange = { episodeTitle = it }, label = { Text(dev.endlesssea.app.i18n.t("Titre de l'épisode")) })
                OutlinedTextField(value = episodeCover, onValueChange = { episodeCover = it }, label = { Text(dev.endlesssea.app.i18n.t("Vignette (URL ou URI)")) })
                Text(dev.endlesssea.app.i18n.t("Repères propres à cet épisode. Laissez vide pour hériter de la série."), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = episodeIntroStart, onValueChange = { episodeIntroStart = it.filter(Char::isDigit).take(5) }, label = { Text(dev.endlesssea.app.i18n.t("Début intro")) }, singleLine = true)
                OutlinedTextField(value = episodeIntroEnd, onValueChange = { episodeIntroEnd = it.filter(Char::isDigit).take(5) }, label = { Text(dev.endlesssea.app.i18n.t("Fin intro")) }, singleLine = true)
                OutlinedTextField(value = episodeOutro, onValueChange = { episodeOutro = it.filter(Char::isDigit).take(5) }, label = { Text(dev.endlesssea.app.i18n.t("Début générique de fin")) }, singleLine = true)
                Text(dev.endlesssea.app.i18n.t("Le fichier et le numéro d'épisode ne sont pas renommés."), style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = {
                viewModel.saveLocalMeta(video.uri, episodeTitle.trim().takeIf { it.isNotEmpty() },
                    episodeCover.trim().takeIf { it.isNotEmpty() }, episodeIntroStart.toIntOrNull(),
                    episodeIntroEnd.toIntOrNull(), episodeOutro.toIntOrNull())
                editEpisode = null
            }) { Text(dev.endlesssea.app.i18n.t("Enregistrer")) } },
            dismissButton = { TextButton(onClick = { editEpisode = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } })
    }

    if (editSeriesMeta) {
        var metaTitle by remember(title) { mutableStateOf(meta?.title ?: title) }
        var metaDescription by remember { mutableStateOf(meta?.description ?: "") }
        var metaAuthor by remember { mutableStateOf(meta?.author ?: "") }
        var metaGenres by remember { mutableStateOf(meta?.genres?.joinToString(", ") ?: "") }

        AlertDialog(
            onDismissRequest = { editSeriesMeta = false },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveSeriesMeta(
                        folderUri = folderUri,
                        title = metaTitle,
                        description = metaDescription.ifBlank { null },
                        author = metaAuthor.ifBlank { null },
                        genres = metaGenres.split(",").map { it.trim() }.filter { it.isNotBlank() },
                    )
                    editSeriesMeta = false
                }) { Text(dev.endlesssea.app.i18n.t("Enregistrer")) }
            },
            dismissButton = {
                TextButton(onClick = { editSeriesMeta = false }) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
            },
            title = { Text(dev.endlesssea.app.i18n.t("Métadonnées de la série")) },
            text = {
                Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        dev.endlesssea.app.i18n.t("Conservées dans l’application et exportées dans details.json si le dossier est modifiable."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = metaTitle,
                        onValueChange = { metaTitle = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Titre de la série")) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = metaDescription,
                        onValueChange = { metaDescription = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Synopsis")) },
                        minLines = 3,
                    )
                    OutlinedTextField(
                        value = metaAuthor,
                        onValueChange = { metaAuthor = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Auteur / studio")) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = metaGenres,
                        onValueChange = { metaGenres = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Genres (séparés par des virgules)")) },
                        singleLine = true,
                    )
                }
            },
        )
    }

    if (editTitle) {
        AlertDialog(
            onDismissRequest = { editTitle = false },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveSeriesMeta(folderUri, titleDraft, meta?.description, meta?.author, meta?.genres.orEmpty())
                    editTitle = false
                }) { Text(dev.endlesssea.app.i18n.t("Enregistrer")) }
            },
            dismissButton = { TextButton(onClick = { editTitle = false }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } },
            title = { Text(dev.endlesssea.app.i18n.t("Nom de la série")) },
            text = {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    singleLine = true,
                )
            },
        )
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    return if (h > 0) "${h}h${m.toString().padStart(2, '0')}" else "${m} min"
}
