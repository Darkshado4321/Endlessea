package dev.endlesssea.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Floating non-blocking live synchronization mini-bar for independent
 * Subtitle and Audio timing offsets (-500 ms, -100 ms, 0 ms, +100 ms, +500 ms),
 * persisted per media title.
 */
@Composable
internal fun QuickSyncMiniBar(
    subtitleDelayMs: Long,
    audioDelayMs: Long,
    onShiftSubtitle: (Long) -> Unit,
    onResetSubtitle: () -> Unit,
    onShiftAudio: (Long) -> Unit,
    onResetAudio: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = Sous-titres, 1 = Audio
    val currentDelay = if (mode == 0) subtitleDelayMs else audioDelayMs
    val formattedDelay = when {
        currentDelay == 0L -> "0 ms"
        currentDelay > 0L -> "+$currentDelay ms"
        else -> "$currentDelay ms"
    }

    Surface(
        modifier = modifier
            .widthIn(max = 560.dp)
            .testTag("quick_sync_minibar"),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xD80A101B),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Subtitles,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Sous-titres", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("quick_sync_tab_sub"),
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Audio", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("quick_sync_tab_audio"),
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (currentDelay == 0L) Color.White.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                ) {
                    Text(
                        text = formattedDelay,
                        color = if (currentDelay == 0L) Color.White else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("quick_sync_value"),
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("quick_sync_close_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Fermer la synchro rapide",
                        tint = Color.White,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SyncStepButton("-500 ms", tag = "quick_sync_minus_500") {
                    if (mode == 0) onShiftSubtitle(-500L) else onShiftAudio(-500L)
                }
                SyncStepButton("-100 ms", tag = "quick_sync_minus_100") {
                    if (mode == 0) onShiftSubtitle(-100L) else onShiftAudio(-100L)
                }
                SyncStepButton("0 ms", highlighted = currentDelay == 0L, tag = "quick_sync_reset") {
                    if (mode == 0) onResetSubtitle() else onResetAudio()
                }
                SyncStepButton("+100 ms", tag = "quick_sync_plus_100") {
                    if (mode == 0) onShiftSubtitle(100L) else onShiftAudio(100L)
                }
                SyncStepButton("+500 ms", tag = "quick_sync_plus_500") {
                    if (mode == 0) onShiftSubtitle(500L) else onShiftAudio(500L)
                }
            }
        }
    }
}

@Composable
private fun SyncStepButton(
    label: String,
    highlighted: Boolean = false,
    tag: String,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (highlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            } else {
                Color.White.copy(alpha = 0.12f)
            },
            contentColor = Color.White,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag(tag),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
