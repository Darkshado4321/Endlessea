package dev.endlesssea.app.ui.downloads

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsChipAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * §chantier-C — séries proposées à l'exclusion automatique : une
 * entrée par mediaId présent dans les téléchargements, triée par
 * titre. Logique pure, testée sans Android.
 */
internal object AutoExclusionLogic {
    fun seriesFrom(rows: List<DownloadRowUi>): List<Pair<String, String>> =
        rows.mapNotNull { row ->
            row.mediaId?.takeIf { it.isNotBlank() }?.let { it to row.seriesTitle }
        }.distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
}

/**
 * §es-113/114 (tranche 4) — carte « Automatique » de l'écran
 * téléchargements. Tout est opt-in et étiqueté honnêtement : Wi-Fi
 * seul par défaut, plafond par passe, fenêtre download-ahead,
 * suppression après visionnage avec délai et annulation visible.
 * L'opt-in par série se fait depuis l'en-tête de groupe du titre.
 */
@Composable
internal fun DownloadsAutoCard(
    autoCategories: Set<String>,
    wifiOnly: Boolean,
    cap: Int,
    aheadCount: Int,
    autoDelete: Boolean,
    autoDeleteDelayHours: Int,
    pendingAutoDelete: Map<String, Long>,
    rows: List<DownloadRowUi>,
    onCategory: (String, Boolean) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onCap: (Int) -> Unit,
    onAheadCount: (Int) -> Unit,
    onAutoDelete: (Boolean) -> Unit,
    onAutoDeleteDelayHours: (Int) -> Unit,
    onCancelAutoDelete: (String) -> Unit,
    onCheckNow: () -> Unit,
    backgroundPass: Boolean = false,
    onBackgroundPass: (Boolean) -> Unit = {},
    strictOffline: Boolean = false,
    onStrictOffline: (Boolean) -> Unit = {},
    // §chantier-C : seuil et exclusions existaient dans le moteur
    // (AutoDownloadRunner) sans aucun contrôle ; valeurs par défaut
    // = comportement d'avant pour les anciens appels.
    autoDeleteThresholdPct: Int = 90,
    onAutoDeleteThresholdPct: (Int) -> Unit = {},
    excludedSeries: Set<String> = emptySet(),
    onExcludedSeries: (String, Boolean) -> Unit = { _, _ -> },
) {
    var visibleExcludedSeries by remember(rows.size, excludedSeries.size) {
        mutableIntStateOf(8)
    }
    var visiblePendingDeletes by remember(pendingAutoDelete.size) {
        mutableIntStateOf(8)
    }
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        modifier = Modifier.fillMaxWidth().testTag("downloads_auto_card"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t("Téléchargement automatique"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                EsButton(
                    label = t("Vérifier maintenant"),
                    onClick = onCheckNow,
                    role = EsButtonRole.Ghost,
                    modifier = Modifier.testTag("downloads_auto_check"),
                )
            }
            Text(
                t("Séries en opt-in depuis leur en-tête de groupe, ou catégories entières ci-dessous. Nouveaux épisodes découverts aux sources existantes, passe bornée."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("ANIME", "FILMS", "SERIES", "OVA", "ONA").forEach { category ->
                    EsChipAction(
                        label = category,
                        selected = category in autoCategories,
                        onClick = { onCategory(category, category !in autoCategories) },
                        modifier = Modifier.testTag("downloads_auto_cat_$category"),
                    )
                }
            }
            AutoToggleRow(
                label = t("Wi-Fi non mesuré uniquement"),
                checked = wifiOnly,
                onChecked = onWifiOnly,
                testTag = "downloads_auto_wifi",
            )
            AutoChipsRow(
                label = t("Plafond par passe"),
                values = listOf(1, 2, 3, 5, 10),
                selected = cap,
                onSelect = onCap,
            )
            AutoChipsRow(
                label = t("Épisodes d'avance (download-ahead)"),
                values = listOf(0, 1, 2, 3, 5),
                selected = aheadCount,
                onSelect = onAheadCount,
            )
            AutoToggleRow(
                label = t("Passe en arrière-plan toutes les 6 h (découverte + file)"),
                checked = backgroundPass,
                onChecked = onBackgroundPass,
                testTag = "downloads_auto_background",
            )
            AutoToggleRow(
                label = t("Hors-ligne strict (requêtes locales uniquement)"),
                checked = strictOffline,
                onChecked = onStrictOffline,
                testTag = "downloads_strict_offline",
            )
            AutoToggleRow(
                label = t("Supprimer après visionnage") +
                    " (${t("seuil")} $autoDeleteThresholdPct %)",
                checked = autoDelete,
                onChecked = onAutoDelete,
                testTag = "downloads_auto_delete",
            )
            if (autoDelete) {
                AutoChipsRow(
                    label = t("Seuil de visionnage (%)"),
                    values = listOf(50, 70, 80, 90, 95, 100),
                    selected = autoDeleteThresholdPct,
                    onSelect = onAutoDeleteThresholdPct,
                )
                AutoChipsRow(
                    label = t("Délai après visionnage (heures)"),
                    values = listOf(0, 6, 24, 72, 168),
                    selected = autoDeleteDelayHours,
                    onSelect = onAutoDeleteDelayHours,
                )
            }
            // §chantier-C : exclusions par série. Le moteur les honorait
            // (catégorie en opt-in mais série exclue = jamais de passe),
            // sans moyen de les poser ni de les retirer.
            val excludableSeries = AutoExclusionLogic.seriesFrom(rows)
            if (autoCategories.isNotEmpty() || excludedSeries.isNotEmpty()) {
                Text(
                    t("Séries exclues de l'automatique"),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    t("Une série exclue n'est jamais téléchargée automatiquement, même si sa catégorie est activée."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (excludableSeries.isEmpty()) {
                    Text(
                        t("Aucune série téléchargée à exclure pour le moment."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                excludableSeries.take(visibleExcludedSeries).forEach { (mediaId, title) ->
                    AutoToggleRow(
                        label = title,
                        checked = mediaId in excludedSeries,
                        onChecked = { excluded ->
                            onExcludedSeries(mediaId, excluded)
                        },
                        testTag = "downloads_auto_exclude_$mediaId",
                    )
                }
                if (visibleExcludedSeries < excludableSeries.size) {
                    EsButton(
                        label = t("Afficher la suite") +
                            " (${excludableSeries.size - visibleExcludedSeries})",
                        onClick = {
                            visibleExcludedSeries =
                                (visibleExcludedSeries + 8).coerceAtMost(excludableSeries.size)
                        },
                        role = EsButtonRole.Ghost,
                        modifier = Modifier.fillMaxWidth()
                            .testTag("downloads_auto_exclusions_show_more"),
                    )
                }
            }
            pendingAutoDelete.entries.take(visiblePendingDeletes).forEach { (taskId, deadline) ->
                val title = rows.firstOrNull { it.id == taskId }?.title ?: taskId
                val whenText = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                    .format(Date(deadline))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        t("Suppression programmée") + " · $title · $whenText",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    EsButton(
                        label = t("Annuler"),
                        onClick = { onCancelAutoDelete(taskId) },
                        role = EsButtonRole.Ghost,
                        modifier = Modifier.testTag("downloads_auto_delete_cancel_$taskId"),
                    )
                }
            }
            if (visiblePendingDeletes < pendingAutoDelete.size) {
                EsButton(
                    label = t("Afficher la suite") +
                        " (${pendingAutoDelete.size - visiblePendingDeletes})",
                    onClick = {
                        visiblePendingDeletes =
                            (visiblePendingDeletes + 8).coerceAtMost(pendingAutoDelete.size)
                    },
                    role = EsButtonRole.Ghost,
                    modifier = Modifier.fillMaxWidth()
                        .testTag("downloads_auto_pending_show_more"),
                )
            }
        }
    }
}

@Composable
private fun AutoToggleRow(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked, modifier = Modifier.testTag(testTag))
    }
}

@Composable
private fun AutoChipsRow(
    label: String,
    values: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            values.forEach { value ->
                EsChipAction(
                    label = value.toString(),
                    selected = value == selected,
                    onClick = { onSelect(value) },
                )
            }
        }
    }
}
