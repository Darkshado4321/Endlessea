package dev.endlesssea.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.endlesssea.app.ui.player.themes.CinemaHudTokens
import kotlin.math.roundToLong

data class CinemaHudState(
    val title: String,
    val subtitle: String = "",
    val badgeEngine: String = "Media3",
    val badgeResolution: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLocked: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val picturePresetLabel: String = "Original",
    val audioPresetLabel: String = "Cinéma",
    val accentColor: Color = CinemaHudTokens.AccentCinema,
    val visible: Boolean = true,
)

/**
 * Interface principale du lecteur — Édition Cinéma v3.
 * Minimaliste, lisible, orientée paysage, sans surcharge visuelle.
 */
@Composable
fun CinemaPlayerHud(
    state: CinemaHudState,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onOpenPictureSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onCycleAspect: () -> Unit,
    onCycleSpeed: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = state.visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(220)),
        modifier = modifier.fillMaxSize(),
    ) {
        if (state.isLocked) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                GlassIconButton(
                    icon = Icons.Rounded.Lock,
                    contentDescription = "Déverrouiller le lecteur",
                    onClick = onToggleLock,
                    tint = CinemaHudTokens.AccentWarm,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
            return@AnimatedVisibility
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Dégradé haut discret
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(CinemaHudTokens.ScrimTop, Color.Transparent),
                        ),
                    ),
            )

            // Dégradé bas discret
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, CinemaHudTokens.ScrimBottom),
                        ),
                    ),
            )

            // Barre supérieure
            TopCinemaBar(
                title = state.title,
                subtitle = state.subtitle,
                badgeEngine = state.badgeEngine,
                badgeResolution = state.badgeResolution,
                accentColor = state.accentColor,
                onBack = onBack,
                onEnterPip = onEnterPip,
                onOpenSettings = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )

            // Contrôles centraux
            CenterTransportRow(
                isPlaying = state.isPlaying,
                isBuffering = state.isBuffering,
                accentColor = state.accentColor,
                onSeekBack = { onSeekBy(-10_000L) },
                onPlayPause = onPlayPause,
                onSeekForward = { onSeekBy(10_000L) },
                modifier = Modifier.align(Alignment.Center),
            )

            // Barre inférieure : scrubber + actions rapides
            BottomCinemaBar(
                state = state,
                onSeekTo = onSeekTo,
                onToggleLock = onToggleLock,
                onOpenPictureSheet = onOpenPictureSheet,
                onOpenAudioSheet = onOpenAudioSheet,
                onOpenSubtitles = onOpenSubtitles,
                onCycleAspect = onCycleAspect,
                onCycleSpeed = onCycleSpeed,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun TopCinemaBar(
    title: String,
    subtitle: String,
    badgeEngine: String,
    badgeResolution: String,
    accentColor: Color,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Retour",
            onClick = onBack,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CinemaHudTokens.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = CinemaHudTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (badgeResolution.isNotBlank()) {
                CinemaBadge(text = badgeResolution, color = CinemaHudTokens.AccentWarm)
            }
            if (badgeEngine.isNotBlank()) {
                CinemaBadge(text = badgeEngine, color = accentColor)
            }
        }

        GlassIconButton(
            icon = Icons.Rounded.PictureInPictureAlt,
            contentDescription = "Picture in Picture",
            onClick = onEnterPip,
        )
        GlassIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = "Réglages",
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun CenterTransportRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    onSeekBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekForward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 1.04f,
        animationSpec = tween(160),
        label = "playScale",
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        GlassCircleButton(
            icon = Icons.Rounded.Replay10,
            contentDescription = "Reculer de 10 secondes",
            sizeDp = 52,
            onClick = onSeekBack,
        )

        Box(
            modifier = Modifier
                .size(CinemaHudTokens.CenterPlaySize)
                .scale(playScale)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.90f))
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onPlayPause,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Lecture",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
        }

        GlassCircleButton(
            icon = Icons.Rounded.Forward10,
            contentDescription = "Avancer de 10 secondes",
            sizeDp = 52,
            onClick = onSeekForward,
        )
    }
}

@Composable
private fun BottomCinemaBar(
    state: CinemaHudState,
    onSeekTo: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onOpenPictureSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onCycleAspect: () -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = state.durationMs.coerceAtLeast(1L)
    val liveFraction = (state.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val shownFraction = if (dragging) dragFraction else liveFraction
    val shownPositionMs = if (dragging) (dragFraction * safeDuration).roundToLong() else state.positionMs

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = formatCinemaTime(shownPositionMs),
                color = CinemaHudTokens.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )

            Slider(
                value = shownFraction,
                onValueChange = {
                    dragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    val target = (dragFraction * safeDuration).roundToLong()
                    dragging = false
                    onSeekTo(target)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = state.accentColor,
                    inactiveTrackColor = CinemaHudTokens.TrackBackground,
                ),
                modifier = Modifier.weight(1f),
            )

            Text(
                text = formatCinemaTime(state.durationMs),
                color = CinemaHudTokens.TextSecondary,
                fontSize = 12.sp,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(
                    icon = Icons.Rounded.AutoAwesome,
                    label = state.picturePresetLabel,
                    accentColor = state.accentColor,
                    onClick = onOpenPictureSheet,
                )
                ActionChip(
                    icon = Icons.Rounded.GraphicEq,
                    label = state.audioPresetLabel,
                    accentColor = CinemaHudTokens.AccentSuccess,
                    onClick = onOpenAudioSheet,
                )
                ActionChip(
                    icon = Icons.Rounded.ClosedCaption,
                    label = "ST",
                    onClick = onOpenSubtitles,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(
                    icon = Icons.Rounded.Speed,
                    label = "${formatSpeed(state.playbackSpeed)}×",
                    onClick = onCycleSpeed,
                )
                ActionChip(
                    icon = Icons.Rounded.AspectRatio,
                    label = "Format",
                    onClick = onCycleAspect,
                )
                GlassIconButton(
                    icon = Icons.Rounded.LockOpen,
                    contentDescription = "Verrouiller",
                    onClick = onToggleLock,
                )
            }
        }
    }
}

@Composable
private fun CinemaBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CinemaHudTokens.PillShape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.45f), CinemaHudTokens.PillShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = CinemaHudTokens.TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ActionChip(
    icon: ImageVector,
    label: String,
    accentColor: Color = CinemaHudTokens.TextPrimary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CinemaHudTokens.PillShape)
            .background(CinemaHudTokens.GlassSurface)
            .border(1.dp, CinemaHudTokens.GlassBorder, CinemaHudTokens.PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = CinemaHudTokens.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = CinemaHudTokens.TextPrimary,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(CinemaHudTokens.ControlButtonSize)
            .clip(CircleShape)
            .background(CinemaHudTokens.GlassSurface)
            .border(1.dp, CinemaHudTokens.GlassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    sizeDp: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(CinemaHudTokens.GlassSurface)
            .border(1.dp, CinemaHudTokens.GlassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = CinemaHudTokens.TextPrimary,
            modifier = Modifier.size((sizeDp * 0.52f).dp),
        )
    }
}

private fun formatCinemaTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) speed.toInt().toString() else "%.2f".format(speed).trimEnd('0')
}
