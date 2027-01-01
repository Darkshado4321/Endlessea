package dev.endlesssea.app.inedit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.inedit.BudgetDownloadPlan
import dev.endlesssea.app.inedit.CompassSuggestion
import dev.endlesssea.app.inedit.ExplainedTrust
import dev.endlesssea.app.inedit.FocusSessionState
import dev.endlesssea.app.inedit.FocusSession
import dev.endlesssea.app.inedit.InterfaceDna
import dev.endlesssea.app.inedit.SpoilerLevel
import dev.endlesssea.app.inedit.TimeBudgetPlan
import dev.endlesssea.app.inedit.WhereWasIRecap

/**
 * §chantier J (inédit) — composants UI **non branchés** des fonctions
 * inédites. Aucun écran existant ne les appelle : le parent les branche via
 * les hooks documentés dans le rapport 12-parts/J. Textes FR en dur ici,
 * à passer par `i18n.t(...)` au branchement (comme le reste de l'app).
 * Cibles ≥ 48 dp, libellés TalkBack explicites, aucun flou permanent.
 */

private fun formatMinutes(ms: Long): String {
    val minutes = (ms / 60_000L).toInt()
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f Go".format(bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> "%.0f Mo".format(bytes / 1_000_000.0)
    else -> "$bytes o"
}

@Composable
private fun IneditCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/** Boussole de reprise : suggestions expliquées, clic = reprendre. */
@Composable
fun ResumeCompassCard(suggestions: List<CompassSuggestion>, onResume: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    IneditCard("Par quoi reprendre ?") {
        suggestions.forEach { suggestion ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onResume(suggestion.candidate.id) }
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "Reprendre ${suggestion.candidate.title}. " +
                                suggestion.reasons.joinToString(", ") { it.labelFr }
                    }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
                Text(suggestion.candidate.title, style = MaterialTheme.typography.bodyLarge)
                val detail = buildList {
                    suggestion.remainingMs?.let { add("plus que ${formatMinutes(it)}") }
                    addAll(suggestion.reasons.map { it.labelFr })
                }.joinToString(" · ")
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Budget temps : la séance qui tient, et ce qui ne tient pas. */
@Composable
fun TimeBudgetCard(plan: TimeBudgetPlan, onStart: (List<String>) -> Unit) {
    IneditCard("Votre séance de ${formatMinutes(plan.budgetMs)}") {
        if (plan.items.isEmpty()) {
            Text("Rien ne tient dans ce créneau parmi vos reprises connues.", style = MaterialTheme.typography.bodyMedium)
        } else {
            plan.items.forEach { Text("• ${it.title}", style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Total ≈ ${formatMinutes(plan.plannedMs)} · libre : ${formatMinutes(plan.leftoverMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            plan.firstOverflow?.let {
                Text("Ne tient pas : ${it.title}", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onStart(plan.items.map { it.id }) }) { Text("Commencer la séance") }
        }
    }
}

/** Bouclier anti-spoiler gradué : choix du niveau, aperçu en texte. */
@Composable
fun SpoilerShieldCard(level: SpoilerLevel, onLevelChange: (SpoilerLevel) -> Unit) {
    IneditCard("Bouclier anti-spoiler") {
        SpoilerLevel.entries.forEach { entry ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onLevelChange(entry) }
                    .semantics {
                        role = Role.RadioButton
                        contentDescription = entry.labelFr + if (entry == level) ", sélectionné" else ""
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (entry == level) "●" else "○", color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(entry.labelFr, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Confiance expliquée : bande + facteurs, jamais un % nu. */
@Composable
fun ExplainedTrustCard(subjectLabel: String, trust: ExplainedTrust) {
    IneditCard(subjectLabel) {
        Text(trust.band.labelFr, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        trust.factors.forEach { factor ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(factor.labelFr, style = MaterialTheme.typography.bodyMedium)
                    Text(factor.detailFr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    if (factor.points >= 0) "+${factor.points}" else "${factor.points}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (factor.points >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
        Text(
            "D'après l'historique de cet appareil uniquement.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Carte ADN d'interface : code + barres déterministes, partage par callback. */
@Composable
fun InterfaceDnaCard(card: InterfaceDna.DnaCard, onShare: (String) -> Unit) {
    IneditCard("ADN de votre interface") {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .semantics { contentDescription = "Empreinte visuelle du style ${card.code}" },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            card.bars.forEach { heightFraction ->
                Box(
                    Modifier
                        .weight(1f)
                        .height((56 * heightFraction).dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Text(card.code, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (card.traits.isNotEmpty()) {
            Text(
                card.traits.joinToString(" · ") { "${it.first}=${it.second}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { onShare(InterfaceDna.shareText(card)) }) { Text("Partager ma carte ADN") }
    }
}

/** Récap « Où j'en étais » : faits locaux uniquement. */
@Composable
fun WhereWasICard(recap: WhereWasIRecap, onResume: () -> Unit, onDismiss: () -> Unit) {
    IneditCard(recap.headlineFr) {
        recap.linesFr.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Row {
            TextButton(onClick = onResume) { Text("Reprendre") }
            TextButton(onClick = onDismiss) { Text("Plus tard") }
        }
    }
}

/** Plan de téléchargements par budget : sélection + reports motivés. */
@Composable
fun DownloadBudgetCard(
    plan: BudgetDownloadPlan,
    deferredLabels: Map<String, String>,
    onConfirm: (List<String>) -> Unit,
) {
    IneditCard("Téléchargements dans votre budget") {
        Text(
            "${plan.selected.size} élément(s) · ${formatBytes(plan.plannedBytes)}" +
                if (plan.estimatedBytes > 0L) " (dont ${formatBytes(plan.estimatedBytes)} estimés)" else "",
            style = MaterialTheme.typography.bodyMedium,
        )
        plan.selected.forEach { Text("• ${it.title}", style = MaterialTheme.typography.bodyMedium) }
        deferredLabels.values.distinct().forEach { reason ->
            Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (plan.selected.isNotEmpty()) {
            TextButton(onClick = { onConfirm(plan.selected.map { it.id }) }) {
                Text("Télécharger cette sélection")
            }
        }
    }
}

/** Mode focus séance : cadre pré-engagé, sortie libre toujours visible. */
@Composable
fun FocusSessionCard(state: FocusSessionState, onLeave: () -> Unit, onExtendOnce: () -> Unit) {
    IneditCard("Séance focus") {
        Text(FocusSession.summaryFr(state), style = MaterialTheme.typography.bodyMedium)
        Row {
            if (state.phase == dev.endlesssea.app.inedit.FocusPhase.DONE && state.extensionsUsed < 1) {
                TextButton(onClick = onExtendOnce) { Text("Encore un, une seule fois") }
            }
            TextButton(onClick = onLeave) { Text("Sortir de la séance") }
        }
    }
}
