package dev.endlesssea.app.ui.player.themes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
 * §habillages-lecteur : l'interface [PlayerTheme] existait deja et etait
 * prevue pour plusieurs habillages, mais le registre n'en contenait qu'un
 * seul, et `ThemeProvider.of(null)` etait appele avec null en dur — donc
 * aucun choix possible. Celui-ci est le second habillage reel.
 *
 * Parti pris, inspire des lecteurs de Stremio et d'Aniyomi : on ne montre
 * que ce qui sert pendant la lecture. Pas de voile epais, pas de rangee
 * d'outils, barre de progression fine et a angles vifs. Les fonctions
 * avancees restent toutes accessibles par les feuilles de reglages du
 * lecteur : cet habillage n'en supprime aucune, il les sort juste de l'ecran.
 *
 * Il est construit uniquement a partir des atomes partages
 * ([SkinIconButton], [SkinPlayButton], [SkinSeekBar]), donc il suit
 * automatiquement les reglages d'epaisseur de barre, de taille de pastille
 * et d'opacite deja existants.
 */
object EpureTheme : PlayerTheme {

    override val id: String = "epure"
    override val label: String = "Épuré"

    /** Voile discret : on veut voir l'image, pas l'habillage. */
    override val scrim: Float = 0.28f
    override val progressThickness: Int = 3
    override val rounded: Boolean = false
    override val playSize: Int = 66

    @Composable
    override fun TopControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        HudSurfaceContainer(top = true, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkinIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = "Retour",
                    onClick = actions.onBack,
                )
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.subtitle.isNotBlank()) {
                        Text(
                            state.subtitle,
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SkinIconButton(
                    icon = Icons.Filled.Lock,
                    description = "Verrouiller les commandes",
                    onClick = actions.onToggleLock,
                )
                SkinIconButton(
                    icon = Icons.Filled.PictureInPictureAlt,
                    description = "Mode fenêtre",
                    onClick = actions.onEnterPip,
                )
            }
        }
    }

    @Composable
    override fun CenterControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            SkinIconButton(
                icon = Icons.Filled.SkipPrevious,
                description = "Épisode précédent",
                onClick = actions.onPrev,
                enabled = state.hasPrev,
                size = 48,
                iconSize = 28,
            )
            SkinPlayButton(
                playing = state.playing,
                onClick = actions.onTogglePlay,
                accent = Color.White,
                size = playSize,
            )
            SkinIconButton(
                icon = Icons.Filled.SkipNext,
                description = "Épisode suivant",
                onClick = actions.onNext,
                enabled = state.hasNext,
                size = 48,
                iconSize = 28,
            )
        }
    }

    @Composable
    override fun BottomControls(
        state: PlayerControlsState,
        actions: PlayerControlsActions,
        modifier: Modifier,
    ) {
        HudSurfaceContainer(top = false, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                SkinSeekBar(
                    state = state,
                    actions = actions,
                    accent = MaterialTheme.colorScheme.primary,
                    thickness = progressThickness,
                    rounded = rounded,
                    showTimes = true,
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SkinIconButton(
                        icon = Icons.Filled.ClosedCaption,
                        description = "Sous-titres",
                        onClick = actions.onOpenSubtitles,
                    )
                    SkinIconButton(
                        icon = Icons.Filled.MusicNote,
                        description = "Pistes audio",
                        onClick = actions.onOpenAudio,
                    )
                    Box(Modifier.weight(1f))
                    // La vitesse et le cadrage restent accessibles d'un geste,
                    // sous forme de libelle plutot que d'icone : c'est leur
                    // valeur courante qui compte, pas le symbole.
                    SkinChip(
                        label = "${state.speed}×",
                        active = state.speed != 1f,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = actions.onCycleSpeed,
                        border = false,
                    )
                    SkinChip(
                        label = zoomLabel(state.zoomMode, state.manualZoom),
                        active = state.zoomMode != 0 || state.manualZoom,
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = actions.onCycleZoom,
                        border = false,
                    )
                }
            }
        }
    }
}
