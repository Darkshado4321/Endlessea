@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import dev.endlesssea.app.ui.details.OpenKind
import dev.endlesssea.app.ui.details.openKind
import dev.endlesssea.app.ui.details.viewExternal
import dev.endlesssea.app.ui.player.themes.ALL_PLAYER_BUTTONS
import dev.endlesssea.app.ui.player.themes.PlayerButtonPresets
import dev.endlesssea.app.ui.player.themes.fmtTime

@Composable
internal fun ButtonCustomizerDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val hidden by viewModel.extra.hiddenPlayerButtons.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Terminer") } },
        title = { Text("Boutons du HUD (${ALL_PLAYER_BUTTONS.size})") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.ESSENTIEL_HIDDEN) },
                        label = { Text("Essentiel") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.COMPLET_HIDDEN) },
                        label = { Text("Complet") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.applyButtonLayoutPreset(PlayerButtonPresets.MINIMALISTE_HIDDEN) },
                        label = { Text("Minimaliste") },
                    )
                }
                Spacer(Modifier.height(6.dp))
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ALL_PLAYER_BUTTONS.forEach { (id, label) ->
                        val visible = id !in hidden
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { viewModel.extra.togglePlayerButtonVisible(id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = visible, onCheckedChange = { viewModel.extra.togglePlayerButtonVisible(id) })
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun PlayerFramingDialog(
    zoomMode: Int,
    pinchScale: Float,
    panX: Float,
    panY: Float,
    panLimits: dev.endlesssea.player.VideoFrameBounds,
    videoRotation: Int,
    onSetZoomMode: (Int) -> Unit,
    onSetPinchScale: (Float) -> Unit,
    onSetPan: (Float, Float) -> Unit,
    onSetRotation: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cadrage & Rotation") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Terminé") } },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                listOf(
                    0 to "Centrer — proportions conservées",
                    1 to "Recadrer — remplit l'écran",
                    2 to "Étirer — plein écran",
                    4 to "16:9",
                    5 to "4:3",
                    6 to "21:9",
                    7 to "18:9",
                    8 to "2.35:1 — cinémascope",
                    3 to "Fond flou sans rognage",
                ).forEach { (mode, label) ->
                    TextButton(
                        onClick = { onSetZoomMode(mode) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text((if (zoomMode == mode && pinchScale == 1f && videoRotation == 0) "✓ " else "") + label)
                    }
                }
                SectionLabel("Rotation")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { degrees ->
                        FilterChip(
                            selected = videoRotation == degrees,
                            onClick = { onSetRotation(degrees) },
                            label = { Text("${degrees}°") },
                        )
                    }
                }
                SliderRow("Zoom manuel", pinchScale, 1f..3f, "×%.2f".format(pinchScale)) { onSetPinchScale(it) }
                SliderRow(
                    "Position horizontale",
                    if (panLimits.width > 0f) (panX / panLimits.width).coerceIn(-1f, 1f) else 0f,
                    -1f..1f,
                    "",
                    enabled = panLimits.width > 0f,
                ) { onSetPan(it * panLimits.width, panY) }
                SliderRow(
                    "Position verticale",
                    if (panLimits.height > 0f) (panY / panLimits.height).coerceIn(-1f, 1f) else 0f,
                    -1f..1f,
                    "",
                    enabled = panLimits.height > 0f,
                ) { onSetPan(panX, it * panLimits.height) }
                TextButton(onClick = onReset, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Réinitialiser cadrage") }
            }
        },
    )
}

@Composable
internal fun PlayerQualityDialog(
    state: PlayerUiState,
    abrEnabled: Boolean,
    bandwidthEstimateLabel: String,
    onToggleAbr: (Boolean) -> Unit,
    onSwitchQuality: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
        title = { Text("Qualité / Serveur") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onToggleAbr(!abrEnabled) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Débit adaptatif (ABR)", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Sélection auto selon le réseau · Bande passante : $bandwidthEstimateLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = abrEnabled,
                        onCheckedChange = onToggleAbr,
                        modifier = Modifier.testTag("player_abr_toggle"),
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                state.links.forEachIndexed { i, link ->
                    val active = i == state.currentLinkIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable {
                                when (openKind(link.url, link.streamType)) {
                                    OpenKind.PAGE ->
                                        context.startActivity(android.content.Intent(context, dev.endlesssea.app.ui.details.TrailerActivity::class.java).putExtra("url", link.url))
                                    OpenKind.TORRENT -> {
                                        val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, link.url, state.title)
                                        android.widget.Toast.makeText(
                                            context,
                                            if (ok) "Lien torrent envoyé vers Téléchargements → Torrents."
                                            else "Données mobiles désactivées (Wi-Fi strict).",
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                    OpenKind.EXTERNAL -> {
                                        if (!viewExternal(context, link.url)) {
                                            android.widget.Toast.makeText(context, "Aucune application ne peut ouvrir ce lien", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    OpenKind.PLAYER -> onSwitchQuality(i)
                                }
                                onDismiss()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${link.server} — ${link.quality.label}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            val streamLabel = when (link.streamType.name) {
                                "HLS" -> "Flux adaptatif HLS"
                                "DASH" -> "Flux adaptatif DASH"
                                "EMBED" -> "Lecteur web intégré"
                                "TORRENT" -> "Torrent / Magnet"
                                "MKV", "MP4" -> "Vidéo ${link.streamType.name}"
                                "DIRECT_FILE" -> ""
                                else -> "Flux vidéo (${link.streamType.name})"
                            }
                            if (streamLabel.isNotBlank()) {
                                Text(streamLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (active) Icon(Icons.Filled.Check, "Actif", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
    )
}

@Composable
internal fun PlayerChaptersSheet(
    chapters: List<dev.endlesssea.player.Media3ChapterSegment>,
    onSeek: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Chapitres & Segments", style = MaterialTheme.typography.titleMedium)
            if (chapters.isEmpty()) {
                Text("Aucun chapitre détecté pour cette vidéo.", style = MaterialTheme.typography.bodySmall)
            } else {
                chapters.forEach { chap ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSeek(chap.startMs); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(chap.title, style = MaterialTheme.typography.bodyLarge)
                            Text(chap.categoryLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("${fmtTime(chap.startMs)} → ${fmtTime(chap.endMs)}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MegaSkipPickerDialog(
    initialSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember(initialSeconds) { mutableIntStateOf(initialSeconds.coerceIn(0, 255)) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = picked)
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { kotlin.math.abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: picked
        }.collect { picked = it.coerceIn(0, 255) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Durée du mégasaut") },
        text = {
            Box(Modifier.fillMaxWidth().height(180.dp)) {
                Box(
                    Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(vertical = 72.dp),
                ) {
                    items(256) { second ->
                        Text("${second}s", modifier = Modifier.height(36.dp).clickable { picked = second }, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val presets = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }
    val clamped = dev.endlesssea.player.clampUserPlaybackSpeed(currentSpeed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vitesse de lecture") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Vitesse actuelle : %.2f×".format(clamped),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = clamped,
                    onValueChange = { raw ->
                        val snapped = ((raw * 20f).roundToInt() / 20f)
                        onSelectSpeed(dev.endlesssea.player.clampUserPlaybackSpeed(snapped))
                    },
                    valueRange = 0.5f..2.0f,
                    modifier = Modifier.testTag("player_speed_slider"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(clamped - preset) < 0.03f,
                            onClick = { onSelectSpeed(preset) },
                            label = { Text("${preset}×") },
                            modifier = Modifier.testTag("player_speed_chip_${preset}"),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onSelectSpeed(1.0f) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Normal (1,0×)") }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Fermer") }
        },
    )
}

@Composable
internal fun PlayerCastDialog(
    devices: List<dev.endlesssea.player.CastDeviceUi>,
    isCasting: Boolean,
    sdkAvailable: Boolean,
    activeDeviceName: String?,
    statusMessage: String?,
    onSelectDevice: (String) -> Unit,
    onCastCurrent: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefresh() }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (isCasting) Icons.Filled.CastConnected else Icons.Filled.Cast,
                contentDescription = "Google Cast",
            )
        },
        title = { Text("Diffuser sur Smart TV") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!sdkAvailable) {
                    Text(
                        statusMessage ?: "Google Cast nécessite les services Google Play sur cet appareil.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (isCasting) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Connecté à ${activeDeviceName ?: "Téléviseur"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = onCastCurrent,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) { Text("Diffuser") }
                                    OutlinedButton(
                                        onClick = onDisconnect,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_cast_disconnect"),
                                    ) { Text("Déconnecter") }
                                }
                            }
                        }
                    }
                    if (devices.isEmpty()) {
                        Text(
                            "Aucun téléviseur détecté sur le réseau Wi-Fi pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        devices.forEach { device ->
                            Surface(
                                onClick = { onSelectDevice(device.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (device.isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("player_cast_device_${device.id}"),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Filled.Tv, contentDescription = null)
                                    Column(Modifier.weight(1f)) {
                                        Text(device.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            device.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (device.isSelected) {
                                        Icon(Icons.Filled.Check, contentDescription = "Sélectionné")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onRefresh,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_cast_refresh"),
            ) { Text("Actualiser") }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) { Text("Fermer") }
        },
    )
}
