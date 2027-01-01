package dev.endlesssea.app.ui.downloads

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.downloads.ExternalDownloadMethod
import dev.endlesssea.app.downloads.ExternalDownloadSpec
import dev.endlesssea.app.downloads.ExternalDownloadStore
import dev.endlesssea.app.downloads.ExternalStreamKind
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.EsButton
import dev.endlesssea.app.ui.components.EsButtonRole
import dev.endlesssea.app.ui.components.EsButtonState
import dev.endlesssea.app.ui.components.EsChipAction
import dev.endlesssea.app.ui.components.EsIconButton
import dev.endlesssea.app.ui.components.EsToggleButton
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.endlesssea.app.ui.focus.esFocusMemoryItem
import dev.endlesssea.app.ui.focus.esMenuKeyLongPress

/**
 * §es-063 — rangée dense des téléchargements et en-tête de groupe avec
 * jauge de stockage par titre. Actions identiques aux cartes :
 * pause/reprise/lecture/relance, appui long = suppression via la
 * confirmation existante de l'écran. Aucune action destructive nouvelle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DownloadDenseRow(
    row: DownloadRowUi,
    modifier: Modifier = Modifier,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onPlay: () -> Unit,
    onRetry: () -> Unit,
    onLongPress: () -> Unit,
    /** §tranche14-H : même chip extérieur que les cartes, variante dense incluse. */
    onExternal: () -> Unit = {},
    externalRefreshTick: Int = 0,
    selected: Boolean = false,
    selecting: Boolean = false,
    onDetails: () -> Unit = {},
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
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
            .testTag("download_dense_${row.id}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                androidx.compose.material3.Checkbox(
                    checked = selected,
                    onCheckedChange = { onLongPress() },
                    modifier = Modifier.testTag("download_dense_select_${row.id}"),
                )
            }
            SafeAsyncImage(
                url = row.thumbUrl,
                contentDescription = null,
                modifier = Modifier.size(width = 44.dp, height = 32.dp)
                    .clip(RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Crop,
                targetWidthDp = 44f,
                targetHeightDp = 32f,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        row.seriesTitle.takeIf { it.isNotBlank() },
                        DownloadsUi15Logic.offlineBadge(row)?.let { t(it) },
                        row.progressLabel.takeIf { it.isNotBlank() },
                        row.totalBytes.takeIf { it > 0 }
                            ?.let { DownloadsViewModel.formatBytes(it) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // §max13d audit : la rangée dense cachait la cause
                // d'échec/attente que la carte affiche.
                row.error?.takeIf { it != "off_peak_wait" }?.let { error ->
                    Text(
                        formatFriendlyDownloadError(error),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (row.status != "COMPLETED" && row.fraction > 0f) {
                    Spacer(Modifier.height(3.dp))
                    LinearProgressIndicator(
                        progress = { row.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }
            }
            // §tranche14-H : chip libellé, même action que les cartes.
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
            if (externalKind != ExternalStreamKind.UNSUPPORTED &&
                externalKind != ExternalStreamKind.LOCAL
            ) {
                EsChipAction(
                    label = if (externalSent) t("Envoyé") else t("Hors de l'app"),
                    icon = Icons.Filled.OpenInNew,
                    state = if (externalSent) {
                        EsButtonState.Success
                    } else {
                        EsButtonState.Normal
                    },
                    onClick = onExternal,
                    modifier = Modifier.testTag("download_external_${row.id}"),
                )
                Spacer(Modifier.width(4.dp))
            }
            when (row.status) {
                "DOWNLOADING", "QUEUED", "PROBING", "VERIFYING", "MERGING" -> EsIconButton(
                    icon = Icons.Filled.Pause,
                    contentDescription = t("Pause"),
                    onClick = onPause,
                    modifier = Modifier.testTag("download_dense_pause_${row.id}"),
                )
                "PAUSED" -> EsIconButton(
                    icon = Icons.Filled.PlayArrow,
                    contentDescription = t("Reprendre"),
                    onClick = onResume,
                    modifier = Modifier.testTag("download_dense_resume_${row.id}"),
                )
                "FAILED", "CANCELLED" -> EsIconButton(
                    icon = Icons.Filled.Refresh,
                    contentDescription = t("Relancer"),
                    onClick = onRetry,
                    modifier = Modifier.testTag("download_dense_retry_${row.id}"),
                )
                "COMPLETED" -> EsIconButton(
                    icon = Icons.Filled.PlayArrow,
                    contentDescription = t("Lire"),
                    onClick = onPlay,
                    modifier = Modifier.testTag("download_dense_play_${row.id}"),
                )
                else -> Spacer(Modifier.width(48.dp))
            }
        }
    }
}

/**
 * En-tête de groupe (grouped_title / grouped_season) : compteur exact,
 * jauge de la part de stockage du titre et espace libérable
 * (fichiers terminés uniquement, calculé par [DownloadsGrouping]).
 */
@Composable
internal fun DownloadGroupHeader(
    group: DownloadGroupUi,
    collapsed: Boolean,
    onToggle: () -> Unit,
    /** §es-115 : pause/reprise du groupe entier (titre ou saison). */
    onPauseGroup: (() -> Unit)? = null,
    onResumeGroup: (() -> Unit)? = null,
    /** §es-113 : opt-in auto-téléchargement de la série (null = sans mediaId). */
    autoOptIn: Boolean? = null,
    onAutoOptIn: ((Boolean) -> Unit)? = null,
    /** §tranche15-B : reprendre hors-ligne (OfflineResumeViewModel branché). */
    onResumeOffline: (() -> Unit)? = null,
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        modifier = Modifier.fillMaxWidth().testTag("download_group_${group.key}"),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${if (collapsed) "▸" else "▾"} ${group.title} · ${group.count}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (group.totalBytes > 0L) {
                    Text(
                        DownloadsViewModel.formatBytes(group.totalBytes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onPauseGroup != null || onResumeGroup != null || (autoOptIn != null && onAutoOptIn != null) || onResumeOffline != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onPauseGroup != null) {
                        EsButton(
                            label = t("Pause du groupe"),
                            onClick = onPauseGroup,
                            role = EsButtonRole.Ghost,
                            modifier = Modifier.testTag("download_group_pause_${group.key}"),
                        )
                    }
                    if (onResumeGroup != null) {
                        EsButton(
                            label = t("Reprendre le groupe"),
                            onClick = onResumeGroup,
                            role = EsButtonRole.Ghost,
                            modifier = Modifier.testTag("download_group_resume_${group.key}"),
                        )
                    }
                    if (onResumeOffline != null && group.completedCount > 0) {
                        EsButton(
                            label = t("Reprendre hors ligne"),
                            onClick = onResumeOffline,
                            role = EsButtonRole.Secondary,
                            modifier = Modifier.testTag("download_group_resume_offline_${group.key}"),
                        )
                    }
                    if (autoOptIn != null && onAutoOptIn != null) {
                        EsToggleButton(
                            label = t("Auto"),
                            selectedLabel = t("Auto : activé"),
                            selected = autoOptIn,
                            onClick = { onAutoOptIn(!autoOptIn) },
                            modifier = Modifier.testTag("download_group_auto_${group.key}"),
                        )
                    }
                }
            }
            if (group.releasableBytes > 0L) {
                LinearProgressIndicator(
                    progress = { group.storageShare },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                )
                Text(
                    "${DownloadsViewModel.formatBytes(group.releasableBytes)} " +
                        t("libérable") +
                        " · ${group.completedCount}/${group.count} " + t("terminé(s)"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
