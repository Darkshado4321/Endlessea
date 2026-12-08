@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Reference Essentiel layout adapting smoothly across Classic, Glass, and Glossy HUD styles. */
object CinemaTheme : PlayerTheme {
    override val id = "cinema"
    override val label = "Essentiel"
    override val accent = Color(0xFF68D0F3)
    @Composable private fun liveAccent() = MaterialTheme.colorScheme.primary
    override val scrim = 0f

    @Composable
    override fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val hidden = state.hiddenButtons
        val padH = if (state.hudCompactMode) 6.dp else 10.dp
        val padV = if (state.hudCompactMode) 2.dp else 6.dp
        HudSurfaceContainer(
            theme = state.hudTheme,
            top = true,
            opacity = state.hudOpacity,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if ("back" !in hidden) {
                    Control(Icons.AutoMirrored.Filled.ArrowBack, "Fermer le lecteur", actions.onBack)
                }
                if ("title_meta" !in hidden) {
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(
                            dev.endlesssea.app.i18n.t(state.title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            if (state.subtitle.isNotBlank()) add(dev.endlesssea.app.i18n.t(state.subtitle))
                            if ("ambient_badge" !in hidden && state.ambientEnabled) add("Ambient")
                            if ("flow_badge" !in hidden && state.flowActiveFps > 0) add("Flow ${state.flowActiveFps}Hz")
                            if (state.abLoop.first != null) {
                                val a = fmtTime(state.abLoop.first ?: 0L)
                                val b = state.abLoop.second?.let { fmtTime(it) } ?: "…"
                                add("A–B $a→$b")
                            }
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if ("decoder_pill" !in hidden) {
                    Surface(
                        onClick = actions.onOpenDecoder,
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                    ) {
                        Text(
                            "${state.activeEngineLabel} · ${state.effectiveDecoderLabel}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        )
                    }
                }
                if ("chapters" !in hidden && state.chapters.isNotEmpty()) {
                    Control(Icons.Default.Bookmarks, "Chapitres", actions.onOpenChapters)
                }
                if ("stats" !in hidden) {
                    Control(
                        Icons.Default.Info,
                        "Statistiques vidéo",
                        actions.onToggleStats,
                        tint = if (state.statsVisible) liveAccent() else Color.White,
                    )
                }
                if ("battery_saver" !in hidden) {
                    Control(
                        Icons.Default.BatterySaver,
                        if (state.batterySaverActive) "Économie d'énergie active (appuyer pour couper)" else "Mode économie d'énergie",
                        actions.onToggleBatterySaver,
                        tint = if (state.batterySaverActive) Color(0xFF4ADE80) else Color.White,
                    )
                }
                if ("framing" !in hidden) {
                    Control(Icons.Default.AspectRatio, "Cadrage vidéo", actions.onCycleZoom)
                }
                if ("pip" !in hidden && android.os.Build.VERSION.SDK_INT >= 26) {
                    Control(Icons.Default.PictureInPictureAlt, "Image dans l'image", actions.onEnterPip)
                }
                if ("lock" !in hidden) {
                    Control(Icons.Default.Lock, "Verrouiller les commandes", actions.onToggleLock)
                }
                if ("more_settings" !in hidden) {
                    Control(Icons.Default.Settings, "Paramètres complets du lecteur", actions.onOpenMore)
                }
            }
        }
    }

    @Composable
    override fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val hidden = state.hiddenButtons
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if ("prev_ep" !in hidden) {
                Control(Icons.Default.SkipPrevious, "Épisode précédent", actions.onPrev, enabled = state.hasPrev, size = 52)
            }
            if ("step_back" !in hidden) {
                Control(Icons.Default.ChevronLeft, "Image précédente", { actions.onStepFrame(false) }, size = 48)
            }
            if ("play_pause" !in hidden) {
                val isPure = state.hudTheme == dev.endlesssea.app.di.PlayerControlTheme.PURE
                val centerSize = if (state.hudCompactMode) 60.dp else 72.dp
                Surface(
                    onClick = actions.onTogglePlay,
                    color = if (isPure) Color.Black.copy(alpha = 0.48f) else Color.White.copy(alpha = state.hudOpacity.coerceIn(0.55f, 1f)),
                    shape = CircleShape,
                    border = if (isPure) BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)) else null,
                    modifier = Modifier.size(centerSize),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (state.playing) "Mettre en pause" else "Lire",
                            tint = if (isPure) Color.White else Color(0xFF101722),
                            modifier = Modifier.size(if (state.hudCompactMode) 32.dp else 38.dp),
                        )
                    }
                }
            }
            if ("step_fwd" !in hidden) {
                Control(Icons.Default.ChevronRight, "Image suivante", { actions.onStepFrame(true) }, size = 48)
            }
            if ("next_ep" !in hidden) {
                Control(Icons.Default.SkipNext, "Épisode suivant", actions.onNext, enabled = state.hasNext, size = 52)
            }
        }
    }

    @Composable
    override fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val padH = if (state.hudCompactMode) 8.dp else 12.dp
        val padV = if (state.hudCompactMode) 4.dp else 8.dp
        HudSurfaceContainer(
            theme = state.hudTheme,
            top = false,
            opacity = state.hudOpacity,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV)) {
                Sections(state, actions, top = false)
            }
        }
    }

    @Composable
    internal fun Sections(state: PlayerControlsState, actions: PlayerControlsActions, top: Boolean) {
        if (!ReferencePlayerPlacement.showBottomSections(top)) return
        val hidden = state.hiddenButtons
        val segmentSkips = state.customSkips.filter { it.enabled }
        if (state.activeSkip != null || segmentSkips.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.activeSkip?.let { skip ->
                    SkipPill("Passer ${skip.type.label}", actions.onSkipSegment)
                }
                segmentSkips.forEach { skip ->
                    SkipPill(dev.endlesssea.app.i18n.t(skip.label)) { actions.onCustomSkip(skip) }
                }
            }
        }
        if ("megaskip" !in hidden) {
            MegaSkip(state, actions)
        }
        MultiStyleSeekBar(state, actions, liveAccent())
        val orderedTools = buildList {
            addAll(LocalPlayerToolOrder.current)
            listOf(
                "ab_loop", "bookmark", "screenshot", "mirror_h", "flip_v", "danmaku",
                "skip_editor", "customize",
            ).forEach { if (it !in this) add(it) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                orderedTools.forEach { id ->
                    when (id) {
                        "playlist" -> if ("playlist" !in hidden) {
                            Control(Icons.Default.PlaylistPlay, "Liste des épisodes", actions.onOpenPlaylist)
                        }
                        "filters" -> if ("filters" !in hidden) {
                            Control(
                                Icons.Default.AutoFixHigh,
                                "Upscale & Shaders",
                                actions.onOpenFilters,
                                tint = if (state.filterActive) liveAccent() else Color.White,
                            )
                        }
                        "quality" -> if ("quality" !in hidden) {
                            Control(Icons.Default.HighQuality, "Qualité vidéo", actions.onOpenQuality, enabled = state.hasLinks)
                        }
                        "subtitles" -> if ("subtitles" !in hidden) {
                            Control(Icons.Default.Subtitles, "Sous-titres & Traduction", actions.onOpenSubtitles)
                        }
                        "audio" -> if ("audio" !in hidden) {
                            Control(Icons.Default.Equalizer, "Audio, EQ & Paroles", actions.onOpenAudio)
                        }
                        "speed" -> if ("speed" !in hidden) {
                            Control(Icons.Default.Speed, "Vitesse ${state.speed}×", actions.onOpenSpeed)
                        }
                        "cast" -> if ("cast" !in hidden) {
                            Control(
                                if (state.isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                                state.castDeviceName?.let { "Diffusion sur $it" } ?: "Diffuser sur TV (Cast)",
                                actions.onOpenCast,
                                tint = if (state.isCasting) liveAccent() else Color.White,
                            )
                        }
                        "orientation" -> if ("orientation" !in hidden) {
                            Control(Icons.Default.ScreenRotation, "Changer l'orientation", actions.onToggleOrientation)
                        }
                        "back" -> if ("skip_back" !in hidden) {
                            JumpButton(Icons.Default.FastRewind, "Reculer de ${state.skipSeconds} secondes", state.skipSeconds) {
                                actions.onJumpRelative(-state.skipSeconds)
                            }
                        }
                        "forward" -> if ("skip_fwd" !in hidden) {
                            JumpButton(Icons.Default.FastForward, "Avancer de ${state.skipSeconds} secondes", state.skipSeconds) {
                                actions.onJumpRelative(state.skipSeconds)
                            }
                        }
                        "ab_loop" -> if ("ab_loop" !in hidden) {
                            val loopColor = if (state.abLoop.first != null) Color(0xFF4ADE80) else Color.White
                            Control(Icons.Default.Repeat, "Boucle A-B", {
                                when {
                                    state.abLoop.first == null -> actions.onSetLoopA()
                                    state.abLoop.second == null -> actions.onSetLoopB()
                                    else -> actions.onClearLoop()
                                }
                            }, tint = loopColor)
                        }
                        "bookmark" -> if ("bookmark" !in hidden) {
                            Control(Icons.Default.BookmarkAdd, "Ajouter un signet", actions.onAddBookmark)
                        }
                        "screenshot" -> if ("screenshot" !in hidden) {
                            Control(Icons.Default.CameraAlt, "Capture d'écran", actions.onCaptureScreenshot)
                        }
                        "mirror_h" -> if ("mirror_h" !in hidden) {
                            Control(
                                Icons.Default.Flip,
                                "Miroir horizontal",
                                actions.onToggleMirror,
                                tint = if (state.mirrorH) liveAccent() else Color.White,
                            )
                        }
                        "flip_v" -> if ("flip_v" !in hidden) {
                            Control(
                                Icons.Default.FlipCameraAndroid,
                                "Retournement vertical",
                                actions.onToggleFlip,
                                tint = if (state.flipV) liveAccent() else Color.White,
                            )
                        }
                        "danmaku" -> if ("danmaku" !in hidden) {
                            Control(
                                Icons.Default.Comment,
                                "Danmaku",
                                actions.onToggleDanmaku,
                                tint = if (state.danmakuEnabled) liveAccent() else Color.White,
                            )
                        }
                        "skip_editor" -> if ("skip_editor" !in hidden) {
                            Control(Icons.Default.FastForward, "Sauts personnalisés", actions.onOpenSkipEditor)
                        }
                        "customize" -> if ("customize" !in hidden) {
                            Control(Icons.Default.DashboardCustomize, "Personnaliser les boutons", actions.onOpenButtonCustomizer)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SkipPill(label: String, action: () -> Unit) {
        Surface(onClick = action, color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(20.dp)) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun MegaSkip(state: PlayerControlsState, actions: PlayerControlsActions) {
        val accent = liveAccent()
        val align = if (state.megaSkipLeft) Alignment.CenterStart else Alignment.CenterEnd
        Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = align) {
            Surface(
                color = Color(0xA60A0D16),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp))
                            .defaultMinSize(minHeight = 48.dp)
                            .combinedClickable(onClick = actions.onMegaJump, onLongClick = actions.onMegaHold)
                            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (state.megaSkipSeconds > 0) "+${state.megaSkipSeconds}s ⏭" else "Mégasaut 0s",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = actions.onMegaHold),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Modifier le mégasaut",
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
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
    private fun Control(
        icon: ImageVector,
        description: String,
        action: () -> Unit,
        enabled: Boolean = true,
        tint: Color = Color.White,
        size: Int = 48,
    ) {
        Surface(
            onClick = action,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(size.coerceAtLeast(48).dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    description,
                    tint = if (enabled) tint else tint.copy(alpha = 0.3f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
