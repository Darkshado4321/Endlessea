@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.max13c

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.R
import dev.endlesssea.app.ui.player.PlayerViewModel
import dev.endlesssea.app.ui.player.themes.fmtTime
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Chantier C (13) — onglet « Verre & confort » du hub lecteur et section
 * répliques du panneau sous-titres. Chaque contrôle est branché : matériau
 * (LocalPlayerMaterial), confort (PlayerViewModel/EsPlayer), répliques
 * (seek Media3). Aucun contrôle décoratif.
 */
@Composable
fun Max13cHubTab(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    remember { Max13cPrefs.init(context); true }
    val kind by Max13cPrefs.materialKind.collectAsState()
    val intensity by Max13cPrefs.materialIntensity.collectAsState()
    val onMenus by Max13cPrefs.materialOnMenus.collectAsState()
    val resumeRewind by Max13cPrefs.resumeRewind.collectAsState()
    val repeatOne by Max13cPrefs.repeatOne.collectAsState()
    val sleepFade by Max13cPrefs.sleepFade.collectAsState()
    val dataSaver by Max13cPrefs.dataSaverCapBps.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val isPlaying by viewModel.engine.isPlaying.collectAsState()
    val spec = LocalPlayerMaterial.current

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.max13c_material_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerMaterialKind.entries.forEach { candidate ->
                FilterChip(
                    selected = candidate == kind,
                    onClick = { Max13cPrefs.setMaterialKind(candidate) },
                    label = { Text(dev.endlesssea.app.i18n.t(candidate.labelFr())) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        .testTag("max13c_material_${candidate.id}"),
                )
            }
        }
        Text(
            dev.endlesssea.app.i18n.t(kind.descriptionFr()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Aperçus avant/après : matériau courant en grand, puis les autres
        // en petit — même spécification que le HUD réel, fond clair/sombre.
        PlayerMaterialPreview(
            spec = spec,
            label = kind.labelFr(),
            modifier = Modifier.fillMaxWidth().height(150.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerMaterialKind.entries.filter { it != kind }.forEach { candidate ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PlayerMaterialPreview(
                        spec = PlayerMaterials.resolve(candidate, intensity),
                        label = candidate.labelFr(),
                        modifier = Modifier.width(150.dp).height(92.dp),
                    )
                    Text(
                        dev.endlesssea.app.i18n.t(candidate.labelFr()),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.max13c_material_intensity, intensity),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            value = intensity.toFloat(),
            onValueChange = { Max13cPrefs.setMaterialIntensity(it.roundToInt()) },
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth().testTag("max13c_material_intensity"),
        )
        Text(
            stringResource(
                R.string.max13c_contrast_note,
                spec.whiteGlyphContrastOnWhiteVideo(),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        spec.fallbackReason?.let { reason ->
            Text(
                dev.endlesssea.app.i18n.t("Repli actif : $reason"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        ToggleRow(
            title = stringResource(R.string.max13c_material_menus),
            description = null,
            checked = onMenus,
            onChecked = Max13cPrefs::setMaterialOnMenus,
            testTag = "max13c_material_menus",
        )
        Text(
            stringResource(R.string.max13c_material_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.max13c_comfort_title),
            style = MaterialTheme.typography.titleMedium,
        )
        ToggleRow(
            title = stringResource(R.string.max13c_resume_rewind),
            description = stringResource(R.string.max13c_resume_rewind_desc),
            checked = resumeRewind,
            onChecked = Max13cPrefs::setResumeRewind,
            testTag = "max13c_resume_rewind",
        )
        ToggleRow(
            title = stringResource(R.string.max13c_repeat_one),
            description = stringResource(R.string.max13c_repeat_one_desc),
            checked = repeatOne,
            onChecked = { v ->
                Max13cPrefs.setRepeatOne(v)
                viewModel.engine.setRepeatOne(v)
            },
            testTag = "max13c_repeat_one",
        )
        ToggleRow(
            title = stringResource(R.string.max13c_sleep_fade),
            description = stringResource(R.string.max13c_sleep_fade_desc),
            checked = sleepFade,
            onChecked = Max13cPrefs::setSleepFade,
            testTag = "max13c_sleep_fade",
        )
        Text(
            stringResource(R.string.max13c_data_saver),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ComfortPolicy.DATA_SAVER_CAPS_BPS.forEach { cap ->
                FilterChip(
                    selected = cap == dataSaver,
                    onClick = {
                        Max13cPrefs.setDataSaverCapBps(cap)
                        viewModel.engine.setDataSaverCapBps(cap)
                    },
                    label = { Text(ComfortPolicy.dataSaverLabel(cap)) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        .testTag("max13c_data_saver_$cap"),
                )
            }
        }
        val bufferedAhead = (state.bufferedPositionMs - state.positionMs).coerceAtLeast(0L)
        Text(
            stringResource(
                R.string.max13c_buffer,
                ComfortPolicy.bufferHealthLabel(
                    ComfortPolicy.bufferHealth(bufferedAhead, isPlaying),
                ),
                (bufferedAhead / 1000L).toInt(),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String?,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            modifier = Modifier.testTag(testTag),
        )
    }
}

/**
 * Section répliques du panneau sous-titres : navigation, recherche,
 * boucle, pause-dialogue, qualité. Ne fonctionne que sur piste externe
 * lisible ; sinon raison affichée (zéro fantôme).
 */
@Composable
fun Max13cCueSection(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    remember { Max13cPrefs.init(context); true }
    val scope = rememberCoroutineScope()
    val activeTrack by viewModel.activeSubtitle.collectAsState()
    val loaded by Max13cCueSession.loaded.collectAsState()
    val loopRange by Max13cCueSession.loopRange.collectAsState()
    val dialoguePause by Max13cPrefs.dialoguePause.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val delayMs by viewModel.subtitleDelayMs.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val track = activeTrack
    val key = track?.let { Max13cCueSession.trackKey(it.url, it.label) }
    val cues = loaded?.takeIf { it.trackKey == key }?.cues.orEmpty()
    val shifted = remember(cues, delayMs) { CueTools.shifted(cues, delayMs) }
    val positionMs = state.positionMs

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.max13c_cue_title),
            style = MaterialTheme.typography.titleMedium,
        )
        if (track == null) {
            Text(
                stringResource(R.string.max13c_cue_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        if (cues.isEmpty()) {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    loadFailed = false
                    scope.launch {
                        val result = viewModel.loadCuesForTools(track)
                        busy = false
                        if (result.isEmpty()) {
                            loadFailed = true
                        } else {
                            Max13cCueSession.set(
                                Max13cCueSession.trackKey(track.url, track.label),
                                result,
                            )
                        }
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("max13c_cue_load"),
            ) {
                Text(
                    if (busy) dev.endlesssea.app.i18n.t("Chargement…")
                    else stringResource(R.string.max13c_cue_load),
                )
            }
            if (loadFailed) {
                Text(
                    stringResource(R.string.max13c_cue_embedded),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            return@Column
        }

        val quality = remember(cues) { CueTools.quality(cues) }
        Text(
            stringResource(
                R.string.max13c_cue_quality,
                quality.cueCount,
                quality.avgCharsPerSecond,
                quality.verdict,
                quality.tooFastCount,
                quality.overlapCount,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CueTools.cueAt(shifted, positionMs)?.let { current ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    current.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = {
                    CueTools.previousTargetMs(shifted, positionMs)
                        ?.let(viewModel::seekToMs)
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("max13c_cue_prev"),
            ) { Text(stringResource(R.string.max13c_cue_prev)) }
            TextButton(
                onClick = {
                    CueTools.replayTargetMs(shifted, positionMs)
                        ?.let(viewModel::seekToMs)
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("max13c_cue_replay"),
            ) { Text(stringResource(R.string.max13c_cue_replay)) }
            TextButton(
                enabled = CueTools.nextTargetMs(shifted, positionMs) != null,
                onClick = {
                    CueTools.nextTargetMs(shifted, positionMs)
                        ?.let(viewModel::seekToMs)
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("max13c_cue_next"),
            ) { Text(stringResource(R.string.max13c_cue_next)) }
        }
        ToggleRow(
            title = stringResource(R.string.max13c_cue_loop),
            description = null,
            checked = loopRange != null,
            onChecked = { on ->
                Max13cCueSession.setLoopRange(
                    if (on) CueTools.loopRange(shifted, positionMs) else null,
                )
            },
            testTag = "max13c_cue_loop",
        )
        ToggleRow(
            title = stringResource(R.string.max13c_cue_dialogue_pause),
            description = null,
            checked = dialoguePause,
            onChecked = Max13cPrefs::setDialoguePause,
            testTag = "max13c_dialogue_pause",
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.max13c_cue_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("max13c_cue_search"),
        )
        val results = remember(cues, query) { CueTools.search(cues, query) }
        results.forEach { cue ->
            Surface(
                onClick = { viewModel.seekToMs(cue.startMs + delayMs) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        fmtTime(cue.startMs + delayMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(cue.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
