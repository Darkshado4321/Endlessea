package dev.endlesssea.app.ui.analytics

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.max13h.DownloadHealthEngine
import dev.endlesssea.app.max13h.StorageForecastEngine
import dev.endlesssea.app.max13h.ui.DownloadHealthBlock
import dev.endlesssea.app.max13h.ui.Max13hSection
import dev.endlesssea.app.max13h.ui.StorageForecastBlock
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.downloads.DownloadsViewModel

@Composable
fun LocalAnalyticsScreen(
    onBack: () -> Unit,
    viewModel: LocalAnalyticsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var analyticsPart by remember { mutableStateOf("storage") }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassCard(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("analytics_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                }
                Icon(
                    Icons.Filled.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = t("Analytics locales"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                IconButton(
                    onClick = viewModel::refresh,
                    modifier = Modifier.size(48.dp).testTag("analytics_refresh_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = t("Actualiser"))
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.loading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    EsLoadingIndicator(Modifier.size(28.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "storage" to "Stockage",
                    "history" to "Téléchargements",
                    "forecast" to "Prévisions",
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = analyticsPart == id,
                        onClick = { analyticsPart = id },
                        label = { Text(t(label), maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("analytics_part_$id"),
                    )
                }
            }

            if (analyticsPart == "storage") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnalyticsKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.Storage,
                    label = t("Stockage app"),
                    value = DownloadsViewModel.formatBytes(state.appUsedBytes),
                )
                AnalyticsKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.Download,
                    label = t("Terminés"),
                    value = state.totalCompletedCount.toString(),
                )
                AnalyticsKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.CheckCircle,
                    label = t("Succès"),
                    value = "${state.successRatePct}%",
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = t("Répartition du stockage"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${DownloadsViewModel.formatBytes(state.freeDeviceBytes)} libres",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    StorageDonutChart(
                        slices = state.storageSlices,
                        centerValue = DownloadsViewModel.formatBytes(state.appUsedBytes),
                        centerSubtitle = t("Espace média"),
                    )
                }
            }
            }

            if (analyticsPart == "history") {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = t("Historique des téléchargements"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${state.selectedPeriodTotalCount} tâche(s) · %.1f Mo".format(state.selectedPeriodTotalMb),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = viewModel::toggleChartMode,
                            modifier = Modifier.size(48.dp).testTag("analytics_chart_mode_toggle"),
                        ) {
                            Icon(
                                imageVector = if (state.chartMode == AnalyticsChartMode.BAR) {
                                    Icons.AutoMirrored.Filled.ShowChart
                                } else {
                                    Icons.Filled.BarChart
                                },
                                contentDescription = t("Changer le type de graphique"),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(7, 14, 30).forEach { days ->
                            FilterChip(
                                selected = state.windowDays == days,
                                onClick = { viewModel.setWindowDays(days) },
                                modifier = Modifier.testTag("analytics_window_${days}d"),
                                label = { Text("$days j", maxLines = 1, softWrap = false) },
                            )
                        }
                    }

                    DownloadTrendChart(
                        buckets = state.trendBuckets,
                        mode = state.chartMode,
                    )
                }
            }

            if (state.topServers.isNotEmpty()) {
                val maxBytes = state.topServers.maxOf { it.totalBytes.coerceAtLeast(1L) }.toFloat()
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = t("Sources les plus utilisées"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        state.topServers.forEach { srv ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${srv.server} (${srv.count})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = DownloadsViewModel.formatBytes(srv.totalBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (srv.totalBytes / maxBytes).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                )
                            }
                        }
                    }
                }
            }
            }

            if (analyticsPart == "forecast") {
            // §chantier H : prévision de stockage honnête + santé des
            // téléchargements expliquée, opt-in (défaut off), à partir des
            // buckets et compteurs locaux réels ; aperçu étiqueté séparé.
            Max13hSection { preview ->
                if (preview) {
                    StorageForecastBlock(
                        StorageForecastEngine.forecast(
                            dailyBytes = listOf(
                                400_000_000L, 0L, 600_000_000L, 500_000_000L,
                                0L, 700_000_000L, 450_000_000L,
                            ),
                            freeBytes = 20_000_000_000L,
                        ),
                    )
                    DownloadHealthBlock(
                        DownloadHealthEngine.analyse(92, listOf(18, 6, 4)),
                    )
                } else {
                    StorageForecastBlock(
                        StorageForecastEngine.forecast(
                            // Buckets existants en Mo (Float) : conversion
                            // explicite, l'estimation reste indicative.
                            dailyBytes = state.trendBuckets.map {
                                (it.totalMegabytes * 1024f * 1024f).toLong()
                            },
                            freeBytes = state.freeDeviceBytes,
                        ),
                    )
                    DownloadHealthBlock(
                        DownloadHealthEngine.analyse(
                            successRatePct = state.successRatePct,
                            serverCounts = state.topServers.map { it.count },
                        ),
                    )
                    StorageForecastEngine.episodesPerGigabyte(
                        completedEpisodes = state.totalCompletedCount,
                        occupiedBytes = state.appUsedBytes,
                    )?.let { ratio ->
                        Text(
                            "Efficacité : %.1f épisode(s) terminé(s) par Go occupé."
                                .format(ratio),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AnalyticsKpiCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
