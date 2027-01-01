@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package dev.endlesssea.app.ui.player.themes

import dev.endlesssea.app.max13c.materialSurface

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * Briques visuelles partagées des thèmes lecteur.
 *
 * Chantier H : chaque atome garantit désormais
 *  - une cible tactile ≥ 48 dp ([PlayerHudMetrics.MIN_TOUCH_DP]), même si
 *    l'appelant demande plus petit (avant : 40/44 dp, chips ≈ 28 dp) ;
 *  - un anneau de focus visible (D-pad/TV) sur tous les thèmes, pas
 *    seulement TV focus ;
 *  - une sémantique TalkBack complète (rôle, libellé, état, raison si
 *    désactivé) en un seul nœud fusionné ;
 *  - un contraste tenu sur vidéo claire (ombres portées, fonds fumés),
 *    sans aucun flou plein écran.
 * Les signatures historiques sont préservées (paramètres ajoutés = défauts).
 */

/**
 * « 1:02:03 » / « 12:34 » — jamais de zéro inutile.
 * §optimisation-vitesse : construction manuelle, pas de `"%..d".format()`.
 * `String.format` construit un `Formatter` (lookup + allocation + parsing) à
 * chaque appel — et fmtTime est appelé à chaque tick du HUD (position,
 * temps restant, tampon, seek… : plusieurs fois par seconde en lecture).
 * La concaténation produit le même résultat sans `Formatter`.
 */
fun fmtTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) h + ":" + pad2(m) + ":" + pad2(s) else m + ":" + pad2(s)
}

/** Zéro non significatif à 2 chiffres (ex. 3 → "03"). */
private fun pad2(v: Int): String = if (v < 10) "0" + v else v.toString()

/** Verre fumé partagé : noir translucide, jamais opaque. */
internal val GlassDark: Color = Color(0x73000000)
internal val Hairline: Color = Color(0x40FFFFFF)

/** Ombre portée des textes/icônes posés sur la vidéo (contraste image claire). */
internal val HudTextShadow: Shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 4f)

/**
 * Anneau de focus D-pad/TV partagé : visible sur tous les thèmes dès
 * qu'un contrôle reçoit le focus, invisible sinon (aucun coût au repos).
 */
@Composable
fun Modifier.playerFocusRing(accent: Color, shape: Shape): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused) {
                Modifier
                    .border(3.dp, accent, shape)
                    .border(1.dp, Color.White.copy(alpha = 0.9f), shape)
            } else {
                Modifier
            },
        )
}

/** Bouton d'icône commun — transparent par défaut, cible ≥ 48 dp. */
@Composable
fun SkinIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Color.White,
    size: Int = 48,
    iconSize: Int = 22,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    background: Color = Color.Transparent,
    border: Color? = null,
    /** Raison annoncée par TalkBack quand [enabled] est faux. */
    disabledDescription: String? = null,
    /** État annoncé (ex. « Activé ») pour les bascules. */
    stateDescription: String? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val visual = PlayerButtonVisualState(pressed = pressed, enabled = enabled)
    val scale by animateFloatAsState(visual.scale, tween(90), label = "iconPress")
    Box(
        Modifier
            .size(size.coerceAtLeast(PlayerHudMetrics.MIN_TOUCH_DP).dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .then(
                when {
                    visual.accentBackgroundAlpha > 0f ->
                        Modifier.background(accent.copy(alpha = visual.accentBackgroundAlpha))
                    background != Color.Transparent -> Modifier.background(background)
                    else -> Modifier
                },
            )
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .playerFocusRing(accent, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = dev.endlesssea.app.i18n.t(description)
                if (stateDescription != null) {
                    this.stateDescription = dev.endlesssea.app.i18n.t(stateDescription)
                }
                if (!enabled) {
                    disabled()
                    if (disabledDescription != null) {
                        this.stateDescription = dev.endlesssea.app.i18n.t(disabledDescription)
                    }
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint.copy(alpha = visual.contentAlpha),
            modifier = Modifier.size(iconSize.dp),
        )
    }
}

/** Bouton lecture central : anneau de verre, icône blanche nette, focus visible. */
@Composable
fun SkinPlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    accent: Color,
    size: Int,
    filled: Boolean = false,
    square: Boolean = false,
    iconColor: Color = Color.White,
    /** Chargement en cours : anneau de progression, appui suspendu. */
    loading: Boolean = false,
) {
    val shape = if (square) RoundedCornerShape(6.dp) else CircleShape
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val visual = PlayerButtonVisualState(pressed = pressed, loading = loading)
    val scale by animateFloatAsState(visual.scale, tween(90), label = "playPress")
    Box(
        Modifier
            .size(size.coerceAtLeast(PlayerHudMetrics.MIN_TOUCH_DP).dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (filled) {
                    Modifier.clip(shape).background(accent)
                } else {
                    // §max13c : anneau verre du matériau courant.
                    Modifier.materialSurface(
                        dev.endlesssea.app.max13c.LocalPlayerMaterial.current,
                        shape,
                        accent,
                    )
                },
            )
            // Tranche UI : anneau lumineux d'accent — fait ressortir le
            // bouton de lecture sur toute image, aspect moderne et lisible.
            .border(2.dp, accent.copy(alpha = 0.30f), shape)
            .playerFocusRing(accent, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = dev.endlesssea.app.i18n.t(
                    when {
                        loading -> "Chargement"
                        playing -> "Mettre en pause"
                        else -> "Lire"
                    },
                )
                if (loading) stateDescription = dev.endlesssea.app.i18n.t("Chargement")
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = visual.actionable,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 3.dp,
                modifier = Modifier.size(((size * 0.52f).toInt()).dp),
            )
        } else {
            Icon(
                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (filled) {
                    dev.endlesssea.app.ui.theme.contrastForeground(accent)
                } else {
                    iconColor
                },
                modifier = Modifier.size(((size * 0.58f).toInt()).dp),
            )
        }
    }
}

// Tranche 15-D : SkinSeekBar (variante Slider) supprimée — aucun
// appelant, la vraie barre vit dans PlayerHudThemes ; doublon mort.

@Composable
fun SkinChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    border: Boolean = true,
    textColor: Color = Color.White,
    onLongClick: (() -> Unit)? = null,
    /** Description TalkBack si le libellé seul ne suffit pas. */
    description: String? = null,
) {
    val shape = RoundedCornerShape(50)
    val fgColor = if (active) dev.endlesssea.app.ui.theme.contrastForeground(accent) else textColor
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val visual = PlayerButtonVisualState(pressed = pressed, selected = active)
    val scale by animateFloatAsState(visual.scale, tween(90), label = "chipPress")
    val poster = dev.endlesssea.app.ui.theme.LocalPosterPalette.current
    Row(
        Modifier
            .defaultMinSize(minHeight = PlayerHudMetrics.MIN_TOUCH_DP.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (active) {
                    Modifier.clip(shape).background(accent)
                } else if (poster != null) {
                    // Tranche 14-J : verre teinté par l'affiche, alpha
                    // plancher lisible sur vidéo claire comme sombre.
                    Modifier.clip(shape)
                        .background(poster.glassColor)
                        .border(1.dp, poster.outlineTintColor.copy(alpha = 0.55f), shape)
                } else if (border) {
                    // §max13c : pastille verre (base fumée + reflet + bord).
                    Modifier.materialSurface(
                        dev.endlesssea.app.max13c.LocalPlayerMaterial.current,
                        shape,
                        accent,
                    )
                } else {
                    Modifier.clip(shape).background(GlassDark)
                },
            )
            .playerFocusRing(accent, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = dev.endlesssea.app.i18n.t(description ?: label)
                selected = active
                if (active) stateDescription = dev.endlesssea.app.i18n.t("Activé")
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                icon, null,
                tint = fgColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            dev.endlesssea.app.i18n.t(label),
            color = fgColor,
            style = MaterialTheme.typography.labelLarge.copy(
                shadow = if (active) null else HudTextShadow,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Libellé du cadrage courant (utilisé par les thèmes détaillés). */
fun zoomLabel(mode: Int, manualZoom: Boolean = false): String = when {
    manualZoom -> "Manuel"
    mode == 0 -> "Centrer"
    mode == 1 -> "Recadrer"
    mode == 2 -> "Étirer"
    mode == 3 -> "Fond flou"
    mode == 4 -> "16:9"
    mode == 5 -> "4:3"
    mode == 6 -> "21:9"
    mode == 7 -> "18:9"
    mode == 8 -> "2.35:1"
    else -> "Ajuster"
}
