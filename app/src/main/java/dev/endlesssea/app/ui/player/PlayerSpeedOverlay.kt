package dev.endlesssea.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.player.MAX_USER_PLAYBACK_SPEED
import dev.endlesssea.player.MIN_USER_PLAYBACK_SPEED
import dev.endlesssea.player.USER_PLAYBACK_SPEED_PRESETS
import dev.endlesssea.player.clampUserPlaybackSpeed
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * In-player floating speed selection overlay with fine-grained 0.05× adjustment (0.5× to 3.0×).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerSpeedOverlay(
    viewModel: PlayerViewModel,
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val clamped = clampUserPlaybackSpeed(currentSpeed)
    val pitchCorrection by viewModel.extra.audioPitchCorrection.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .testTag("player_speed_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF00B111C),
            contentColor = Color.White,
            tonalElevation = 10.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Vitesse de lecture",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = "Plage fine de 0,50× à 3,00×",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                    TextButton(
                        onClick = { onSelectSpeed(1.0f) },
                        enabled = abs(clamped - 1.0f) > 0.01f,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("player_speed_reset_btn"),
                    ) {
                        Text("1,0×")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fermer",
                            tint = Color.White,
                        )
                    }
                }

                // Fine adjustment readout + -0.05x / Slider / +0.05x
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val dec = ((clamped - 0.05f) * 20f).roundToInt() / 20f
                                    onSelectSpeed(clampUserPlaybackSpeed(dec))
                                },
                                enabled = clamped > MIN_USER_PLAYBACK_SPEED + 0.01f,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("player_speed_dec_btn"),
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Réduire de 0,05×")
                            }

                            Text(
                                text = "%.2f×".format(clamped),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val inc = ((clamped + 0.05f) * 20f).roundToInt() / 20f
                                    onSelectSpeed(clampUserPlaybackSpeed(inc))
                                },
                                enabled = clamped < MAX_USER_PLAYBACK_SPEED - 0.01f,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("player_speed_inc_btn"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Augmenter de 0,05×")
                            }
                        }

                        Slider(
                            value = clamped,
                            onValueChange = { raw ->
                                val snapped = ((raw * 20f).roundToInt() / 20f)
                                onSelectSpeed(clampUserPlaybackSpeed(snapped))
                            },
                            valueRange = MIN_USER_PLAYBACK_SPEED..MAX_USER_PLAYBACK_SPEED,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_speed_slider"),
                        )
                    }
                }

                // Quick preset chips (0.5x .. 3.0x)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    USER_PLAYBACK_SPEED_PRESETS.forEach { preset ->
                        val label = "%.2f".format(java.util.Locale.US, preset)
                            .trimEnd('0')
                            .trimEnd('.') + "×"
                        FilterChip(
                            selected = abs(clamped - preset) < 0.025f,
                            onClick = { onSelectSpeed(preset) },
                            label = { Text(label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("player_speed_chip_${preset}"),
                        )
                    }
                }

                // Pitch correction shortcut
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { viewModel.extra.setAudioPitchCorrection(!pitchCorrection) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Correction de tonalité",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                        Text(
                            text = "Préserve les voix naturelles hors 1,0×",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.68f),
                        )
                    }
                    Switch(
                        checked = pitchCorrection,
                        onCheckedChange = viewModel.extra::setAudioPitchCorrection,
                    )
                }
            }
        }
    }
}
