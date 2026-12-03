@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.endlesssea.player.*

@Composable
internal fun PlayerAudioLyricsTab(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val extra = viewModel.extra
    val state by viewModel.uiState.collectAsState()
    val audioTracks by viewModel.engine.availableAudio.collectAsState()
    val boostPercent by viewModel.audioBoostPercent.collectAsState()

    val eqEnabled by extra.eqEnabled.collectAsState()
    val eqPresetId by extra.eqPreset.collectAsState()
    val customBands by extra.eqCustomBands.collectAsState()

    val padEnabled by extra.tonePadEnabled.collectAsState()
    val padX by extra.tonePadX.collectAsState()
    val padY by extra.tonePadY.collectAsState()
    val padFocused by extra.tonePadFocused.collectAsState()

    val autoEqId by extra.autoEqId.collectAsState()
    val drcOn by extra.audioDrcEnabled.collectAsState()
    val spatialOn by extra.audioSpatialEnabled.collectAsState()
    val pitchCorr by extra.audioPitchCorrection.collectAsState()
    val visStyle by extra.audioVisualizerStyle.collectAsState()
    val lyricsOverlay by extra.showLyricsOverlay.collectAsState()

    val lyricsResults by viewModel.lyricsResults.collectAsState()
    val selectedLyrics by viewModel.selectedLyrics.collectAsState()
    val lyricsLoading by viewModel.lyricsLoading.collectAsState()
    var lyricsQuery by remember(state.title) { mutableStateOf(state.title) }
    var lyricsArtist by remember { mutableStateOf("") }

    val autoEqPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            val parsed = AutoEqProfile.parse(raw)
            if (parsed != null) {
                extra.setAutoEqCustomRaw(raw)
                extra.setAutoEqId("custom")
                viewModel.showBriefToast("Profil AutoEq chargé : ${parsed.name}")
            } else {
                viewModel.showBriefToast("Format AutoEq (.txt / .json) non reconnu")
            }
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Boost audio & Pistes")
        SliderRow("Boost loudness (LoudnessEnhancer)", boostPercent.toFloat(), 100f..200f, "$boostPercent %") {
            viewModel.setAudioBoost(it.toInt())
        }
        if (audioTracks.isNotEmpty()) {
            audioTracks.forEach { track ->
                Surface(
                    onClick = { viewModel.engine.selectAudio(track.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        listOfNotNull(track.label.ifBlank { null }, track.language).joinToString(" · ").ifBlank { track.id },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        HorizontalDivider()
        SectionLabel("Égaliseur 7 bandes (17 préréglages)")
        ToggleRow("Activer l'égaliseur", "Applique la courbe choisie sur le flux audio", eqEnabled, onChange = extra::setEqEnabled)
        if (eqEnabled) {
            ChipStrip(EqPreset.entries.map { it.id to it.label }, eqPresetId, extra::setEqPreset)
            val bandsToShow = if (eqPresetId == EqPreset.CUSTOM.id) customBands else EqPreset.of(eqPresetId).bandsDb
            EqPreset.BAND_LABELS.forEachIndexed { idx, hzLabel ->
                val db = bandsToShow.getOrElse(idx) { 0f }
                SliderRow(hzLabel, db, -15f..15f, "%+.1f dB".format(db)) {
                    extra.setEqCustomBand(idx, it)
                }
            }
        }

        HorizontalDivider()
        SectionLabel("2D Dynamic Tone Pad (Chaleur / Clarté / Basses)")
        ToggleRow("Activer le Tone Pad 2D", "Façonne en direct les 7 bandes d'égalisation", padEnabled, onChange = extra::setTonePadEnabled)
        if (padEnabled) {
            ToggleRow("Mode concentré (amplitudes renforcées)", "Passe de ±4 dB à ±6.5 dB", padFocused) {
                extra.setTonePad(padX, padY, it)
            }
            val primary = MaterialTheme.colorScheme.primary
            val surface = MaterialTheme.colorScheme.surfaceVariant
            val onSurface = MaterialTheme.colorScheme.onSurface
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.radialGradient(listOf(primary.copy(alpha = 0.22f), surface)))
                    .pointerInput(padFocused) {
                        detectTapGestures { pos ->
                            val nx = ((pos.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                            val ny = (1f - (pos.y / size.height) * 2f).coerceIn(-1f, 1f)
                            extra.setTonePad(nx, ny, padFocused)
                        }
                    }
                    .pointerInput(padFocused) {
                        detectDragGestures { change, _ ->
                            val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                            val ny = (1f - (change.position.y / size.height) * 2f).coerceIn(-1f, 1f)
                            extra.setTonePad(nx, ny, padFocused)
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(onSurface.copy(alpha = 0.2f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height))
                    drawLine(onSurface.copy(alpha = 0.2f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f))
                    val px = ((padX + 1f) / 2f) * size.width
                    val py = ((1f - padY) / 2f) * size.height
                    drawCircle(primary.copy(alpha = 0.28f), radius = 34f, center = Offset(px, py))
                    drawCircle(primary, radius = 14f, center = Offset(px, py))
                }
                Text("Aéré", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopCenter).padding(4.dp))
                Text("Basses", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp))
                Text("Chaud", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterStart).padding(6.dp))
                Text("Brillant", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterEnd).padding(6.dp))
            }
            TextButton(
                onClick = { extra.setTonePad(0f, 0f, padFocused) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Recentrer Tone Pad") }
        }

        HorizontalDivider()
        SectionLabel("AutoEq Casque / Écouteurs")
        ChipStrip(
            AutoEqProfile.BUILT_INS.map { it.id to it.name } + listOf("custom" to "Importé (.txt/.json)"),
            autoEqId,
            extra::setAutoEqId,
        )
        FilledTonalButton(
            onClick = { autoEqPicker.launch(arrayOf("*/*")) },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) { Text("Importer un profil AutoEq") }

        HorizontalDivider()
        SectionLabel("Traitement & Visualiseur Audio")
        ToggleRow("Compression dynamique (DRC)", "Équilibre dialogues discrets et explosions (Android 9+)", drcOn, onChange = extra::setAudioDrcEnabled)
        ToggleRow("Spatialisation (Virtualizer)", "Élargit la scène stéréo au casque", spatialOn, onChange = extra::setAudioSpatialEnabled)
        ToggleRow("Correction du pitch à la vitesse", "Garde la voix naturelle hors 1.0×", pitchCorr, onChange = extra::setAudioPitchCorrection)

        SectionLabel("Visualiseur audio temps réel (5 styles)")
        ChipStrip(AudioVisualizerStyle.entries.map { it.id to it.label }, visStyle, extra::setAudioVisualizerStyle)

        HorizontalDivider()
        SectionLabel("Paroles synchronisées (LRCLIB)")
        ToggleRow("Afficher l'overlay paroles", "Synchronisé sur la position courante", lyricsOverlay, onChange = extra::setShowLyricsOverlay)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lyricsQuery,
                onValueChange = { lyricsQuery = it },
                label = { Text("Titre / Opening") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lyricsArtist,
                onValueChange = { lyricsArtist = it },
                label = { Text("Artiste (opt.)") },
                singleLine = true,
                modifier = Modifier.weight(0.8f),
            )
        }
        Button(
            onClick = { viewModel.searchLyrics(lyricsQuery, lyricsArtist) },
            enabled = !lyricsLoading && lyricsQuery.isNotBlank(),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) {
            Text(if (lyricsLoading) "Recherche LRCLIB…" else "Rechercher paroles synchronisées")
        }
        lyricsResults.forEach { trk ->
            val sel = selectedLyrics === trk
            Surface(
                onClick = { viewModel.selectLyricsTrack(if (sel) null else trk) },
                shape = RoundedCornerShape(12.dp),
                color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("${trk.title} — ${trk.artist}", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (trk.syncedLines.isNotEmpty()) "${trk.syncedLines.size} lignes synchronisées (LRC)" else "Paroles texte",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
