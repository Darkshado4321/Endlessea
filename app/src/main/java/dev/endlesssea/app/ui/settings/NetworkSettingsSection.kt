package dev.endlesssea.app.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

@Composable
internal fun NetworkAndSharesSettingsSection(viewModel: SettingsViewModel) {
    val net = viewModel.net
    val captchaAutoOpen by viewModel.captchaAutoOpen.collectAsStateWithLifecycle()
    val allowMobile by viewModel.allowMobileData.collectAsStateWithLifecycle()
    val torrentMobile by net.torrentMobileData.collectAsStateWithLifecycle()
    val minBattery by net.downloadMinBattery.collectAsStateWithLifecycle()
    val requireCharging by net.downloadRequireCharging.collectAsStateWithLifecycle()
    val requireBatteryNotLow by net.downloadRequireBatteryNotLow.collectAsStateWithLifecycle()
    val requireStorageNotLow by net.downloadRequireStorageNotLow.collectAsStateWithLifecycle()
    val powerProfile by net.downloadPowerProfile.collectAsStateWithLifecycle()
    val scheduleEnabled by net.downloadScheduleEnabled.collectAsStateWithLifecycle()
    val startHour by net.downloadScheduleStartHour.collectAsStateWithLifecycle()
    val endHour by net.downloadScheduleEndHour.collectAsStateWithLifecycle()

    fun syncWorkManager() {
        viewModel.refreshDownloadWorkConstraints()
    }

    val dhtOn by net.dhtEnabled.collectAsStateWithLifecycle()
    val pexOn by net.pexEnabled.collectAsStateWithLifecycle()

    val customUa by net.customUserAgent.collectAsStateWithLifecycle()
    val proxyType by net.proxyType.collectAsStateWithLifecycle()
    val proxyHost by net.proxyHost.collectAsStateWithLifecycle()
    val proxyPort by net.proxyPort.collectAsStateWithLifecycle()
    val proxyUser by net.proxyUser.collectAsStateWithLifecycle()
    val proxyPassword by net.proxyPassword.collectAsStateWithLifecycle()

    val activeProfileLabel = dev.endlesssea.downloader.DownloadPowerProfile.entries
        .firstOrNull { it.id == powerProfile }?.label ?: powerProfile
    val wmSummary = buildString {
        append(activeProfileLabel)
        if (scheduleEnabled) append(" · ${startHour}h–${endHour}h")
    }
    SettingsExpandableCard(
        title = "Batterie, WorkManager & planification",
        subtitle = wmSummary,
        tag = "settings_net_workmanager_card",
        initiallyExpanded = true,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Profil d'énergie WorkManager"), style = MaterialTheme.typography.titleSmall)
            Text(
                t("Ajuste automatiquement les contraintes système (charge, batterie, Wi-Fi, stockage) pour préserver la batterie."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    dev.endlesssea.downloader.DownloadPowerProfile.BATTERY_SAVER,
                    dev.endlesssea.downloader.DownloadPowerProfile.BALANCED,
                    dev.endlesssea.downloader.DownloadPowerProfile.PERFORMANCE,
                ).forEach { profile ->
                    FilterChip(
                        selected = powerProfile == profile.id,
                        onClick = {
                            net.setDownloadPowerProfile(profile.id)
                            if (profile == dev.endlesssea.downloader.DownloadPowerProfile.PERFORMANCE) {
                                viewModel.setAllowMobileData(true)
                                viewModel.setWifiOnly(false)
                            } else {
                                viewModel.setWifiOnly(true)
                                viewModel.setAllowMobileData(false)
                            }
                            syncWorkManager()
                        },
                        modifier = Modifier.testTag("dl_power_profile_${profile.id}"),
                        label = { Text(t(profile.label), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Ouvrir automatiquement les vérifications anti-robot",
            subtitle = if (captchaAutoOpen) {
                "Une page de vérification s'ouvre dès qu'un site la réclame"
            } else {
                "Les vérifications sont ignorées : la source échoue au lieu d'ouvrir une page"
            },
            checked = captchaAutoOpen,
            tag = "net_captcha_auto_open_switch",
            onCheckedChange = viewModel::setCaptchaAutoOpen,
        )
        SettingsDivider()
        CaptchaMutedHostsRow(viewModel)
        SettingsDivider()
        SettingsActionRow(
            title = "Résoudre le dernier captcha manuellement",
            subtitle = if (dev.endlesssea.app.CaptchaCoordinator.hasPendingManualChallenge()) {
                "Ouvre immédiatement la page de vérification du dernier site bloqué"
            } else {
                "Disponible dès qu'une source rencontre une vérification anti-robot"
            },
            tag = "net_captcha_manual_button",
            onClick = { dev.endlesssea.app.CaptchaCoordinator.openLastChallengeManually() },
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Autoriser les torrents sur données mobiles",
            subtitle = if (allowMobile) "Attention : le pair-à-pair peut consommer rapidement votre forfait" else "Bloqué tant que le mode Wi-Fi strict est actif",
            checked = torrentMobile,
            enabled = allowMobile,
            tag = "net_torrent_mobile_switch",
            onCheckedChange = net::setTorrentMobileData,
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Uniquement pendant la charge (requiresCharging)",
            subtitle = "WorkManager suspend les tâches hors secteur et reprend au branchement",
            checked = requireCharging,
            tag = "dl_require_charging_switch",
            onCheckedChange = { net.setDownloadRequireCharging(it); syncWorkManager() },
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Suspendre si batterie faible (requiresBatteryNotLow)",
            subtitle = "Évite de solliciter la batterie lorsque Android signale un niveau critique",
            checked = requireBatteryNotLow,
            tag = "dl_require_battery_not_low_switch",
            onCheckedChange = { net.setDownloadRequireBatteryNotLow(it); syncWorkManager() },
        )
        SettingsDivider()
        SettingsSwitchRow(
            title = "Exiger un stockage suffisant (requiresStorageNotLow)",
            subtitle = "Met la file en attente si l'espace libre devient faible",
            checked = requireStorageNotLow,
            tag = "dl_require_storage_not_low_switch",
            onCheckedChange = { net.setDownloadRequireStorageNotLow(it); syncWorkManager() },
        )
        SettingsDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Batterie minimale : $minBattery %", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = minBattery.toFloat(),
                onValueChange = { net.setDownloadMinBattery(it.toInt()); syncWorkManager() },
                valueRange = 0f..60f,
            )
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Planifier une fenêtre horaire",
            subtitle = if (scheduleEnabled) "Active de ${startHour}h à ${endHour}h" else "Téléchargement autorisé à toute heure",
            checked = scheduleEnabled,
            tag = "dl_schedule_enabled_switch",
            onCheckedChange = { net.setDownloadScheduleEnabled(it); syncWorkManager() },
        )
        if (scheduleEnabled) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text("Début : ${startHour}h · Fin : ${endHour}h", style = MaterialTheme.typography.labelMedium)
                Slider(value = startHour.toFloat(), onValueChange = { net.setDownloadScheduleStartHour(it.toInt()); syncWorkManager() }, valueRange = 0f..23f)
                Slider(value = endHour.toFloat(), onValueChange = { net.setDownloadScheduleEndHour(it.toInt()); syncWorkManager() }, valueRange = 0f..23f)
            }
        }
    }

    val torrSummary = buildString {
        append("Proxy : ${if (proxyType == "none") "Aucun" else proxyType.uppercase()}")
        if (customUa.isNotBlank()) append(" · User-Agent personnalisé")
    }
    // §fantomes (tranche 1) : l'URL TorrServer, les partages
    // SMB/WebDAV/FTP/SFTP et les serveurs Jellyfin/Emby, Seerr, Navidrome,
    // Audiobookshelf et Syncplay ont ete retires de cet ecran : aucun client
    // ne lisait ces valeurs, l'UI promettait des fonctions absentes. Les
    // valeurs deja saisies restent stockees telles quelles dans
    // NetworkDownloadPrefs (compatibilite donnees 2.0.29, aucun reglage
    // perdu) et pourront etre reprises le jour ou ces clients existeront.
    // DHT et PEX, eux, sont desormais reellement branches sur
    // TorrentSession via TorrentPeerDiscovery (voir NetworkDownloadPrefs).
    SettingsExpandableCard(
        title = "Torrents (DHT / PEX), Proxy & User-Agent",
        subtitle = torrSummary,
        tag = "settings_net_proxy_card",
        initiallyExpanded = proxyType != "none",
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dhtOn, onClick = { net.setDhtEnabled(!dhtOn) }, label = { Text("DHT", maxLines = 1, softWrap = false) })
                FilterChip(selected = pexOn, onClick = { net.setPexEnabled(!pexOn) }, label = { Text("PEX", maxLines = 1, softWrap = false) })
            }
            SettingsDivider()
            OutlinedTextField(
                value = customUa,
                onValueChange = net::setCustomUserAgent,
                label = { Text(t("User-Agent HTTP personnalisé")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("net_custom_ua_input"),
            )
            Text(t("Proxy réseau"), style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("none" to "Aucun", "http" to "HTTP", "socks" to "SOCKS5").forEach { (id, label) ->
                    FilterChip(selected = proxyType == id, onClick = { net.setProxyType(id) }, label = { Text(t(label), maxLines = 1, softWrap = false) })
                }
            }
            if (proxyType != "none") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = proxyHost,
                        onValueChange = net::setProxyHost,
                        label = { Text(t("Hôte")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = proxyPort.toString(),
                        onValueChange = { raw -> raw.toIntOrNull()?.let(net::setProxyPort) },
                        label = { Text(t("Port")) },
                        singleLine = true,
                        modifier = Modifier.weight(0.5f),
                    )
                }
                OutlinedTextField(
                    value = proxyUser,
                    onValueChange = net::setProxyUser,
                    label = { Text(t("Utilisateur (facultatif)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // §chantier-C : authentification HTTP enfin complète ;
                // SOCKS sans authentification, dit honnêtement.
                if (proxyType == "http") {
                    OutlinedTextField(
                        value = proxyPassword,
                        onValueChange = net::setProxyPassword,
                        label = { Text(t("Mot de passe (facultatif, chiffré)")) },
                        singleLine = true,
                        visualTransformation =
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                            .testTag("net_proxy_password_input"),
                    )
                } else {
                    Text(
                        t("SOCKS5 est utilisé sans authentification : l'utilisateur ci-dessus n'est pas envoyé."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * §captcha — sites mis en sourdine.
 *
 * Cet écran existe parce que la règle correspondante était inatteignable :
 * `CaptchaPolicy` donne la priorité absolue à la sourdine par site et
 * `CaptchaCoordinator` consultait bien `mutedSources`, mais rien n'écrivait
 * jamais dans ce champ. La politique avait donc une branche morte, et un
 * utilisateur harcelé par un site n'avait aucun moyen de le faire taire.
 */
@Composable
private fun CaptchaMutedHostsRow(viewModel: SettingsViewModel) {
    val muted by viewModel.captchaMutedHosts.collectAsStateWithLifecycle()
    var saisie by remember { mutableStateOf("") }
    val liste = dev.endlesssea.app.captcha.CaptchaMuteList.sorted(muted)
    var visibleMutedHosts by remember(liste.size, liste.firstOrNull()) {
        mutableStateOf(minOf(8, liste.size))
    }
    // On prévient avant d'ajouter plutôt qu'après : un hôte refusé en
    // silence laisserait croire que la mise en sourdine est active.
    val normalisee = dev.endlesssea.app.captcha.CaptchaMuteList.normalizeHost(saisie)
    val saisieInvalide = saisie.isNotBlank() && normalisee == null

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Sites en sourdine", style = MaterialTheme.typography.bodyLarge)
        Text(
            "Ces sites ne déclencheront plus aucune vérification : ni page, " +
                "ni notification. Leurs chargements échoueront simplement.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (liste.isEmpty()) {
            Text(
                "Aucun site en sourdine.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            liste.take(visibleMutedHosts).forEach { host ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(host, style = MaterialTheme.typography.bodyMedium)
                    IconButton(
                        onClick = { viewModel.unmuteCaptchaHost(host) },
                        modifier = Modifier.testTag("captcha_unmute_$host"),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Réactiver $host")
                    }
                }
            }
            if (visibleMutedHosts < liste.size) {
                TextButton(
                    onClick = {
                        visibleMutedHosts =
                            (visibleMutedHosts + 8).coerceAtMost(liste.size)
                    },
                    modifier = Modifier.fillMaxWidth()
                        .testTag("captcha_muted_hosts_show_more"),
                ) {
                    Text(t("Afficher la suite") + " (${liste.size - visibleMutedHosts})")
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = saisie,
                onValueChange = { saisie = it },
                singleLine = true,
                isError = saisieInvalide,
                label = { Text("Adresse du site") },
                placeholder = { Text("exemple.com") },
                supportingText = if (saisieInvalide) {
                    { Text("Adresse illisible : indiquez un nom de domaine, par exemple exemple.com") }
                } else {
                    null
                },
                modifier = Modifier.weight(1f).testTag("captcha_mute_field"),
            )
            Button(
                onClick = {
                    viewModel.muteCaptchaHost(saisie)
                    saisie = ""
                },
                enabled = normalisee != null,
                modifier = Modifier.testTag("captcha_mute_add"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Ajouter")
            }
        }
    }
}
