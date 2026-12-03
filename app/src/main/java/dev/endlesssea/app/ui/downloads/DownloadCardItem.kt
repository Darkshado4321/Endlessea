package dev.endlesssea.app.ui.downloads

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.downloads.ExternalDownload
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.local.LocalVideoThumbnail
import dev.endlesssea.app.ui.motion.LocalAppMotion
import dev.endlesssea.core.model.DownloadStatus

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

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onPlay, onLongClick = onLongPress),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(12.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!row.thumbUrl.isNullOrBlank()) {
                    SafeAsyncImage(
                        url = row.thumbUrl,
                        contentDescription = row.title,
                        modifier = Modifier.size(72.dp, 48.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(10.dp))
                } else if (row.targetUri.isNotBlank()) {
                    LocalVideoThumbnail(
                        uri = row.targetUri,
                        bytes = row.totalBytes,
                        modifier = Modifier.size(72.dp, 48.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(t(row.title), style = MaterialTheme.typography.bodyLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(
                        row.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                        IconButton(onClick = onPause, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Pause, t("Pause")) }
                    DownloadStatus.PAUSED.name ->
                        IconButton(onClick = onResume, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.PlayArrow, t("Reprendre")) }
                    DownloadStatus.FAILED.name ->
                        IconButton(onClick = onResume, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Refresh, t("Réessayer"), tint = MaterialTheme.colorScheme.error)
                        }
                    DownloadStatus.COMPLETED.name -> {
                        if (isArchive) {
                            IconButton(onClick = onExtractArchive, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.FolderZip, t("Extraire l'archive"), tint = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.PlayArrow, t("Lire le fichier"), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = onMove, modifier = Modifier.size(48.dp)) {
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
                IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, t("Annuler")) }
            }
            if (row.status == DownloadStatus.DOWNLOADING.name || row.status == DownloadStatus.QUEUED.name ||
                row.status == DownloadStatus.PAUSED.name ||
                (row.status == DownloadStatus.FAILED.name && row.fraction > 0f)
            ) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { visualProgress.value }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(
                    row.progressLabel.ifBlank { statusLabel(row.status) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (row.error != null) {
                Text(row.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun statusLabel(status: String) = when (status) {
    DownloadStatus.QUEUED.name -> "En file"
    DownloadStatus.PROBING.name -> "Analyse du lien…"
    DownloadStatus.DOWNLOADING.name -> "Téléchargement…"
    DownloadStatus.PAUSED.name -> "En pause"
    DownloadStatus.FAILED.name -> "Échec"
    DownloadStatus.COMPLETED.name -> "Terminé"
    else -> status
}
