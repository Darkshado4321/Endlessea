package dev.endlesssea.app.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.player.themes.fmtTime
import dev.endlesssea.player.AmbientConfig
import dev.endlesssea.player.AmbientStyle
import dev.endlesssea.player.AudioVisualizerStyle
import dev.endlesssea.player.PlayerStats
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AmbientBackdropOverlay(
    config: AmbientConfig,
    isPlaying: Boolean,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    if (!config.enabled) return
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val pulse by rememberInfiniteTransition(label = "ambient").animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(7200, easing = LinearEasing), RepeatMode.Restart),
        label = "ambientPulse",
    )
    val phase = if (isPlaying) pulse + (positionMs % 10_000L) / 10_000f else 0.4f
    val alpha = (0.28f + config.intensity * 0.48f).coerceIn(0.15f, 0.78f)
    val spread = config.spread.coerceIn(0.3f, 1.5f)

    Canvas(modifier.fillMaxSize()) {
        val cx = size.width * (0.5f + 0.14f * cos(phase))
        val cy = size.height * (0.5f + 0.12f * sin(phase * 0.7f))
        val r = maxOf(size.width, size.height) * 0.55f * spread
        when (config.style) {
            AmbientStyle.GLOW, AmbientStyle.AMBILIGHT -> {
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(accent.copy(alpha = alpha), secondary.copy(alpha = alpha * 0.45f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r,
                    ),
                )
            }
            AmbientStyle.CINEMA -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(accent.copy(alpha = alpha * 0.55f), Color.Transparent, secondary.copy(alpha = alpha * 0.55f)),
                    ),
                )
            }
            AmbientStyle.ECHO -> {
                listOf(0.45f, 0.72f, 0.95f).forEachIndexed { i, scale ->
                    drawCircle(
                        color = (if (i % 2 == 0) accent else secondary).copy(alpha = alpha * (0.4f - i * 0.1f)),
                        radius = (minOf(size.width, size.height) * 0.42f * scale * spread),
                        center = Offset(size.width / 2f, size.height / 2f),
                    )
                }
            }
            AmbientStyle.MIRROR -> {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(accent.copy(alpha = alpha * 0.5f), Color.Transparent, accent.copy(alpha = alpha * 0.5f)),
                    ),
                )
            }
            AmbientStyle.YO -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = alpha * 0.75f), Color.Transparent), radius = r * 0.75f, center = Offset(0f, 0f)),
                    radius = r * 0.75f,
                    center = Offset(0f, 0f),
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(secondary.copy(alpha = alpha * 0.75f), Color.Transparent), radius = r * 0.75f, center = Offset(size.width, size.height)),
                    radius = r * 0.75f,
                    center = Offset(size.width, size.height),
                )
            }
        }
    }
}

@Composable
internal fun AudioVisualizerOverlay(
    style: AudioVisualizerStyle,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    if (style == AudioVisualizerStyle.OFF) return
    val accent = MaterialTheme.colorScheme.primary
    val t by rememberInfiniteTransition(label = "vis").animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "visT",
    )
    val activeT = if (isPlaying) t else 0f
    Canvas(modifier.fillMaxWidth().height(92.dp).padding(horizontal = 24.dp)) {
        when (style) {
            AudioVisualizerStyle.CUBOID -> {
                val count = 28
                val w = size.width / (count * 1.45f)
                for (i in 0 until count) {
                    val norm = 0.25f + 0.75f * abs(sin(activeT + i * 0.45f))
                    val bh = size.height * norm
                    drawRoundRect(
                        color = accent.copy(alpha = 0.55f),
                        topLeft = Offset(i * (w * 1.45f), size.height - bh),
                        size = Size(w, bh),
                        cornerRadius = CornerRadius(w / 3f),
                    )
                }
            }
            AudioVisualizerStyle.BLOB -> {
                val r = size.height * (0.35f + 0.12f * abs(sin(activeT)))
                drawCircle(accent.copy(alpha = 0.26f), radius = r * 1.45f, center = Offset(size.width / 2f, size.height / 2f))
                drawCircle(accent.copy(alpha = 0.50f), radius = r, center = Offset(size.width / 2f, size.height / 2f))
            }
            AudioVisualizerStyle.GALAXY -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                for (i in 0 until 24) {
                    val ang = activeT + i * 0.26f
                    val dist = (i / 24f) * size.height * 0.48f
                    drawCircle(accent.copy(alpha = 0.65f), radius = 3.5f, center = Offset(cx + cos(ang) * dist * 2f, cy + sin(ang) * dist))
                }
            }
            AudioVisualizerStyle.PARTICLE -> {
                for (i in 0 until 22) {
                    val x = (i + 0.5f) / 22f * size.width
                    val y = size.height * (0.5f + 0.38f * sin(activeT * 1.4f + i))
                    drawCircle(accent.copy(alpha = 0.65f), radius = 5f, center = Offset(x, y))
                }
            }
            AudioVisualizerStyle.OFF -> Unit
        }
    }
}

@Composable
internal fun SyncedLyricsOverlay(
    track: LyricsTrack?,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    if (track == null) return
    val currentLine = if (track.syncedLines.isNotEmpty()) {
        track.syncedLines.lastOrNull { it.timestampMs <= positionMs }?.text
    } else {
        track.plainLyrics.lines().firstOrNull { it.isNotBlank() }
    }
    if (currentLine.isNullOrBlank()) return
    Surface(
        modifier = modifier.padding(horizontal = 24.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0x9E090C14),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
    ) {
        Text(
            currentLine,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
internal fun DanmakuOverlay(
    comments: List<DanmakuComment>,
    positionMs: Long,
    opacity: Float,
    modifier: Modifier = Modifier,
) {
    val active = comments.filter { positionMs in it.timeMs..(it.timeMs + 6_500L) }.take(8)
    if (active.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 56.dp).height(180.dp)) {
        val widthPx = maxWidth
        active.forEachIndexed { idx, comment ->
            val progress = ((positionMs - comment.timeMs).toFloat() / 6_500f).coerceIn(0f, 1f)
            val xOffset = widthPx * (1.05f - progress * 1.35f)
            val yOffset = ((idx % 5) * 28).dp
            Text(
                comment.text,
                color = Color(comment.colorArgb).copy(alpha = opacity),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    shadow = Shadow(Color.Black, Offset(1f, 1f), 3f),
                ),
                maxLines = 1,
                modifier = Modifier.offset(x = xOffset, y = yOffset),
            )
        }
    }
}

@Composable
internal fun PlayerStatsOverlay(
    stats: PlayerStats,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    segmented: Int,
    thermalLabel: String,
    activeA4k: String,
    activeFlowFps: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xC8090C14),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("STATISTIQUES VIDÉO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            listOf(
                "Moteur / VO" to "${stats.activeEngineLabel} (${stats.voBackend})",
                "Résolution" to stats.resolution,
                "Plage / HDR" to stats.dynamicRangeLabel,
                "FPS / Écran" to stats.fpsLabel,
                "PlayerFlow" to if (activeFlowFps > 0) "${activeFlowFps} fps cible" else "Off",
                "Anime4K" to activeA4k,
                "Débit" to stats.bitrateLabel,
                "Bande passante" to stats.bandwidthEstimateLabel,
                "Codec" to stats.codec.ifBlank { "—" },
                "Décodeur" to stats.decoderName.ifBlank { "—" },
                "Thermique" to thermalLabel,
                "Perdues" to stats.droppedFrames.toString(),
                "Tampon" to stats.bufferedLabel,
                "Vitesse" to "%.2f×".format(speed),
                "Position" to "${fmtTime(positionMs)} / ${fmtTime(durationMs)}",
                "Segments" to segmented.toString(),
            ).forEach { (label, value) ->
                Row(Modifier.padding(vertical = 1.dp)) {
                    Text(label, color = Color.White.copy(alpha = 0.68f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(88.dp))
                    Text(value, color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun PlayerGestureHud(
    gesture: dev.endlesssea.player.DragGestureUpdate?,
    speedBoostText: String?,
    modifier: Modifier = Modifier,
) {
    val label = speedBoostText ?: gesture?.overlayText ?: return
    val mode = gesture?.mode
    val fraction = gesture?.progressFraction
    val icon = when {
        speedBoostText != null -> Icons.Filled.Speed
        mode == dev.endlesssea.player.PlayerDragMode.BRIGHTNESS -> Icons.Filled.BrightnessHigh
        mode == dev.endlesssea.player.PlayerDragMode.VOLUME -> Icons.AutoMirrored.Filled.VolumeUp
        mode == dev.endlesssea.player.PlayerDragMode.SEEK -> {
            if (label.contains("(−")) Icons.Filled.FastRewind else Icons.Filled.FastForward
        }
        else -> Icons.Filled.Tune
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xD40A0E17),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(min = 152.dp, max = 248.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    label,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                )
            }
        }
    }
}
