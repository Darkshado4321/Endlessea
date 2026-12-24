@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player.themes

import dev.endlesssea.app.max13c.materialSurface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * §es-092 tranche 3 — thèmes lecteur supplémentaires : minimal gestes,
 * pro, liquide verre borné, TV focus.
 *
 * Tous passent par le même échafaudage générique, donc tous honorent
 * exactement la même personnalisation que cinema/épuré : outils masqués,
 * ordre du dock ([LocalPlayerToolOrder]), presets (qui ne font que
 * remplir les masqués), réglages de seekbar (via [PlayerSeekBar]
 * commune), opacité/compact du HUD, et positions seekbar/outils
 * (§es-004 : haut/bas). Seul le dessin change :
 *
 *  - **Minimal gestes**: presque rien à l'écran, les gestes font le
 *    travail ; dock réduit aux outils non masqués, icônes nues.
 *  - **Pro**: dock dense avec libellés sous les icônes, badges visibles,
 *    façon console de lecture.
 *  - **Liquide verre** (§es-238, borné) : pastilles translucides à bord
 *    spéculaire. Pas de flou d'arrière-plan GPU par image : Compose ne
 *    fournit pas de backdrop blur bon marché sur toutes les versions, et
 *    les lecteurs de référence bornent justement ce coût avec un repli. Ici le « verre » est donc statique (translucidité + bord +
 *    reflet), coût nul par image, lisible sur image claire comme sombre.
 *  - **TV focus**: grandes cibles, anneau de focus contrasté, libellés
 *    toujours visibles ; navigation D-pad basique via le focus Compose
 *    (le parcours TV complet reste le chantier P7/ES-160).
 */

private data class ThemeSkin(
    val style: ToolButtonStyle,
    val topToolIds: List<String>,
    val showTitle: Boolean = true,
    val dockBackground: Color = Color.Transparent,
    val dockBorder: Color? = null,
    val playSizeDp: Int = 72,
    /** Tranche 14-J : rayon du dock (capsule cinématique, angle pro…). */
    val dockRadiusDp: Int = 22,
    /** Bouton lecture plein accent (cinématique) plutôt qu'anneau verre. */
    val playFilled: Boolean = false,
    /** Centre réduit au seul bouton lecture (gestes). */
    val centerPlayOnly: Boolean = false,
    /** Dock toujours compact, quel que soit le réglage (gestes/minimal). */
    val forceCompactDock: Boolean = false,
)

private val TOP_DEFAULT = listOf(
    "decoder_pill", "chapters", "stats", "battery_saver", "sync_bar", "quick_fit", "lock", "pip",
)

@Composable
private fun ScaffoldTop(
    skin: ThemeSkin,
    state: PlayerControlsState,
    actions: PlayerControlsActions,
    modifier: Modifier,
) {
    val hidden = state.hiddenButtons
    val accent = MaterialTheme.colorScheme.primary
    val padH = if (state.hudCompactMode) 8.dp else 14.dp
    HudSurfaceContainer(top = true, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = padH, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if ("back" !in hidden) {
                    toolBinding("back", state, actions)?.let {
                        GenericToolButton("back", it, accent, skin.style)
                    }
                }
                if (skin.showTitle && "title_meta" !in hidden) {
                    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(
                            dev.endlesssea.app.i18n.t(state.title),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(shadow = HudTextShadow),
                            fontWeight = FontWeight.Bold,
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
                            if (state.sleepTimerActive && state.sleepTimerLabel.isNotBlank()) {
                                add(state.sleepTimerLabel)
                            }
                        }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                color = Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                skin.topToolIds.forEach { id ->
                    if (id in hidden) return@forEach
                    toolBinding(id, state, actions)?.let { binding ->
                        GenericToolButton(id, binding, accent, skin.style)
                    }
                }
            }
            // §es-004 : seekbar / outils en haut si réglés ainsi.
            if (state.seekbarAtTop) {
                PlayerSeekBar(state = state, actions = actions, accent = accent, inlineTimes = true)
            }
            if (state.toolsAtTop) {
                ScaffoldDock(skin, state, actions)
            }
        }
    }
}

@Composable
private fun ScaffoldDock(
    skin: ThemeSkin,
    state: PlayerControlsState,
    actions: PlayerControlsActions,
) {
    val hidden = state.hiddenButtons
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(skin.dockRadiusDp.dp)
    val poster = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
    Box(
        Modifier
            .fillMaxWidth()
            .then(
                if (poster != null && skin.style != ToolButtonStyle.BARE) {
                    // Tranche 14-J : dock en verre teinté par l'affiche.
                    Modifier.clip(shape)
                        .background(poster.glassColor)
                        .border(1.dp, poster.outlineTintColor.copy(alpha = 0.5f), shape)
                } else if (skin.style == ToolButtonStyle.GLASS) {
                    // §max13c : dock liquide = matériau choisi (intensité,
                    // replis), pas un blanc translucide illisible.
                    Modifier.materialSurface(
                        dev.endlesssea.app.max13c.LocalPlayerMaterial.current,
                        shape,
                        accent,
                    )
                } else if (skin.dockBackground != Color.Transparent) {
                    Modifier.clip(shape).background(skin.dockBackground)
                } else {
                    Modifier
                },
            )
            .then(
                if (skin.dockBorder != null && skin.style != ToolButtonStyle.GLASS) {
                    Modifier.border(1.dp, skin.dockBorder, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            PlayerDockLogic.visibleDockTools(
                orderedToolIds = LocalPlayerToolOrder.current,
                hiddenButtons = hidden,
                compact = skin.forceCompactDock || state.dockCompact,
                activeToolIds = PlayerDockLogic.activeToolIds(state),
            ).forEach { id ->
                toolBinding(id, state, actions)?.let { binding ->
                    GenericToolButton(id, binding, accent, skin.style)
                }
            }
        }
    }
}

@Composable
private fun ScaffoldBottom(
    skin: ThemeSkin,
    state: PlayerControlsState,
    actions: PlayerControlsActions,
    modifier: Modifier,
) {
    val hidden = state.hiddenButtons
    val accent = MaterialTheme.colorScheme.primary
    val padH = if (state.hudCompactMode) 8.dp else 14.dp
    HudSurfaceContainer(top = false, opacity = state.hudOpacity, modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = padH, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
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
                        if (hasMega && state.megaSkipLeft) {
                            SkinChip(
                                label = "+${state.megaSkipSeconds}s",
                                active = false, accent = accent, onClick = actions.onMegaJump,
                                onLongClick = actions.onMegaHold,
                                description = "Avancer de ${state.megaSkipSeconds} secondes (appui long : choisir le saut)",
                            )
                        }
                        state.activeSkip?.let { skip ->
                            SkinChip(
                                label = skipPillLabel(skip.type.label, state.skipCountdown),
                                active = true, accent = accent, onClick = actions.onSkipSegment,
                            )
                        }
                        segmentSkips.forEach { skip ->
                            SkinChip(
                                label = dev.endlesssea.app.i18n.t(skip.label),
                                active = false, accent = accent,
                                onClick = { actions.onCustomSkip(skip) },
                            )
                        }
                    }
                    if (hasMega && !state.megaSkipLeft) {
                        Spacer(Modifier.width(8.dp))
                        SkinChip(
                            label = "+${state.megaSkipSeconds}s",
                            active = false, accent = accent, onClick = actions.onMegaJump,
                            onLongClick = actions.onMegaHold,
                            description = "Avancer de ${state.megaSkipSeconds} secondes (appui long : choisir le saut)",
                        )
                    }
                }
            }
            if (!state.seekbarAtTop) {
                PlayerSeekBar(state = state, actions = actions, accent = accent, inlineTimes = true)
            }
            if (!state.toolsAtTop) {
                ScaffoldDock(skin, state, actions)
            }
        }
    }
}

@Composable
private fun ScaffoldCenter(
    skin: ThemeSkin,
    state: PlayerControlsState,
    actions: PlayerControlsActions,
    modifier: Modifier,
    showSkips: Boolean = true,
) {
    val hidden = state.hiddenButtons
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (state.hudCompactMode) 14.dp else 24.dp),
    ) {
        if (!skin.centerPlayOnly && "prev_ep" !in hidden) {
            toolBinding("prev_ep", state, actions)?.let {
                GenericToolButton("prev_ep", it, accent, skin.style)
            }
        }
        if (showSkips && !state.hudCompactMode && "skip_back" !in hidden) {
            SkinChip(
                label = "−${state.skipSeconds}s", active = false, accent = accent,
                onClick = { actions.onJumpRelative(-state.skipSeconds) }, border = false,
            )
        }
        if ("step_back" !in hidden && !state.playing) {
            SkinChip(
                label = "−1f", active = false, accent = accent,
                onClick = { actions.onStepFrame(false) }, border = false,
            )
        }
        if ("play_pause" !in hidden) {
            SkinPlayButton(
                playing = state.playing,
                onClick = actions.onTogglePlay,
                accent = accent,
                size = skin.playSizeDp,
                filled = skin.playFilled,
                loading = state.buffering,
            )
        }
        if ("step_fwd" !in hidden && !state.playing) {
            SkinChip(
                label = "+1f", active = false, accent = accent,
                onClick = { actions.onStepFrame(true) }, border = false,
            )
        }
        if (showSkips && !state.hudCompactMode && "skip_fwd" !in hidden) {
            SkinChip(
                label = "+${state.skipSeconds}s", active = false, accent = accent,
                onClick = { actions.onJumpRelative(state.skipSeconds) }, border = false,
            )
        }
        if (!skin.centerPlayOnly && "next_ep" !in hidden) {
            toolBinding("next_ep", state, actions)?.let {
                GenericToolButton("next_ep", it, accent, skin.style)
            }
        }
    }
}

private abstract class ScaffoldTheme(
    private val skin: ThemeSkin,
    private val centerSkips: Boolean = true,
) : PlayerTheme {
    @Composable
    override fun TopControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) =
        ScaffoldTop(skin, state, actions, modifier)

    @Composable
    override fun CenterControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) =
        ScaffoldCenter(skin, state, actions, modifier, showSkips = centerSkips)

    @Composable
    override fun BottomControls(state: PlayerControlsState, actions: PlayerControlsActions, modifier: Modifier) =
        ScaffoldBottom(skin, state, actions, modifier)
}

/** Minimal gestes : l'image d'abord, les gestes font le reste. */
object MinimalGestesTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.BARE,
        topToolIds = listOf("lock", "pip"),
        playSizeDp = 60,
    ),
    centerSkips = false,
) {
    override val id = "minimal_gestes"
    override val label = "Minimal gestes"
    override val description =
        "Presque aucun bouton : double appui, glissers et appui long font le travail. " +
            "Le dock reste accessible et personnalisable."
    override val scrim = 0.18f
    override val progressThickness = 3
    override val playSize = 60
}

/** Pro : dock dense libellé, badges, tout sous la main. */
object ProTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.LABELLED,
        topToolIds = TOP_DEFAULT,
        dockBackground = Color(0xB30A0F16),
        dockBorder = Color(0x33FFFFFF),
        playSizeDp = 72,
    ),
) {
    override val id = "pro"
    override val label = "Pro"
    override val description =
        "Dock dense avec libellés et badges (vitesse, EQ, minuterie), tout sous la main. " +
            "Même personnalisation que les autres habillages."
    override val scrim = 0.45f
    override val progressThickness = 5
}

/** Liquide verre borné (§es-238) : verre statique, coût GPU nul par image. */
object LiquideVerreTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.GLASS,
        topToolIds = TOP_DEFAULT,
        dockBackground = Color(0x8C0B111C),
        dockBorder = Color(0x73FFFFFF),
        playSizeDp = 76,
    ),
) {
    override val id = "liquide_verre"
    override val label = "Liquide verre"
    override val description =
        "Pastilles en verre liquide sur base fumée lisible, reflet et bord lumineux. " +
            "Matériau et intensité réglables dans le hub lecteur (Verre & confort) ; " +
            "aucun flou de la vidéo, donc aucune saccade ni chauffe."
    override val scrim = 0.30f
    override val progressThickness = 6
}

/** TV focus basique : grandes cibles, focus D-pad toujours visible. */
object TvFocusTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.TV,
        topToolIds = listOf("chapters", "sync_bar", "lock"),
        dockBackground = Color(0xCC0A0F16),
        dockBorder = Color(0x40FFFFFF),
        playSizeDp = 92,
    ),
) {
    override val id = "tv_focus"
    override val label = "TV focus"
    override val description =
        "Grandes cibles et anneau de focus contrasté pour la télécommande (D-pad). " +
            "Parcours TV complet : chantier séparé."
    override val scrim = 0.55f
    override val progressThickness = 8
    override val playSize = 92
}

/**
 * Cinématique (tranche 14-J) : grand bouton lecture plein teinté par
 * l'affiche, dock capsule en verre, voile profond — l'image d'abord,
 * les commandes en surimpression élégante. Reconstruction originale.
 */
object CinematiqueTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.GLASS,
        topToolIds = listOf("chapters", "sync_bar", "lock", "pip"),
        dockBackground = Color(0x99090E17),
        dockBorder = Color(0x40FFFFFF),
        playSizeDp = 88,
        dockRadiusDp = 28,
        playFilled = true,
    ),
) {
    override val id = "cinematique"
    override val label = "Cinématique"
    override val description =
        "Grand bouton lecture plein, dock capsule en verre teinté par l'affiche, " +
            "voile profond : l'image d'abord."
    override val scrim = 0.62f
    override val progressThickness = 6
    override val playSize = 88
}

/**
 * Minimal (tranche 14-J) : le strict nécessaire, icônes nues, petit
 * bouton lecture, dock compact — différent de Minimal gestes par
 * l'absence de badges et le centre complet mais discret.
 */
object MinimalTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.BARE,
        topToolIds = listOf("lock"),
        playSizeDp = 56,
        dockRadiusDp = 16,
        forceCompactDock = true,
    ),
    centerSkips = false,
) {
    override val id = "minimal"
    override val label = "Minimal"
    override val description =
        "Le strict nécessaire : icônes nues, dock compact (qualité, sous-titres, " +
            "audio, vitesse, menu complet), rien d'autre à l'écran."
    override val scrim = 0.22f
    override val progressThickness = 3
    override val playSize = 56
}

/**
 * Gestes (tranche 14-J) : presque aucun bouton — double appui, glissers
 * et appui long font le travail ; seul le bouton lecture au centre et un
 * dock compact de secours restent visibles.
 */
object GestesTheme : ScaffoldTheme(
    ThemeSkin(
        style = ToolButtonStyle.BARE,
        topToolIds = listOf("lock"),
        showTitle = false,
        playSizeDp = 64,
        dockRadiusDp = 20,
        centerPlayOnly = true,
        forceCompactDock = true,
    ),
    centerSkips = false,
) {
    override val id = "gestes"
    override val label = "Gestes"
    override val description =
        "Presque aucun bouton : les gestes font le travail (double appui, glissers, " +
            "appui long). Dock compact de secours et menu complet toujours accessibles."
    override val scrim = 0.16f
    override val progressThickness = 3
    override val playSize = 64
}
