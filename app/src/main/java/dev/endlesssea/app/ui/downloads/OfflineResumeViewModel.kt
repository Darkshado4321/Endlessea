package dev.endlesssea.app.ui.downloads

import dev.endlesssea.app.ui.common.safeLaunch

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.ui.library.DownloadedEpisodeUi
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.data.db.EpisodeDao
import dev.endlesssea.data.db.WatchHistoryDao
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lance un fichier déjà téléchargé au lieu d'ouvrir seulement l'affiche. */
@HiltViewModel
class OfflineResumeViewModel @Inject constructor(
    private val downloadsDao: DownloadsDao,
    private val historyDao: WatchHistoryDao,
    private val episodeDao: EpisodeDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    fun play(mediaId: String, preferredEpisodeId: String? = null, onMissing: () -> Unit) {
        if (mediaId.isBlank()) {
            onMissing()
            return
        }
        safeLaunch {
            val episodes = downloadsDao.completedForMedia(mediaId).mapNotNull { task ->
                // §max13d audit : même résolution que l'écran
                // Téléchargements — un dossier déplacé (interne -> SD)
                // ne doit pas rendre l'épisode introuvable ici seulement.
                val uri = dev.endlesssea.app.local.DownloadLocator.resolve(
                    context, task.targetUri, task.fileName,
                    listOfNotNull(prefs.storageRoot.value) + prefs.storageHistory.value,
                )?.takeIf {
                    dev.endlesssea.app.local.DownloadLocator.isPlayable(context, it)
                } ?: return@mapNotNull null
                val fileName = task.fileName.removeSuffix(".part")
                val ep = task.episodeId?.let { episodeDao.byId(it) }
                DownloadedEpisodeUi(
                    groupKey = mediaId,
                    uri = uri,
                    fileName = fileName,
                    displayName = ep?.title?.takeIf { it.isNotBlank() } ?: fileName,
                    episodeNumber = dev.endlesssea.app.local.LocalVideos.episodeNumber(fileName),
                    sizeBytes = task.totalBytes,
                    quality = task.quality,
                    mediaId = task.mediaId,
                    episodeId = task.episodeId,
                    taskId = task.id,
                    season = ep?.season ?: dev.endlesssea.app.local.LocalVideos.episodeSeason(fileName),
                    exactEpisodeNumber = ep?.number
                        ?: dev.endlesssea.app.local.LocalVideos.episodeNumber(fileName)?.toFloat(),
                    durationMs = ep?.durationMs ?: 0L,
                    thumbnailUrl = ep?.thumbnailUrl,
                )
            }
            if (episodes.isEmpty()) {
                onMissing()
                return@safeLaunch
            }
            // Épisode explicitement demandé : le jouer, pas la reprise.
            // Avant, il était seulement validé puis ignoré, et la lecture
            // partait sur l'épisode en cours ou le premier non vu.
            val preferred = preferredEpisodeId?.let { wanted ->
                episodes.firstOrNull { it.episodeId == wanted || it.uri == wanted }
            }
            if (preferredEpisodeId != null && preferred == null) {
                onMissing()
                return@safeLaunch
            }
            val history = runCatching { historyDao.observeForMedia(prefs.activeProfileId.value, mediaId).first() }.getOrDefault(emptyList())
            val next = preferred ?: nextDownloadedEpisode(episodes, history) ?: episodes.first()
            playDownloaded(context, episodes, next)
        }
    }
}
