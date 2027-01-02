@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp

/** Customizable button definitions for HUD top & bottom toolbars. */
val ALL_PLAYER_BUTTONS: List<Pair<String, String>> = listOf(
    "back" to "Bouton Retour",
    "title_meta" to "Titre et source",
    "decoder_pill" to "Indicateur décodeur",
    "chapters" to "Chapitres & Segments",
    "stats" to "Statistiques techniques",
    "lock" to "Verrouiller écran",
    "pip" to "Mode PiP",
    "more_settings" to "Menu complet (4 onglets)",
    "prev_ep" to "Épisode / Chapitre précédent",
    "play_pause" to "Lecture / Pause central",
    "next_ep" to "Épisode / Chapitre suivant",
    "megaskip" to "Pastille Méga-Saut",
    "skip_back" to "Recul rapide (−s)",
    "skip_fwd" to "Avance rapide (+s)",
    "playlist" to "Épisodes",
    "quality" to "Qualité / Serveurs",
    "subtitles" to "Sous-titres",
    "subtitle_style" to "Style des sous-titres",
    "audio" to "Audio & Égaliseur",
    "speed" to "Vitesse de lecture",
    "framing" to "Cadrage / Format",
    "sleep_shortcut" to "Minuterie",
    "filters" to "Image & Upscale",
    "cast" to "Diffuser sur TV (Cast)",
    "orientation" to "Rotation de l'écran",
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
    "skip_editor" to "Raccourcis de saut",
    "time_remaining" to "Temps restant / total",
    "battery_saver" to "Mode Économie d'énergie",
    "customize" to "Personnaliser le HUD",
)

object PlayerButtonPresets {
    val ESSENTIEL_HIDDEN = setOf(
        "decoder_pill", "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "skip_editor", "customize",
    )
    val COMPLET_HIDDEN = emptySet<String>()
    val MINIMALISTE_HIDDEN = setOf(
        "decoder_pill", "chapters", "stats", "framing", "pip",
        "playlist", "filters", "quality", "subtitle_style", "audio", "speed", "cast", "orientation",
        "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "sleep_shortcut", "skip_editor", "customize",
    )
    val EPURE_HIDDEN = setOf(
        "decoder_pill", "chapters", "stats", "framing", "pip", "battery_saver",
        "prev_ep", "next_ep", "skip_back", "skip_fwd",
        "playlist", "filters", "subtitle_style", "audio", "speed", "cast", "orientation",
        "step_back", "step_fwd", "ab_loop", "bookmark", "screenshot",
        "mirror_h", "flip_v", "danmaku", "ambient_badge", "flow_badge",
        "sleep_shortcut", "skip_editor", "customize",
    )
}

/**
 * Fond unique des barres d'outils du lecteur : un voile dégradé qui part du bord
 * de l'écran. Un seul rendu, lisible sur une image claire comme sombre — il n'y a
 * plus de « skins » de lecteur à choisir.
 */
@Composable
fun HudSurfaceContainer(
    top: Boolean,
    opacity: Float = 0.85f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val a = opacity.coerceIn(0.25f, 1.0f)
    val scrim = if (top) {
        Brush.verticalGradient(
            listOf(
                Color.Black.copy(alpha = 0.56f * a),
                Color.Black.copy(alpha = 0.18f * a),
                Color.Transparent,
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.22f * a),
                Color.Black.copy(alpha = 0.66f * a),
            ),
        )
    }
    Box(modifier.background(scrim), content = content)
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

/**
 * Barre de progression unique du lecteur : piste arrondie, tampon, repères de
 * chapitres, boucle A–B, signets et curseur. Plus de « styles » de barre.
 */
@Composable
fun PlayerSeekBar(
    state: PlayerControlsState,
    actions: PlayerControlsActions,
    accent: Color,
    modifier: Modifier = Modifier,
    inlineTimes: Boolean = true,
) {
    val duration = state.durationMs.coerceAtLeast(1L)
    val played = (state.dragFraction ?: (state.positionMs.toFloat() / duration)).coerceIn(0f, 1f)
    var finger by remember { mutableStateOf<Float?>(null) }
    var invertRemaining by remember { mutableStateOf(true) }
    val fraction = finger ?: played
    val positionMs = (fraction * duration).toLong()
    val remaining = (duration - positionMs).coerceAtLeast(0L)
    val bufferedFrac = (state.bufferedPositionMs.toFloat() / duration).coerceIn(0f, 1f)
    val dragging = finger != null
    val trackHeight = (state.progressThickness + 3).coerceIn(6, 14).dp

    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (inlineTimes) {
            Text(
                fmtTime(positionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = if (inlineTimes) 8.dp else 2.dp)
                .height(36.dp)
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
            if (dragging && state.durationMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE60A0F1C),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-34).dp),
                ) {
                    Text(
                        text = fmtTime(positionMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Canvas(Modifier.fillMaxWidth().height(maxOf(trackHeight, 22.dp))) {
                val h = trackHeight.toPx() * if (dragging) 1.25f else 1f
                val cy = size.height / 2f
                val top = cy - h / 2f
                val r = if (state.progressRounded) h / 2f else 2.dp.toPx()

                drawRoundRect(
                    color = Color(0xFF283A47).copy(alpha = 0.72f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(r),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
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

                // Boucle A–B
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

                // Repères de chapitres
                if (state.chapters.isNotEmpty() && state.durationMs > 0L) {
                    state.chapters.forEach { chap ->
                        val cx = (chap.startMs.toFloat() / duration).coerceIn(0f, 0.99f) * size.width
                        drawLine(
                            color = Color.White.copy(alpha = 0.85f),
                            start = Offset(cx, cy - h),
                            end = Offset(cx, cy + h),
                            strokeWidth = 2.5f,
                        )
                    }
                }

                // Signets
                if (state.bookmarks.isNotEmpty() && state.durationMs > 0L) {
                    state.bookmarks.forEach { (pos, _) ->
                        val bx = (pos.toFloat() / duration).coerceIn(0f, 1f) * size.width
                        drawCircle(Color(0xFFFBBF24), radius = 4.5f, center = Offset(bx, cy - h * 0.9f))
                    }
                }

                // Curseur pilule verticale moderne
                if (!state.autoHideThumb || dragging) {
                    val barW = (if (dragging) 5.dp else 4.dp).toPx()
                    val barH = (h + 12.dp.toPx()).coerceAtLeast(18.dp.toPx())
                    val thumbX = (size.width * fraction).coerceIn(barW / 2f, (size.width - barW / 2f).coerceAtLeast(barW / 2f))
                    // Tranche UI : halo accentué autour du curseur —
                    // le rend lisible sur toute image (claire ou sombre)
                    // sans alourdir la piste.
                    drawCircle(
                        color = accent.copy(alpha = 0.35f),
                        radius = (barW / 2f) + 5.dp.toPx(),
                        center = Offset(thumbX, cy),
                    )
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset(thumbX - barW / 2f - 1.dp.toPx(), cy - barH / 2f - 1.dp.toPx()),
                        size = Size(barW + 2.dp.toPx(), barH + 2.dp.toPx()),
                        cornerRadius = CornerRadius(barW),
                    )
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(thumbX - barW / 2f, cy - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW),
                    )
                }
            }
        }
        if (inlineTimes && "time_remaining" !in state.hiddenButtons) {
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
