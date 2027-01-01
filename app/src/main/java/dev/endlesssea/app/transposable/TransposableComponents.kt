package dev.endlesssea.app.transposable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * §chantier-G — composants Compose non branchés pour les idées
 * transposées (catégories dynamiques, filtres trois états, erreurs de
 * mise à jour, aperçu de mise à jour intelligente, série de jours).
 * Aucun état interne, aucun accès données : le parent fournit les
 * modèles purs des autres fichiers du paquet et reçoit les gestes.
 * À brancher dans les écrans bibliothèque/historique quand les chantiers
 * d'interface seront stabilisés ; chaque variante doit alors recevoir
 * son aperçu, comme demandé pour les autres variantes d'interface.
 */

/** Rangée de puces de catégories dynamiques avec compteurs. */
@Composable
fun DynamicCategoryChipRow(
    groups: List<DynamicGroup>,
    selectedCategoryId: String?,
    onSelect: (DynamicCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(groups, key = { it.category?.id ?: "all-${it.label}" }) { group ->
            FilterChip(
                selected = group.category?.id == selectedCategoryId,
                onClick = { onSelect(group.category) },
                label = { Text("${group.label} · ${group.count}") },
            )
        }
    }
}

/** Puce filtre à trois états : indifférent → seulement → sauf → … */
@Composable
fun TriStateFilterChip(
    label: String,
    state: TriState,
    count: Int? = null,
    onCycle: (TriState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefix = when (state) {
        TriState.IGNORED -> ""
        TriState.INCLUDE -> "✓ "
        TriState.EXCLUDE -> "✕ "
    }
    val suffix = count?.let { " · $it" } ?: ""
    FilterChip(
        selected = state != TriState.IGNORED,
        onClick = { onCycle(state.next()) },
        label = { Text("$prefix$label$suffix") },
        modifier = modifier.semantics {
            contentDescription = when (state) {
                TriState.IGNORED -> "$label : indifférent"
                TriState.INCLUDE -> "$label : seulement"
                TriState.EXCLUDE -> "$label : sauf"
            }
        },
    )
}

/** Carte d'un groupe d'erreurs de mise à jour, actions conseillées. */
@Composable
fun UpdateErrorGroupCard(
    group: UpdateErrorGroup,
    onAction: (UpdateErrorAction, UpdateErrorGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${group.label} (${group.count})",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(text = group.advice, style = MaterialTheme.typography.bodyMedium)
            group.errors.take(3).forEach { error ->
                Text(
                    text = "• ${error.title} [${error.sourceId}]",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (group.count > 3) {
                Text(
                    text = "… et ${group.count - 3} autres",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.suggestedActions.forEach { action ->
                    TextButton(onClick = { onAction(action, group) }) {
                        Text(updateErrorActionLabel(action))
                    }
                }
            }
        }
    }
}

fun updateErrorActionLabel(action: UpdateErrorAction): String = when (action) {
    UpdateErrorAction.RETRY -> "Réessayer"
    UpdateErrorAction.MIGRATE -> "Migrer"
    UpdateErrorAction.SNOOZE -> "Plus tard"
    UpdateErrorAction.OPEN_SOURCE_SETTINGS -> "Réglages source"
    UpdateErrorAction.IGNORE -> "Ignorer"
}

/** Aperçu avant mise à jour : qui sera vérifié, qui est écarté et pourquoi. */
@Composable
fun SmartUpdatePreviewCard(
    plan: UpdatePlan,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Vérifier ${plan.toCheck.size} titres",
                style = MaterialTheme.typography.titleMedium,
            )
            if (plan.queueSizeWarning) {
                Text(
                    text = "File longue : cela peut prendre un moment et solliciter les sources.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            plan.skipped.entries
                .groupBy { it.value }
                .forEach { (reason, entries) ->
                    Text(
                        text = "Écartés — ${SmartLibraryUpdate.skipReasonLabel(reason)} : ${entries.size}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text("Annuler") }
                TextButton(onClick = onConfirm, enabled = plan.toCheck.isNotEmpty()) {
                    Text("Vérifier")
                }
            }
        }
    }
}

/** Points d'activité 7 jours + série courante (widget/historique). */
@Composable
fun StreakDots(
    streak: WatchStreak,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.semantics {
            contentDescription =
                "Série de ${streak.currentDays} jours, record ${streak.longestDays} jours"
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        streak.last7Days.forEach { active ->
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
            )
        }
        if (streak.currentDays > 0) {
            Text(
                text = "${streak.currentDays} j",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Puce d'aperçu de fusion de sauvegarde (ajouts/maj/suppressions/conflits). */
@Composable
fun BackupMergePreviewChips(
    preview: MergePreview,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { AssistChip(onClick = {}, label = { Text("+${preview.added} ajouts") }) }
        item { AssistChip(onClick = {}, label = { Text("${preview.updated} mises à jour") }) }
        item { AssistChip(onClick = {}, label = { Text("${preview.deleted} suppressions") }) }
        if (preview.conflicts > 0) {
            item {
                AssistChip(
                    onClick = {},
                    label = { Text("${preview.conflicts} conflits gardés en local") },
                )
            }
        }
        item { AssistChip(onClick = {}, label = { Text("${preview.unchanged} inchangés") }) }
    }
}
