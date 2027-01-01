@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player


import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun PlayerSubtitlesSheet(
    viewModel: PlayerViewModel,
    onOpenSubtitleStyle: () -> Unit,
    onExportSidecar: (SubtitleTrack, Map<String, String>) -> Unit,
    onOpenQuickSync: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsState()
    val extra = viewModel.extra
    val subtitleTracks by viewModel.engine.availableSubtitles.collectAsState()
    val secondarySubTrack by viewModel.secondarySubtitleTrack.collectAsState()
    val secondarySubError by viewModel.secondarySubtitleError.collectAsState()
    val activeSubTrack by viewModel.activeSubtitle.collectAsState()
    val activeTrack = activeSubTrack
    val secondaryTrack = secondarySubTrack
    val activeTrackIndex = subtitleTracks.indexOf(activeTrack)
    val secondaryTrackIndex = subtitleTracks.indexOf(secondaryTrack)
    var visibleTrackCount by remember(
        subtitleTracks.size,
        activeTrackIndex,
        secondaryTrackIndex,
    ) {
        mutableIntStateOf(
            maxOf(12, activeTrackIndex + 1, secondaryTrackIndex + 1)
                .coerceAtMost(subtitleTracks.size),
        )
    }
    var visibleTranslationCount by remember(subtitleTracks.size) {
        mutableIntStateOf(minOf(12, subtitleTracks.size))
    }
    val secondaryDelay by viewModel.secondarySubtitleDelayMs.collectAsState()
    val secondaryAtBottom by PlayerUiPrefs.secondarySubAtBottom.collectAsState()
    var autoSyncBusy by remember { mutableStateOf(false) }
    var autoSyncJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var autoSyncOutcome by remember {
        mutableStateOf<dev.endlesssea.player.SubtitleAutoSync.Outcome?>(null)
    }
    // Le résultat mesuré n'est valable que pour les pistes (et la source)
    // mesurées : changer de piste après coup ne doit pas appliquer
    // l'écart d'une autre paire.
    var autoSyncKey by remember { mutableStateOf<String?>(null) }
    var autoSyncGeneration by remember { mutableIntStateOf(0) }
    var searchGeneration by remember { mutableIntStateOf(0) }
    val delayState by viewModel.subtitleDelayMs.collectAsState()
    val osApiKey by extra.openSubtitlesApiKey.collectAsState()
    val includeAi by extra.includeAiSubtitles.collectAsState()
    val translateProvider by extra.subTranslateProvider.collectAsState()
    val translateApiKey by extra.subTranslateApiKey.collectAsState()
    val currentLink = state.links.getOrNull(state.currentLinkIndex)

    var selectedTab by remember { mutableIntStateOf(0) }
    // Identité de l'épisode courant : la recherche, ses résultats et le
    // choix mémorisé sont rattachés à elle (avant, les résultats d'un
    // épisode restaient affichés sur le suivant).
    val activeQueueItem = PlayerLaunchStore.queue.getOrNull(state.playlistIndex)
    val rawTitle = activeQueueItem?.title?.takeIf { it.isNotBlank() } ?: state.title
    val episodeKey = OnlineSubtitleChoiceStore.episodeKey(
        mediaId = activeQueueItem?.mediaId,
        episodeId = activeQueueItem?.episodeId,
        title = rawTitle,
        season = activeQueueItem?.season,
        episode = activeQueueItem?.episodeNumber?.toInt(),
    )
    val initialPlan = remember(episodeKey) {
        OnlineSubtitles.planQuery(
            query = rawTitle,
            langs = "fre,eng,jpn",
            season = activeQueueItem?.season,
            episode = activeQueueItem?.episodeNumber?.toInt(),
            year = null,
            altTitles = emptyList(),
        )
    }
    var subQuery by remember(episodeKey) {
        mutableStateOf(initialPlan.titles.firstOrNull() ?: rawTitle)
    }
    var seasonText by remember(episodeKey) {
        mutableStateOf(initialPlan.season?.toString().orEmpty())
    }
    var episodeText by remember(episodeKey) {
        mutableStateOf(initialPlan.episode?.toString().orEmpty())
    }
    var yearText by remember(episodeKey) {
        mutableStateOf(initialPlan.year?.toString().orEmpty())
    }
    // Champs effacés/modifiés à la main : le ViewModel ne doit pas
    // réinjecter saison/épisode/année de la fiche par-dessus le choix
    // explicite (recherche pack, homonyme d'une autre année…).
    var seasonEpisodeEdited by remember(episodeKey) { mutableStateOf(false) }
    var yearEdited by remember(episodeKey) { mutableStateOf(false) }
    var subLangFilter by remember { mutableStateOf("fre,eng,jpn") }
    var subLoading by remember(episodeKey) { mutableStateOf(false) }
    var outcome by remember(episodeKey) { mutableStateOf<SubtitleSearchOutcome?>(null) }
    var onlineVisibleCount by remember(episodeKey) { mutableIntStateOf(8) }
    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var onlineBusyKey by remember { mutableStateOf<String?>(null) }
    var previewSub by remember { mutableStateOf<OnlineSubtitle?>(null) }
    var previewDownloaded by remember { mutableStateOf<DownloadedOnlineSubtitle?>(null) }
    var recalledChoice by remember(episodeKey) {
        mutableStateOf(OnlineSubtitleChoiceStore.recalled(context, episodeKey))
    }
    var targetTranslateLang by remember { mutableStateOf("fr") }
    var apiKeyDraft by remember(translateApiKey) { mutableStateOf(translateApiKey) }

    val currentEpisodeKey by rememberUpdatedState(episodeKey)

    fun launchSearch(widenLangs: Boolean = false, dropEpisode: Boolean = false) {
        val keyAtStart = episodeKey
        if (subQuery.isBlank()) return
        searchJob?.cancel()
        subLoading = true
        onlineVisibleCount = 8
        val generation = ++searchGeneration
        val year = yearText.toIntOrNull()?.takeIf { it in 1900..2100 }
        searchJob = scope.launch {
            val result = runCatching {
                // Année en paramètre (plus en suffixe « (année) » du titre) :
                // le ViewModel complète ids/année/titres alternatifs depuis
                // la fiche quand les champs n'ont pas été touchés.
                viewModel.searchOnlineSubtitlesDetailed(
                    query = subQuery,
                    langs = if (widenLangs) "all" else subLangFilter,
                    season = seasonText.toIntOrNull()?.takeIf { it > 0 },
                    episode = if (dropEpisode) {
                        null
                    } else {
                        episodeText.toIntOrNull()?.takeIf { it > 0 }
                    },
                    year = year,
                    allowEpisodeFallback = !dropEpisode && !seasonEpisodeEdited,
                    allowYearFallback = !yearEdited,
                )
            }
            if (generation == searchGeneration && keyAtStart == currentEpisodeKey) {
                outcome = result.getOrElse { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    SubtitleSearchOutcome(
                        emptyList(),
                        mapOf("Recherche" to (err.message ?: "erreur réseau")),
                    )
                }
                subLoading = false
            }
        }
    }

    fun downloadForApply(
        sub: OnlineSubtitle,
        onReady: (DownloadedOnlineSubtitle) -> Unit,
    ) {
        if (onlineBusyKey != null) return
        val keyAtStart = episodeKey
        onlineBusyKey = sub.downloadUrl + sub.name
        scope.launch {
            try {
                val downloaded = OnlineSubtitles.downloadDetailed(
                    context = context,
                    sub = sub,
                    keys = OnlineSubtitleKeys(openSubtitlesApiKey = osApiKey),
                    season = seasonText.toIntOrNull()?.takeIf { it > 0 } ?: sub.season,
                    episode = episodeText.toIntOrNull()?.takeIf { it > 0 } ?: sub.episode,
                )
                downloaded.fold(
                    onSuccess = { ready ->
                        if (keyAtStart == currentEpisodeKey) {
                            onReady(ready)
                        } else {
                            viewModel.showBriefToast(
                                "Épisode changé pendant le téléchargement : " +
                                    "sous-titre non appliqué.",
                            )
                        }
                    },
                    onFailure = { err ->
                        viewModel.showBriefToast(
                            err.message ?: "Échec du téléchargement du sous-titre",
                        )
                    },
                )
            } finally {
                onlineBusyKey = null
            }
        }
    }

    fun applyOnline(sub: OnlineSubtitle, downloaded: DownloadedOnlineSubtitle) {
        // Le décalage actuel est conservé par le moteur ; AutoSync et
        // double sous-titre restent utilisables dans l'onglet Pistes.
        viewModel.engine.addExternalSubtitle(
            downloaded.uri,
            "${sub.lang} · ${sub.source}",
        )
        OnlineSubtitleChoiceStore.remember(context, episodeKey, sub)
        recalledChoice = sub
        viewModel.showBriefToast("Sous-titre chargé (${sub.lang} · ${sub.source})")
        previewSub = null
        previewDownloaded = null
        onDismiss()
    }

    fun applyOnlineAsSecondary(
        sub: OnlineSubtitle,
        downloaded: DownloadedOnlineSubtitle,
    ) {
        val fmt = when (downloaded.format.lowercase()) {
            "ass" -> SubtitleFormat.ASS
            "ssa" -> SubtitleFormat.SSA
            "vtt" -> SubtitleFormat.VTT
            else -> SubtitleFormat.SRT
        }
        viewModel.engine.selectSecondarySubtitle(
            SubtitleTrack(
                downloaded.uri,
                sub.langCode.ifBlank { sub.lang },
                "${sub.lang} · ${sub.source}",
                fmt,
            ),
        )
        OnlineSubtitleChoiceStore.remember(context, episodeKey, sub)
        recalledChoice = sub
        viewModel.showBriefToast(
            "Sous-titre secondaire chargé (${sub.lang}) : réglez son délai " +
                "dans Pistes & Synchro.",
        )
        previewSub = null
        previewDownloaded = null
        onDismiss()
    }

    fun withResolvedUrl(sub: OnlineSubtitle, action: (String) -> Unit) {
        scope.launch {
            val url = runCatching {
                OnlineSubtitles.resolveDownloadUrl(sub, osApiKey)
            }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                viewModel.showBriefToast(err.message ?: "Lien indisponible")
                return@launch
            }
            action(url)
        }
    }

    // Un seul geste : ouvrir l'onglet lance la recherche.
    LaunchedEffect(selectedTab, episodeKey) {
        if (selectedTab == 1 && outcome == null && !subLoading &&
            subQuery.isNotBlank()
        ) {
            launchSearch()
        }
    }

    val subFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment.orEmpty().substringAfterLast('/')
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in dev.endlesssea.player.LegacySubtitleFormat.LOCAL_PICKER_EXTENSIONS) {
                viewModel.showBriefToast(
                    "Format non reconnu : .srt, .vtt, .ass, .ssa, .ttml, " +
                        ".sbv, .smi, .sub, .mpl ou .lrc",
                )
            } else {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val attached = viewModel.engine.addExternalSubtitle(
                    uri.toString(), "Sous-titre local",
                )
                viewModel.showBriefToast(
                    if (attached) {
                        viewModel.engine.subtitleNotice.value
                            .ifBlank { "Sous-titre local chargé" }
                    } else {
                        viewModel.engine.subtitleNotice.value
                            .ifBlank { "Sous-titre non chargé" }
                    },
                )
            }
        }
    }

    val max13cOnMenus by dev.endlesssea.app.max13c.Max13cPrefs.materialOnMenus.collectAsState()
    val max13cSheetColors = dev.endlesssea.app.max13c.materialSheetColors(
        dev.endlesssea.app.max13c.LocalPlayerMaterial.current,
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (max13cOnMenus) {
            max13cSheetColors.first
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (max13cOnMenus) {
            max13cSheetColors.second
        } else {
            MaterialTheme.colorScheme.onSurface
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                .padding(bottom = 24.dp),
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                listOf("Pistes & Synchro", "En ligne", "Style & Traduction").forEachIndexed { i, title ->
                    Tab(selected = selectedTab == i, onClick = { selectedTab = i }, text = { Text(title, maxLines = 1, softWrap = false) })
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (selectedTab) {
                    0 -> {
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenSubtitleStyle()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("player_sub_customize_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatSize,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Apparence : taille, couleur et fond")
                        }
                        val clampedSyncMs = dev.endlesssea.player.clampManualSubtitleSyncMs(delayState)
                        var sliderSyncSec by remember(clampedSyncMs) {
                            mutableFloatStateOf(clampedSyncMs / 1000f)
                        }
                        Text(
                            "Synchro manuelle (±5 s) : " +
                                (if (delayState >= 0) "+" else "−") +
                                "%.1f s".format(kotlin.math.abs(delayState) / 1000.0),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (kotlin.math.abs(delayState) > 5_000L) {
                            Text(
                                dev.endlesssea.app.i18n.t(
                                    "Délai actuel hors plage du curseur (±5 s), " +
                                        "posé par AutoSync ou la barre de synchro : " +
                                        "bouger le curseur le ramènera dans la plage.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Slider(
                            value = sliderSyncSec.coerceIn(-5f, 5f),
                            onValueChange = { raw ->
                                sliderSyncSec = ((raw * 10f).roundToInt() / 10f).coerceIn(-5f, 5f)
                            },
                            onValueChangeFinished = {
                                viewModel.setManualSubtitleDelayMs((sliderSyncSec * 1000f).roundToInt().toLong())
                            },
                            valueRange = -5f..5f,
                            modifier = Modifier.fillMaxWidth().testTag("player_sub_sync_slider"),
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(-5_000L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs - 5_000L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 5 s") }
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(-1_000L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs - 1_000L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 1 s") }
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(-500L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs - 500L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 0,5 s") }
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(+500L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs + 500L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("+ 0,5 s") }
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(+1_000L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs + 1_000L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("+ 1 s") }
                            FilledTonalButton(
                                onClick = {
                                    if (kotlin.math.abs(delayState) > 5_000L) {
                                        viewModel.shiftSubtitle(+5_000L)
                                    } else {
                                        viewModel.setManualSubtitleDelayMs(clampedSyncMs + 5_000L)
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("+ 5 s") }
                            TextButton(
                                onClick = { viewModel.resetSubtitleDelay() },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sub_sync_reset"),
                            ) { Text("Recaler (0 s)") }
                        }
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenQuickSync()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("player_sub_open_quick_sync_btn"),
                        ) {
                            Text("Barre flottante de synchro en direct")
                        }
                        FilledTonalButton(
                            onClick = { subFilePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) { Text("Ouvrir un fichier local (srt, ass, vtt, ttml, sbv, smi, sub, mpl, lrc)") }

                        dev.endlesssea.app.max13c.Max13cCueSection(viewModel)
                        SectionLabel("Piste principale")
                        Surface(
                            onClick = { viewModel.engine.selectSubtitle(null); onDismiss() },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Désactivé", modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary)
                        }
                        subtitleTracks.take(visibleTrackCount).forEach { track ->
                            val isActiveTrack = activeTrack != null &&
                                activeTrack.url == track.url &&
                                activeTrack.label == track.label
                            Surface(
                                onClick = { viewModel.engine.selectSubtitle(track); onDismiss() },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActiveTrack) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            track.label.ifBlank { track.lang } +
                                                if (isActiveTrack) " · " + dev.endlesssea.app.i18n.t("Actif") else "",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(track.format.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (track.url.startsWith("http", true)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TextButton(
                                                onClick = {
                                                    viewModel.downloadSubtitleTrackToStorage(
                                                        track,
                                                        subtitleTrackHeaders(
                                                            currentLink?.headers.orEmpty(),
                                                            currentLink?.url,
                                                            track.url,
                                                        ),
                                                    )
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sub_track_download_btn"),
                                            ) {
                                                Icon(Icons.Filled.Download, contentDescription = "Télécharger le sous-titre", modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Télécharger")
                                            }
                                            TextButton(
                                                onClick = {
                                                    onExportSidecar(
                                                        track,
                                                        subtitleTrackHeaders(
                                                            currentLink?.headers.orEmpty(),
                                                            currentLink?.url,
                                                            track.url,
                                                        ),
                                                    )
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                            ) {
                                                Text("Exporter")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (visibleTrackCount < subtitleTracks.size) {
                            TextButton(
                                onClick = {
                                    visibleTrackCount =
                                        (visibleTrackCount + 12).coerceAtMost(subtitleTracks.size)
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("player_sub_tracks_show_more"),
                            ) {
                                Text("Afficher la suite (${subtitleTracks.size - visibleTrackCount})")
                            }
                        }

                        if (subtitleTracks.size > 1) {
                            SectionLabel("Sous-titre secondaire (double piste)")
                            // La piste principale n'est pas proposée en
                            // secondaire (double affichage identique, AutoSync
                            // d'une piste sur elle-même) et les clés sont des
                            // index : deux pistes peuvent partager la même URL.
                            val secondaryChoices = subtitleTracks.take(visibleTrackCount)
                                .withIndex().filter { (_, track) ->
                                activeTrack == null ||
                                    track.url != activeTrack.url ||
                                    track.label != activeTrack.label
                            }
                            val selectedSecondaryId = secondaryChoices.firstOrNull { (_, track) ->
                                secondaryTrack != null &&
                                    track.url == secondaryTrack.url &&
                                    track.label == secondaryTrack.label
                            }?.index?.toString() ?: "none"
                            ChipStrip(
                                listOf("none" to "Aucun") + secondaryChoices.map { (index, track) ->
                                    index.toString() to track.label.ifBlank { track.lang }
                                },
                                selectedSecondaryId,
                                { id ->
                                    val found = id.toIntOrNull()?.let { subtitleTracks.getOrNull(it) }
                                    viewModel.engine.selectSecondarySubtitle(found)
                                },
                            )
                            if (secondaryTrack != null && activeTrack != null &&
                                secondaryTrack.url == activeTrack.url &&
                                secondaryTrack.label == activeTrack.label
                            ) {
                                Text(
                                    dev.endlesssea.app.i18n.t(
                                        "La piste secondaire est la même que la principale : " +
                                            "choisissez-en une autre pour le double sous-titre.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        if (secondaryTrack != null) {
                            // §es-104 : délai et position indépendants du
                            // second sous-titre.
                            SectionLabel("Second sous-titre : délai et position")
                            secondarySubError?.let { message ->
                                Text(
                                    message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Text(
                                dev.endlesssea.app.i18n.t("Délai du second sous-titre") +
                                    " : " + (if (secondaryDelay >= 0) "+" else "−") +
                                    "%.1f s".format(kotlin.math.abs(secondaryDelay) / 1000.0),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            var secondarySliderSec by remember(secondaryDelay) {
                                mutableFloatStateOf((secondaryDelay / 1000f).coerceIn(-10f, 10f))
                            }
                            Slider(
                                value = secondarySliderSec,
                                onValueChange = { secondarySliderSec = it },
                                onValueChangeFinished = {
                                    viewModel.setSecondarySubtitleDelayMs(
                                        (secondarySliderSec * 1000f).roundToInt().toLong(),
                                    )
                                },
                                valueRange = -10f..10f,
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("player_secondary_sub_delay"),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = !secondaryAtBottom,
                                    onClick = { PlayerUiPrefs.setSecondarySubAtBottom(false) },
                                    label = { Text(dev.endlesssea.app.i18n.t("En haut")) },
                                )
                                FilterChip(
                                    selected = secondaryAtBottom,
                                    onClick = { PlayerUiPrefs.setSecondarySubAtBottom(true) },
                                    label = { Text(dev.endlesssea.app.i18n.t("En bas")) },
                                )
                                TextButton(
                                    onClick = { viewModel.setSecondarySubtitleDelayMs(0L) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) { Text(dev.endlesssea.app.i18n.t("Recaler à 0")) }
                            }
                        }

                        // §tranche14-O : profil de sous-titres par série.
                        // Décalage et vitesse agissent immédiatement ;
                        // la langue guide la recherche ci-dessus.
                        activeQueueItem?.mediaId?.takeIf { it.isNotBlank() }?.let { seriesId ->
                            dev.endlesssea.app.ui.plus.SubtitleProfileEditor(
                                mediaId = seriesId,
                                onProfileChanged = { profile ->
                                    viewModel.setManualSubtitleDelayMs(
                                        profile.delayMs.toLong(),
                                    )
                                    PlayerUiPrefs.setSubtitleSpeed(
                                        profile.speedPercent / 100f,
                                    )
                                    if (profile.language.isNotBlank()) {
                                        subLangFilter = profile.language
                                    }
                                },
                            )
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        }

                        // §es-105 : AutoSync local, borné, annulable, écart
                        // affiché avant application. Aucune IA cloud.
                        SectionLabel("AutoSync local des sous-titres")
                        Text(
                            dev.endlesssea.app.i18n.t(
                                "Aligne la piste principale sur la piste secondaire " +
                                    "(ou l'inverse) par corrélation des répliques, " +
                                    "sur l'appareil uniquement. L'écart mesuré est " +
                                    "affiché avant application.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val primary = activeTrack
                        val secondary = secondaryTrack
                        val sameTrack = primary != null && secondary != null &&
                            primary.url == secondary.url && primary.label == secondary.label
                        val currentAutoSyncKey = listOf(
                            state.currentLinkIndex.toString(),
                            primary?.url.orEmpty(), primary?.label.orEmpty(),
                            secondary?.url.orEmpty(), secondary?.label.orEmpty(),
                        ).joinToString("|")
                        if (primary == null || secondary == null || sameTrack) {
                            Text(
                                dev.endlesssea.app.i18n.t(
                                    if (sameTrack) {
                                        "La piste principale et la secondaire sont identiques : " +
                                            "choisissez deux pistes différentes."
                                    } else {
                                        "Choisissez une piste principale et une piste " +
                                            "secondaire externes pour lancer l'alignement."
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = {
                                        autoSyncBusy = true
                                        autoSyncOutcome = null
                                        autoSyncKey = currentAutoSyncKey
                                        val generation = ++autoSyncGeneration
                                        autoSyncJob = scope.launch {
                                            val outcome = viewModel.autoSyncSubtitles(
                                                reference = secondary,
                                                target = primary,
                                            )
                                            // Un lancement annulé/remplacé ne doit
                                            // pas réafficher son résultat.
                                            if (generation == autoSyncGeneration) {
                                                autoSyncOutcome = outcome
                                                autoSyncBusy = false
                                            }
                                        }
                                    },
                                    enabled = !autoSyncBusy,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        .testTag("player_autosync_btn"),
                                ) {
                                    Text(
                                        if (autoSyncBusy) {
                                            dev.endlesssea.app.i18n.t("Alignement en cours…")
                                        } else {
                                            dev.endlesssea.app.i18n.t("Aligner la piste principale")
                                        },
                                    )
                                }
                                if (autoSyncBusy) {
                                    OutlinedButton(
                                        onClick = {
                                            autoSyncGeneration++
                                            autoSyncJob?.cancel()
                                            autoSyncBusy = false
                                            autoSyncOutcome = null
                                            autoSyncKey = null
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
                                }
                            }
                            when (
                                val outcome = autoSyncOutcome
                                    ?.takeIf { autoSyncKey == currentAutoSyncKey }
                            ) {
                                is dev.endlesssea.player.SubtitleAutoSync.Outcome.Refused ->
                                    Text(
                                        outcome.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                is dev.endlesssea.player.SubtitleAutoSync.Outcome.Aligned -> {
                                    val r = outcome.result
                                    Text(
                                        dev.endlesssea.app.i18n.t("Écart mesuré") + " : " +
                                            (if (r.shiftMs >= 0) "+" else "−") +
                                            "%.1f s".format(
                                                kotlin.math.abs(r.shiftMs) / 1000.0,
                                            ) + " · " +
                                            dev.endlesssea.app.i18n.t("confiance") +
                                            " ${(r.confidence * 100).toInt()} %" +
                                            if (r.textAnchors > 0) {
                                                " · ${r.textAnchors} " +
                                                    dev.endlesssea.app.i18n.t("répliques concordantes")
                                            } else {
                                                ""
                                            },
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    if (!r.withinPlayerDelayRange) {
                                        Text(
                                            dev.endlesssea.app.i18n.t(
                                                "Écart supérieur au délai réglable (±30 s) : " +
                                                    "application impossible, pistes probablement " +
                                                    "d'un autre épisode.",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                onClick = {
                                                    // Cible absolue via le décalage
                                                    // cumulatif (±30 s) : le chemin
                                                    // manuel borne à ±5 s et
                                                    // tronquait en silence un écart
                                                    // de 12 s en 5 s, toast compris.
                                                    viewModel.shiftSubtitle(
                                                        r.delayToApplyMs - delayState,
                                                    )
                                                    autoSyncOutcome = null
                                                    autoSyncKey = null
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                    .testTag("player_autosync_apply"),
                                            ) { Text(dev.endlesssea.app.i18n.t("Appliquer")) }
                                            OutlinedButton(
                                                onClick = { autoSyncOutcome = null },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                            ) { Text(dev.endlesssea.app.i18n.t("Ignorer")) }
                                        }
                                    }
                                }
                                null -> Unit
                            }
                        }
                    }

                    1 -> {
                        Text(
                            dev.endlesssea.app.i18n.t(
                                "Recherche automatique sur tous les fournisseurs " +
                                    "disponibles, résultats classés : épisode exact " +
                                    "d'abord, puis vos langues dans l'ordre. " +
                                    "Un tap sur Appliquer suffit.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        recalledChoice?.let { recalled ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        "Dernier sous-titre choisi pour cet épisode : " +
                                            "${recalled.lang} · ${recalled.source}",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        recalled.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                downloadForApply(recalled) { downloaded ->
                                                    applyOnline(recalled, downloaded)
                                                }
                                            },
                                            enabled = onlineBusyKey == null,
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) { Text("Réappliquer") }
                                        TextButton(
                                            onClick = {
                                                OnlineSubtitleChoiceStore.forget(
                                                    context, episodeKey,
                                                )
                                                recalledChoice = null
                                            },
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                        ) { Text("Oublier") }
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = subQuery,
                            onValueChange = { subQuery = it; outcome = null },
                            label = { Text("Titre (série ou film)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = seasonText,
                                onValueChange = {
                                    seasonText = it.filter { c -> c.isDigit() }.take(2)
                                    seasonEpisodeEdited = true
                                    outcome = null
                                },
                                label = { Text("Saison") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = episodeText,
                                onValueChange = {
                                    episodeText = it.filter { c -> c.isDigit() }.take(4)
                                    seasonEpisodeEdited = true
                                    outcome = null
                                },
                                label = { Text("Épisode") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = yearText,
                                onValueChange = {
                                    yearText = it.filter { c -> c.isDigit() }.take(4)
                                    yearEdited = true
                                    outcome = null
                                },
                                label = { Text("Année") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ChipStrip(
                            listOf(
                                "fre,eng,jpn" to "FR + EN + JP",
                                "fre,eng" to "FR + EN",
                                "fre" to "FR seulement",
                                "eng" to "EN seulement",
                                "all" to "Toutes",
                            ),
                            subLangFilter,
                            { subLangFilter = it; outcome = null },
                        )
                        ToggleRow(
                            "Inclure sous-titres traduits IA",
                            "Sinon, les traductions automatiques sont écartées",
                            includeAi,
                            onChange = extra::setIncludeAiSubtitles,
                        )
                        if (delayState != 0L) {
                            Text(
                                "Décalage actuel " +
                                    (if (delayState >= 0) "+" else "−") +
                                    "%.1f s conservé à l'application ; ".format(
                                        kotlin.math.abs(delayState) / 1000.0,
                                    ) +
                                    "ajustez-le ensuite dans Pistes & Synchro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { launchSearch() },
                                enabled = !subLoading && subQuery.isNotBlank(),
                                modifier = Modifier.weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text(
                                    if (subLoading) {
                                        "Recherche en cours…"
                                    } else {
                                        "Rechercher"
                                    },
                                )
                            }
                            if (subLoading) {
                                OutlinedButton(
                                    onClick = {
                                        searchGeneration++
                                        searchJob?.cancel()
                                        subLoading = false
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                ) { Text("Annuler") }
                            }
                        }
                        if (subLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(Modifier.size(18.dp))
                                Text(
                                    "Interrogation des fournisseurs en parallèle…",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        outcome?.let { res ->
                            if (res.querySummary.isNotBlank()) {
                                Text(
                                    res.querySummary,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (res.providerStatuses.isNotEmpty()) {
                                val withResults = res.providerStatuses
                                    .filter { it.state == ProviderState.RESULTS }
                                if (withResults.isNotEmpty()) {
                                    Text(
                                        withResults.joinToString(" · ") {
                                            "${it.provider} : ${it.count}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                res.providerStatuses
                                    .filter { it.state != ProviderState.RESULTS }
                                    .forEach { status ->
                                        Text(
                                            "${status.provider} : ${status.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (status.state == ProviderState.ERROR) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                if (res.results.size < 6 && res.providerStatuses.any {
                                        it.state == ProviderState.NO_KEY
                                    }
                                ) {
                                    Text(
                                        dev.endlesssea.app.i18n.t(
                                            "Sans clé, seuls OpenSubtitles (titre) et " +
                                                "OpenSubtitles v3 peuvent répondre. " +
                                                "Ajouter une clé gratuite (Paramètres → " +
                                                "Clés API sous-titres & traducteur) " +
                                                "débloque les autres fournisseurs.",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (res.results.isEmpty()) {
                                Text(
                                    "Aucun sous-titre trouvé, même en élargissant. " +
                                        "Essayez un titre plus court ou en anglais, " +
                                        "ou élargissez ci-dessous.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            subLangFilter = "all"
                                            launchSearch(widenLangs = true)
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) { Text("Toutes les langues") }
                                    FilledTonalButton(
                                        onClick = { launchSearch(dropEpisode = true) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) { Text("Sans l'épisode (pack)") }
                                }
                            } else {
                                Text(
                                    "${res.results.size} résultat(s), du plus pertinent " +
                                        "au moins pertinent.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                res.results.take(onlineVisibleCount).forEachIndexed { index, sub ->
                                    val busy = onlineBusyKey == sub.downloadUrl + sub.name
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (index == 0) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                (if (index == 0) "Meilleur choix · " else "") +
                                                    "${sub.lang} · ${sub.match.labelFr}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                sub.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                buildString {
                                                    append(sub.source)
                                                    append(" · ")
                                                    append(sub.format.uppercase())
                                                    sub.downloadCount?.let {
                                                        append(" · $it téléchargements")
                                                    }
                                                    if (sub.hearingImpaired) {
                                                        append(" · malentendants")
                                                    }
                                                    if (sub.isAiTranslated) append(" · IA")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Row(
                                                Modifier.horizontalScroll(
                                                    rememberScrollState(),
                                                ),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Button(
                                                    onClick = {
                                                        downloadForApply(sub) { downloaded ->
                                                            applyOnline(sub, downloaded)
                                                        }
                                                    },
                                                    enabled = onlineBusyKey == null,
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("player_sub_apply_btn"),
                                                ) {
                                                    Text(
                                                        if (busy) {
                                                            "Téléchargement…"
                                                        } else {
                                                            "Appliquer"
                                                        },
                                                    )
                                                }
                                                FilledTonalButton(
                                                    onClick = {
                                                        downloadForApply(sub) { downloaded ->
                                                            previewSub = sub
                                                            previewDownloaded = downloaded
                                                        }
                                                    },
                                                    enabled = onlineBusyKey == null,
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("player_sub_preview_btn"),
                                                ) { Text("Aperçu") }
                                                TextButton(
                                                    onClick = {
                                                        viewModel.downloadOnlineSubtitleToStorage(
                                                            sub, attachAfter = false,
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("player_sub_download_btn"),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Download,
                                                        contentDescription =
                                                            "Télécharger le sous-titre",
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Enregistrer")
                                                }
                                                TextButton(
                                                    onClick = {
                                                        withResolvedUrl(sub) { url ->
                                                            val fmt = runCatching {
                                                                SubtitleFormat.valueOf(
                                                                    sub.format.uppercase(),
                                                                )
                                                            }.getOrDefault(SubtitleFormat.SRT)
                                                            onExportSidecar(
                                                                SubtitleTrack(
                                                                    url, sub.lang, sub.name, fmt,
                                                                ),
                                                                emptyMap(),
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp),
                                                ) { Text("Exporter") }
                                                TextButton(
                                                    onClick = {
                                                        withResolvedUrl(sub) { url ->
                                                            viewModel.translateAndAttachSubtitle(
                                                                url, sub.name,
                                                                targetTranslateLang,
                                                            )
                                                            onDismiss()
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp),
                                                ) {
                                                    Text(
                                                        "Traduire → " +
                                                            targetTranslateLang.uppercase(),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (onlineVisibleCount < res.results.size) {
                                    FilledTonalButton(
                                        onClick = {
                                            onlineVisibleCount =
                                                (onlineVisibleCount + 8).coerceAtMost(res.results.size)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("player_sub_show_more_results"),
                                    ) {
                                        Text(
                                            "Afficher plus (${res.results.size - onlineVisibleCount} restant(s))",
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        SectionLabel("Style des sous-titres")
                        Text(
                            dev.endlesssea.app.i18n.t(
                                "Taille, couleur et fond se règlent dans " +
                                    "Pistes & Synchro → Apparence. L'ancienne " +
                                    "surcharge ASS et le dossier de polices " +
                                    "n'avaient aucun effet avec le moteur " +
                                    "actuel : ils sont retirés, vos anciennes " +
                                    "valeurs sont conservées.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider()
                        SectionLabel("Traduction automatique")
                        ChipStrip(
                            SubtitleTranslationProvider.entries.map { it.id to it.label },
                            translateProvider,
                            extra::setSubTranslateProvider,
                        )
                        if (translateProvider != SubtitleTranslationProvider.GOOGLE_FREE.id) {
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it; extra.setSubTranslateApiKey(it) },
                                label = { Text("Clé API (${SubtitleTranslationProvider.of(translateProvider).label})") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        SectionLabel("Langue cible de traduction")
                        ChipStrip(
                            listOf("fr" to "Français", "en" to "Anglais", "es" to "Espagnol", "de" to "Allemand", "ja" to "Japonais"),
                            targetTranslateLang,
                            { targetTranslateLang = it },
                        )
                        val translatable = subtitleTracks.filter { it.url.startsWith("http", true) || it.url.startsWith("content", true) || it.url.startsWith("file", true) }
                        if (translatable.isEmpty()) {
                            Text(
                                "Chargez ou recherchez d'abord une piste externe pour la traduire.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            translatable.take(visibleTranslationCount).forEach { trk ->
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.translateAndAttachSubtitle(trk.url, trk.label.ifBlank { trk.lang }, targetTranslateLang)
                                        onDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                ) { Text("Traduire « ${trk.label.ifBlank { trk.lang }} » → ${targetTranslateLang.uppercase()}") }
                            }
                            if (visibleTranslationCount < translatable.size) {
                                TextButton(
                                    onClick = {
                                        visibleTranslationCount =
                                            (visibleTranslationCount + 12)
                                                .coerceAtMost(translatable.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("player_sub_translation_show_more"),
                                ) {
                                    Text("Afficher la suite (${translatable.size - visibleTranslationCount})")
                                }
                            }
                        }
                    }
                }
            }
        }
    val preview = previewSub
    val previewFile = previewDownloaded
    if (preview != null && previewFile != null) {
        AlertDialog(
            onDismissRequest = {
                previewSub = null
                previewDownloaded = null
            },
            title = { Text("Aperçu du sous-titre") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${preview.lang} · ${preview.source} · " +
                            "${previewFile.format.uppercase()} · ${preview.match.labelFr}" +
                            if (preview.hearingImpaired) " · malentendants" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        preview.name,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (previewFile.previewLines.isEmpty()) {
                        Text(
                            "Aucune réplique lisible dans l'aperçu : " +
                                "ce fichier est peut-être vide ou d'un autre épisode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        previewFile.previewLines.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (delayState != 0L) {
                        Text(
                            "Décalage actuel conservé à l'application.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { applyOnline(preview, previewFile) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) { Text("Appliquer") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { applyOnlineAsSecondary(preview, previewFile) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) { Text("En secondaire") }
                    TextButton(
                        onClick = {
                            previewSub = null
                            previewDownloaded = null
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) { Text("Fermer") }
                }
            },
        )
    }

    }
}
