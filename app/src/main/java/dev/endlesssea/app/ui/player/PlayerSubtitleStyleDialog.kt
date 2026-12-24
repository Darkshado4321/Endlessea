package dev.endlesssea.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.endlesssea.app.ui.theme.contrastForeground
import dev.endlesssea.player.MAX_SUBTITLE_SCALE
import dev.endlesssea.player.MIN_SUBTITLE_SCALE
import dev.endlesssea.player.SUBTITLE_TEXT_COLOR_PRESETS
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Subtitle customization dialog inside the video player :
 * font size, text color swatches, background opacity, vertical position, and live preview.
 */
@Composable
internal fun PlayerSubtitleStyleDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val prefs = viewModel.appPrefs
    val subScale by prefs.subScale.collectAsState()
    val subBgAlpha by prefs.subBgAlpha.collectAsState()
    val subBottom by prefs.subBottom.collectAsState()
    val subTextColor by prefs.subTextColor.collectAsState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(680.dp))
                .testTag("player_subtitle_style_dialog"),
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
                                imageVector = Icons.Filled.FormatSize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Apparence des sous-titres",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Taille ${(subScale * 100).roundToInt()} % · Fond $subBgAlpha %",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    IconButton(
                        onClick = { prefs.resetSubtitleAppearance() },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("player_sub_style_reset"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Réinitialiser le style",
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("player_sub_style_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fermer",
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Live Cinema Preview Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF101B2D),
                                        Color(0xFF1E324D),
                                        Color(0xFF0E1624),
                                    ),
                                ),
                            )
                            .padding(horizontal = 16.dp)
                            .padding(bottom = (subBottom * 1.1f).coerceIn(4f, 44f).dp, top = 12.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = (subBgAlpha / 100f).coerceIn(0f, 1f)),
                        ) {
                            Text(
                                text = "Les sous-titres restent nets et lisibles.",
                                color = Color(subTextColor),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = (15f * subScale).sp,
                                    lineHeight = (20f * subScale).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.9f),
                                        offset = Offset(1.5f, 1.5f),
                                        blurRadius = 4f,
                                    ),
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // 1. Font Size
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Taille de police",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${(subScale * 100).roundToInt()} %",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = subScale,
                            onValueChange = { raw ->
                                val snapped = (raw * 20f).roundToInt() / 20f
                                prefs.setSubScale(snapped)
                            },
                            valueRange = MIN_SUBTITLE_SCALE..MAX_SUBTITLE_SCALE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_sub_size_slider"),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                0.8f to "Petit",
                                1.0f to "Normal",
                                1.3f to "Grand",
                                1.7f to "Très grand",
                            ).forEach { (presetScale, label) ->
                                FilterChip(
                                    selected = abs(subScale - presetScale) < 0.04f,
                                    onClick = { prefs.setSubScale(presetScale) },
                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("player_sub_size_chip_$presetScale"),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // 2. Text Color Swatches
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val activeColorName = SUBTITLE_TEXT_COLOR_PRESETS.firstOrNull { it.argb == subTextColor }?.label ?: "Personnalisée"
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Couleur du texte",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = activeColorName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SUBTITLE_TEXT_COLOR_PRESETS.forEach { preset ->
                                val selected = preset.argb == subTextColor
                                val swatchColor = Color(preset.argb)
                                Surface(
                                    shape = CircleShape,
                                    color = swatchColor,
                                    border = BorderStroke(
                                        width = if (selected) 3.dp else 1.5.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    shadowElevation = if (selected) 4.dp else 0.dp,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { prefs.setSubTextColor(preset.argb) }
                                        .semantics { contentDescription = preset.label }
                                        .testTag("player_sub_color_${preset.id}"),
                                ) {
                                    if (selected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = contrastForeground(swatchColor),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // 3. Background Opacity
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Opacité de l'arrière-plan",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "$subBgAlpha %",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = subBgAlpha.toFloat(),
                            onValueChange = { prefs.setSubBgAlpha(it.roundToInt()) },
                            valueRange = 0f..100f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_sub_bg_slider"),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                0 to "0 %",
                                25 to "25 %",
                                50 to "50 %",
                                75 to "75 %",
                                100 to "100 %",
                            ).forEach { (alphaPct, label) ->
                                FilterChip(
                                    selected = subBgAlpha == alphaPct,
                                    onClick = { prefs.setSubBgAlpha(alphaPct) },
                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("player_sub_bg_chip_$alphaPct"),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // 4. Bottom Margin / Vertical Position
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Hauteur depuis le bas",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "$subBottom %",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = subBottom.toFloat(),
                            onValueChange = { prefs.setSubBottom(it.roundToInt()) },
                            valueRange = 2f..40f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_sub_bottom_slider"),
                        )
                    }
                }
            }
        }
    }
}
