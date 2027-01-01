package dev.endlesssea.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * Sémantique d'accessibilité unique pour une carte média cliquable.
 *
 * Avant : TalkBack s'arrêtait successivement sur l'image (description =
 * titre réel, **même sous voile anti-spoiler**), le titre, puis chaque
 * badge — trois à cinq arrêts par carte, et le spoiler ne protégeait que
 * les yeux. Ici la carte devient **un seul nœud**: libellé complet
 * spoiler-safe ([EsSurfaceLogic.cardAccessibilityLabel]), rôle bouton,
 * actions clic / appui long explicites. Le focus D-pad (système de focus
 * Compose, distinct de la sémantique) et l'anneau de focus sont inchangés :
 * `combinedClickable` reste en place pour le tactile et la télécommande.
 *
 * À appliquer sur le conteneur racine de la carte, avant `combinedClickable`.
 */
fun Modifier.esCardSemantics(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    stateText: String? = null,
    extraActions: List<Pair<String, () -> Unit>> = emptyList(),
): Modifier = clearAndSetSemantics {
    contentDescription = label
    role = Role.Button
    if (!stateText.isNullOrBlank()) stateDescription = stateText
    if (extraActions.isNotEmpty()) {
        customActions = extraActions.map { (actionLabel, action) ->
            CustomAccessibilityAction(actionLabel) { action(); true }
        }
    }
    onClick {
        onClick()
        true
    }
    if (onLongClick != null) {
        onLongClick(label = longClickLabel) {
            onLongClick()
            true
        }
    }
}

/** Libellé d'accessibilité d'un [SearchItemUi], traduit via les clés existantes. */
fun esCardAccessibilityLabel(
    item: SearchItemUi,
    spoiler: Boolean,
    offline: Boolean = false,
    caption: String? = null,
    originLabel: String? = null,
): String = EsSurfaceLogic.cardAccessibilityLabel(
    title = t(item.title),
    spoiler = spoiler,
    subtitle = caption?.takeIf { it.isNotBlank() } ?: item.subtitle,
    year = item.year,
    rating = item.rating,
    progress = item.progress,
    offline = offline,
    originLabel = originLabel,
    spoilerLabel = t("Spoiler"),
    offlineLabel = t("Hors ligne"),
    progressLabel = { percent -> "${t("Progression")} $percent %" },
)

/**
 * Clés Lazy uniques mémoïsées (voir [EsSurfaceLogic.stableLazyKeys]) :
 * une source qui renvoie deux fois le même id ne fait plus tomber l'écran.
 * À appeler dans le composable, avant le DSL Lazy ; passer ensuite
 * `key = { index, _ -> keys[index] }` à `itemsIndexed`.
 */
@Composable
fun rememberStableLazyKeys(rawKeys: List<String>, prefix: String = ""): List<String> =
    remember(rawKeys, prefix) { EsSurfaceLogic.stableLazyKeys(rawKeys, prefix) }

/**
 * Sémantique d'onglet de navigation personnalisé : un seul nœud, rôle
 * onglet, état sélectionné annoncé par TalkBack. Avant, les variantes
 * orb/liquid/top/drawer/pilule n'exposaient qu'un clic sans état — impossible
 * de savoir à l'oreille sur quel onglet on se trouve.
 */
fun Modifier.esTabSemantics(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
): Modifier = clearAndSetSemantics {
    contentDescription = label
    role = Role.Tab
    selected = isSelected
    onClick {
        onClick()
        true
    }
}
