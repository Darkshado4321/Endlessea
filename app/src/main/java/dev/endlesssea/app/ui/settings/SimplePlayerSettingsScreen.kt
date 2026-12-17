package dev.endlesssea.app.ui.settings

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.ui.player.CinemaPreviewCard
import dev.endlesssea.app.ui.player.themes.CinemaHudTokens
import dev.endlesssea.player.AudioProcessingConfig
import dev.endlesssea.player.CinemaPicturePreset
import dev.endlesssea.player.EqPreset
import dev.endlesssea.player.LiveVideoSettings
import kotlin.math.roundToInt

enum class SimpleEngineChoice(val label: String, val hint: String) {
    AUTO("Auto", "Choisit le meilleur moteur"),
    MEDIA3("Media3", "Rapide et léger"),
    LIBMPV("libmpv", "Rendu avancé & ASS/SSA"),
}

data class SimplePlayerSettingsState(
    val engineChoice: SimpleEngineChoice = SimpleEngineChoice.AUTO,
    val libMpvInstalled: Boolean = false,
    val videoSettings: LiveVideoSettings = CinemaPicturePreset.CINEMA.settings,
    val picturePreset: CinemaPicturePreset = CinemaPicturePreset.CINEMA,
    val audioConfig: AudioProcessingConfig = AudioProcessingConfig(eqEnabled = true, eqPreset = EqPreset.CINEMA),
    val defaultSpeed: Float = 1.0f,
    val seekStepSeconds: Int = 10,
    val autoSkipIntro: Boolean = true,
    val subtitleScale: Float = 1.0f,
    val batterySaverUpscale: Boolean = false,
)

/**
 * Écran simplifié des paramètres du LECTEUR — Endless Sea v3.2.
 * Zéro jargon technique, aperçu Avant / Après en direct en haut de la page :
 * 1. Aperçu cinéma interactif + modes d'image en 1 clic
 * 2. Agrandissement GPU (upscaling) & netteté RCAS
 * 3. Son cinéma & égaliseur simplifié
 * 4. Moteur de lecture (Media3 / libmpv à la demande)
 * 5. Confort de lecture (vitesse, saut ±10s, intros, sous-titres)
 */
@Composable
fun SimplePlayerSettingsScreen(
    state: SimplePlayerSettingsState,
    previewBitmap: Bitmap? = null,
    onEngineChoiceChange: (SimpleEngineChoice) -> Unit,
    onDownloadLibMpv: () -> Unit,
    onSelectPicturePreset: (CinemaPicturePreset) -> Unit,
    onVideoSettingsChange: (LiveVideoSettings) -> Unit,
    onAudioConfigChange: (AudioProcessingConfig) -> Unit,
    onDefaultSpeedChange: (Float) -> Unit,
    onSeekStepChange: (Int) -> Unit,
    onToggleAutoSkipIntro: (Boolean) -> Unit,
    onSubtitleScaleChange: (Float) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070A11)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Réglages du lecteur",
                    color = CinemaHudTokens.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Image cinéma, son, vitesse et moteur — tout au même endroit",
                    color = CinemaHudTokens.TextSecondary,
                    fontSize = 13.sp,
                )
            }
        }

        // 1. Aperçu Avant / Après en direct
        item {
            SettingsCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Aperçu & style d'image",
                subtitle = state.picturePreset.subtitle,
                accentColor = CinemaHudTokens.AccentCinema,
            ) {
                CinemaPreviewCard(
                    settings = state.videoSettings,
                    previewBitmap = previewBitmap,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CinemaPicturePreset.entries.forEach { preset ->
                        ChoiceChipPill(
                            label = preset.label,
                            selected = state.picturePreset == preset,
                            accentColor = CinemaHudTokens.AccentCinema,
                            onClick = { onSelectPicturePreset(preset) },
                        )
                    }
                }
            }
        }

        // 2. Agrandissement & netteté
        item {
            SettingsCard(
                icon = Icons.Rounded.Tune,
                title = "Agrandissement & netteté",
                subtitle = "Rend les films plus nets sans halos",
                accentColor = CinemaHudTokens.AccentWarm,
            ) {
                Text(
                    text = "Résolution cible (Upscaling GPU)",
                    color = CinemaHudTokens.TextSecondary,
                    fontSize = 12.sp,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0 to "Auto", 720 to "720p", 1080 to "1080p", 1440 to "1440p", 2160 to "4K").forEach { (h, label) ->
                        ChoiceChipPill(
                            label = label,
                            selected = state.videoSettings.targetHeight == h,
                            accentColor = CinemaHudTokens.AccentWarm,
                            onClick = { onVideoSettingsChange(state.videoSettings.copy(targetHeight = h)) },
                        )
                    }
                }

                SettingsSlider(
                    label = "Netteté cinéma (RCAS)",
                    valueText = "${(state.videoSettings.sharpness * 100f).roundToInt()}%",
                    value = state.videoSettings.sharpness,
                    range = 0f..1.5f,
                    accentColor = CinemaHudTokens.AccentWarm,
                    onValueChange = { onVideoSettingsChange(state.videoSettings.copy(sharpness = it)) },
                )

                SettingsToggleRow(
                    title = "Lisser les dégradés sombres (Deband)",
                    subtitle = "Évite les blocs de compression dans les scènes de nuit",
                    checked = state.videoSettings.debandMode > 0,
                    onCheckedChange = {
                        onVideoSettingsChange(state.videoSettings.copy(debandMode = if (it) 1 else 0))
                    },
                )

                SettingsToggleRow(
                    title = "Protection batterie / chauffe",
                    subtitle = "Réduit l'agrandissement si le téléphone chauffe",
                    checked = state.batterySaverUpscale,
                    onCheckedChange = onToggleBatterySaver,
                )
            }
        }

        // 3. Son cinéma
        item {
            SettingsCard(
                icon = Icons.Rounded.GraphicEq,
                title = "Son cinéma",
                subtitle = if (state.audioConfig.eqEnabled) "Actif · ${state.audioConfig.eqPreset.label}" else "Désactivé",
                accentColor = CinemaHudTokens.AccentSuccess,
            ) {
                SettingsToggleRow(
                    title = "Amélioration audio",
                    subtitle = "Égaliseur doux, voix claires et protection anti-saturation",
                    checked = state.audioConfig.eqEnabled,
                    onCheckedChange = { onAudioConfigChange(state.audioConfig.copy(eqEnabled = it)) },
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                        ChoiceChipPill(
                            label = preset.label,
                            selected = state.audioConfig.eqEnabled && state.audioConfig.eqPreset == preset,
                            accentColor = CinemaHudTokens.AccentSuccess,
                            onClick = {
                                onAudioConfigChange(
                                    state.audioConfig.copy(
                                        eqEnabled = true,
                                        eqPreset = preset,
                                        drcEnabled = preset == EqPreset.NIGHT_MODE,
                                    ),
                                )
                            },
                        )
                    }
                }

                SettingsSlider(
                    label = "Boost volume & clarté",
                    valueText = "${state.audioConfig.boostPercent - 100}%",
                    value = (state.audioConfig.boostPercent - 100).toFloat(),
                    range = 0f..100f,
                    accentColor = CinemaHudTokens.AccentSuccess,
                    onValueChange = {
                        onAudioConfigChange(state.audioConfig.copy(eqEnabled = true, boostPercent = 100 + it.roundToInt()))
                    },
                )

                SettingsToggleRow(
                    title = "Mode Nuit (compresseur doux)",
                    subtitle = "Atténue les sons forts, garde les dialogues audibles",
                    checked = state.audioConfig.drcEnabled,
                    onCheckedChange = {
                        onAudioConfigChange(state.audioConfig.copy(eqEnabled = true, drcEnabled = it))
                    },
                )
            }
        }

        // 4. Moteur vidéo (Media3 / libmpv)
        item {
            SettingsCard(
                icon = Icons.Rounded.PlayCircle,
                title = "Moteur de lecture",
                subtitle = "Media3 est inclus ; libmpv (~10 Mo) est optionnel",
                accentColor = CinemaHudTokens.AccentCinema,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SimpleEngineChoice.entries.forEach { choice ->
                        val selected = state.engineChoice == choice
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CinemaHudTokens.CardShape)
                                .background(
                                    if (selected) CinemaHudTokens.AccentCinema.copy(alpha = 0.22f)
                                    else Color(0xFF0E1420),
                                )
                                .border(
                                    1.dp,
                                    if (selected) CinemaHudTokens.AccentCinema else CinemaHudTokens.GlassBorder,
                                    CinemaHudTokens.CardShape,
                                )
                                .clickable { onEngineChoiceChange(choice) }
                                .padding(10.dp),
                        ) {
                            Text(choice.label, color = CinemaHudTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(choice.hint, color = CinemaHudTokens.TextSecondary, fontSize = 10.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CinemaHudTokens.CardShape)
                        .background(
                            if (state.libMpvInstalled) CinemaHudTokens.AccentSuccess.copy(alpha = 0.14f)
                            else CinemaHudTokens.AccentCinema.copy(alpha = 0.14f),
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (state.libMpvInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = null,
                        tint = if (state.libMpvInstalled) CinemaHudTokens.AccentSuccess else CinemaHudTokens.AccentCinema,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.libMpvInstalled) "Lecteur avancé libmpv installé" else "Lecteur avancé libmpv",
                            color = CinemaHudTokens.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (state.libMpvInstalled) "Sous-titres ASS/SSA et shaders mpv prêts"
                            else "Téléchargement unique (~10 Mo) vérifié par SHA-256",
                            color = CinemaHudTokens.TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    if (!state.libMpvInstalled) {
                        Button(
                            onClick = onDownloadLibMpv,
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaHudTokens.AccentCinema),
                            shape = CinemaHudTokens.PillShape,
                        ) {
                            Text("Installer", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 5. Confort de lecture & sous-titres
        item {
            SettingsCard(
                icon = Icons.Rounded.Subtitles,
                title = "Confort & sous-titres",
                subtitle = "Vitesse, saut rapide et taille du texte",
                accentColor = CinemaHudTokens.AccentCinema,
            ) {
                SettingsSlider(
                    label = "Vitesse par défaut",
                    valueText = "%.2f×".format(state.defaultSpeed).trimEnd('0').trimEnd('.'),
                    value = state.defaultSpeed,
                    range = 0.5f..2.0f,
                    accentColor = CinemaHudTokens.AccentCinema,
                    onValueChange = onDefaultSpeedChange,
                )

                Text(
                    text = "Double-tap avance / recul",
                    color = CinemaHudTokens.TextSecondary,
                    fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        ChoiceChipPill(
                            label = "${sec}s",
                            selected = state.seekStepSeconds == sec,
                            accentColor = CinemaHudTokens.AccentCinema,
                            onClick = { onSeekStepChange(sec) },
                        )
                    }
                }

                SettingsSlider(
                    label = "Taille des sous-titres",
                    valueText = "${(state.subtitleScale * 100f).roundToInt()}%",
                    value = state.subtitleScale,
                    range = 0.7f..1.6f,
                    accentColor = CinemaHudTokens.AccentCinema,
                    onValueChange = onSubtitleScaleChange,
                )

                SettingsToggleRow(
                    title = "Sauter intros et génériques",
                    subtitle = "Utilise AniSkip / TheIntroDB automatiquement",
                    checked = state.autoSkipIntro,
                    onCheckedChange = onToggleAutoSkipIntro,
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CinemaHudTokens.CardShape)
            .background(CinemaHudTokens.GlassSurface)
            .border(1.dp, CinemaHudTokens.GlassBorder, CinemaHudTokens.CardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, color = CinemaHudTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = CinemaHudTokens.TextSecondary, fontSize = 11.sp)
            }
        }
        content()
    }
}

@Composable
private fun ChoiceChipPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = if (selected) Color.White else CinemaHudTokens.TextSecondary,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(CinemaHudTokens.PillShape)
            .background(if (selected) accentColor.copy(alpha = 0.28f) else Color(0xFF0E1420))
            .border(
                1.dp,
                if (selected) accentColor else CinemaHudTokens.GlassBorder,
                CinemaHudTokens.PillShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
    )
}

@Composable
private fun SettingsSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = CinemaHudTokens.TextPrimary, fontSize = 13.sp)
            Text(valueText, color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = CinemaHudTokens.TrackBackground,
            ),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = CinemaHudTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = CinemaHudTokens.TextSecondary, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
