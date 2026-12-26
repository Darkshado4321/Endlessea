package dev.endlesssea.app.ui.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import dev.endlesssea.app.BuildConfig
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsEmptyState
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.R
import dev.endlesssea.app.util.CrashReporter
import dev.endlesssea.app.util.StartupGuard
import dev.endlesssea.core.diag.EsLog
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val prefs: AppPrefs,
    private val healthMonitor: dev.endlesssea.app.extensions.SourceHealthMonitor,
    sharedExtractors: dev.endlesssea.extensions.loader.SharedExtractorRegistry,
) : ViewModel() {
    val floatingDebugOverlay = prefs.floatingDebugOverlay

    /** Hébergeurs lus sans extracteur dédié : dit quel extracteur écrire ensuite. */
    val unknownHosts = sharedExtractors.unknownHostUsage

    fun setFloatingDebugOverlay(enabled: Boolean) = prefs.setFloatingDebugOverlay(enabled)
    val healthReports = healthMonitor.reports
    val healthChecking = healthMonitor.checking
    fun runHealthCheck() {
        viewModelScope.launch {
            healthMonitor.checkAllEnabled()
        }
    }
}

@Composable
fun DiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: DiagnosticsViewModel = hiltViewModel(),
) {
    val floatingOverlayEnabled by viewModel.floatingDebugOverlay.collectAsStateWithLifecycle()
    val onToggleFloatingOverlay: (Boolean) -> Unit = viewModel::setFloatingDebugOverlay
    val healthReports by viewModel.healthReports.collectAsStateWithLifecycle()
    val healthChecking by viewModel.healthChecking.collectAsStateWithLifecycle()
    val perfMetrics by dev.endlesssea.core.diag.PerformanceTracker.metrics.collectAsStateWithLifecycle()
    val unknownHosts by viewModel.unknownHosts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val entries by EsLog.entriesFlow.collectAsStateWithLifecycle()
    var refreshTick by remember { mutableIntStateOf(0) }
    val lastCrash = remember(refreshTick) { CrashReporter.lastCrash(context) }
    val safeMode by StartupGuard.safeMode.collectAsStateWithLifecycle()
    val deviceSummary = remember { buildDeviceDiagnosticsSummary(context) }
    val installDiagnostics = remember { buildInstallDiagnostics(context) }

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var visibleHealthReports by remember(healthReports.size) {
        mutableIntStateOf(minOf(8, healthReports.size))
    }
    var visiblePerfMetrics by remember(perfMetrics.size) {
        mutableIntStateOf(minOf(8, perfMetrics.size))
    }
    var visibleUnknownHosts by remember(unknownHosts.size) {
        mutableIntStateOf(minOf(12, unknownHosts.size))
    }

    fun fullReport(): String {
        val base = EsLog.exportReport(
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceSummary = deviceSummary,
            crashTrace = lastCrash,
            installDiagnostics = installDiagnostics,
        )
        // Tranche 15 F : bilan d'audit branché sur le journal réel
        // (catégories comptées, gravité selon récupérable ou non),
        // rendu par la logique d'audit jusqu'ici sans appelant.
        val findings = entries.groupBy { it.category }.map { (category, rows) ->
            dev.endlesssea.app.max13j.AuditReport.Finding(
                severity = if (rows.any { !it.recoverable }) {
                    dev.endlesssea.app.max13j.AuditReport.Severity.P1
                } else {
                    dev.endlesssea.app.max13j.AuditReport.Severity.P3
                },
                title = category,
                evidence = "${rows.size} entrée(s), dernier : ${rows.first().component}",
                owner = "diagnostic local",
            )
        }
        return base + "\n\nBilan par catégorie\n" +
            dev.endlesssea.app.max13j.AuditReport.findingsTable(findings) + "\n"
    }

    val exportSuccessMsg = t("Rapport diagnostic enregistré (.txt)")
    val exportFailMsg = t("Échec de l'exportation")
    val shareChooserTitle = t("Partager les diagnostics")
    val fullCopiedMsg = t("Rapport complet copié")
    val crashCopiedMsg = t("Trace de plantage copiée")
    val entryCopiedMsg = t("Entrée copiée")

    val saveTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(fullReport().toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            Toast.makeText(
                context,
                if (saved) exportSuccessMsg else exportFailMsg,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val categories = remember(entries) {
        (listOf("Crash", "Extension", "SourceHealth", "Performance", "Player", "Download", "Network", "Update") + entries.map { it.category }).distinct()
    }
    var visibleLogCategories by remember(categories.size) {
        mutableIntStateOf(minOf(10, categories.size))
    }
    val orderedLogCategories = categories.sortedByDescending { it == selectedCategory }
    val filteredEntries = remember(entries, selectedCategory, searchQuery) {
        entries.filter { entry ->
            (selectedCategory == null || entry.category.equals(selectedCategory, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    entry.message.contains(searchQuery, ignoreCase = true) ||
                    entry.component.contains(searchQuery, ignoreCase = true) ||
                    entry.details.contains(searchQuery, ignoreCase = true))
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("diagnostics_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Retour"))
            }
            Column(Modifier.weight(1f)) {
                Text(t("Diagnostics & Plantages"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            IconButton(
                onClick = {
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                    saveTxtLauncher.launch("endlesssea_diagnostics_$stamp.txt")
                },
                modifier = Modifier.size(48.dp).testTag("diagnostics_export_txt_button"),
            ) {
                Icon(Icons.Default.SaveAlt, t("Exporter en .txt"), tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(
                onClick = {
                    runCatching {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Endless Sea Diagnostics (${Build.MODEL})")
                            putExtra(Intent.EXTRA_TEXT, fullReport())
                        }
                        context.startActivity(Intent.createChooser(send, shareChooserTitle))
                    }
                },
                modifier = Modifier.size(48.dp).testTag("diagnostics_share_button"),
            ) {
                Icon(Icons.Default.Share, t("Partager"))
            }
        }

        // §defilement : meme cas, sous la barre de titre et ses actions.
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "diag_actions_card") {
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t("Overlay debug flottant"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    t("Affiche une fenêtre compacte par-dessus l'interface pour copier les erreurs en direct."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = floatingOverlayEnabled,
                                onCheckedChange = onToggleFloatingOverlay,
                                modifier = Modifier.testTag("diag_floating_overlay_switch"),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    saveTxtLauncher.launch("endlesssea_diagnostics_$stamp.txt")
                                },
                                modifier = Modifier.weight(1f).testTag("diagnostics_save_txt_btn"),
                            ) {
                                Icon(Icons.Default.SaveAlt, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(t("Exporter .txt"), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, fullReport(), fullCopiedMsg)
                                },
                                modifier = Modifier.weight(1f).testTag("diagnostics_copy_all_btn"),
                            ) {
                                Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(t("Tout copier"), maxLines = 1)
                            }
                        }
                    }
                }
            }

            item(key = "diag_gl_effects_card") {
                // §effets-invisibles : l'utilisateur doit pouvoir savoir quel
                // palier d'effets son appareil accepte, et retenter apres une
                // mise a jour du pilote.
                var refused by remember {
                    mutableStateOf(dev.endlesssea.player.EsPlayer.effectsRefusedPreviously(context))
                }
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t("Effets vidéo"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        val tier = dev.endlesssea.player.LiveVideoEffect.currentTier()
                        Text(
                            when {
                                refused -> t("Votre appareil a refusé les effets vidéo. Ils sont désactivés pour éviter un écran noir au démarrage.")
                                tier == dev.endlesssea.player.LiveVideoEffect.Tier.FULL -> t("Palier complet : tous les effets sont disponibles.")
                                tier == dev.endlesssea.player.LiveVideoEffect.Tier.MID -> t("Palier réduit : agrandissement, netteté et couleurs seulement.")
                                else -> t("Palier minimal : couleurs seulement, sans agrandissement.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        dev.endlesssea.player.LiveVideoEffect.lastShaderError()?.let { err ->
                            Text(
                                err,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (refused) {
                            OutlinedButton(
                                onClick = {
                                    dev.endlesssea.player.EsPlayer.clearEffectsRefusal(context)
                                    refused = false
                                },
                                modifier = Modifier.testTag("diagnostics_retry_effects_btn"),
                            ) { Text(t("Réessayer les effets"), maxLines = 1) }
                        }
                    }
                }
            }

            item(key = "diag_device_install_card") {
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t("Appareil & Compatibilité d'installation"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            deviceSummary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            installDiagnostics,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "diag_source_health_card") {
                val reportsList = healthReports.values.sortedBy { it.name.lowercase() }
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                t("Santé des sources"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { viewModel.runHealthCheck() },
                                enabled = !healthChecking,
                                modifier = Modifier.testTag("diag_run_health_check_btn"),
                            ) {
                                Text(if (healthChecking) t("Test en cours…") else t("Tester"))
                            }
                        }
                        if (reportsList.isEmpty()) {
                            Text(
                                t("Lancez un contrôle pour vérifier catalogue, recherche et latence de chaque source active."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            reportsList.take(visibleHealthReports).forEach { rep ->
                                val color = when (rep.status) {
                                    dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY -> MaterialTheme.colorScheme.primary
                                    dev.endlesssea.app.extensions.SourceHealthStatus.DEGRADED -> MaterialTheme.colorScheme.tertiary
                                    dev.endlesssea.app.extensions.SourceHealthStatus.DOWN -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Text(
                                    "• ${rep.name} (${rep.latencyMs} ms) — ${rep.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = color,
                                )
                            }
                            if (visibleHealthReports < reportsList.size) {
                                TextButton(
                                    onClick = {
                                        visibleHealthReports =
                                            (visibleHealthReports + 8).coerceAtMost(reportsList.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("diag_health_show_more"),
                                ) {
                                    Text(t("Afficher la suite") + " (${reportsList.size - visibleHealthReports})")
                                }
                            }
                        }
                    }
                }
            }

            if (perfMetrics.isNotEmpty()) {
                item(key = "diag_perf_metrics_card") {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                t("Performances des fiches"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val sortedMetrics = perfMetrics.values.sortedBy { it.name }
                            sortedMetrics.take(visiblePerfMetrics).forEach { stat ->
                                Text(
                                    "• ${stat.name} : moy. ${stat.avgMs} ms · max ${stat.maxMs} ms (${stat.count} mesures, ${stat.slowCount} lente(s))",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (stat.slowCount > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (visiblePerfMetrics < sortedMetrics.size) {
                                TextButton(
                                    onClick = {
                                        visiblePerfMetrics =
                                            (visiblePerfMetrics + 8).coerceAtMost(sortedMetrics.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("diag_metrics_show_more"),
                                ) {
                                    Text(t("Afficher la suite") + " (${sortedMetrics.size - visiblePerfMetrics})")
                                }
                            }
                        }
                    }
                }
            }

            if (unknownHosts.isNotEmpty()) {
                item(key = "diag_unknown_hosts_card") {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                t("Hébergeurs sans extracteur dédié"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                t("Lus par détection automatique : plus lent, sans choix de qualité ni sous-titres. Les plus fréquents méritent un extracteur."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            unknownHosts.take(visibleUnknownHosts).forEach { usage ->
                                val echecs = usage.attempts - usage.successes
                                Text(
                                    "• ${usage.host} : ${usage.attempts} fois · ${usage.successes} lu(s)" +
                                        (if (echecs > 0) " · $echecs échec(s)" else "") +
                                        " · ${usage.lastMs} ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (usage.successes == 0L) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            if (visibleUnknownHosts < unknownHosts.size) {
                                TextButton(
                                    onClick = {
                                        visibleUnknownHosts =
                                            (visibleUnknownHosts + 12).coerceAtMost(unknownHosts.size)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                        .testTag("diag_unknown_hosts_show_more"),
                                ) {
                                    Text(t("Afficher la suite") + " (${unknownHosts.size - visibleUnknownHosts})")
                                }
                            }
                        }
                    }
                }
            }

            if (safeMode) {
                item(key = "diag_safe_mode_card") {
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.safe_mode_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Text(
                                stringResource(R.string.safe_mode_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.diagnostics_redacted_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { StartupGuard.clear(context); refreshTick++ },
                                modifier = Modifier.testTag("diagnostics_safe_mode_exit"),
                            ) {
                                Text(stringResource(R.string.safe_mode_exit))
                            }
                            Text(
                                stringResource(R.string.safe_mode_exit_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "diag_crash_card") {
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 20.dp, contentPadding = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BugReport, null, tint = if (lastCrash != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(t("Dernier rapport de plantage"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (lastCrash != null) {
                                TextButton(onClick = { copyToClipboard(context, lastCrash, crashCopiedMsg) }) {
                                    Text(t("Copier"))
                                }
                                TextButton(onClick = { CrashReporter.clear(context); refreshTick++ }) {
                                    Text(t("Effacer"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        if (lastCrash.isNullOrBlank()) {
                            Text(t("Aucun plantage critique enregistré."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    lastCrash,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "diag_log_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${t("Journal en direct")} (${filteredEntries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (entries.isNotEmpty()) {
                            IconButton(onClick = { EsLog.clear() }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.DeleteOutline, t("Effacer les logs"), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        label = { Text(t("Filtrer les journaux (ex: SSL, Codec, RMX3611…)")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text(t("Tous (${entries.size})")) },
                        )
                        orderedLogCategories.take(visibleLogCategories).forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat) },
                            )
                        }
                        if (visibleLogCategories < orderedLogCategories.size) {
                            TextButton(
                                onClick = {
                                    visibleLogCategories = (visibleLogCategories + 10)
                                        .coerceAtMost(orderedLogCategories.size)
                                },
                            ) {
                                Text(t("Afficher la suite") +
                                    " (${orderedLogCategories.size - visibleLogCategories})")
                            }
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item(key = "diag_empty_logs") {
                    EsEmptyState(
                        title = t("Aucune entrée de journal"),
                        message = t("Les erreurs réseau, extensions, téléchargements et lectures apparaîtront ici automatiquement."),
                        icon = Icons.Default.BugReport,
                    )
                }
            } else {
                items(filteredEntries, key = { "${it.timestamp}-${it.category}-${it.component}-${it.message.hashCode()}" }) { entry ->
                    GlassCard(Modifier.fillMaxWidth(), cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "[${entry.category}/${entry.component}]",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.recoverable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date(entry.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = { copyToClipboard(context, entry.format(), entryCopiedMsg) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(Icons.Default.ContentCopy, t("Copier"), Modifier.size(16.dp))
                                }
                            }
                            Text(entry.message, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (entry.details.isNotBlank()) {
                                Text(
                                    entry.details,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun copyToClipboard(context: Context, text: String, toastMessage: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("EndlessSea Diagnostics", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

internal fun buildDeviceDiagnosticsSummary(context: Context): String = buildString {
    appendLine("Modèle : ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE} / ${Build.BOARD})")
    appendLine("Android : ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · Patch ${Build.VERSION.SECURITY_PATCH}")
    appendLine("ABIs : ${Build.SUPPORTED_ABIS.joinToString(", ")}")
    appendLine("App : ${context.packageName} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    // Un OOM, un ANR ou un arrêt système ne passe pas par le gestionnaire
    // d'exceptions et laissait donc « 0 entrée » dans le rapport. Android 11+
    // conserve la vraie raison de sortie du processus : on l'exporte sans
    // pile ni donnée utilisateur.
    if (Build.VERSION.SDK_INT >= 30) {
        val exits = runCatching {
            context.getSystemService(ActivityManager::class.java)
                ?.getHistoricalProcessExitReasons(context.packageName, 0, 3)
                .orEmpty()
        }.getOrDefault(emptyList())
        if (exits.isNotEmpty()) {
            appendLine("Sorties précédentes du processus :")
            exits.forEach { exit ->
                val whenText = SimpleDateFormat(
                    "yyyy-MM-dd HH:mm:ss", Locale.FRANCE,
                ).format(Date(exit.timestamp))
                appendLine(
                    "- $whenText · ${applicationExitReasonLabel(exit.reason)}" +
                        " · importance ${exit.importance}" +
                        if (exit.pss > 0L || exit.rss > 0L) {
                            " · PSS ${exit.pss / 1024} Mio · RSS ${exit.rss / 1024} Mio"
                        } else {
                            ""
                        },
                )
            }
        }
    }
}

internal fun applicationExitReasonLabel(reason: Int): String = when (reason) {
    ApplicationExitInfo.REASON_ANR -> "ANR (interface bloquée)"
    ApplicationExitInfo.REASON_CRASH -> "plantage Java/Kotlin"
    ApplicationExitInfo.REASON_CRASH_NATIVE -> "plantage natif"
    ApplicationExitInfo.REASON_LOW_MEMORY -> "mémoire insuffisante"
    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "ressources excessives"
    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "échec d'initialisation"
    ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "changement d'autorisation"
    ApplicationExitInfo.REASON_USER_REQUESTED -> "arrêt demandé par l'utilisateur"
    ApplicationExitInfo.REASON_USER_STOPPED -> "application arrêtée"
    ApplicationExitInfo.REASON_SIGNALED -> "processus arrêté par signal"
    ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "dépendance système arrêtée"
    ApplicationExitInfo.REASON_OTHER -> "autre raison système"
    else -> "raison système $reason"
}

internal fun buildInstallDiagnostics(context: Context): String = runCatching {
    val pm = context.packageManager
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
    val pkgInfo = pm.getPackageInfo(context.packageName, flags)
    val certDigest = runCatching {
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()
        }
        sig?.toByteArray()?.let { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString(":") { "%02X".format(it) }.take(35) + "…"
        }
    }.getOrNull() ?: "Non détecté"
    val installer = if (Build.VERSION.SDK_INT >= 30) {
        pm.getInstallSourceInfo(context.packageName).installingPackageName
    } else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(context.packageName)
    } ?: "Installation manuelle (APK)"
    "Source : $installer\nSignature SHA-256 : $certDigest\nCompatibilité ABI Realme/ARM64 : OK (${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"})"
}.getOrElse { "Diagnostic signature indisponible : ${it.message}" }
