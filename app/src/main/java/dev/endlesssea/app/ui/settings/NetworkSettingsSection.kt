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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.di.NetworkShareConfig
import dev.endlesssea.app.i18n.t
import java.util.UUID

@Composable
internal fun NetworkAndSharesSettingsSection(viewModel: SettingsViewModel) {
    val net = viewModel.net
    val captchaAutoOpen by viewModel.captchaAutoOpen.collectAsState()
    val allowMobile by viewModel.allowMobileData.collectAsState()
    val torrentMobile by net.torrentMobileData.collectAsState()
    val minBattery by net.downloadMinBattery.collectAsState()
    val requireCharging by net.downloadRequireCharging.collectAsState()
    val requireBatteryNotLow by net.downloadRequireBatteryNotLow.collectAsState()
    val requireStorageNotLow by net.downloadRequireStorageNotLow.collectAsState()
    val powerProfile by net.downloadPowerProfile.collectAsState()
    val scheduleEnabled by net.downloadScheduleEnabled.collectAsState()
    val startHour by net.downloadScheduleStartHour.collectAsState()
    val endHour by net.downloadScheduleEndHour.collectAsState()
    val autoDeleteWatched by net.autoDeleteWatchedDownloads.collectAsState()
    val preNextCount by net.preDownloadNextCount.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    fun syncWorkManager() {
        viewModel.refreshDownloadWorkConstraints()
    }

    val torrUrl by net.torrServerUrl.collectAsState()
    val dhtOn by net.dhtEnabled.collectAsState()
    val pexOn by net.pexEnabled.collectAsState()

    val customUa by net.customUserAgent.collectAsState()
    val proxyType by net.proxyType.collectAsState()
    val proxyHost by net.proxyHost.collectAsState()
    val proxyPort by net.proxyPort.collectAsState()
    val proxyUser by net.proxyUser.collectAsState()

    val shares by net.networkShares.collectAsState()
    val jellyUrl by net.jellyfinUrl.collectAsState()
    val jellyKey by net.jellyfinApiKey.collectAsState()
    val seerrUrl by net.seerrUrl.collectAsState()
    val navidromeUrl by net.navidromeUrl.collectAsState()
    val audiobookshelfUrl by net.audiobookshelfUrl.collectAsState()
    val syncplayServer by net.syncplayServer.collectAsState()

    var showShareDialog by remember { mutableStateOf(false) }

    val activeProfileLabel = dev.endlesssea.downloader.DownloadPowerProfile.entries
        .firstOrNull { it.id == powerProfile }?.label ?: powerProfile
    val wmSummary = buildString {
        append(activeProfileLabel)
        if (scheduleEnabled) append(" · ${startHour}h–${endHour}h")
        if (preNextCount > 0) append(" · +$preNextCount suiv.")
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
            SettingsDivider()
            Text("Pré-télécharger les épisodes suivants : $preNextCount", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..5).forEach { count ->
                    FilterChip(
                        selected = preNextCount == count,
                        onClick = { net.setPreDownloadNextCount(count) },
                        label = { Text(if (count == 0) t("Aucun") else "+$count", maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            title = "Supprimer automatiquement après visionnage",
            subtitle = "Libère l'espace disque dès qu'un épisode téléchargé est terminé",
            checked = autoDeleteWatched,
            onCheckedChange = net::setAutoDeleteWatchedDownloads,
        )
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
        if (torrUrl.isNotBlank()) append(" · TorrServer actif")
        if (customUa.isNotBlank()) append(" · User-Agent personnalisé")
    }
    SettingsExpandableCard(
        title = "TorrServer, DHT & Proxy / User-Agent",
        subtitle = torrSummary,
        tag = "settings_net_proxy_card",
        initiallyExpanded = torrUrl.isNotBlank() || proxyType != "none",
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = torrUrl,
                onValueChange = net::setTorrServerUrl,
                label = { Text("URL TorrServer (ex: http://127.0.0.1:8090)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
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
            }
        }
    }

    val configuredServers = listOf(jellyUrl, seerrUrl, navidromeUrl, audiobookshelfUrl, syncplayServer).count { it.isNotBlank() }
    SettingsExpandableCard(
        title = "Partages réseau & serveurs médias",
        subtitle = "${shares.size} partage(s) · $configuredServers serveur(s) configuré(s)",
        tag = "settings_net_shares_card",
        initiallyExpanded = shares.isNotEmpty() || configuredServers > 0,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shares.isEmpty()) {
                Text(t("Aucun partage réseau configuré."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                shares.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${s.protocol} · ${s.label.ifBlank { s.host }}", style = MaterialTheme.typography.bodyMedium)
                            Text("${s.host}:${s.port}${s.path}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { net.removeShare(s.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = t("Supprimer"), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            OutlinedButton(onClick = { showShareDialog = true }, modifier = Modifier.testTag("net_add_share_button")) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(6.dp))
                Text(t("Ajouter un partage SMB / WebDAV / FTP"))
            }
            SettingsDivider()
            OutlinedTextField(value = jellyUrl, onValueChange = net::setJellyfinUrl, label = { Text("Jellyfin / Emby URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (jellyUrl.isNotBlank()) {
                OutlinedTextField(value = jellyKey, onValueChange = net::setJellyfinApiKey, label = { Text("Jellyfin API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(value = seerrUrl, onValueChange = net::setSeerrUrl, label = { Text("Overseerr / Jellyseerr URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = navidromeUrl, onValueChange = net::setNavidromeUrl, label = { Text("Navidrome (Subsonic) URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = audiobookshelfUrl, onValueChange = net::setAudiobookshelfUrl, label = { Text("Audiobookshelf URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = syncplayServer, onValueChange = net::setSyncplayServer, label = { Text("Syncplay serveur (hôte:port)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }

    if (showShareDialog) {
        AddNetworkShareDialog(
            onAdd = { net.addShare(it); showShareDialog = false },
            onDismiss = { showShareDialog = false },
        )
    }
}

@Composable
private fun AddNetworkShareDialog(
    onAdd: (NetworkShareConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var proto by remember { mutableStateOf("SMB") }
    var label by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("445") }
    var username by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("/") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Nouveau partage réseau")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SMB" to "445", "WebDAV" to "443", "FTP" to "21", "SFTP" to "22").forEach { (p, defPort) ->
                        FilterChip(
                            selected = proto == p,
                            onClick = { proto = p; portText = defPort },
                            label = { Text(p, maxLines = 1, softWrap = false) },
                        )
                    }
                }
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text(t("Nom (ex: NAS Salon)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(t("Hôte ou IP")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = portText, onValueChange = { portText = it }, label = { Text(t("Port")) }, singleLine = true, modifier = Modifier.weight(0.45f))
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(t("Utilisateur")) }, singleLine = true, modifier = Modifier.weight(0.55f))
                }
                OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text(t("Chemin / Dossier")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = host.isNotBlank(),
                onClick = {
                    onAdd(
                        NetworkShareConfig(
                            id = UUID.randomUUID().toString(),
                            protocol = proto,
                            label = label.trim().ifBlank { host.trim() },
                            host = host.trim(),
                            port = portText.toIntOrNull() ?: 445,
                            username = username.trim(),
                            path = path.trim().ifBlank { "/" },
                        ),
                    )
                },
            ) { Text(t("Ajouter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Annuler")) } },
    )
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
    val muted by viewModel.captchaMutedHosts.collectAsState()
    var saisie by remember { mutableStateOf("") }
    val liste = dev.endlesssea.app.captcha.CaptchaMuteList.sorted(muted)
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
            liste.forEach { host ->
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
