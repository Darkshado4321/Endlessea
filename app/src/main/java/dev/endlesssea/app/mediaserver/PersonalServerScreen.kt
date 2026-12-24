package dev.endlesssea.app.mediaserver

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.player.PlayerActivity
import dev.endlesssea.app.ui.player.PlayerLaunchStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * §tranche15-E — bibliothèque du serveur personnel, de bout en bout :
 * bibliothèques du serveur, reprise, derniers ajouts, recherche,
 * fiche (synopsis, genres, progression), saisons/épisodes, lecture
 * dans le lecteur EndlessSea avec reprise du serveur, marquer vu.
 * Rien ici sans connexion préalable dans les Réglages.
 */
@Composable
fun PersonalServerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val client = remember { PersonalServerClient(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var session by remember { mutableStateOf(client.session()) }
    var libraries by remember { mutableStateOf<List<PersonalServerClient.Library>>(emptyList()) }
    var selectedLibrary by remember { mutableStateOf<PersonalServerClient.Library?>(null) }
    var resume by remember { mutableStateOf<List<PersonalServerClient.Item>>(emptyList()) }
    var latest by remember { mutableStateOf<List<PersonalServerClient.Item>>(emptyList()) }
    var items by remember { mutableStateOf<List<PersonalServerClient.Item>>(emptyList()) }
    var detail by remember { mutableStateOf<PersonalServerClient.Item?>(null) }
    var detailChildren by remember { mutableStateOf<List<PersonalServerClient.Item>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun fail(e: Throwable) {
        error = (e as? PersonalServerClient.ServerException)?.message
            ?: dev.endlesssea.core.net.OfflinePolicy.humanMessage(e)
        loading = false
    }

    fun loadHome() {
        val s = session ?: return
        loading = true
        error = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    Triple(client.libraries(s), client.resumeItems(s), client.latestItems(s))
                }
            }.onSuccess { (libs, res, lat) ->
                libraries = libs
                resume = res
                latest = lat
                loading = false
                if (selectedLibrary == null) {
                    libs.firstOrNull()?.let { lib ->
                        selectedLibrary = lib
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) { client.children(s, lib.id) }
                            }.onSuccess { items = it }.onFailure { fail(it) }
                        }
                    }
                }
            }.onFailure { fail(it) }
        }
    }

    fun openLibrary(lib: PersonalServerClient.Library) {
        val s = session ?: return
        selectedLibrary = lib
        detail = null
        loading = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { client.children(s, lib.id) } }
                .onSuccess { items = it; loading = false }
                .onFailure { fail(it) }
        }
    }

    fun openDetail(item: PersonalServerClient.Item) {
        val s = session ?: return
        loading = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val full = client.item(s, item.id)
                    val children = if (full.isContainer) {
                        client.children(s, full.id)
                    } else {
                        emptyList()
                    }
                    full to children
                }
            }.onSuccess { (full, children) ->
                detail = full
                detailChildren = children
                loading = false
            }.onFailure { fail(it) }
        }
    }

    fun play(item: PersonalServerClient.Item, queueItems: List<PersonalServerClient.Item>) {
        val s = session ?: return
        loading = true
        error = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { client.playbackLinks(s, item) }
            }.onSuccess { links ->
                loading = false
                val playable = queueItems.filter { it.isPlayable }
                    .ifEmpty { listOf(item) }
                PlayerLaunchStore.resolver = null
                PlayerLaunchStore.setQueue(
                    playable.map { ep ->
                        PlayerLaunchStore.QueueItem(
                            title = episodeTitle(ep),
                            episodeId = PersonalServerClient.episodeId(ep.id),
                            links = if (ep.id == item.id) links else emptyList(),
                            thumbnailUrl = ep.posterUrl,
                            season = ep.seasonNumber,
                            episodeNumber = ep.episodeNumber?.toFloat(),
                            durationMs = ep.runtimeMs,
                            positionMs = ep.resumeMs,
                            watched = ep.played,
                            mediaId = PersonalServerClient.mediaId(ep.id),
                        )
                    },
                    playable.indexOfFirst { it.id == item.id }.coerceAtLeast(0),
                )
                // Épisodes suivants : liens résolus à la demande auprès
                // du même serveur, jamais un autre.
                PlayerLaunchStore.resolver = { episodeId ->
                    val epItemId = episodeId.removePrefix("server-ep:")
                    val ep = playable.firstOrNull { it.id == epItemId } ?: item
                    withContext(Dispatchers.IO) { client.playbackLinks(s, ep) }
                }
                PlayerLaunchStore.set(
                    title = episodeTitle(item),
                    mediaId = PersonalServerClient.mediaId(item.id),
                    episodeId = PersonalServerClient.episodeId(item.id),
                    links = links,
                    startIndex = 0,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    startPositionMs = item.resumeMs,
                )
                context.startActivity(Intent(context, PlayerActivity::class.java))
            }.onFailure { fail(it) }
        }
    }

    LaunchedEffect(Unit) { if (session != null) loadHome() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(
                        t("Serveur personnel"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        session?.let {
                            "${it.serverName} · ${it.userName}"
                        } ?: t("Non connecté : renseignez votre serveur dans les Réglages."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onBack) { Text(t("Retour")) }
            }
        }
        if (session == null) {
            item {
                Text(
                    t(
                        "Aucun serveur par défaut. Dans Réglages → Téléchargements & réseau, " +
                            "saisissez l'adresse de votre serveur puis connectez-vous : " +
                            "vos bibliothèques apparaîtront ici, lisibles dans le lecteur.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return@LazyColumn
        }
        error?.let { message ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = { loadHome() }) { Text(t("Réessayer")) }
                    }
                }
            }
        }
        notice?.let { message ->
            item { Text(message, style = MaterialTheme.typography.bodyMedium) }
        }
        if (loading) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }

        val currentDetail = detail
        if (currentDetail != null) {
            item {
                TextButton(onClick = { detail = null; detailChildren = emptyList() }) {
                    Text(t("← Bibliothèque du serveur"))
                }
            }
            item {
                ServerDetailHeader(
                    client = client,
                    item = currentDetail,
                    onPlay = { play(currentDetail, detailChildren) },
                    onTogglePlayed = {
                        val s = session ?: return@ServerDetailHeader
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    client.setPlayed(s, currentDetail.id, !currentDetail.played)
                                    client.item(s, currentDetail.id)
                                }
                            }.onSuccess {
                                detail = it
                                notice = if (it.played) t("Marqué comme vu sur le serveur.")
                                else t("Marqué comme non vu sur le serveur.")
                            }.onFailure { fail(it) }
                        }
                    },
                )
            }
            if (detailChildren.isNotEmpty()) {
                item {
                    Text(
                        t("Épisodes et contenus"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(detailChildren, key = { it.id }) { child ->
                    ServerEpisodeRow(
                        client = client,
                        item = child,
                        onClick = {
                            if (child.isPlayable) play(child, detailChildren)
                            else openDetail(child)
                        },
                    )
                }
            }
            return@LazyColumn
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(t("Chercher sur le serveur"), maxLines = 1, softWrap = false) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("personal_server_search"),
                )
                Button(
                    enabled = query.isNotBlank() && !loading,
                    onClick = {
                        val s = session ?: return@Button
                        loading = true
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) { client.search(s, query) }
                            }.onSuccess { items = it; loading = false }
                                .onFailure { fail(it) }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(t("Chercher")) }
            }
        }
        if (libraries.isNotEmpty()) {
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    libraries.forEach { lib ->
                        FilterChip(
                            selected = selectedLibrary?.id == lib.id,
                            onClick = { openLibrary(lib) },
                            label = { Text(lib.name, maxLines = 1, softWrap = false) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }
        if (resume.isNotEmpty()) {
            item {
                Text(t("Reprendre"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(resume, key = { "resume-" + it.id }) { item ->
                        ServerPosterCard(client, item, Modifier.width(128.dp)) {
                            if (item.isPlayable) play(item, resume) else openDetail(item)
                        }
                    }
                }
            }
        }
        if (latest.isNotEmpty()) {
            item {
                Text(t("Derniers ajouts"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(latest, key = { "latest-" + it.id }) { item ->
                        ServerPosterCard(client, item, Modifier.width(128.dp)) { openDetail(item) }
                    }
                }
            }
        }
        item {
            Text(
                selectedLibrary?.name ?: t("Titres"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (items.isEmpty() && !loading) {
            item {
                Text(
                    t("Aucun titre ici pour le moment."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            val rows = (items.size + 2) / 3
            Box(Modifier.fillMaxWidth().height((rows.coerceAtLeast(1) * 210).dp)) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(items, key = { it.id }) { item ->
                        ServerPosterCard(client, item, Modifier.fillMaxWidth()) {
                            openDetail(item)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun episodeTitle(item: PersonalServerClient.Item): String {
    val prefix = listOfNotNull(
        item.seriesName,
        item.seasonNumber?.let { s ->
            item.episodeNumber?.let { e -> "S$s · E$e" }
        },
    ).joinToString(" — ")
    return if (prefix.isBlank()) item.title else "$prefix — ${item.title}"
}

@Composable
private fun ServerPoster(
    client: PersonalServerClient,
    item: PersonalServerClient.Item,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(item.posterUrl) {
        ImageRequest.Builder(context)
            .data(item.posterUrl)
            .size(360, 540)
            .addHeader("Authorization", client.authHeader())
            .crossfade(180)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = item.title,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    )
}

@Composable
private fun ServerPosterCard(
    client: PersonalServerClient,
    item: PersonalServerClient.Item,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier.clickable { onClick() }.testTag("personal_server_item_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ServerPoster(client, item, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        Text(
            item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(
                item.year?.toString(),
                item.communityRating?.let { "★ %.1f".format(it) },
                if (item.played) t("Vu") else null,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (item.progressFraction > 0f && !item.played) {
            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ServerEpisodeRow(
    client: PersonalServerClient,
    item: PersonalServerClient.Item,
    onClick: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() }
            .testTag("personal_server_episode_${item.id}"),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServerPoster(client, item, Modifier.width(64.dp).aspectRatio(2f / 3f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    episodeTitle(item),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        item.runtimeMs.takeIf { it > 0 }?.let { "${it / 60_000} min" },
                        if (item.played) t("Vu") else null,
                        item.childCount?.let { "$it contenu(s)" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.overview.isNotBlank()) {
                    Text(
                        item.overview,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.progressFraction > 0f && !item.played) {
                    LinearProgressIndicator(
                        progress = { item.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerDetailHeader(
    client: PersonalServerClient,
    item: PersonalServerClient.Item,
    onPlay: () -> Unit,
    onTogglePlayed: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ServerPoster(client, item, Modifier.width(128.dp).aspectRatio(2f / 3f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    listOfNotNull(
                        item.year?.toString(),
                        item.runtimeMs.takeIf { it > 0 }?.let { "${it / 60_000} min" },
                        item.communityRating?.let { "★ %.1f".format(it) },
                        item.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.progressFraction > 0f && !item.played) {
                    LinearProgressIndicator(
                        progress = { item.progressFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        t("Reprise à") + " ${item.resumeMs / 60_000} min",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (item.overview.isNotBlank()) {
            Text(item.overview, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.isPlayable) {
                Button(
                    onClick = onPlay,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("personal_server_play"),
                ) {
                    Text(if (item.resumeMs > 0) t("Reprendre la lecture") else t("Lire"))
                }
            }
            OutlinedButton(
                onClick = onTogglePlayed,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(if (item.played) t("Marquer non vu") else t("Marquer vu"))
            }
        }
    }
}
