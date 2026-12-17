package dev.endlesssea.app.ui.player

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.ui.player.themes.CinemaHudTokens
import dev.endlesssea.player.AudioProcessingConfig
import dev.endlesssea.player.EqPreset
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Panneau Audio & Égaliseur Cinéma v3 :
 * - Préréglages en 1 tap (Cinéma, Voix claires, Basses, Nuit, Anime & OST, Plat)
 * - Boost loudness protégé contre la saturation + spatialisation (Virtualizer)
 * - Mode Nuit (compresseur DRC) + synchro audio en millisecondes
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemaAudioSheet(
    config: AudioProcessingConfig,
    audioDelayMs: Long,
    onConfigChange: (AudioProcessingConfig) -> Unit,
    onAudioDelayChange: (Long) -> Unit,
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
                        text = "Son & Égaliseur Cinéma",
                        color = CinemaHudTokens.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (config.eqEnabled) "Traitement audio actif (${config.eqPreset.label})" else "Traitement audio désactivé",
                        color = CinemaHudTokens.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = config.eqEnabled,
                    onCheckedChange = { onConfigChange(config.copy(eqEnabled = it)) },
                )
            }

            // Préréglages EQ
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                    val selected = config.eqPreset == preset && config.eqEnabled
                    Text(
                        text = preset.label,
                        color = if (selected) Color.White else CinemaHudTokens.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(CinemaHudTokens.PillShape)
                            .background(
                                if (selected) CinemaHudTokens.AccentSuccess.copy(alpha = 0.25f)
                                else CinemaHudTokens.GlassSurface,
                            )
                            .border(
                                1.dp,
                                if (selected) CinemaHudTokens.AccentSuccess else CinemaHudTokens.GlassBorder,
                                CinemaHudTokens.PillShape,
                            )
                            .clickable {
                                onConfigChange(
                                    config.copy(
                                        eqEnabled = true,
                                        eqPreset = preset,
                                        drcEnabled = preset == EqPreset.NIGHT_MODE,
                                    ),
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            // Boost de volume protégé & Spatialisation
            AudioSliderRow(
                label = "Clarté & volume (limité sans écrêtage)",
                valueText = "${config.boostPercent - 100}%",
                value = (config.boostPercent - 100).toFloat(),
                range = 0f..100f,
                onValueChange = {
                    onConfigChange(config.copy(eqEnabled = true, boostPercent = 100 + it.roundToInt()))
                },
            )
            AudioSliderRow(
                label = "Spatialisation surround",
                valueText = "${(config.spatialStrength / 10f).roundToInt()}%",
                value = config.spatialStrength.toFloat(),
                range = 0f..1000f,
                onValueChange = {
                    onConfigChange(config.copy(eqEnabled = true, spatialStrength = it.roundToInt()))
                },
            )
            AudioSliderRow(
                label = "Décalage audio (synchro)",
                valueText = "%+d ms".format(audioDelayMs),
                value = audioDelayMs.toFloat(),
                range = -1000f..1000f,
                onValueChange = {
                    onAudioDelayChange(it.roundToLong())
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Compresseur mode Nuit",
                        color = CinemaHudTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Atténue les explosions, garde les voix lisibles",
                        color = CinemaHudTokens.TextSecondary,
                        fontSize = 11.sp,
                    )
                }
                Switch(
                    checked = config.drcEnabled,
                    onCheckedChange = { onConfigChange(config.copy(eqEnabled = true, drcEnabled = it)) },
                )
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinemaHudTokens.AccentCinema),
                shape = CinemaHudTokens.PillShape,
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Text("Fermer", color = Color.White, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AudioSliderRow(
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
            Text(text = valueText, color = CinemaHudTokens.AccentSuccess, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = CinemaHudTokens.AccentSuccess,
                inactiveTrackColor = CinemaHudTokens.TrackBackground,
            ),
        )
    }
}
