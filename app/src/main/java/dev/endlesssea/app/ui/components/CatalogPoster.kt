package dev.endlesssea.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.ui.search.SearchItemUi

/** Titles never share the poster's badge area. One status line maximum. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CatalogPoster(item: SearchItemUi, onClick: () -> Unit, offline: Boolean = false,
    caption: String? = null, videoPoster: Boolean = false, onLongClick: (() -> Unit)? = null,
    local: Boolean = false, shapeKind: String? = null, originLabel: String? = null) {
    val downloaded by DownloadedRegistry.ids.collectAsState()
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        val catalogShape by UiTuning.posterShape.collectAsState()
        val localShape by UiTuning.localPosterShape.collectAsState()
        val cardStyle by UiTuning.cardStyle.collectAsState()
        val resolvedShape = shapeKind ?: when {
            local && localShape == catalogShape -> localShape
            local -> cardStyleShape(cardStyle)
            else -> catalogShape
        }
        val posterShape = dev.endlesssea.app.ui.details.posterShapeOf(resolvedShape)
        val posterAspect = dev.endlesssea.app.ui.details.posterAspectOf(resolvedShape)
        Box(Modifier.fillMaxWidth().aspectRatio(posterAspect).clip(posterShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)) {
            Icon(Icons.Default.Movie,null,Modifier.align(Alignment.Center).size(36.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            if(videoPoster && item.posterUrl != null) dev.endlesssea.app.ui.local.LocalVideoThumbnail(item.posterUrl,0L,Modifier.fillMaxSize())
            else coil.compose.AsyncImage(item.posterUrl, item.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            val isOffline = offline || item.id in downloaded
            if (isOffline || !originLabel.isNullOrBlank()) Surface(Modifier.align(Alignment.TopEnd).padding(7.dp),
                shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        if (local && originLabel != "Téléchargé") Icons.Default.Folder else Icons.Default.DownloadDone,
                        originLabel ?: "Disponible hors ligne",
                        Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (!originLabel.isNullOrBlank()) {
                        Text(
                            originLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Text(dev.endlesssea.app.i18n.t(item.title), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge.copy(hyphens = androidx.compose.ui.text.style.Hyphens.None),
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!caption.isNullOrBlank()) Text(dev.endlesssea.app.i18n.t(caption), Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun cardStyleShape(style: String): String = when (style) {
    "minimal_exotic" -> "square"
    "modern" -> "wide"
    else -> "portrait"
}
