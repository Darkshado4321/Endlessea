package dev.endlesssea.app.ui.downloads

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.local.LocalMediaType
import dev.endlesssea.app.ui.components.GlassCard
import dev.endlesssea.app.ui.library.DownloadedEpisodeUi
import dev.endlesssea.app.ui.library.LibrarySource
import dev.endlesssea.app.ui.library.LibraryViewModel
import dev.endlesssea.app.ui.player.PlayerLaunchStore

/**
 * §telecharges-bibliotheque (conversation 7) — « fiche » d'une série construite
 * à partir des fichiers téléchargés : on y voit les épisodes réellement
 * présents sur l'appareil et on les lit **hors-ligne**, sans extension ni réseau.
 *
 * Un épisode isolé (téléchargé seul, sans fiche source) possède lui aussi sa
 * fiche : c'est une série d'un épisode.
 */
@Composable
fun DownloadedFolderScreen(
    folderKey: String,
    onBack: () -> Unit,
    viewModel: LibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    val group = state.downloadedGroups.firstOrNull { it.key == folderKey }
    val episodes = remember(state.downloadedEpisodes, folderKey) {
        viewModel.downloadedEpisodesOf(folderKey)
    }
    /** §gestion : épisode en attente de confirmation de suppression. */
    var confirmAllWatched by remember(folderKey) { mutableStateOf(false) }
    if (confirmAllWatched) {
        androidx.compose.material3.AlertDialog(onDismissRequest = { confirmAllWatched = false },
            title = { Text(t("Tout marquer vu ?")) },
            text = { Text("Les ${episodes.size} épisodes téléchargés seront marqués vus dans l'historique local, sans modifier le tracker.") },
            confirmButton = { TextButton(onClick = { viewModel.markDownloadedWatched(episodes); confirmAllWatched = false }) { Text(t("Confirmer")) } },
            dismissButton = { TextButton(onClick = { confirmAllWatched = false }) { Text(t("Annuler")) } })
    }
    var deleteCandidate by remember { mutableStateOf<DownloadedEpisodeUi?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("downloaded_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Retour"))
                    }
                    Text(
                        group?.title ?: t("Téléchargements"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    val localShape by dev.endlesssea.app.ui.components.UiTuning.localPosterShape.collectAsState()
                    val posterShape = dev.endlesssea.app.ui.details.posterShapeOf(localShape)
                    Box(
                        Modifier
                            .width(106.dp)
                            .height(154.dp)
                            .clip(posterShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        dev.endlesssea.app.SafeAsyncImage(
                            url = group?.posterUrl,
                            contentDescription = group?.title,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            group?.title ?: t("Téléchargements"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${episodes.size} · ${group?.humanSize ?: ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (group != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(t("Type"), style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LocalMediaType.options.forEach { option ->
                                    FilterChip(
                                        selected = group.mediaType == option.first,
                                        onClick = { viewModel.saveDownloadedMediaType(folderKey, group.mediaId, option.first) },
                                        label = { Text(option.second) },
                                    )
                                }
                            }
                        }
                        // §netto-automatique (conversation 10) : purge différée des
                        // vieux épisodes pour ne pas remplir la carte SD.
                        AutoCleanControls(viewModel)
                        Spacer(Modifier.height(8.dp))
                        if (episodes.isNotEmpty()) {
                            val next = viewModel.nextDownloaded(episodes) ?: episodes.first()
                            androidx.compose.material3.Button(
                                onClick = { playDownloaded(context, episodes, next, group?.title) },
                                modifier = Modifier.testTag("downloaded_play_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(t("Lire"), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    t("Épisodes téléchargés"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = { confirmAllWatched = true },
                    enabled = episodes.isNotEmpty(),
                    modifier = Modifier.testTag("downloaded_mark_watched_button"),
                ) { Text(t("Tout marquer vu")) }
            }
        }
        if (episodes.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Text(
                        t("Aucun fichier pour cette série : le téléchargement a peut-être été supprimé."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(episodes, key = { it.uri }) { episode ->
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f).clickable { playDownloaded(context, episodes, episode, group?.title) },
                    ) {
                        Text(
                            if (episode.episodeNumber != null) {
                                "Ép. ${episode.episodeNumber} · ${episode.displayName}"
                            } else {
                                episode.displayName
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            listOf(
                                episode.humanSize,
                                episode.quality.takeIf { it != "UNKNOWN" },
                                LibrarySource.label(episode.storageKind),
                            ).filterNotNull().joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { playDownloaded(context, episodes, episode, group?.title) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Lire")
                    }
                    // §gestion (conversation 7) : libérer l'espace d'un épisode
                    IconButton(onClick = { deleteCandidate = episode }) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer le téléchargement")
                    }
                }
            }
        }
    }

    // Confirmation : la suppression efface vraiment le fichier de l'appareil.
    deleteCandidate?.let { episode ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDownloadedEpisode(episode.taskId, episode.uri)
                    deleteCandidate = null
                }) { Text(dev.endlesssea.app.i18n.t("Supprimer")) }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text(dev.endlesssea.app.i18n.t("Annuler")) }
            },
            title = { Text(dev.endlesssea.app.i18n.t("Supprimer ce téléchargement ?")) },
            text = {
                Text(
                    "${episode.displayName} — ${episode.humanSize} libérés. " +
                        "Le fichier est effacé de l'appareil ; tu pourras le retélécharger plus tard.",
                )
            },
        )
    }
}

/**
 * §netto-automatique (conversation 10) : règle de purge des téléchargements
 * terminés, affichée sur la fiche — l'utilisateur voit ce qui disparaîtra et
 * peut vérifier immédiatement l'espace récupéré.
 */
@Composable
private fun AutoCleanControls(viewModel: LibraryViewModel) {
    val days by viewModel.autoCleanDays.collectAsState()
    var freeText by remember { mutableStateOf("") }
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                dev.endlesssea.app.i18n.t("Nettoyage auto : "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(0 to "jamais", 3 to "3 j", 7 to "7 j", 30 to "30 j").forEach { (value, label) ->
                Text(
                    dev.endlesssea.app.i18n.t(label),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (days == value) FontWeight.Bold else FontWeight.Normal,
                    color = if (days == value) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clickable { viewModel.setAutoCleanDays(value) },
                )
            }
        }
        TextButton(onClick = { viewModel.cleanNow { freeText = it } }) {
            Text(dev.endlesssea.app.i18n.t("Vérifier maintenant — ") + freeText.ifBlank { "calculer l'espace" })
        }
    }
}

/**
 * File de lecture d'un groupe téléchargé : l'épisode suivant est le fichier
 * suivant du dossier, exactement comme une série locale.
 */
fun nextDownloadedEpisode(
    episodes: List<dev.endlesssea.app.ui.library.DownloadedEpisodeUi>,
    history: List<dev.endlesssea.data.db.WatchHistoryEntity>,
): dev.endlesssea.app.ui.library.DownloadedEpisodeUi? {
    if (episodes.isEmpty()) return null
    val playable = episodes.map {
        dev.endlesssea.app.ui.details.PlayableEpisode(
            id = it.episodeId ?: it.uri,
            season = it.season,
            number = it.exactEpisodeNumber ?: it.episodeNumber?.toFloat() ?: 0f,
        )
    }
    val next = dev.endlesssea.app.ui.details.nextEpisodeToPlay(
        playable,
        history.map {
            dev.endlesssea.app.ui.details.WatchPoint(it.episodeId, it.positionMs, it.watched, it.updatedAt)
        },
    ) ?: return episodes.first()
    return episodes.firstOrNull { (it.episodeId ?: it.uri) == next.id } ?: episodes.first()
}

internal fun playDownloaded(
    context: android.content.Context,
    all: List<DownloadedEpisodeUi>,
    current: DownloadedEpisodeUi,
    seriesTitle: String? = null,
) {
    fun labelOf(ep: DownloadedEpisodeUi): String {
        val number = ep.exactEpisodeNumber?.toInt()?.takeIf { it > 0 } ?: ep.episodeNumber?.takeIf { it > 0 }
        val season = ep.season?.takeIf { it > 0 } ?: 1
        val series = seriesTitle?.takeIf { it.isNotBlank() }
        return when {
            series != null && number != null -> "$series S${season}E$number"
            series != null -> series
            else -> ep.displayName
        }
    }
    val links: (DownloadedEpisodeUi) -> List<dev.endlesssea.extensions.api.model.VideoLink> = { ep ->
        listOf(
            dev.endlesssea.extensions.api.model.VideoLink(
                url = ep.uri,
                streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
                server = "Téléchargement",
            ),
        )
    }
    PlayerLaunchStore.resolver = null
    PlayerLaunchStore.setQueue(
        all.map {
            PlayerLaunchStore.QueueItem(
                title = labelOf(it),
                // clé d'historique stable : l'id d'épisode de la fiche quand il existe
                episodeId = it.episodeId ?: it.uri,
                links = links(it),
                downloaded = true, mediaId = it.mediaId, thumbnailUrl = it.thumbnailUrl ?: it.uri,
                episodeNumber = it.exactEpisodeNumber, season = it.season, durationMs = it.durationMs,
            )
        },
        all.indexOfFirst { it.uri == current.uri }.coerceAtLeast(0),
    )
    PlayerLaunchStore.set(
        title = labelOf(current),
        mediaId = current.mediaId,
        episodeId = current.episodeId ?: current.uri,
        links = links(current),
        startIndex = 0,
    )
    dev.endlesssea.app.ui.player.PlayConfirm.request(labelOf(current)) {
        context.startActivity(Intent(context, dev.endlesssea.app.ui.player.PlayerActivity::class.java))
    }
}
