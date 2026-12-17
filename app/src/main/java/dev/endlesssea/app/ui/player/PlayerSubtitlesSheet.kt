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
import dev.endlesssea.app.di.AssOverrideMode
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
    val delayState by viewModel.subtitleDelayMs.collectAsState()
    val assOverride by extra.assOverrideMode.collectAsState()
    val fontFolderUri by extra.customSubFontFolderUri.collectAsState()
    val includeAi by extra.includeAiSubtitles.collectAsState()
    val translateProvider by extra.subTranslateProvider.collectAsState()
    val translateApiKey by extra.subTranslateApiKey.collectAsState()
    val currentLink = state.links.getOrNull(state.currentLinkIndex)

    var selectedTab by remember { mutableIntStateOf(0) }
    var subQuery by remember(state.title) { mutableStateOf(state.title) }
    var subLangFilter by remember { mutableStateOf("fre,eng") }
    var subLoading by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<SubtitleSearchOutcome?>(null) }
    var targetTranslateLang by remember { mutableStateOf("fr") }
    var apiKeyDraft by remember(translateApiKey) { mutableStateOf(translateApiKey) }

    val subFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.engine.addExternalSubtitle(uri.toString(), "Sous-titre local")
            viewModel.showBriefToast("Sous-titre local chargé")
        }
    }

    val fontTreePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            extra.setCustomSubFontFolderUri(uri.toString())
            viewModel.showBriefToast("Dossier de polices ASS enregistré")
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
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
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs - 5_000L) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 5 s") }
                            FilledTonalButton(
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs - 1_000L) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 1 s") }
                            FilledTonalButton(
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs - 500L) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("− 0,5 s") }
                            FilledTonalButton(
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs + 500L) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("+ 0,5 s") }
                            FilledTonalButton(
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs + 1_000L) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) { Text("+ 1 s") }
                            FilledTonalButton(
                                onClick = { viewModel.setManualSubtitleDelayMs(clampedSyncMs + 5_000L) },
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
                        ) { Text("Ouvrir un fichier local (.srt / .ass / .vtt)") }

                        SectionLabel("Piste principale")
                        Surface(
                            onClick = { viewModel.engine.selectSubtitle(null); onDismiss() },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Désactivé", modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.primary)
                        }
                        subtitleTracks.forEach { track ->
                            Surface(
                                onClick = { viewModel.engine.selectSubtitle(track); onDismiss() },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            ) {
                                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(track.label.ifBlank { track.lang }, style = MaterialTheme.typography.bodyMedium)
                                        Text(track.format.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (track.url.startsWith("http", true)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TextButton(
                                                onClick = { viewModel.downloadSubtitleTrackToStorage(track, currentLink?.headers.orEmpty()) },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sub_track_download_btn"),
                                            ) {
                                                Icon(Icons.Filled.Download, contentDescription = "Télécharger le sous-titre", modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Télécharger")
                                            }
                                            TextButton(
                                                onClick = { onExportSidecar(track, currentLink?.headers.orEmpty()) },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                            ) {
                                                Text("Exporter")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (subtitleTracks.size > 1) {
                            SectionLabel("Sous-titre secondaire (double piste)")
                            ChipStrip(
                                listOf("none" to "Aucun") + subtitleTracks.map { it.url to it.label.ifBlank { it.lang } },
                                secondarySubTrack?.url ?: "none",
                                { url ->
                                    val found = subtitleTracks.firstOrNull { it.url == url }
                                    viewModel.engine.selectSecondarySubtitle(found)
                                },
                            )
                        }
                    }

                    1 -> {
                        val activeQueueItem = PlayerLaunchStore.queue.getOrNull(state.playlistIndex)
                        OutlinedTextField(
                            value = subQuery,
                            onValueChange = { subQuery = it },
                            label = { Text("Titre du film / épisode (ou S01E01)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ChipStrip(
                            listOf("fre,eng" to "FR + EN", "fre" to "FR", "eng" to "EN", "jpn" to "JP", "all" to "Toutes"),
                            subLangFilter,
                            { subLangFilter = it },
                        )
                        ToggleRow("Inclure sous-titres traduits IA", "Filtre Wyzie / OpenSubtitles IA", includeAi, onChange = extra::setIncludeAiSubtitles)
                        Button(
                            onClick = {
                                subLoading = true
                                scope.launch {
                                    outcome = viewModel.searchOnlineSubtitlesDetailed(
                                        query = subQuery,
                                        langs = subLangFilter,
                                        season = activeQueueItem?.season,
                                        episode = activeQueueItem?.episodeNumber?.toInt(),
                                    )
                                    subLoading = false
                                }
                            },
                            enabled = !subLoading && subQuery.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        ) { Text(if (subLoading) "Recherche en cours…" else "Rechercher en ligne") }

                        outcome?.let { res ->
                            if (res.errorsByProvider.isNotEmpty()) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    res.errorsByProvider.forEach { (provider, err) ->
                                        AssistChip(onClick = {}, label = { Text("$provider : $err", maxLines = 1) })
                                    }
                                }
                            }
                            if (res.results.isEmpty()) {
                                Text("Aucun sous-titre trouvé pour cette requête.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                res.results.forEach { sub ->
                                    Surface(
                                        onClick = {
                                            scope.launch {
                                                val path = OnlineSubtitles.download(context, sub)
                                                if (path != null) {
                                                    viewModel.engine.addExternalSubtitle(path, sub.lang)
                                                    viewModel.showBriefToast("Sous-titre chargé (${sub.lang} · ${sub.source})")
                                                    onDismiss()
                                                } else {
                                                    viewModel.showBriefToast("Échec du téléchargement")
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(sub.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${sub.lang} · ${sub.format.uppercase()} · ${sub.source}" + if (sub.isAiTranslated) " · IA" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Row(
                                                Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                FilledTonalButton(
                                                    onClick = { viewModel.downloadOnlineSubtitleToStorage(sub, attachAfter = false) },
                                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sub_download_btn"),
                                                ) {
                                                    Icon(Icons.Filled.Download, contentDescription = "Télécharger le sous-titre", modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Télécharger")
                                                }
                                                TextButton(
                                                    onClick = {
                                                        val fmt = runCatching { SubtitleFormat.valueOf(sub.format.uppercase()) }.getOrDefault(SubtitleFormat.SRT)
                                                        onExportSidecar(
                                                            SubtitleTrack(sub.downloadUrl, sub.lang, sub.name, fmt),
                                                            mapOf("User-Agent" to "TemporaryUserAgent"),
                                                        )
                                                    },
                                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                                ) { Text("Exporter") }
                                                TextButton(
                                                    onClick = {
                                                        viewModel.translateAndAttachSubtitle(sub.downloadUrl, sub.name, targetTranslateLang)
                                                        onDismiss()
                                                    },
                                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                                ) { Text("Traduire → ${targetTranslateLang.uppercase()}") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        SectionLabel("Style ASS / SSA")
                        ChipStrip(AssOverrideMode.entries.map { it.id to it.label }, assOverride, extra::setAssOverrideMode)
                        SectionLabel("Dossier de polices personnalisé")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalButton(
                                onClick = { fontTreePicker.launch(null) },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text(if (fontFolderUri.isBlank()) "Choisir dossier polices" else "Dossier polices configuré")
                            }
                            if (fontFolderUri.isNotBlank()) {
                                TextButton(onClick = { extra.setCustomSubFontFolderUri("") }) { Text("Effacer") }
                            }
                        }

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
                            translatable.forEach { trk ->
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.translateAndAttachSubtitle(trk.url, trk.label.ifBlank { trk.lang }, targetTranslateLang)
                                        onDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                                ) { Text("Traduire « ${trk.label.ifBlank { trk.lang }} » → ${targetTranslateLang.uppercase()}") }
                            }
                        }
                    }
                }
            }
        }
    }
}
