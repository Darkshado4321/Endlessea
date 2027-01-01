package dev.endlesssea.app.max13h.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.R
import dev.endlesssea.app.max13h.DownloadHealth
import dev.endlesssea.app.max13h.GentleGoal
import dev.endlesssea.app.max13h.GentleGoalChoice
import dev.endlesssea.app.max13h.GenreConstellation
import dev.endlesssea.app.max13h.LibraryBalance
import dev.endlesssea.app.max13h.SeasonalRhythm
import dev.endlesssea.app.max13h.SpacedResumeSuggestion
import dev.endlesssea.app.max13h.StorageForecast
import dev.endlesssea.app.ui.components.GlassCard

/**
 * §chantier H — cartes « Regards inédits », branchées dans Statistiques et
 * Analytics locales. Opt-in réel : interrupteur désactivé par défaut, les
 * calculs n'apparaissent qu'après activation ; aperçu séparé, étiqueté,
 * avec données d'exemple (jamais présentées comme celles de l'utilisateur).
 * Cibles ≥ 48 dp, libellés TalkBack, aucun effet de bord.
 */

@Composable
fun Max13hSection(
    content: @Composable (preview: Boolean) -> Unit,
) {
    var enabled by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.max13h_section_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.max13h_section_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.max13h_enable),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier
                        .testTag("max13h_enable_switch")
                        .semantics {
                            contentDescription = "Activer les regards inédits locaux"
                        },
                )
            }
            TextButton(
                onClick = { preview = !preview },
                modifier = Modifier.heightIn(min = 48.dp).testTag("max13h_preview_toggle"),
            ) {
                Text(stringResource(R.string.max13h_preview))
            }
            if (preview) {
                Text(
                    stringResource(R.string.max13h_preview_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                content(true)
            } else if (enabled) {
                content(false)
            }
        }
    }
}

@Composable
private fun InsightBlock(titleRes: Int, body: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun GentleGoalBlock(finishedLastWeek: Int, finishedThisWeek: Int) {
    var choice by remember { mutableStateOf(GentleGoalChoice.SAME) }
    val plan = remember(finishedLastWeek, finishedThisWeek, choice) {
        GentleGoal.plan(finishedLastWeek, finishedThisWeek, choice)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        InsightBlock(R.string.max13h_gentle_goal, plan.messageFr)
        if (!plan.insufficientData) {
            LinearProgressIndicator(
                progress = { plan.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GentleGoalChoice.entries.forEach { option ->
                    FilterChip(
                        selected = choice == option,
                        onClick = { choice = option },
                        label = { Text(option.labelFr) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SeasonalAndConstancyBlock(rhythm: SeasonalRhythm, constancyScore: Int) {
    InsightBlock(R.string.max13h_seasonal_rhythm, rhythm.explanationFr)
    InsightBlock(
        R.string.max13h_constancy,
        "$constancyScore/100 — ${GentleGoal.constancyLabelFr(constancyScore)}. " +
            "Un jour manqué fait baisser doucement, jamais retomber à zéro.",
    )
}

@Composable
fun LibraryBalanceBlock(balance: LibraryBalance) {
    InsightBlock(
        R.string.max13h_library_balance,
        "${balance.band.labelFr} (${balance.completionPercent} % terminés). ${balance.adviceFr}",
    )
}

@Composable
fun GenreConstellationBlock(constellation: GenreConstellation) {
    val pairs = constellation.pairs.joinToString(" · ") {
        "${it.labelFr} (${it.titles})"
    }
    InsightBlock(
        R.string.max13h_genre_constellation,
        listOf(constellation.explanationFr, pairs).filter { it.isNotBlank() }
            .joinToString("\n"),
    )
}

@Composable
fun SpacedResumeBlock(suggestions: List<SpacedResumeSuggestion>) {
    InsightBlock(
        R.string.max13h_spaced_resume,
        if (suggestions.isEmpty()) {
            "Aucune reprise en longue pause : rien à rembobiner."
        } else {
            suggestions.joinToString("\n") { "· ${it.title} — ${it.reasonFr}" }
        },
    )
}

@Composable
fun StorageForecastBlock(forecast: StorageForecast) {
    InsightBlock(
        R.string.max13h_storage_forecast,
        "${forecast.explanationFr} (${forecast.confidence.labelFr})",
    )
}

@Composable
fun DownloadHealthBlock(health: DownloadHealth) {
    InsightBlock(
        R.string.max13h_download_health,
        (listOf(health.summaryFr) + health.factorsFr).joinToString("\n"),
    )
}
