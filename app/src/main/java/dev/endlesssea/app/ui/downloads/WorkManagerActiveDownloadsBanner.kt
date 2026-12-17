package dev.endlesssea.app.ui.downloads

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.endlesssea.app.downloads.DownloadWorkCoordinator
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.core.model.DownloadStatus
import kotlinx.coroutines.flow.flowOf

/**
 * Tableau de bord temps réel de la file de téléchargements :
 * nombre de tâches actives/en pause/en échec, débit cumulé estimé, état réseau
 * et actions groupées (tout mettre en pause, tout reprendre, relancer les échecs).
 */
@Composable
fun WorkManagerActiveDownloadsSection(
    rows: List<DownloadRowUi>,
    aggregateSpeedBps: Long = 0L,
    failedCount: Int = 0,
    strictWifiOnly: Boolean = true,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryFailed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val workInfosFlow = remember(context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .getWorkInfosForUniqueWorkFlow(DownloadWorkCoordinator.UNIQUE_WORK_NAME)
        }.getOrElse { flowOf(emptyList()) }
    }
    val workInfos by workInfosFlow.collectAsState(initial = emptyList())
    val activeInfo = workInfos.firstOrNull { !it.state.isFinished } ?: workInfos.firstOrNull()

    val hasQueueOrFailedRows = rows.any {
        it.status in setOf(
            DownloadStatus.DOWNLOADING.name,
            DownloadStatus.PROBING.name,
            DownloadStatus.QUEUED.name,
            DownloadStatus.PAUSED.name,
            DownloadStatus.FAILED.name,
        )
    }
    val wmRunning = activeInfo != null && (activeInfo.state == WorkInfo.State.RUNNING || activeInfo.state == WorkInfo.State.ENQUEUED)
    if (!hasQueueOrFailedRows && !wmRunning) return

    val progressData = activeInfo?.progress
    val activeCount = progressData?.getInt(DownloadWorkCoordinator.KEY_ACTIVE_COUNT, -1)
        ?.takeIf { it >= 0 }
        ?: rows.count { it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PROBING.name }
    val queuedCount = progressData?.getInt(DownloadWorkCoordinator.KEY_QUEUED_COUNT, -1)
        ?.takeIf { it >= 0 }
        ?: rows.count { it.status == DownloadStatus.QUEUED.name }
    val pausedCount = progressData?.getInt(DownloadWorkCoordinator.KEY_PAUSED_COUNT, -1)
        ?.takeIf { it >= 0 }
        ?: rows.count { it.status == DownloadStatus.PAUSED.name }
    val downloadedBytes = progressData?.getLong(DownloadWorkCoordinator.KEY_DOWNLOADED_BYTES, 0L) ?: 0L
    val expectedBytes = progressData?.getLong(DownloadWorkCoordinator.KEY_EXPECTED_BYTES, 0L) ?: 0L
    val workerSpeedBps = progressData?.getLong(DownloadWorkCoordinator.KEY_SPEED_BPS, 0L) ?: 0L
    val effectiveSpeedBps = maxOf(aggregateSpeedBps, workerSpeedBps)
    val workerPercent = progressData?.getInt(DownloadWorkCoordinator.KEY_PROGRESS_PERCENT, -1) ?: -1
    val currentTitle = progressData?.getString(DownloadWorkCoordinator.KEY_CURRENT_TITLE)
        ?.takeIf { it.isNotBlank() }
        ?: rows.firstOrNull { it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name }?.title
        ?: rows.firstOrNull { it.status == DownloadStatus.PAUSED.name }?.title
        ?: rows.firstOrNull { it.status == DownloadStatus.FAILED.name }?.title.orEmpty()

    val fallbackFraction = rows
        .filter { it.status in setOf(DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name, DownloadStatus.PAUSED.name) }
        .map { if (it.fraction.isFinite()) it.fraction.coerceIn(0f, 1f) else 0f }
        .takeIf { it.isNotEmpty() }
        ?.average()
        ?.toFloat()
        ?: 0f

    val progressFraction = if (workerPercent >= 0) (workerPercent / 100f).coerceIn(0f, 1f) else fallbackFraction
    val percentLabel = "${(progressFraction * 100).toInt().coerceIn(0, 100)}%"

    val wmStateTag = when (activeInfo?.state) {
        WorkInfo.State.RUNNING -> t("File active")
        WorkInfo.State.ENQUEUED -> t("En attente")
        WorkInfo.State.BLOCKED -> t("Conditions requises")
        WorkInfo.State.SUCCEEDED -> t("Synchronisé")
        WorkInfo.State.CANCELLED -> t("Annulé")
        WorkInfo.State.FAILED -> t("Erreur")
        null -> t("File prête")
    }

    AnimatedVisibility(visible = hasQueueOrFailedRows || wmRunning) {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("downloads_workmanager_card"),
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Filled.CloudSync,
                            contentDescription = t("Statut de la file"),
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = currentTitle.ifBlank { t("Tableau de bord de la file") },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = percentLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = if (strictWifiOnly) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = if (strictWifiOnly) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onTertiaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (strictWifiOnly) Icons.Filled.Wifi else Icons.Filled.SignalCellularAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = if (strictWifiOnly) t("Wi-Fi seul") else t("Wi-Fi + mobile"),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Text(
                                text = buildString {
                                    append(wmStateTag)
                                    append(" · $activeCount ${t("actif(s)")}")
                                    if (queuedCount > 0) append(" · $queuedCount ${t("en file")}")
                                    if (pausedCount > 0) append(" · $pausedCount ${t("en pause")}")
                                    if (failedCount > 0) append(" · $failedCount ${t("échec(s)")}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (activeCount > 0 || queuedCount > 0) {
                        FilledTonalIconButton(
                            onClick = onPauseAll,
                            modifier = Modifier.size(48.dp).testTag("workmanager_pause_all"),
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = t("Tout mettre en pause"))
                        }
                    }
                    if (pausedCount > 0) {
                        FilledTonalIconButton(
                            onClick = onResumeAll,
                            modifier = Modifier.size(48.dp).testTag("workmanager_resume_all"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = t("Tout reprendre"))
                        }
                    }
                    if (failedCount > 0) {
                        FilledTonalIconButton(
                            onClick = onRetryFailed,
                            modifier = Modifier.size(48.dp).testTag("workmanager_retry_failed"),
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = t("Relancer les échecs"),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .testTag("workmanager_progress_bar"),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bytesSummary = when {
                        expectedBytes > 0L -> "${DownloadsViewModel.formatBytes(downloadedBytes)} / ${DownloadsViewModel.formatBytes(expectedBytes)}"
                        downloadedBytes > 0L -> "${DownloadsViewModel.formatBytes(downloadedBytes)} reçus"
                        else -> t("Suivi en arrière-plan actif")
                    }
                    Text(
                        text = bytesSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (effectiveSpeedBps > 0L) {
                            "${DownloadsViewModel.formatBytes(effectiveSpeedBps)}/s ${t("cumulé")}"
                        } else {
                            "0 Ko/s"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (effectiveSpeedBps > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("workmanager_aggregate_speed"),
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}
