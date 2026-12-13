@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val PlayerPillBg = Color(0xCC111823)
private val PlayerPillBorder = Color(0x26FFFFFF)
private val PlayerSubtitlePillBg = Color(0xC0122A3A)
private val PlayerAccentBlue = Color(0xFF8CD3FA)

/** Unique disposition moderne du lecteur (capsules verre sombre + accent bleu glacé). */
object CinemaTheme : PlayerTheme {
    override val id = "cinema"
    override val label = "Essentiel"
    override val accent = PlayerAccentBlue
    @Composable private fun liveAccent() = MaterialTheme.colorScheme.primary
    override val scrim = 0f

    @Composable
    override fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val hidden = state.hiddenButtons
        val padH = if (state.hudCompactMode) 10.dp else 14.dp
        val padV = if (state.hudCompactMode) 6.dp else 10.dp
        val accentColor = liveAccent()
        HudSurfaceContainer(
            top = true,
            opacity = state.hudOpacity,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if ("back" !in hidden) {
                    Surface(
                        onClick = actions.onBack,
                        shape = RoundedCornerShape(16.dp),
                        color = PlayerPillBg,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
                        modifier = Modifier.size(48.dp).testTag("player_back_btn"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Fermer le lecteur",
                                tint = accentColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                if ("title_meta" !in hidden) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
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
                            if (state.upscaleLabel.isNotBlank()) add(state.upscaleLabel)
                            if ("ambient_badge" !in hidden && state.ambientEnabled) add("Ambient")
                            if ("flow_badge" !in hidden && state.flowActiveFps > 0) add("Flow ${state.flowActiveFps}Hz")
                            if (state.abLoop.first != null) {
                                val a = fmtTime(state.abLoop.first ?: 0L)
                                val b = state.abLoop.second?.let { fmtTime(it) } ?: "…"
                                add("A–B $a→$b")
                            }
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = PlayerSubtitlePillBg,
                                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    meta,
                                    color = accentColor,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if ("decoder_pill" !in hidden) {
                        Surface(
                            onClick = actions.onOpenDecoder,
                            shape = RoundedCornerShape(12.dp),
                            color = PlayerPillBg,
                            border = BorderStroke(1.dp, PlayerPillBorder),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    state.effectiveDecoderLabel.uppercase(),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    if ("chapters" !in hidden && state.chapters.isNotEmpty()) {
                        PillIconButton(Icons.Default.Bookmarks, "Chapitres", actions.onOpenChapters)
                    }
                    if ("stats" !in hidden && state.statsVisible) {
                        PillIconButton(Icons.Default.QueryStats, "Statistiques", actions.onToggleStats, tint = accentColor)
                    }
                    if ("lock" !in hidden) {
                        PillIconButton(Icons.Default.Lock, "Verrouiller les commandes", actions.onToggleLock)
                    }
                    if ("pip" !in hidden && android.os.Build.VERSION.SDK_INT >= 26) {
                        PillIconButton(Icons.Default.PictureInPictureAlt, "Image dans l'image", actions.onEnterPip)
                    }
                    if ("more_settings" !in hidden) {
                        PillIconButton(Icons.Default.Settings, "Paramètres complets du lecteur", actions.onOpenMore, tag = "player_more_btn")
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val hidden = state.hiddenButtons
        val accentColor = liveAccent()
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            // §saut-chapitre : quand la video porte des chapitres, l'appui
            // COURT saute de chapitre en chapitre et l'appui LONG change
            // d'episode. Sans chapitre, le comportement est inchange : appui
            // court = episode. On reste dans le theme et on se sert de
            // onJumpRelative, deja cable : aucune nouvelle action a plomber
            // jusqu'au moteur.
            val chapterStarts = remember(state.chapters) {
                state.chapters.map { it.startMs }.filter { it >= 0L }.distinct().sorted()
            }
            val hasChapters = chapterStarts.size >= 2
            val jumpToMs: (Long) -> Unit = { target ->
                actions.onJumpRelative(((target - state.positionMs) / 1000L).toInt())
            }

            if ("prev_ep" !in hidden) {
                // Au-dela de 3 s dans le chapitre, un appui revient a son
                // debut plutot que de sauter au precedent — la convention de
                // tous les lecteurs audio, et elle evite de rater sa cible.
                val prevTarget = chapterStarts.lastOrNull { it < state.positionMs - 3_000L }
                    ?: chapterStarts.firstOrNull { it <= state.positionMs }
                val prevEnabled = state.hasPrev || (hasChapters && prevTarget != null)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPillBg,
                    border = BorderStroke(1.dp, PlayerPillBorder),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("player_prev_ep_btn")
                        .combinedClickable(
                            enabled = prevEnabled,
                            onClick = {
                                if (hasChapters && prevTarget != null) jumpToMs(prevTarget)
                                else if (state.hasPrev) actions.onPrev()
                            },
                            onLongClick = { if (state.hasPrev) actions.onPrev() },
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.SkipPrevious,
                            contentDescription = if (hasChapters) "Chapitre précédent (appui long : épisode précédent)"
                            else "Épisode précédent",
                            tint = if (prevEnabled) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
            if ("step_back" !in hidden && !state.playing) {
                PillIconButton(Icons.Default.ChevronLeft, "Image précédente", { actions.onStepFrame(false) }, size = 48)
            }
            if ("play_pause" !in hidden) {
                val centerSize = if (state.hudCompactMode) 64.dp else 72.dp
                Surface(
                    onClick = actions.onTogglePlay,
                    color = accentColor,
                    contentColor = Color(0xFF061B29),
                    shape = RoundedCornerShape(22.dp),
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.size(centerSize).testTag("player_play_pause_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.playing) "Mettre en pause" else "Lire",
                            tint = Color(0xFF061B29),
                            modifier = Modifier.size(if (state.hudCompactMode) 30.dp else 34.dp),
                        )
                    }
                }
            }
            if ("step_fwd" !in hidden && !state.playing) {
                PillIconButton(Icons.Default.ChevronRight, "Image suivante", { actions.onStepFrame(true) }, size = 48)
            }
            if ("next_ep" !in hidden) {
                val nextTarget = chapterStarts.firstOrNull { it > state.positionMs + 1_000L }
                val nextEnabled = state.hasNext || (hasChapters && nextTarget != null)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPillBg,
                    border = BorderStroke(1.dp, PlayerPillBorder),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("player_next_ep_btn")
                        .combinedClickable(
                            enabled = nextEnabled,
                            onClick = {
                                // Au dernier chapitre il n'y a plus de cible :
                                // on retombe sur l'episode suivant.
                                if (hasChapters && nextTarget != null) jumpToMs(nextTarget)
                                else if (state.hasNext) actions.onNext()
                            },
                            onLongClick = { if (state.hasNext) actions.onNext() },
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.SkipNext,
                            contentDescription = if (hasChapters) "Chapitre suivant (appui long : épisode suivant)"
                            else "Épisode suivant",
                            tint = if (nextEnabled) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }

    @Composable
    override fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val padH = if (state.hudCompactMode) 10.dp else 14.dp
        val padV = if (state.hudCompactMode) 6.dp else 10.dp
        HudSurfaceContainer(
            top = false,
            opacity = state.hudOpacity,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Sections(state, actions, top = false)
            }
        }
    }

    @Composable
    internal fun Sections(state: PlayerControlsState, actions: PlayerControlsActions, top: Boolean) {
        if (!ReferencePlayerPlacement.showBottomSections(top)) return
        val hidden = state.hiddenButtons
        val accentColor = liveAccent()
        val duration = state.durationMs.coerceAtLeast(1L)
        val previewPosMs = ((state.dragFraction ?: (state.positionMs.toFloat() / duration)).coerceIn(0f, 1f) * duration).toLong()
        val remainingMs = (duration - previewPosMs).coerceAtLeast(0L)
        var showRemaining by remember { mutableStateOf(false) }

        val segmentSkips = state.customSkips.filter { it.enabled }
        val hasMega = "megaskip" !in hidden
        if (state.activeSkip != null || segmentSkips.isNotEmpty() || hasMega) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasMega && state.megaSkipLeft) {
                        MegaSkipChip(state, actions, accentColor)
                    }
                    state.activeSkip?.let { skip ->
                        SkipPill("Passer ${skip.type.label}", actions.onSkipSegment, accentColor)
                    }
                    segmentSkips.forEach { skip ->
                        SkipPill(dev.endlesssea.app.i18n.t(skip.label), { actions.onCustomSkip(skip) }, accentColor)
                    }
                }
                if (hasMega && !state.megaSkipLeft) {
                    Spacer(Modifier.width(8.dp))
                    MegaSkipChip(state, actions, accentColor)
                }
            }
        }

        // Sleek full-width seekbar with vertical bar thumb
        PlayerSeekBar(
            state = state,
            actions = actions,
            accent = accentColor,
            inlineTimes = false,
        )

        // Bottom control row: [Time pill] [Playlist]  [Unified frosted action capsule]  [Remaining/Total pill]
        val orderedTools = buildList {
            addAll(LocalPlayerToolOrder.current)
            listOf(
                "ab_loop", "bookmark", "screenshot", "mirror_h", "flip_v", "danmaku",
                "skip_editor", "customize",
            ).forEach { if (it !in this) add(it) }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PlayerPillBg,
                border = BorderStroke(1.dp, PlayerPillBorder),
            ) {
                Text(
                    fmtTime(previewPosMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            if ("playlist" !in hidden) {
                PillIconButton(
                    Icons.Default.PlaylistPlay,
                    "Liste des épisodes",
                    actions.onOpenPlaylist,
                    size = 48,
                    tag = "player_playlist_btn",
                )
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(22.dp),
                color = PlayerPillBg,
                border = BorderStroke(1.dp, PlayerPillBorder),
            ) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    orderedTools.forEach { id ->
                        when (id) {
                            "filters" -> if ("filters" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.Tune,
                                    "Upscale & Shaders",
                                    actions.onOpenFilters,
                                    tint = if (state.filterActive) accentColor else Color.White,
                                )
                            }
                            "quality" -> if ("quality" !in hidden) {
                                ToolbarIcon(Icons.Default.HighQuality, "Qualité vidéo", actions.onOpenQuality, enabled = state.hasLinks)
                            }
                            "subtitles" -> if ("subtitles" !in hidden) {
                                ToolbarIcon(Icons.Default.Subtitles, "Sous-titres & Synchro", actions.onOpenSubtitles, tag = "player_subtitles_btn")
                            }
                            "audio" -> if ("audio" !in hidden) {
                                ToolbarIcon(Icons.AutoMirrored.Filled.ArrowBack.let { Icons.Default.VolumeUp }, "Audio, EQ & Paroles", actions.onOpenAudio, tag = "player_audio_btn")
                            }
                            "speed" -> if ("speed" !in hidden) {
                                val speedActive = kotlin.math.abs(state.speed - 1f) > 0.02f
                                Surface(
                                    onClick = actions.onOpenSpeed,
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (speedActive) accentColor.copy(alpha = 0.22f) else Color.Transparent,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("player_speed_btn"),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Speed,
                                            contentDescription = "Vitesse ${state.speed}×",
                                            tint = if (speedActive) accentColor else Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        if (speedActive) {
                                            Text(
                                                "%.2f×".format(state.speed).replace(".00×", "×").replace("0×", "×"),
                                                color = accentColor,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            "orientation" -> if ("orientation" !in hidden) {
                                ToolbarIcon(Icons.Default.ScreenRotation, "Changer l'orientation", actions.onToggleOrientation)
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
                            "cast" -> if ("cast" !in hidden) {
                                ToolbarIcon(
                                    if (state.isCasting) Icons.Default.CastConnected else Icons.Default.Cast,
                                    state.castDeviceName?.let { "Diffusion sur $it" } ?: "Diffuser sur TV (Cast)",
                                    actions.onOpenCast,
                                    tint = if (state.isCasting) accentColor else Color.White,
                                )
                            }
                            "ab_loop" -> if ("ab_loop" !in hidden) {
                                val loopColor = if (state.abLoop.first != null) Color(0xFF4ADE80) else Color.White
                                ToolbarIcon(Icons.Default.Repeat, "Boucle A-B", {
                                    when {
                                        state.abLoop.first == null -> actions.onSetLoopA()
                                        state.abLoop.second == null -> actions.onSetLoopB()
                                        else -> actions.onClearLoop()
                                    }
                                }, tint = loopColor)
                            }
                            "bookmark" -> if ("bookmark" !in hidden) {
                                ToolbarIcon(Icons.Default.BookmarkAdd, "Ajouter un signet", actions.onAddBookmark)
                            }
                            "screenshot" -> if ("screenshot" !in hidden) {
                                ToolbarIcon(Icons.Default.CameraAlt, "Capture d'écran", actions.onCaptureScreenshot)
                            }
                            "mirror_h" -> if ("mirror_h" !in hidden) {
                                ToolbarIcon(Icons.Default.Flip, "Miroir horizontal", actions.onToggleMirror, tint = if (state.mirrorH) accentColor else Color.White)
                            }
                            "flip_v" -> if ("flip_v" !in hidden) {
                                ToolbarIcon(Icons.Default.FlipCameraAndroid, "Retournement vertical", actions.onToggleFlip, tint = if (state.flipV) accentColor else Color.White)
                            }
                            "danmaku" -> if ("danmaku" !in hidden) {
                                ToolbarIcon(Icons.Default.Comment, "Danmaku", actions.onToggleDanmaku, tint = if (state.danmakuEnabled) accentColor else Color.White)
                            }
                            "skip_editor" -> if ("skip_editor" !in hidden) {
                                ToolbarIcon(Icons.Default.FastForward, "Sauts personnalisés", actions.onOpenSkipEditor)
                            }
                            "customize" -> if ("customize" !in hidden) {
                                ToolbarIcon(Icons.Default.DashboardCustomize, "Personnaliser les boutons", actions.onOpenButtonCustomizer)
                            }
                        }
                    }
                }
            }

            if ("time_remaining" !in hidden) {
                Surface(
                    onClick = { if (state.durationMs > 0L) showRemaining = !showRemaining },
                    shape = RoundedCornerShape(20.dp),
                    color = PlayerPillBg,
                    border = BorderStroke(1.dp, PlayerPillBorder),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                ) {
                    Text(
                        if (showRemaining && state.durationMs > 0L) "-${fmtTime(remainingMs)}" else fmtTime(state.durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun SkipPill(label: String, action: () -> Unit, accentColor: Color) {
        Surface(
            onClick = action,
            color = accentColor.copy(alpha = 0.22f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
        ) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun MegaSkipChip(state: PlayerControlsState, actions: PlayerControlsActions, accentColor: Color) {
        Surface(
            color = PlayerPillBg,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, PlayerPillBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .defaultMinSize(minHeight = 46.dp)
                .combinedClickable(onClick = actions.onMegaJump, onLongClick = actions.onMegaHold)
                .testTag("player_megaskip_pill"),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (state.megaSkipSeconds > 0) "+${state.megaSkipSeconds}" else "0s",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }

    @Composable
    private fun PillIconButton(
        icon: ImageVector,
        description: String,
        action: () -> Unit,
        tint: Color = Color.White,
        size: Int = 48,
        tag: String = "",
    ) {
        Surface(
            onClick = action,
            shape = RoundedCornerShape(16.dp),
            color = PlayerPillBg,
            border = BorderStroke(1.dp, PlayerPillBorder),
            modifier = Modifier.size(size.coerceAtLeast(48).dp).then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, description, tint = tint, modifier = Modifier.size(21.dp))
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
                Icon(icon, description, tint = Color.White, modifier = Modifier.size(21.dp))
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
    private fun ToolbarIcon(
        icon: ImageVector,
        description: String,
        action: () -> Unit,
        enabled: Boolean = true,
        tint: Color = Color.White,
        tag: String = "",
    ) {
        Surface(
            onClick = action,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(46.dp).minimumInteractiveComponentSize().then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    description,
                    tint = if (enabled) tint else tint.copy(alpha = 0.3f),
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
