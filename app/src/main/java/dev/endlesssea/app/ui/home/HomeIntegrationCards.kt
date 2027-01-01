package dev.endlesssea.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.crossapp.WatchMemories
import dev.endlesssea.app.crossapp.WatchMemoryEvent
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.inedit.CompassCandidate
import dev.endlesssea.app.inedit.ResumeCompass
import dev.endlesssea.app.inedit.TimeBudgetItem
import dev.endlesssea.app.inedit.TimeBudgetPlanner
import dev.endlesssea.app.refplus.ListesPersonnelles
import dev.endlesssea.app.ui.components.GlassCard

/**
 * §chantier-L — cartes d'accueil opt-in branchées sur les logiques pures
 * des chantiers F (objectif hebdo), J (boussole + budget temps) et K
 * (souvenirs). Rien ne s'affiche sans activation dans les paramètres ;
 * données 100 % locales, aucun contenu par défaut.
 */

@Composable
internal fun ResumeCompassCard(
    items: List<ContinueItemUi>,
    onContinue: (ContinueItemUi) -> Unit,
) {
    if (items.isEmpty()) return
    var budgetMinutes by remember { mutableIntStateOf(0) }
    val nowMs = remember(items) { System.currentTimeMillis() }
    val candidates = remember(items) {
        items.map {
            CompassCandidate(
                id = it.id,
                title = it.title,
                positionMs = it.positionMs,
                durationMs = it.durationMs,
                updatedAtMs = it.updatedAtMs,
                downloaded = it.isLocal,
            )
        }
    }
    val suggestions = remember(candidates, budgetMinutes, nowMs) {
        ResumeCompass.suggest(candidates, nowMs, availableMinutes = budgetMinutes, limit = 3)
    }
    val plan = remember(candidates, budgetMinutes) {
        if (budgetMinutes <= 0) {
            null
        } else {
            TimeBudgetPlanner.plan(
                candidates = candidates.map {
                    TimeBudgetItem(
                        id = it.id,
                        title = it.title,
                        remainingMs = if (it.durationMs > 0L) {
                            (it.durationMs - it.positionMs).coerceAtLeast(0L)
                        } else {
                            0L
                        },
                    )
                },
                budgetMinutes = budgetMinutes,
            )
        }
    }
    if (suggestions.isEmpty()) return
    val byId = items.associateBy { it.id }
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("home_compass_card"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Boussole de reprise"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                t("Par quoi reprendre maintenant ?"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 20, 40, 60, 90).forEach { minutes ->
                    FilterChip(
                        selected = budgetMinutes == minutes,
                        onClick = { budgetMinutes = minutes },
                        label = {
                            Text(
                                if (minutes == 0) t("Sans limite") else "$minutes min",
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("home_compass_budget_$minutes"),
                    )
                }
            }
            suggestions.forEach { suggestion ->
                val item = byId[suggestion.candidate.id] ?: return@forEach
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = item.title
                        }
                        .clickable { onContinue(item) }
                        .padding(vertical = 6.dp)
                        .testTag("home_compass_item_${item.id}"),
                ) {
                    Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    val reasons = suggestion.reasons.joinToString(" · ") { t(it.labelFr) }
                    val remaining = suggestion.remainingMs?.let { " · ${it / 60_000} min" }.orEmpty()
                    if (reasons.isNotBlank() || remaining.isNotBlank()) {
                        Text(
                            reasons + remaining,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
            }
            plan?.let { p ->
                Text(
                    t("Dans ce créneau :") + " " +
                        if (p.items.isEmpty()) {
                            t("rien ne tient entièrement")
                        } else {
                            p.items.joinToString(", ") { it.title } +
                                " · ${p.plannedMs / 60_000} min"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun WatchMemoriesCard(
    events: List<WatchMemoryEvent>,
    onOpen: (String) -> Unit,
) {
    val memories = remember(events) {
        val zone = java.time.ZoneId.systemDefault()
        WatchMemories.build(
            events = events,
            nowMs = System.currentTimeMillis(),
            dayOfYear = { ms ->
                java.time.Instant.ofEpochMilli(ms).atZone(zone).dayOfYear
            },
            yearOf = { ms -> java.time.Instant.ofEpochMilli(ms).atZone(zone).year },
            maxMemories = 3,
        )
    }
    if (memories.isEmpty()) return
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("home_memories_card"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Souvenirs de visionnage"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            memories.forEach { memory ->
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = memory.headlineFr
                        }
                        .clickable { onOpen(memory.titleId) }
                        .padding(vertical = 6.dp),
                ) {
                    Text(t(memory.kind.labelFr), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(memory.headlineFr, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                    Text(
                        memory.detailFr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeeklyGoalCard(target: Int, watchedTitles: Int) {
    if (target <= 0) return
    val today = java.time.LocalDate.now().toEpochDay()
    val goal = ListesPersonnelles.ObjectifHebdo(
        parSemaine = target,
        semaineDebutJour = ListesPersonnelles.lundiDe(today),
        vusCetteSemaine = List(watchedTitles.coerceAtLeast(0)) { "t$it" },
    )
    val progress = ListesPersonnelles.progression(goal, today).toFloat()
    val late = ListesPersonnelles.retard(goal, today)
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("home_weekly_goal_card"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Objectif hebdomadaire"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "$watchedTitles / $target " + t("titres cette semaine") +
                    if (late > 0) " · " + t("encore") + " $late" else "",
                style = MaterialTheme.typography.bodyMedium,
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
    }
}
