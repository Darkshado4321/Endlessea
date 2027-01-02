package dev.endlesssea.app.ui.details

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dev.endlesssea.app.local.DownloadLocator
import dev.endlesssea.app.local.LocalLibraryCache
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.data.db.WatchHistoryEntity
import dev.endlesssea.downloader.DownloadEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Fichiers vidéo présents sur l'appareil (téléchargements gérés + fichiers
 * détectés), et calcul de la reprise de lecture. Sorti de [DetailsViewModel]
 * parce que ce sont des règles, pas de l'état Compose.
 */
internal object DetailsDeviceFiles {

    /** Téléchargements terminés qui existent encore réellement sur le disque. */
    suspend fun scan(context: Context, mediaId: String, downloadsDao: DownloadsDao): List<DeviceFileUi> =
        downloadsDao.completedForMedia(mediaId).mapNotNull { t ->
            if (!DownloadLocator.exists(context, t.targetUri)) return@mapNotNull null
            DeviceFileUi(
                id = t.id,
                label = listOfNotNull(
                    t.fileName.removeSuffix(".part").take(60),
                    if (t.totalBytes > 0) formatBytes(t.totalBytes) else null,
                ).joinToString(" · "),
                sizeBytes = t.totalBytes,
                targetUri = t.targetUri,
                episodeId = t.episodeId,
                location = t.displayPath.substringBeforeLast('/', ""),
                managedDownload = true,
            )
        }

    /**
     * Supprime le fichier puis oublie la tâche. Renvoie false dès que le
     * support refuse : l'appelant conserve alors le fichier et le dit.
     */
    suspend fun deleteNow(
        context: Context,
        downloads: DownloadEngine,
        file: DeviceFileUi,
        isLocal: Boolean,
    ): Boolean {
        val deleted = withContext(Dispatchers.IO) {
            if (!DownloadLocator.exists(context, file.targetUri)) {
                true
            } else {
                runCatching {
                    val uri = Uri.parse(file.targetUri)
                    if (uri.scheme == "content") {
                        DocumentFile.fromSingleUri(context, uri)?.delete() == true
                    } else {
                        File(uri.path ?: file.targetUri).delete()
                    }
                }.getOrDefault(false)
            }
        }
        if (!deleted) return false
        if (file.managedDownload) downloads.cancel(file.id, deleteFiles = true)
        if (isLocal) {
            LocalLibraryCache.publish(
                LocalLibraryCache.files.value.filterNot { it.uri == file.targetUri },
            )
        }
        return true
    }
}

/** Ce que la carte de reprise doit afficher pour cette fiche. */
internal data class ResumeSnapshot(
    val episodeId: String? = null,
    val label: String? = null,
    val positionMs: Long? = null,
    val hasProgress: Boolean = false,
)

internal object DetailsResume {

    fun snapshot(
        episodes: List<dev.endlesssea.extensions.api.model.Episode>,
        deviceFiles: List<DeviceFileUi>,
        history: List<WatchHistoryEntity>,
    ): ResumeSnapshot {
        val fromCatalog = episodes.map { PlayableEpisode(it.id, it.season, it.number) }
        val fromFiles = deviceFiles.map { file ->
            val ep = episodes.firstOrNull { it.id == file.episodeId }
            PlayableEpisode(
                id = file.episodeId ?: file.id,
                season = ep?.season,
                number = ep?.number ?: 0f,
            )
        }
        val playable = if (fromCatalog.isNotEmpty()) fromCatalog else fromFiles
        val next = nextEpisodeToPlay(
            playable,
            history.map { WatchPoint(it.episodeId, it.positionMs, it.watched, it.updatedAt) },
        )
        val progress = history.firstOrNull { it.episodeId == next?.id && !it.watched && it.positionMs > 0L }
        val ep = episodes.firstOrNull { it.id == next?.id }
        val label = if (ep != null && progress != null) {
            val mm = progress.positionMs / 60_000
            val ss = (progress.positionMs / 1000) % 60
            val name = if (ep.number.isFinite()) {
                "Ép. ${ep.number.toString().removeSuffix(".0")}"
            } else {
                ep.title.orEmpty()
            }
            "▶ Continuer — $name · $mm:${"%02d".format(ss)}"
        } else {
            null
        }
        return ResumeSnapshot(
            episodeId = next?.id,
            label = label,
            positionMs = progress?.positionMs,
            hasProgress = progress != null,
        )
    }
}
