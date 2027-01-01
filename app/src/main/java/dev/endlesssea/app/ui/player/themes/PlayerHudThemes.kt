package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Boutons personnalisables du HUD — **dérivés** du registre déclaratif
 * [PlayerToolRegistry] (§es-090) : ajouter un outil = une déclaration
 * là-bas, cette liste suit toute seule.
 */
val ALL_PLAYER_BUTTONS: List<Pair<String, String>> =
    PlayerToolRegistry.ALL.map { it.id to it.label }

/** Presets de visibilité, dérivés des déclarations du registre. */
object PlayerButtonPresets {
    val ESSENTIEL_HIDDEN = PlayerToolRegistry.hiddenForPreset(PlayerPresetIds.ESSENTIEL)
    val COMPLET_HIDDEN = PlayerToolRegistry.hiddenForPreset(PlayerPresetIds.COMPLET)
    val MINIMALISTE_HIDDEN = PlayerToolRegistry.hiddenForPreset(PlayerPresetIds.MINIMALISTE)
    val EPURE_HIDDEN = PlayerToolRegistry.hiddenForPreset(PlayerPresetIds.EPURE)
}

/**
 * Fond unique des barres d'outils du lecteur : un voile dégradé qui part du bord
 * de l'écran. Chantier H : plancher de lisibilité ([hudScrimAlpha]) pour que
 * les contrôles blancs restent lisibles sur une vidéo claire même à opacité
 * HUD minimale — le réglage de l'utilisateur n'est pas réécrit, seul le
 * rendu est borné. Aucun flou, dégradé statique.
 */
@Composable
fun HudSurfaceContainer(
    top: Boolean,
    opacity: Float = 0.85f,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val edge = hudScrimAlpha(opacity, top)
    val mid = edge * 0.45f
    // Tranche 14-J : voile teinté par l'affiche quand une palette est
    // publiée, avec plancher de lisibilité — jamais un verre quasi
    // transparent sur vidéo claire. Sans palette, voile noir historique.
    val poster = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
    val veil = poster?.let { Color(it.glassTint) } ?: Color.Black
    val edgeAlpha = if (poster != null) {
        maxOf(edge, playerGlassFloorAlpha(opacity, poster.glassAlpha) * 0.82f)
    } else {
        edge
    }
    val scrim = if (top) {
        Brush.verticalGradient(
            listOf(
                veil.copy(alpha = edgeAlpha),
                veil.copy(alpha = mid),
                Color.Transparent,
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.Transparent,
                veil.copy(alpha = mid),
                veil.copy(alpha = edgeAlpha),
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
    val safeSpeed = (if (speed.isFinite()) speed else 1f).coerceIn(0.5f, 8f)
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
 * Barre de progression unique du lecteur.
 *
 * Chantier H, par rapport à l'existant :
 *  - cible tactile 48 dp (avant 36) et piste lisible sur image claire
 *    (contour + fond fumé), tampon honorant `bufferThickness`, curseur
 *    honorant `thumbSize`/`autoHideThumb` (avant ignorés ici) ;
 *  - zone de saut actif (intro/outro) dessinée sur la piste, en plus des
 *    repères de chapitres, de la boucle A–B et des signets ;
 *  - bulle de glisser qui suit le doigt (avant : centrée) et montre
 *    position, écart signé, chapitre et temps restant ;
 *  - TalkBack : nœud progression décrit (position/durée/chapitre/tampon) ;
 *  - D-pad/TV : focusable, ←/→ cherchent de ±[PlayerControlsState.skipSeconds],
 *    anneau de focus visible ;
 *  - retour haptique au début/fin du glisser ;
 *  - annulation de geste sans seek (chantier D, préservé).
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
    val played = (state.dragFraction ?: seekFraction(state.positionMs, duration))
        .let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
    var finger by remember { mutableStateOf<Float?>(null) }
    var invertRemaining by remember { mutableStateOf(true) }
    var trackWidthPx by remember { mutableStateOf(0) }
    val fraction = finger ?: played
    val positionMs = (fraction * duration).toLong()
    val remaining = (duration - positionMs).coerceAtLeast(0L)
    val bufferedFrac = bufferedFraction(state.bufferedPositionMs, duration)
    val dragging = finger != null
    val trackHeight = (state.progressThickness + 3).coerceIn(6, 14).dp
    val bufferHeight = state.bufferThickness.coerceIn(2, 14).dp
    // Tranche 15-D : chapitre via SeekPreviewLogic, branché ici dans
    // la vraie barre de progression (bulle + accessibilité).
    val chapterMarks = remember(state.chapters) {
        state.chapters.map {
            dev.endlesssea.player.SeekPreviewLogic.ChapterMark(it.startMs, it.title)
        }
    }
    val chapter = dev.endlesssea.player.SeekPreviewLogic.chapterAt(
        chapterMarks, positionMs,
    )
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    // Tranche 14-J : tampon et piste teintés par l'affiche si publiée.
    val poster = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
    val playedColor = poster?.seekPlayedColor ?: accent
    val bufferedColor = poster?.seekBufferedColor?.copy(alpha = 0.75f)
        ?: Color.White.copy(alpha = 0.45f)
    val seekShape = RoundedCornerShape(12.dp)

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (inlineTimes) {
            Text(
                fmtTime(positionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(shadow = HudTextShadow),
                fontWeight = if (dragging) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = if (inlineTimes) 8.dp else 2.dp)
                .height(PlayerHudMetrics.SEEK_TOUCH_HEIGHT_DP.dp)
                .onSizeChanged { trackWidthPx = it.width }
                .playerFocusRing(accent, seekShape)
                .semantics {
                    contentDescription = seekContentDescription(
                        positionMs, state.durationMs, chapter?.name,
                        state.bufferedPositionMs,
                    )
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    if (state.durationMs <= 0L) disabled()
                }
                .focusable(enabled = state.durationMs > 0L)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || state.durationMs <= 0L) {
                        false
                    } else {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                actions.onJumpRelative(-state.skipSeconds.coerceAtLeast(1))
                                true
                            }
                            Key.DirectionRight -> {
                                actions.onJumpRelative(state.skipSeconds.coerceAtLeast(1))
                                true
                            }
                            else -> false
                        }
                    }
                }
                .pointerInput(state.durationMs) {
                    if (state.durationMs <= 0L) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val width = size.width.coerceAtLeast(1).toFloat()
                        fun at(x: Float) =
                            (if (x.isFinite()) x / width else 0f).coerceIn(0f, 1f)
                        var current = at(down.position.x)
                        finger = current
                        actions.onDrag(current)
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        // drag rend faux si le geste est annulé : chercher
                        // quand même déplaçait la lecture sans l'utilisateur.
                        val completed = drag(down.id) { change ->
                            current = at(change.position.x)
                            finger = current
                            actions.onDrag(current)
                            if (change.positionChange() != Offset.Zero) change.consume()
                        }
                        if (completed) {
                            actions.onDragFinished(current)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            actions.onDragCancelled()
                        }
                        finger = null
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (dragging && state.durationMs > 0L) {
                // Bulle ancrée au doigt, bornée aux extrémités de la piste.
                val bubbleHalfPx = with(density) { 72.dp.toPx() }
                val bubbleX = (fraction * trackWidthPx)
                    .coerceIn(bubbleHalfPx, (trackWidthPx - bubbleHalfPx).coerceAtLeast(bubbleHalfPx))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xE60A0F1C),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (bubbleX - bubbleHalfPx).roundToInt(),
                                y = with(density) { (-58).dp.roundToPx() },
                            )
                        }
                        .widthIn(min = 96.dp, max = 144.dp),
                ) {
                    Column(
                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = dev.endlesssea.player.SeekPreviewLogic
                                .formatPreviewTime(positionMs),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = "${seekDeltaLabel(state.positionMs, positionMs)} · −${fmtTime(remaining)}",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                        if (!chapter?.name.isNullOrBlank()) {
                            Text(
                                text = chapter!!.name,
                                color = accent,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(maxOf(trackHeight, 24.dp))) {
                val h = trackHeight.toPx() * if (dragging) 1.3f else 1f
                val cy = size.height / 2f
                val top = cy - h / 2f
                val r = if (state.progressRounded) h / 2f else 2.dp.toPx()

                // Piste : fond fumé + contour, lisible sur image claire.
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.45f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(r),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.35f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, h),
                    cornerRadius = CornerRadius(r),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                )
                // Zone de saut actif (intro/outro…) visible sur la piste.
                state.activeSkip?.let { skip ->
                    skipZoneFractions(skip.startMs, skip.endMs, duration)?.let { (from, to) ->
                        drawRoundRect(
                            color = Color(0xFFFBBF24).copy(alpha = 0.55f),
                            topLeft = Offset(size.width * from, top),
                            size = Size(size.width * (to - from), h),
                            cornerRadius = CornerRadius(r),
                        )
                    }
                }
                // Tampon, épaisseur réglée par l'utilisateur.
                val bh = bufferHeight.toPx().coerceAtMost(h)
                drawRoundRect(
                    color = bufferedColor,
                    topLeft = Offset(0f, cy - bh / 2f),
                    size = Size(size.width * bufferedFrac, bh),
                    cornerRadius = CornerRadius(r),
                )
                drawRoundRect(
                    color = playedColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width * fraction, h),
                    cornerRadius = CornerRadius(r),
                )

                // Boucle A–B
                val (loopA, loopB) = state.abLoop
                if (loopA != null && state.durationMs > 0L) {
                    val ax = seekFraction(loopA, duration) * size.width
                    drawLine(Color(0xFF4ADE80), Offset(ax, 2f), Offset(ax, size.height - 2f), strokeWidth = 3f)
                    if (loopB != null && loopB > loopA) {
                        val bx = seekFraction(loopB, duration) * size.width
                        drawRect(Color(0x334ADE80), Offset(ax, top), Size((bx - ax).coerceAtLeast(2f), h))
                        drawLine(Color(0xFF4ADE80), Offset(bx, 2f), Offset(bx, size.height - 2f), strokeWidth = 3f)
                    }
                }

                // Repères de chapitres
                if (state.chapters.isNotEmpty() && state.durationMs > 0L) {
                    state.chapters.forEach { chap ->
                        val cx = seekFraction(chap.startMs, duration).coerceIn(0f, 0.99f) * size.width
                        drawLine(
                            color = Color.Black.copy(alpha = 0.55f),
                            start = Offset(cx + 1.5f, cy - h),
                            end = Offset(cx + 1.5f, cy + h),
                            strokeWidth = 2.5f,
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.95f),
                            start = Offset(cx, cy - h),
                            end = Offset(cx, cy + h),
                            strokeWidth = 2.5f,
                        )
                    }
                }

                // Signets
                if (state.bookmarks.isNotEmpty() && state.durationMs > 0L) {
                    state.bookmarks.forEach { (pos, _) ->
                        val bx = seekFraction(pos, duration) * size.width
                        drawCircle(Color(0xFFFBBF24), radius = 4.5f, center = Offset(bx, cy - h * 0.9f))
                    }
                }

                // Curseur pilule, taille réglée par l'utilisateur.
                if (!state.autoHideThumb || dragging) {
                    val thumbDp = state.thumbSize.coerceIn(10, 28)
                    val barW = ((thumbDp / 3).coerceIn(4, 8) + if (dragging) 2 else 0).dp.toPx()
                    val barH = (h + thumbDp.dp.toPx()).coerceAtLeast(20.dp.toPx())
                    val thumbX = (size.width * fraction)
                        .coerceIn(barW / 2f, (size.width - barW / 2f).coerceAtLeast(barW / 2f))
                    // Tranche UI : halo accentué autour du curseur —
                    // le rend lisible sur toute image (claire ou sombre)
                    // sans alourdir la piste.
                    drawCircle(
                        color = accent.copy(alpha = 0.35f),
                        radius = (barW / 2f) + 5.dp.toPx(),
                        center = Offset(thumbX, cy),
                    )
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.55f),
                        topLeft = Offset(thumbX - barW / 2f - 1.dp.toPx(), cy - barH / 2f - 1.dp.toPx()),
                        size = Size(barW + 2.dp.toPx(), barH + 2.dp.toPx()),
                        cornerRadius = CornerRadius(barW),
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(thumbX - barW / 2f, cy - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW),
                    )
                    drawRoundRect(
                        color = playedColor,
                        topLeft = Offset(thumbX - barW / 4f, cy - barH / 2f),
                        size = Size(barW / 2f, barH),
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
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .playerFocusRing(accent, RoundedCornerShape(10.dp))
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = if (invertRemaining) {
                            "Temps restant ${fmtTime(remaining)}. Toucher pour la durée totale"
                        } else {
                            "Durée totale ${fmtTime(state.durationMs)}. Toucher pour le temps restant"
                        }
                        stateDescription = finishEta
                        if (state.durationMs <= 0L) disabled()
                    }
                    .clickable(enabled = state.durationMs > 0L) {
                        invertRemaining = !invertRemaining
                    }
                    .padding(horizontal = 4.dp),
            ) {
                Text(
                    if (invertRemaining) "-${fmtTime(remaining)}" else fmtTime(state.durationMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium.copy(shadow = HudTextShadow),
                    maxLines = 1,
                    softWrap = false,
                )
                if (finishEta.isNotEmpty()) {
                    Text(
                        finishEta,
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelSmall.copy(shadow = HudTextShadow),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
