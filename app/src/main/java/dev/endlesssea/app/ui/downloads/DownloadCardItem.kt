package dev.endlesssea.app.ui.downloads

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.endlesssea.app.downloads.ExternalDownloadMethod
import dev.endlesssea.app.downloads.ExternalDownloadSpec
import dev.endlesssea.app.downloads.ExternalDownloadStore
import dev.endlesssea.app.downloads.ExternalStreamKind
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsButtonState
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress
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
    /** §tranche14-H : type de flux déclaré (éligibilité extérieure). */
    val streamType: String = "",
    /** §tranche14-H : le lien exige des en-têtes (valeurs jamais affichées). */
    val headersRequired: Boolean = false,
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
    /** Saison de l'épisode si connue (groupement grouped_season). */
    val season: Int? = null,
    /** Profil propriétaire (groupement grouped_profile, tranche 4). */
    val profileId: String = "default",
    /** §max13d : sous-titres déjà sur l'appareil (audit hors-ligne). */
    val hasLocalSubtitles: Boolean = false,
    /** §max13d : empreinte SHA-256 enregistrée (audit hors-ligne). */
    val hasSha256: Boolean = false,
    val updatedAt: Long = createdAt,
    val watchedFraction: Float = 0f,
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
    onScheduleOffPeak: () -> Unit = {},
    onLongPress: () -> Unit = {},
    /** §tranche14-H : ouvre la feuille de choix extérieur (chip libellé). */
    onExternal: () -> Unit = {},
    /** §tranche15-B : sélection multiple + fiche détails (tap honnête). */
    selected: Boolean = false,
    selecting: Boolean = false,
    onDetails: () -> Unit = {},
    /** §tranche14-H : rafraîchit l'état « envoyé » au retour sur l'écran. */
    externalRefreshTick: Int = 0,
) {
    val context = LocalContext.current
    val motion = LocalAppMotion.current
    val visualProgress = animateFloatAsState(
        targetValue = if (row.fraction.isFinite()) row.fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(motion.duration(220)),
        label = "downloadProgress",
    )
    val isArchive = row.title.endsWith(".zip", true)
    // §max13d audit : un reste de planification ne doit pas masquer
    // l'état réel d'un terminé/échec (badge « Planifié » trompeur).
    val isScheduled = (row.scheduledAtEpochMs != null || row.error == "off_peak_wait") &&
        row.status in setOf(DownloadStatus.PAUSED.name, DownloadStatus.QUEUED.name)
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
                EsButton(
                    label = t("Enregistrer & reprendre"),
                    onClick = {
                        editLinkDialogOpen = false
                        onUpdateLink(editedUrl.trim())
                    },
                    enabled = editedUrl.trim().startsWith("http", ignoreCase = true),
                    disabledReason = if (editedUrl.trim().startsWith("http", ignoreCase = true)) {
                        null
                    } else {
                        t("Adresse http(s) requise")
                    },
                    role = EsButtonRole.Primary,
                    modifier = Modifier.testTag("download_edit_link_confirm"),
                )
            },
            dismissButton = {
                EsButton(
                    label = t("Annuler"),
                    onClick = { editLinkDialogOpen = false },
                    role = EsButtonRole.Ghost,
                )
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
            .esFocusMemoryItem("download:${row.id}")
            .esMenuKeyLongPress(onLongPress)
            .combinedClickable(
                onClick = {
                    when (DownloadsUi15Logic.cardTap(row.status, selecting)) {
                        DownloadsUi15Logic.CardTap.PLAY -> onPlay()
                        DownloadsUi15Logic.CardTap.DETAILS -> onDetails()
                        DownloadsUi15Logic.CardTap.TOGGLE_SELECTION -> onLongPress()
                    }
                },
                onLongClick = onLongPress,
            )
            .testTag("download_card_${row.id}"),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    androidx.compose.material3.Checkbox(
                        checked = selected,
                        onCheckedChange = { onLongPress() },
                        modifier = Modifier.testTag("download_select_${row.id}"),
                    )
                }
                if (!row.thumbUrl.isNullOrBlank()) {
                    SafeAsyncImage(
                        url = row.thumbUrl,
                        contentDescription = row.title,
                        modifier = Modifier.size(76.dp, 52.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop,
                        targetWidthDp = 76f, targetHeightDp = 52f,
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
                            row.title,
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
                        DownloadsUi15Logic.offlineBadge(row)?.let { badge ->
                            MetaBadgePill(
                                text = t(badge),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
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
                    EsIconButton(
                        icon = Icons.Filled.ArrowUpward,
                        contentDescription = t("Monter dans la file"),
                        onClick = onMoveUp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    EsIconButton(
                        icon = Icons.Filled.ArrowDownward,
                        contentDescription = t("Descendre dans la file"),
                        onClick = onMoveDown,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (row.status) {
                    DownloadStatus.DOWNLOADING.name, DownloadStatus.QUEUED.name,
                    DownloadStatus.PROBING.name, DownloadStatus.VERIFYING.name,
                    DownloadStatus.MERGING.name ->
                        EsIconButton(
                            icon = Icons.Filled.Pause,
                            contentDescription = t("Pause"),
                            onClick = onPause,
                            modifier = Modifier.testTag("download_pause_${row.id}"),
                        )
                    DownloadStatus.PAUSED.name ->
                        EsIconButton(
                            icon = if (isScheduled) Icons.Filled.Schedule else Icons.Filled.PlayArrow,
                            contentDescription = t("Reprendre"),
                            onClick = onResume,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("download_resume_${row.id}"),
                        )
                    DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name ->
                        EsIconButton(
                            icon = Icons.Filled.Refresh,
                            contentDescription = t("Réessayer"),
                            onClick = onResume,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("download_resume_${row.id}"),
                        )
                    DownloadStatus.COMPLETED.name -> {
                        if (isArchive) {
                            EsIconButton(
                                icon = Icons.Filled.FolderZip,
                                contentDescription = t("Extraire l'archive"),
                                onClick = onExtractArchive,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("download_extract_${row.id}"),
                            )
                        } else {
                            EsIconButton(
                                icon = Icons.Filled.PlayArrow,
                                contentDescription = t("Lire le fichier"),
                                onClick = onPlay,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("download_play_${row.id}"),
                            )
                        }
                        EsIconButton(
                            icon = Icons.Filled.Folder,
                            contentDescription = t("Déplacer dans un dossier"),
                            onClick = onMove,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("download_move_${row.id}"),
                        )
                    }
                    else -> {}
                }
                EsIconButton(
                    icon = if (row.status == DownloadStatus.COMPLETED.name) {
                        Icons.Filled.Delete
                    } else {
                        Icons.Filled.Close
                    },
                    contentDescription = t(DownloadsUi15Logic.cancelLabel(row.status)),
                    onClick = onCancel,
                    modifier = Modifier.testTag("download_cancel_${row.id}"),
                )
            }

            if (row.status == DownloadStatus.DOWNLOADING.name ||
                row.status == DownloadStatus.QUEUED.name ||
                row.status == DownloadStatus.PROBING.name ||
                row.status == DownloadStatus.VERIFYING.name ||
                row.status == DownloadStatus.MERGING.name ||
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

            // §tranche14-H : chip libellé « Hors de l'app » sur toutes les
            // variantes de carte, y compris terminé — l'ancien bouton icône
            // muette envoyait HLS/DASH/embed au système sans en-têtes.
            val externalKind = remember(row.sourceUrl, row.streamType) {
                ExternalDownloadSpec.classify(row.sourceUrl, row.streamType)
            }
            val externalSent = remember(row.id, externalRefreshTick, row.sourceUrl) {
                listOf(ExternalDownloadMethod.SYSTEM, ExternalDownloadMethod.OTHER_APP)
                    .any { method ->
                        val key = ExternalDownloadSpec.dedupeKey(
                            mediaId = row.mediaId,
                            episodeId = row.episodeId,
                            quality = row.quality,
                            language = row.language,
                            method = method,
                            url = row.sourceUrl,
                            fallbackTitle = if (row.mediaId.isNullOrBlank() &&
                                row.episodeId.isNullOrBlank()
                            ) {
                                row.title
                            } else {
                                ""
                            },
                        )
                        ExternalDownloadStore.lastSentAtMs(context, key) != null
                    }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EsChipAction(
                    label = t("Détails"),
                    icon = Icons.Filled.Info,
                    onClick = onDetails,
                    modifier = Modifier.testTag("download_details_${row.id}"),
                )
                if (externalKind != ExternalStreamKind.UNSUPPORTED &&
                    externalKind != ExternalStreamKind.LOCAL
                ) {
                    EsChipAction(
                        label = if (externalSent) {
                            t("Envoyé hors de l'app")
                        } else {
                            t("Hors de l'app")
                        },
                        icon = Icons.Filled.OpenInNew,
                        state = if (externalSent) {
                            EsButtonState.Success
                        } else {
                            EsButtonState.Normal
                        },
                        onClick = onExternal,
                        modifier = Modifier.testTag("download_external_${row.id}"),
                    )
                }
                if (row.status != DownloadStatus.COMPLETED.name) {
                    EsChipAction(
                        label = t("Rafraîchir le lien"),
                        icon = Icons.Filled.AutoFixHigh,
                        onClick = onRefreshLink,
                        modifier = Modifier.testTag("download_refresh_link_${row.id}"),
                    )
                    if (row.canSwitchServer) {
                        EsChipAction(
                            label = t("Serveur alternatif"),
                            icon = Icons.Filled.SwapHoriz,
                            onClick = onSwitchAlternativeServer,
                            modifier = Modifier.testTag("download_switch_server_${row.id}"),
                        )
                    }
                    EsChipAction(
                        label = t("Mettre à jour le lien"),
                        icon = Icons.Filled.Edit,
                        onClick = {
                            editedUrl = row.sourceUrl
                            editLinkDialogOpen = true
                        },
                        modifier = Modifier.testTag("download_edit_link_${row.id}"),
                    )
                    EsChipAction(
                        label = t("Heures creuses"),
                        icon = Icons.Filled.Schedule,
                        onClick = onScheduleOffPeak,
                        modifier = Modifier.testTag("download_schedule_offpeak_${row.id}"),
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
        rawError.startsWith("integrity:") ->
            "Fichier corrompu — vérification d'intégrité échouée, retélécharge-le."
        rawError == "off_peak_wait" -> "En attente des heures creuses"
        rawError == "charging_wait" -> "En attente de charge"
        rawError == "storage_wait" -> "En attente d'espace de stockage"
        // Code sentinelle interne inconnu : jamais affiché brut.
        Regex("^[a-z][a-z0-9_]*$").matches(rawError) ->
            "En attente (condition non remplie)"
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
    DownloadStatus.VERIFYING.name -> "Vérification…"
    DownloadStatus.MERGING.name -> "Assemblage…"
    DownloadStatus.CANCELLED.name -> "Annulé"
    else -> "État inconnu ($status)"
}
