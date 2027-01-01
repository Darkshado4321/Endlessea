package dev.endlesssea.app.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.player.themes.clampedPercent
import dev.endlesssea.app.ui.player.themes.fmtTime

import dev.endlesssea.core.util.Formats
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
    // Chantier H (perf) : en pause, aucune animation infinie ne tourne.
    val pulse = if (isPlaying) {
        val animated by rememberInfiniteTransition(label = "ambient").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(7200, easing = LinearEasing), RepeatMode.Restart),
            label = "ambientPulse",
        )
        animated
    } else {
        0f
    }
    val phase = if (isPlaying) pulse + (positionMs % 10_000L) / 10_000f else 0.4f
    val alpha = (0.28f + config.intensity * 0.48f).coerceIn(0.15f, 0.78f)
    val spread = config.spread.coerceIn(0.3f, 1.5f)

    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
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
    val activeT = if (isPlaying) {
        val animated by rememberInfiniteTransition(label = "vis").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
            label = "visT",
        )
        animated
    } else {
        0f
    }
    Canvas(
        modifier.fillMaxWidth().height(92.dp).padding(horizontal = 24.dp)
            .clearAndSetSemantics { },
    ) {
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
        modifier = modifier.padding(horizontal = 24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = Color(0xB30A0F1C),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
        shadowElevation = 6.dp,
        tonalElevation = 0.dp,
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
    BoxWithConstraints(
        modifier.fillMaxWidth().padding(top = 56.dp).height(180.dp)
            .clearAndSetSemantics { },
    ) {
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
        shape = RoundedCornerShape(16.dp),
        color = Color(0xB30A0F1C),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 8.dp,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                "STATISTIQUES VIDÉO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            // Etat reel, pas etat demande : activeA4k est le reglage
            // coche, qui peut etre bloque (surface, embed, refus GPU,
            // palier reduit). L'afficher tel quel faisait croire a un
            // effet absent.
            val tier = dev.endlesssea.player.LiveVideoEffect.currentTier()
            val tierProbed = dev.endlesssea.player.LiveVideoEffect.tierProbed()
            val chain = dev.endlesssea.player.shaders.ShaderChainEffect.status()
            val a4kLabel = when {
                !stats.gpuEffectsActive -> "$activeA4k (inactif : pipeline GPU arrêté)"
                tierProbed && tier != dev.endlesssea.player.LiveVideoEffect.Tier.FULL ->
                    "$activeA4k (inactif : palier shader réduit)"
                else -> activeA4k
            }
            listOf(
                // §affichage : voBackend "media3" est du jargon redondant avec
                // le label « Moteur intégré » ; on ne l'affiche que pour les
                // backends mpv (gpu / gpu-next / mediacodec_embed).
                "Moteur / VO" to stats.activeEngineLabel +
                    stats.voBackend.takeIf { it != "media3" }?.let { " ($it)" } ?: "",
                "Résolution" to stats.resolution,
                "Plage / HDR" to stats.dynamicRangeLabel,
                "FPS / Écran" to stats.fpsLabel,
                "PlayerFlow" to if (activeFlowFps > 0) "${activeFlowFps} fps cible" else "Arrêté",
                "Anime4K" to a4kLabel,
                "Effets GPU" to when {
                    !stats.gpuEffectsActive -> "inactifs"
                    !tierProbed -> "demandés, pas encore dessinés"
                    else -> "actifs (palier ${tier.name.lowercase()}, " +
                        "${dev.endlesssea.player.LiveVideoEffect.framesDrawn()} images)"
                },
                "Shaders" to when {
                    chain.error != null -> "désactivés : ${chain.error}"
                    chain.active -> "${chain.activePasses}/${chain.requestedPasses} passes"
                    chain.requestedPasses > 0 -> "0/${chain.requestedPasses} passes (inactifs)"
                    else -> "aucun"
                },
                "Débit" to stats.bitrateLabel,
                "Bande passante" to stats.bandwidthEstimateLabel,
                "Codec" to stats.codec.ifBlank { "—" },
                // Tranche 14-N : étiquette décodeur vivant complète.
                "Décodeur" to stats.decoderLabel,
                "Mode décodeur" to stats.decoderMode.label,
                "Audio" to buildString {
                    append(stats.audioDecoderLabel)
                    val codec = dev.endlesssea.player.codecDisplayName(stats.audioCodec)
                    if (codec != null) append(" · ").append(codec)
                    dev.endlesssea.player.channelLabel(stats.audioChannels)
                        ?.let { append(" · ").append(it) }
                    if (stats.audioSampleRateHz > 0) {
                        append(" · ").append(stats.audioSampleRateHz / 1000).append(" kHz")
                    }
                },
                "Cadence écran" to stats.displayModeLabel.ifBlank {
                    if (stats.displayRefreshHz > 0f) {
                        dev.endlesssea.player.formatHz(stats.displayRefreshHz)
                    } else {
                        "—"
                    }
                },
                "Silences" to if (stats.skipSilenceArmed) "raccourcis (armé)" else "normaux",
                "Vitesse ST" to dev.endlesssea.player.subtitleSpeedLabel(stats.subtitleSpeed),
                "Thermique" to thermalLabel,
                "Perdues" to stats.droppedFrames.toString(),
                "Tampon" to stats.bufferedLabel,
                "Vitesse" to Formats.decimal(speed, 2, "×"),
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
    if (speedBoostText == null &&
        (mode == dev.endlesssea.player.PlayerDragMode.BRIGHTNESS ||
            mode == dev.endlesssea.player.PlayerDragMode.VOLUME)
    ) {
        return
    }
    val fraction = gesture?.progressFraction
    val icon = when {
        speedBoostText != null -> Icons.Filled.Speed
        mode == dev.endlesssea.player.PlayerDragMode.SEEK -> {
            if (label.contains("(−")) Icons.Filled.FastRewind else Icons.Filled.FastForward
        }
        else -> Icons.Filled.Tune
    }
    Surface(
        modifier = modifier.let {
            if (mode == dev.endlesssea.player.PlayerDragMode.SEEK) {
                it.testTag("player_seek_gesture_hud")
            } else {
                it
            }
        }.semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = label
        },
        shape = RoundedCornerShape(20.dp),
        color = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
            ?.glassColor?.copy(alpha = 0.92f) ?: Color(0xDC080C15),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)),
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .widthIn(min = 164.dp, max = 272.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    label,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            if (fraction != null) {
                Text(
                    text = "${clampedPercent(fraction)} %",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
        }
    }
}

@Composable
internal fun PlayerSideSwipeHud(
    gesture: dev.endlesssea.player.DragGestureUpdate?,
    brightnessOnLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val g = gesture ?: return
    val isBrightness = g.mode == dev.endlesssea.player.PlayerDragMode.BRIGHTNESS
    val isVolume = g.mode == dev.endlesssea.player.PlayerDragMode.VOLUME
    if (!isBrightness && !isVolume) return

    val fraction = (g.progressFraction ?: 0f).let {
        if (it.isFinite()) it else 0f
    }.coerceIn(0f, 1f)
    val percent = clampedPercent(fraction)
    val alignLeft = if (isBrightness) brightnessOnLeft else !brightnessOnLeft

    val icon = if (isBrightness) {
        when {
            percent < 33 -> androidx.compose.material.icons.Icons.Filled.BrightnessLow
            percent < 67 -> androidx.compose.material.icons.Icons.Filled.BrightnessMedium
            else -> Icons.Filled.BrightnessHigh
        }
    } else {
        when {
            percent == 0 -> androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeOff
            percent < 50 -> androidx.compose.material.icons.Icons.AutoMirrored.Filled.VolumeDown
            else -> Icons.AutoMirrored.Filled.VolumeUp
        }
    }

    val accent = if (isBrightness) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val tag = if (isBrightness) "player_brightness_gesture_hud" else "player_volume_gesture_hud"

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        contentAlignment = if (alignLeft) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier.testTag(tag).semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription =
                    (if (isBrightness) "Luminosité" else "Volume") + " $percent %"
            },
            shape = RoundedCornerShape(24.dp),
            color = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
                ?.glassColor?.copy(alpha = 0.92f) ?: Color(0xDC080C15),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .width(56.dp)
                    .padding(vertical = 14.dp, horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
                Canvas(
                    modifier = Modifier
                        .width(10.dp)
                        .height(132.dp),
                ) {
                    val corner = CornerRadius(size.width / 2f, size.width / 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                    )
                    val fillH = (size.height * fraction).coerceAtLeast(if (fraction > 0f) size.width else 0f)
                    if (fillH > 0f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(accent, accent.copy(alpha = 0.65f)),
                                startY = size.height - fillH,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, size.height - fillH),
                            size = Size(size.width, fillH),
                            cornerRadius = corner,
                        )
                    }
                }
                Text(
                    text = "$percent%",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = if (isBrightness) "Luminosité" else "Volume",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}
