package dev.endlesssea.app.ui.details

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.NewsArticle
import dev.endlesssea.app.tracking.ThemeSong
import dev.endlesssea.app.tracking.TitleExtras
import dev.endlesssea.app.ui.components.GlassCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EXTRA_DAY = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.FRENCH)

/**
 * Opening, ending, bande-annonce et qualités restent dans l'application.
 * Les articles s'ouvrent dans une feuille interne, pas dans le navigateur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleExtrasPanel(
    extras: TitleExtras,
    onPlay: (String, String) -> Unit,
    onDownload: (String, String) -> Unit = { _, _ -> },
    onDownloadThemes: () -> Unit = {},
) {
    if (!extras.loading && !extras.hasContent && extras.error == null) return
    var article by remember { mutableStateOf<NewsArticle?>(null) }
    var visibleOpenings by remember(extras.openings.size) {
        mutableStateOf(minOf(6, extras.openings.size))
    }
    var visibleEndings by remember(extras.endings.size) {
        mutableStateOf(minOf(6, extras.endings.size))
    }
    var visibleNews by remember(extras.news.size) {
        mutableStateOf(minOf(4, extras.news.size))
    }
    article?.let { chosen ->
        InAppWebSheet(chosen.title, chosen.url, chosen.summary) { article = null }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("Autour du titre"), style = MaterialTheme.typography.titleMedium)
        Text(
            t("Lecture dans l'application"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (extras.loading) {
            Text(t("Chargement des métadonnées…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        extras.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        extras.nextEpisode?.let { episode ->
            val whenLabel = extras.nextAiringAtEpochSec?.let { epoch ->
                Instant.ofEpochSecond(epoch).atZone(ZoneId.systemDefault()).format(EXTRA_DAY)
            }
            GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                Column {
                    Text(t("Prochain épisode"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Ép. $episode" + (whenLabel?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        if (extras.openings.isNotEmpty() || extras.endings.isNotEmpty()) {
            TextButton(onClick = onDownloadThemes) { Text(dev.endlesssea.app.i18n.t("Télécharger openings et endings")) }
        }
        extras.trailerUrl?.let { url ->
            PlayableExtraCard(
                badge = t("Bande-annonce"),
                title = t("Bande-annonce"),
                subtitle = t("Lecteur intégré"),
                imageUrl = TrailerUrls.thumbnail(url),
                qualities = emptyList(),
                directUrl = url,
                onPlay = { onPlay(url, "Bande-annonce") },
                onDownload = { onDownload("Bande-annonce", it) },
            )
        }
        if (extras.openings.isNotEmpty()) {
            Text(t("Opening"), style = MaterialTheme.typography.titleSmall)
            extras.openings.take(visibleOpenings).forEach { song ->
                ThemeCard(song, onPlay, onDownload)
            }
            if (visibleOpenings < extras.openings.size) {
                TextButton(
                    onClick = {
                        visibleOpenings =
                            (visibleOpenings + 6).coerceAtMost(extras.openings.size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("Afficher la suite") + " (${extras.openings.size - visibleOpenings})")
                }
            }
        }
        if (extras.endings.isNotEmpty()) {
            Text(t("Ending"), style = MaterialTheme.typography.titleSmall)
            extras.endings.take(visibleEndings).forEach { song ->
                ThemeCard(song, onPlay, onDownload)
            }
            if (visibleEndings < extras.endings.size) {
                TextButton(
                    onClick = {
                        visibleEndings =
                            (visibleEndings + 6).coerceAtMost(extras.endings.size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("Afficher la suite") + " (${extras.endings.size - visibleEndings})")
                }
            }
        }
        if (extras.news.isNotEmpty()) {
            Text(t("Actualités"), style = MaterialTheme.typography.titleSmall)
            extras.news.take(visibleNews).forEach { item ->
                GlassCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        item.imageUrl?.let { imageUrl ->
                            dev.endlesssea.app.SafeAsyncImage(
                                url = imageUrl,
                                contentDescription = null,
                                modifier = Modifier.width(76.dp).height(92.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop,
                                targetWidthDp = 76f,
                                targetHeightDp = 92f,
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(dev.endlesssea.app.i18n.t(item.title), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (item.summary.isNotBlank()) {
                                Text(item.summary, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { article = item }) { Text(t("Lire ici")) }
                        }
                    }
                }
            }
            if (visibleNews < extras.news.size) {
                TextButton(
                    onClick = {
                        visibleNews = (visibleNews + 4).coerceAtMost(extras.news.size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("Afficher la suite") + " (${extras.news.size - visibleNews})")
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(song: ThemeSong, onPlay: (String, String) -> Unit, onDownload: (String, String) -> Unit) {
    val label = buildString {
        append(if (song.kind == "OP") "Opening" else "Ending")
        song.sequence?.let { append(" $it") }
    }
    PlayableExtraCard(
        badge = label,
        title = song.title,
        subtitle = song.artist ?: if (song.videoUrl == null) "Métadonnées seulement" else "Fichier intégré",
        imageUrl = null,
        qualities = song.qualities,
        onPlay = { url -> onPlay(url, label) },
        onDownload = { url -> onDownload("${song.kind} ${song.title}", url) },
        directUrl = song.videoUrl,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayableExtraCard(
    badge: String,
    title: String,
    subtitle: String,
    imageUrl: String?,
    qualities: List<dev.endlesssea.app.tracking.ThemeVideo>,
    onPlay: (String) -> Unit,
    onDownload: (String) -> Unit = {},
    directUrl: String? = null,
) {
    val playable = qualities.firstOrNull()?.url ?: directUrl
    var chosen by remember(qualities) { mutableStateOf(playable) }
    GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(12.dp)) {
        Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!imageUrl.isNullOrBlank()) {
                dev.endlesssea.app.SafeAsyncImage(
                    imageUrl, title,
                    Modifier.width(92.dp).height(56.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                    targetWidthDp = 92f, targetHeightDp = 56f,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(badge, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(dev.endlesssea.app.i18n.t(title), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(dev.endlesssea.app.i18n.t(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (qualities.size > 1) {
            Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                qualities.forEach { video ->
                    FilterChip(selected = chosen == video.url, onClick = { chosen = video.url }, label = { Text(dev.endlesssea.app.i18n.t(video.label), maxLines = 1, softWrap = false) })
                }
            }
        }
        val target = chosen ?: playable
        if (target != null) {
            Row {
                TextButton(onClick = { onPlay(target) }) { Text(t("Lire")) }
                val file = dev.endlesssea.app.downloads.ExtraFiles.directUrl(target) ?: dev.endlesssea.app.downloads.ExtraFiles.directUrl(directUrl)
                if (file != null) TextButton(onClick = { onDownload(file) }) { Text(dev.endlesssea.app.i18n.t("Télécharger")) }
                else Text(dev.endlesssea.app.i18n.t("Pas de fichier direct"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
        }
        }
    }
}

@Composable
fun InAppWebSheet(title: String, url: String, summary: String, onDismiss: () -> Unit) {
    var body by androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf("") }
    var loading by androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf(url.startsWith("https://")) }
    androidx.compose.runtime.LaunchedEffect(url) {
        if (!url.startsWith("https://")) { loading = false; return@LaunchedEffect }
        body = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { readableArticle(url) }.getOrDefault("")
        }
        loading = false
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxWidth().heightIn(min = 280.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(dev.endlesssea.app.i18n.t(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(t("Fermer")) }
                }
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Column(Modifier.fillMaxWidth().heightIn(max = dev.endlesssea.app.ui.components.dialogContentMaxHeight(640.dp)).verticalScroll(rememberScrollState())) {
                        if (summary.isNotBlank()) {
                            Text(summary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 12.dp))
                        }
                        if (loading) {
                            Text(t("Chargement du texte…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (body.isNotBlank()) {
                            Text(body, style = MaterialTheme.typography.bodyLarge)
                        } else if (summary.isBlank()) {
                            Text(t("Cet article n'a pas de texte lisible."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun readableArticle(url: String): String {
    // §chantier-M : client partagé (hors-ligne strict, cookies, DNS) —
    // un client neuf contournait le mode strict.
    val client = dev.endlesssea.core.net.HttpClients.baseBuilder()
        .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    val html = client.newCall(
        okhttp3.Request.Builder().url(url).header("User-Agent", "EndlessSea").build()
    ).execute().use { response ->
        if (!response.isSuccessful) return ""
        response.body?.string().orEmpty()
    }
    val stripped = html
        .replace(Regex("(?is)<script.*?</script>"), " ")
        .replace(Regex("(?is)<style.*?</style>"), " ")
        .replace(Regex("(?is)<(iframe|video|audio|object|embed)[^>]*>"), " ")
        .replace(Regex("(?is)<br */?>"), "\n")
        .replace(Regex("(?is)</p>"), "\n\n")
        .replace(Regex("(?is)<[^>]+>"), " ")
        .let { dev.endlesssea.core.text.HtmlEntities.decodeRequired(it) }
        // L'espace insecable vient de &nbsp;: on le ramene a une espace
        // ordinaire pour que la compression des blancs ci-dessous le voie.
        .replace('\u00A0', ' ')
        .replace(Regex("[ \t]{2,}"), " ")
        .trim()
    return stripped.take(6000)
}
