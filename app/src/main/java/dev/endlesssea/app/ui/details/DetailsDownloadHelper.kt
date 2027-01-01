package dev.endlesssea.app.ui.details

import android.content.Context
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.downloads.DownloadWorkCoordinator
import dev.endlesssea.app.downloads.HeadlessStreamSniffer
import dev.endlesssea.app.downloads.SourcePriorityEngine
import dev.endlesssea.app.net.MobileData
import dev.endlesssea.app.torrent.ExtensionTorrent
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.core.subtitle.SidecarTrack
import dev.endlesssea.core.subtitle.encodeSidecars
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.downloader.DownloadEngine
import dev.endlesssea.downloader.DownloadService
import dev.endlesssea.downloader.OffPeakDownloadWorker
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.loader.ExtensionRegistry
import dev.endlesssea.extensions.loader.SharedExtractorRegistry
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

/**
 * Helpers d'extraction et de mise en file des téléchargements extraits de [DetailsViewModel]
 * pour garder le ViewModel modulaire et testable.
 */
internal object DetailsDownloadHelper {
    internal const val MAX_EAGER_SNIFFERS = 3
    internal const val EXTRACTOR_TIMEOUT_MS = 12_000L

    /**
     * Tente d'extraire des flux directs (.m3u8/.mp4/.mpd) à partir d'embeds ou pages
     * quand aucun lien direct n'existe.
     */
    suspend fun upgradeEmbedsForDownload(
        context: Context,
        sharedExtractors: SharedExtractorRegistry,
        raw: List<VideoLink>,
        sourceNsfw: Boolean,
    ): List<VideoLink> {
        if (raw.isEmpty()) return raw
        val out = raw.toMutableList()
        val embeds = raw.filter {
            it.streamType == StreamType.EMBED &&
                (it.url.startsWith("http://", true) || it.url.startsWith("https://", true))
        }.distinctBy { it.url }

        // Chaque serveur déclaré doit pouvoir devenir une source de téléchargement,
        // même lorsqu'un autre serveur a déjà fourni un MP4/HLS. L'ancien retour
        // anticipé abandonnait tous les embeds dès le premier flux direct trouvé.
        val unresolved = mutableListOf<VideoLink>()
        for (embed in embeds) {
            val referer = embed.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value
            val fromExtractors = withTimeoutOrNull(EXTRACTOR_TIMEOUT_MS) {
                runCatching {
                    sharedExtractors.resolveEmbed(embed.url, referer, allowNsfw = sourceNsfw)
                }.getOrDefault(emptyList())
            }.orEmpty()
            val directFromExt = fromExtractors.filter {
                SourcePriorityEngine.isDirectlyDownloadable(it)
            }.map { extracted ->
                extracted.copy(
                    server = extracted.server.ifBlank { embed.server },
                    audioLang = if (extracted.audioLang == AudioLang.OTHER) embed.audioLang else extracted.audioLang,
                    headers = embed.headers + extracted.headers,
                    subtitles = (extracted.subtitles + embed.subtitles).distinctBy { it.url },
                )
            }
            if (directFromExt.isEmpty()) {
                unresolved += embed
            } else {
                directFromExt.forEach { direct ->
                    if (out.none { it.url == direct.url && it.server == direct.server }) out += direct
                }
            }
        }

        // Le sniffer WebView est plus coûteux et ne doit pas ouvrir des dizaines
        // de pages en parallèle. Les trois premiers serveurs inconnus sont résolus
        // ici ; les autres restent téléchargeables via la résolution tardive du
        // DownloadManager au moment où l'utilisateur les choisit.
        for (embed in unresolved.take(MAX_EAGER_SNIFFERS)) {
            val sniffed = HeadlessStreamSniffer.sniff(
                context = context,
                pageUrl = embed.url,
                initialHeaders = embed.headers,
            ) ?: continue
            val streamType = when (sniffed.streamKind) {
                "HLS" -> StreamType.HLS
                "DASH" -> StreamType.DASH
                else -> StreamType.DIRECT_FILE
            }
            val upgraded = embed.copy(
                url = sniffed.url,
                streamType = streamType,
                headers = embed.headers + sniffed.headers,
            )
            if (out.none { it.url == upgraded.url && it.server == upgraded.server }) out += upgraded
        }
        return out
    }

    suspend fun enqueueEpisodeDownload(
        context: Context,
        downloads: DownloadEngine,
        registry: ExtensionRegistry,
        prefs: AppPrefs,
        extensionId: String,
        mediaId: String,
        mediaKey: String,
        details: MediaDetails?,
        episode: Episode,
        link: VideoLink,
        scheduleOffPeak: Boolean,
        writeOfflineMetadata: (relDirs: List<String>, sourceName: String, seriesName: String) -> Unit,
    ): String {
        if (ExtensionTorrent.isTorrent(link)) {
            val title = episode.title.orEmpty()
            val ok = ExtensionTorrent.start(context, link.url, title)
            if (!ok) error("Données mobiles désactivées dans Statistiques")
            return "torrent ${title.ifBlank { link.server }}"
        }
        if (!MobileData.allowed(context)) {
            error("Données mobiles désactivées dans Statistiques")
        }
        val quality = link.quality.name
        val fileName = FileNames.videoName(
            details?.title ?: mediaKey,
            movie = details?.type == MediaType.MOVIE,
            year = details?.year,
            season = episode.season,
            episode = episode.number,
            episodeTitle = episode.title,
            quality = link.quality.takeUnless { it == Quality.UNKNOWN }?.label.orEmpty(),
            language = link.audioLang.name,
            extension = extensionForStream(link),
        )
        val sourceName = runCatching { registry.instance(extensionId).info.name }
            .getOrDefault(extensionId)
        val seriesName = details?.title ?: mediaId
        val relDirs = listOf(
            dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR,
            sourceName,
            seriesName,
        )
        writeOfflineMetadata(relDirs, sourceName, seriesName)
        val dir = File(context.getExternalFilesDir(null), "EndlessSea").apply { mkdirs() }
        val task = DownloadTaskEntity(
            id = "dl-${System.currentTimeMillis()}-${episode.id.hashCode()}-${(0..9999).random()}",
            mediaId = mediaId,
            episodeId = episode.id,
            url = link.url,
            headersJson = if (link.headers.isEmpty()) "{}" else JSONObject(link.headers).toString(),
            server = link.server,
            quality = quality,
            streamType = link.streamType.name,
            targetUri = File(dir, fileName).toURI().toString(),
            fileName = fileName,
            displayPath = (relDirs + fileName).joinToString("/"),
            subtitlesJson = encodeSidecars(
                link.subtitles.map {
                    SidecarTrack(it.url, it.lang, it.label, it.format.name)
                },
            ),
            status = "QUEUED",
        )
        if (scheduleOffPeak) {
            val triggerAt = OffPeakDownloadWorker.nextTriggerEpochMs(
                startHour = prefs.net.downloadScheduleStartHour.value,
                endHour = prefs.net.downloadScheduleEndHour.value,
            )
            downloads.schedule(task, triggerAt)
            val policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)
                .copy(offPeakOnly = true)
            DownloadWorkCoordinator.scheduleOffPeak(
                context = context,
                policy = policy,
            )
        } else {
            downloads.enqueue(task)
            startDownloadService(context, downloads, prefs)
        }
        return fileName
    }

    fun startDownloadService(
        context: Context,
        downloads: DownloadEngine,
        prefs: AppPrefs,
    ) {
        runCatching {
            DownloadService.start(context, downloads)
            DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value),
            )
        }.onFailure { e ->
            EsLog.e(
                "Download",
                "service",
                "Impossible de démarrer le service",
                e.message ?: e.javaClass.simpleName,
            )
        }
    }
    /**
     * §fiche-hors-ligne : `details.json` + pochette d'une série téléchargée.
     * Sorti du ViewModel pour qu'il reste sous la limite de 2 500 lignes.
     */
    fun writeOfflineMetadata(
        context: Context,
        storageRoot: String?,
        seriesDirs: List<String>,
        sourceName: String,
        seriesName: String,
        details: MediaDetails?,
    ) {
        val json = buildString {
            append("{\n")
            append("  \"title\": ").append(jsonStr(details?.title ?: seriesName)).append(",\n")
            append("  \"author\": ").append(jsonStr(sourceName)).append(",\n")
            append("  \"description\": ").append(jsonStr(details?.synopsis ?: "")).append(",\n")
            append("  \"genre\": [")
            append(details?.genres.orEmpty().joinToString(", ") { g -> jsonStr(g) })
            append("],\n")
            append("  \"status\": \"0\",\n")
            append("  \"poster\": ").append(jsonStr(details?.posterUrl ?: "")).append("\n")
            append("}\n")
        }
        dev.endlesssea.app.local.DownloadStorage.writeText(
            context, storageRoot, seriesDirs, "details.json", json,
        )
        dev.endlesssea.app.local.DownloadStorage.writeCover(
            context, storageRoot, seriesDirs, details?.posterUrl,
        )
    }

}
