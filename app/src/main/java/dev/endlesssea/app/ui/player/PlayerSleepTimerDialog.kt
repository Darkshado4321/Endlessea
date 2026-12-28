package dev.endlesssea.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.endlesssea.player.formatSleepRemaining

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerSleepTimerDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val sleepState by viewModel.sleepTimerState.collectAsState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("player_sleep_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (sleepState.active) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Bedtime,
                                contentDescription = null,
                                tint = if (sleepState.active) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Minuterie de veille",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = when {
                                sleepState.stopAtEndOfItem -> "Pause automatique en fin d'épisode"
                                sleepState.active -> "Pause dans ${formatSleepRemaining(sleepState.remainingMs)}"
                                else -> "Met la lecture en pause automatiquement"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (sleepState.active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Fermer")
                    }
                }

                if (sleepState.active && !sleepState.stopAtEndOfItem) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            FilledTonalIconButton(
                                onClick = { viewModel.extendSleep(-5) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Retirer 5 minutes")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = formatSleepRemaining(sleepState.remainingMs),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("player_sleep_countdown_text")
                                        .semantics { liveRegion = LiveRegionMode.Polite },
                                )
                                Text(
                                    text = "Temps restant",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { viewModel.extendSleep(5) },
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Ajouter 5 minutes")
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !sleepState.active,
                        onClick = { viewModel.cancelSleep() },
                        enabled = sleepState.active,
                        label = { Text("Arrêt") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("player_sleep_chip_0"),
                    )
                    listOf(15, 30, 45, 60, 90).forEach { min ->
                        FilterChip(
                            selected = sleepState.active && !sleepState.stopAtEndOfItem && sleepState.durationMinutes == min,
                            onClick = { viewModel.scheduleSleep(min) },
                            label = { Text("$min min") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sleep_chip_$min"),
                        )
                    }
                    FilterChip(
                        selected = sleepState.stopAtEndOfItem,
                        onClick = { viewModel.scheduleSleepEndOfEpisode() },
                        label = { Text("Fin d'épisode") },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_sleep_chip_eoe"),
                    )
                }
            }
        }
    }
}
