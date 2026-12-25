package dev.endlesssea.app.ui.settings

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t

internal fun downloadsSettingsPartForHighlight(tag: String?): String = when {
    tag == null -> "method"
    "storage" in tag || "connections" in tag || "wifi" in tag || "mobile_data" in tag || "data_saver" in tag || "battery_opt" in tag -> "storage"
    "speed" in tag || "clean" in tag -> "automation"
    else -> "network"
}

internal fun librarySettingsPartForHighlight(tag: String?): String = when {
    tag == null -> "activity"
    "history" in tag || "stats" in tag || "genre" in tag -> "activity"
    "merge_local" in tag || "local_history" in tag || "hidden_files" in tag || "resume" in tag -> "local"
    "profile" in tag -> "profiles"
    else -> "services"
}

@Composable
internal fun DownloadsSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onPickStorage: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenPersonalServer: () -> Unit = {},
) {
    val batteryOpt by viewModel.batteryOptimization.collectAsStateWithLifecycle()
    val allowMobile by viewModel.allowMobileData.collectAsStateWithLifecycle()
    val speedLimit by viewModel.downloadSpeedLimitKb.collectAsStateWithLifecycle()
    val autoCleanDays by viewModel.downloadAutoCleanDays.collectAsStateWithLifecycle()
    val customDns by viewModel.customDohUrl.collectAsStateWithLifecycle()
    val highlightedSetting = LocalSettingsHighlight.current
    var downloadsPart by remember {
        mutableStateOf(downloadsSettingsPartForHighlight(highlightedSetting))
    }
    LaunchedEffect(highlightedSetting) {
        highlightedSetting?.let { downloadsPart = downloadsSettingsPartForHighlight(it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "method" to "Méthode",
                "storage" to "Stockage",
                "automation" to "Débit & entretien",
                "network" to "Réseau",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = downloadsPart == id,
                    onClick = { downloadsPart = id },
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("downloads_settings_part_$id"),
                )
            }
        }

        if (downloadsPart == "method") {
        // §tranche14-O : méthode de téléchargement par défaut, branchée
        // sur le même store que les feuilles de choix.
        SettingsSectionTitle("Méthode de téléchargement")
        SettingsGlassCard {
            val methodContext = androidx.compose.ui.platform.LocalContext.current
            var methodPref by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(
                    dev.endlesssea.app.downloads.ExternalDownloadStore
                        .methodPreference(methodContext),
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Que faire quand vous touchez Télécharger sur un épisode ?"),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        dev.endlesssea.app.downloads.DownloadMethodPreference.ASK to
                            "Toujours demander",
                        dev.endlesssea.app.downloads.DownloadMethodPreference.INTERNAL to
                            "Dans EndlessSea",
                        dev.endlesssea.app.downloads.DownloadMethodPreference.SYSTEM to
                            "Gestionnaire Android",
                        dev.endlesssea.app.downloads.DownloadMethodPreference.OTHER_APP to
                            "Autre application",
                    ).forEach { (pref, label) ->
                        FilterChip(
                            selected = methodPref == pref,
                            onClick = {
                                methodPref = pref
                                dev.endlesssea.app.downloads.ExternalDownloadStore
                                    .setMethodPreference(methodContext, pref)
                            },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("download_method_${pref.id}"),
                        )
                    }
                }
                Text(
                    t(
                        "Le bouton ⋯ d'un épisode rouvre toujours le choix. " +
                            "Les segments, le débit et les heures creuses ci-dessous " +
                            "ne concernent que les téléchargements dans EndlessSea : " +
                            "le gestionnaire Android et les autres applications " +
                            "gardent leurs propres règles.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        }

        if (downloadsPart == "storage") {
        SettingsSectionTitle("Stockage & file d'attente")
        SettingsGlassCard {
            SettingsActionRow(
                title = "Dossier de stockage (téléchargements + hors ligne)",
                subtitle = state.storageUri?.let {
                    "Dossier choisi : " + Uri.decode(it.substringAfterLast("/")) +
                        " — arborescence downloads/<Source>/<Série>/<Épisode>"
                } ?: "Aucun dossier choisi — Movies/EndlessSea par défaut. Touchez pour choisir.",
                tag = "downloads_storage_folder_row",
                onClick = onPickStorage,
            )
            if (state.storageUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onPickStorage,
                        modifier = Modifier.testTag("downloads_storage_change_button"),
                    ) { Text(t("Changer de dossier")) }
                    androidx.compose.material3.TextButton(
                        onClick = { viewModel.onStorageChosen(null) },
                        modifier = Modifier.testTag("downloads_storage_reset_button"),
                    ) { Text(t("Réinitialiser")) }
                }
            }
            SettingsDivider()
            SettingsActionRow(
                title = "Connexions",
                subtitle = "${state.partsPerTask} segments par fichier · ${state.parallelTasks} tâche(s) simultanée(s)",
                tag = "downloads_connections_row",
                onClick = onOpenConnections,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Wi-Fi uniquement",
                subtitle = "Suspendre la file sur données mobiles",
                checked = state.wifiOnly,
                tag = "downloads_wifi_only_switch",
                onCheckedChange = viewModel::setWifiOnly,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Autoriser les données mobiles",
                subtitle = "Permet les téléchargements manuels, torrents et mises à jour sur réseau facturé",
                checked = allowMobile,
                tag = "downloads_mobile_data_switch",
                onCheckedChange = viewModel::setAllowMobileData,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Économie de données",
                subtitle = "Une seule connexion par fichier pour ménager la bande passante",
                checked = state.dataSaver,
                tag = "downloads_data_saver_switch",
                onCheckedChange = viewModel::setDataSaver,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Optimisation batterie",
                subtitle = "Moins de travail au démarrage et pas de réveil inutile",
                checked = batteryOpt,
                tag = "downloads_battery_opt_switch",
                onCheckedChange = viewModel::setBatteryOptimization,
            )
        }

        SettingsSectionTitle("Autorisations & Carte SD")
        PermissionsAndSdContent(
            activeStorageUri = state.storageUri,
            onStorageAuthorized = { uri -> viewModel.onStorageChosen(uri) },
        )
        }

        if (downloadsPart == "automation") {
        SettingsSectionTitle("Débit & nettoyage automatique")
        SettingsGlassCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Limite de bande passante"), style = MaterialTheme.typography.bodyLarge)
                Text(
                    t("Téléchargements dans EndlessSea uniquement."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (speedLimit == 0) t("Illimité — toute la connexion disponible.")
                    else "Plafonné à ${if (speedLimit >= 1024) "${speedLimit / 1024} Mo/s" else "$speedLimit Ko/s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "Illimité",
                        256 to "256 Ko/s",
                        512 to "512 Ko/s",
                        1024 to "1 Mo/s",
                        2048 to "2 Mo/s",
                        5120 to "5 Mo/s",
                    ).forEach { (kb, label) ->
                        FilterChip(
                            selected = speedLimit == kb,
                            onClick = { viewModel.setDownloadSpeedLimitKb(kb) },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }

                SettingsDivider()
                Text(t("Nettoyage automatique"), style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (autoCleanDays == 0) t("Jamais — les épisodes téléchargés restent jusqu'à suppression manuelle.")
                    else "Les fichiers terminés depuis plus de $autoCleanDays jours sont supprimés au démarrage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        0 to "Jamais",
                        3 to "3 jours",
                        7 to "7 jours",
                        30 to "30 jours",
                        90 to "90 jours",
                    ).forEach { (d, label) ->
                        FilterChip(
                            selected = autoCleanDays == d,
                            onClick = { viewModel.setDownloadAutoCleanDays(d) },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        }
        }

        if (downloadsPart == "network") {
        SettingsSectionTitle("Réseau & DNS-over-HTTPS (DoH)")
        SettingsGlassCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Résolveur DNS"), style = MaterialTheme.typography.bodyLarge)
                Text(
                    t("Contourne certains blocages côté FAI avec repli automatique sur le DNS système."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "system" to "Système",
                        "cloudflare" to "Cloudflare",
                        "google" to "Google",
                        "quad9" to "Quad9",
                        "adguard" to "AdGuard",
                        "mullvad" to "Mullvad",
                        "custom" to "Personnalisé",
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = state.dnsMode == key,
                            onClick = { viewModel.setDnsMode(key) },
                            label = { Text(t(label), maxLines = 1, softWrap = false) },
                        )
                    }
                }
                if (state.dnsMode == "custom") {
                    OutlinedTextField(
                        value = customDns,
                        onValueChange = viewModel::setCustomDohUrl,
                        label = { Text(t("URL https du résolveur"), maxLines = 1, softWrap = false) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
                Text(
                    t("Pris en compte au prochain démarrage de l'app."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        NetworkAndSharesSettingsSection(viewModel)
        PersonalServerCard(viewModel, onOpenPersonalServer)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
internal fun LibrarySettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenHistory: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenGenres: () -> Unit,
) {
    val mergeLocal by viewModel.mergeLocalLibrary.collectAsStateWithLifecycle()
    val localHistory by viewModel.localInHistory.collectAsStateWithLifecycle()
    val hiddenFiles by viewModel.showHiddenFiles.collectAsStateWithLifecycle()
    val resumePrompt by viewModel.resumePrompt.collectAsStateWithLifecycle()
    val autoMark by viewModel.autoMarkWatched.collectAsStateWithLifecycle()
    val enrichTmdb by viewModel.enrichWithTmdb.collectAsStateWithLifecycle()
    val airingNotifs by viewModel.airingNotifications.collectAsStateWithLifecycle()
    val autoUpdateExt by viewModel.autoUpdateExtensions.collectAsStateWithLifecycle()
    val highlightedSetting = LocalSettingsHighlight.current
    var libraryPart by remember {
        mutableStateOf(librarySettingsPartForHighlight(highlightedSetting))
    }
    var visibleExtensionSettings by remember(state.extWithSettings.size) {
        mutableStateOf(minOf(8, state.extWithSettings.size))
    }
    LaunchedEffect(highlightedSetting) {
        highlightedSetting?.let { libraryPart = librarySettingsPartForHighlight(it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "activity" to "Activité",
                "local" to "Fichiers locaux",
                "services" to "Services & intégrations",
                "profiles" to "Profils",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = libraryPart == id,
                    onClick = { libraryPart = id },
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("library_settings_part_$id"),
                )
            }
        }

        if (libraryPart == "activity") {
        SettingsSectionTitle("Activité & statistiques")
        SettingsGlassCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Historique et statistiques"), style = MaterialTheme.typography.titleMedium)
                Text(
                    t("Les dossiers et catégories se gèrent dans l'onglet Bibliothèque."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("settings_open_history_button"),
                    ) { Text(t("Historique")) }
                    OutlinedButton(
                        onClick = onOpenStatistics,
                        modifier = Modifier.testTag("settings_open_stats_button"),
                    ) { Text(t("Statistiques")) }
                }
            }
            SettingsDivider()
            SettingsActionRow(
                title = "Gérer les genres (${state.genres.size})",
                subtitle = "ajouter · renommer · réordonner · afficher/masquer · supprimer",
                tag = "settings_manage_genres_row",
                onClick = onOpenGenres,
            )
        }
        }

        if (libraryPart == "local") {
        SettingsSectionTitle("Fusion locale & en ligne")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Fusionner local, téléchargements et en ligne",
                subtitle = "Regroupe vos dossiers locaux, téléchargements et fiches en ligne sous les mêmes métadonnées",
                checked = mergeLocal,
                tag = "settings_merge_local_switch",
                onCheckedChange = viewModel::setMergeLocalLibrary,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Fichiers locaux dans l'historique",
                subtitle = "Les vidéos du téléphone apparaissent dans « Reprendre la lecture »",
                checked = localHistory,
                tag = "settings_local_history_switch",
                onCheckedChange = viewModel::setLocalInHistory,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Afficher les fichiers cachés",
                subtitle = "Inclut les fichiers et dossiers commençant par un point",
                checked = hiddenFiles,
                tag = "settings_hidden_files_switch",
                onCheckedChange = viewModel::setShowHiddenFiles,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Proposer la reprise sur la fiche",
                subtitle = "Affiche un bandeau Reprendre quand une progression existe",
                checked = resumePrompt,
                tag = "settings_resume_prompt_switch",
                onCheckedChange = viewModel::setResumePrompt,
            )
        }
        }

        if (libraryPart == "services") {
        SettingsSectionTitle("Métadonnées, suivi & extensions")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Compléter les fiches avec TMDB",
                subtitle = "Affiches HD, bannières, synopsis et bandes-annonces enrichies",
                checked = enrichTmdb,
                tag = "settings_enrich_tmdb_switch",
                onCheckedChange = viewModel::setEnrichWithTmdb,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Marquer automatiquement les épisodes vus",
                subtitle = "Synchronise votre progression vers les trackers connectés",
                checked = autoMark,
                tag = "settings_auto_mark_watched_switch",
                onCheckedChange = viewModel::setAutoMarkWatched,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Alertes de sortie d'épisodes",
                subtitle = "Notification locale lorsqu'un nouvel épisode suivi est diffusé",
                checked = airingNotifs,
                tag = "settings_airing_notifications_switch",
                onCheckedChange = viewModel::setAiringNotifications,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Mise à jour auto des extensions",
                subtitle = "Met à jour les extensions installées en arrière-plan sur Wi-Fi",
                checked = autoUpdateExt,
                tag = "settings_library_ext_update_switch",
                onCheckedChange = viewModel::setAutoUpdateExtensions,
            )
        }

        NotificationsSettingsCard()

        WidgetsSettingsCard()

        IntegrationOptInsCard(viewModel)

        if (state.extWithSettings.isNotEmpty()) {
            SettingsSectionTitle("Options rapides par source")
            SettingsGlassCard {
                state.extWithSettings.take(visibleExtensionSettings)
                    .forEachIndexed { index, (pkg, name) ->
                    if (index > 0) SettingsDivider()
                    SettingsActionRow(
                        title = name,
                        subtitle = pkg,
                        onClick = { viewModel.openExtSettings(pkg, name) },
                    )
                }
                if (visibleExtensionSettings < state.extWithSettings.size) {
                    SettingsDivider()
                    SettingsActionRow(
                        title = t("Afficher la suite") +
                            " (${state.extWithSettings.size - visibleExtensionSettings})",
                        subtitle = t("Charger les options rapides suivantes"),
                        tag = "library_extension_settings_show_more",
                        onClick = {
                            visibleExtensionSettings =
                                (visibleExtensionSettings + 8)
                                    .coerceAtMost(state.extWithSettings.size)
                        },
                    )
                }
            }
        }
        }

        if (libraryPart == "profiles") {
            dev.endlesssea.app.profiles.ProfilePanel(scrollable = false)
        }
        Spacer(Modifier.height(12.dp))
    }
}
