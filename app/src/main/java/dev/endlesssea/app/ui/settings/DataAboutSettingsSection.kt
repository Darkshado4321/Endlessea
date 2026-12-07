package dev.endlesssea.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.core.diag.EsLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DataAndSecuritySettingsContent(
    viewModel: SettingsViewModel,
    onEditLock: () -> Unit,
    onConfirmReset: () -> Unit,
    onConfirmCache: () -> Unit,
    onConfirmParts: () -> Unit,
) {
    val blockCapture by viewModel.blockCapture.collectAsState()
    val showNsfw by viewModel.showNsfw.collectAsState()
    val analyticsSummary by viewModel.analyticsSummary.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsSectionTitle("Confidentialité & sécurité")
        SettingsGlassCard {
            SettingsActionRow(
                title = "Code de l'application",
                subtitle = "Optionnel (4+ caractères) pour verrouiller l'ouverture de l'application",
                tag = "settings_applock_row",
                onClick = onEditLock,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Bloquer les captures d'écran",
                subtitle = "Masque l'application dans les aperçus récents et bloque les captures.",
                checked = blockCapture,
                onCheckedChange = viewModel::setBlockCapture,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Afficher les sources et résultats 18+",
                subtitle = "Désactivé, les extensions marquées 18+ et résultats adultes sont masqués.",
                checked = showNsfw,
                onCheckedChange = viewModel::setShowNsfw,
            )
        }

        SettingsSectionTitle("Analytique des extensions (Opt-In strict)")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Statistiques anonymisées d'extensions",
                subtitle = "Désactivé par défaut. Mesure installations et usages (recherche, catalogue, extraction) sans URL, requête, titre, AdID ni donnée personnelle.",
                checked = analyticsSummary.optInEnabled,
                tag = "analytics_opt_in_switch",
                onCheckedChange = viewModel::setAnalyticsOptIn,
            )
            val hasData = analyticsSummary.totalAttempts > 0 || analyticsSummary.usageStats.totalUsageCalls > 0
            if (analyticsSummary.optInEnabled || hasData) {
                SettingsDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!hasData) {
                        Text(
                            t("Aucune statistique enregistrée pour le moment."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (analyticsSummary.totalAttempts > 0) {
                            val rateText = String.format(Locale.US, "%.1f %%", analyticsSummary.successRatePercent)
                            Text(
                                "Installations : $rateText (${analyticsSummary.successCount}/${analyticsSummary.totalAttempts}) · Moy. ${analyticsSummary.averageDurationMs} ms",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        val u = analyticsSummary.usageStats
                        if (u.totalUsageCalls > 0) {
                            Text(
                                "Usage : ${u.totalUsageCalls} appels (Rech. ${u.searchCalls} · Cat. ${u.catalogCalls} · Extr. ${u.extractionCalls}) · Moy. ${u.averageUsageDurationMs} ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            u.topUsedExtensions.take(3).forEach { extStat ->
                                val okRate = String.format(Locale.US, "%.0f %%", extStat.successRatePercent)
                                Text(
                                    "• ${extStat.extensionKey} : ${extStat.calls} appel(s), $okRate (${extStat.averageDurationMs} ms)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (analyticsSummary.perSource.isNotEmpty()) {
                            val bySource = analyticsSummary.perSource.entries.joinToString(" · ") { (src, st) ->
                                "${src.label}: ${st.successes}/${st.attempts}"
                            }
                            Text(
                                bySource,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (analyticsSummary.errorCounts.isNotEmpty()) {
                            analyticsSummary.errorCounts.entries.take(3).forEach { (cat, count) ->
                                Text(
                                    "${cat.label} ($count) — ${cat.advice}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    val json = viewModel.exportExtensionAnalyticsJson()
                                    clipboard.setText(AnnotatedString(json))
                                    viewModel.toastState("Rapport anonymisé copié")
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(t("Copier JSON")) }
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, viewModel.exportExtensionAnalyticsJson())
                                        }
                                        context.startActivity(Intent.createChooser(send, "Exporter les statistiques"))
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(t("Exporter")) }
                            TextButton(
                                onClick = viewModel::purgeExtensionAnalytics,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text(t("Effacer"), color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }

        SettingsSectionTitle("Entretien & réinitialisation")
        SettingsGlassCard {
            SettingsActionRow(
                title = "Vider les caches",
                subtitle = "Images, sous-titres, pages web et cache Megaskip. Les vidéos téléchargées restent.",
                tag = "settings_clear_cache_row",
                onClick = onConfirmCache,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Supprimer les téléchargements incomplets",
                subtitle = "Seuls les fichiers .part sont retirés. Un téléchargement terminé n'est pas touché.",
                onClick = onConfirmParts,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Revenir aux paramètres par défaut",
                subtitle = "Apparence, lecteur et téléchargements remis à zéro (bibliothèque et comptes conservés).",
                tag = "settings_reset_defaults_row",
                onClick = onConfirmReset,
            )
        }
    }
}

@Composable
internal fun AboutSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var journalOpen by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsSectionTitle("Mises à jour de l'application")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Mise à jour automatique",
                subtitle = "Avertir à l'ouverture quand une nouvelle version est publiée",
                checked = state.updateAutoCheck,
                onCheckedChange = viewModel::setUpdateAutoCheck,
            )
            SettingsDivider()
            SettingsActionRow(
                title = if (state.updateChecking) "Vérification en cours…" else "Vérifier maintenant",
                subtitle = "Dernière release publiée sur GitHub (installée : v${BuildConfig.VERSION_NAME})",
                tag = "settings_check_update_row",
                onClick = { if (!state.updateChecking) viewModel.checkForUpdate() },
            )
        }

        SettingsSectionTitle("Diagnostic & projet")
        SettingsGlassCard {
            SettingsActionRow(
                title = "Journal d'erreurs",
                subtitle = "Consulter, copier ou exporter les logs techniques",
                tag = "settings_open_journal_row",
                onClick = { journalOpen = true },
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Endless Sea v${BuildConfig.VERSION_NAME}",
                subtitle = "Édition v2 · Cette application n'héberge aucun site. Chacun est responsable des contenus ouverts.",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/j97970293-lang/endlesssea"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Voir les extensions sur GitHub",
                subtitle = "Dépôt de démonstration et spécifications des sources",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/j97970293-lang/endlesssea/tree/main/demo-repo"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
    }

    if (journalOpen) {
        var diagTick by remember { mutableIntStateOf(0) }
        val entries = remember(diagTick) { EsLog.entries() }
        AlertDialog(
            onDismissRequest = { journalOpen = false },
            confirmButton = { TextButton(onClick = { journalOpen = false }) { Text(t("Fermer")) } },
            title = { Text(t("Journal")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { diagTick++ }) { Text(t("Rafraîchir")) }
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(EsLog.export()))
                                viewModel.toastState("Journal copié")
                            },
                            enabled = entries.isNotEmpty(),
                        ) { Text(t("Copier")) }
                        TextButton(
                            onClick = {
                                runCatching {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, EsLog.export())
                                    }
                                    context.startActivity(Intent.createChooser(send, "Exporter le journal"))
                                }
                            },
                            enabled = entries.isNotEmpty(),
                        ) { Text(t("Exporter")) }
                        TextButton(
                            onClick = { EsLog.clear(); diagTick++ },
                            enabled = entries.isNotEmpty(),
                        ) { Text(t("Effacer"), color = MaterialTheme.colorScheme.error) }
                    }
                    if (entries.isEmpty()) {
                        Text(t("Aucune erreur enregistrée depuis le lancement"), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text("${entries.size}", style = MaterialTheme.typography.labelMedium)
                        entries.take(80).forEach { entry ->
                            Text(
                                "[${entry.category}] ${entry.message}",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                    }
                }
            },
        )
    }
}
