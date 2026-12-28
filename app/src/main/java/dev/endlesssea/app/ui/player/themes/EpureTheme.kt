package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DoubleArrow
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Habillage « Épuré » du lecteur.
 *
 * Attention au nommage : l'habillage historique porte l'identifiant
 * `cinema` mais s'affiche sous le libelle « Essentiel ». Celui-ci devait
 * donc prendre un autre nom pour que les deux puces de reglage ne portent
 * pas le meme texte.
 *
 * Parti pris : on ne montre
 * que ce qui sert pendant la lecture. Pas de voile epais, pas de capsule
 * en verre, icones nues sur un voile discret.
 *
 * §es-091 : la premiere version figeait sa propre selection de boutons et
 * ignorait toute la personnalisation du lecteur — boutons masques
 * ([PlayerControlsState.hiddenButtons], donc aussi les presets
 * Essentiel/Complet/Minimaliste/Épuré qui ne font que remplir cet
 * ensemble), ordre des outils ([LocalPlayerToolOrder]) et reglages de la
 * barre de progression (epaisseur, arrondi, pastille, temps restant).
 * Choisir « Épuré » annulait donc silencieusement les choix de
 * l'utilisateur, et plusieurs feuilles (qualite, episodes, parametres,
 * minuterie…) n'etaient plus accessibles du tout.
 *
 * Desormais les deux habillages honorent exactement la meme
 * personnalisation ; seul le dessin differe. Concretement :
 *  - chaque outil est rendu si et seulement si son identifiant n'est pas
 *    masque, avec les memes conditions d'etat que `cinema` (chapitres
 *    presents, statistiques visibles, economie d'energie active…) ;
 *  - la rangee d'outils du bas suit [LocalPlayerToolOrder] et defile
 *    horizontalement, comme le dock de `cinema`;
 *  - la progression est la [PlayerSeekBar] commune, donc epaisseur,
 *    arrondi, pastille, tampon, chapitres, signets, boucle A–B et temps
 *    restant suivent les reglages de l'utilisateur ;
 *  - vitesse et cadrage ouvrent leurs feuilles (comme `cinema`) au lieu
 *    de cycler en aveugle.
 *
 * Le rendu reste construit a partir des atomes partages
 * ([SkinIconButton], [SkinPlayButton], [SkinChip]) : aucun composant
 * propre a `cinema` n'est recopie ici.
 */
object EpureTheme : PlayerTheme {

    override val id: String = "epure"
    override val label: String = "Épuré"

    /** Voile discret : on veut voir l'image, pas l'habillage. */
    override val scrim: Float = 0.28f
    override val progressThickness: Int = 3
    override val rounded: Boolean = false
    override val playSize: Int = 66
    override val description =
        "Commandes réduites à l'essentiel, voile léger, barre fine. " +
            "Les fonctions avancées restent dans les feuilles de réglages."

    @Composable
    override fun TopControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        val hidden = state.hiddenButtons
        val accent = MaterialTheme.colorScheme.primary
        val padH = if (state.hudCompactMode) 6.dp else 10.dp
        HudSurfaceContainer(top = true, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
          Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if ("back" !in hidden) {
                    SkinIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        description = "Retour",
                        onClick = actions.onBack,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if ("title_meta" !in hidden) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(shadow = HudTextShadow),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildList {
                            if (state.subtitle.isNotBlank()) add(state.subtitle)
                            if (state.upscaleLabel.isNotBlank()) add(state.upscaleLabel)
                            if ("ambient_badge" !in hidden && state.ambientEnabled) add("Ambient")
                            if ("flow_badge" !in hidden && state.flowActiveFps > 0) {
                                add("Flow ${state.flowActiveFps}Hz")
                            }
                            if (state.abLoop.first != null) {
                                val a = fmtTime(state.abLoop.first ?: 0L)
                                val b = state.abLoop.second?.let { fmtTime(it) } ?: "…"
                                add("A–B $a→$b")
                            }
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Row(
                    Modifier.widthIn(max = 280.dp).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                if ("decoder_pill" !in hidden) {
                    SkinChip(
                        label = state.effectiveDecoderLabel,
                        active = false,
                        accent = accent,
                        onClick = actions.onOpenDecoder,
                        border = false,
                    )
                }
                if ("chapters" !in hidden && state.chapters.isNotEmpty()) {
                    ToolIcon(Icons.Filled.Bookmarks, "Chapitres", actions.onOpenChapters)
                }
                if ("stats" !in hidden) {
                    ToolIcon(Icons.Filled.QueryStats, "Statistiques", actions.onToggleStats, tint = if (state.statsVisible) accent else Color.White)
                }
                if ("battery_saver" !in hidden) {
                    ToolIcon(
                        Icons.Filled.BatterySaver,
                        "Économie d'énergie",
                        actions.onToggleBatterySaver,
                        tint = if (state.batterySaverActive) Color(0xFF4ADE80) else Color.White,
                    )
                }
                if ("sync_bar" !in hidden) {
                    val syncActive = state.audioDelayMs != 0L ||
                        state.subtitleDelayMs != 0L || state.syncBarVisible
                    ToolIcon(
                        Icons.Filled.Sync,
                        "Synchro live Audio / Sous-titres",
                        actions.onToggleSyncBar,
                        tint = if (syncActive) accent else Color.White,
                    )
                }
                if ("quick_fit" !in hidden) {
                    val cropped = state.zoomMode == 1
                    ToolIcon(
                        if (cropped) Icons.Filled.FitScreen else Icons.Filled.Crop,
                        if (cropped) "Ajuster l'image" else "Recadrer plein écran",
                        actions.onToggleQuickFitCrop,
                        tint = if (cropped) accent else Color.White,
                    )
                }
                if ("lock" !in hidden) {
                    ToolIcon(Icons.Filled.Lock, "Verrouiller les commandes", actions.onToggleLock)
                }
                if ("pip" !in hidden && android.os.Build.VERSION.SDK_INT >= 26 && state.pipSupported) {
                    ToolIcon(Icons.Filled.PictureInPictureAlt, "Mode fenêtre", actions.onEnterPip)
                }
                }
            }
            // §es-004 : seekbar/outils en haut si réglés ainsi.
            if (state.seekbarAtTop) {
                PlayerSeekBar(
                    state = state, actions = actions, accent = accent, inlineTimes = true,
                )
            }
            if (state.toolsAtTop) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = padH),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PlayerDockLogic.visibleDockTools(
                        LocalPlayerToolOrder.current, hidden, state.dockCompact,
                        PlayerDockLogic.activeToolIds(state),
                    ).forEach { id ->
                        toolBinding(id, state, actions)?.let { binding ->
                            GenericToolButton(id, binding, accent, ToolButtonStyle.BARE)
                        }
                    }
                }
            }
          }
        }
    }

    @Composable
    override fun CenterControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        val hidden = state.hiddenButtons
        // Meme logique chapitres que cinema : precedent/suivant sautent de
        // chapitre en chapitre quand il y en a, sinon d'episode en episode.
        val chapterStarts = remember(state.chapters) {
            state.chapters.map { it.startMs }.filter { it >= 0L }.distinct().sorted()
        }
        val hasChapters = chapterStarts.size >= 2
        fun jumpTo(targetMs: Long) {
            actions.onJumpRelative(((targetMs - state.positionMs) / 1000L).toInt())
        }
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (state.hudCompactMode) 18.dp else 28.dp),
        ) {
            if ("prev_ep" !in hidden) {
                val prevTarget = chapterStarts.lastOrNull { it < state.positionMs - 3_000L }
                    ?: chapterStarts.firstOrNull { it <= state.positionMs }
                SkinIconButton(
                    icon = Icons.Filled.SkipPrevious,
                    description = if (hasChapters) "Chapitre précédent" else "Épisode précédent",
                    onClick = {
                        if (hasChapters && prevTarget != null) jumpTo(prevTarget) else actions.onPrev()
                    },
                    enabled = state.hasPrev || (hasChapters && prevTarget != null),
                    disabledDescription = "Aucun épisode précédent",
                    size = 48,
                    iconSize = 28,
                )
            }
            if (!state.hudCompactMode && "skip_back" !in hidden) {
                SkinChip(
                    label = "−${state.skipSeconds}s",
                    active = false,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { actions.onJumpRelative(-state.skipSeconds) },
                    border = false,
                )
            }
            if ("step_back" !in hidden && !state.playing) {
                ToolIcon(Icons.Filled.ChevronLeft, "Image précédente", { actions.onStepFrame(false) })
            }
            if ("play_pause" !in hidden) {
                SkinPlayButton(
                    playing = state.playing,
                    onClick = actions.onTogglePlay,
                    accent = MaterialTheme.colorScheme.primary,
                    size = if (state.hudCompactMode) 58 else playSize,
                    loading = state.buffering,
                )
            }
            if ("step_fwd" !in hidden && !state.playing) {
                ToolIcon(Icons.Filled.ChevronRight, "Image suivante", { actions.onStepFrame(true) })
            }
            if (!state.hudCompactMode && "skip_fwd" !in hidden) {
                SkinChip(
                    label = "+${state.skipSeconds}s",
                    active = false,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = { actions.onJumpRelative(state.skipSeconds) },
                    border = false,
                )
            }
            if ("next_ep" !in hidden) {
                val nextTarget = chapterStarts.firstOrNull { it > state.positionMs + 1_000L }
                SkinIconButton(
                    icon = Icons.Filled.SkipNext,
                    description = if (hasChapters) "Chapitre suivant" else "Épisode suivant",
                    onClick = {
                        if (hasChapters && nextTarget != null) jumpTo(nextTarget) else actions.onNext()
                    },
                    enabled = state.hasNext || (hasChapters && nextTarget != null),
                    disabledDescription = "Aucun épisode suivant",
                    size = 48,
                    iconSize = 28,
                )
            }
        }
    }

    @Composable
    override fun BottomControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        val hidden = state.hiddenButtons
        val accent = MaterialTheme.colorScheme.primary
        val padH = if (state.hudCompactMode) 6.dp else 10.dp
        HudSurfaceContainer(top = false, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = padH, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Pastilles de saut : memes regles que cinema (megaskip
                // masquable, segment actif, raccourcis personnalises).
                val segmentSkips = state.customSkips.filter { it.enabled }
                val hasMega = megaSkipVisible(hidden, state.megaSkipSeconds)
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
                            if (hasMega && state.megaSkipLeft) MegaChip(state, actions, accent)
                            state.activeSkip?.let { skip ->
                                SkinChip(
                                    label = skipPillLabel(skip.type.label, state.skipCountdown),
                                    active = true,
                                    accent = accent,
                                    onClick = actions.onSkipSegment,
                                )
                            }
                            segmentSkips.forEach { skip ->
                                SkinChip(
                                    label = dev.endlesssea.app.i18n.t(skip.label),
                                    active = false,
                                    accent = accent,
                                    onClick = { actions.onCustomSkip(skip) },
                                )
                            }
                        }
                        if (hasMega && !state.megaSkipLeft) {
                            Spacer(Modifier.width(8.dp))
                            MegaChip(state, actions, accent)
                        }
                    }
                }

                // Barre commune aux deux habillages : epaisseur, arrondi,
                // pastille, temps restant et reperes suivent les reglages.
                if (!state.seekbarAtTop) {
                    PlayerSeekBar(
                        state = state,
                        actions = actions,
                        accent = accent,
                        inlineTimes = true,
                    )
                }

                // Rangee d'outils dans l'ordre choisi par l'utilisateur,
                // masques honores, defilement horizontal si elle deborde.
                // §es-004 : absente ici si les outils vivent en haut.
                if (!state.toolsAtTop) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    PlayerDockLogic.visibleDockTools(
                        LocalPlayerToolOrder.current, hidden, state.dockCompact,
                        PlayerDockLogic.activeToolIds(state),
                    ).forEach { id ->
                        when (id) {
                            "more_settings" ->
                                ToolIcon(Icons.Filled.Settings, "Paramètres du lecteur", actions.onOpenMore)
                            "playlist" -> ToolIcon(
                                Icons.AutoMirrored.Filled.PlaylistPlay, "Épisodes", actions.onOpenPlaylist,
                            )
                            "quality" -> ToolIcon(
                                Icons.Filled.HighQuality, "Qualité vidéo", actions.onOpenQuality,
                                enabled = state.hasLinks,
                                disabledDescription = "Aucun lien qualité disponible",
                            )
                            "subtitles" ->
                                ToolIcon(Icons.Filled.Subtitles, "Sous-titres", actions.onOpenSubtitles)
                            "subtitle_style" -> ToolIcon(
                                Icons.Filled.FormatSize, "Style des sous-titres", actions.onOpenSubtitleStyle,
                            )
                            "audio" -> {
                                val audioActive = state.audioBoostPercent > 100 || state.eqEnabled
                                if (audioActive) {
                                    SkinChip(
                                        label = if (state.audioBoostPercent > 100) {
                                            "${state.audioBoostPercent}%"
                                        } else {
                                            "EQ"
                                        },
                                        active = true,
                                        accent = accent,
                                        onClick = actions.onOpenAudio,
                                        icon = Icons.Filled.GraphicEq,
                                        border = false,
                                    )
                                } else {
                                    ToolIcon(Icons.Filled.GraphicEq, "Audio & Égaliseur", actions.onOpenAudio)
                                }
                            }
                            "speed" -> SkinChip(
                                label = "${formatSpeed(state.speed)}×",
                                active = kotlin.math.abs(state.speed - 1f) > 0.02f,
                                accent = accent,
                                onClick = actions.onOpenSpeed,
                                icon = Icons.Filled.Speed,
                                border = false,
                            )
                            "framing" -> SkinChip(
                                label = zoomLabel(state.zoomMode, state.manualZoom),
                                active = state.zoomMode != 0 || state.manualZoom,
                                accent = accent,
                                onClick = actions.onOpenFraming,
                                icon = Icons.Filled.AspectRatio,
                                border = false,
                            )
                            "sleep_shortcut" -> {
                                if (state.sleepTimerActive && state.sleepTimerLabel.isNotBlank()) {
                                    SkinChip(
                                        label = state.sleepTimerLabel,
                                        active = true,
                                        accent = accent,
                                        onClick = actions.onOpenSleepTimer,
                                        icon = Icons.Filled.Bedtime,
                                        border = false,
                                    )
                                } else {
                                    ToolIcon(Icons.Filled.Bedtime, "Minuterie de veille", actions.onOpenSleepTimer)
                                }
                            }
                            "filters" -> ToolIcon(
                                Icons.Filled.Tune, "Image & Upscale", actions.onOpenFilters,
                                tint = if (state.filterActive) accent else Color.White,
                            )
                            "orientation" -> ToolIcon(
                                Icons.Filled.ScreenRotation, "Rotation de l'écran", actions.onToggleOrientation,
                            )
                            "cast" -> ToolIcon(
                                if (state.isCasting) Icons.Filled.CastConnected else Icons.Filled.Cast,
                                state.castDeviceName?.let { "Diffusion sur $it" } ?: "Diffuser sur TV (Cast)",
                                actions.onOpenCast,
                                tint = if (state.isCasting) accent else Color.White,
                            )
                            "ab_loop" -> ToolIcon(
                                Icons.Filled.Repeat, "Boucle A-B",
                                {
                                    when {
                                        state.abLoop.first == null -> actions.onSetLoopA()
                                        state.abLoop.second == null -> actions.onSetLoopB()
                                        else -> actions.onClearLoop()
                                    }
                                },
                                tint = if (state.abLoop.first != null) Color(0xFF4ADE80) else Color.White,
                            )
                            "bookmark" ->
                                ToolIcon(Icons.Filled.BookmarkAdd, "Ajouter un signet", actions.onAddBookmark)
                            "screenshot" ->
                                ToolIcon(Icons.Filled.CameraAlt, "Capture d'écran", actions.onCaptureScreenshot)
                            "mirror_h" -> ToolIcon(
                                Icons.Filled.Flip, "Miroir horizontal", actions.onToggleMirror,
                                tint = if (state.mirrorH) accent else Color.White,
                            )
                            "flip_v" -> ToolIcon(
                                Icons.Filled.FlipCameraAndroid, "Retournement vertical", actions.onToggleFlip,
                                tint = if (state.flipV) accent else Color.White,
                            )
                            "danmaku" -> ToolIcon(
                                Icons.AutoMirrored.Filled.Comment, "Danmaku", actions.onToggleDanmaku,
                                tint = if (state.danmakuEnabled) accent else Color.White,
                            )
                            "skip_editor" -> ToolIcon(
                                Icons.Filled.DoubleArrow, "Raccourcis de saut", actions.onOpenSkipEditor,
                            )
                            "customize" -> ToolIcon(
                                Icons.Filled.DashboardCustomize, "Personnaliser le HUD",
                                actions.onOpenButtonCustomizer,
                            )
                            // §es-090 : nouvel outil du registre, rendu générique.
                            else -> toolBinding(id, state, actions)?.let { binding ->
                                GenericToolButton(id, binding, accent, ToolButtonStyle.BARE)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun MegaChip(state: PlayerControlsState, actions: PlayerControlsActions, accent: Color) {
        // Chantier H : parité appui long avec cinema (choisir le saut).
        SkinChip(
            label = "+${state.megaSkipSeconds}s",
            active = false,
            accent = accent,
            onClick = actions.onMegaJump,
            onLongClick = actions.onMegaHold,
            description = "Avancer de ${state.megaSkipSeconds} secondes (appui long : choisir le saut)",
        )
    }

    @Composable
    private fun ToolIcon(
        icon: ImageVector,
        description: String,
        onClick: () -> Unit,
        tint: Color = Color.White,
        enabled: Boolean = true,
        disabledDescription: String? = null,
    ) {
        SkinIconButton(
            icon = icon,
            description = description,
            onClick = onClick,
            tint = tint,
            size = PlayerHudMetrics.MIN_TOUCH_DP,
            iconSize = 22,
            enabled = enabled,
            disabledDescription = disabledDescription,
        )
    }

    private fun formatSpeed(speed: Float): String = formatPlayerSpeed(speed)
}
