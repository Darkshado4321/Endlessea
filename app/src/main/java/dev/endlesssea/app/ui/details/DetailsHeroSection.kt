package dev.endlesssea.app.ui.details

import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.request.ImageRequest
import dev.endlesssea.app.SafeAsyncImage
import dev.endlesssea.app.i18n.AppText
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.TitleExtras
import dev.endlesssea.app.ui.components.EsLoadingIndicator
import dev.endlesssea.app.ui.components.ExpandableText
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.extensions.api.model.CharacterCredit
import dev.endlesssea.extensions.api.model.MediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DetailsHeroBackdrop(
    details: MediaDetails?,
    posterGlow: Color,
) {
    val bg = MaterialTheme.colorScheme.background
    val blurOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(Modifier.fillMaxWidth().height(430.dp)) {
        (details?.bannerUrl ?: details?.posterUrl)?.let { img ->
            SafeAsyncImage(
                url = img,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .then(if (blurOk) Modifier.blur(24.dp) else Modifier)
                    .graphicsLayer(alpha = 0.88f),
                contentScale = ContentScale.Crop,
            )
        }
        Canvas(Modifier.fillMaxWidth().height(360.dp)) {
            drawCircle(
                posterGlow.copy(alpha = 0.34f),
                radius = size.width * 0.36f,
                center = Offset(size.width * 0.82f, size.height * 0.28f),
            )
            drawCircle(
                posterGlow.copy(alpha = 0.20f),
                radius = size.width * 0.32f,
                center = Offset(size.width * 0.14f, size.height * 0.72f),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(430.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(bg.copy(alpha = 0.12f), bg.copy(alpha = 0.58f), bg.copy(alpha = 0.94f), bg),
                    ),
                ),
        )
    }
}

@Composable
internal fun DetailsFloatingTopBar(
    isLocal: Boolean,
    mediaId: String,
    detailsUrl: String?,
    hasTrackerLink: Boolean,
    privateOn: Boolean,
    onBack: () -> Unit,
    onOpenTracking: () -> Unit,
    onTogglePrivate: () -> Unit,
    onOpenParams: () -> Unit,
    onShare: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImmersiveCircleButton(onClick = onBack, tag = "details_back_button") {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Retour"), tint = Color.White)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ImmersiveCircleButton(onClick = onOpenParams, tag = "details_params_button") {
                Icon(Icons.Filled.Tune, t("Paramètres de la fiche"), tint = Color.White)
            }
            ImmersiveCircleButton(onClick = onOpenTracking, tag = "details_tracker_button") {
                Icon(
                    Icons.Filled.Bookmark,
                    t("Suivi"),
                    tint = if (hasTrackerLink) MaterialTheme.colorScheme.primary else Color.White,
                )
            }
            ImmersiveCircleButton(onClick = onTogglePrivate, tag = "details_private_button") {
                Icon(
                    if (privateOn) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    t(if (privateOn) "Lecture privée activée" else "Lecture privée"),
                    tint = Color.White,
                )
            }
            if (!isLocal && mediaId.isNotBlank()) {
                ImmersiveCircleButton(onClick = onShare, tag = "details_share_button") {
                    Icon(Icons.Filled.Share, t("Partager la fiche"), tint = Color.White)
                }
            }
            detailsUrl?.takeIf { it.startsWith("http") }?.let { url ->
                ImmersiveCircleButton(onClick = { onOpenBrowser(url) }, tag = "details_browser_button") {
                    Icon(Icons.Filled.Public, t("Ouvrir dans le navigateur"), tint = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun DetailsHeroHeader(
    state: DetailsUiState,
    posterGlow: Color,
    isLocal: Boolean,
) {
    val studioSubtitle = state.details?.studios?.filter { it.isNotBlank() }?.take(2)?.joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box {
            Canvas(Modifier.size(width = 138.dp, height = 200.dp)) {
                drawCircle(
                    color = posterGlow.copy(alpha = 0.36f),
                    radius = size.minDimension * 0.56f,
                    center = center,
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            ) {
                SafeAsyncImage(
                    url = state.details?.posterUrl,
                    contentDescription = state.details?.title,
                    modifier = Modifier.size(width = 124.dp, height = 184.dp),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
            ExpandableText(
                text = state.details?.title ?: t("Chargement de la fiche…"),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 3,
                dialogTitle = t("Titre complet"),
            )
            if (!studioSubtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = studioSubtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOfNotNull(
                    state.details?.rating?.let { "%.1f ★".format(it) },
                    state.details?.status?.takeIf { it.name != "UNKNOWN" }?.let { t(mediaStatusLabel(it.name)) },
                    state.details?.type?.name?.lowercase()?.replaceFirstChar { it.uppercase() },
                    state.details?.year?.toString(),
                    state.details?.episodeCount?.takeIf { it > 0 }?.let { "$it ép." }
                        ?: state.episodes.size.takeIf { it > 0 }?.let { "$it ép." },
                    if (isLocal) t("Local") else null,
                ).forEach { MetaPill(it) }
            }
            if (state.inLibrary) {
                Spacer(Modifier.height(8.dp))
                MetaPill(watchStatusLabel(state.libraryStatus), accent = true)
            }
        }
    }
}

@Composable
internal fun DetailsActionBar(
    state: DetailsUiState,
    isLocal: Boolean,
    playTargetAvailable: Boolean,
    onToggleLibrary: () -> Unit,
    onShowMetadata: () -> Unit,
    onShowTracking: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenParams: () -> Unit,
    onPlayMain: () -> Unit,
    onBatchDownload: () -> Unit,
    onSearchSources: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val playLabel = playButtonLabel(state)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onPlayMain,
                enabled = playTargetAvailable || state.deviceFiles.isNotEmpty(),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1.45f).height(54.dp).testTag("details_play_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(playLabel, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            if (state.episodes.size > 1 && !isLocal) {
                OutlinedButton(
                    onClick = onBatchDownload,
                    enabled = !state.batchRunning,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f).height(54.dp).testTag("details_batch_download_button"),
                ) {
                    if (state.batchRunning) {
                        EsLoadingIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(t("Tout"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            } else if (isLocal && !state.details?.title.isNullOrBlank()) {
                OutlinedButton(
                    onClick = onSearchSources,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.weight(1f).height(54.dp),
                ) {
                    Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Sources"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        GlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onToggleLibrary,
                    shape = RoundedCornerShape(20.dp),
                    color = if (state.inLibrary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = if (state.inLibrary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("details_library_toggle"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(if (state.inLibrary) Icons.Filled.Check else Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                        Text(
                            t(if (state.inLibrary) "Dans ma liste" else "Ajouter"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (state.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            t("Favori"),
                            tint = if (state.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onShowMetadata, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Info, t("Métadonnées"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onShowTracking, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Bookmark, t("Suivi"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onOpenParams, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Tune, t("Paramètres de la fiche"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailsMetadataSections(
    details: MediaDetails?,
    extras: TitleExtras,
    onOpenExtras: () -> Unit,
    onOpenTrailer: (String) -> Unit,
) {
    var synopsisExpanded by remember { mutableStateOf(false) }
    var peopleOpen by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        details?.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Column {
                    Text(t("Synopsis"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (synopsisExpanded) 40 else 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { synopsisExpanded = !synopsisExpanded },
                    )
                    Row(
                        Modifier.clickable { synopsisExpanded = !synopsisExpanded }.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            t(if (synopsisExpanded) "Réduire" else "Lire la suite"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            if (synopsisExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (!details?.genres.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(details?.genres.orEmpty()) { genre -> MetaPill(genre, accent = true) }
            }
        }

        val studios = details?.studios?.filter { it.isNotBlank() }.orEmpty()
        if (studios.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                MetaPill(studios.take(3).joinToString(", "))
            }
        }

        val trailer = details?.trailerUrl ?: extras.trailerUrl
        val hasExtras = extras.openings.isNotEmpty() || extras.endings.isNotEmpty() ||
            extras.news.isNotEmpty() || extras.themes.isNotEmpty()
        if (hasExtras || !trailer.isNullOrBlank() || extras.loading) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasExtras || extras.loading) {
                    OutlinedButton(onClick = onOpenExtras, modifier = Modifier.weight(1f)) {
                        Text(t("Génériques"), maxLines = 1, softWrap = false)
                    }
                }
                if (!trailer.isNullOrBlank()) {
                    OutlinedButton(onClick = { onOpenTrailer(trailer) }, modifier = Modifier.weight(1f)) {
                        Text(t("Bande-annonce"), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        val characters = details?.characters.orEmpty()
        if (characters.isNotEmpty()) {
            TextButton(onClick = { peopleOpen = !peopleOpen }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(t("Personnages (${characters.size})"), maxLines = 1, softWrap = false)
            }
            if (peopleOpen) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(characters) { credit -> CharacterCard(credit) }
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(credit: CharacterCredit) {
    GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                SafeAsyncImage(
                    url = credit.imageUrl,
                    contentDescription = credit.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(t(credit.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val va = buildString {
                    credit.voiceActor?.let { append("VA : $it") }
                    credit.voiceActorLang?.let { if (isNotEmpty()) append(" ($it)") else append(it) }
                }
                if (va.isNotBlank()) {
                    Text(va, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (credit.role.isNotBlank()) {
                    Text(credit.role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
internal fun MetaPill(text: String, accent: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            (if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline)
                .copy(alpha = 0.25f),
        ),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun ImmersiveCircleButton(
    onClick: () -> Unit,
    tag: String = "",
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize()
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.44f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

internal fun mediaStatusLabel(name: String) = when (name) {
    "ONGOING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "UPCOMING" -> "À venir"
    "HIATUS" -> "Pause"
    "CANCELLED" -> "Arrêté"
    else -> name
}

internal fun playButtonLabel(state: DetailsUiState): String {
    val target = state.episodes.firstOrNull { it.id == state.resumeEpisodeId }
    val french = if (target != null && state.resumeHasProgress && state.resumePositionMs != null) "Continuer" else "Lire"
    return AppText.tr(french)
}

internal suspend fun extractPosterColor(context: Context, url: String?): Color? {
    if (url.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val req = ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
            val drawable = ImageLoader(context).execute(req).drawable
            val bmp = (drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            val step = (bmp.width / 16).coerceAtLeast(1)
            val stepY = (bmp.height / 16).coerceAtLeast(1)
            var x = 0
            while (x < bmp.width) {
                var y = 0
                while (y < bmp.height) {
                    val c = bmp.getPixel(x, y)
                    r += android.graphics.Color.red(c)
                    g += android.graphics.Color.green(c)
                    b += android.graphics.Color.blue(c)
                    n += 1
                    y += stepY
                }
                x += step
            }
            if (n == 0) null else Color(minOf(255, (r / n).toInt()), minOf(255, (g / n).toInt()), minOf(255, (b / n).toInt()))
        }.getOrNull()
    }
}

internal fun shareDraftText(title: String, mediaId: String, pageUrl: String?): String {
    val link = mediaShareLink(mediaId)
    val page = pageUrl?.takeIf { it.startsWith("http") }
    return listOfNotNull(title, page, link).joinToString("\n")
}

internal fun sharePoster(context: Context, title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }
    context.startActivity(Intent.createChooser(intent, "Partager l'affiche"))
}

internal fun downloadPoster(context: Context, title: String, url: String) {
    runCatching {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        val clean = title.replace(Regex("[^\\p{L}0-9._-]+"), "_").take(60)
        val req = android.app.DownloadManager.Request(Uri.parse(url))
            .setTitle("Affiche — $title")
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_PICTURES, "EndlessSea/$clean.jpg")
        dm.enqueue(req)
        Toast.makeText(context, "Affiche enregistrée dans Android ▸ Images/EndlessSea", Toast.LENGTH_LONG).show()
    }.onFailure {
        Toast.makeText(context, "Téléchargement de l'affiche impossible", Toast.LENGTH_LONG).show()
    }
}

internal fun openExternal(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
