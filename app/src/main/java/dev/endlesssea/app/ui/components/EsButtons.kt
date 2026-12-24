package dev.endlesssea.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.focus.esFocusRing
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.motion.MotionPolicy

/**
 * §tranche14-H — système de boutons unifié (rapport D §3).
 *
 * Avant : aucune brique bouton partagée, cinq grammaires concurrentes,
 * état pressé quasi absent, chargement presque jamais dans le bouton,
 * succès silencieux. Ici, une seule grammaire pour les actions
 * principales, avec tous les états :
 *
 *  - normal / pressé (échelle 0,985 + voile, 90–140 ms, coupé si
 *    mouvement réduit) / focalisé TV (anneau [esFocusRing] visible sur
 *    verre comme sur affiche claire) ;
 *  - sélectionné-ajouté (fond + bordure + coche ou icône pleine +
 *    libellé d'état, jamais la teinte seule) ;
 *  - chargement (spinner à la place de l'icône, libellé en cours,
 *    clics bloqués = anti-double-tap) ;
 *  - succès (coche) / erreur (bordure + icône, réessai possible) ;
 *  - désactivé (opacité réduite **et raison** affichée/annoncée).
 *
 * Cible tactile ≥ 48 dp partout, icône 20 dp (18 dp en chip), retour
 * haptique léger sur les actions primaires et bascules. Aucun nom
 * d'autre application, aucun asset étranger : formes et libellés
 * neutres, code original.
 */

/** Rôle visuel d'un bouton. Un seul [Primary] par surface. */
enum class EsButtonRole { Primary, Secondary, Ghost, Danger }

/** État transitoire d'une action, porté par le bouton lui-même. */
enum class EsButtonState { Normal, Loading, Success, Error }

/**
 * Résolution pure de l'état effectif : le chargement bloque toujours le
 * clic, un bouton désactivé reste désactivé même en succès/erreur.
 * Testée sans appareil.
 */
object EsButtonLogic {
    fun clickEnabled(enabled: Boolean, state: EsButtonState): Boolean =
        enabled && state != EsButtonState.Loading

    fun showsSpinner(state: EsButtonState): Boolean =
        state == EsButtonState.Loading

    fun showsCheck(state: EsButtonState, selected: Boolean): Boolean =
        state == EsButtonState.Success || selected

    fun showsError(state: EsButtonState): Boolean =
        state == EsButtonState.Error
}

@Composable
private fun rememberPressScale(interaction: MutableInteractionSource): Float {
    val motion = LocalAppMotion.current
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && motion.enabled) 0.985f else 1f,
        animationSpec = tween(motion.duration(MotionPolicy.PRESS)),
        label = "esButtonPress",
    )
    return scale
}

/**
 * Bouton principal unifié.
 *
 * @param disabledReason raison affichée sous le bouton et annoncée quand
 *   [enabled] est faux — jamais un bouton principal grisé sans explication.
 * @param loadingLabel libellé pendant [EsButtonState.Loading]
 *   (« Envoi… », « Recherche… ») ; à défaut, [label] est conservé.
 * @param successLabel libellé pendant [EsButtonState.Success].
 */
@Composable
fun EsButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    role: EsButtonRole = EsButtonRole.Secondary,
    state: EsButtonState = EsButtonState.Normal,
    selected: Boolean = false,
    enabled: Boolean = true,
    disabledReason: String? = null,
    loadingLabel: String? = null,
    successLabel: String? = null,
    haptic: Boolean = role == EsButtonRole.Primary,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val scale = rememberPressScale(interaction)
    val haptics = LocalHapticFeedback.current
    val clickEnabled = EsButtonLogic.clickEnabled(enabled, state)

    val container = when {
        !enabled -> colors.surfaceContainerHigh.copy(alpha = 0.55f)
        state == EsButtonState.Success -> colors.primaryContainer
        state == EsButtonState.Error -> colors.errorContainer.copy(alpha = 0.65f)
        selected -> colors.primary.copy(alpha = 0.20f)
        role == EsButtonRole.Primary -> colors.primary
        role == EsButtonRole.Danger -> colors.errorContainer
        role == EsButtonRole.Ghost -> Color.Transparent
        else -> colors.surfaceContainerHigh.copy(alpha = 0.82f)
    }
    val content = when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.62f)
        state == EsButtonState.Success -> colors.onPrimaryContainer
        state == EsButtonState.Error -> colors.onErrorContainer
        selected -> colors.primary
        role == EsButtonRole.Primary -> colors.onPrimary
        role == EsButtonRole.Danger -> colors.onErrorContainer
        role == EsButtonRole.Ghost -> colors.primary
        else -> colors.onSurface
    }
    val borderColor = when {
        state == EsButtonState.Error -> colors.error.copy(alpha = 0.75f)
        selected -> colors.primary.copy(alpha = 0.55f)
        focused -> colors.primary.copy(alpha = 0.85f)
        role == EsButtonRole.Secondary ->
            colors.outlineVariant.copy(alpha = if (enabled) 0.65f else 0.35f)
        role == EsButtonRole.Danger -> colors.error.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(16.dp)
    val shownLabel = when (state) {
        EsButtonState.Loading -> loadingLabel ?: label
        EsButtonState.Success -> successLabel ?: label
        else -> label
    }

    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .esFocusRing(cornerDp = 16f)
                .clip(shape)
                .semantics {
                    this.role = Role.Button
                    this.selected = selected
                    contentDescription = shownLabel
                    stateDescription = when {
                        !enabled -> disabledReason ?: "Indisponible"
                        state == EsButtonState.Loading -> "En cours"
                        state == EsButtonState.Success -> "Réussi"
                        state == EsButtonState.Error -> "Échec, réessayer"
                        selected -> "Sélectionné"
                        else -> ""
                    }
                    if (!clickEnabled) disabled()
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = clickEnabled,
                ) {
                    if (haptic) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            shape = shape,
            color = if (pressed && clickEnabled) {
                container.copy(alpha = (container.alpha * 0.88f).coerceIn(0f, 1f))
            } else {
                container
            },
            contentColor = content,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                when {
                    EsButtonLogic.showsSpinner(state) -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = content,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    EsButtonLogic.showsError(state) -> {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    EsButtonLogic.showsCheck(state, selected) -> {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    icon != null -> {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                }
                Text(
                    text = shownLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (role == EsButtonRole.Primary || selected) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Medium
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!enabled && !disabledReason.isNullOrBlank()) {
            Text(
                text = disabledReason,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp),
            )
        }
    }
}

/**
 * Bouton bascule : favori, ma liste, privé, filtre on/off…
 * Sélectionné = fond + bordure + coche + libellé d'état
 * (« Ma liste » → « Dans ma liste »), jamais la teinte seule.
 */
@Composable
fun EsToggleButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedLabel: String? = null,
    icon: ImageVector? = null,
    selectedIcon: ImageVector? = null,
    state: EsButtonState = EsButtonState.Normal,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    EsButton(
        label = if (selected) selectedLabel ?: label else label,
        onClick = onClick,
        modifier = modifier,
        icon = if (selected) selectedIcon ?: icon else icon,
        role = EsButtonRole.Secondary,
        state = state,
        selected = selected,
        enabled = enabled,
        disabledReason = disabledReason,
        haptic = true,
    )
}

/**
 * Bouton icône 48 dp : cercle ou pilule, état sélectionné visible
 * (fond + bordure + point), pressé, focus TV, chargement/succès/erreur
 * à la place du glyphe. Le libellé TalkBack est obligatoire.
 */
@Composable
fun EsIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    state: EsButtonState = EsButtonState.Normal,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    shape: Shape = CircleShape,
    tint: Color? = null,
    showSelectedDot: Boolean = true,
    /** Fond imposé par le conteneur (orbe de navigation, verre…). */
    containerColor: Color? = null,
    iconSize: Dp = 20.dp,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = rememberPressScale(interaction)
    val haptics = LocalHapticFeedback.current
    val clickEnabled = EsButtonLogic.clickEnabled(enabled, state)
    val container = when {
        !enabled -> colors.surfaceContainerHigh.copy(alpha = 0.45f)
        state == EsButtonState.Success -> colors.primaryContainer
        state == EsButtonState.Error -> colors.errorContainer.copy(alpha = 0.7f)
        selected -> colors.primary
        containerColor != null -> containerColor
        pressed && clickEnabled -> colors.surfaceContainerHigh
        else -> colors.surfaceContainerHigh.copy(alpha = 0.72f)
    }
    val content = tint ?: when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.55f)
        state == EsButtonState.Success -> colors.onPrimaryContainer
        state == EsButtonState.Error -> colors.onErrorContainer
        selected -> colors.onPrimary
        else -> colors.onSurface
    }
    Box(
        modifier = modifier
            .size(size.coerceAtLeast(48.dp))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .esFocusRing(cornerDp = 24f)
            .clip(shape)
            .background(container, shape)
            .border(
                width = 1.dp,
                color = when {
                    state == EsButtonState.Error -> colors.error.copy(alpha = 0.75f)
                    selected -> colors.primary.copy(alpha = 0.65f)
                    else -> colors.outlineVariant.copy(alpha = 0.45f)
                },
                shape = shape,
            )
            .semantics {
                role = Role.Button
                this.selected = selected
                this.contentDescription = contentDescription
                stateDescription = when {
                    !enabled -> "Indisponible"
                    state == EsButtonState.Loading -> "En cours"
                    state == EsButtonState.Success -> "Réussi"
                    state == EsButtonState.Error -> "Échec, réessayer"
                    selected -> "Sélectionné"
                    else -> ""
                }
                if (!clickEnabled) disabled()
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = clickEnabled,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            EsButtonLogic.showsSpinner(state) -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = content,
            )
            EsButtonLogic.showsError(state) -> Icon(
                Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(iconSize),
            )
            state == EsButtonState.Success -> Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(iconSize),
            )
            else -> Icon(
                icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(iconSize),
            )
        }
        if (selected && showSelectedDot && state == EsButtonState.Normal) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(colors.onPrimary),
            )
        }
    }
}

/**
 * Chip d'action / de filtre : cible tactile 48 dp, pilule visuelle
 * 40 dp, sélectionné = fond + coche. Réservé aux filtres et choix —
 * jamais pour naviguer sans le dire (rapport D, D-19).
 */
@Composable
fun EsChipAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    state: EsButtonState = EsButtonState.Normal,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = rememberPressScale(interaction)
    val clickEnabled = EsButtonLogic.clickEnabled(enabled, state)
    val container = when {
        !enabled -> colors.surfaceContainerHigh.copy(alpha = 0.45f)
        state == EsButtonState.Success -> colors.primaryContainer
        state == EsButtonState.Error -> colors.errorContainer.copy(alpha = 0.7f)
        selected -> colors.primary.copy(alpha = 0.20f)
        pressed && clickEnabled -> colors.surfaceContainerHigh
        else -> colors.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val content = when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.6f)
        state == EsButtonState.Error -> colors.onErrorContainer
        selected -> colors.primary
        else -> colors.onSurface
    }
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .esFocusRing(cornerDp = 20f)
            .clip(shape)
            .semantics {
                role = Role.Button
                this.selected = selected
                contentDescription = label
                stateDescription = when {
                    !enabled -> "Indisponible"
                    state == EsButtonState.Loading -> "En cours"
                    state == EsButtonState.Success -> "Réussi"
                    state == EsButtonState.Error -> "Échec, réessayer"
                    selected -> "Sélectionné"
                    else -> ""
                }
                if (!clickEnabled) disabled()
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = clickEnabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = shape,
            color = container,
            contentColor = content,
            border = BorderStroke(
                1.dp,
                when {
                    state == EsButtonState.Error -> colors.error.copy(alpha = 0.75f)
                    selected -> colors.primary.copy(alpha = 0.55f)
                    else -> colors.outlineVariant.copy(alpha = 0.5f)
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                when {
                    EsButtonLogic.showsSpinner(state) -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = content,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    EsButtonLogic.showsCheck(state, selected) -> {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    EsButtonLogic.showsError(state) -> {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    icon != null -> {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
