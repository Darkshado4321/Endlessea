package dev.endlesssea.app.iptv

import android.content.Context
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.downloads.DownloadWorkCoordinator
import dev.endlesssea.app.ui.common.safeLaunch
import dev.endlesssea.app.ui.downloads.DownloadsUi15Logic
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.downloader.DownloadEngine
import dev.endlesssea.downloader.DownloadService
import java.io.File
import javax.inject.Inject

/**
 * §tranche15-B — téléchargement interne d'un fichier direct IPTV
 * (jamais un direct : refusé par [DownloadsUi15Logic.iptvDownloadable]).
 * Même chaîne que les fiches : tâche Room → moteur → service premier
 * plan → suivi dans l'écran Téléchargements. Aucun contenu par défaut :
 * l'URL vient de la liste de l'utilisateur.
 */
@HiltViewModel
class IptvDownloadViewModel @Inject constructor(
    private val downloads: DownloadEngine,
    private val prefs: AppPrefs,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    fun enqueue(channel: IptvChannel, onDone: (String) -> Unit, onError: (String) -> Unit) {
        if (!DownloadsUi15Logic.iptvDownloadable(channel.url)) {
            onError(
                DownloadsUi15Logic.iptvDownloadRefusal(channel.url)
                    ?: "Flux non téléchargeable comme fichier.",
            )
            return
        }
        safeLaunch {
            runCatching {
                val extension = channel.url.substringBefore('?')
                    .substringAfterLast('.', "mp4").lowercase()
                val fileName = FileNames.videoName(
                    channel.name.ifBlank { "Flux" },
                    movie = true,
                    year = null,
                    season = null,
                    episode = -1f,
                    episodeTitle = null,
                    quality = "",
                    language = "",
                    extension = extension,
                )
                val relDirs = listOf(
                    dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR,
                    "IPTV",
                    channel.group.ifBlank { "Chaînes" },
                )
                val dir = File(context.getExternalFilesDir(null), "EndlessSea")
                    .apply { mkdirs() }
                val task = DownloadTaskEntity(
                    id = "dl-${System.currentTimeMillis()}-iptv-" +
                        DownloadsUi15Logic.channelKey(channel.url).take(12),
                    mediaId = null,
                    episodeId = null,
                    url = channel.url,
                    headersJson = "{}",
                    server = "IPTV",
                    quality = "",
                    streamType = "DIRECT_FILE",
                    targetUri = File(dir, fileName).toURI().toString(),
                    fileName = fileName,
                    displayPath = (relDirs + fileName).joinToString("/"),
                    subtitlesJson = "[]",
                    status = "QUEUED",
                    profileId = prefs.activeProfileId.value,
                )
                downloads.enqueue(task)
                runCatching {
                    DownloadService.start(context, downloads)
                    DownloadWorkCoordinator.enqueueOrRefresh(
                        context = context,
                        policy = prefs.net.buildConstraintPolicy(
                            prefs.wifiOnly.value,
                            prefs.allowMobileData.value,
                        ),
                    )
                }
                fileName
            }.fold(
                onSuccess = { onDone(it) },
                onFailure = { onError(it.message ?: "Mise en file impossible.") },
            )
        }
    }
}
