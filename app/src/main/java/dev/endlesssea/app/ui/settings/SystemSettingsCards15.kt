package dev.endlesssea.app.ui.settings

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.appwidget.WidgetPrefs
import dev.endlesssea.app.appwidget.WidgetSnapshot
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.sys15.NotificationPolicy
import dev.endlesssea.app.sys15.NotificationSettingsStore

/**
 * §tranche15-E — réglages notifications générales et widgets, branchés
 * sur leurs magasins réels (aucun interrupteur décoratif) : horaire
 * calme, rappel avant sortie, regroupement, types d'événements ;
 * thème et lignes des widgets, appliqués immédiatement.
 */
@Composable
internal fun NotificationsSettingsCard() {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(NotificationSettingsStore.read(context)) }

    fun update(next: NotificationPolicy.Settings) {
        settings = next.sanitize()
        NotificationSettingsStore.write(context, settings)
        // Les alarmes de sortie suivent le nouveau rappel tout de suite.
        dev.endlesssea.app.airing.AiringAlerts.reschedule(context)
    }

    SettingsSectionTitle("Notifications")
    SettingsGlassCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                t(
                    "Locales uniquement, rien n'est envoyé. Le niveau de détail " +
                        "(titres ou générique) se règle par profil, dans Profils.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsSwitchRow(
            title = "Regrouper les sorties d'épisodes",
            subtitle = "Un résumé au lieu d'une notification par épisode",
            checked = settings.groupEpisodes,
            tag = "notif_group_switch",
            onCheckedChange = { update(settings.copy(groupEpisodes = it)) },
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Extensions mises à jour",
            subtitle = "Prévenir quand des extensions sont mises à jour en arrière-plan",
            checked = settings.notifyExtensions,
            tag = "notif_extensions_switch",
            onCheckedChange = { update(settings.copy(notifyExtensions = it)) },
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Sauvegarde automatique en échec",
            subtitle = "Prévenir si la sauvegarde périodique échoue",
            checked = settings.notifyBackupFailure,
            tag = "notif_backup_switch",
            onCheckedChange = { update(settings.copy(notifyBackupFailure = it)) },
        )
        SettingsDivider()
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(t("Rappel avant la sortie"), style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 15, 30, 60, 180).forEach { lead ->
                    FilterChip(
                        selected = settings.leadMinutes == lead,
                        onClick = { update(settings.copy(leadMinutes = lead)) },
                        label = {
                            Text(
                                if (lead == 0) t("À l'heure") else "$lead min",
                                maxLines = 1, softWrap = false,
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("notif_lead_$lead"),
                    )
                }
            }
            Text(t("Horaire calme (sans son ni vibration)"), style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val presets = listOf(
                    Triple(-1, -1, "Désactivé"),
                    Triple(22 * 60, 7 * 60, "22 h → 7 h"),
                    Triple(23 * 60, 8 * 60, "23 h → 8 h"),
                    Triple(13 * 60, 14 * 60, "13 h → 14 h"),
                )
                presets.forEach { (from, until, label) ->
                    FilterChip(
                        selected = settings.quietFromMinute == from &&
                            settings.quietUntilMinute == until,
                        onClick = {
                            update(
                                settings.copy(
                                    quietFromMinute = from,
                                    quietUntilMinute = until,
                                ),
                            )
                        },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("notif_quiet_$from"),
                    )
                }
            }
            // Aperçu honnête de l'effet, comme les autres variantes.
            Text(
                t("Aperçu") + " : " + when {
                    !settings.quietEnabled ->
                        t("notifications sonores à toute heure.")
                    else -> t("silencieuses pendant l'horaire calme, visibles au réveil.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun WidgetsSettingsCard() {
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(WidgetPrefs.read(context)) }

    fun update(next: WidgetPrefs.Settings) {
        prefs = next.sanitize()
        WidgetPrefs.write(context, prefs)
        WidgetSnapshot.requestUpdate(context)
    }

    SettingsSectionTitle("Widgets d'écran d'accueil")
    SettingsGlassCard {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                t(
                    "Reprendre, Nouveaux épisodes, Téléchargements et Raccourcis. " +
                        "Le profil protégé par code n'affiche aucun titre.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(t("Thème des widgets"), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    WidgetPrefs.Theme.DARK to "Sombre",
                    WidgetPrefs.Theme.LIGHT to "Clair",
                    WidgetPrefs.Theme.TRANSPARENT to "Transparent",
                ).forEach { (theme, label) ->
                    FilterChip(
                        selected = prefs.theme == theme,
                        onClick = { update(prefs.copy(theme = theme)) },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("widget_theme_${theme.name}"),
                    )
                }
            }
            Text(t("Lignes affichées au maximum"), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4, 5, 6).forEach { rows ->
                    FilterChip(
                        selected = prefs.maxRows == rows,
                        onClick = { update(prefs.copy(maxRows = rows)) },
                        label = { Text("$rows", maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("widget_rows_$rows"),
                    )
                }
            }
            Text(
                t("Aperçu") + " : " + t("fond") + " " + t(
                    when (prefs.theme) {
                        WidgetPrefs.Theme.DARK -> "sombre"
                        WidgetPrefs.Theme.LIGHT -> "clair"
                        WidgetPrefs.Theme.TRANSPARENT -> "transparent"
                    },
                ) + ", ${prefs.maxRows} " + t("lignes au plus, selon la taille du widget."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsSwitchRow(
            title = "Afficher l'heure de mise à jour",
            subtitle = "Dit si le contenu du widget est ancien",
            checked = prefs.showUpdatedAt,
            tag = "widget_updated_switch",
            onCheckedChange = { update(prefs.copy(showUpdatedAt = it)) },
        )
    }
}
