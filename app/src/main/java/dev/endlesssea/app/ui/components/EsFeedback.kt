package dev.endlesssea.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.app.ui.motion.MotionPolicy
import kotlinx.coroutines.delay

/**
 * §tranche14-H — retour post-clic unifié (rapport D §3.3).
 *
 * Avant : six canaux concurrents (dialogues, feuilles, menus, toasts
 * Android, pastilles lecteur, snackbars sur 3 écrans) et des messages
 * de succès silencieusement jetés. Ici : une file d'attente unique,
 * un seul rendu (icône d'état + message + action unique + fermer),
 * 4 s d'affichage (6 s avec action), annonce TalkBack polie, et
 * **aucun message jeté**: chaque [show] finit affiché.
 *
 * Branchement : l'écran (ou la racine, quand elle l'adoptera) crée un
 * contrôleur via [rememberEsFeedbackController], le fournit par
 * [LocalEsFeedback] et pose [EsFeedbackHost] en surimpression.
 */

enum class EsFeedbackKind { Success, Error, Info }

data class EsFeedback(
    val id: Long,
    val message: String,
    val kind: EsFeedbackKind = EsFeedbackKind.Info,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

class EsFeedbackController {
    private var nextId = 0L
    private val queue = mutableStateListOf<EsFeedback>()

    var current by mutableStateOf<EsFeedback?>(null)
        private set

    /** Nombre de messages en attente derrière celui affiché. */
    val pendingCount: Int get() = queue.size

    fun show(
        message: String,
        kind: EsFeedbackKind = EsFeedbackKind.Info,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        if (message.isBlank()) return
        val feedback = EsFeedback(
            id = ++nextId,
            message = message,
            kind = kind,
            actionLabel = actionLabel,
            onAction = onAction,
        )
        if (current == null) {
            current = feedback
        } else {
            queue.add(feedback)
        }
    }

    fun success(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) =
        show(message, EsFeedbackKind.Success, actionLabel, onAction)

    fun error(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) =
        show(message, EsFeedbackKind.Error, actionLabel, onAction)

    /** Ferme le message affiché et montre le suivant, s'il existe. */
    fun dismiss() {
        current = if (queue.isEmpty()) null else queue.removeAt(0)
    }
}

val LocalEsFeedback = compositionLocalOf<EsFeedbackController?> { null }

@Composable
fun rememberEsFeedbackController(): EsFeedbackController =
    remember { EsFeedbackController() }

/**
 * Hôte du retour unifié, à poser en surimpression de l'écran.
 * [bottomPaddingDp] laisse la place à la barre de navigation flottante.
 */
@Composable
fun EsFeedbackHost(
    controller: EsFeedbackController,
    modifier: Modifier = Modifier,
    bottomPaddingDp: Int = 104,
) {
    val motion = LocalAppMotion.current
    val feedback = controller.current
    var shownId by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(feedback?.id) {
        val current = feedback ?: return@LaunchedEffect
        shownId = current.id
        delay(if (current.actionLabel != null) 6_000L else 4_000L)
        if (controller.current?.id == current.id) controller.dismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = bottomPaddingDp.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = feedback != null && shownId == feedback.id,
            enter = if (motion.enabled) {
                fadeIn(tween(motion.duration(MotionPolicy.ENTER))) +
                    slideInVertically(tween(motion.duration(MotionPolicy.ENTER))) { it / 3 }
            } else {
                fadeIn(tween(0))
            },
            exit = if (motion.enabled) {
                fadeOut(tween(motion.duration(MotionPolicy.EXIT))) +
                    slideOutVertically(tween(motion.duration(MotionPolicy.EXIT))) { it / 3 }
            } else {
                fadeOut(tween(0))
            },
        ) {
            val current = feedback ?: return@AnimatedVisibility
            val colors = MaterialTheme.colorScheme
            val (icon, iconTint) = when (current.kind) {
                EsFeedbackKind.Success -> Icons.Filled.CheckCircle to colors.primary
                EsFeedbackKind.Error -> Icons.Filled.ErrorOutline to colors.error
                EsFeedbackKind.Info -> Icons.Filled.Info to colors.primary
            }
            Surface(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("es_feedback"),
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainerHigh.copy(alpha = 0.97f),
                contentColor = colors.onSurface,
                border = BorderStroke(
                    1.dp,
                    when (current.kind) {
                        EsFeedbackKind.Error -> colors.error.copy(alpha = 0.55f)
                        else -> colors.outlineVariant.copy(alpha = 0.6f)
                    },
                ),
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (current.actionLabel != null && current.onAction != null) {
                        EsButton(
                            label = current.actionLabel,
                            onClick = {
                                current.onAction.invoke()
                                controller.dismiss()
                            },
                            role = EsButtonRole.Ghost,
                            modifier = Modifier.testTag("es_feedback_action"),
                        )
                    }
                    EsIconButton(
                        icon = Icons.Filled.Close,
                        contentDescription = t("Fermer le message"),
                        onClick = { controller.dismiss() },
                        modifier = Modifier.testTag("es_feedback_close"),
                    )
                }
            }
        }
    }
}

/**
 * Confirmation unique (rapport D §3.3) : titre = verbe + objet,
 * conséquence en une ligne, « Annuler » fantôme + action principale
 * ou destructive portant le verbe complet — plus de TextButtons plats
 * incohérents d'un dialogue à l'autre.
 */
@Composable
fun EsConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    cancelLabel: String = "Annuler",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            EsButton(
                label = confirmLabel,
                onClick = onConfirm,
                role = if (destructive) EsButtonRole.Danger else EsButtonRole.Primary,
                modifier = Modifier.testTag("es_confirm_action"),
            )
        },
        dismissButton = {
            EsButton(
                label = cancelLabel,
                onClick = onDismiss,
                role = EsButtonRole.Ghost,
                modifier = Modifier.testTag("es_confirm_cancel"),
            )
        },
    )
}

/**
 * En-tête commun des feuilles post-clic : titre = libellé du bouton
 * qui l'a ouverte, sous-titre optionnel, fermer 48 dp toujours visible.
 */
@Composable
fun EsSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
        if (onClose != null) {
            EsIconButton(
                icon = Icons.Filled.Close,
                contentDescription = t("Fermer"),
                onClick = onClose,
                modifier = Modifier.testTag("es_sheet_close"),
            )
        }
    }
}
