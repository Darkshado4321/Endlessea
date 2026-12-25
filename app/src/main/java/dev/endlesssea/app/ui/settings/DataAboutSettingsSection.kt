package dev.endlesssea.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.testTag
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.i18n.t
import dev.endlesssea.core.diag.EsLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation

internal fun dataSettingsPartForHighlight(tag: String?): String = when {
    tag == null -> "backup"
    "backup" in tag || "export" in tag || "import" in tag -> "backup"
    "cache" in tag || "reset" in tag || "partial" in tag -> "maintenance"
    else -> "privacy"
}

@Composable
internal fun DataAndSecuritySettingsContent(
    viewModel: SettingsViewModel,
    onEditLock: () -> Unit,
    onConfirmReset: () -> Unit,
    onConfirmCache: () -> Unit,
    onConfirmParts: () -> Unit,
) {
    val blockCapture by viewModel.blockCapture.collectAsStateWithLifecycle()
    val showNsfw by viewModel.showNsfw.collectAsStateWithLifecycle()
    val analyticsSummary by viewModel.analyticsSummary.collectAsStateWithLifecycle()
    val autoLocalBackup by viewModel.autoLocalBackup.collectAsStateWithLifecycle()
    val autoBackupStatus by viewModel.autoBackupStatus.collectAsStateWithLifecycle()
    val pendingBackupImport by viewModel.pendingBackupImport.collectAsStateWithLifecycle()
    val pendingBackupUnlock by viewModel.pendingBackupUnlock.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExportDialog by remember { mutableStateOf(false) }
    var expRepos by remember { mutableStateOf(true) }
    var expExtensions by remember { mutableStateOf(true) }
    var expSkip by remember { mutableStateOf(true) }
    var expPrefs by remember { mutableStateOf(true) }
    var expPassword by remember { mutableStateOf("") }
    val highlightedSetting = LocalSettingsHighlight.current
    var dataPart by remember {
        mutableStateOf(dataSettingsPartForHighlight(highlightedSetting))
    }
    LaunchedEffect(highlightedSetting) {
        highlightedSetting?.let { dataPart = dataSettingsPartForHighlight(it) }
    }

    val exportBackupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = viewModel.generateBackupJson(
                    includeRepos = expRepos,
                    includeExtensions = expExtensions,
                    includeSkipButtons = expSkip,
                    includePreferences = expPrefs,
                    password = expPassword.trim().takeIf { it.isNotEmpty() },
                )
                val ok = res.mapCatching { payload ->
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("flux introuvable")
                    }
                    true
                }.getOrDefault(false)
                expPassword = ""
                viewModel.toastState(
                    if (ok) "Sauvegarde exportée (.json v2)"
                    else "Impossible d'écrire la sauvegarde",
                )
            }
        }
    }

    val importBackupLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val readRes = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                            val max = dev.endlesssea.data.backup.DataBackupRepository.MAX_BACKUP_BYTES.toInt() + 1
                            val buf = input.readNBytes(max)
                            require(buf.size <= dev.endlesssea.data.backup.DataBackupRepository.MAX_BACKUP_BYTES) {
                                "Fichier trop volumineux (> 20 Mio)"
                            }
                            String(buf, Charsets.UTF_8)
                        } ?: error("Fichier illisible")
                        rawBytes
                    }
                }
                readRes
                    .onSuccess { viewModel.inspectBackupRaw(it) }
                    .onFailure { viewModel.toastState(it.message ?: "Impossible de lire ce fichier") }
            }
        }
    }

    val selectBackupFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            viewModel.setBackupTreeUri(uri.toString())
        }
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
                "backup" to "Sauvegardes",
                "privacy" to "Confidentialité",
                "maintenance" to "Entretien",
            ).forEach { (id, label) ->
                FilterChip(
                    selected = dataPart == id,
                    onClick = { dataPart = id },
                    label = { Text(t(label), maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("data_settings_part_$id"),
                )
            }
        }

        if (dataPart == "backup") {
        SettingsSectionTitle("Données et sauvegarde")
        SettingsGlassCard {
            SettingsActionRow(
                title = "Exporter une sauvegarde (.json)",
                subtitle = "Bibliothèque, historique, progression, sources, dépôts et préférences",
                tag = "settings_export_backup_row",
                onClick = { showExportDialog = true },
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Importer une sauvegarde",
                subtitle = "Vérification et aperçu avant fusion · JSON de 20 Mio maximum · anciennes sauvegardes acceptées",
                tag = "settings_import_backup_row",
                onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Sauvegarde automatique (interne)",
                subtitle = if (autoBackupStatus.exists) {
                    val dateStr = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(autoBackupStatus.updatedAtMs))
                    val sizeKb = (autoBackupStatus.sizeBytes / 1024L).coerceAtLeast(1L)
                    val copies = "${autoBackupStatus.slotCount}/3 copies"
                    "$dateStr · $sizeKb Ko · $copies · ${autoBackupStatus.locationLabel}"
                } else {
                    "Conserve 3 copies rotatives en interne, jamais en clair dans les Documents publics ; choisissez un dossier pour une copie extérieure"
                },
                checked = autoLocalBackup,
                tag = "settings_auto_local_backup_switch",
                onCheckedChange = viewModel::setAutoLocalBackup,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Dossier de sauvegarde personnalisé",
                subtitle = if (autoBackupStatus.customFolderConfigured) {
                    "Dossier externe configuré (carte SD / Cloud / Documents)"
                } else {
                    "Optionnel : choisir un dossier externe ou une carte SD pour synchroniser les 3 copies"
                },
                tag = "settings_backup_custom_folder_row",
                onClick = { selectBackupFolderLauncher.launch(null) },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = { viewModel.runAutoLocalBackupNow(silent = false) },
                    enabled = !backupBusy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_backup_snapshot_now_btn"),
                ) {
                    Text(t("Sauvegarder maintenant"))
                }
                if (autoBackupStatus.exists || autoBackupStatus.externalSynced) {
                    TextButton(
                        onClick = { viewModel.openLatestLocalBackup() },
                        enabled = !backupBusy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("settings_restore_local_snapshot_btn"),
                    ) {
                        Text(t("Restaurer l'instantané"))
                    }
                }
            }
        }
        }

        if (dataPart == "privacy") {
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
                tag = "settings_block_capture_switch",
                onCheckedChange = viewModel::setBlockCapture,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Afficher les sources et résultats 18+",
                subtitle = "Désactivé, les extensions marquées 18+ et résultats adultes sont masqués.",
                checked = showNsfw,
                tag = "settings_data_nsfw_switch",
                onCheckedChange = viewModel::setShowNsfw,
            )
        }

        SettingsSectionTitle("Analytique des extensions (Opt-In strict)")
        SettingsGlassCard {
            SettingsSwitchRow(
                title = "Statistiques anonymisées d'extensions",
                // §chantier-C : aucun émetteur externe n'est branché ;
                // le dire, zéro télémétrie oblige.
                subtitle = "Désactivé par défaut, local uniquement : rien n'est envoyé. Mesure installations et usages (recherche, catalogue, extraction) sans URL, requête, titre, AdID ni donnée personnelle ; export manuel possible ci-dessous.",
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
        }

        if (dataPart == "maintenance") {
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
                tag = "settings_clear_partial_row",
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

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(t("Exporter une sauvegarde JSON v2")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = expRepos, onCheckedChange = { expRepos = it })
                        Text(t("Dépôts configurés"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = expExtensions, onCheckedChange = { expExtensions = it })
                        Text(t("Extensions et réglages"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = expSkip, onCheckedChange = { expSkip = it })
                        Text(t("Boutons Megaskip personnalisés"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = expPrefs, onCheckedChange = { expPrefs = it })
                        Text(t("Préférences d'interface et lecteur"))
                    }
                    // Avertissement secrets (reste tranche 1) : en clair, les
                    // secrets sont exclus du fichier ; chiffré, ils y sont
                    // inclus et protégés par le mot de passe. Non bloquant.
                    Text(
                        if (expPassword.isBlank()) {
                            t(
                                "Export en clair : les secrets sont EXCLUS du fichier " +
                                    "(clés API, jetons de suivi, code de verrouillage, " +
                                    "codes PIN des profils). Il faudra les ressaisir " +
                                    "après restauration. Le reste du fichier est " +
                                    "lisible par quiconque l'obtient.",
                            )
                        } else {
                            t(
                                "Export chiffré (AES-256) : les secrets (clés API, " +
                                    "jetons, codes PIN) sont INCLUS, protégés par ce " +
                                    "mot de passe. Sans lui, la sauvegarde est " +
                                    "irrécupérable.",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("backup_export_secrets_warning"),
                    )
                    OutlinedTextField(
                        value = expPassword,
                        onValueChange = { expPassword = it },
                        label = { Text(t("Mot de passe optionnel (AES-256)")) },
                        placeholder = { Text(t("Laisser vide pour export en clair")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("backup_export_password_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportBackupLauncher.launch("endlesssea_backup_$stamp.json")
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("backup_export_confirm_btn"),
                ) {
                    Text(t("Choisir le fichier"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showExportDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(t("Annuler"))
                }
            },
        )
    }

    pendingBackupUnlock?.let { unlock ->
        var pwdInput by remember(unlock.rawContent) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!backupBusy) viewModel.dismissBackupUnlock() },
            title = { Text(t("Sauvegarde chiffrée")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        t("Saisissez le mot de passe défini lors de l'export pour déverrouiller cette sauvegarde JSON v2."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = pwdInput,
                        onValueChange = { pwdInput = it },
                        label = { Text(t("Mot de passe")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = unlock.error != null,
                        modifier = Modifier.fillMaxWidth().testTag("backup_unlock_password_input"),
                    )
                    unlock.error?.let { errMsg ->
                        Text(errMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.unlockEncryptedBackup(pwdInput) },
                    enabled = pwdInput.isNotBlank() && !backupBusy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("backup_unlock_confirm_btn"),
                ) {
                    Text(t("Déverrouiller"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissBackupUnlock,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(t("Annuler"))
                }
            },
        )
    }

    pendingBackupImport?.let { pending ->
        val p = pending.preview
        AlertDialog(
            onDismissRequest = { if (!backupBusy) viewModel.dismissBackupImport() },
            title = { Text(t("Fusionner cette sauvegarde ?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pending.fromAutoSnapshot) {
                        Text(
                            t("Instantané automatique local"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (p.encrypted) {
                        Text(
                            t("Archive chiffrée déverrouillée (AES-256)"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (p.sourceLinesOnly > 0) {
                        Text(
                            "${p.sourceLinesOnly} source(s) / dépôt(s) détecté(s) (liste texte)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        Text(
                            "Format v${p.version} · ${p.libraryCount} fiche(s) en bibliothèque",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "${p.historyCount} historique(s) · ${p.mediaCount} fiche(s) en cache · ${p.episodeCount} épisode(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "${p.repoCount} dépôt(s) · ${p.extensionCount} extension(s) · ${p.trackerLinkCount} suivi(s) · ${p.prefsCount} réglage(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (p.secretsExcluded.isNotEmpty()) {
                        Text(
                            t(
                                "Secrets exclus de cette sauvegarde (export en clair) : " +
                                    "ils ne seront pas restaurés et devront être ressaisis.",
                            ) + " " + p.secretsExcluded.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("backup_import_secrets_excluded"),
                        )
                    }
                    Text(
                        t("Fusionner conserve vos données actuelles et ajoute/met à jour celles du fichier. Remplacer réinitialise la base avant import."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.confirmBackupImport(merge = false) },
                        enabled = !backupBusy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_replace_btn"),
                    ) {
                        Text(t("Remplacer"), color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = { viewModel.confirmBackupImport(merge = true) },
                        enabled = !backupBusy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("backup_merge_btn"),
                    ) {
                        Text(t("Fusionner"))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissBackupImport,
                    enabled = !backupBusy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(t("Annuler"))
                }
            },
        )
    }
}

@Composable
internal fun AboutSettingsContent(
    viewModel: SettingsViewModel,
    state: SettingsUiState,
    onOpenDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val floatingOverlay by viewModel.floatingDebugOverlay.collectAsStateWithLifecycle()
    var journalOpen by remember { mutableStateOf(false) }

    val exportTxtLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            val report = EsLog.exportReport(
                appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                deviceSummary = dev.endlesssea.app.ui.diagnostics.buildDeviceDiagnosticsSummary(context),
                crashTrace = dev.endlesssea.app.util.CrashReporter.lastCrash(context),
                installDiagnostics = dev.endlesssea.app.ui.diagnostics.buildInstallDiagnostics(context),
            )
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(report.toByteArray(Charsets.UTF_8)) }
                true
            }.getOrDefault(false)
            viewModel.toastState(if (ok) "Logs exportés en .txt" else "Impossible d'écrire le fichier .txt")
        }
    }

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
                title = "Diagnostics & rapports de plantage",
                subtitle = "Console d'erreurs, compatibilité Realme/APK et traces en direct",
                tag = "settings_open_diagnostics_row",
                onClick = onOpenDiagnostics,
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Overlay debug flottant",
                subtitle = "Affiche une bulle flottante par-dessus l'interface pour copier les stack traces",
                checked = floatingOverlay,
                tag = "settings_floating_debug_switch",
                onCheckedChange = viewModel::setFloatingDebugOverlay,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Exporter les diagnostics (.txt)",
                subtitle = "Enregistre journaux, plantages et infos appareil dans un fichier texte",
                tag = "settings_export_logs_txt_row",
                onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    exportTxtLauncher.launch("endlesssea_diagnostics_$stamp.txt")
                },
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Journal d'erreurs rapide",
                subtitle = "Consulter, copier ou partager les logs techniques",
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
                                Uri.parse("https://github.com/Darkshado4321/Endlessea"),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Voir les extensions sur GitHub",
                subtitle = "Catalogue officiel des extensions et guide de création",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/Darkshado4321/endlesssea-extensions"),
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
        var visibleLogEntries by remember(diagTick, entries.size) {
            mutableIntStateOf(minOf(80, entries.size))
        }
        AlertDialog(
            onDismissRequest = { journalOpen = false },
            confirmButton = { TextButton(onClick = { journalOpen = false }) { Text(t("Fermer")) } },
            title = { Text(t("Journal")) },
            text = {
                Column(Modifier.heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(420.dp)).verticalScroll(rememberScrollState())) {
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
                        entries.take(visibleLogEntries).forEach { entry ->
                            Text(
                                "[${entry.category}] ${entry.message}",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                        if (visibleLogEntries < entries.size) {
                            TextButton(
                                onClick = {
                                    visibleLogEntries =
                                        (visibleLogEntries + 80).coerceAtMost(entries.size)
                                },
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("settings_log_show_more"),
                            ) {
                                Text(t("Afficher la suite") + " (${entries.size - visibleLogEntries})")
                            }
                        }
                    }
                }
            },
        )
    }
}
