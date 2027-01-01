package dev.endlesssea.app.max13b

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.R
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §max13b — branchements UI opt-in (défaut : expérience inchangée).
 *
 * Chaque contrôle agit réellement sur la liste affichée par l'écran
 * hôte (facettes, regroupement, lettre) ou propose une action d'un tap
 * (requête comprise, secours). Aperçu intégré : le libellé dit ce qui
 * va changer et combien de fiches sont concernées, avant activation.
 * Préférences dans un fichier dédié, rien ne quitte l'appareil.
 */
object Max13bPrefs {
    private const val FILE = "es_max13b"
    fun clusterEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean("cluster_duplicates", false)
    fun setClusterEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean("cluster_duplicates", value).apply()
    }
    fun healthEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean("library_health", false)
    fun setHealthEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean("library_health", value).apply()
    }
}

/** Proposition « requête comprise » : jamais appliquée sans tap. */
@Composable
fun UnderstoodQueryChip(
    understood: SearchBrain.UnderstoodQuery,
    onApply: (SearchBrain.UnderstoodQuery) -> Unit,
) {
    if (!understood.worthProposing) return
    SuggestionChip(
        onClick = { onApply(understood) },
        label = {
            Text(
                stringResource(R.string.max13b_understood, understood.cleaned) +
                    if (understood.summaryFr.isNotBlank()) " · ${t(understood.summaryFr)}" else "",
                maxLines = 1,
            )
        },
        modifier = Modifier.padding(vertical = 4.dp).testTag("max13b_understood_chip"),
    )
}

/** Secours zéro-résultat : corrections locales et relaxations, d'un tap. */
@Composable
fun ZeroResultRescue(
    rescues: List<SearchBrain.Rescue>,
    onPick: (String) -> Unit,
) {
    if (rescues.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("max13b_rescue"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.max13b_rescue_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rescues.forEach { rescue ->
                SuggestionChip(
                    onClick = { onPick(rescue.query) },
                    label = { Text(t(rescue.labelFr), maxLines = 1) },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("max13b_rescue_${rescue.kind.name}"),
                )
            }
        }
    }
}

/**
 * Barre de raffinement : regroupement des doublons (opt-in persisté,
 * aperçu du nombre de fiches fusionnées) + facettes à compteurs exacts
 * appliquées localement, sans relancer les sources.
 */
@Composable
fun ResultRefineBar(
    items: List<SearchItemUi>,
    selection: ResultRefine.Selection,
    onSelectionChange: (ResultRefine.Selection) -> Unit,
    clusterOn: Boolean,
    onClusterChange: (Boolean) -> Unit,
) {
    if (items.size < 4) return
    val facets = remember(items) { ResultRefine.facets(items) }
    val hidden = remember(items) { ResultRefine.hiddenByClustering(items) }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("max13b_refine_bar"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hidden > 0) {
                FilterChip(
                    selected = clusterOn,
                    onClick = { onClusterChange(!clusterOn) },
                    label = {
                        Text(
                            stringResource(R.string.max13b_cluster, hidden),
                            maxLines = 1, softWrap = false,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("max13b_cluster_chip"),
                )
            }
            facets.forEach { facet ->
                FilterChip(
                    selected = facet.key in selection.keys,
                    onClick = { onSelectionChange(selection.toggle(facet)) },
                    label = {
                        Text(
                            "${t(facet.labelFr)} · ${facet.count}",
                            maxLines = 1, softWrap = false,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                        .testTag("max13b_facet_${facet.key}"),
                )
            }
            if (!selection.isEmpty) {
                TextButton(
                    onClick = { onSelectionChange(ResultRefine.Selection()) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("max13b_facet_clear"),
                ) { Text(stringResource(R.string.max13b_clear_filters)) }
            }
        }
        if (clusterOn && hidden > 0) {
            Text(
                stringResource(R.string.max13b_cluster_preview),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Index A-Z de la bibliothèque : lettres présentes, compteurs exacts. */
@Composable
fun LibraryLetterRail(
    items: List<SearchItemUi>,
    selected: Char?,
    onSelect: (Char?) -> Unit,
) {
    val buckets = remember(items) { LibraryBrain.letterIndex(items) }
    if (buckets.size < 4) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("max13b_letter_rail"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.max13b_all_letters), maxLines = 1) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("max13b_letter_all"),
        )
        buckets.forEach { bucket ->
            FilterChip(
                selected = selected == bucket.letter,
                onClick = { onSelect(if (selected == bucket.letter) null else bucket.letter) },
                label = { Text("${bucket.letter} · ${bucket.count}", maxLines = 1) },
                modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("max13b_letter_${bucket.letter}"),
            )
        }
    }
}

/**
 * Carte « bibliothèque en forme » : opt-in persisté, aperçu avant
 * activation, audit expliqué, aucune action automatique.
 */
@Composable
fun LibraryHealthCard(
    items: List<SearchItemUi>,
    lastWatchedById: Map<String, Long>,
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(Max13bPrefs.healthEnabled(context)) }
    if (items.isEmpty()) return
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("max13b_health_card"),
        cornerRadius = 20.dp,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 14.dp, vertical = 10.dp,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.max13b_health_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = enabled,
                    onClick = {
                        enabled = !enabled
                        Max13bPrefs.setHealthEnabled(context, enabled)
                    },
                    label = {
                        Text(
                            stringResource(
                                if (enabled) R.string.max13b_hide else R.string.max13b_show,
                            ),
                            maxLines = 1,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("max13b_health_toggle"),
                )
            }
            if (!enabled) {
                // Aperçu honnête de ce que l'activation affichera.
                Text(
                    stringResource(R.string.max13b_health_preview, items.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val report = remember(items, lastWatchedById) {
                    LibraryBrain.health(items, lastWatchedById, System.currentTimeMillis())
                }
                val balance = remember(items) { LibraryBrain.balance(items) }
                Text(
                    t(report.summaryFr),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (balance.summaryFr.isNotBlank()) {
                    Text(
                        t(balance.summaryFr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                report.issues.forEach { issue ->
                    Text(
                        "• ${t(issue.labelFr)} : ${issue.count}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        t(issue.hintFr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
    }
}
