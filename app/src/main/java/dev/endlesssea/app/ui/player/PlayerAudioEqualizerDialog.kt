package dev.endlesssea.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.endlesssea.player.EqPreset
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Dedicated Media3 Audio Boost (LoudnessEnhancer) & 7-Band Equalizer Settings Dialog.
 */
@Composable
internal fun PlayerAudioEqualizerDialog(
    viewModel: PlayerViewModel,
    onOpenFullAudioSheet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extra = viewModel.extra
    val audioTracks by viewModel.engine.availableAudio.collectAsState()
    val boostPercent by viewModel.audioBoostPercent.collectAsState()
    val eqEnabled by extra.eqEnabled.collectAsState()
    val eqPresetId by extra.eqPreset.collectAsState()
    val customBands by extra.eqCustomBands.collectAsState()
    val drcOn by extra.audioDrcEnabled.collectAsState()
    val spatialOn by extra.audioSpatialEnabled.collectAsState()
    val pitchCorr by extra.audioPitchCorrection.collectAsState()
    val audioConfig by viewModel.audioProcessingConfig.collectAsState()

    val bandsToShow = if (eqPresetId == EqPreset.CUSTOM.id) {
        customBands
    } else {
        EqPreset.of(eqPresetId).bandsDb
    }
    val resolvedBands = audioConfig.resolvedBandsDb()
    val gainDb = 20.0 * log10(boostPercent.coerceIn(100, 200) / 100.0)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .heightIn(max = 680.dp)
                .testTag("player_audio_eq_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Audio Boost & Égaliseur",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append("Boost $boostPercent %")
                                if (eqEnabled) append(" · EQ ${EqPreset.of(eqPresetId).label}")
                                if (drcOn) append(" · DRC")
                                if (spatialOn) append(" · 3D")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = viewModel::resetAudioEffects,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("player_audio_reset_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Réinitialiser l'audio",
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("player_audio_close_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fermer",
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 1. Audio Tracks if multiple/present
                    if (audioTracks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel("Piste audio (${audioTracks.size})")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                audioTracks.forEach { track ->
                                    val label = listOfNotNull(
                                        track.label.ifBlank { null },
                                        track.language,
                                    ).joinToString(" · ").ifBlank { track.id }
                                    FilledTonalButton(
                                        onClick = { viewModel.engine.selectAudio(track.id) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(label, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }

                    // 2. LoudnessEnhancer Boost Card
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (boostPercent > 100) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "Amplification audio",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "LoudnessEnhancer Media3 (+0.0 à +6.0 dB)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (boostPercent > 100) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ) {
                                    Text(
                                        text = "$boostPercent % (+%.1f dB)".format(gainDb),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (boostPercent > 100) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            Slider(
                                value = boostPercent.toFloat(),
                                onValueChange = { viewModel.setAudioBoost(it.roundToInt()) },
                                valueRange = 100f..200f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("player_audio_boost_slider"),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(100, 125, 150, 175, 200).forEach { pct ->
                                    FilterChip(
                                        selected = boostPercent == pct,
                                        onClick = { viewModel.setAudioBoost(pct) },
                                        label = { Text("$pct%", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("player_boost_chip_$pct"),
                                    )
                                }
                            }
                        }
                    }

                    // 3. 7-Band Equalizer Console
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (eqEnabled) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Equalizer,
                                    contentDescription = null,
                                    tint = if (eqEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "Égaliseur 7 bandes",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = if (eqEnabled) "Profil : ${EqPreset.of(eqPresetId).label}" else "Désactivé (Direct)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = eqEnabled,
                                    onCheckedChange = extra::setEqEnabled,
                                    modifier = Modifier.testTag("player_eq_toggle"),
                                )
                            }

                            // Presets strip
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EqPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = eqPresetId == preset.id,
                                        enabled = eqEnabled,
                                        onClick = { extra.setEqPreset(preset.id) },
                                        label = { Text(preset.label, maxLines = 1, softWrap = false) },
                                        modifier = Modifier.testTag("player_eq_preset_${preset.id}"),
                                    )
                                }
                            }

                            // Live Frequency Response Curve
                            EqFrequencyCurvePreview(
                                bandsDb = if (eqEnabled) resolvedBands else List(7) { 0f },
                                enabled = eqEnabled,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp),
                            )

                            // 7 Vertical Faders
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                EqPreset.BAND_LABELS.forEachIndexed { idx, freqLabel ->
                                    val db = bandsToShow.getOrElse(idx) { 0f }
                                    EqVerticalBandFader(
                                        freqLabel = freqLabel,
                                        db = db,
                                        enabled = eqEnabled,
                                        onDbChange = { nextDb ->
                                            if (!eqEnabled) extra.setEqEnabled(true)
                                            extra.setEqCustomBand(idx, nextDb)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // 4. Audio Processing Options
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            ToggleRow(
                                title = "Compression dynamique (DRC)",
                                subtitle = "Équilibre les dialogues et limite les pics sonores",
                                checked = drcOn,
                                onChange = extra::setAudioDrcEnabled,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            ToggleRow(
                                title = "Spatialisation (Virtualizer)",
                                subtitle = "Élargit la scène stéréo au casque",
                                checked = spatialOn,
                                onChange = extra::setAudioSpatialEnabled,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            ToggleRow(
                                title = "Correction du pitch",
                                subtitle = "Préserve la justesse des voix hors 1,0×",
                                checked = pitchCorr,
                                onChange = extra::setAudioPitchCorrection,
                            )
                        }
                    }

                    // Secondary link to TonePad 2D, AutoEq & LRCLIB Lyrics
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onOpenFullAudioSheet()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Tone Pad 2D, AutoEq & Paroles")
                    }
                }
            }
        }
    }
}

@Composable
private fun EqFrequencyCurvePreview(
    bandsDb: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            // Grid lines (-15, 0, +15 dB)
            drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor.copy(alpha = 0.32f), Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.2.dp.toPx())
            drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())

            val count = bandsDb.size.coerceAtLeast(2)
            val points = bandsDb.mapIndexed { idx, db ->
                val x = (idx.toFloat() / (count - 1).toFloat()) * size.width
                val norm = (db.coerceIn(-15f, 15f) + 15f) / 30f
                val y = size.height * (1f - norm)
                Offset(x, y)
            }

            val linePath = Path().apply {
                points.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y)
                    else {
                        val prev = points[idx - 1]
                        val ctrlX = (prev.x + pt.x) / 2f
                        cubicTo(ctrlX, prev.y, ctrlX, pt.y, pt.x, pt.y)
                    }
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, midY)
                lineTo(points.first().x, midY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.04f)),
                ),
            )
            drawPath(
                path = linePath,
                color = accent,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            points.forEach { pt ->
                drawCircle(color = surfaceColor, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = accent, radius = 3.dp.toPx(), center = pt)
            }
        }
    }
}

@Composable
private fun EqVerticalBandFader(
    freqLabel: String,
    db: Float,
    enabled: Boolean,
    onDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val trackBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val norm = ((db.coerceIn(-15f, 15f) + 15f) / 30f).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp)
            .semantics { contentDescription = "$freqLabel ${"%+.1f".format(db)} dB" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "%+.0f".format(db),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (enabled && kotlin.math.abs(db) > 0.4f) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(124.dp)
                .pointerInput(enabled) {
                    detectTapGestures { pos ->
                        val nextNorm = (1f - pos.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val snapped = ((nextNorm * 30f - 15f) * 2f).roundToInt() / 2f
                        onDbChange(snapped.coerceIn(-15f, 15f))
                    }
                }
                .pointerInput(enabled) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val nextNorm = (1f - change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                        val snapped = ((nextNorm * 30f - 15f) * 2f).roundToInt() / 2f
                        onDbChange(snapped.coerceIn(-15f, 15f))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
            ) {
                val corner = CornerRadius(size.width / 2f, size.width / 2f)
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = corner,
                )
                val zeroY = size.height / 2f
                val thumbY = size.height * (1f - norm)
                val barTop = minOf(zeroY, thumbY)
                val barHeight = kotlin.math.abs(thumbY - zeroY).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    color = activeColor.copy(alpha = 0.72f),
                    topLeft = Offset(0f, barTop),
                    size = Size(size.width, barHeight),
                    cornerRadius = corner,
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(size.width / 2f, thumbY),
                )
                drawCircle(
                    color = activeColor,
                    radius = 5.dp.toPx(),
                    center = Offset(size.width / 2f, thumbY),
                )
            }
        }
        Text(
            text = freqLabel.replace(" Hz", ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
