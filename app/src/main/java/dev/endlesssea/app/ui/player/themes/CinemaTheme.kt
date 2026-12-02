@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Reference layout: header / previous-play-next / megaskip / timeline / time-and-tools dock. */
object CinemaTheme : PlayerTheme {
    override val id = "cinema"
    override val label = "Essentiel"
    override val accent = Color(0xFF68D0F3)
    @Composable private fun liveAccent() = MaterialTheme.colorScheme.primary
    override val scrim = 0f

    @Composable
    override fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        Row(modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .85f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Control(Icons.Default.ArrowBack, "Fermer le lecteur", actions.onBack)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(dev.endlesssea.app.i18n.t(state.title), color = Color.White, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.subtitle.isNotBlank()) Text(dev.endlesssea.app.i18n.t(state.subtitle), color = Color.White.copy(alpha = .72f),
                    style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(
                onClick = actions.onOpenDecoder,
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    "${state.activeEngineLabel} · ${state.effectiveDecoderLabel}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            if (state.chapters.isNotEmpty()) {
                Control(Icons.Default.Bookmarks, "Chapitres", actions.onOpenChapters)
            }
            Control(Icons.Default.Info, "Statistiques vidéo", actions.onToggleStats, tint = if (state.statsVisible) liveAccent() else Color.White)
            Control(Icons.Default.AspectRatio, "Changer le cadrage vidéo", actions.onCycleZoom)
            Control(Icons.Default.Lock, "Verrouiller les commandes", actions.onToggleLock)
            Control(Icons.Default.Settings, "Paramètres du lecteur", actions.onOpenMore)
        }
    }

    @Composable
    override fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Control(Icons.Default.SkipPrevious, "Épisode précédent", actions.onPrev, enabled = state.hasPrev, size = 52)
            Surface(onClick = actions.onTogglePlay, color = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (state.playing) "Mettre en pause" else "Lire", tint = Color(0xFF101722), modifier = Modifier.size(38.dp))
                }
            }
            Control(Icons.Default.SkipNext, "Épisode suivant", actions.onNext, enabled = state.hasNext, size = 52)
        }
    }

    @Composable
    override fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        Column(modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .94f))))
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 16.dp, vertical = 10.dp)) {
            Sections(state, actions, top = false)
        }
    }

    @Composable
    internal fun Sections(state: PlayerControlsState, actions: PlayerControlsActions, top: Boolean) {
        // This layout deliberately keeps the timeline and tools at the bottom; only the megaskip side is configurable.
        if (!ReferencePlayerPlacement.showBottomSections(top)) return
        val segmentSkips = state.customSkips.filter { it.enabled }
        if (state.activeSkip != null || segmentSkips.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                state.activeSkip?.let { skip ->
                    SkipPill("Passer ${skip.type.label}", actions.onSkipSegment)
                }
                segmentSkips.forEach { skip ->
                    SkipPill(dev.endlesssea.app.i18n.t(skip.label)) { actions.onCustomSkip(skip) }
                }
            }
        }
        MegaSkip(state, actions)
        SeekBar(state, actions)
        val tools = buildList {
            addAll(LocalPlayerToolOrder.current)
            if ("back" !in this) add("back")
            if ("forward" !in this) add("forward")
        }
        Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                tools.forEach { id ->
                    when (id) {
                        "playlist" -> Control(Icons.Default.PlaylistPlay, "Liste des épisodes", actions.onOpenPlaylist)
                        "filters" -> Control(Icons.Default.Tune, "Image", actions.onOpenFilters)
                        "quality" -> Control(Icons.Default.HighQuality, "Qualité vidéo", actions.onOpenQuality, enabled = state.hasLinks)
                        "subtitles" -> Control(Icons.Default.Subtitles, "Sous-titres", actions.onOpenSubtitles)
                        "audio" -> Control(Icons.Default.VolumeUp, "Piste audio", actions.onOpenAudio)
                        "speed" -> Control(Icons.Default.Speed, "Vitesse ${state.speed}×", actions.onCycleSpeed)
                        "orientation" -> Control(Icons.Default.ScreenRotation, "Changer l'orientation", actions.onToggleOrientation)
                        "back" -> JumpButton(Icons.Default.FastRewind, "Reculer de ${state.skipSeconds} secondes", state.skipSeconds) {
                            actions.onJumpRelative(-state.skipSeconds)
                        }
                        "forward" -> JumpButton(Icons.Default.FastForward, "Avancer de ${state.skipSeconds} secondes", state.skipSeconds) {
                            actions.onJumpRelative(state.skipSeconds)
                        }
                    }
                }
                if ("subtitles" !in tools) Control(Icons.Default.Subtitles, "Sous-titres", actions.onOpenSubtitles)
                if ("filters" !in tools) Control(Icons.Default.Tune, "Image", actions.onOpenFilters)
            }
        }
    }

    @Composable
    private fun SkipPill(label: String, action: () -> Unit) {
        Surface(onClick = action, color = Color.White.copy(alpha = .14f), shape = RoundedCornerShape(20.dp)) {
            Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun MegaSkip(state: PlayerControlsState, actions: PlayerControlsActions) {
        val accent = liveAccent()
        val align = if (state.megaSkipLeft) Alignment.CenterStart else Alignment.CenterEnd
        Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = align) {
            Surface(
                color = Color(0x990A0D16),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .combinedClickable(onClick = actions.onMegaJump, onLongClick = actions.onMegaHold),
            ) {
                Text(
                    "+${state.megaSkipSeconds}s ⏭",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }

    @Composable
    private fun JumpButton(icon: ImageVector, description: String, seconds: Int, action: () -> Unit) {
        Surface(
            onClick = action,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
                Text(
                    "${seconds}s",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
                )
            }
        }
    }

    @Composable
    private fun Control(icon: ImageVector, description: String, action: () -> Unit,
                        enabled: Boolean = true, tint: Color = Color.White, size: Int = 48) {
        Surface(onClick = action, enabled = enabled, shape = CircleShape, color = Color.Transparent,
            modifier = Modifier.size(size.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, description, tint = if (enabled) tint else tint.copy(alpha = .3f), modifier = Modifier.size(24.dp))
            }
        }
    }

    @Composable
    private fun SeekBar(state: PlayerControlsState, actions: PlayerControlsActions) {
        val duration = state.durationMs.coerceAtLeast(1L)
        val played = (state.dragFraction ?: (state.positionMs.toFloat() / duration)).coerceIn(0f, 1f)
        var finger by remember { mutableStateOf<Float?>(null) }
        var invertRemaining by remember { mutableStateOf(true) }
        val fraction = finger ?: played
        val positionMs = (fraction * duration).toLong()
        val remaining = (duration - positionMs).coerceAtLeast(0L)
        val thick = (state.progressThickness + 1).coerceIn(4, 14)
        val trackShape = if (state.progressRounded) RoundedCornerShape(50) else RoundedCornerShape(2.dp)
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(fmtTime(positionMs), color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .height((thick + 22).dp)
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
                                if (change.positionChange() != androidx.compose.ui.geometry.Offset.Zero) change.consume()
                            }
                            actions.onDragFinished(current)
                            finger = null
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(thick.dp).clip(trackShape).background(Color.White.copy(alpha = 0.22f)))
                Box(Modifier.fillMaxWidth((state.bufferedPositionMs.toFloat() / duration).coerceIn(0f, 1f)).height(thick.dp).clip(trackShape).background(Color.White.copy(alpha = 0.45f)))
                Box(Modifier.fillMaxWidth(fraction).height(thick.dp).clip(trackShape).background(liveAccent()))
                if (state.chapters.isNotEmpty() && state.durationMs > 0L) {
                    BoxWithConstraints(Modifier.fillMaxWidth().height(thick.dp)) {
                        state.chapters.forEach { chap ->
                            val startFrac = (chap.startMs.toFloat() / duration).coerceIn(0f, 0.99f)
                            Box(
                                Modifier
                                    .offset(x = maxWidth * startFrac)
                                    .width(2.dp)
                                    .height((thick + 2).dp)
                                    .background(Color.White.copy(alpha = 0.9f)),
                            )
                        }
                    }
                }
            }
            Text(
                if (invertRemaining) "-${fmtTime(remaining)}" else fmtTime(state.durationMs),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.clickable(enabled = state.durationMs > 0L) { invertRemaining = !invertRemaining },
            )
        }
    }
}
