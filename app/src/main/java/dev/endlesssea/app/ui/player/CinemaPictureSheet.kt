package dev.endlesssea.app.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.ui.player.themes.CinemaHudTokens
import dev.endlesssea.player.CinemaPicturePreset
import dev.endlesssea.player.LiveVideoSettings

/**
 * Panneau de réglage Image Cinéma v3.1 avec aperçu interactif Avant / Après.
 * - Aperçu live en haut (supporte une capture du film en cours ou une scène cinéma de démonstration)
 * - Préréglages en 1 tap (Cinéma, Cinéma Net+, Anime HD, Éclatant, Nuit, Naturel, Original)
 * - Agrandissement GPU (Auto / 720p / 1080p / 1440p / 4K)
 * - Curseurs fins : Netteté RCAS, Contraste, Saturation, Température, Gamma, Vignette
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaPictureSheet(
    settings: LiveVideoSettings,
    activePreset: CinemaPicturePreset,
    previewBitmap: Bitmap? = null,
    onSelectPreset: (CinemaPicturePreset) -> Unit,
    onSettingsChange: (LiveVideoSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CinemaHudTokens.GlassSurfaceElevated,
        shape = CinemaHudTokens.SheetShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Image & Shaders Cinéma",
                        color = CinemaHudTokens.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = activePreset.subtitle,
                        color = CinemaHudTokens.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                TextButton(onClick = { onSelectPreset(CinemaPicturePreset.ORIGINAL) }) {
                    Text("Réinitialiser", color = CinemaHudTokens.AccentCinema)
                }
            }

            // Aperçu interactif Avant / Après
            CinemaPreviewCard(
                settings = settings,
                previewBitmap = previewBitmap,
            )

            // Rangée de préréglages
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CinemaPicturePreset.entries.forEach { preset ->
                    val selected = preset == activePreset
                    Column(
                        modifier = Modifier
                            .clip(CinemaHudTokens.CardShape)
                            .background(
                                if (selected) CinemaHudTokens.AccentCinema.copy(alpha = 0.24f)
                                else CinemaHudTokens.GlassSurface,
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) CinemaHudTokens.AccentCinema else CinemaHudTokens.GlassBorder,
                                shape = CinemaHudTokens.CardShape,
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = preset.label,
                            color = CinemaHudTokens.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }

            // Agrandissement (Upscaling)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Agrandissement GPU (Upscaling)",
                    color = CinemaHudTokens.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val heights = listOf(0 to "Auto", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K")
                    heights.forEach { (h, label) ->
                        val selected = settings.targetHeight == h
                        Text(
                            text = label,
                            color = if (selected) Color.White else CinemaHudTokens.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CinemaHudTokens.PillShape)
                                .background(
                                    if (selected) CinemaHudTokens.AccentWarm.copy(alpha = 0.30f)
                                    else CinemaHudTokens.GlassSurface,
                                )
                                .border(
                                    1.dp,
                                    if (selected) CinemaHudTokens.AccentWarm else CinemaHudTokens.GlassBorder,
                                    CinemaHudTokens.PillShape,
                                )
                                .clickable { onSettingsChange(settings.copy(targetHeight = h)) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // Curseurs d'image principaux
            PictureSliderRow(
                label = "Netteté RCAS (anti-halo)",
                valueText = "%.0f%%".format(settings.sharpness * 100f),
                value = settings.sharpness,
                range = 0f..1.5f,
                onValueChange = { onSettingsChange(settings.copy(sharpness = it)) },
            )
            PictureSliderRow(
                label = "Contraste",
                valueText = "%.2f".format(settings.contrast),
                value = settings.contrast,
                range = 0.5f..1.5f,
                onValueChange = { onSettingsChange(settings.copy(contrast = it)) },
            )
            PictureSliderRow(
                label = "Saturation",
                valueText = "%+.0f%%".format(settings.saturation * 100f),
                value = settings.saturation,
                range = -0.5f..0.6f,
                onValueChange = { onSettingsChange(settings.copy(saturation = it)) },
            )
            PictureSliderRow(
                label = "Température",
                valueText = if (settings.temperature >= 0f) "Chaud %.0f%%".format(settings.temperature * 100f)
                else "Froid %.0f%%".format(-settings.temperature * 100f),
                value = settings.temperature,
                range = -0.5f..0.5f,
                onValueChange = { onSettingsChange(settings.copy(temperature = it)) },
            )
            PictureSliderRow(
                label = "Gamma",
                valueText = "%.2f".format(settings.gamma),
                value = settings.gamma,
                range = 0.7f..1.5f,
                onValueChange = { onSettingsChange(settings.copy(gamma = it)) },
            )
            PictureSliderRow(
                label = "Vignette cinéma",
                valueText = "%.0f%%".format(settings.vignette * 100f),
                value = settings.vignette,
                range = 0f..0.6f,
                onValueChange = { onSettingsChange(settings.copy(vignette = it)) },
            )

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinemaHudTokens.AccentCinema),
                shape = CinemaHudTokens.PillShape,
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Text("Appliquer & Fermer", color = Color.White, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PictureSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, color = CinemaHudTokens.TextPrimary, fontSize = 13.sp)
            Text(text = valueText, color = CinemaHudTokens.AccentCinema, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = CinemaHudTokens.AccentCinema,
                inactiveTrackColor = CinemaHudTokens.TrackBackground,
            ),
        )
    }
}
