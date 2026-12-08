@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.PlayerControlTheme
import kotlin.math.abs
import kotlin.math.sin

val SEEKBAR_STYLE_LABELS = listOf(
    "0 · Capsule classique",
    "1 · Ligne minimaliste",
    "2 · Pointillés",
    "3 · Onde lumineuse",
    "4 · Pilule épaisse",
    "5 · Cinémascope vif",
    "6 · Blocs segmentés",
    "7 · Chapitres & repères",
)

/** 36+ customizable button definitions for HUD top & bottom toolbars. */
val ALL_PLAYER_BUTTONS: List<Pair<String, String>> = listOf(
    "back" to "Retour arrière (tap)",
    "title_meta" to "Titre et source",
    "decoder_pill" to "Badge Décodeur / Moteur",
    "chapters" to "Chapitres & Segments",
    "stats" to "Statistiques techniques",
    "framing" to "Cadrage / Format",
    "lock" to "Verrouiller écran",
    "pip" to "Mode PiP",
    "more_settings" to "Menu complet (5 onglets)",
    "prev_ep" to "Épisode précédent",
    "play_pause" to "Lecture / Pause central",
    "next_ep" to "Épisode suivant",
    "megaskip" to "Pastille Méga-Saut",
    "skip_back" to "Recul rapide (−s)",
    "skip_fwd" to "Avance rapide (+s)",
    "playlist" to "Playlist des épisodes",
    "filters" to "Upscale / Shaders / Filtres",
    "quality" to "Qualité / Serveurs",
    "subtitles" to "Sous-titres & Traduction",
    "audio" to "Audio / EQ / Paroles",
    "speed" to "Vitesse de lecture",
    "cast" to "Diffuser sur TV (Cast)",
    "orientation" to "Rotation portrait/paysage",
    "step_back" to "Image par image (−1f)",
    "step_fwd" to "Image par image (+1f)",
    "ab_loop" to "Boucle A–B",
    "bookmark" to "Ajouter un signet",
    "screenshot" to "Capture d'écran",
    "mirror_h" to "Miroir horizontal",
    "flip_v" to "Retournement vertical",
    "danmaku" to "Danmaku temps réel",
    "ambient_badge" to "Indicateur Ambient",
    "flow_badge" to "Indicateur PlayerFlow",
    "sleep_shortcut" to "Minuterie veille rapide",
    "skip_editor" to "Boutons de saut perso",
    "time_remaining" to "Temps restant / total",
    "battery_saver" to "Mode Économie d'énergie",
    "customize" to "Personnaliser le HUD",
)

object PlayerButtonPresets {
    val ESSENTIEL_HIDDEN = setOf(
        "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "sleep_shortcut", "skip_editor",
    )
    val COMPLET_HIDDEN = emptySet<String>()
    val MINIMALISTE_HIDDEN = setOf(
        "decoder_pill", "chapters", "stats", "framing", "pip",
        "playlist", "filters", "quality", "audio", "speed", "cast", "orientation",
        "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "sleep_shortcut", "skip_editor", "customize",
    )
    val EPURE_HIDDEN = setOf(
        "decoder_pill", "chapters", "stats", "framing", "pip", "battery_saver",
        "prev_ep", "next_ep", "skip_back", "skip_fwd",
        "playlist", "filters", "audio", "speed", "cast", "orientation",
        "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "sleep_shortcut", "skip_editor",
    )
}

@Composable
fun HudSurfaceContainer(
    theme: PlayerControlTheme,
    top: Boolean,
    opacity: Float = 0.85f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val alphaFactor = opacity.coerceIn(0.25f, 1.0f)
    when (theme) {
        PlayerControlTheme.PURE -> {
            val subtleScrim = if (top) {
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.36f * alphaFactor), Color.Transparent))
            } else {
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.44f * alphaFactor)))
            }
            Box(modifier.background(subtleScrim), content = content)
        }
        PlayerControlTheme.CLASSIC -> {
            val brush = if (top) {
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.88f * alphaFactor), Color.Transparent))
            } else {
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.94f * alphaFactor)))
            }
            Box(modifier.background(brush), content = content)
        }
        PlayerControlTheme.GLASS -> {
            Surface(
                modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF0B101B).copy(alpha = (0.62f * alphaFactor).coerceIn(0.16f, 0.86f)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = (0.22f * alphaFactor).coerceIn(0.08f, 0.34f))),
            ) {
                Box(
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.12f * alphaFactor), Color.Transparent),
                        ),
                    ),
                    content = content,
                )
            }
        }
        PlayerControlTheme.GLOSSY -> {
            Surface(
                modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF090C14).copy(alpha = (0.76f * alphaFactor).coerceIn(0.20f, 0.92f)),
                border = BorderStroke(1.2.dp, Color.White.copy(alpha = (0.36f * alphaFactor).coerceIn(0.10f, 0.45f))),
            ) {
                Box(
                    Modifier.background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.24f * alphaFactor),
                                Color.White.copy(alpha = 0.04f * alphaFactor),
                                Color.Black.copy(alpha = 0.25f * alphaFactor),
                            ),
                        ),
                    ),
                    content = content,
                )
            }
        }
    }
}

fun formatEstimatedFinishTime(
    remainingMs: Long,
    speed: Float = 1f,
    nowMs: Long = System.currentTimeMillis(),
): String {
    if (remainingMs <= 0L) return ""
    val safeSpeed = speed.coerceAtLeast(0.5f)
    val adjustedRemainingMs = (remainingMs / safeSpeed).toLong()
    val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs + adjustedRemainingMs
    }
    return "Fin ~%02d:%02d".format(
        cal.get(java.util.Calendar.HOUR_OF_DAY),
        cal.get(java.util.Calendar.MINUTE),
    )
}

@Composable
fun MultiStyleSeekBar(
    state: PlayerControlsState,
    actions: PlayerControlsActions,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val duration = state.durationMs.coerceAtLeast(1L)
    val played = (state.dragFraction ?: (state.positionMs.toFloat() / duration)).coerceIn(0f, 1f)
    var finger by remember { mutableStateOf<Float?>(null) }
    var invertRemaining by remember { mutableStateOf(true) }
    val fraction = finger ?: played
    val positionMs = (fraction * duration).toLong()
    val remaining = (duration - positionMs).coerceAtLeast(0L)
    val bufferedFrac = (state.bufferedPositionMs.toFloat() / duration).coerceIn(0f, 1f)
    val style = state.seekbarStyle.coerceIn(0, 7)

    val trackHeight = when (style) {
        1 -> 2.dp
        4 -> 10.dp
        3 -> 16.dp
        5 -> 5.dp
        7 -> 7.dp
        else -> (state.progressThickness + 1).coerceIn(3, 14).dp
    }
    val wavePhase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )

    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            fmtTime(positionMs),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .height(34.dp)
                .pointerInput(state.durationMs) {
                    if (state.durationMs <= 0L) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val width = size.width.coerceAtLeast(1).toFloat()
                        fun at(x: Float) = (x / width).coerceIn(0f, 1f)
                        var current = at(down.position.x)
                        finger = current
                        actions.onDrag(current)
                        drag(down.id) { change ->
                            current = at(change.position.x)
                            finger = current
                            actions.onDrag(current)
                            if (change.positionChange() != Offset.Zero) change.consume()
                        }
                        actions.onDragFinished(current)
                        finger = null
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(Modifier.fillMaxWidth().height(maxOf(trackHeight, 18.dp))) {
                val h = trackHeight.toPx()
                val cy = size.height / 2f
                val top = cy - h / 2f
                val r = if (style == 5) 1.dp.toPx() else h / 2f

                when (style) {
                    2 -> {
                        val step = 12f
                        var x = 4f
                        while (x < size.width - 4f) {
                            val active = x / size.width <= fraction
                            drawCircle(
                                color = if (active) accent else Color.White.copy(alpha = 0.30f),
                                radius = if (active) 3.8f else 2.6f,
                                center = Offset(x, cy),
                            )
                            x += step
                        }
                    }
                    3 -> {
                        val bars = 46
                        val barW = size.width / (bars * 1.5f)
                        for (i in 0 until bars) {
                            val t = i / bars.toFloat()
                            val amp = 0.28f + 0.72f * abs(sin(i * 0.65f + if (state.playing) wavePhase else 0f))
                            val bh = (size.height * 0.85f) * amp
                            val bx = t * size.width
                            drawRoundRect(
                                color = if (t <= fraction) accent else Color.White.copy(alpha = 0.28f),
                                topLeft = Offset(bx, cy - bh / 2f),
                                size = Size(barW.coerceAtLeast(2f), bh),
                                cornerRadius = CornerRadius(barW / 2f),
                            )
                        }
                    }
                    6 -> {
                        val segments = 16
                        val gap = 4.dp.toPx()
                        val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(4f)
                        for (i in 0 until segments) {
                            val tEnd = (i + 1) / segments.toFloat()
                            val x = i * (segW + gap)
                            val color = when {
                                tEnd <= fraction -> accent
                                (i / segments.toFloat()) <= fraction -> accent.copy(alpha = 0.65f)
                                (i / segments.toFloat()) <= bufferedFrac -> Color.White.copy(alpha = 0.42f)
                                else -> Color.White.copy(alpha = 0.20f)
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(x, top),
                                size = Size(segW, h),
                                cornerRadius = CornerRadius(r),
                            )
                        }
                    }
                    else -> {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(0f, top),
                            size = Size(size.width, h),
                            cornerRadius = CornerRadius(r),
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.44f),
                            topLeft = Offset(0f, top),
                            size = Size(size.width * bufferedFrac, h),
                            cornerRadius = CornerRadius(r),
                        )
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(0f, top),
                            size = Size(size.width * fraction, h),
                            cornerRadius = CornerRadius(r),
                        )
                    }
                }

                // A-B Loop highlight
                val (loopA, loopB) = state.abLoop
                if (loopA != null && state.durationMs > 0L) {
                    val ax = (loopA.toFloat() / duration).coerceIn(0f, 1f) * size.width
                    drawLine(Color(0xFF4ADE80), Offset(ax, 2f), Offset(ax, size.height - 2f), strokeWidth = 3f)
                    if (loopB != null && loopB > loopA) {
                        val bx = (loopB.toFloat() / duration).coerceIn(0f, 1f) * size.width
                        drawRect(Color(0x334ADE80), Offset(ax, top), Size((bx - ax).coerceAtLeast(2f), h))
                        drawLine(Color(0xFF4ADE80), Offset(bx, 2f), Offset(bx, size.height - 2f), strokeWidth = 3f)
                    }
                }

                // Chapters notches
                if (state.chapters.isNotEmpty() && state.durationMs > 0L) {
                    state.chapters.forEach { chap ->
                        val cx = (chap.startMs.toFloat() / duration).coerceIn(0f, 0.99f) * size.width
                        drawLine(
                            color = Color.White.copy(alpha = if (style == 7) 1f else 0.85f),
                            start = Offset(cx, cy - h),
                            end = Offset(cx, cy + h),
                            strokeWidth = if (style == 7) 4f else 2.5f,
                        )
                    }
                }

                // Bookmarks pins
                if (state.bookmarks.isNotEmpty() && state.durationMs > 0L) {
                    state.bookmarks.forEach { (pos, _) ->
                        val bx = (pos.toFloat() / duration).coerceIn(0f, 1f) * size.width
                        drawCircle(Color(0xFFFBBF24), radius = 4.5f, center = Offset(bx, cy - h * 0.9f))
                    }
                }

                // Thumb
                if (!state.autoHideThumb || finger != null || style == 4 || style == 7) {
                    val thumbX = (size.width * fraction).coerceIn(4f, (size.width - 4f).coerceAtLeast(4f))
                    val radius = (state.thumbSize / 2f).coerceIn(5f, 12f)
                    drawCircle(Color.White.copy(alpha = 0.28f), radius = radius * 1.55f, center = Offset(thumbX, cy))
                    drawCircle(Color.White, radius = radius, center = Offset(thumbX, cy))
                }
            }
        }
        if ("time_remaining" !in state.hiddenButtons) {
            val finishEta = if (state.durationMs > 0L && remaining > 0L) {
                formatEstimatedFinishTime(remaining, state.speed)
            } else {
                ""
            }
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .clickable(enabled = state.durationMs > 0L) { invertRemaining = !invertRemaining }
                    .padding(horizontal = 2.dp),
            ) {
                Text(
                    if (invertRemaining) "-${fmtTime(remaining)}" else fmtTime(state.durationMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
                if (finishEta.isNotEmpty()) {
                    Text(
                        finishEta,
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
