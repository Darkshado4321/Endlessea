package dev.endlesssea.app.ui.downloads

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.downloads.ExternalDownload
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.local.LocalVideoThumbnail
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.core.model.DownloadStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import dev.endlesssea.core.util.DateFormats

data class DownloadRowUi(
    val id: String,
    val title: String,
    val detail: String,
    val status: String,
    val fraction: Float,
    val progressLabel: String,
    val error: String?,
    val createdAt: Long = 0,
    val totalBytes: Long = 0,
    val targetUri: String = "",
    val seriesKey: String = "",
    val seriesTitle: String = "Téléchargements",
    val thumbUrl: String? = null,
    val sourceUrl: String = "",
    val server: String = "",
    val quality: String = "",
    val language: String = "",
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val canSwitchServer: Boolean = false,
    val scheduledAtEpochMs: Long? = null,
    val mediaId: String? = null,
    val episodeId: String? = null,
    val segments: List<DownloadSegmentUi> = emptyList(),
    val completedSegments: Int = 0,
    val totalSegments: Int = 0,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DownloadCard(
    row: DownloadRowUi,
    modifier: Modifier = Modifier,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlay: () -> Unit = {},
    onMove: () -> Unit = {},
    onExtractArchive: () -> Unit = {},
    onUpdateLink: (String) -> Unit = {},
    onRefreshLink: () -> Unit = {},
    onSwitchAlternativeServer: () -> Unit = {},
    onLongPress: () -> Unit = {},
) {
    val context = LocalContext.current
    val motion = LocalAppMotion.current
    val visualProgress = animateFloatAsState(
        targetValue = if (row.fraction.isFinite()) row.fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(motion.duration(220)),
        label = "downloadProgress",
    )
    val isArchive = row.title.endsWith(".zip", true) || row.title.endsWith(".cbz", true)
    val isScheduled = row.scheduledAtEpochMs != null || row.error == "off_peak_wait"
    var editLinkDialogOpen by remember(row.id) { mutableStateOf(false) }
    var editedUrl by remember(row.id, row.sourceUrl) { mutableStateOf(row.sourceUrl) }

    if (editLinkDialogOpen) {
        AlertDialog(
            onDismissRequest = { editLinkDialogOpen = false },
            title = { Text(t("Mettre à jour le lien"), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        t("Remplacez l'URL expirée tout en conservant les octets déjà téléchargés."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editedUrl,
                        onValueChange = { editedUrl = it },
                        singleLine = true,
                        label = { Text(t("Nouvelle URL HTTP/HTTPS")) },
                        modifier = Modifier.fillMaxWidth().testTag("download_edit_link_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editLinkDialogOpen = false
                        onUpdateLink(editedUrl.trim())
                    },
                    enabled = editedUrl.trim().startsWith("http", ignoreCase = true),
                    modifier = Modifier.testTag("download_edit_link_confirm"),
                ) { Text(t("Enregistrer & reprendre")) }
            },
            dismissButton = {
                TextButton(onClick = { editLinkDialogOpen = false }) { Text(t("Annuler")) }
            },
        )
    }

    val (badgeText, badgeContainer, badgeContent) = when {
        row.status == DownloadStatus.DOWNLOADING.name ->
            Triple(t("En cours"), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        isScheduled ->
            Triple(
                row.scheduledAtEpochMs?.let { t("Planifié · ${formatScheduleHour(it)}") } ?: t("Planifié"),
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
        row.status == DownloadStatus.FAILED.name ->
            Triple(t("Échec"), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        row.status == DownloadStatus.COMPLETED.name ->
            Triple(t("Terminé"), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        row.status == DownloadStatus.PAUSED.name ->
            Triple(t("En pause"), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        else ->
            Triple(t(statusLabel(row.status)), MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onLongPress)
            .testTag("download_card_${row.id}"),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!row.thumbUrl.isNullOrBlank()) {
                    SafeAsyncImage(
                        url = row.thumbUrl,
                        contentDescription = row.title,
                        modifier = Modifier.size(76.dp, 52.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(12.dp))
                } else if (row.targetUri.isNotBlank()) {
                    LocalVideoThumbnail(
                        uri = row.targetUri,
                        bytes = row.totalBytes,
                        modifier = Modifier.size(76.dp, 52.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            t(row.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            color = badgeContainer,
                            contentColor = badgeContent,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        row.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (row.server.isNotBlank()) {
                            MetaBadgePill(text = row.server, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                        if (row.quality.isNotBlank() && row.quality != "?") {
                            MetaBadgePill(
                                text = row.quality,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        if (row.language.isNotBlank() && row.language != "Autre") {
                            MetaBadgePill(
                                text = row.language,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
                if (row.status == DownloadStatus.QUEUED.name) {
                    IconButton(onClick = onMoveUp, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.ArrowUpward, t("Monter dans la file"), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onMoveDown, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.ArrowDownward, t("Descendre dans la file"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                when (row.status) {
                    DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name ->
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.size(48.dp).testTag("download_pause_${row.id}"),
                        ) { Icon(Icons.Filled.Pause, t("Pause")) }
                    DownloadStatus.PAUSED.name ->
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.size(48.dp).testTag("download_resume_${row.id}"),
                        ) {
                            Icon(
                                if (isScheduled) Icons.Filled.Schedule else Icons.Filled.PlayArrow,
                                t("Reprendre"),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    DownloadStatus.FAILED.name ->
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.size(48.dp).testTag("download_resume_${row.id}"),
                        ) {
                            Icon(Icons.Filled.Refresh, t("Réessayer"), tint = MaterialTheme.colorScheme.error)
                        }
                    DownloadStatus.COMPLETED.name -> {
                        if (isArchive) {
                            IconButton(
                                onClick = onExtractArchive,
                                modifier = Modifier.size(48.dp).testTag("download_extract_${row.id}"),
                            ) {
                                Icon(Icons.Filled.FolderZip, t("Extraire l'archive"), tint = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            IconButton(
                                onClick = onPlay,
                                modifier = Modifier.size(48.dp).testTag("download_play_${row.id}"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, t("Lire le fichier"), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(
                            onClick = onMove,
                            modifier = Modifier.size(48.dp).testTag("download_move_${row.id}"),
                        ) {
                            Icon(Icons.Filled.Folder, t("Déplacer dans un dossier"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> {}
                }
                if (ExternalDownload.canHandle(row.sourceUrl)) {
                    IconButton(
                        onClick = {
                            val ok = ExternalDownload.system(context, row.sourceUrl, row.title)
                            Toast.makeText(
                                context,
                                if (ok) "Téléchargement système lancé" else "Lien non téléchargeable hors de l'application",
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        modifier = Modifier.size(48.dp),
                    ) { Icon(Icons.Filled.Download, t("Télécharger hors de l'application")) }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(48.dp).testTag("download_cancel_${row.id}"),
                ) { Icon(Icons.Filled.Close, t("Annuler")) }
            }

            if (row.status == DownloadStatus.DOWNLOADING.name ||
                row.status == DownloadStatus.QUEUED.name ||
                row.status == DownloadStatus.PAUSED.name ||
                (row.status == DownloadStatus.FAILED.name && (row.fraction > 0f || row.segments.isNotEmpty()))
            ) {
                LinearProgressIndicator(
                    progress = { visualProgress.value },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = if (row.status == DownloadStatus.FAILED.name) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                if (row.segments.size > 1) {
                    SegmentedProgressStrip(
                        segments = row.segments,
                        isFailed = row.status == DownloadStatus.FAILED.name,
                        modifier = Modifier.testTag("download_segments_${row.id}"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.progressLabel.ifBlank { t(statusLabel(row.status)) },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (row.fraction.isFinite() && row.fraction > 0f) {
                        Text(
                            "${(row.fraction.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (row.error != null && row.error != "off_peak_wait") {
                val friendlyError = formatFriendlyDownloadError(row.error)
                Text(friendlyError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            if (row.status != DownloadStatus.COMPLETED.name) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = onRefreshLink,
                        modifier = Modifier.testTag("download_refresh_link_btn"),
                        leadingIcon = {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(t("Rafraîchir le lien"), maxLines = 1, softWrap = false) },
                    )
                    if (row.canSwitchServer) {
                        AssistChip(
                            onClick = onSwitchAlternativeServer,
                            modifier = Modifier.testTag("download_switch_server_btn"),
                            leadingIcon = {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(t("Serveur alternatif"), maxLines = 1, softWrap = false) },
                        )
                    }
                    AssistChip(
                        onClick = {
                            editedUrl = row.sourceUrl
                            editLinkDialogOpen = true
                        },
                        modifier = Modifier.testTag("download_edit_link_btn"),
                        leadingIcon = {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(t("Mettre à jour le lien"), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

internal fun formatFriendlyDownloadError(rawError: String): String {
    val low = rawError.lowercase()
    return when {
        rawError == "low_battery" -> "En pause — batterie faible"
        rawError == "wifi_wait" -> "En attente du réseau Wi-Fi"
        rawError == "user" -> "Mis en pause par l'utilisateur"
        Regex("\\b(403|401)\\b").containsMatchIn(low) -> "Accès refusé ou lien expiré ($rawError) — rafraîchissez ou changez de serveur."
        Regex("\\b(404|410)\\b").containsMatchIn(low) -> "Fichier introuvable sur ce serveur ($rawError) — essayez un serveur alternatif."
        low.contains("timeout") || low.contains("timed out") -> "Délai dépassé sur le serveur — réessayez ou changez de serveur."
        low.contains("espace") || low.contains("space") -> "Espace de stockage insuffisant ($rawError)."
        else -> rawError
    }
}

@Composable
private fun SegmentedProgressStrip(
    segments: List<DownloadSegmentUi>,
    isFailed: Boolean,
    modifier: Modifier = Modifier,
) {
    val bucketed = remember(segments) { downsampleSegments(segments, maxBars = 16) }
    val fillColor = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
    val doneColor = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier.fillMaxWidth().height(5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        bucketed.forEach { frac ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(trackColor),
            ) {
                if (frac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(if (frac >= 0.99f) doneColor else fillColor),
                    )
                }
            }
        }
    }
}

internal fun downsampleSegments(segments: List<DownloadSegmentUi>, maxBars: Int = 16): List<Float> {
    if (segments.size <= maxBars) return segments.map { it.fraction.coerceIn(0f, 1f) }
    val bucketSize = (segments.size + maxBars - 1) / maxBars
    return segments.chunked(bucketSize).map { chunk ->
        chunk.map { it.fraction.coerceIn(0f, 1f) }.average().toFloat()
    }
}

private fun formatScheduleHour(epochMs: Long): String =
    runCatching { DateFormats.format(epochMs, "HH'h'mm", Locale.FRANCE) }.getOrDefault("--h--")

private fun statusLabel(status: String) = when (status) {
    DownloadStatus.QUEUED.name -> "En file"
    DownloadStatus.PROBING.name -> "Analyse du lien…"
    DownloadStatus.DOWNLOADING.name -> "Téléchargement…"
    DownloadStatus.PAUSED.name -> "En pause"
    DownloadStatus.FAILED.name -> "Échec"
    DownloadStatus.COMPLETED.name -> "Terminé"
    else -> status
}
