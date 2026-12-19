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
                val uri = task.targetUri.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (!dev.endlesssea.app.local.DownloadLocator.exists(context, uri)) return@mapNotNull null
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
            if (preferredEpisodeId != null && episodes.none { it.episodeId == preferredEpisodeId || it.uri == preferredEpisodeId }) {
                onMissing()
                return@safeLaunch
            }
            val history = runCatching { historyDao.observeForMedia(prefs.activeProfileId.value, mediaId).first() }.getOrDefault(emptyList())
            val next = nextDownloadedEpisode(episodes, history) ?: episodes.first()
            playDownloaded(context, episodes, next)
        }
    }
}
