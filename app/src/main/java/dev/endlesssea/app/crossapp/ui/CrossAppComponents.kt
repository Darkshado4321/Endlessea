package dev.endlesssea.app.crossapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.crossapp.InboxItem
import dev.endlesssea.app.crossapp.LocalSearchHit
import dev.endlesssea.app.crossapp.QueueEntry
import dev.endlesssea.app.crossapp.SelectionSummary
import dev.endlesssea.app.crossapp.TalkBackLabels
import dev.endlesssea.app.crossapp.TimedLine
import dev.endlesssea.app.crossapp.TrashEntry
import dev.endlesssea.app.crossapp.WatchMemory

/**
 * §chantier K — composants Compose NON branchés pour les idées
 * transposées des apps hors streaming. Callbacks uniquement, cibles
 * ≥ 48 dp, libellés TalkBack, aucun flou permanent. Textes FR à passer
 * par `i18n.t(...)` au branchement (voir rapport 12-K, hooks).
 */

@Composable
fun QueueEntryRow(
    entry: QueueEntry,
    position: Int,
    total: Int,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onMoveToTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth()
            .semantics {
                contentDescription = TalkBackLabels.queueEntry(
                    entry.title, entry.episodeLabel, position, total,
                ) + if (isCurrent) ", en cours" else ""
            }
            .clickable(role = Role.Button, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = position.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                )
                entry.episodeLabel?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!isCurrent) {
                TextButton(onClick = onMoveToTop, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Ensuite")
                }
            }
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Retirer")
            }
        }
    }
}

@Composable
fun SelectionBar(
    summary: SelectionSummary,
    onSelectAll: () -> Unit,
    onInvert: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                summary.labelFr(),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSelectAll, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Tout")
            }
            TextButton(onClick = onInvert, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Inverser")
            }
            TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Fermer")
            }
        }
    }
}

/** Fond révélé pendant un balayage : libellé + progression vers le seuil. */
@Composable
fun SwipeActionBackground(
    labelFr: String,
    progress: Float,
    destructive: Boolean,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = if (destructive) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.primaryContainer
    Box(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.35f + 0.65f * progress.coerceIn(0f, 1f)))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(
            labelFr,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (progress >= 1f) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
fun TimedLineRow(
    line: TimedLine,
    isActive: Boolean,
    progress: Float,
    timeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isActive) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "$timeLabel, ${line.text}" +
                    if (isActive) ", réplique en cours" else ", toucher pour y aller"
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(timeLabel, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(10.dp))
            Text(
                line.text,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
        }
        line.translation?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 52.dp),
            )
        }
        if (isActive) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
fun InboxItemRow(
    item: InboxItem,
    onWatch: () -> Unit,
    onQueue: () -> Unit,
    onSnooze: () -> Unit,
    onIgnore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                item.title, style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            item.episodeLabel?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onIgnore, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Ignorer")
                }
                TextButton(onClick = onSnooze, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Reporter")
                }
                TextButton(onClick = onQueue, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("File")
                }
                TextButton(onClick = onWatch, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Regarder")
                }
            }
        }
    }
}

@Composable
fun TrashEntryRow(
    entry: TrashEntry,
    daysLeft: Int?,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    entry.kind.labelFr + when {
                        daysLeft == null -> ""
                        daysLeft <= 0 -> " · suppression imminente"
                        else -> " · encore $daysLeft jour(s)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = onRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Restaurer")
            }
            TextButton(onClick = onDeleteForever, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Effacer")
            }
        }
    }
}

@Composable
fun LocalSearchHitRow(
    hit: LocalSearchHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = TalkBackLabels.poster(
                    hit.item.title, hit.item.year, hit.item.kind.labelFr,
                    downloaded = hit.item.downloaded,
                )
            },
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                hit.item.title, style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    hit.item.kind.labelFr,
                    hit.item.year?.toString(),
                    hit.item.subtitle,
                    if (hit.matchedOn == "approchant") "résultat approchant" else null,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun MemoryCard(
    memory: WatchMemory,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(memory.kind.labelFr, style = MaterialTheme.typography.labelMedium)
            Text(memory.headlineFr, style = MaterialTheme.typography.titleMedium)
            Text(memory.detailFr, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Masquer")
                }
                if (memory.titleId.isNotEmpty()) {
                    TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Ouvrir")
                    }
                }
            }
        }
    }
}
