@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import dev.endlesssea.app.max13c.materialSurface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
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
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * §es-090 tranche 3 — liaison unique outil -> (icône, action, état).
 *
 * C'est le seul `when` d'outils du lecteur : les thèmes génériques le
 * rendent tel quel, cinema/épuré gardent leur dessin historique pour les
 * outils qu'ils connaissent et retombent ici pour les autres. Ajouter un
 * outil au registre + une branche ici (si action nouvelle) le fait
 * apparaître partout, masquable et ordonnable.
 */
data class ToolBinding(
    val icon: ImageVector,
    val description: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val active: Boolean = false,
    /** Petit badge textuel (vitesse, EQ, minuterie…) ou null. */
    val badge: String? = null,
    /** Faux = outil sans objet dans l'état courant (ex. chapitres absents). */
    val applicable: Boolean = true,
    /** Raison annoncée quand [enabled] est faux : jamais de bouton mort muet. */
    val disabledDescription: String? = null,
)

fun toolBinding(
    id: String,
    state: PlayerControlsState,
    actions: PlayerControlsActions,
): ToolBinding? = when (id) {
    "back" -> ToolBinding(Icons.AutoMirrored.Filled.ArrowBack, "Retour", actions.onBack)
    "decoder_pill" -> ToolBinding(
        Icons.Filled.Tune, "Décodeur : ${state.effectiveDecoderLabel}", actions.onOpenDecoder,
        badge = state.effectiveDecoderLabel.uppercase(),
    )
    "chapters" -> ToolBinding(
        Icons.Filled.Bookmarks, "Chapitres", actions.onOpenChapters,
        applicable = state.chapters.isNotEmpty(),
    )
    // Chantier H : statistiques/économie étaient `applicable` seulement
    // quand déjà actives — impossible de les activer depuis le HUD.
    "stats" -> ToolBinding(
        Icons.Filled.QueryStats, "Statistiques", actions.onToggleStats,
        active = state.statsVisible,
    )
    "lock" -> ToolBinding(
        if (state.locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
        if (state.locked) "Déverrouiller les commandes" else "Verrouiller les commandes",
        actions.onToggleLock, active = state.locked,
    )
    "pip" -> ToolBinding(
        Icons.Filled.PictureInPictureAlt, "Image dans l'image (PiP)", actions.onEnterPip,
        applicable = android.os.Build.VERSION.SDK_INT >= 26 && state.pipSupported,
    )
    "sync_bar" -> ToolBinding(
        Icons.Filled.Sync, "Synchro live Audio / Sous-titres", actions.onToggleSyncBar,
        active = state.audioDelayMs != 0L || state.subtitleDelayMs != 0L || state.syncBarVisible,
    )
    "quick_fit" -> ToolBinding(
        if (state.zoomMode == 1) Icons.Filled.FitScreen else Icons.Filled.Crop,
        if (state.zoomMode == 1) "Ajuster l'image" else "Recadrer plein écran",
        actions.onToggleQuickFitCrop, active = state.zoomMode == 1,
    )
    "battery_saver" -> ToolBinding(
        Icons.Filled.BatterySaver, "Économie d'énergie", actions.onToggleBatterySaver,
        active = state.batterySaverActive,
    )
    "prev_ep" -> ToolBinding(
        Icons.Filled.SkipPrevious, "Épisode précédent", actions.onPrev, enabled = state.hasPrev,
        disabledDescription = "Aucun épisode précédent",
    )
    "play_pause" -> ToolBinding(
        if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        if (state.playing) "Pause" else "Lecture", actions.onTogglePlay,
    )
    "next_ep" -> ToolBinding(
        Icons.Filled.SkipNext, "Épisode suivant", actions.onNext, enabled = state.hasNext,
        disabledDescription = "Aucun épisode suivant",
    )
    "more_settings" -> ToolBinding(Icons.Filled.Settings, "Paramètres du lecteur", actions.onOpenMore)
    "playlist" -> ToolBinding(
        Icons.AutoMirrored.Filled.PlaylistPlay, "Épisodes", actions.onOpenPlaylist,
    )
    "quality" -> ToolBinding(
        Icons.Filled.HighQuality, "Qualité vidéo", actions.onOpenQuality, enabled = state.hasLinks,
        disabledDescription = "Aucun lien qualité disponible",
    )
    "subtitles" -> ToolBinding(Icons.Filled.Subtitles, "Sous-titres", actions.onOpenSubtitles)
    "subtitle_style" -> ToolBinding(
        Icons.Filled.FormatSize, "Style des sous-titres", actions.onOpenSubtitleStyle,
    )
    "audio" -> ToolBinding(
        Icons.Filled.GraphicEq, "Audio & Égaliseur", actions.onOpenAudio,
        active = state.audioBoostPercent > 100 || state.eqEnabled,
        badge = when {
            state.audioBoostPercent > 100 -> "${state.audioBoostPercent}%"
            state.eqEnabled -> "EQ"
            else -> null
        },
    )
    "speed" -> ToolBinding(
        Icons.Filled.Speed, "Vitesse", actions.onOpenSpeed,
        active = kotlin.math.abs(state.speed - 1f) > 0.02f,
        badge = "${formatPlayerSpeed(state.speed)}×",
    )
    "framing" -> ToolBinding(
        Icons.Filled.AspectRatio, "Cadrage & Format", actions.onOpenFraming,
        active = state.zoomMode != 0 || state.manualZoom,
        badge = zoomLabel(state.zoomMode, state.manualZoom),
    )
    "sleep_shortcut" -> ToolBinding(
        Icons.Filled.Bedtime, "Minuterie de veille", actions.onOpenSleepTimer,
        active = state.sleepTimerActive,
        badge = state.sleepTimerLabel.takeIf { state.sleepTimerActive && it.isNotBlank() },
    )
    "filters" -> ToolBinding(
        Icons.Filled.Tune, "Image & Upscale", actions.onOpenFilters, active = state.filterActive,
    )
    "orientation" -> ToolBinding(
        Icons.Filled.ScreenRotation, "Rotation de l'écran", actions.onToggleOrientation,
    )
    "cast" -> ToolBinding(
        if (state.isCasting) Icons.Filled.CastConnected else Icons.Filled.Cast,
        state.castDeviceName?.let { "Diffusion sur $it" } ?: "Diffuser sur TV (Cast)",
        actions.onOpenCast, active = state.isCasting,
    )
    "ab_loop" -> ToolBinding(
        Icons.Filled.Repeat, "Boucle A-B",
        onClick = {
            when {
                state.abLoop.first == null -> actions.onSetLoopA()
                state.abLoop.second == null -> actions.onSetLoopB()
                else -> actions.onClearLoop()
            }
        },
        active = state.abLoop.first != null,
    )
    "bookmark" -> ToolBinding(Icons.Filled.BookmarkAdd, "Ajouter un signet", actions.onAddBookmark)
    "screenshot" -> ToolBinding(Icons.Filled.CameraAlt, "Capture d'écran", actions.onCaptureScreenshot)
    "mirror_h" -> ToolBinding(
        Icons.Filled.Flip, "Miroir horizontal", actions.onToggleMirror, active = state.mirrorH,
    )
    "flip_v" -> ToolBinding(
        Icons.Filled.FlipCameraAndroid, "Retournement vertical", actions.onToggleFlip,
        active = state.flipV,
    )
    "danmaku" -> ToolBinding(
        Icons.AutoMirrored.Filled.Comment, "Danmaku", actions.onToggleDanmaku,
        active = state.danmakuEnabled,
    )
    "skip_editor" -> ToolBinding(
        Icons.Filled.DoubleArrow, "Raccourcis de saut", actions.onOpenSkipEditor,
    )
    "customize" -> ToolBinding(
        Icons.Filled.DashboardCustomize, "Personnaliser le HUD", actions.onOpenButtonCustomizer,
    )
    "mini_player" -> ToolBinding(
        Icons.Filled.PictureInPictureAlt, "Mini-lecteur déplaçable", actions.onToggleMiniPlayer,
        active = state.miniPlayerActive,
    )
    "autosync" -> ToolBinding(
        Icons.Filled.AutoFixHigh, "Synchroniser les sous-titres", actions.onOpenAutoSync,
    )
    // Outils sans bouton propre (titre, pastilles, temps, mégaskip, sauts
    // centraux, image par image) : rendus par les thèmes, pas par le dock.
    else -> null
}


/** Styles de rendu générique, un par famille de thèmes. */
enum class ToolButtonStyle {
    /** Icône nue (épuré, minimal). */
    BARE,

    /** Icône + libellé dessous (pro). */
    LABELLED,

    /** Pastille verre (liquide). */
    GLASS,

    /** Grande cible focusable, anneau de focus visible (TV). */
    TV,
}

@Composable
fun GenericToolButton(
    id: String,
    binding: ToolBinding,
    accent: Color,
    style: ToolButtonStyle = ToolButtonStyle.BARE,
    modifier: Modifier = Modifier,
) {
    if (!binding.applicable) return
    val tint = when {
        !binding.enabled -> Color.White.copy(alpha = 0.38f)
        binding.active -> accent
        else -> Color.White
    }
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val visual = PlayerButtonVisualState(
        pressed = pressed,
        selected = binding.active,
        focused = focused,
        enabled = binding.enabled,
    )
    val scale by animateFloatAsState(visual.scale, tween(90), label = "toolPress")
    val poster = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
    val shape = if (style == ToolButtonStyle.GLASS) RoundedCornerShape(16.dp)
    else RoundedCornerShape(12.dp)
    val base = modifier
        .testTag("player_tool_$id")
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(
            when (style) {
                // §max13c : vrai matériau (base fumée lisible + reflet),
                // avant : blanc 12 % invisible sur vidéo claire.
                ToolButtonStyle.GLASS -> Modifier
                    .materialSurface(
                        dev.endlesssea.app.max13c.LocalPlayerMaterial.current,
                        shape,
                        accent,
                    )
                    .then(
                        if (binding.active) {
                            Modifier.background(accent.copy(alpha = 0.35f))
                        } else {
                            Modifier
                        },
                    )
                ToolButtonStyle.TV -> Modifier
                    .clip(shape)
                    .background(if (focused) accent.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.35f))
                    .border(
                        if (focused) 3.dp else 1.dp,
                        if (focused) accent else Color.White.copy(alpha = 0.25f),
                        shape,
                    )
                else -> Modifier
                    .clip(shape)
                    .then(
                        when {
                            visual.accentBackgroundAlpha > 0f -> Modifier.background(
                                accent.copy(alpha = visual.accentBackgroundAlpha),
                            )
                            poster != null && style == ToolButtonStyle.LABELLED ->
                                Modifier.background(poster.glassColor)
                            else -> Modifier
                        },
                    )
            },
        )
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused && style != ToolButtonStyle.TV) {
                Modifier.border(3.dp, accent, shape)
            } else {
                Modifier
            },
        )
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = dev.endlesssea.app.i18n.t(binding.description) +
                (binding.badge?.let { ", $it" } ?: "")
            selected = binding.active
            when {
                !binding.enabled -> {
                    disabled()
                    binding.disabledDescription?.let {
                        stateDescription = dev.endlesssea.app.i18n.t(it)
                    }
                }
                binding.active -> stateDescription =
                    dev.endlesssea.app.i18n.t("Activé")
            }
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = binding.enabled,
            onClick = binding.onClick,
        )
        .defaultMinSize(
            minWidth = if (style == ToolButtonStyle.TV) 64.dp
            else PlayerHudMetrics.MIN_TOUCH_DP.dp,
            minHeight = if (style == ToolButtonStyle.TV) 64.dp
            else PlayerHudMetrics.MIN_TOUCH_DP.dp,
        )
        .padding(horizontal = 6.dp, vertical = 4.dp)
    Box(base, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    binding.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(if (style == ToolButtonStyle.TV) 30.dp else 22.dp),
                )
                binding.badge?.let { badge ->
                    Spacer(Modifier.width(4.dp))
                    Text(
                        badge,
                        color = tint,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            if (style == ToolButtonStyle.LABELLED) {
                Spacer(Modifier.height(2.dp))
                Text(
                    dev.endlesssea.app.i18n.t(
                        PlayerToolRegistry.of(id)?.shortLabel ?: binding.description,
                    ),
                    color = tint.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
