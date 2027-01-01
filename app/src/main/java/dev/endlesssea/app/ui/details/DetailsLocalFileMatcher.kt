package dev.endlesssea.app.ui.details

import dev.endlesssea.app.downloads.FileNames
import dev.endlesssea.app.local.LocalLibraryCache
import dev.endlesssea.app.local.LocalMediaIds
import dev.endlesssea.app.local.LocalVideos
import dev.endlesssea.app.local.EpisodeMatchKey
import dev.endlesssea.app.local.matchLocalEpisodes
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaDetails

internal fun playbackMarkers(
    episodeId: String,
    localFiles: List<dev.endlesssea.app.ui.library.LocalVideoUi>,
    stored: dev.endlesssea.app.di.AppPrefs.LocalFileMeta,
): dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers {
    val local = localFiles.firstOrNull { it.uri == episodeId }
    return if (local != null) {
        dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(
            local.introStartSec, local.introEndSec, local.outroStartSec,
        )
    } else dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(
        stored.introStartSec, stored.introEndSec, stored.outroStartSec,
    )
}

internal fun episodePlaybackTitle(details: MediaDetails?, mediaKey: String, episode: Episode): String {
    val base = details?.title ?: mediaKey
    if (details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE) return base
    val number = if (episode.number.isFinite()) "E${episode.number.toString().removeSuffix(".0")}" else episode.title.orEmpty()
    return "$base ${episode.season?.let { "S$it:" } ?: ""}$number"
}

private fun formatDetailsBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f Go".format(bytes.toDouble() / (1L shl 30))
    bytes >= 1L shl 20 -> "%.1f Mo".format(bytes.toDouble() / (1L shl 20))
    bytes >= 1L shl 10 -> "%.1f Ko".format(bytes.toDouble() / (1L shl 10))
    else -> "$bytes o"
}

internal object DetailsLocalFileMatcher {
    suspend fun find(
        details: MediaDetails,
        episodes: List<Episode>,
        managedUris: Set<String>,
        mediaDao: MediaDao,
        extensionId: String,
        mediaKey: String,
    ): List<DeviceFileUi> {
        val cached = LocalLibraryCache.files.value.filter { it.uri !in managedUris }
        if (cached.isEmpty()) return emptyList()
        val targetKey = FileNames.normalizedKey(details.title)
        val matchingFolders = cached.map { it.parentUri }.distinct().filter { folder ->
            val folderEntity = mediaDao.byId(LocalMediaIds.series(folder))
            val folderIds = folderEntity?.externalIdsJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val folderKey = folderEntity?.titleKey?.takeIf { it.isNotBlank() }
                ?: FileNames.normalizedKey(
                    LocalVideos.seriesMeta[folder]?.title
                        ?: cached.firstOrNull { it.parentUri == folder }?.folderName.orEmpty(),
                )
            (folderIds?.optString("local_source") == extensionId &&
                folderIds?.optString("local_source_key") == mediaKey) ||
                (targetKey.isNotBlank() && folderKey == targetKey)
        }.toSet()
        val folderFiles = cached.filter { it.parentUri in matchingFolders }
        if (folderFiles.isEmpty()) return emptyList()
        val paired = if (episodes.isNotEmpty()) {
            val strict = matchLocalEpisodes(
                local = folderFiles,
                remote = episodes,
                localKey = { file ->
                    val season = file.matchedSeason ?: LocalVideos.episodeSeason(file.name) ?: 1
                    val number = file.matchedNumber?.toDouble() ?: dev.endlesssea.app.local.playbackEpisodeOrder(file.name)
                    number?.let { EpisodeMatchKey(season, it) }
                },
                remoteKey = { EpisodeMatchKey(it.season ?: 1, it.number.toString().toDouble()) },
            ).associate { (file, episode) -> file.uri to episode.id }
            if (strict.isEmpty() && episodes.size == 1 && folderFiles.size == 1) {
                mapOf(folderFiles.first().uri to episodes.first().id)
            } else strict
        } else emptyMap()
        return folderFiles.map { file ->
            DeviceFileUi(
                id = file.uri,
                label = listOfNotNull(
                    file.displayName.take(60),
                    file.sizeBytes.takeIf { it > 0 }?.let(::formatDetailsBytes),
                ).joinToString(" · "),
                sizeBytes = file.sizeBytes,
                targetUri = file.uri,
                episodeId = paired[file.uri],
                location = "Local · ${file.folderName}",
                managedDownload = false,
            )
        }
    }
}
