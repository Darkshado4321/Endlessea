package dev.endlesssea.app.ui.details

import kotlinx.coroutines.sync.withPermit

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink

/** Libellé FR des sections de langue audio (VOSTFR / VF en tête). */
private fun audioSection(lang: AudioLang) = when (lang) {
    AudioLang.VOSTFR -> "VOSTFR"
    AudioLang.VF -> "VF"
    AudioLang.MULTI -> "MULTI"
    AudioLang.VO -> "VO (original)"
    AudioLang.OTHER -> "Langue non indiquée"
}

/**
 * Fiche détaillée (design de référence : captures Anymex) — bandeau dégradé, affiche
 * arrondie 18dp, méta en pilules, boutons capsule 28dp, saisons en pilules,
 * épisodes avec vignette + badge EP + téléchargement par épisode, feuille
 * « Télécharger » groupée par langue audio (VOSTFR / VF / MULTI / VO).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailsScreen(
    mediaId: String,
    onBack: () -> Unit,
    onDownloadQueued: () -> Unit,
    /** §suivi (conversation 11) : ouverture de l'écran « Comptes & suivi ». */
    onOpenTrackers: () -> Unit = {},
    onSearchRelated: (String) -> Unit = {},
    onOpenExtension: (String) -> Unit = {},
    viewModel: DetailsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    /** Reprendre directement l'épisode de l'historique (action explicite de l'accueil). */
    autoResume: Boolean = false,
) {
    val state by viewModel.uiState.collectAsState()
    val sourceName by viewModel.sourceNameState.collectAsState()
    val watchedIds by viewModel.watchedEpisodeIds.collectAsState()
    val filler by viewModel.insights.filler.collectAsState()
    val context = LocalContext.current
    var localTool by remember { mutableStateOf<String?>(null) }
    if (viewModel.isLocal) localTool?.let { mode ->
        dev.endlesssea.app.ui.local.LocalDetailsTools(viewModel, mode, { localTool = null })
    }
    val snackbar = remember { SnackbarHostState() }
    var downloadSheetEpisode by remember { mutableStateOf<Episode?>(null) }
    /** §fiche-serveurs : épisode dont le panneau « serveurs de lecture » est ouvert. */
    var playSheetEpisode by remember { mutableStateOf<Episode?>(null) }
    /** §telecharge-tout-sélect : dialogue de sélection d'épisodes (après le tri serveurs). */
    var batchSelectDialog by remember { mutableStateOf(false) }
    var redownloadExisting by remember { mutableStateOf(false) }
    /** Sélection amorcée depuis la liste avant le tri des serveurs. */
    var batchSelectionSeed by remember { mutableStateOf<Set<String>?>(null) }
    /** Priorité de serveurs choisie dans l'étape 1 du « Tout télécharger ». */
    var batchPriority by remember { mutableStateOf<List<String>?>(null) }
    var batchExcluded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var batchLanguage by remember { mutableStateOf<dev.endlesssea.extensions.api.model.AudioLang?>(null) }
    var batchQuality by remember { mutableStateOf<dev.endlesssea.extensions.api.model.Quality?>(null) }
    // §glisser-serveurs : dialogue de choix/réordonnancement avant « Tout télécharger »
    var serverOrderDialog by remember { mutableStateOf(false) }
    var selectedSeason by remember { mutableStateOf<Int?>(null) }
    var selectedLang by remember { mutableStateOf<String?>(null) }
    var episodeSelectionMode by remember(mediaId) { mutableStateOf(false) }
    var selectedEpisodeIds by remember(mediaId) { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var episodeQuery by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var episodeSearchOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var seasonListOpen by remember { mutableStateOf(false) }

    var offlineOnly by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var showMetadata by remember { mutableStateOf(false) }
    var showTracking by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            val important = listOf("impossible", "échec", "erreur", "refus", "indisponible", "inaccessible")
                .any { msg.contains(it, ignoreCase = true) }
            if (important) snackbar.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }
    val privateOn by viewModel.privatePlayback.collectAsState()
    val extras by viewModel.titleExtras.collectAsState()
    var extrasOpen by remember { mutableStateOf(false) }
    var peopleOpen by remember { mutableStateOf(false) }
    var shareDraft by remember { mutableStateOf<String?>(null) }
    shareDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { shareDraft = null },
            title = { Text(dev.endlesssea.app.i18n.t("Partager"), maxLines = 1, softWrap = false) },
            text = {
                Column {
                    Text(draft, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("EndlessSea", draft))
                        android.widget.Toast.makeText(context, "Lien copié", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text(dev.endlesssea.app.i18n.t("Copier le lien")) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, draft)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "Partager")) }
                    shareDraft = null
                }) { Text(dev.endlesssea.app.i18n.t("Envoyer")) }
            },
            dismissButton = { TextButton(onClick = { shareDraft = null }) { Text(dev.endlesssea.app.i18n.t("Fermer")) } },
        )
    }
    if (extrasOpen) {
        Dialog(onDismissRequest = { extrasOpen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                Modifier.fillMaxWidth().padding(12.dp).heightIn(max = 560.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(dev.endlesssea.app.i18n.t("Génériques"), modifier = Modifier.weight(1f).padding(start = 16.dp), maxLines = 1, softWrap = false)
                        TextButton(onClick = { extrasOpen = false }) { Text(dev.endlesssea.app.i18n.t("Fermer")) }
                    }
                    TitleExtrasPanel(
                        extras,
                        onPlay = { url, title ->
                            extrasOpen = false
                            startExtraPlayer(context, url, title)
                        },
                        onDownload = { label, url -> viewModel.enqueueExtra(label, url) },
                        onDownloadThemes = { viewModel.enqueueThemeSongs() },
                    )
                }
            }
        }
    }
    fun launchPlayer(): () -> Unit = {
        dev.endlesssea.app.ui.player.PlayConfirm.request(state.details?.title ?: "Lecture") {
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
    }

    var autoResumeStarted by remember(mediaId) { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(autoResume, state.resumeResolved, state.resumeEpisodeId, state.episodes, state.deviceFiles) {
        val resumeId = state.resumeEpisodeId
        val ready = resumeId != null && (
            state.episodes.any { it.id == resumeId } ||
                state.deviceFiles.any { it.episodeId == resumeId || it.id == resumeId }
            )
        if (autoResume && !autoResumeStarted && state.resumeResolved && ready) {
            autoResumeStarted = true
            viewModel.playResume(onReady = launchPlayer())
        }
    }

    val episodeCatalog = remember(state.episodes, state.details?.seasons) {
        buildEpisodeCatalog(state.episodes, state.details?.seasons?.associate { it.number to it.name }.orEmpty())
    }
    var seasonChosen by remember(mediaId) { mutableStateOf(false) }
    var langChosen by remember(mediaId) { mutableStateOf(false) }
    val allSeasons = episodeCatalog.seasons(null)
    val movieNow = state.details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE
    val effectiveSeason = when {
        movieNow || allSeasons.size <= 1 -> null
        seasonChosen -> selectedSeason
        else -> allSeasons.firstOrNull()
    }
    val seasonLangs = episodeCatalog.sectionChipsFor(effectiveSeason)
    val effectiveLang = when {
        seasonLangs.size < 2 -> null
        langChosen -> selectedLang
        else -> seasonLangs.first().first
    }
    val seasons = allSeasons
    val episodesShown = remember(episodeCatalog, effectiveLang, effectiveSeason, episodeQuery, offlineOnly, state.deviceFiles) {
        val offline = state.deviceFiles.mapNotNull { it.episodeId }.toSet()
        episodeCatalog.filter(effectiveLang, effectiveSeason).filter { ep ->
            (!offlineOnly || ep.id in offline) &&
                dev.endlesssea.app.ui.library.matchesEpisodeSearch(episodeQuery, ep.number.takeIf { it.isFinite() }?.toString()?.toDoubleOrNull(), ep.title)
        }
    }
    val selectedEpisodes = episodesShown.filter { it.id in selectedEpisodeIds }
    val selectedVisibleIds = selectedEpisodes.mapTo(hashSetOf()) { it.id }
    val selectedDownloadFiles = state.deviceFiles.filter {
        it.managedDownload && it.episodeId in selectedVisibleIds
    }
    if (confirmBulkDelete) {
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("Supprimer ${selectedDownloadFiles.size} téléchargement(s) ?") },
            text = { Text(dev.endlesssea.app.i18n.t("Les fichiers hors ligne sélectionnés seront supprimés définitivement. Les épisodes de la source ne seront pas supprimés.")) },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteDeviceFiles(selectedDownloadFiles)
                    confirmBulkDelete = false
                    selectedEpisodeIds = emptySet()
                    episodeSelectionMode = false
                }) { Text(dev.endlesssea.app.i18n.t("Supprimer")) }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } },
        )
    }

    // §film-et-serie : une même fiche peut porter un FILM et des saisons (cas
    // fréquent des animes : le long-métrage et la série partagent l'affiche).
    // On ne sépare pas les fiches — on sépare seulement les rangées, et un film
    // n'affiche jamais « Saison 1 · Épisode 1 ».
    val mediaIsMovie = state.details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE
    val movieEpisodes = remember(episodesShown, mediaIsMovie) {
        episodesShown.filter { ep ->
            val alone = episodesShown.size == 1
            val noSeason = ep.season == null || ep.season == 0
            mediaIsMovie && (alone || noSeason) ||
                (ep.title?.contains("film", ignoreCase = true) == true) ||
                (ep.title?.contains("movie", ignoreCase = true) == true)
        }
    }
    val serieEpisodes = remember(episodesShown, movieEpisodes) {
        episodesShown.filterNot { it in movieEpisodes }
    }

    // ---- §use-poster-color : halo émotionnel teinté par l'affiche (Réglages → Thème)
    val usePosterColor by viewModel.usePosterColor.collectAsState()
    var posterGlowExtract by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(state.details?.posterUrl, usePosterColor) {
        posterGlowExtract = if (usePosterColor) extractPosterColor(context, state.details?.posterUrl) else null
    }
    val posterGlow = posterGlowExtract ?: MaterialTheme.colorScheme.primary

    Box(Modifier.fillMaxSize()) {
        // ---- §fiche-immersive : toile de fond émotionnelle dédiée à la fiche —
        // affiche floutée + halos d'accent + fondu vers le fond. L'app n'affiche ici
        // AUCUNE barre : l'écran détail est un environnement indépendant plein écran.
        run {
            val bg = MaterialTheme.colorScheme.background
            val blurOk = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(410.dp),
            ) {
                (state.details?.bannerUrl ?: state.details?.posterUrl)?.let { img ->
                    dev.endlesssea.app.SafeAsyncImage(
                        url = img,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .then(if (blurOk) Modifier.blur(30.dp) else Modifier)
                            .graphicsLayer(alpha = 0.88f),
                        contentScale = ContentScale.Crop,
                    )
                }
                // halos accent (« bloom »)
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(340.dp)) {
                    drawCircle(
                        posterGlow.copy(alpha = 0.30f),
                        radius = size.width * 0.34f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.80f, size.height * 0.30f),
                    )
                    drawCircle(
                        posterGlow.copy(alpha = 0.16f),
                        radius = size.width * 0.30f,
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.72f),
                    )
                }
                // fondu vers le fond d'écran
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(410.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    bg.copy(alpha = 0.18f),
                                    bg.copy(alpha = 0.70f),
                                    bg.copy(alpha = 0.97f),
                                    bg,
                                ),
                            ),
                        ),
                )
            }
        }
        // §appui-long : confirmation de suppression d'un téléchargement
        var deleteCandidate by remember {
            androidx.compose.runtime.mutableStateOf<dev.endlesssea.app.ui.details.DeviceFileUi?>(null)
        }
        deleteCandidate?.let { f ->
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                confirmButton = {
                    Button(onClick = {
                        viewModel.deleteDeviceFile(f)
                        deleteCandidate = null
                    }) { Text(dev.endlesssea.app.i18n.t("Supprimer")) }
                },
                dismissButton = {
                    TextButton(onClick = { deleteCandidate = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
                },
                title = { Text(if (f.managedDownload) "Supprimer ce téléchargement ?" else "Supprimer le fichier original ?") },
                text = { Text(f.label + if (f.managedDownload) "" else "\nLa vidéo sera supprimée du stockage, pas seulement retirée de la fiche.") },
            )
        }

        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                viewModel.load(keepVisible = true).invokeOnCompletion { refreshing = false }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = if (episodeSelectionMode) 168.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---- §fiche-immersive : rangée flottante (retour + actions affiche) —
            // l'app n'affiche AUCUNE barre sur la fiche ; elle gère ses propres boutons.
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ImmersiveCircleButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, "Retour", tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    val linked by viewModel.trackerLink.collectAsState()
                    ImmersiveCircleButton(onClick = { showTracking = true }) {
                        Icon(Icons.Filled.Bookmark, "Suivi", tint = if (linked != null) MaterialTheme.colorScheme.primary else Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    ImmersiveCircleButton(onClick = { viewModel.setPrivatePlayback(!privateOn) }) {
                        Icon(
                            if (privateOn) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            if (privateOn) "Lecture privée activée" else "Lecture privée",
                            tint = Color.White,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (!viewModel.isLocal && mediaId.isNotBlank()) {
                        val title = state.details?.title ?: "EndlessSea"
                        ImmersiveCircleButton(onClick = { shareDraft = shareDraftText(title, mediaId, state.details?.url) }) {
                            Icon(Icons.Filled.Share, "Partager la fiche", tint = Color.White)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    state.details?.url?.takeIf { it.startsWith("http") }?.let { url ->
                        ImmersiveCircleButton(onClick = { openExternal(context, url) }) {
                            Icon(Icons.Filled.Public, "Ouvrir dans le navigateur", tint = Color.White)
                        }
                    }
                }
            }

            // ---- Affiche + métadonnées (façon capture : titre à droite de l'affiche,
            // pilules de type/année/épisodes, pas de vide noir)
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box {
                        // halo de couleur derrière l'affiche (« bloom »)
                        androidx.compose.foundation.Canvas(
                            Modifier
                                .size(width = 138.dp, height = 198.dp),
                        ) {
                            drawCircle(
                                color = posterGlow.copy(alpha = 0.34f),
                                radius = size.minDimension * 0.52f,
                                center = center,
                            )
                        }
                        GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(0.dp)) {
                            Box {
                                dev.endlesssea.app.SafeAsyncImage(
                                    url = state.details?.posterUrl,
                                    contentDescription = state.details?.title,
                                    modifier = Modifier.size(width = 118.dp, height = 176.dp),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).padding(top = 2.dp)) {
                        dev.endlesssea.app.ui.components.ExpandableText(
                            text = state.details?.title ?: "Chargement de la fiche…",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 3,
                            dialogTitle = "Titre complet",
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOfNotNull(
                                state.details?.rating?.let { "%.1f".format(it) },
                                state.details?.status?.takeIf { it.name != "UNKNOWN" }?.let { dev.endlesssea.app.i18n.t(mediaStatusLabel(it.name)) },
                                state.details?.type?.name?.lowercase()?.replaceFirstChar { it.uppercase() },
                                state.details?.year?.toString(),
                                state.details?.episodeCount?.takeIf { it > 0 }?.let { "Ép. $it" }
                                    ?: state.episodes.size.takeIf { it > 0 }?.let { "Ép. $it" },
                            ).forEach { MetaPill(it) }
                            // The source name stays at the bottom of the fiche, not beside the title.
                        }
                        Spacer(Modifier.height(10.dp))
                        // Statut de suivi rapide (lecture bibliothèque)
                        if (state.inLibrary) {
                            MetaPill("${dev.endlesssea.app.ui.details.watchStatusLabel(state.libraryStatus)}")
                        }
                    }
                }
            }

            if (state.loading) {
                item {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        dev.endlesssea.app.ui.components.EsLoadingIndicator()
                    }
                }
            } else if (state.error != null && state.details == null) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(dev.endlesssea.app.i18n.t(":("), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(state.error ?: "Erreur", color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.load() }) { Text(dev.endlesssea.app.i18n.t("Réessayer")) }
                    }
                }
            } else {
                // ---- Actions capsule
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Ajouter / retirer de la liste (pilule accent)
                        Surface(
                            onClick = { viewModel.toggleLibrary(state.details?.type?.name ?: "ANIME") },
                            shape = RoundedCornerShape(28.dp),
                            color = if (state.inLibrary) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    if (state.inLibrary) Icons.Filled.Check else Icons.Filled.Add,
                                    if (state.inLibrary) "Dans ma liste" else "Ajouter à ma liste",
                                    Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showMetadata = true }) {
                            Icon(Icons.Filled.Info, "Métadonnées", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { showTracking = true }) {
                            Icon(Icons.Filled.Bookmark, "Suivi", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.toggleFavorite() }) {
                            Icon(
                                if (state.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                "Favori", tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // ---- Menu ⋮ : navigateur / partager / télécharger l'affiche
                        Box {
                            var moreMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { moreMenu = true }) {
                                Icon(Icons.Filled.MoreVert, "Plus d'actions")
                            }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                if (!viewModel.isLocal && mediaId.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t("Partager la fiche")) },
                                        onClick = {
                                            moreMenu = false
                                            shareDraft = shareDraftText(state.details?.title ?: "EndlessSea", mediaId, state.details?.url)
                                        },
                                    )
                                }
                                if (!viewModel.isLocal) {
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t("Serveurs"), maxLines = 1, softWrap = false) },
                                        onClick = { moreMenu = false; serverOrderDialog = true },
                                    )
                                }
                                if (viewModel.isLocal) {
                                    DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Modifier les métadonnées / l'affiche")) },
                                        onClick = { moreMenu = false; localTool = "metadata" })
                                    DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Associer à une fiche en ligne")) },
                                        onClick = { moreMenu = false; localTool = "source" })
                                    DropdownMenuItem(text = { Text(dev.endlesssea.app.i18n.t("Actualiser les fichiers")) },
                                        onClick = { moreMenu = false; viewModel.load() })
                                }
                                state.details?.url?.takeIf { it.startsWith("http") }?.let { url ->
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t("Ouvrir dans le navigateur")) },
                                        onClick = { moreMenu = false; openExternal(context, url) },
                                    )
                                }
                                (state.details?.posterUrl ?: state.details?.bannerUrl)?.let { img ->
                                    val title = state.details?.title ?: "EndlessSea"
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t("Partager l'affiche")) },
                                        onClick = { moreMenu = false; sharePoster(context, title, img) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t("Télécharger l'affiche")) },
                                        onClick = { moreMenu = false; downloadPoster(context, title, img) },
                                    )
                                }
                            }
                        }
                    }
                }

                // ---- Bouton unique Lire/Continuer + Tout télécharger
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        val playTarget = state.episodes.firstOrNull { it.id == state.resumeEpisodeId }
                            ?: state.episodes.firstOrNull()
                        val playLabel = playButtonLabel(state)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (state.resumeEpisodeId != null) viewModel.playResume(onReady = launchPlayer())
                                    else playTarget?.let { viewModel.playEpisode(it, onReady = launchPlayer()) }
                                },
                                enabled = playTarget != null || state.deviceFiles.isNotEmpty(),
                                shape = RoundedCornerShape(28.dp),
                                modifier = Modifier.weight(1.4f).height(52.dp),
                            ) {
                                Icon(Icons.Filled.PlayArrow, null)
                                Spacer(Modifier.width(6.dp))
                                Text(playLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            if (state.episodes.size > 1 && !viewModel.isLocal) {
                                OutlinedButton(
                                    onClick = {
                                        batchSelectionSeed = episodeCatalog.filter(effectiveLang, effectiveSeason).map { it.id }.toSet()
                                        serverOrderDialog = true
                                    },
                                    enabled = !state.batchRunning,
                                    shape = RoundedCornerShape(28.dp),
                                    modifier = Modifier.weight(1f).height(52.dp),
                                ) {
                                    if (state.batchRunning) {
                                        dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(6.dp))
                                    } else {
                                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                    }
                                    Text(dev.endlesssea.app.i18n.t("Tout"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            } else if (viewModel.isLocal && !state.details?.title.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { onSearchRelated(state.details!!.title) },
                                    shape = RoundedCornerShape(28.dp),
                                    modifier = Modifier.weight(1f).height(52.dp),
                                ) {
                                    Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(dev.endlesssea.app.i18n.t("Sources"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                item {
                    DetailsInsightsPanel(
                        viewModel,
                        onPrivatePlay = { viewModel.playPrivate(launchPlayer()) },
                        onSearch = onSearchRelated,
                    )
                }

                // ---- Synopsis repliant
                state.details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(dev.endlesssea.app.i18n.t("Synopsis"), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                synopsis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (synopsisExpanded) 40 else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { synopsisExpanded = !synopsisExpanded },
                            )
                            Row(
                                Modifier.clickable { synopsisExpanded = !synopsisExpanded }.padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (synopsisExpanded) "Réduire" else "Lire la suite",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    if (synopsisExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        }
                    }
                }

                // ---- Genres en pilules
                if (!state.details?.genres.isNullOrEmpty()) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.details?.genres ?: emptyList()) { genre -> MetaPill(genre, accent = true) }
                        }
                    }
                }

                val studios = state.details?.studios?.filter { it.isNotBlank() } ?: emptyList()
                if (studios.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            MetaPill(studios.take(3).joinToString(", "))
                        }
                    }
                }
                item {
                    val trailer = state.details?.trailerUrl ?: extras.trailerUrl
                    val hasExtras = extras.openings.isNotEmpty() || extras.endings.isNotEmpty() || extras.news.isNotEmpty() || extras.themes.isNotEmpty()
                    if (hasExtras || !trailer.isNullOrBlank() || extras.loading) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (hasExtras || extras.loading) {
                                OutlinedButton(onClick = { extrasOpen = true }, modifier = Modifier.weight(1f)) {
                                    Text(dev.endlesssea.app.i18n.t("Génériques"), maxLines = 1, softWrap = false)
                                }
                            }
                            if (!trailer.isNullOrBlank()) {
                                OutlinedButton(onClick = { startExtraPlayer(context, trailer, "Bande-annonce") }, modifier = Modifier.weight(1f)) {
                                    Text(dev.endlesssea.app.i18n.t("Annonce"), maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
                val characters = state.details?.characters ?: emptyList()
                if (characters.isNotEmpty()) {
                    item {
                        TextButton(onClick = { peopleOpen = !peopleOpen }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(if (peopleOpen) "Personnages" else "Personnages", maxLines = 1, softWrap = false)
                        }
                        if (peopleOpen) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(characters) { credit -> CharacterCard(credit) }
                            }
                        }
                    }
                }

                // ---- §suivi (conversation 11) : rattachement + progression


                // ---- Saisons en pilules + épisodes
                if (state.episodes.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                when {
                                    serieEpisodes.isEmpty() && movieEpisodes.isNotEmpty() -> "Film"
                                    movieEpisodes.isNotEmpty() -> "Film & épisodes"
                                    else -> "Épisodes"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${episodesShown.size}/${state.episodes.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(onClick = { offlineOnly = !offlineOnly }) {
                                Icon(
                                    if (offlineOnly) Icons.Filled.Download else Icons.Filled.CloudOff,
                                    "Épisodes hors ligne",
                                    tint = if (offlineOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { episodeSearchOpen = !episodeSearchOpen }) {
                                Icon(Icons.Filled.Search, "Rechercher un titre ou un numéro")
                            }
                            IconButton(onClick = { seasonListOpen = true }) {
                                Icon(Icons.Filled.ViewList, "Tout voir dans cette saison")
                            }
                        }
                        if (episodeSelectionMode) {
                            val visibleIds = episodesShown.mapTo(hashSetOf()) { it.id }
                            val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedEpisodeIds }
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${selectedEpisodes.size} sélectionné(s)", Modifier.weight(1f))
                                    TextButton(onClick = {
                                        selectedEpisodeIds = if (allVisibleSelected) {
                                            selectedEpisodeIds - visibleIds
                                        } else {
                                            selectedEpisodeIds + visibleIds
                                        }
                                    }) { Text(if (allVisibleSelected) "Désélectionner tout" else "Tout sélectionner") }
                                }
                                Text(
                                    dev.endlesssea.app.i18n.t("Choisis deux épisodes éloignés, puis Remplir l'intervalle. Les actions restent en bas."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (episodeSearchOpen) {
                            androidx.compose.material3.OutlinedTextField(
                                value = episodeQuery,
                                onValueChange = { episodeQuery = it },
                                singleLine = true,
                                label = { Text(dev.endlesssea.app.i18n.t("Rechercher un titre ou un numéro d'épisode")) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            )
                        }
                        if (episodesShown.isEmpty()) Text(dev.endlesssea.app.i18n.t("Aucun épisode pour ces filtres."), modifier = Modifier.padding(16.dp))
                        if (!mediaIsMovie && seasons.size > 1) {
                            val seasonMeta = state.details?.seasons.orEmpty().associateBy { it.number }
                            val thumbs = episodeCatalog.slots.groupBy { it.displaySeason }.mapValues { (_, slots) ->
                                slots.firstNotNullOfOrNull { it.episode.thumbnailUrl }
                            }
                            val titlePoster = state.details?.posterUrl
                            SeasonPosterRow(
                                seasons = seasons,
                                selected = effectiveSeason,
                                showAll = seasons.size > 1,
                                titleOf = { number ->
                                    val raw = episodeCatalog.slots.firstOrNull { it.displaySeason == number }?.rawSeason
                                    seasonDisplayTitle(number, raw?.let { seasonMeta[it]?.name } ?: seasonMeta[number]?.name, raw?.let { seasonMeta[it]?.arcName })
                                },
                                posterOf = { number ->
                                    val raw = episodeCatalog.slots.firstOrNull { it.displaySeason == number }?.rawSeason
                                    seasonPoster(raw?.let { seasonMeta[it]?.posterUrl } ?: number?.let { seasonMeta[it]?.posterUrl }, number?.let { thumbs[it] }, titlePoster)
                                },
                                onSelect = { next ->
                                    seasonChosen = true
                                    selectedSeason = next
                                    val langs = episodeCatalog.sectionChipsFor(next)
                                    if (langs.size < 2) selectedLang = null
                                    else if (selectedLang != null && langs.none { it.first == selectedLang }) {
                                        selectedLang = langs.first().first
                                        langChosen = false
                                    }
                                },
                            )
                        }
                        if (seasonLangs.size > 1) {
                            DubSectionRow(seasonLangs, effectiveLang) {
                                langChosen = true
                                selectedLang = it
                            }
                        }
                    }
                    if (movieEpisodes.isNotEmpty()) {
                        item {
                            Text(
                                dev.endlesssea.app.i18n.t("Film"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                        items(movieEpisodes, key = { "movie-" + it.id }) { episode ->
                            val deviceFile = viewModel.downloadedFor(episode.id)
                            val isLocalMatched = viewModel.isLocal || (deviceFile != null && !deviceFile.managedDownload)
                            EpisodeRowAnymex(
                                episode = episode,
                                loading = state.linksLoadingEpisode == episode.id,
                                onPlay = { viewModel.openEpisode(episode, launchPlayer()) { playSheetEpisode = episode } },
                                downloaded = deviceFile?.managedDownload == true,
                                watched = episode.id in watchedIds,
                                localVideo = isLocalMatched,
                                localThumbUri = deviceFile?.targetUri,
                                canDownload = !viewModel.isLocal,
                                localVideoBytes = deviceFile?.sizeBytes ?: 0L,
                                onEdit = if (viewModel.isLocal) ({ localTool = "episode:${episode.id}" }) else null,
                                onDownload = {
                                    if (deviceFile != null && deviceFile.managedDownload) deleteCandidate = deviceFile
                                    else if (!viewModel.isLocal) downloadSheetEpisode = episode
                                },
                                isMovie = true,
                                mediaTitle = state.details?.title,
                                selectionMode = episodeSelectionMode,
                                selected = episode.id in selectedEpisodeIds,
                                onSelectionToggle = { selectedEpisodeIds = selectionAfterTap((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds, episode.id) },
                                onLongSelect = {
                                    episodeSelectionMode = true
                                    selectedEpisodeIds = selectedEpisodeIds + episode.id
                                },
                            )
                        }
                    }
                    if (serieEpisodes.isNotEmpty() && movieEpisodes.isNotEmpty()) {
                        item {
                            Text(
                                dev.endlesssea.app.i18n.t("Série"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                    items(serieEpisodes, key = { it.id }) { episode ->
                        val deviceFile = viewModel.downloadedFor(episode.id)
                        val isLocalMatched = viewModel.isLocal || (deviceFile != null && !deviceFile.managedDownload)
                        EpisodeRowAnymex(
                            episode = episode,
                            loading = state.linksLoadingEpisode == episode.id,
                            onPlay = { viewModel.openEpisode(episode, launchPlayer()) { playSheetEpisode = episode } },
                            downloaded = deviceFile?.managedDownload == true,
                            watched = episode.id in watchedIds,
                            localVideo = isLocalMatched,
                            localThumbUri = deviceFile?.targetUri,
                            canDownload = !viewModel.isLocal,
                            localVideoBytes = deviceFile?.sizeBytes ?: 0L,
                            onEdit = if (viewModel.isLocal) ({ localTool = "episode:${episode.id}" }) else null,
                            onDownload = {
                                if (deviceFile != null && deviceFile.managedDownload) deleteCandidate = deviceFile
                                else if (!viewModel.isLocal) downloadSheetEpisode = episode
                            },
                            selectionMode = episodeSelectionMode,
                            selected = episode.id in selectedEpisodeIds,
                            onSelectionToggle = { selectedEpisodeIds = selectionAfterTap((movieEpisodes + serieEpisodes).map { it.id }, selectedEpisodeIds, episode.id) },
                            onLongSelect = {
                                episodeSelectionMode = true
                                selectedEpisodeIds = selectedEpisodeIds + episode.id
                            },
                            sectionLabel = listOfNotNull(episodeCatalog.labelFor(episode.id), episode.number.takeIf { it.isFinite() }?.toInt()?.let { dev.endlesssea.app.filler.fillerLabel(filler[it]) }).joinToString(" · ").ifBlank { null },
                        )
                    }
                }

                // ---- §hors-ligne : « Sur l'appareil » — fichiers téléchargés de cette fiche
                if (state.deviceFiles.any { f -> state.episodes.none { it.id == f.episodeId } }) {
                    item {
                        Text(
                            dev.endlesssea.app.i18n.t("Sur l'appareil"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    items(state.deviceFiles.filter { f -> state.episodes.none { it.id == f.episodeId } }, key = { "dev_" + it.id }) { f ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            cornerRadius = 14.dp,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 12.dp, vertical = 10.dp,
                            ),
                        ) {
                            Row(
                                Modifier.combinedClickable(
                                    onClick = { viewModel.playDeviceFile(f, launchPlayer()) },
                                    // §appui-long : supprimer le téléchargement
                                    onLongClick = { deleteCandidate = f },
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Download, null)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    dev.endlesssea.app.ui.components.ExpandableText(
                                        text = f.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        dialogTitle = "Fichier sur l'appareil",
                                    )
                                    // §emplacement : où le fichier a été rangé
                                    Text(
                                        f.location.ifBlank { "Stockage de l'appareil" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                                androidx.compose.material3.Button(onClick = {
                                    viewModel.playDeviceFile(f, launchPlayer())
                                }) { Text(dev.endlesssea.app.i18n.t("Lire")) }
                            }
                        }
                    }
                }
                if (state.episodes.isEmpty() && state.details != null) {
                    item {
                        Text(
                            dev.endlesssea.app.i18n.t("Cette source ne liste aucun épisode — ouverture du lien direct."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }

                if (!viewModel.isLocal && sourceName.isNotBlank()) {
                    item {
                        TextButton(onClick = { onOpenExtension(viewModel.extensionPackage()) }) {
                            Text(
                                sourceName,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                state.error?.let { err ->
                    item {
                        Text(
                            err, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
        }

        if (episodeSelectionMode) {
            val shownIds = (movieEpisodes + serieEpisodes).map { it.id }
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${selectedEpisodes.size} sélectionné(s)", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { episodeSelectionMode = false; selectedEpisodeIds = emptySet() }) {
                            Icon(Icons.Filled.Close, "Fermer la sélection")
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                selectedEpisodeIds = fillSelectionSpan(shownIds, selectedEpisodeIds)
                            },
                            enabled = selectedEpisodeIds.size >= 2,
                            modifier = Modifier.weight(1f),
                        ) { Text(dev.endlesssea.app.i18n.t("Remplir l'intervalle"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.markEpisodesWatched(selectedEpisodes.mapTo(hashSetOf()) { it.id })
                                selectedEpisodeIds = emptySet()
                                episodeSelectionMode = false
                            },
                            enabled = selectedEpisodes.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text(dev.endlesssea.app.i18n.t("Vus"), maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = {
                                viewModel.unmarkEpisodesWatched(selectedEpisodes.mapTo(hashSetOf()) { it.id })
                                selectedEpisodeIds = emptySet()
                                episodeSelectionMode = false
                            },
                            enabled = selectedEpisodes.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text(dev.endlesssea.app.i18n.t("Non vu"), maxLines = 1, softWrap = false) }
                        OutlinedButton(
                            onClick = {
                                batchSelectionSeed = selectedEpisodes.mapTo(hashSetOf()) { it.id }
                                serverOrderDialog = true
                            },
                            enabled = selectedEpisodes.isNotEmpty() && !viewModel.isLocal && !state.batchRunning,
                            modifier = Modifier.weight(1f),
                        ) { Text(dev.endlesssea.app.i18n.t("Télécharger"), maxLines = 1) }
                        OutlinedButton(
                            onClick = { confirmBulkDelete = true },
                            enabled = selectedDownloadFiles.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text(dev.endlesssea.app.i18n.t("Supprimer"), maxLines = 1) }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (serverOrderDialog || batchSelectDialog) {
        val scanProgress by viewModel.batchScanProgress.collectAsState()
        val storedOrder by viewModel.serverOrder.collectAsState()
        val storedRanks by viewModel.serverRanks.collectAsState()
        DownloadAllSheet(
            sourceName = sourceName,
            movie = mediaIsMovie,
            episodes = state.episodes,
            groups = if (mediaIsMovie) listOf("Film" to state.episodes) else episodeCatalog.downloadGroups(),
            linksByEpisode = state.linksByEpisode,
            loadingEpisodeId = state.linksLoadingEpisode,
            initialSelection = batchSelectionSeed,
            storedOrder = storedOrder,
            storedRanks = storedRanks,
            scanProgress = scanProgress,
            isDownloaded = { id -> viewModel.downloadedFor(id) != null },
            onStartScan = { viewModel.scanBatchServers() },
            onRescan = { viewModel.rescanServers() },
            onCancelScan = { viewModel.cancelBatchScan() },
            onLoadLinks = { episode -> viewModel.loadLinks(episode, force = true) },
            onDismiss = {
                serverOrderDialog = false
                batchSelectDialog = false
                batchSelectionSeed = null
            },
            onConfirm = { picked, order, excluded, ranks, language, quality, redownload ->
                viewModel.saveServerOrder(order)
                viewModel.saveServerRanks(ranks)
                ranks.values.firstOrNull()?.languages?.let(viewModel::saveLanguagePriority)
                viewModel.rememberSources(order)
                serverOrderDialog = false
                batchSelectDialog = false
                batchSelectionSeed = null
                if (picked.isNotEmpty()) {
                    viewModel.enqueueAll(
                        picked,
                        serverPriority = order.filter { it !in excluded },
                        excludedServers = excluded,
                        language = language,
                        quality = quality,
                        redownloadExisting = redownload,
                    )
                }
            },
        )
    }

    if (seasonListOpen) {
        val seasonEpisodes = episodeCatalog.filter(effectiveLang, effectiveSeason)
        ModalBottomSheet(onDismissRequest = { seasonListOpen = false }) {
            Text(
                if (effectiveSeason == null) "Saison" else "Saison $effectiveSeason",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(bottom = 28.dp)) {
                items(seasonEpisodes, key = { it.id }) { episode ->
                    TextButton(
                        onClick = {
                            seasonListOpen = false
                            viewModel.openEpisode(episode, launchPlayer()) { playSheetEpisode = episode }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode",
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
    downloadSheetEpisode?.let { episode ->
        val links = state.linksByEpisode[episode.id] ?: emptyList()
        // §serveurs-visibles : la recherche démarre à l'ouverture de la feuille,
        // et la liste se remplit au fil de l'eau (serveur par serveur).
        LaunchedEffect(episode.id) { viewModel.loadLinks(episode) }
        val downloadSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var downloadQuality by remember(episode.id) { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { downloadSheetEpisode = null }, sheetState = downloadSheetState) {
            Column(Modifier.fillMaxWidth()
                .heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.86f)
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    "Télécharger — ${episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode"}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(
                    onClick = { viewModel.reloadLinks(episode) },
                    enabled = state.linksLoadingEpisode != episode.id,
                ) { Text(if (state.linksLoadingEpisode == episode.id) "Recherche…" else "Relancer", maxLines = 1, softWrap = false) }
                val downloadQualities = links.map { it.quality.label }.filter { it.isNotBlank() && it != "?" }.distinct()
                if (downloadQualities.isNotEmpty()) {
                    Text(dev.endlesssea.app.i18n.t("Qualité"), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = downloadQuality == null, onClick = { downloadQuality = null }, label = { Text(dev.endlesssea.app.i18n.t("Toutes"), maxLines = 1, softWrap = false) })
                        downloadQualities.forEach { label ->
                            FilterChip(selected = downloadQuality == label, onClick = { downloadQuality = label }, label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (links.isEmpty()) {
                    val searching = state.linksLoadingEpisode == episode.id
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (searching) {
                            dev.endlesssea.app.ui.components.EsLoadingIndicator()
                            Spacer(Modifier.height(10.dp))
                            Text(
                                dev.endlesssea.app.i18n.t("Recherche des serveurs…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            // §serveurs-bloques : plus de roue infinie — message clair + relance
                            Text(
                                state.message ?: "Aucun serveur trouvé pour cet épisode",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            androidx.compose.material3.Button(onClick = { viewModel.reloadLinks(episode) }) {
                                Text(dev.endlesssea.app.i18n.t("Relancer la recherche"))
                            }
                        }
                    }
                } else {
                    val grouped = links.filter { downloadQuality == null || it.quality.label == downloadQuality }
                        .groupBy { it.audioLang }.toList()
                        .sortedBy { AudioLang.entries.indexOf(it.first) }
                    val downloadable = links.count {
                        it.streamType == StreamType.DIRECT_FILE || it.streamType == StreamType.HLS ||
                            it.streamType == StreamType.DASH
                    }
                    if (grouped.size > 1) {
                        androidx.compose.material3.Button(
                            onClick = {
                                viewModel.enqueueAllAudio(episode)
                                downloadSheetEpisode = null
                                onDownloadQueued()
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        ) { Text(dev.endlesssea.app.i18n.t("Télécharger toutes les langues audio")) }
                    }
                    if (downloadable == 0) {
                        Text(
                            dev.endlesssea.app.i18n.t("Cette source ne propose que du flux (lecture en ligne uniquement)."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    grouped.forEach { (lang, langLinks) ->
                        Text(
                            audioSection(lang),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                        langLinks.sortedByDescending { it.quality.pixels }.forEach { link ->
                            DownloadRow(
                                link = link,
                                durationMs = episode.durationMs,
                                onEnqueue = {
                                    viewModel.enqueue(episode, link)
                                    downloadSheetEpisode = null
                                    onDownloadQueued()
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
        LaunchedEffect(episode.id) {
            if (state.linksByEpisode[episode.id] == null) viewModel.loadLinks(episode)
        }
    }

    if (showMetadata) {
        ModalBottomSheet(onDismissRequest = { showMetadata = false }) {
            Text(dev.endlesssea.app.i18n.t("Métadonnées"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            val metaLink by viewModel.trackerLink.collectAsState()
            TextButton(onClick = { showMetadata = false; showTracking = true }) {
                Text(
                    if (metaLink == null) "Suivi" else "${metaLink!!.service} · ${trackerProgressLabel(metaLink!!.progress, metaLink!!.totalEpisodes)}",
                    maxLines = 1,
                    softWrap = false,
                )
            }
            MetadataCard(viewModel = viewModel, onOpenAccounts = onOpenTrackers)
            Spacer(Modifier.height(28.dp))
        }
    }
    if (showTracking) {
        ModalBottomSheet(onDismissRequest = { showTracking = false }) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.86f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            ) {
            Text(dev.endlesssea.app.i18n.t("Suivi"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            if (state.inLibrary) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("WISHLIST", "WATCHING", "COMPLETED", "DROPPED").forEach { st ->
                        FilterChip(
                            selected = state.libraryStatus == st,
                            onClick = { viewModel.setLibraryStatus(st) },
                            label = { Text(watchStatusLabel(st)) },
                        )
                    }
                }
            }
            TrackerCard(viewModel = viewModel, onOpenTrackers = onOpenTrackers, startOpen = true)
            }
        }
    }
}

@Composable
private fun TrailerRow(url: String?, loading: Boolean, onPlay: (String) -> Unit, onRetry: () -> Unit, onDownload: (String) -> Unit = {}) {
    val thumb = url?.let { TrailerUrls.thumbnail(it) }
    Surface(
        onClick = { if (url != null) onPlay(url) else if (!loading) onRetry() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 128.dp, height = 72.dp).background(Color.Black), contentAlignment = Alignment.Center) {
                if (thumb != null) {
                    dev.endlesssea.app.SafeAsyncImage(url = thumb, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                when {
                    url != null -> Icon(Icons.Filled.PlayArrow, "Lire la bande-annonce", tint = Color.White)
                    loading -> dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(dev.endlesssea.app.i18n.t("Bande-annonce"), style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        url != null && dev.endlesssea.app.downloads.ExtraFiles.directUrl(url) != null -> "Fichier direct : lecture ou téléchargement"
                        url != null -> "Lecture dans l'application. Pas de fichier direct à télécharger."
                        loading -> "Recherche en cours…"
                        else -> "Aucune trouvée — touchez pour rechercher"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (url != null && dev.endlesssea.app.downloads.ExtraFiles.directUrl(url) != null) {
                    TextButton(onClick = { onDownload(url) }) { Text(dev.endlesssea.app.i18n.t("Télécharger")) }
                }
            }
        }
    }
}

/** Bouton rond semi-transparent façon « vitrail » (rangée flottante de la fiche). */
@Composable
private fun ImmersiveCircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** §progression-immersive : barre de progression ondulée (réf. Anymex). */
@Composable
private fun WavyProgress(progress: Float, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f) return@Canvas
        val mid = h / 2f
        val amp = h * 0.24f
        val cycles = 6f
        fun wave(upto: Float): androidx.compose.ui.graphics.Path {
            val p = androidx.compose.ui.graphics.Path()
            p.moveTo(0f, mid)
            var x = 0f
            val limit = (w * upto.coerceIn(0f, 1f))
            while (x <= limit) {
                val y = mid + amp * kotlin.math.sin((x / w) * cycles * 2f * Math.PI.toFloat())
                p.lineTo(x, y)
                x += 6f
            }
            return p
        }
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 6f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawPath(wave(1f), color = primary.copy(alpha = 0.22f), style = stroke)
        if (progress > 0f) drawPath(wave(progress), color = primary, style = stroke)
    }
}

/** §use-poster-color : couleur moyenne d'une affiche (échantillonnage 48 px, disque réseau Coil). */
private suspend fun extractPosterColor(
    context: android.content.Context,
    url: String?,
): Color? {
    if (url.isNullOrBlank()) return null
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val req = coil.request.ImageRequest.Builder(context)
                .data(url)
                .size(48)
                .allowHardware(false)
                .build()
            val drawable = coil.ImageLoader(context).execute(req).drawable
            val bmp = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching null
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            val step = (bmp.width / 16).coerceAtLeast(1)
            val stepY = (bmp.height / 16).coerceAtLeast(1)
            var x = 0
            while (x < bmp.width) {
                var y = 0
                while (y < bmp.height) {
                    val c = bmp.getPixel(x, y)
                    r += android.graphics.Color.red(c)
                    g += android.graphics.Color.green(c)
                    b += android.graphics.Color.blue(c)
                    n += 1
                    y += stepY
                }
                x += step
            }
            if (n == 0) null else Color(Math.min(255, (r / n).toInt()), Math.min(255, (g / n).toInt()), Math.min(255, (b / n).toInt()))
        }.getOrNull()
    }
}

private fun mediaStatusLabel(name: String) = when (name) {
    "ONGOING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "UPCOMING" -> "À venir"
    "HIATUS" -> "Pause"
    "CANCELLED" -> "Arrêté"
    else -> name
}

private fun playButtonLabel(state: DetailsUiState): String {
    val target = state.episodes.firstOrNull { it.id == state.resumeEpisodeId }
    val french = if (target != null && state.resumeHasProgress && state.resumePositionMs != null) "Continuer" else "Lire"
    return dev.endlesssea.app.i18n.AppText.tr(french)
}

/** Partage un lien EndlessSea qui ouvre directement cette fiche sur Android. */
private fun shareDraftText(title: String, mediaId: String, pageUrl: String?): String {
    val link = mediaShareLink(mediaId)
    val page = pageUrl?.takeIf { it.startsWith("http") }
    return listOfNotNull(title, page, link).joinToString("\n")
}

/** Partage le lien de l'affiche (apps de la fiche de partage Android). */
private fun sharePoster(context: android.content.Context, title: String, url: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, "$title\n$url")
    }
    context.startActivity(android.content.Intent.createChooser(intent, "Partager l'affiche"))
}

/** Enregistre l'affiche via le gestionnaire de téléchargement système (Images/EndlessSea). */
private fun downloadPoster(context: android.content.Context, title: String, url: String) {
    runCatching {
        val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        val clean = title.replace(Regex("[^\\p{L}0-9._-]+"), "_").take(60)
        val req = android.app.DownloadManager.Request(android.net.Uri.parse(url))
            .setTitle("Affiche — $title")
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, android.os.Environment.DIRECTORY_PICTURES, "EndlessSea/$clean.jpg")
        dm.enqueue(req)
        android.widget.Toast.makeText(context, "Affiche enregistrée dans Android ▸ Images/EndlessSea", android.widget.Toast.LENGTH_LONG).show()
    }.onFailure {
        android.widget.Toast.makeText(context, "Téléchargement de l'affiche impossible", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun playChosenLink(
    context: android.content.Context,
    episode: dev.endlesssea.extensions.api.model.Episode,
    links: List<VideoLink>,
    link: VideoLink,
    viewModel: DetailsViewModel,
    onReady: () -> Unit,
    closeSheet: () -> Unit,
) {
    closeSheet()
    if (dev.endlesssea.app.torrent.ExtensionTorrent.isTorrent(link)) {
        val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, link.url, episode.title.orEmpty())
        android.widget.Toast.makeText(
            context,
            if (ok) "Lien torrent de l'extension envoyé au moteur. Ouvre Téléchargements, puis Torrents, pour lancer la lecture."
            else "Données mobiles désactivées dans Statistiques.",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        return
    }
    val page = link.streamType == dev.endlesssea.extensions.api.model.StreamType.EMBED || TrailerUrls.embed(link.url) != null
    if (page) {
        context.startActivity(Intent(context, TrailerActivity::class.java).putExtra("url", link.url))
    } else {
        viewModel.playEpisode(episode, startIndex = links.indexOf(link).coerceAtLeast(0), pickBest = false, onReady = onReady)
    }
}

private fun openExternal(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
}

@Composable
private fun CharacterCard(credit: dev.endlesssea.extensions.api.model.CharacterCredit) {
    GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                dev.endlesssea.app.SafeAsyncImage(
                    url = credit.imageUrl,
                    contentDescription = credit.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    dev.endlesssea.app.i18n.t(credit.name),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val va = buildString {
                    credit.voiceActor?.let { append("VA : $it") }
                    credit.voiceActorLang?.let { if (isNotEmpty()) append(" ($it)") else append(it) }
                }
                if (va.isNotBlank()) {
                    Text(va, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (credit.role.isNotBlank()) {
                    Text(credit.role, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/**
 * §suivi (conversation 11) — bloc « Suivi » de la fiche : service rattaché,
 * progression, statut, et rattachement manuel par recherche (résultats
 * cliquables avec vignette + année). Sans compte connecté, le bloc propose
 * simplement d'ouvrir l'écran « Comptes & suivi ».
 */
@Composable
private fun TrackerCard(
    viewModel: dev.endlesssea.app.ui.details.DetailsViewModel,
    onOpenTrackers: () -> Unit,
    startOpen: Boolean = false,
) {
    var metadataConfirm by remember { mutableStateOf<Pair<String,String>?>(null) }
    metadataConfirm?.let { (service,id) ->
        AlertDialog(onDismissRequest={metadataConfirm=null}, title={Text(dev.endlesssea.app.i18n.t("Importer les métadonnées ?"))},
            text={Text("Importer titre, affiche, synopsis et genres de la fiche choisie sur $service. Vos titres et affiches personnels restent prioritaires. Cette action ne change ni le tracker choisi ni sa progression.")},
            confirmButton={TextButton(onClick={viewModel.importTrackerMetadata(service,id);metadataConfirm=null}) {Text(dev.endlesssea.app.i18n.t("Importer"))}},
            dismissButton={TextButton(onClick={metadataConfirm=null}) {Text(dev.endlesssea.app.i18n.t("Annuler"))}})
    }
    var changeTracker by remember { mutableStateOf(false) }
    var matchQuery by remember { mutableStateOf("") }
    var seasonTarget by remember { mutableStateOf<dev.endlesssea.app.tracking.TrackerSearchHit?>(null) }
    var seasonNumber by remember { mutableStateOf("1") }
    var seasonLang by remember { mutableStateOf("") }
    val detailsState by viewModel.uiState.collectAsState()
    val seasonMeta = detailsState.details?.seasons.orEmpty().associateBy { it.number }
    val matchCatalog = buildEpisodeCatalog(detailsState.episodes, seasonMeta.mapValues { it.value.name })
    val matchSeasons = matchCatalog.slots.map { it.rawSeason }.distinct().ifEmpty { listOf(null) }
    val matchLabels: Map<Int?, String> = matchSeasons.associateWith { number ->
        if (number == null) "Sans saison" else trackingSeasonName(number, seasonMeta[number]?.name, seasonMeta[number]?.arcName)
    }
    var autoMatch by remember { mutableStateOf(false) }
    var matchSeason by remember(matchSeasons) { mutableStateOf(matchSeasons.firstOrNull()) }
    var selectedMatch by remember { mutableStateOf<dev.endlesssea.app.tracking.TrackerSearchHit?>(null) }
    val link by viewModel.trackerLink.collectAsState()
    val services by viewModel.connectedServices.collectAsState()
    val preferredTracker by viewModel.defaultTrackerService.collectAsState()
    val search by viewModel.trackerSearch.collectAsState()
    val tick by viewModel.trackerTick.collectAsState()
    // tick force la relecture après une action (progression/statut/détachement)
    LaunchedEffect(tick) { changeTracker = false }

    seasonTarget?.let { hit ->
        AlertDialog(
            onDismissRequest = { seasonTarget = null },
            title = { Text(dev.endlesssea.app.i18n.t("Suivre une saison")) },
            text = {
                Column {
                    Text(hit.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = seasonNumber,
                        onValueChange = { seasonNumber = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text(dev.endlesssea.app.i18n.t("Numéro de saison")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val number = seasonNumber.toIntOrNull()
                    val service = search.service
                    if (number != null && number > 0 && service != null) viewModel.followSeason(number, service, hit, seasonLang)
                    seasonTarget = null
                }) { Text(dev.endlesssea.app.i18n.t("Suivre")) }
            },
            dismissButton = { TextButton(onClick = { seasonTarget = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } },
        )
    }
    selectedMatch?.let { hit ->
        AlertDialog(onDismissRequest = { selectedMatch = null },
            title = { Text(dev.endlesssea.app.i18n.t("Confirmer le rattachement")) },
            text = { Column(Modifier.heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.65f).verticalScroll(rememberScrollState())) {
                Text("Lier cette fiche à ${hit.title}" + (hit.year?.let { " ($it)" } ?: "") + " ?")
                if(search.service=="ANILIST") TextButton(onClick={metadataConfirm="ANILIST" to hit.remoteId;selectedMatch=null}) {Text(dev.endlesssea.app.i18n.t("Métadonnées seulement, sans suivi"))}
                dev.endlesssea.app.ui.tracking.EpisodeMatchingControls(autoMatch, matchSeason, matchSeasons, matchLabels) { enabled, season ->
                    autoMatch = enabled; matchSeason = season
                }
            } },
            confirmButton = { TextButton(onClick = { search.service?.let { viewModel.linkTracker(it, hit, autoMatch, matchSeason) }; selectedMatch = null }) { Text(dev.endlesssea.app.i18n.t("Confirmer")) } },
            dismissButton = { TextButton(onClick = { selectedMatch = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) } })
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column {
            var suiviOpen by remember { mutableStateOf(startOpen) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(dev.endlesssea.app.i18n.t("Suivi"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { suiviOpen = !suiviOpen }) {
                    Icon(if (suiviOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (suiviOpen) "Réduire" else "Ouvrir")
                }
            }
            if (!suiviOpen && link != null) {
                Text(trackerProgressLabel(link!!.progress, link!!.totalEpisodes), style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            }
            if (!suiviOpen && services.isNotEmpty()) {
                TextButton(onClick = {
                    suiviOpen = true
                    changeTracker = link != null
                    if (link != null) viewModel.searchTracker(link!!.service, link!!.title)
                }) { Text(dev.endlesssea.app.i18n.t(if (link == null) "Ajouter manuellement" else "Ce n'est pas le bon titre")) }
            }
            if (suiviOpen) {
            if (changeTracker) TextButton(onClick = { changeTracker = false }) { Text(dev.endlesssea.app.i18n.t("Annuler le changement")) }
            Spacer(Modifier.height(4.dp))

            when {
                link != null && !changeTracker -> {
                    val l = link!!
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                l.title.ifBlank { l.remoteId },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                trackerProgressLabel(l.progress, l.totalEpisodes) +
                                    if (l.pendingSync) " · …" else "",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { viewModel.markNextWatched() }) {
                            Icon(Icons.Filled.Add, "+1")
                        }
                        var statusMenu by remember { mutableStateOf(false) }
                        val statuses = listOf("PLANNING" to "À voir", "WATCHING" to "En cours", "PAUSED" to "En pause", "COMPLETED" to "Terminé", "DROPPED" to "Abandonné")
                            .let { if (l.service == "ANILIST") it + ("REPEATING" to "Revoir") else it }
                        Box {
                            TextButton(onClick = { statusMenu = true }) {
                                Text(dev.endlesssea.app.i18n.t(statuses.firstOrNull { it.first == l.status }?.second ?: "Statut"), maxLines = 1, softWrap = false)
                            }
                            DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                                statuses.forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(dev.endlesssea.app.i18n.t(label)) },
                                        onClick = { viewModel.setTrackerStatus(key); statusMenu = false },
                                    )
                                }
                            }
                        }
                    }
                    SeasonEntryList(viewModel, matchCatalog, services, preferredTracker, tick, seasonMeta) { season, lang ->
                        seasonNumber = season.toString()
                        seasonLang = lang
                        val service = l.service
                        val named = trackingSeasonName(season, seasonMeta[season]?.name, seasonMeta[season]?.arcName)
                        val query = if (named.startsWith("Saison ") || named == "Spéciaux") {
                            listOf(detailsState.details?.title, named, lang)
                        } else {
                            listOf(named, lang)
                        }
                        viewModel.searchTracker(service, query.filterNotNull().filter { it.isNotBlank() }.joinToString(" "))
                        changeTracker = true
                    }
                    dev.endlesssea.app.ui.tracking.EpisodeMatchingControls(l.autoMatchEpisodes, l.autoMatchSeason, matchSeasons, matchLabels) { enabled, season ->
                        viewModel.setEpisodeMatching(enabled, season)
                    }
                    dev.endlesssea.app.ui.tracking.TrackerProgressEditor(l.progress, l.totalEpisodes) { viewModel.setTrackerProgress(it) }
                    if(l.service=="ANILIST") TextButton(onClick={metadataConfirm=l.service to l.remoteId}) {Text(dev.endlesssea.app.i18n.t("Importer les métadonnées AniList"))}
                    TextButton(onClick = {
                        changeTracker = true
                        viewModel.searchTracker(l.service, l.title)
                    }) { Text(dev.endlesssea.app.i18n.t("Ce n'est pas le bon titre")) }
                    TextButton(onClick = { viewModel.unlinkTracker() }) { Text(dev.endlesssea.app.i18n.t("Ne plus suivre")) }
                }
                services.isEmpty() -> {
                    Text(
                        dev.endlesssea.app.i18n.t("Connecte AniList, MyAnimeList ou Shikimori pour suivre tes épisodes ") +
                            "(et TMDB pour les affiches et bandes-annonces).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Button(onClick = onOpenTrackers) {
                        Text(dev.endlesssea.app.i18n.t("Ouvrir Comptes & suivi"))
                    }
                }
                else -> {
                    Text(
                        dev.endlesssea.app.i18n.t("Le rattachement automatique est conservé. Tu peux aussi chercher et ajouter le bon titre à la main."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SeasonEntryList(viewModel, matchCatalog, services, preferredTracker, tick, seasonMeta) { season, lang ->
                        seasonNumber = season.toString()
                        seasonLang = lang
                        val service = preferredTracker ?: services.firstOrNull() ?: return@SeasonEntryList
                        val named = trackingSeasonName(season, seasonMeta[season]?.name, seasonMeta[season]?.arcName)
                        val query = if (named.startsWith("Saison ") || named == "Spéciaux") {
                            listOf(detailsState.details?.title, named, lang)
                        } else {
                            listOf(named, lang)
                        }
                        viewModel.searchTracker(service, query.filterNotNull().filter { it.isNotBlank() }.joinToString(" "))
                        changeTracker = true
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        services.sortedBy { if (it == preferredTracker) 0 else 1 }.forEach { id ->
                            androidx.compose.material3.FilterChip(
                                selected = false,
                                onClick = { viewModel.searchTracker(id) },
                                label = {
                                    Text(
                                        dev.endlesssea.app.i18n.t("Chercher sur ") + (dev.endlesssea.app.tracking.TrackerRegistry.LABELS[id] ?: id),
                                        maxLines = 1, softWrap = false,
                                    )
                                },
                            )
                        }
                    }
                    if (search.loading) {
                        Spacer(Modifier.height(8.dp))
                        Text(dev.endlesssea.app.i18n.t("Recherche…"), style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(value = matchQuery, onValueChange = { matchQuery = it },
                        label = { Text(dev.endlesssea.app.i18n.t("Titre à rechercher (vide : titre de la fiche)")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    search.service?.let { service ->
                        TextButton(onClick = { viewModel.searchTracker(service, matchQuery) }) { Text(dev.endlesssea.app.i18n.t("Rechercher")) }
                    }
                    search.hits.forEach { hit ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { selectedMatch = hit }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            hit.posterUrl?.let { url ->
                                dev.endlesssea.app.SafeAsyncImage(
                                    url = url,
                                    contentDescription = null,
                                    modifier = Modifier.padding(end = 10.dp).width(40.dp).height(58.dp),
                                    placeholderModifier = Modifier.padding(end = 10.dp).width(40.dp).height(58.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(dev.endlesssea.app.i18n.t(hit.title), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                Text(
                                    listOfNotNull(hit.year?.toString(), hit.totalEpisodes?.takeIf { it > 0 }?.let { "Ép. $it" })
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { seasonNumber = (matchSeason ?: 1).toString(); seasonLang = ""; seasonTarget = hit }) {
                                Icon(Icons.Filled.BookmarkAdd, "Suivre cette saison")
                            }
                            Text(dev.endlesssea.app.i18n.t("+"), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun SeasonEntryList(
    viewModel: DetailsViewModel,
    catalog: EpisodeCatalogView,
    services: List<String>,
    preferred: String?,
    tick: Int,
    seasonMeta: Map<Int, dev.endlesssea.extensions.api.model.Season>,
    onFollow: (Int, String) -> Unit,
) {
    if (services.isEmpty()) return
    val rows = catalog.slots.mapNotNull { slot ->
        val season = slot.displaySeason ?: slot.rawSeason ?: return@mapNotNull null
        season to (slot.language?.id ?: "")
    }.distinct()
    val tracks = remember(tick) { viewModel.seasonTracks() }
    if (rows.isEmpty() && tracks.isEmpty()) return
    Text(
        dev.endlesssea.app.i18n.t("Chaque saison"),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 8.dp),
        maxLines = 1,
        softWrap = false,
    )
    val shown = (rows + tracks.map { it.season to it.lang }).distinct()
    shown.forEach { (season, lang) ->
        val track = tracks.firstOrNull { it.season == season && it.lang == lang }
        val meta = seasonMeta[season]
        val label = buildString {
            append(trackingSeasonName(season, meta?.name, meta?.arcName))
            if (lang.isNotBlank()) append(" ${lang.uppercase()}")
        }
        val seriesTitle = viewModel.uiState.value.details?.title.orEmpty()
        val arc = meta?.arcName?.trim().orEmpty()
        val remote = track?.title?.takeIf { title ->
            title.isNotBlank() &&
                !title.equals(label, true) &&
                !title.equals(seriesTitle, true) &&
                (arc.isBlank() || !title.equals(arc, true))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                if (track != null) {
                    Text(
                        listOfNotNull(remote, "ép. ${track.progress}" + if (track.total > 0) "/${track.total}" else "").joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (track == null) {
                TextButton(onClick = { onFollow(season, lang) }) {
                    Text(dev.endlesssea.app.i18n.t("Suivre"), maxLines = 1, softWrap = false)
                }
            } else {
                IconButton(onClick = { viewModel.unfollowSeason(season, lang) }) {
                    Icon(Icons.Filled.Delete, "Retirer $label")
                }
            }
        }
    }
}

@Composable
private fun MetaPill(text: String, accent: Boolean = false) {
    // §contraste-badges : texte « on… » sur son propre conteneur (le couple
    // primaryContainer/primary était illisible) + liseré léger pour détacher
    // la pastille du fond verre.
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (accent) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            (if (accent) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.28f),
        ),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun SeasonPill(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(dev.endlesssea.app.i18n.t(label), maxLines = 1, softWrap = false) },
        shape = RoundedCornerShape(28.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    )
}

/** Ligne de téléchargement : serveur × qualité, badge lecture seule pour les flux non supportés. */
@Composable
private fun DownloadRow(link: VideoLink, durationMs: Long? = null, onEnqueue: () -> Unit) {
    val kind = dev.endlesssea.core.download.downloadSourceKind(link.streamType.name, link.url)
    val direct = kind == dev.endlesssea.core.download.DownloadSourceKind.DIRECT ||
        kind == dev.endlesssea.core.download.DownloadSourceKind.HLS ||
        kind == dev.endlesssea.core.download.DownloadSourceKind.DASH
    var sizeLabel by androidx.compose.runtime.remember(link) {
        androidx.compose.runtime.mutableStateOf(
            if (kind == dev.endlesssea.core.download.DownloadSourceKind.HLS) "Estimation de la taille…"
            else "Vérification de la taille…",
        )
    }
    androidx.compose.runtime.LaunchedEffect(link) {
        if (!direct) return@LaunchedEffect
        sizeLabel = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            probeSize(link, durationMs) ?: roughSize(link.quality.pixels, durationMs) ?: "Taille non annoncée"
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = direct, onClick = onEnqueue)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${link.server} · ${link.quality.label}",
                style = MaterialTheme.typography.bodyLarge,
                color = if (direct) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val extras = buildList {
                if (direct) add(sizeLabel)
                if (link.subtitles.isNotEmpty()) add("${link.subtitles.size} sous-titres")
                add(
                    when (kind) {
                        dev.endlesssea.core.download.DownloadSourceKind.DIRECT -> "Fichier direct"
                        dev.endlesssea.core.download.DownloadSourceKind.HLS -> "Flux HLS — assemblé par segments"
                        dev.endlesssea.core.download.DownloadSourceKind.DASH -> "Flux DASH — segments assemblés"
                        dev.endlesssea.core.download.DownloadSourceKind.UNSUPPORTED -> "Source non téléchargeable"
                    },
                )
            }.joinToString(" · ")
            Text(
                extras, style = MaterialTheme.typography.bodySmall,
                color = if (direct) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
        if (direct) {
            Icon(Icons.Filled.Download, "Télécharger", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Ligne d'épisode style référence : vignette + badge EP + titre + icône téléchargement. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeRowAnymex(
    episode: Episode,
    loading: Boolean,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    /** §film-et-serie : un film n'a ni saison ni numéro d'épisode à afficher. */
    isMovie: Boolean = false,
    mediaTitle: String? = null,
    downloaded: Boolean = false,
    watched: Boolean = false,
    localVideo: Boolean = false,
    localThumbUri: String? = null,
    canDownload: Boolean = !localVideo,
    localVideoBytes: Long = 0L,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSelectionToggle: (() -> Unit)? = null,
    onLongSelect: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onToggleWatched: (() -> Unit)? = null,
    sectionLabel: String? = null,
) {
    val rowClick: () -> Unit = {
        if (selectionMode) onSelectionToggle?.invoke() else onPlay()
    }
    val rowLongClick: (() -> Unit)? = onLongSelect ?: onEdit
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 118.dp, height = 66.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(onClick = rowClick, onLongClick = rowLongClick),
            ) {
                val remoteThumb = episode.thumbnailUrl?.takeIf {
                    it.startsWith("http://") || it.startsWith("https://")
                }
                if (remoteThumb != null) {
                    dev.endlesssea.app.SafeAsyncImage(
                        url = remoteThumb,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else if (localVideo) {
                    dev.endlesssea.app.ui.local.LocalVideoThumbnail(localThumbUri ?: episode.id, localVideoBytes, Modifier.fillMaxSize())
                } else if (episode.thumbnailUrl != null) {
                    dev.endlesssea.app.SafeAsyncImage(
                        url = episode.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
                }
                if (watched) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
                ) {
                    Text(
                        if (episode.number.isFinite()) "EP ${episode.number.toString().removeSuffix(".0")}" else "Fichier",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                if (watched) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp),
                    ) {
                        Icon(Icons.Filled.Check, dev.endlesssea.app.i18n.t("Vu"), tint = Color.White, modifier = Modifier.padding(3.dp))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f).combinedClickable(
                    onClick = rowClick,
                    onLongClick = rowLongClick,
                ),
            ) {
                dev.endlesssea.app.ui.components.ExpandableText(
                    text = when {
                        isMovie -> episode.title?.takeIf { it.isNotBlank() } ?: mediaTitle ?: "Film"
                        else -> episode.title ?: episode.number.takeIf { it.isFinite() }?.toInt()?.let { "Épisode $it" } ?: "Épisode"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    // §textes-longs : 1 ligne — les longs titres ne remplissent plus
                    // l'écran verticalement ; tap = titre entier en dialogue.
                    maxLines = 1,
                    dialogTitle = "Titre de l'épisode",
                )
                val meta = buildList {
                    if (watched) add(dev.endlesssea.app.i18n.t("Vu"))
                    if (downloaded) add(dev.endlesssea.app.i18n.t("Téléchargé"))
                    else if (localVideo) add(dev.endlesssea.app.i18n.t("Local"))
                    sectionLabel?.let { add(it) } ?: if (isMovie) add("Film") else episode.season?.let { add("Saison $it") }
                    episode.durationMs?.let { add("${it / 60_000} min") }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            if (selectionMode) {
                androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { onSelectionToggle?.invoke() })
            } else {
                if (onEdit != null) IconButton(onClick = onEdit) { Icon(Icons.Filled.MoreVert, "Modifier cet épisode") }
                if (loading) {
                    dev.endlesssea.app.ui.components.EsLoadingIndicator(Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp)
                } else if (downloaded || canDownload) {
                    IconButton(onClick = onDownload) {
                        Icon(if (downloaded) Icons.Filled.Delete else Icons.Filled.Download, if (downloaded) "Supprimer le fichier hors ligne" else "Télécharger l'épisode", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}


private val sizeProbeGate = kotlinx.coroutines.sync.Semaphore(4)
private val hlsSizeEstimator by lazy {
    dev.endlesssea.downloader.hls.HlsSizeEstimator(dev.endlesssea.core.net.HttpClients.baseBuilder().build())
}

private fun videoSizeLabel(bytes: Long): String {
    val mo = bytes / 1_048_576.0
    return if (mo >= 1024) "%.2f Go".format(mo / 1024) else "%.0f Mo".format(mo)
}

/** Direct server declaration or a duration-weighted sample of the actual HLS rendition. */
private fun roughSize(pixels: Int, durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    val mbps = when {
        pixels >= 2000 -> 16.0
        pixels >= 1400 -> 10.0
        pixels >= 1000 -> 6.0
        pixels >= 700 -> 3.0
        pixels >= 400 -> 1.5
        pixels > 0 -> 0.8
        else -> 2.5
    }
    val bytes = (mbps * 125_000.0 * (durationMs / 1000.0)).toLong()
    return "≈ ${videoSizeLabel(bytes)} selon la qualité"
}

private suspend fun probeSize(link: dev.endlesssea.extensions.api.model.VideoLink, durationMs: Long? = null): String? = sizeProbeGate.withPermit {
    when (dev.endlesssea.core.download.downloadSourceKind(link.streamType.name, link.url)) {
        dev.endlesssea.core.download.DownloadSourceKind.DIRECT -> {
            val bytes = dev.endlesssea.core.net.EsNet.contentLength(link.url, link.headers) ?: return@withPermit null
            "${videoSizeLabel(bytes)} annoncés par le serveur"
        }
        dev.endlesssea.core.download.DownloadSourceKind.HLS -> {
            val estimate = hlsSizeEstimator.estimate(link.url, link.headers, link.quality.pixels) ?: return@withPermit null
            if (estimate.measuredAll) "${videoSizeLabel(estimate.bytes)} annoncés (tous les segments)"
            else buildString {
                append("≈ ${videoSizeLabel(estimate.bytes)} estimés")
                if (estimate.indicativeHighBytes.toDouble() - estimate.indicativeLowBytes > estimate.bytes * 0.1) {
                    append(" · plage indicative ${videoSizeLabel(estimate.indicativeLowBytes)}–${videoSizeLabel(estimate.indicativeHighBytes)}")
                }
                append(" · ${estimate.sampledSegments}/${estimate.totalSegments} segments analysés")
            }
        }
        dev.endlesssea.core.download.DownloadSourceKind.DASH -> {
            val xml = runCatching {
                dev.endlesssea.core.net.HttpClients.baseBuilder().build().newCall(
                    okhttp3.Request.Builder().url(link.url).header("Accept", "application/dash+xml").build(),
                ).execute().use { if (it.isSuccessful) it.body?.string()?.take(180_000) else null }
            }.getOrNull().orEmpty()
            val bandwidth = Regex("bandwidth=\"(\\d+)\"").findAll(xml).mapNotNull { it.groupValues[1].toLongOrNull() }.maxOrNull()
            val duration = durationMs ?: Regex("mediaPresentationDuration=\"PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:\\.\\d+)?)S)?\"").find(xml)?.let { match ->
                val h = match.groupValues[1].toLongOrNull() ?: 0L
                val m = match.groupValues[2].toLongOrNull() ?: 0L
                val s = match.groupValues[3].toDoubleOrNull() ?: 0.0
                ((h * 3600 + m * 60) * 1000 + (s * 1000).toLong())
            }
            if (bandwidth != null && duration != null && duration > 0L) {
                "≈ ${videoSizeLabel(bandwidth / 8 * duration / 1000)} selon le manifeste"
            } else null
        }
        else -> null
    }
}
