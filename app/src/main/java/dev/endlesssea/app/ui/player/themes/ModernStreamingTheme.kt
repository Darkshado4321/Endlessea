@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Lecteur principal inspiré des interfaces éprouvées de YouTube, Netflix et
 * Crunchyroll : titre dégagé en haut, commandes de transport au centre, puis
 * timeline et outils essentiels au bord inférieur. Les réglages avancés restent
 * dans « Plus » au lieu de couvrir l'image.
 *
 * Mégasaut reste une commande de premier rang : clic = saut, appui long =
 * configuration. Il ne dépend pas du service communautaire d'intro/outro.
 */
object ModernStreamingTheme : PlayerTheme {
    override val id = "modern"
    override val label = "Streaming moderne"
    override val scrim = 0.32f
    override val progressThickness = 4
    override val rounded = true
    override val playSize = 72

    @Composable
    override fun TopControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        val hidden = state.hiddenButtons
        HudSurfaceContainer(top = true, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if ("back" !in hidden) {
                    SkinIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        description = "Fermer le lecteur",
                        onClick = actions.onBack,
                        size = 46,
                        iconSize = 24,
                        background = Color.Black.copy(alpha = 0.32f),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        state.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.subtitle.isNotBlank()) {
                        Text(
                            state.subtitle,
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if ("lock" !in hidden) {
                    SkinIconButton(Icons.Filled.Lock, "Verrouiller", actions.onToggleLock, size = 44)
                }
                if ("pip" !in hidden && android.os.Build.VERSION.SDK_INT >= 26) {
                    SkinIconButton(Icons.Filled.PictureInPictureAlt, "Image dans l'image", actions.onEnterPip, size = 44)
                }
                if ("more_settings" !in hidden) {
                    SkinIconButton(
                        Icons.Filled.MoreHoriz,
                        "Plus de réglages",
                        actions.onOpenMore,
                        size = 44,
                        background = Color.Black.copy(alpha = 0.26f),
                    )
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
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (state.hudCompactMode) 14.dp else 22.dp),
        ) {
            if ("prev_ep" !in hidden) {
                SkinIconButton(
                    Icons.Filled.SkipPrevious,
                    "Épisode précédent",
                    actions.onPrev,
                    enabled = state.hasPrev,
                    size = 48,
                    iconSize = 27,
                )
            }
            if ("skip_back" !in hidden) {
                TransportJump(
                    icon = Icons.Filled.FastRewind,
                    seconds = state.skipSeconds,
                    description = "Reculer de ${state.skipSeconds} secondes",
                    onClick = { actions.onJumpRelative(-state.skipSeconds) },
                )
            }
            if ("play_pause" !in hidden) {
                SkinPlayButton(
                    playing = state.playing,
                    onClick = actions.onTogglePlay,
                    accent = MaterialTheme.colorScheme.primary,
                    size = playSize,
                    filled = true,
                )
            }
            if ("skip_fwd" !in hidden) {
                TransportJump(
                    icon = Icons.Filled.FastForward,
                    seconds = state.skipSeconds,
                    description = "Avancer de ${state.skipSeconds} secondes",
                    onClick = { actions.onJumpRelative(state.skipSeconds) },
                )
            }
            if ("next_ep" !in hidden) {
                SkinIconButton(
                    Icons.Filled.SkipNext,
                    "Épisode suivant",
                    actions.onNext,
                    enabled = state.hasNext,
                    size = 48,
                    iconSize = 27,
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
        HudSurfaceContainer(top = false, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                SkinSeekBar(
                    state = state,
                    actions = actions,
                    accent = accent,
                    thickness = state.progressThickness,
                    rounded = state.progressRounded,
                    showTimes = true,
                    remaining = false,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                            shape = RoundedCornerShape(50),
                            color = accent,
                            contentColor = dev.endlesssea.app.ui.theme.contrastForeground(accent),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("player_megaskip_btn")
                                .combinedClickable(
                                    onClick = actions.onMegaJump,
                                    onLongClick = actions.onMegaHold,
                                ),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.FastForward, null, modifier = Modifier.size(18.dp))
                                Text(
                                    "Mégasaut +${state.megaSkipSeconds}s",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    if ("playlist" !in hidden) {
                        SkinIconButton(Icons.AutoMirrored.Filled.PlaylistPlay, "Épisodes", actions.onOpenPlaylist, size = 44)
                    }
                    if ("quality" !in hidden && state.hasLinks) {
                        SkinIconButton(Icons.Filled.HighQuality, "Qualité et serveurs", actions.onOpenQuality, size = 44)
                    }
                    if ("subtitles" !in hidden) {
                        SkinIconButton(Icons.Filled.ClosedCaption, "Sous-titres", actions.onOpenSubtitles, size = 44)
                    }
                    if ("audio" !in hidden) {
                        SkinIconButton(Icons.Filled.Audiotrack, "Audio", actions.onOpenAudio, size = 44)
                    }
                    if ("speed" !in hidden) {
                        SkinChip(
                            label = "${state.speed}×",
                            active = state.speed != 1f,
                            accent = accent,
                            onClick = actions.onOpenSpeed,
                        )
                    }
                    if ("framing" !in hidden) {
                        SkinChip(
                            label = zoomLabel(state.zoomMode, state.manualZoom),
                            active = state.zoomMode != 0 || state.manualZoom,
                            accent = accent,
                            onClick = actions.onOpenFraming,
                        )
                    }
                    if ("more_settings" !in hidden) {
                        SkinChip("Plus", false, accent, actions.onOpenMore, icon = Icons.Filled.MoreHoriz)
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }
        }
    }
}

@Composable
private fun TransportJump(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    seconds: Int,
    description: String,
    onClick: () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        SkinIconButton(
            icon = icon,
            description = description,
            onClick = onClick,
            size = 54,
            iconSize = 30,
            shape = CircleShape,
            background = Color.Black.copy(alpha = 0.30f),
            border = Color.White.copy(alpha = 0.18f),
        )
        Text(
            seconds.toString(),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 23.dp),
        )
    }
}
