@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val PlayerGlassBg = Color(0xCC0D131E)
private val PlayerGlassDeepBg = Color(0xE0090E17)
private val PlayerGlassBorder = Color(0x2BFFFFFF)
private val PlayerAccentPillBg = Color(0xC8102638)
private val PlayerAccentBlue = Color(0xFF8CD3FA)

/** Redesigned Essentiel cinema HUD : layered obsidian glass capsules, adaptive accent glow, and live status pills. */
object CinemaTheme : PlayerTheme {
    override val id = "cinema"
    override val label = "Essentiel"
    override val accent = PlayerAccentBlue
    @Composable private fun liveAccent() = MaterialTheme.colorScheme.primary
    override val scrim = 0f
    override val description =
        "Habillage complet : rangée d'outils, pastilles d'information et surfaces vitrées."

    @Composable
    override fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) {
        val hidden = state.hiddenButtons
        val padH = if (state.hudCompactMode) 10.dp else 16.dp
        val padV = if (state.hudCompactMode) 6.dp else 12.dp
        val accentColor = liveAccent()

        HudSurfaceContainer(
            top = true,
            opacity = state.hudOpacity,
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
          Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if ("back" !in hidden) {
                    Surface(
                        onClick = actions.onBack,
                        shape = RoundedCornerShape(16.dp),
                        color = PlayerGlassBg,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.size(48.dp).playerFocusRing(accentColor, RoundedCornerShape(16.dp)).testTag("player_back_btn"),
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
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            dev.endlesssea.app.i18n.t(state.title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(shadow = HudTextShadow),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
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
                                    color = PlayerAccentPillBg,
                                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.3f)),
                                ) {
                                    Text(
                                        meta,
                                        color = accentColor,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (state.audioBoostPercent > 100 || state.eqEnabled) {
                                Surface(
                                    onClick = actions.onOpenAudio,
                                    shape = RoundedCornerShape(10.dp),
                                    color = PlayerGlassBg,
                                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
                                        .playerFocusRing(accentColor, RoundedCornerShape(10.dp)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            buildList {
                                                if (state.audioBoostPercent > 100) add("${state.audioBoostPercent}%")
                                                if (state.eqEnabled) add("EQ")
                                            }.joinToString(" · "),
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                            if (state.sleepTimerActive && state.sleepTimerLabel.isNotBlank()) {
                                Surface(
                                    onClick = actions.onOpenSleepTimer,
                                    shape = RoundedCornerShape(10.dp),
                                    color = PlayerAccentPillBg,
                                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
                                        .playerFocusRing(accentColor, RoundedCornerShape(10.dp)),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Bedtime,
                                            contentDescription = "Minuterie active",
                                            tint = accentColor,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            state.sleepTimerLabel,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                // Right top action capsule cluster
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerGlassBg,
                    border = BorderStroke(1.dp, PlayerGlassBorder),
                    modifier = Modifier.widthIn(max = 360.dp),
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if ("decoder_pill" !in hidden) {
                            Surface(
                                onClick = actions.onOpenDecoder,
                                shape = RoundedCornerShape(12.dp),
                                color = accentColor.copy(alpha = 0.14f),
                                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
                                    .playerFocusRing(accentColor, RoundedCornerShape(12.dp)),
                            ) {
                                Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        state.effectiveDecoderLabel,
                                        color = accentColor,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                        if ("chapters" !in hidden && state.chapters.isNotEmpty()) {
                            ToolbarIcon(Icons.Default.Bookmarks, "Chapitres", actions.onOpenChapters)
                        }
                        if ("stats" !in hidden) {
                            ToolbarIcon(Icons.Default.QueryStats, "Statistiques", actions.onToggleStats, tint = if (state.statsVisible) accentColor else Color.White)
                        }
                        if ("battery_saver" !in hidden) {
                            ToolbarIcon(Icons.Default.BatterySaver, "Économie d'énergie", actions.onToggleBatterySaver, tint = if (state.batterySaverActive) Color(0xFF4ADE80) else Color.White)
                        }
                        if ("sync_bar" !in hidden) {
                            val syncOffsetActive = state.audioDelayMs != 0L || state.subtitleDelayMs != 0L || state.syncBarVisible
                            ToolbarIcon(
                                Icons.Default.Sync,
                                "Synchro live Audio / Sous-titres",
                                actions.onToggleSyncBar,
                                tint = if (syncOffsetActive) accentColor else Color.White,
                                tag = "player_sync_bar_btn",
                            )
                        }
                        if ("quick_fit" !in hidden) {
                            val isCropped = state.zoomMode == 1
                            ToolbarIcon(
                                if (isCropped) Icons.Default.FitScreen else Icons.Default.Crop,
                                if (isCropped) "Ajuster l'image" else "Recadrer plein écran",
                                actions.onToggleQuickFitCrop,
                                tint = if (isCropped) accentColor else Color.White,
                                tag = "player_quick_fit_crop_btn",
                            )
                        }
                        if ("lock" !in hidden) {
                            ToolbarIcon(Icons.Default.Lock, "Verrouiller les commandes", actions.onToggleLock, tag = "player_lock_btn")
                        }
                        if ("pip" !in hidden && android.os.Build.VERSION.SDK_INT >= 26 && state.pipSupported) {
                            ToolbarIcon(Icons.Default.PictureInPictureAlt, "Image dans l'image (PiP)", actions.onEnterPip, tag = "player_pip_btn")
                        }
                        // « Paramètres du lecteur » a rejoint la barre d'outils du bas,
                        // entre « Minuterie » et « Cadrage ». Voir PlayerToolOrder.DEFAULT.
                    }
                }
            }
            // §es-004 : seekbar/outils en haut si réglés ainsi.
            if (state.seekbarAtTop || state.toolsAtTop) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = padH, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Sections(state, actions, top = true)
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
        val spacing = if (state.hudCompactMode) 20.dp else 22.dp

        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            val chapterStarts = remember(state.chapters) {
                state.chapters.map { it.startMs }.filter { it >= 0L }.distinct().sorted()
            }
            val hasChapters = chapterStarts.size >= 2
            val jumpToMs: (Long) -> Unit = { target ->
                actions.onJumpRelative(((target - state.positionMs) / 1000L).toInt())
            }

            if ("prev_ep" !in hidden) {
                val prevTarget = chapterStarts.lastOrNull { it < state.positionMs - 3_000L }
                    ?: chapterStarts.firstOrNull { it <= state.positionMs }
                val prevEnabled = state.hasPrev || (hasChapters && prevTarget != null)
                Surface(
                    shape = CircleShape,
                    color = PlayerGlassBg,
                    border = BorderStroke(1.dp, PlayerGlassBorder),
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .playerFocusRing(accentColor, CircleShape)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (hasChapters) "Chapitre précédent (appui long : épisode précédent)"
                            else "Épisode précédent"
                            if (!prevEnabled) {
                                disabled()
                                stateDescription = "Aucun épisode précédent"
                            }
                        }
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
contentDescription = null,
                            tint = if (prevEnabled) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            if (!state.hudCompactMode && "skip_back" !in hidden) {
                CenterJumpCircle(
                    seconds = state.skipSeconds,
                    forward = false,
                    onClick = { actions.onJumpRelative(-state.skipSeconds) },
                )
            }

            if ("step_back" !in hidden && !state.playing) {
                PillIconButton(Icons.Default.ChevronLeft, "Image précédente", { actions.onStepFrame(false) }, size = 48)
            }

            if ("play_pause" !in hidden) {
                val centerSize = if (state.hudCompactMode) 66.dp else 76.dp
                Box(
                    modifier = Modifier
                        .size(centerSize + 14.dp)
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.34f), Color.Transparent),
                            ),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        onClick = actions.onTogglePlay,
                        color = accentColor,
                        contentColor = dev.endlesssea.app.ui.theme.contrastForeground(accentColor),
                        shape = CircleShape,
                        shadowElevation = 12.dp,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.38f)),
                        modifier = Modifier.size(centerSize).playerFocusRing(accentColor, CircleShape).testTag("player_play_pause_btn"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.buffering) {
                                CircularProgressIndicator(
                                    color = dev.endlesssea.app.ui.theme
                                        .contrastForeground(accentColor),
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(
                                        if (state.hudCompactMode) 28.dp else 34.dp,
                                    ),
                                )
                            } else {
                                Icon(
                                    if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (state.playing) "Mettre en pause" else "Lire",
                                    tint = dev.endlesssea.app.ui.theme.contrastForeground(accentColor),
                                    modifier = Modifier.size(if (state.hudCompactMode) 32.dp else 38.dp),
                                )
                            }
                        }
                    }
                }
            }

            if ("step_fwd" !in hidden && !state.playing) {
                PillIconButton(Icons.Default.ChevronRight, "Image suivante", { actions.onStepFrame(true) }, size = 48)
            }

            if (!state.hudCompactMode && "skip_fwd" !in hidden) {
                CenterJumpCircle(
                    seconds = state.skipSeconds,
                    forward = true,
                    onClick = { actions.onJumpRelative(state.skipSeconds) },
                )
            }

            if ("next_ep" !in hidden) {
                val nextTarget = chapterStarts.firstOrNull { it > state.positionMs + 1_000L }
                val nextEnabled = state.hasNext || (hasChapters && nextTarget != null)
                Surface(
                    shape = CircleShape,
                    color = PlayerGlassBg,
                    border = BorderStroke(1.dp, PlayerGlassBorder),
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .playerFocusRing(accentColor, CircleShape)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = if (hasChapters) "Chapitre suivant (appui long : épisode suivant)"
                            else "Épisode suivant"
                            if (!nextEnabled) {
                                disabled()
                                stateDescription = "Aucun épisode suivant"
                            }
                        }
                        .testTag("player_next_ep_btn")
                        .combinedClickable(
                            enabled = nextEnabled,
                            onClick = {
                                if (hasChapters && nextTarget != null) jumpToMs(nextTarget)
                                else if (state.hasNext) actions.onNext()
                            },
                            onLongClick = { if (state.hasNext) actions.onNext() },
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.SkipNext,
contentDescription = null,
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
        val padH = if (state.hudCompactMode) 10.dp else 16.dp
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
        // §es-004 : chaque section vit en haut ou en bas selon le réglage,
        // jamais aux deux endroits. Les pastilles de saut restent en bas.
        val showSeekbar = state.seekbarAtTop == top
        val showDock = state.toolsAtTop == top
        if (top && !showSeekbar && !showDock) return
        val hidden = state.hiddenButtons
        val accentColor = liveAccent()

        val segmentSkips = state.customSkips.filter { it.enabled }
        val hasMega = megaSkipVisible(hidden, state.megaSkipSeconds)
        if (!top && (state.activeSkip != null || segmentSkips.isNotEmpty() || hasMega)) {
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
                        SkipPill(skipPillLabel(skip.type.label, state.skipCountdown), actions.onSkipSegment, accentColor)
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

        // Seekbar AVEC les temps sur sa propre ligne.
        //
        // Avant, la barre etait suivie de DEUX rangees : une pour les temps,
        // une pour les outils. `inlineTimes = true` ramene la position a gauche
        // et la duree / le temps restant a droite, sur la ligne meme de la
        // barre : il ne reste donc qu'UNE SEULE rangee en dessous, le dock
        // d'outils. Rien n'est perdu au passage — le mode inline garde le
        // basculement duree / temps restant au toucher ainsi que l'heure de
        // fin estimee.
        if (showSeekbar) {
            PlayerSeekBar(
                state = state,
                actions = actions,
                accent = accentColor,
                inlineTimes = true,
            )
        }

        if (showDock) {
        // Bottom frosted glass tool dock
        // Tranche 14-J : dock compact par défaut (immédiat + ⋯), hub unique.
        val orderedTools = PlayerDockLogic.visibleDockTools(
            LocalPlayerToolOrder.current, hidden, state.dockCompact,
            PlayerDockLogic.activeToolIds(state),
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // « Épisodes » n'est plus un bouton isolé collé à gauche : il fait
            // maintenant partie de la barre d'outils ordonnée, ce qui recentre le dock.
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = PlayerGlassDeepBg,
                border = BorderStroke(1.dp, PlayerGlassBorder),
            ) {
                // Le defilement horizontal mesure la rangee sur son contenu : placee
                // dans une Box centree, elle est donc CENTREE tant qu'elle tient a
                // l'ecran, et defile seulement au-dela.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    orderedTools.forEach { id ->
                        when (id) {
                            "more_settings" -> if ("more_settings" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.Settings,
                                    "Paramètres du lecteur",
                                    actions.onOpenMore,
                                    tag = "player_more_btn",
                                )
                            }
                            "playlist" -> if ("playlist" !in hidden) {
                                ToolbarIcon(
                                    Icons.AutoMirrored.Filled.PlaylistPlay,
                                    "Épisodes",
                                    actions.onOpenPlaylist,
                                    tag = "player_playlist_btn",
                                )
                            }
                            "quality" -> if ("quality" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.HighQuality,
                                    "Qualité vidéo",
                                    actions.onOpenQuality,
                                    enabled = state.hasLinks,
                                    disabledDescription = "Aucun lien qualité disponible",
                                    tag = "player_quality_btn",
                                )
                            }
                            "subtitles" -> if ("subtitles" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.Subtitles,
                                    "Sous-titres",
                                    actions.onOpenSubtitles,
                                    tag = "player_subtitles_btn",
                                )
                            }
                            "subtitle_style" -> if ("subtitle_style" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.FormatSize,
                                    "Style des sous-titres",
                                    actions.onOpenSubtitleStyle,
                                    tag = "player_sub_style_btn",
                                )
                            }
                            "audio" -> if ("audio" !in hidden) {
                                val audioActive = state.audioBoostPercent > 100 || state.eqEnabled
                                ToolbarPillButton(
                                    icon = Icons.Default.GraphicEq,
                                    label = when {
                                        state.audioBoostPercent > 100 -> "${state.audioBoostPercent}%"
                                        state.eqEnabled -> "EQ"
                                        else -> null
                                    },
                                    description = "Audio & Égaliseur",
                                    active = audioActive,
                                    accentColor = accentColor,
                                    onClick = actions.onOpenAudio,
                                    tag = "player_audio_btn",
                                )
                            }
                            "speed" -> if ("speed" !in hidden) {
                                val speedActive = kotlin.math.abs(state.speed - 1f) > 0.02f
                                val speedLabel = formatSpeedCompact(state.speed)
                                ToolbarPillButton(
                                    icon = Icons.Default.Speed,
                                    label = speedLabel,
                                    description = "Vitesse $speedLabel",
                                    active = speedActive,
                                    accentColor = accentColor,
                                    onClick = actions.onOpenSpeed,
                                    tag = "player_speed_btn",
                                )
                            }
                            "framing" -> if ("framing" !in hidden) {
                                val framingActive = state.zoomMode != 0 || state.manualZoom
                                val framingBadge = when (state.zoomMode) {
                                    1 -> "Recadrer"
                                    2 -> "Étirer"
                                    3 -> "Fond flou"
                                    4 -> "16:9"
                                    5 -> "4:3"
                                    6 -> "21:9"
                                    7 -> "18:9"
                                    8 -> "2.35:1"
                                    else -> if (state.manualZoom) "Zoom" else null
                                }
                                ToolbarPillButton(
                                    icon = Icons.Default.AspectRatio,
                                    label = framingBadge,
                                    description = "Cadrage & Format",
                                    active = framingActive,
                                    accentColor = accentColor,
                                    onClick = actions.onOpenFraming,
                                    tag = "player_framing_btn",
                                )
                            }
                            "sleep_shortcut" -> if ("sleep_shortcut" !in hidden) {
                                ToolbarPillButton(
                                    icon = Icons.Default.Bedtime,
                                    label = if (state.sleepTimerActive && state.sleepTimerLabel.isNotBlank()) state.sleepTimerLabel else null,
                                    description = "Minuterie de veille",
                                    active = state.sleepTimerActive,
                                    accentColor = accentColor,
                                    onClick = actions.onOpenSleepTimer,
                                    tag = "player_sleep_btn",
                                )
                            }
                            "filters" -> if ("filters" !in hidden) {
                                ToolbarIcon(
                                    Icons.Default.Tune,
                                    "Image & Upscale",
                                    actions.onOpenFilters,
                                    tint = if (state.filterActive) accentColor else Color.White,
                                    tag = "player_filters_btn",
                                )
                            }
                            "orientation" -> if ("orientation" !in hidden) {
                                ToolbarIcon(Icons.Default.ScreenRotation, "Rotation de l'écran", actions.onToggleOrientation)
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
                                ToolbarIcon(Icons.AutoMirrored.Filled.Comment, "Danmaku", actions.onToggleDanmaku, tint = if (state.danmakuEnabled) accentColor else Color.White)
                            }
                            "skip_editor" -> if ("skip_editor" !in hidden) {
                                ToolbarIcon(Icons.Default.DoubleArrow, "Raccourcis de saut", actions.onOpenSkipEditor)
                            }
                            "customize" -> if ("customize" !in hidden) {
                                ToolbarIcon(Icons.Default.DashboardCustomize, "Personnaliser le HUD", actions.onOpenButtonCustomizer)
                            }
                            // §es-090 : tout nouvel outil du registre est rendu
                            // génériquement, sans toucher à ce thème.
                            else -> if (id !in hidden) {
                                toolBinding(id, state, actions)?.let { binding ->
                                    GenericToolButton(id, binding, accentColor, ToolButtonStyle.BARE)
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }
    }

    private fun formatSpeedCompact(speed: Float): String =
        "${formatPlayerSpeed(speed)}×"

    @Composable
    private fun CenterJumpCircle(
        seconds: Int,
        forward: Boolean,
        onClick: () -> Unit,
    ) {
        val exactVector = when {
            !forward && seconds == 5 -> Icons.Default.Replay5
            !forward && seconds == 10 -> Icons.Default.Replay10
            !forward && seconds == 30 -> Icons.Default.Replay30
            forward && seconds == 5 -> Icons.Default.Forward5
            forward && seconds == 10 -> Icons.Default.Forward10
            forward && seconds == 30 -> Icons.Default.Forward30
            else -> null
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = PlayerGlassBg,
            border = BorderStroke(1.dp, PlayerGlassBorder),
            modifier = Modifier
                .size(48.dp)
                .playerFocusRing(liveAccent(), CircleShape)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription =
                        if (forward) "Avancer de $seconds secondes" else "Reculer de $seconds secondes"
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (exactVector != null) {
                    Icon(
                        imageVector = exactVector,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (forward) Icons.Default.FastForward else Icons.Default.FastRewind,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = "${seconds}s",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ToolbarPillButton(
        icon: ImageVector,
        label: String?,
        description: String,
        active: Boolean,
        accentColor: Color,
        onClick: () -> Unit,
        tag: String = "",
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = if (active) accentColor.copy(alpha = 0.22f) else Color.Transparent,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .playerFocusRing(accentColor, RoundedCornerShape(16.dp))
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = description +
                        (label?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "")
                    if (active) stateDescription = "Activé"
                }
                .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        ) {
            Row(
                Modifier.padding(horizontal = if (label != null) 10.dp else 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) accentColor else Color.White,
                    modifier = Modifier.size(20.dp),
                )
                if (!label.isNullOrBlank()) {
                    Text(
                        text = label,
                        color = accentColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    @Composable
    private fun SkipPill(label: String, action: () -> Unit, accentColor: Color) {
        Surface(
            onClick = action,
            color = accentColor.copy(alpha = 0.24f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
            modifier = Modifier.defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp).playerFocusRing(accentColor, RoundedCornerShape(20.dp)),
        ) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun MegaSkipChip(state: PlayerControlsState, actions: PlayerControlsActions, accentColor: Color) {
        Surface(
            color = PlayerGlassDeepBg,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
                .playerFocusRing(accentColor, RoundedCornerShape(20.dp))
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription =
                        "Avancer de ${state.megaSkipSeconds} secondes (appui long : choisir le saut)"
                }
                .combinedClickable(onClick = actions.onMegaJump, onLongClick = actions.onMegaHold)
                .testTag("player_megaskip_pill"),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    "+${state.megaSkipSeconds}s",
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
        val accent = liveAccent()
        val shape = RoundedCornerShape(16.dp)
        Surface(
            onClick = action,
            shape = shape,
            color = PlayerGlassBg,
            border = BorderStroke(1.dp, PlayerGlassBorder),
            modifier = Modifier
                .size(size.coerceAtLeast(48).dp)
                .playerFocusRing(accent, shape)
                .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, description, tint = tint, modifier = Modifier.size(22.dp))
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
        disabledDescription: String? = null,
    ) {
        val accent = liveAccent()
        Surface(
            onClick = action,
            enabled = enabled,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .playerFocusRing(accent, CircleShape)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = description
                    if (!enabled) {
                        disabled()
                        disabledDescription?.let { stateDescription = it }
                    }
                }
                .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
