package dev.endlesssea.app.ui.details

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.data.db.EpisodeDao
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.data.db.MediaEntity
import dev.endlesssea.downloader.DownloadEngine
import dev.endlesssea.extensions.api.model.Episode
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.loader.ExtensionRegistry
import dev.endlesssea.extensions.loader.SharedExtractorRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** §29 Watchlist : statuts de suivi (chaînés aux chips de la fiche + filtre bibliothèque). */
val WATCH_STATUSES = listOf("NONE", "WISHLIST", "WATCHING", "COMPLETED", "DROPPED")

fun watchStatusLabel(status: String) = when (status) {
    "WISHLIST" -> "À regarder"
    "WATCHING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "DROPPED" -> "Abandonné"
    else -> "Sans statut"
}

/** Ligne « Sur l'appareil » §hors-ligne : fichier téléchargé disponible sur cette fiche. */
data class DeviceFileUi(
    val id: String,
    val label: String,
    val sizeBytes: Long,
    val targetUri: String,
    /** §hors-ligne : épisode correspondant, pour marquer la liste d'épisodes. */
    val episodeId: String? = null,
    /** Chemin lisible (« downloads/Source/Série ») affiché sous le titre. */
    val location: String = "",
    val managedDownload: Boolean = true,
)

data class DetailsUiState(
    val loading: Boolean = true,
    val details: MediaDetails? = null,
    val episodes: List<Episode> = emptyList(),
    val inLibrary: Boolean = false,
    val favorite: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    // Liens déjà résolus pour l'épisode demandé (clé = id d'épisode)
    val linksByEpisode: Map<String, List<VideoLink>> = emptyMap(),
    val linksLoadingEpisode: String? = null,
    /** « Tout télécharger » en cours (sélection auto meilleure qualité directe). */
    val batchRunning: Boolean = false,
    /** Prochain épisode à lancer : reprise en cours, sinon le premier non vu. */
    val resumeEpisodeId: String? = null,
    val resumeLabel: String? = null,
    val resumePositionMs: Long? = null,
    val resumeHasProgress: Boolean = false,
    val resumeResolved: Boolean = false,
    /** Statut watchlist §29 : NONE / WISHLIST / WATCHING / COMPLETED / DROPPED. */
    val libraryStatus: String = "NONE",
    /** §hors-ligne : fichiers présents sur l'appareil pour cette fiche. */
    val deviceFiles: List<DeviceFileUi> = emptyList(),
    /** Recherche publique d'une bande-annonce quand la source n'en donne pas. */
    val trailerLoading: Boolean = false,
)

@HiltViewModel
class DetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val registry: ExtensionRegistry,
    private val sharedExtractors: SharedExtractorRegistry,
    private val localDetails: dev.endlesssea.app.local.LocalDetailsRepository,
    private val mediaDao: MediaDao,
    private val episodeDao: EpisodeDao,
    private val libraryDao: LibraryDao,
    private val historyDao: dev.endlesssea.data.db.WatchHistoryDao,
    private val downloads: DownloadEngine,
    private val downloadsDao: dev.endlesssea.data.db.DownloadsDao,
    /** §suivi (conversation 11) : comptes AniList / MAL / Shikimori / TMDB. */
    private val trackers: dev.endlesssea.app.tracking.TrackerRepository,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val http: okhttp3.OkHttpClient,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val mediaId: String = savedStateHandle.get<String>("id")
        ?: dev.endlesssea.app.local.LocalMediaIds.series(checkNotNull(savedStateHandle.get<String>("folder")))
    val isLocal: Boolean = mediaId.startsWith("local:")
    val localFolder: String? = mediaId.removePrefix("local:").takeIf { isLocal }
    var localFiles: List<dev.endlesssea.app.ui.library.LocalVideoUi> = emptyList()
        private set
    private var loadJob: kotlinx.coroutines.Job? = null

    private val _uiState = MutableStateFlow(DetailsUiState())

    /** §glisser-serveurs : ordre de priorité persistant des serveurs. */
    /** §progression-immersive : épisodes terminés / total (carte « Watching progress »). */
    val watchedCount = MutableStateFlow(0)
    val resumeEpisodeId = MutableStateFlow<String?>(null)
    val watchedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())

    /** §use-poster-color : teinte émotionnelle extraite de l'affiche (Réglages → Thème). */
    val usePosterColor = prefs.usePosterColor

    val serverOrder = prefs.serverOrder
    val serverRanks = prefs.serverRanks
    val preferredAudioLanguage = prefs.preferredAudioLang
    val preferredPlaybackQuality = prefs.preferredPlaybackQuality
    val scheduleStartHour = prefs.net.downloadScheduleStartHour
    val scheduleEndHour = prefs.net.downloadScheduleEndHour
    fun saveServerOrder(order: List<String>) = prefs.setServerOrder(order)
    fun saveServerRanks(ranks: Map<String, dev.endlesssea.app.downloads.ServerRank>) = prefs.setServerRanks(ranks)
    fun saveLanguagePriority(order: List<String>) = prefs.setLanguagePriority(order)
    fun rememberSources(names: List<String>) = prefs.rememberSources(names)
    val sourcePriority = prefs.sourcePriority
    val languagePriority = prefs.languagePriority
    val downloadPriorityOrder = prefs.downloadPriorityOrder
    val preferDirectDownload = prefs.preferDirectDownload
    fun saveDownloadCriteria(ids: List<String>, preferDirect: Boolean) {
        prefs.setDownloadPriorityOrder(ids)
        prefs.setPreferDirectDownload(preferDirect)
    }
    val uiState: StateFlow<DetailsUiState> = _uiState
    private val extrasClient = dev.endlesssea.app.tracking.TrackerHubClient(http)
    val insights = DetailInsights(http, context)
    private val _titleExtras = MutableStateFlow(dev.endlesssea.app.tracking.TitleExtras())
    val titleExtras: StateFlow<dev.endlesssea.app.tracking.TitleExtras> = _titleExtras

    /** Paquet d'extension associé (préfixe avant le premier « : »). */
    private val extensionId = mediaId.substringBefore(":")
    fun extensionPackage(): String = extensionId
    private suspend fun isSourceNsfw(): Boolean =
        if (isLocal) false else runCatching { registry.isNsfw(extensionId) }.getOrDefault(false)
    private val sourceNameFallback = extensionId.substringAfterLast('.').ifBlank { "Source" }
    val sourceNameState = MutableStateFlow(sourceNameFallback)
    val sourceName: String get() = sourceNameState.value
    private val mediaKey = mediaId.substringAfter(":", missingDelimiterValue = mediaId)

    private val _trackerLink = MutableStateFlow<dev.endlesssea.data.db.TrackerLinkEntity?>(null)
    init {
        load()
        viewModelScope.launch {
            val name = runCatching { registry.instance(extensionId).info.name }.getOrNull()
            if (!name.isNullOrBlank()) sourceNameState.value = name
        }
        viewModelScope.launch { trackers.links.collect { list -> _trackerLink.value = list.firstOrNull { it.mediaId == mediaId } } }
        viewModelScope.launch {
            historyDao.observeForMedia(mediaId).collect { rows ->
                watchedEpisodeIds.value = rows.filter { it.watched }.map { it.episodeId }.toSet()
                watchedCount.value = watchedEpisodeIds.value.size
            }
        }
    }

    fun load(keepVisible: Boolean = false): kotlinx.coroutines.Job {
        loadJob?.cancel()
        return viewModelScope.launch {
        _uiState.value = _uiState.value.copy(
            loading = !keepVisible,
            error = null,
            resumeResolved = if (keepVisible) _uiState.value.resumeResolved else false,
        )
        if (isLocal) {
            try {
                val catalog = localDetails.load(checkNotNull(localFolder))
                localFiles = catalog.files
                val episodes = catalog.files.map { dev.endlesssea.app.local.localEpisode(it) }
                val localDetailsModel = catalog.media.toDetails()
                localDetailsModel.trailerUrl = localDetailsModel.externalIds["trailer"]?.takeIf { it.startsWith("https://") }
                applyStoredExtras(localDetailsModel)
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    details = localDetailsModel,
                    episodes = episodes,
                    deviceFiles = catalog.files.map {
                        DeviceFileUi(
                            id = it.uri,
                            label = it.displayName,
                            sizeBytes = it.sizeBytes,
                            targetUri = it.uri,
                            episodeId = it.uri,
                            location = "Dossier · ${it.folderName}",
                            managedDownload = false,
                        )
                    },
                    trailerLoading = localDetailsModel.trailerUrl.isNullOrBlank(),
                )
                refreshLibraryFlags(); refreshResume(); refreshTracker()
                enrichFromPublicSources(localDetailsModel)
                enrichMissingFromExtensions(localDetailsModel)
                fillMissingEpisodeCatalog(localDetailsModel, episodes)
                enrichFromTmdb(localDetailsModel)
                refreshTitleExtras()
                watchedCount.value = historyDao.watchedCount(mediaId)
                resumeEpisodeId.value = historyDao.resumeForMedia(mediaId)?.episodeId
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { _uiState.value = _uiState.value.copy(loading = false, error = "Dossier inaccessible : ${e.message}") }
            return@launch
        }
        // §transition-fiche : contenu local AFFICHÉ TOUT DE SUITE (titre, affiche, épisodes
        // déjà vus, fichiers sur l'appareil) puis la source rafraîchit par-dessus.
        mediaDao.byId(mediaId)?.let { cached ->
            if (_uiState.value.details == null) {
                val shown = cached.toDetails()
                applyStoredExtras(shown)
                _uiState.value = _uiState.value.copy(details = shown)
                refreshLibraryFlags()
            }
        }
        // §hors-ligne : épisodes déjà en cache Room (la fiche n'apparaît jamais vide hors-ligne)
        if (_uiState.value.episodes.isEmpty()) {
            val cachedEpisodes = episodeDao.ofMedia(mediaId).first()
            if (cachedEpisodes.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    episodes = cachedEpisodes.map { it.toEpisode() },
                )
            }
        }
        refreshDeviceFiles()
        // §suivi : rattachement + services connectés (bloc « Suivi » de la fiche)
        refreshTracker()
        // §progression-immersive : compteur d'épisodes terminés (carte « Watching progress »)
        viewModelScope.launch {
            watchedCount.value = runCatching { historyDao.watchedCount(mediaId) }.getOrDefault(0)
            resumeEpisodeId.value = runCatching { historyDao.resumeForMedia(mediaId)?.episodeId }.getOrNull()
        }
        val remote = runCatching {
            dev.endlesssea.app.withCaptchaRetry {
                val ext = registry.instance(extensionId)
                ext.load(mediaKey)
            }
        }
        remote.onSuccess { details ->
            cacheLocally(details)
            val downloadedIds = downloadsDao.completedForMedia(mediaId).mapNotNull { it.episodeId }.toSet()
            val episodes = (details.seasons.flatMap { it.episodes } +
                episodeDao.ofMedia(mediaId).first().filter { it.id in downloadedIds }.map { it.toEpisode() })
                .distinctBy { it.id }.sortedWith(compareBy({ it.season ?: 0 }, { it.number }))
            val stored = mediaDao.byId(mediaId)
            val metadataPinned = stored?.externalIdsJson?.let { org.json.JSONObject(it).has("metadata_provider") } == true
            // Les champs additifs (note, personnages, bande-annonce) sont des
            // `var` hors constructeur : data-class.copy() ne les recopie pas.
            val displayed = details.copy(
                title = stored?.customTitle ?: details.title,
                posterUrl = stored?.customCoverUri ?: details.posterUrl,
                bannerUrl = if (metadataPinned) stored?.bannerUrl else details.bannerUrl,
                synopsis = if (metadataPinned) stored?.synopsis else details.synopsis,
                genres = if (metadataPinned) stored?.toDetails()?.genres.orEmpty() else details.genres,
                year = if (metadataPinned) stored?.year else details.year,
            ).also { copy ->
                copy.rating = details.rating
                copy.ratingCount = details.ratingCount
                copy.trailerUrl = details.trailerUrl
                copy.characters = details.characters
            }
            applyStoredExtras(displayed)
            _uiState.value = _uiState.value.copy(
                loading = false, details = displayed, episodes = episodes,
                trailerLoading = displayed.trailerUrl.isNullOrBlank(),
            )
            refreshLibraryFlags()
            refreshResume()
            refreshDeviceFiles()
            enrichFromPublicSources(displayed)
            enrichMissingFromExtensions(displayed)
            fillMissingEpisodeCatalog(details, episodes)
            // La source oublie souvent la bande-annonce. TMDB complète si une clé
            // existe ; sinon AniList, Kitsu et Jikan (catalogues publics).
            enrichFromTmdb(details)
            refreshTitleExtras()
        }
        remote.onFailure { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            // Repli sur le cache local (hors-ligne)
            val cached = mediaDao.byId(mediaId)
            if (cached != null) {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    details = cached.toDetails(),
                    error = "Hors-ligne : cache local affiché (${e.message ?: ""})".trim(),
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    error = e.message ?: "Impossible de charger cette fiche",
                )
            }
            refreshLibraryFlags()
            refreshResume()
        }
        }.also { loadJob = it }
    }

    private suspend fun cacheLocally(details: MediaDetails) = withContext(Dispatchers.IO) {
        val previous = mediaDao.byId(mediaId)
        val pinned = previous?.externalIdsJson?.let { org.json.JSONObject(it).has("metadata_provider") } == true
        val incoming = details.toEntity()
        val mergedExternalIds = org.json.JSONObject(incoming.externalIdsJson).apply {
            previous?.externalIdsJson?.let { oldJson ->
                runCatching {
                    val old = org.json.JSONObject(oldJson)
                    old.keys().forEach { key -> put(key, old.get(key)) }
                }
            }
        }.toString()
        val mergedIds = org.json.JSONObject(mergedExternalIds)
        val latestIds = runCatching { org.json.JSONObject(mediaDao.byId(mediaId)?.externalIdsJson ?: "{}") }.getOrNull()
        listOf("trailer", "themes").forEach { key ->
            val kept = latestIds?.optString(key)?.takeIf { it.isNotBlank() }
                ?: mergedIds.optString(key).takeIf { it.isNotBlank() }
            if (!kept.isNullOrBlank()) mergedIds.put(key, kept)
        }
        mediaDao.upsertAll(listOf(incoming.copy(customTitle = previous?.customTitle,
            customCoverUri = previous?.customCoverUri, externalIdsJson = mergedIds.toString(),
            bannerUrl = if (pinned) previous?.bannerUrl else incoming.bannerUrl,
            synopsis = if (pinned) previous?.synopsis else incoming.synopsis,
            genresJson = if (pinned) previous?.genresJson ?: incoming.genresJson else incoming.genresJson,
            year = if (pinned) previous?.year else incoming.year)))
        val episodes = details.seasons.flatMap { season ->
            season.episodes.map { it.toEntity(mediaId) }
        }
        if (episodes.isNotEmpty()) episodeDao.upsertAll(episodes)
    }

    /** §hors-ligne : fichiers téléchargés + vidéos locales SAF unifiés sur la fiche. */
    fun refreshDeviceFiles() = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        if (isLocal) return@launch
        val managed = downloadsDao.completedForMedia(mediaId).mapNotNull { t ->
            if (!dev.endlesssea.app.local.DownloadLocator.exists(context, t.targetUri)) return@mapNotNull null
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
        val matchedLocal = findMatchedLocalDeviceFiles(managed.map { it.targetUri }.toSet())
        val list = managed + matchedLocal
        _uiState.value = _uiState.value.copy(deviceFiles = list)
        if (managed.isNotEmpty()) {
            dev.endlesssea.app.ui.components.DownloadedRegistry.add(mediaId)
        } else {
            dev.endlesssea.app.ui.components.DownloadedRegistry.remove(mediaId)
        }
        refreshResume()
    }

    private suspend fun findMatchedLocalDeviceFiles(managedUris: Set<String>): List<DeviceFileUi> {
        val details = _uiState.value.details ?: return emptyList()
        val episodes = _uiState.value.episodes
        val cached = dev.endlesssea.app.local.LocalLibraryCache.files.value
            .filter { it.uri !in managedUris }
        if (cached.isEmpty()) return emptyList()
        val targetKey = FileNames.normalizedKey(details.title)
        val matchingFolders = cached.map { it.parentUri }.distinct().filter { folder ->
            val folderEntity = mediaDao.byId(dev.endlesssea.app.local.LocalMediaIds.series(folder))
            val folderIds = folderEntity?.externalIdsJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val linkedSourceKey = folderIds?.optString("local_source_key")
            val linkedSource = folderIds?.optString("local_source")
            val folderKey = folderEntity?.titleKey?.takeIf { it.isNotBlank() }
                ?: FileNames.normalizedKey(
                    dev.endlesssea.app.local.LocalVideos.seriesMeta[folder]?.title
                        ?: cached.firstOrNull { it.parentUri == folder }?.folderName.orEmpty(),
                )
            (linkedSource == extensionId && linkedSourceKey == mediaKey) ||
                (targetKey.isNotBlank() && folderKey == targetKey)
        }.toSet()
        if (matchingFolders.isEmpty()) return emptyList()
        val folderFiles = cached.filter { it.parentUri in matchingFolders }
        if (folderFiles.isEmpty()) return emptyList()
        val paired = if (episodes.isNotEmpty()) {
            val strict = dev.endlesssea.app.local.matchLocalEpisodes(
                local = folderFiles,
                remote = episodes,
                localKey = { file ->
                    val s = file.matchedSeason ?: dev.endlesssea.app.local.LocalVideos.episodeSeason(file.name) ?: 1
                    val n = file.matchedNumber?.toDouble() ?: dev.endlesssea.app.local.playbackEpisodeOrder(file.name)
                    if (n != null) dev.endlesssea.app.local.EpisodeMatchKey(s, n) else null
                },
                remoteKey = { ep -> dev.endlesssea.app.local.EpisodeMatchKey(ep.season ?: 1, ep.number.toString().toDouble()) },
            ).associate { (f, ep) -> f.uri to ep.id }
            if (strict.isEmpty() && episodes.size == 1 && folderFiles.size == 1) {
                mapOf(folderFiles.first().uri to episodes.first().id)
            } else strict
        } else emptyMap()
        return folderFiles.map { f ->
            DeviceFileUi(
                id = f.uri,
                label = listOfNotNull(
                    f.displayName.take(60),
                    if (f.sizeBytes > 0) formatBytes(f.sizeBytes) else null,
                ).joinToString(" · "),
                sizeBytes = f.sizeBytes,
                targetUri = f.uri,
                episodeId = paired[f.uri],
                location = "Local · ${f.folderName}",
                managedDownload = false,
            )
        }
    }

    private fun markersForEpisode(episodeId: String): dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers {
        val local = localFiles.firstOrNull { it.uri == episodeId }
        if (local != null) return dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(
            local.introStartSec, local.introEndSec, local.outroStartSec,
        )
        val stored = prefs.localFileMeta(episodeId)
        return dev.endlesssea.app.ui.player.PlayerLaunchStore.SkipMarkers(
            stored.introStartSec, stored.introEndSec, stored.outroStartSec,
        )
    }

    /** §deplacer-téléchargement : lecture d'un fichier local (SAF supporté). */
    fun playDeviceFile(f: DeviceFileUi, onReady: () -> Unit) {
        dev.endlesssea.app.ui.player.PlayerLaunchStore.privateWatch = prefs.privatePlayback.value
        // §emplacement : si le dossier de téléchargement a changé, on retrouve
        // le fichier par son nom dans les emplacements connus.
        val roots = listOfNotNull(prefs.storageRoot.value) + prefs.storageHistory.value
        val playable = dev.endlesssea.app.local.DownloadLocator.resolve(
            context, f.targetUri, f.label.substringBefore(" · "), roots,
        ) ?: f.targetUri
        val store = dev.endlesssea.app.ui.player.PlayerLaunchStore
        // A direct tap on an offline file must build its own queue, not inherit another series.
        if (store.queue.none { it.mediaId == mediaId && it.episodeId == (f.episodeId ?: f.id) }) {
            store.resolver = null
            val queue = _uiState.value.deviceFiles.map { file ->
                val ep = _uiState.value.episodes.firstOrNull { it.id == file.episodeId }
                store.let { dev.endlesssea.app.ui.player.PlayerLaunchStore.QueueItem(
                    title = file.label, episodeId = file.episodeId ?: file.id, mediaId = mediaId,
                    episodeNumber = ep?.number, season = ep?.season, downloaded = true,
                    markers = markersForEpisode(file.episodeId ?: file.id),
                    links = listOf(VideoLink(url = file.targetUri,
                        streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                        quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN, server = "Téléchargé")),
                ) }
            }.sortedWith(compareBy({ it.season ?: 0 }, { it.episodeNumber ?: Float.MAX_VALUE }, { it.title }))
            store.setQueue(queue, queue.indexOfFirst { it.episodeId == (f.episodeId ?: f.id) })
        }
        dev.endlesssea.app.ui.player.PlayerLaunchStore.set(
            title = _uiState.value.episodes.firstOrNull { it.id == f.episodeId }?.let { buildEpisodeTitle(it) }
                ?: f.label.substringBefore(" · "),
            mediaId = mediaId, episodeId = f.episodeId ?: f.id,
            links = listOf(
                dev.endlesssea.extensions.api.model.VideoLink(
                    url = playable,
                    streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                    quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
                    server = "Sur l'appareil",
                ),
            ),
            startIndex = 0,
            // Resolved episode markers include the folder defaults for local files.
            markers = markersForEpisode(f.episodeId ?: playable),
        )
        onReady()
    }

    /** §reprise-fiche : proposer la reprise en ouvrant la fiche. */
    val resumePrompt: StateFlow<Boolean> = prefs.resumePrompt

    /** §metadonnees-hors-ligne : details.json + cover.jpg dans le dossier de la série. */
    private fun writeOfflineMetadata(
        seriesDirs: List<String>,
        sourceName: String,
        seriesName: String,
    ) = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val d = _uiState.value.details
        val json = buildString {
            append("{\n")
            append("  \"title\": ").append(jsonStr(d?.title ?: seriesName)).append(",\n")
            append("  \"author\": ").append(jsonStr(sourceName)).append(",\n")
            append("  \"description\": ").append(jsonStr(d?.synopsis ?: "")).append(",\n")
            append("  \"genre\": [")
            append(d?.genres.orEmpty().joinToString(", ") { g -> jsonStr(g) })
            append("],\n")
            append("  \"status\": \"0\",\n")
            append("  \"poster\": ").append(jsonStr(d?.posterUrl ?: "")).append("\n")
            append("}\n")
        }
        dev.endlesssea.app.local.DownloadStorage.writeText(
            context, prefs.storageRoot.value, seriesDirs, "details.json", json,
        )
        dev.endlesssea.app.local.DownloadStorage.writeCover(
            context, prefs.storageRoot.value, seriesDirs, d?.posterUrl,
        )
    }

    private fun jsonStr(v: String): String =
        "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

    private fun formatBytes(b: Long): String = when {
        b >= 1L shl 30 -> "%.1f Go".format(b.toDouble() / (1L shl 30))
        b >= 1L shl 20 -> "%.1f Mo".format(b.toDouble() / (1L shl 20))
        b >= 1L shl 10 -> "%.1f Ko".format(b.toDouble() / (1L shl 10))
        else -> "$b o"
    }

    /** Met à jour l'épisode à lancer : reprise en cours, sinon le suivant non vu. */
    private fun refreshResume() = viewModelScope.launch {
        val history = runCatching { historyDao.observeForMedia(mediaId).first() }.getOrDefault(emptyList())
        val episodes = _uiState.value.episodes
        val fromCatalog = episodes.map {
            PlayableEpisode(it.id, it.season, it.number)
        }
        val fromFiles = _uiState.value.deviceFiles.map { file ->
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
            val name = if (ep.number.isFinite()) "Ép. ${ep.number.toString().removeSuffix(".0")}" else ep.title.orEmpty()
            "▶ Continuer — $name · ${mm}:${"%02d".format(ss)}"
        } else null
        _uiState.value = _uiState.value.copy(
            resumeEpisodeId = next?.id,
            resumeLabel = label,
            resumePositionMs = progress?.positionMs,
            resumeHasProgress = progress != null,
            resumeResolved = true,
        )
        resumeEpisodeId.value = next?.id
    }

    /** Joue la reprise, ou le fichier téléchargé si le catalogue n'est pas encore là. */
    fun playResume(onReady: () -> Unit) {
        val id = _uiState.value.resumeEpisodeId
        val episode = id?.let { eid -> _uiState.value.episodes.firstOrNull { it.id == eid } }
        if (episode != null) {
            playEpisode(episode, onReady = onReady)
            return
        }
        val file = _uiState.value.deviceFiles.firstOrNull { it.episodeId == id || it.id == id }
            ?: _uiState.value.deviceFiles.firstOrNull()
        if (file != null) playDeviceFile(file, onReady)
    }

    private fun refreshLibraryFlags() = viewModelScope.launch {
        val inLib = libraryDao.contains(mediaId)
        val fav = libraryDao.observeFavorites().first().any { it.mediaId == mediaId }
        val status = if (inLib) libraryDao.byMediaId(mediaId)?.status ?: "NONE" else "NONE"
        _uiState.value = _uiState.value.copy(inLibrary = inLib, favorite = fav, libraryStatus = status)
    }

    /** §29 : change le statut watchlist de la fiche (impose l'appartenance bibliothèque). */
    fun setLibraryStatus(status: String) = viewModelScope.launch {
        if (status !in WATCH_STATUSES) return@launch
        if (!_uiState.value.inLibrary) {
            libraryDao.upsert(
                LibraryEntity(mediaId = mediaId, category = _uiState.value.details?.type?.name ?: "ANIME"),
            )
            _uiState.value = _uiState.value.copy(inLibrary = true)
        }
        libraryDao.setStatus(mediaId, status)
        _uiState.value = _uiState.value.copy(libraryStatus = status)
    }

    fun toggleLibrary(category: String) = viewModelScope.launch {
        if (_uiState.value.inLibrary) {
            libraryDao.remove(mediaId)
        } else {
            libraryDao.upsert(LibraryEntity(mediaId = mediaId, category = category))
        }
        _uiState.value = _uiState.value.copy(
            inLibrary = !_uiState.value.inLibrary, favorite = if (_uiState.value.inLibrary) false else _uiState.value.favorite,
            message = if (_uiState.value.inLibrary) "Retiré de la bibliothèque" else "Ajouté à la bibliothèque",
        )
    }

    // ------------------------------------------------ §suivi (conversation 11)

    /**
     * §bandes-annonces (conversation 11) : complète la fiche avec TMDB — affiche,
     * bannière et bande-annonce manquantes. Aucun appel n'est fait sans clé TMDB
     * enregistrée, et rien de ce que fournit l'extension n'est écrasé.
     */
    private fun refreshTitleExtras(anilistOverride: Int? = null, malOverride: Int? = null) {
        viewModelScope.launch {
            val active = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() }
            val title = _uiState.value.details?.title?.takeIf { it.isNotBlank() } ?: return@launch
            val storedIds = mediaDao.byId(mediaId)?.externalIdsJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val storedProvider = storedIds?.optString("metadata_provider")
            val storedRemote = storedIds?.optString("metadata_remote_id")?.toIntOrNull()
            _titleExtras.value = _titleExtras.value.copy(connected = true, loading = true, error = null)
            val link = _trackerLink.value
            val extras = runCatching {
                extrasClient.titleExtras(
                    title = title,
                    anilistId = anilistOverride
                        ?: link?.takeIf { it.service == "ANILIST" }?.remoteId?.toIntOrNull()
                        ?: storedRemote?.takeIf { storedProvider == "ANILIST" },
                    malId = malOverride
                        ?: link?.takeIf { it.service == "MAL" }?.remoteId?.toIntOrNull()
                        ?: storedRemote?.takeIf { storedProvider == "MAL" },
                    anilistToken = active.firstOrNull { it.service == "ANILIST" }?.accessToken,
                )
            }.getOrElse { dev.endlesssea.app.tracking.TitleExtras(connected = true, error = "Programme du tracker indisponible") }
            val keptThemes = extras.themes.ifEmpty { _titleExtras.value.themes }
            val keptTrailer = extras.trailerUrl ?: _titleExtras.value.trailerUrl
            _titleExtras.value = extras.copy(connected = true, loading = false, themes = keptThemes, trailerUrl = keptTrailer)
            runCatching { insights.refresh(mediaId, title) }
            val trailer = keptTrailer
            val latest = _uiState.value.details
            if (!trailer.isNullOrBlank() && latest != null && latest.trailerUrl.isNullOrBlank()) {
                latest.trailerUrl = trailer
                _uiState.update { it.copy(details = latest, trailerLoading = false) }
            }
            persistTitleMedia(trailer, keptThemes)
        }
    }

    private suspend fun applyStoredExtras(details: dev.endlesssea.extensions.api.model.MediaDetails) {
        val stored = mediaDao.byId(mediaId)?.externalIdsJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val trailer = stored?.optString("trailer")?.takeIf { it.startsWith("http") }
            ?: details.externalIds["trailer"]?.takeIf { it.startsWith("http") }
        if (!trailer.isNullOrBlank() && details.trailerUrl.isNullOrBlank()) details.trailerUrl = trailer
        val themes = dev.endlesssea.app.tracking.StoredTitleExtras.readThemes(
            stored?.optString("themes")?.takeIf { it.isNotBlank() } ?: details.externalIds["themes"],
        )
        if (themes.isNotEmpty() || !trailer.isNullOrBlank()) {
            _titleExtras.value = _titleExtras.value.copy(
                connected = true,
                trailerUrl = trailer ?: _titleExtras.value.trailerUrl,
                themes = themes.ifEmpty { _titleExtras.value.themes },
            )
        }
    }

    private suspend fun persistTitleMedia(trailer: String?, themes: List<dev.endlesssea.app.tracking.ThemeSong>) {
        if (trailer.isNullOrBlank() && themes.isEmpty()) return
        val entity = mediaDao.byId(mediaId) ?: return
        val json = runCatching { org.json.JSONObject(entity.externalIdsJson) }.getOrDefault(org.json.JSONObject())
        if (!trailer.isNullOrBlank()) json.put("trailer", trailer)
        if (themes.isNotEmpty()) json.put("themes", dev.endlesssea.app.tracking.StoredTitleExtras.encode(themes))
        mediaDao.upsertAll(listOf(entity.copy(externalIdsJson = json.toString())))
    }

    private fun enrichFromPublicSources(details: MediaDetails) {
        if (details.title.isBlank()) return
        val needsMeta = details.posterUrl.isNullOrBlank() || details.bannerUrl.isNullOrBlank() ||
            details.synopsis.isNullOrBlank() || details.genres.isEmpty() || details.trailerUrl.isNullOrBlank()
        val needsIds = details.externalIds["anilist"].isNullOrBlank() ||
            details.externalIds["mal"].isNullOrBlank() ||
            details.externalIds["imdb"].isNullOrBlank()
        if (!needsMeta && !needsIds) return
        viewModelScope.launch(Dispatchers.IO) {
            val publicMeta = dev.endlesssea.app.tracking.MetadataEnricher.resolve(
                http = http,
                title = details.title,
                existingIds = details.externalIds,
                needMediaMeta = needsMeta,
                needEpisodes = false,
            ) ?: return@launch
            val current = _uiState.value.details ?: return@launch
            val merged = dev.endlesssea.app.tracking.MetadataEnricher.applyMissingToDetails(current, publicMeta)
            _uiState.update { it.copy(details = merged, trailerLoading = false) }
            val entity = mediaDao.byId(mediaId) ?: return@launch
            val idsJson = runCatching { org.json.JSONObject(entity.externalIdsJson) }.getOrDefault(org.json.JSONObject())
            val manual = idsJson.optBoolean("local_manual_meta", false)
            publicMeta.anilistId?.let { if (!idsJson.has("anilist")) idsJson.put("anilist", it.toString()) }
            publicMeta.malId?.let { if (!idsJson.has("mal")) idsJson.put("mal", it.toString()) }
            publicMeta.imdbId?.let { if (!idsJson.has("imdb")) idsJson.put("imdb", it) }
            publicMeta.tmdbId?.let { if (!idsJson.has("tmdb")) idsJson.put("tmdb", it) }
            publicMeta.tvdbId?.let { if (!idsJson.has("tvdb")) idsJson.put("tvdb", it) }
            publicMeta.trailerUrl?.let { if (!idsJson.has("trailer")) idsJson.put("trailer", it) }
            mediaDao.upsertAll(
                listOf(
                    entity.copy(
                        posterUrl = entity.posterUrl ?: merged.posterUrl,
                        bannerUrl = entity.bannerUrl ?: merged.bannerUrl,
                        synopsis = if (manual) entity.synopsis ?: merged.synopsis else entity.synopsis ?: merged.synopsis,
                        year = entity.year ?: merged.year,
                        rating = entity.rating ?: merged.rating,
                        genresJson = if (entity.genresJson == "[]" && merged.genres.isNotEmpty()) {
                            org.json.JSONArray(merged.genres).toString()
                        } else entity.genresJson,
                        externalIdsJson = idsJson.toString(),
                    ),
                ),
            )
        }
    }

    private fun enrichMissingFromExtensions(details: MediaDetails) {
        if (details.title.isBlank()) return
        val needed = buildSet {
            if (details.trailerUrl.isNullOrBlank()) add(dev.endlesssea.extensions.api.model.ResourceKind.TRAILER)
            if (details.posterUrl.isNullOrBlank() || details.bannerUrl.isNullOrBlank() ||
                details.synopsis.isNullOrBlank() || details.genres.isEmpty()
            ) {
                add(dev.endlesssea.extensions.api.model.ResourceKind.METADATA)
            }
        }
        if (needed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val sourceNsfw = isSourceNsfw()
            val extra = runCatching {
                sharedExtractors.resolveMissingResources(
                    sourceExtId = extensionId,
                    request = dev.endlesssea.extensions.api.model.MissingResourceRequest(
                        title = details.title,
                        year = details.year,
                        mediaType = details.type,
                        needed = needed,
                    ),
                    allowNsfw = sourceNsfw,
                )
            }.getOrNull() ?: return@launch
            val current = _uiState.value.details ?: return@launch
            val merged = current.copy(
                posterUrl = current.posterUrl?.takeIf { it.isNotBlank() } ?: extra.posterUrl,
                bannerUrl = current.bannerUrl?.takeIf { it.isNotBlank() } ?: extra.bannerUrl,
                synopsis = current.synopsis?.takeIf { it.isNotBlank() } ?: extra.synopsis,
                genres = current.genres.ifEmpty { extra.genres },
            ).also { copy ->
                copy.rating = current.rating
                copy.ratingCount = current.ratingCount
                copy.characters = current.characters
                copy.trailerUrl = current.trailerUrl?.takeIf { it.isNotBlank() } ?: extra.trailerUrl
            }
            _uiState.update {
                it.copy(
                    details = merged,
                    trailerLoading = merged.trailerUrl.isNullOrBlank() && it.trailerLoading,
                )
            }
        }
    }

    private fun enrichFromTmdb(details: dev.endlesssea.extensions.api.model.MediaDetails) {
        val needsArt = prefs.enrichWithTmdb.value &&
            (details.posterUrl == null || details.bannerUrl == null || details.trailerUrl == null)
        val needsTrailer = details.trailerUrl.isNullOrBlank()
        if (!needsArt && !needsTrailer) return
        viewModelScope.launch {
            if (needsTrailer) _uiState.update { it.copy(trailerLoading = true) }
            if (needsArt) {
                runCatching {
                    val hit = trackers.searchTmdb(details.title).firstOrNull() ?: return@runCatching
                    val tmdb = trackers.enrich(hit.remoteId) ?: return@runCatching
                    val current = _uiState.value.details ?: return@runCatching
                    val enriched = current.copy(
                        posterUrl = current.posterUrl ?: tmdb.posterUrl,
                        bannerUrl = current.bannerUrl ?: tmdb.bannerUrl,
                        synopsis = current.synopsis ?: tmdb.synopsis,
                    )
                    enriched.trailerUrl = current.trailerUrl ?: tmdb.trailerUrl
                    enriched.characters = current.characters
                    enriched.rating = current.rating
                    enriched.ratingCount = current.ratingCount
                    _uiState.update { it.copy(details = enriched) }
                }
            }
            val current = _uiState.value.details
            if (current != null && current.trailerUrl.isNullOrBlank()) {
                val url = runCatching { TrailerLookup.find(http, current.title) }.getOrNull()
                val latest = _uiState.value.details
                if (!url.isNullOrBlank() && latest != null && latest.trailerUrl.isNullOrBlank()) {
                    latest.trailerUrl = url
                    _uiState.update { it.copy(details = latest, trailerLoading = false) }
                    return@launch
                }
            }
            _uiState.update { it.copy(trailerLoading = false) }
        }
    }

    /** Relance la recherche publique, sans effacer l'affiche ni le résumé. */
    fun refreshTrailer() {
        val details = _uiState.value.details ?: return
        details.trailerUrl = null
        _uiState.update { it.copy(details = details, trailerLoading = true) }
        viewModelScope.launch {
            val url = runCatching { TrailerLookup.find(http, details.title) }.getOrNull()
            val latest = _uiState.value.details ?: return@launch
            if (!url.isNullOrBlank() && latest.trailerUrl.isNullOrBlank()) latest.trailerUrl = url
            _uiState.update {
                it.copy(
                    details = latest,
                    trailerLoading = false,
                    message = if (url.isNullOrBlank()) "Aucune bande-annonce trouvée pour ce titre" else it.message,
                )
            }
        }
    }

    // ------------------------------------------- §suivi (conversation 11)

    /** Résultats de recherche d'un service (dialogue de rattachement). */
    data class TrackerSearchState(
        val service: String? = null,
        val loading: Boolean = false,
        val hits: List<dev.endlesssea.app.tracking.TrackerSearchHit> = emptyList(),
        val error: String? = null,
    )

    private val _trackerSearch = MutableStateFlow(TrackerSearchState())
    val trackerSearch: StateFlow<TrackerSearchState> = _trackerSearch

    val metadataServices = trackers.accounts.map { accounts ->
        val connected = accounts.filter { it.enabled && it.userName.isNotBlank() && it.service in setOf("ANILIST", "TMDB") }
            .map { it.service }
        (listOf("ANILIST") + connected).distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("ANILIST"))
    private val _metadataSearch = MutableStateFlow(TrackerSearchState())
    val metadataSearch: StateFlow<TrackerSearchState> = _metadataSearch
    private var metadataSearchJob: kotlinx.coroutines.Job? = null
    fun searchMetadata(service: String, query: String) {
        metadataSearchJob?.cancel()
        metadataSearchJob = viewModelScope.launch {
            _metadataSearch.value = TrackerSearchState(service = service, loading = true)
            val title = query.trim().ifBlank { _uiState.value.details?.title.orEmpty() }
            try {
                val hasAccount = trackers.accounts.first().any {
                    it.service == service && it.enabled && it.userName.isNotBlank()
                }
                val hits = if (hasAccount) {
                    trackers.searchChecked(service, title)
                } else if (service == "ANILIST") {
                    dev.endlesssea.app.tracking.MetadataEnricher.searchAniList(http, title)
                } else {
                    trackers.searchChecked(service, title)
                }
                kotlin.coroutines.coroutineContext.ensureActive()
                _metadataSearch.value = TrackerSearchState(service = service, hits = hits)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                _metadataSearch.value = TrackerSearchState(service = service, error = e.message ?: "Recherche indisponible")
            }
        }
    }

    /** Rattachement courant de cette fiche (null = non suivie). */
    val trackerLink: StateFlow<dev.endlesssea.data.db.TrackerLinkEntity?> = _trackerLink

    /** Services connectés et actifs : seuls ceux-là sont proposés au rattachement. */
    private val _connectedServices = MutableStateFlow<List<String>>(emptyList())
    val connectedServices: StateFlow<List<String>> = _connectedServices

    /** Tic de recomposition du bloc « Suivi » (mises à jour manuelles). */
    val trackerTick = MutableStateFlow(0)
    val defaultTrackerService get() = trackers.defaultService

    private fun refreshTracker() = viewModelScope.launch {
        _trackerLink.value = trackers.linkOf(mediaId)
        _connectedServices.value = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() && it.service != "TMDB" }
            .map { it.service }
    }

    fun dismissTrackerSearch() { _trackerSearch.value = TrackerSearchState() }

    /** Rattachement manuel : recherche le titre de la fiche sur le service choisi. */
    private fun restartAutoTrackerSearch(title: String) = viewModelScope.launch {
        val accounts = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() }
        val service = trackers.getDefaultService()?.takeIf { chosen -> accounts.any { it.service == chosen } }
            ?: _trackerLink.value?.service
            ?: accounts.firstOrNull()?.service
            ?: return@launch
        searchTracker(service, title)
    }

    fun searchTracker(service: String, query: String? = null) = viewModelScope.launch {
        _trackerSearch.value = TrackerSearchState(service = service, loading = true)
        val title = query?.takeIf { it.isNotBlank() } ?: _uiState.value.details?.title
            ?: dev.endlesssea.app.local.LocalNames.pretty(mediaId)
        val hits = trackers.search(service, title)
        _trackerSearch.value = TrackerSearchState(service = service, loading = false, hits = hits)
        if (hits.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                message = "Aucun résultat sur ${dev.endlesssea.app.tracking.TrackerRegistry.LABELS[service] ?: service}",
            )
        }
    }

    fun linkTracker(
        service: String, hit: dev.endlesssea.app.tracking.TrackerSearchHit,
        autoMatch: Boolean = false, season: Int? = null,
    ) {
        viewModelScope.launch {
            val linked = trackers.link(mediaId, service, hit, status = "WATCHING", autoMatchEpisodes = autoMatch, autoMatchSeason = season)
            if (!linked) {
                _uiState.value = _uiState.value.copy(message = "Rattachement annulé : impossible de vérifier la progression distante. Réessayez.")
                return@launch
            }
            _trackerSearch.value = TrackerSearchState()
            val local = localTrackerCount(season)
            if (local > 0) trackers.applyLocalProgress(mediaId, local)
            refreshTracker()
            trackerTick.value += 1
            _uiState.value = _uiState.value.copy(
                message = if (local > 0) "Rattaché : ${hit.title} · ép. $local repris du suivi local" else "Rattaché : ${hit.title}",
            )
            refreshTitleExtras(
                anilistOverride = hit.remoteId.toIntOrNull()?.takeIf { service == "ANILIST" },
                malOverride = hit.remoteId.toIntOrNull()?.takeIf { service == "MAL" },
            )
        }
    }

    /** Explicit metadata import is independent from choosing a progress tracker. */
    fun importTrackerMetadata(service: String, remoteId: String) = viewModelScope.launch {
        try {
            val hasAccount = trackers.accounts.first().any {
                it.service == service && it.enabled && it.userName.isNotBlank()
            }
            val metadata = if (hasAccount) {
                trackers.metadata(service, remoteId)
            } else if (service == "ANILIST") {
                remoteId.toIntOrNull()?.let { dev.endlesssea.app.tracking.MetadataEnricher.detailsAniList(http, it) }
            } else null
            if (metadata == null) error("Métadonnées non fournies par ce service")
            val old = mediaDao.byId(mediaId) ?: error("Fiche absente du cache")
            val ids = org.json.JSONObject(old.externalIdsJson)
            val title = old.customTitle?.takeUnless { it == ids.optString("metadata_import_title") } ?: metadata.title ?: old.customTitle
            val cover = old.customCoverUri?.takeUnless { it == ids.optString("metadata_import_cover") } ?: metadata.posterUrl ?: old.customCoverUri
            val manual = ids.optBoolean("local_manual_meta")
            ids.put("metadata_provider",service).put("metadata_remote_id",remoteId)
                .put("metadata_import_title",metadata.title).put("metadata_import_cover",metadata.posterUrl)
            val imported = old.copy(customTitle = title, customCoverUri = cover,
                synopsis = if (manual) old.synopsis else metadata.synopsis ?: old.synopsis,
                bannerUrl = metadata.bannerUrl ?: old.bannerUrl, year = metadata.year ?: old.year,
                genresJson = if (manual || metadata.genres.isEmpty()) old.genresJson else org.json.JSONArray(metadata.genres).toString(),
                externalIdsJson = ids.toString())
            mediaDao.upsertAll(listOf(imported))
            val anilistId = remoteId.toIntOrNull()?.takeIf { service == "ANILIST" }
            val malId = remoteId.toIntOrNull()?.takeIf { service == "MAL" }
            val extras = runCatching {
                val active = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() }
                extrasClient.titleExtras(
                    title = metadata.title ?: imported.customTitle ?: imported.title,
                    anilistId = anilistId,
                    malId = malId,
                    anilistToken = active.firstOrNull { it.service == "ANILIST" }?.accessToken,
                )
            }.getOrNull()
            val trailer = extras?.trailerUrl ?: metadata.trailerUrl
            if (extras != null || !trailer.isNullOrBlank()) {
                _titleExtras.value = (extras ?: _titleExtras.value).copy(
                    connected = true,
                    loading = false,
                    trailerUrl = trailer ?: extras?.trailerUrl,
                    themes = extras?.themes.orEmpty().ifEmpty { _titleExtras.value.themes },
                )
                persistTitleMedia(trailer, extras?.themes.orEmpty())
            }
            // No source reload: importing metadata must not wait on the video extension,
            // and must preserve its existing episodes and playback identifiers.
            val display = imported.toDetails()
            if (!trailer.isNullOrBlank()) display.trailerUrl = trailer
            _uiState.value = _uiState.value.copy(details = (_uiState.value.details ?: display).copy(
                title = display.title, posterUrl = display.posterUrl, bannerUrl = display.bannerUrl,
                synopsis = display.synopsis, genres = display.genres, year = display.year).also {
                if (!trailer.isNullOrBlank()) it.trailerUrl = trailer
            })
            _trackerSearch.value = TrackerSearchState()
            trackerTick.value += 1
            insights.forget(mediaId)
            if (isLocal) insights.refresh(mediaId, display.title, force = true)
            else refreshTitleExtras()
            fillMissingEpisodeCatalog(display, _uiState.value.episodes)
            restartAutoTrackerSearch(display.title)
            _uiState.value = _uiState.value.copy(message = "Métadonnées importées. La recherche tracker automatique reprend avec le nouveau titre.")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { _uiState.value = _uiState.value.copy(message = "Import impossible : ${e.message}") }
    }

    fun setEpisodeMatching(enabled: Boolean, season: Int?) = viewModelScope.launch {
        trackers.setEpisodeMatching(mediaId, enabled, season)
        refreshTracker()
    }

    /** Action explicite sur l'historique local ; ne modifie pas le compte distant. */
    fun markAllWatched() = markEpisodesWatched(_uiState.value.episodes.map { it.id }.toSet())

    /** Marque une sélection d'épisodes comme vue, sans modifier le tracker distant. */
    fun markEpisodesWatched(episodeIds: Set<String>) = viewModelScope.launch {
        val episodes = _uiState.value.episodes.filter { it.id in episodeIds }
        if (episodes.isEmpty()) return@launch
        historyDao.upsertAll(episodes.map { ep ->
            val old = historyDao.byEpisode(ep.id)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = ep.id, mediaId = mediaId,
                positionMs = old?.positionMs ?: 0L,
                durationMs = ep.durationMs ?: old?.durationMs ?: 0L, watched = true,
            )
        })
        watchedCount.value = historyDao.watchedCount(mediaId)
        if (resumeEpisodeId.value?.let { it in episodeIds } == true) resumeEpisodeId.value = null
        refreshResume()
    }

    fun unmarkEpisodesWatched(episodeIds: Set<String>) = viewModelScope.launch {
        val episodes = _uiState.value.episodes.filter { it.id in episodeIds }
        if (episodes.isEmpty()) return@launch
        historyDao.upsertAll(episodes.map { ep ->
            val old = historyDao.byEpisode(ep.id)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = ep.id, mediaId = mediaId,
                positionMs = 0L,
                durationMs = ep.durationMs ?: old?.durationMs ?: 0L,
                watched = false,
            )
        })
        refreshResume()
    }

    fun unlinkTracker() = viewModelScope.launch {
        trackers.unlink(mediaId)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Rattachement supprimé")
    }

    fun trackLocally() = viewModelScope.launch {
        val d = _uiState.value.details
        val title = d?.title?.takeIf { it.isNotBlank() } ?: dev.endlesssea.app.local.LocalNames.pretty(mediaId)
        val total = d?.episodeCount ?: _uiState.value.episodes.size.takeIf { it > 0 }
        trackers.ensureLocalAccount()
        trackers.saveLocalListMetadata(mediaId, title, d?.posterUrl, total)
        val remoteId = "local_${mediaId.hashCode()}"
        val hit = dev.endlesssea.app.tracking.TrackerSearchHit(
            remoteId = remoteId,
            title = title,
            posterUrl = d?.posterUrl,
            totalEpisodes = total,
            year = d?.year,
        )
        val ok = trackers.link(mediaId, "LOCAL", hit, status = "WATCHING")
        if (ok) {
            val local = localTrackerCount(null)
            if (local > 0) trackers.applyLocalProgress(mediaId, local)
            refreshTracker()
            trackerTick.value += 1
            _uiState.value = _uiState.value.copy(message = "Suivi local activé pour $title")
        }
    }

    fun updateCustomDisplay(customTitle: String?, customCoverUri: String?) = viewModelScope.launch {
        val old = mediaDao.byId(mediaId) ?: _uiState.value.details?.toEntity() ?: return@launch
        val nextTitle = customTitle?.trim()?.takeIf { it.isNotBlank() }
        val nextCover = customCoverUri?.trim()?.takeIf { it.isNotBlank() }
        val updated = old.copy(customTitle = nextTitle, customCoverUri = nextCover)
        mediaDao.upsertAll(listOf(updated))
        val cur = _uiState.value.details
        if (cur != null) {
            _uiState.value = _uiState.value.copy(
                details = cur.copy(
                    title = nextTitle ?: old.title,
                    posterUrl = nextCover ?: old.posterUrl,
                ).also { copy ->
                    copy.trailerUrl = cur.trailerUrl
                    copy.characters = cur.characters
                    copy.rating = cur.rating
                    copy.ratingCount = cur.ratingCount
                },
                message = "Fiche mise à jour",
            )
        }
    }

    fun setTrackerProgress(progress: Int) = viewModelScope.launch {
        val sent = trackers.setProgress(mediaId, progress)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = if (sent) "Progression synchronisée" else "Progression conservée, synchronisation en attente")
    }

    fun seasonTracks() = trackers.seasonTracks(mediaId)

    fun followSeason(
        season: Int,
        service: String,
        hit: dev.endlesssea.app.tracking.TrackerSearchHit,
        lang: String = "",
    ) = viewModelScope.launch {
        if (season <= 0 || service.isBlank() || hit.remoteId.isBlank()) return@launch
        val local = localTrackerCount(season, lang)
        val total = hit.totalEpisodes ?: 0
        trackers.saveSeasonTrack(
            mediaId,
            dev.endlesssea.app.tracking.SeasonTrack(
                season = season,
                service = service,
                remoteId = hit.remoteId,
                title = hit.title,
                progress = local,
                total = total,
                status = if (total > 0 && local >= total) "COMPLETED" else "WATCHING",
                lang = lang,
            ),
        )
        val pushed = trackers.pushSeasonTrack(mediaId, season, lang)
        trackerTick.value += 1
        val label = seasonTrackLabel(season, lang)
        _uiState.value = _uiState.value.copy(
            message = if (local > 0 && pushed) "$label suivie · ép. $local envoyé" else "$label suivie séparément",
        )
    }

    fun unfollowSeason(season: Int, lang: String = "") = viewModelScope.launch {
        trackers.removeSeasonTrack(mediaId, season, lang)
        trackerTick.value += 1
    }

    private fun seasonTrackLabel(season: Int, lang: String): String {
        val language = lang.takeIf { it.isNotBlank() }?.uppercase()
        return listOfNotNull("Saison $season", language).joinToString(" ")
    }

    /** Highest locally watched episode number in this fiche, season, or language. */
    private fun localTrackerCount(season: Int? = null, langId: String? = null): Int {
        val names = _uiState.value.details?.seasons?.associate { it.number to it.name }.orEmpty()
        val catalog = buildEpisodeCatalog(_uiState.value.episodes, names)
        val watched = watchedEpisodeIds.value
        val matched = catalog.slots.filter { slot ->
            slot.episode.id in watched &&
                (season == null || slot.displaySeason == season || slot.rawSeason == season) &&
                (langId.isNullOrBlank() || slot.language?.id == langId)
        }
        val highest = matched.mapNotNull { slot ->
            slot.episode.number.takeIf { it.isFinite() && it > 0f }?.toInt()
        }.maxOrNull() ?: 0
        return maxOf(highest, matched.size)
    }

    fun titleChoice(key: String): String? = when (key) {
        "quality" -> prefs.titleQuality(mediaId)
        "audioPref" -> prefs.titleAudio(mediaId)
        "skip" -> prefs.titleSkipSeconds(mediaId)?.toString()
        "mega" -> prefs.titleMegaSkipSeconds(mediaId)?.toString()
        else -> null
    }

    fun setTitleChoice(key: String, value: String?) {
        if (key == "skip" || key == "mega") prefs.setTitleNumber(mediaId, key, value?.toIntOrNull())
        else prefs.setTitleChoice(mediaId, key, value)
    }

    /** Bouton « +1 » : marque l'épisode suivant comme vu (envoi immédiat si possible). */
    fun markNextWatched() = viewModelScope.launch {
        val link = _trackerLink.value
        if (link == null) {
            _uiState.value = _uiState.value.copy(
                message = "Rattache d'abord cette fiche à un service (bloc Suivi).",
            )
            return@launch
        }
        trackers.setProgress(mediaId, link.progress + 1)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Progression : ${link.progress + 1} épisode(s) vu(s)")
    }

    /** Changement de statut : En cours / Terminé / À voir / Abandonné. */
    fun setTrackerStatus(status: String) = viewModelScope.launch {
        val link = _trackerLink.value
        if (link == null) {
            _uiState.value = _uiState.value.copy(message = "Rattache d'abord cette fiche à un service.")
            return@launch
        }
        val progress = if (status == "COMPLETED") {
            link.totalEpisodes.takeIf { it > 0 } ?: link.progress
        } else link.progress
        trackers.setProgress(mediaId, progress, status)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Statut mis à jour")
    }

    fun toggleFavorite() = viewModelScope.launch {
        val fav = !_uiState.value.favorite
        libraryDao.upsert(
            LibraryEntity(
                mediaId = mediaId,
                category = _uiState.value.details?.type?.name ?: "ANIME",
                favorite = fav,
            ),
        )
        _uiState.value = _uiState.value.copy(
            favorite = fav, inLibrary = true,
            message = if (fav) "Ajouté aux favoris" else "Retiré des favoris",
        )
    }

    /** Résout les liens d'un épisode (serveurs × qualités, spec §14) avec mise en cache mémoire. */
    /**
     * Résout les lecteurs d'un épisode **au fil de l'eau** : chaque serveur prêt
     * est publié immédiatement (`EsExtension.loadLinksFlow`, repli automatique
     * sur `loadLinks` pour les extensions qui ne l'implémentent pas). La feuille
     * « Serveurs & priorité » affiche donc les lecteurs déjà résolus pendant que
     * les plus lents continuent de charger, au lieu d'attendre le dernier
     * timeout de 20 s.
     */
    private val linkJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private val linkGeneration = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun loadLinks(episode: Episode, force: Boolean = false, onDone: (List<VideoLink>) -> Unit = {}) {
        val cached = _uiState.value.linksByEpisode[episode.id]
        if (!force && cached != null) { onDone(cached); return }
        val running = linkJobs[episode.id]
        if (!force && running?.isActive == true) return
        val generation = (linkGeneration[episode.id] ?: 0) + 1
        linkGeneration[episode.id] = generation
        running?.cancel()
        _uiState.update {
            it.copy(
                linksLoadingEpisode = episode.id,
                linksByEpisode = if (force) it.linksByEpisode - episode.id else it.linksByEpisode,
            )
        }
        linkJobs[episode.id] = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            val sourceNsfw = isSourceNsfw()
            val collected = mutableListOf<VideoLink>()
            val failure = runCatching {
                dev.endlesssea.app.withCaptchaRetry {
                    withContext(Dispatchers.IO) {
                        withTimeoutOrNull(90_000) {
                            registry.instance(extensionId)
                                .linksFlowCompat(
                                    LinkRequest(episode = episode, mediaId = mediaId),
                                    sharedExtractors = sharedExtractors,
                                    allowNsfw = sourceNsfw,
                                )
                                .collect { link ->
                                    if (linkGeneration[episode.id] != generation) return@collect
                                    if (collected.none { it.url == link.url }) collected += link
                                    val partial = orderByLangPref(collected.toList())
                                    _uiState.update { state ->
                                        if (linkGeneration[episode.id] != generation) state
                                        else state.copy(linksByEpisode = state.linksByEpisode + (episode.id to partial))
                                    }
                                }
                        }
                    }
                }
            }.exceptionOrNull()
            if (failure is CancellationException) throw failure
            if (linkGeneration[episode.id] != generation) return@launch
            val currentDetails = _uiState.value.details
            val needStream = collected.isEmpty()
            val needSub = collected.isNotEmpty() && collected.all { it.subtitles.isEmpty() }
            if ((needStream || needSub) && currentDetails != null) {
                val needed = buildSet {
                    if (needStream) add(dev.endlesssea.extensions.api.model.ResourceKind.STREAM)
                    if (needSub) add(dev.endlesssea.extensions.api.model.ResourceKind.SUBTITLE)
                }
                val extra = runCatching {
                    sharedExtractors.resolveMissingResources(
                        sourceExtId = extensionId,
                        request = dev.endlesssea.extensions.api.model.MissingResourceRequest(
                            title = currentDetails.title,
                            year = currentDetails.year,
                            mediaType = currentDetails.type,
                            episodeNumber = episode.number.takeIf { it.isFinite() },
                            season = episode.season,
                            needed = needed,
                            hintUrl = episode.data ?: episode.id,
                        ),
                        allowNsfw = sourceNsfw,
                    )
                }.getOrNull()
                if (extra != null) {
                    if (needStream && extra.links.isNotEmpty()) {
                        val expanded = sharedExtractors.expandLinks(extra.links, allowNsfw = sourceNsfw)
                        expanded.forEach { link ->
                            if (collected.none { it.url == link.url }) collected += link
                        }
                    }
                    if (extra.subtitles.isNotEmpty() && collected.isNotEmpty()) {
                        for (i in collected.indices) {
                            val item = collected[i]
                            collected[i] = item.copy(
                                subtitles = (item.subtitles + extra.subtitles).distinctBy { it.url },
                            )
                        }
                    }
                }
            }
            analytics.recordUsage(
                extensionId = extensionId,
                action = dev.endlesssea.core.analytics.ExtensionUsageAction.EXTRACTION,
                success = collected.isNotEmpty(),
                rawErrorReason = failure?.message,
                throwable = failure,
                durationMs = System.currentTimeMillis() - startedAt,
                resultCount = collected.size,
            )
            if (collected.isEmpty()) {
                _uiState.update {
                    it.copy(
                        linksLoadingEpisode = if (it.linksLoadingEpisode == episode.id) null else it.linksLoadingEpisode,
                        linksByEpisode = it.linksByEpisode - episode.id,
                        message = when {
                            failure != null -> "Lecture impossible : " +
                                (failure.message?.take(120) ?: failure::class.java.simpleName)
                            else -> "Cette source n'a renvoyé aucun serveur pour cet épisode"
                        },
                    )
                }
            } else {
                val ordered = orderByLangPref(collected.toList())
                _uiState.update {
                    it.copy(
                        linksLoadingEpisode = if (it.linksLoadingEpisode == episode.id) null else it.linksLoadingEpisode,
                        linksByEpisode = it.linksByEpisode + (episode.id to ordered),
                    )
                }
                onDone(ordered)
            }
        }
    }

    /** Bouton « Relancer la recherche » : ignore le cache et la recherche en cours. */
    fun reloadLinks(episode: Episode) = loadLinks(episode, force = true)

    /** §fiche-serveurs : priorité des serveurs configurée par l'utilisateur (réglages). */
    fun serverPriority(): List<String> = prefs.serverOrder.value

    /** Priorise selon le profil utilisateur unifié (critères, langue, serveur, qualité et santé). */
    private fun orderByLangPref(links: List<VideoLink>): List<VideoLink> {
        if (links.size < 2) return links
        return dev.endlesssea.app.downloads.SourcePriorityEngine.rankForPlayback(
            links = links,
            config = prefs.buildPriorityConfig(mediaId),
        )
    }

    /** Lecture : met les liens dans le canal mémoire, puis [onReady] lance PlayerActivity. */
    /** §hors-ligne-prioritaire : fichier téléchargé correspondant à un épisode. */
    fun downloadedFor(episodeId: String): DeviceFileUi? =
        _uiState.value.deviceFiles.firstOrNull { it.episodeId == episodeId }

    /** Supprime un téléchargement (appui long). */
    fun deleteDeviceFile(f: DeviceFileUi) = viewModelScope.launch {
        if (!deleteDeviceFileNow(f)) {
            _uiState.value = _uiState.value.copy(message = "Suppression impossible : le fichier hors ligne est conservé.")
            return@launch
        }
        if (isLocal) load() else refreshDeviceFiles()
        _uiState.value = _uiState.value.copy(message = if (isLocal) "Fichier local supprimé." else "Fichier hors ligne supprimé ; l'épisode reste disponible depuis sa source.")
    }

    /** Supprime plusieurs téléchargements terminés après une confirmation explicite. */
    fun deleteDeviceFiles(files: List<DeviceFileUi>) = viewModelScope.launch {
        val uniqueFiles = files.filter { it.managedDownload }.distinctBy { it.targetUri }
        if (uniqueFiles.isEmpty()) return@launch
        var removed = 0
        uniqueFiles.forEach { file -> if (deleteDeviceFileNow(file)) removed++ }
        refreshDeviceFiles()
        val failed = uniqueFiles.size - removed
        _uiState.value = _uiState.value.copy(
            message = buildString {
                append("$removed téléchargement(s) supprimé(s)")
                if (failed > 0) append(" · $failed fichier(s) impossible(s) à supprimer")
            },
        )
    }

    private suspend fun deleteDeviceFileNow(f: DeviceFileUi): Boolean {
        val deleted = withContext(Dispatchers.IO) {
            if (!dev.endlesssea.app.local.DownloadLocator.exists(context, f.targetUri)) true
            else runCatching {
                val uri = android.net.Uri.parse(f.targetUri)
                if (uri.scheme == "content") androidx.documentfile.provider.DocumentFile.fromSingleUri(context, uri)?.delete() == true
                else java.io.File(uri.path ?: f.targetUri).delete()
            }.getOrDefault(false)
        }
        if (!deleted) return false
        if (f.managedDownload) downloads.cancel(f.id, deleteFiles = true)
        if (isLocal) {
            dev.endlesssea.app.local.LocalLibraryCache.publish(
                dev.endlesssea.app.local.LocalLibraryCache.files.value.filterNot { it.uri == f.targetUri },
            )
        }
        return true
    }

    /** Select offline/online at the moment of the tap, not from a stale badge. */
    fun openEpisode(episode: Episode, onReady: () -> Unit, onChooseServer: () -> Unit) = viewModelScope.launch {
        refreshEpisodeAvailability(episode.id)
        if (downloadedFor(episode.id) != null) {
            playEpisode(episode, onReady = onReady)
            return@launch
        }
        if (isLocal) {
            _uiState.value = _uiState.value.copy(message = "Fichier local inaccessible. Vérifiez le stockage et ses autorisations.")
            return@launch
        }
        val cached = _uiState.value.linksByEpisode[episode.id]
        if (!cached.isNullOrEmpty()) {
            playEpisode(episode, onReady = onReady)
            return@launch
        }
        loadLinks(episode) { links ->
            if (links.isEmpty()) {
                _uiState.value = _uiState.value.copy(message = "Aucun lien à ouvrir pour cet épisode")
            } else {
                playEpisode(episode, onReady = onReady)
            }
        }
    }

    private suspend fun refreshEpisodeAvailability(id: String) {
        if (isLocal) {
            val exists = withContext(Dispatchers.IO) { dev.endlesssea.app.local.DownloadLocator.exists(context, id) }
            if (!exists) _uiState.value = _uiState.value.copy(deviceFiles = _uiState.value.deviceFiles.filterNot { it.episodeId == id })
            return
        }
        val existingLocal = _uiState.value.deviceFiles.firstOrNull { !it.managedDownload && it.episodeId == id }
        val file = withContext(Dispatchers.IO) {
            dev.endlesssea.app.local.readableDownload(downloadsDao.completedForMedia(mediaId), id,
                { it.episodeId }, { it.targetUri }, { dev.endlesssea.app.local.DownloadLocator.exists(context, it) })
                ?.let { DeviceFileUi(id = it.id, label = it.fileName.removeSuffix(".part"),
                    sizeBytes = it.totalBytes, targetUri = it.targetUri, episodeId = it.episodeId,
                    location = it.displayPath.substringBeforeLast('/', "")) }
                ?: existingLocal?.takeIf { dev.endlesssea.app.local.DownloadLocator.exists(context, it.targetUri) }
        }
        _uiState.value = _uiState.value.copy(deviceFiles =
            _uiState.value.deviceFiles.filterNot { it.episodeId == id } + listOfNotNull(file))
    }

    private suspend fun offlineLinks(episodeId: String): List<VideoLink> = withContext(Dispatchers.IO) {
        if (isLocal) return@withContext if (dev.endlesssea.app.local.DownloadLocator.exists(context, episodeId))
            listOf(VideoLink(url = episodeId, streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN, server = "Local")) else emptyList()
        val task = dev.endlesssea.app.local.readableDownload(downloadsDao.completedForMedia(mediaId), episodeId,
            { it.episodeId }, { it.targetUri }, { dev.endlesssea.app.local.DownloadLocator.exists(context, it) })
        if (task != null) {
            return@withContext listOf(VideoLink(url = task.targetUri,
                streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN, server = "Téléchargé"))
        }
        val matchedLocal = _uiState.value.deviceFiles.firstOrNull { !it.managedDownload && it.episodeId == episodeId }
        if (matchedLocal != null && dev.endlesssea.app.local.DownloadLocator.exists(context, matchedLocal.targetUri)) {
            listOf(VideoLink(url = matchedLocal.targetUri,
                streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN, server = "Local"))
        } else emptyList()
    }

    fun playPrivate(onReady: () -> Unit = {}) {
        val episode = _uiState.value.episodes.firstOrNull { it.id == resumeEpisodeId.value } ?: _uiState.value.episodes.firstOrNull() ?: return
        dev.endlesssea.app.ui.player.PlayerLaunchStore.privateWatch = true
        playEpisode(episode, onReady = onReady)
    }

    fun currentScore(): Int = insights.score(mediaId)

    fun setLocalScore(score: Int) = viewModelScope.launch {
        val saved = insights.setScore(mediaId, score) ?: run {
            _uiState.update { it.copy(message = "La note est gardée dès qu'un titre public est reconnu.") }
            return@launch
        }
        val link = trackers.linkOf(mediaId)
        val account = link?.let { row -> trackers.accounts.first().firstOrNull { it.service == row.service && it.enabled && !it.accessToken.isNullOrBlank() } }
        val remoteId = link?.remoteId
        val pushed = if (account != null && !remoteId.isNullOrBlank()) {
            dev.endlesssea.app.tracking.pushScore(http, account, remoteId, score)
        } else false
        _uiState.update { it.copy(message = if (pushed) "Note $score/10 envoyée à ${account?.service}" else "Note ${saved.score}/10 gardée sur l'appareil") }
    }

    fun enqueueAllAudio(episode: Episode, scheduleOffPeak: Boolean = false) = viewModelScope.launch {
        val links = _uiState.value.linksByEpisode[episode.id].orEmpty().ifEmpty { resolveBatchLinks(episode) }
        val criteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            prefs.downloadPriorityOrder.value,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        )
        val chosen = links.filter {
            dev.endlesssea.app.downloads.SourcePriorityEngine.isDirectlyDownloadable(it)
        }.groupBy { it.audioLang }.mapNotNull { (_, group) ->
            selectBatchDownload(
                links = group,
                priority = prefs.sourcePriority.value + prefs.serverOrder.value,
                preferredQuality = prefs.titleQuality(mediaId) ?: prefs.preferredPlaybackQuality.value,
                preferredLanguage = prefs.titleAudio(mediaId) ?: prefs.preferredAudioLang.value,
                serverRanks = prefs.serverRanks.value,
                languageOrder = prefs.languagePriority.value,
                downloadCriteria = criteria,
                preferDirectDownloads = prefs.preferDirectDownload.value,
            ) ?: group.maxByOrNull { it.quality.pixels }
        }
        if (chosen.isEmpty()) {
            _uiState.update { it.copy(message = "Aucune langue téléchargeable") }
            return@launch
        }
        chosen.forEach { enqueueAndWait(episode, it, scheduleOffPeak = scheduleOffPeak) }
        val verb = if (scheduleOffPeak) "programmée(s) en heures creuses" else "ajoutée(s)"
        _uiState.update { it.copy(message = "${chosen.size} langue(s) audio $verb") }
    }

    private fun prefetchNext(current: Episode) {
        if (prefs.dataSaver.value || !prefs.wifiPrefetch.value || !dev.endlesssea.app.torrent.isWifi(context)) return
        if (dev.endlesssea.app.ui.player.PlayerLaunchStore.privateWatch) return
        val episodes = _uiState.value.episodes
        val next = episodes.getOrNull(episodes.indexOfFirst { it.id == current.id } + 1) ?: return
        if (downloadedFor(next.id) != null) return
        viewModelScope.launch {
            val criteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
                prefs.downloadPriorityOrder.value,
                dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
            )
            val best = selectBatchDownload(
                links = resolveBatchLinks(next),
                priority = prefs.sourcePriority.value + prefs.serverOrder.value,
                preferredQuality = prefs.titleQuality(mediaId) ?: prefs.preferredPlaybackQuality.value,
                preferredLanguage = prefs.titleAudio(mediaId) ?: prefs.preferredAudioLang.value,
                serverRanks = prefs.serverRanks.value,
                languageOrder = prefs.languagePriority.value,
                downloadCriteria = criteria,
                preferDirectDownloads = prefs.preferDirectDownload.value,
            ) ?: return@launch
            enqueueAndWait(next, best)
            _uiState.update { it.copy(message = "Prochain épisode préchargé en Wi-Fi") }
        }
    }

    val privatePlayback = prefs.privatePlayback
    fun setPrivatePlayback(enabled: Boolean) = prefs.setPrivatePlayback(enabled)

    fun toggleEpisodeWatched(episodeId: String) = viewModelScope.launch {
        val episode = _uiState.value.episodes.firstOrNull { it.id == episodeId } ?: return@launch
        val old = historyDao.byEpisode(episodeId)
        val next = old?.watched != true
        historyDao.upsert(
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = episodeId,
                mediaId = mediaId,
                positionMs = if (next) old?.durationMs ?: episode.durationMs ?: 1L else 0L,
                durationMs = episode.durationMs ?: old?.durationMs ?: 0L,
                watched = next,
            ),
        )
        if (next && resumeEpisodeId.value == episodeId) resumeEpisodeId.value = null
        refreshResume()
    }

    fun playEpisode(episode: Episode, startIndex: Int = 0, pickBest: Boolean = true, onReady: () -> Unit = {}) = viewModelScope.launch {
        dev.endlesssea.app.ui.player.PlayerLaunchStore.privateWatch = prefs.privatePlayback.value
        prefetchNext(episode)
        refreshEpisodeAvailability(episode.id)
        // §épisode-suivant : la file = tous les épisodes de la fiche, dans l'ordre ;
        // les liens des voisins sont résolus à la demande par ce résolveur.
        val all = _uiState.value.episodes
        dev.endlesssea.app.ui.player.PlayerLaunchStore.setQueue(
            all.map { ep ->
                dev.endlesssea.app.ui.player.PlayerLaunchStore.QueueItem(
                    title = buildEpisodeTitle(ep),
                    episodeId = ep.id,
                    links = downloadedFor(ep.id)?.let { local ->
                        listOf(VideoLink(url = local.targetUri, streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                            quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN, server = "Téléchargement"))
                    } ?: _uiState.value.linksByEpisode[ep.id].orEmpty(),
                    downloaded = downloadedFor(ep.id) != null,
                    thumbnailUrl = ep.thumbnailUrl, season = ep.season, episodeNumber = ep.number,
                    durationMs = ep.durationMs ?: 0L, mediaId = mediaId,
                    markers = markersForEpisode(ep.id),
                )
            },
            all.indexOfFirst { it.id == episode.id },
        )
        dev.endlesssea.app.ui.player.PlayerLaunchStore.resolver = { id ->
            val localLinks = offlineLinks(id)
            val ep = _uiState.value.episodes.firstOrNull { it.id == id }
            if (localLinks.isNotEmpty()) {
                localLinks
            } else if (ep == null || isLocal) {
                emptyList()
            } else {
                _uiState.value.linksByEpisode[id] ?: withContext(Dispatchers.IO) {
                    val out = mutableListOf<VideoLink>()
                    val sourceNsfw = isSourceNsfw()
                    runCatching {
                        registry.instance(extensionId)
                            .linksFlowCompat(
                                LinkRequest(episode = ep, mediaId = mediaId),
                                sharedExtractors = sharedExtractors,
                                allowNsfw = sourceNsfw,
                            )
                            .collect { out += it }
                    }
                    orderByLangPref(out)
                }
            }
        }

        // §hors-ligne-prioritaire : si l'épisode est déjà téléchargé, on lit le
        // FICHIER LOCAL même quand les données mobiles sont actives.
        val local = downloadedFor(episode.id)
        if (local != null) {
            playDeviceFile(local, onReady)
            return@launch
        }

        if (isLocal) {
            _uiState.value = _uiState.value.copy(message = "Fichier local inaccessible. Vérifiez le stockage.")
            return@launch
        }
        val existing = _uiState.value.linksByEpisode[episode.id]
        if (existing != null) {
            routeOpen(episode, existing, startIndex, pickBest, onReady)
            return@launch
        }
        loadLinks(episode) { links -> routeOpen(episode, links, startIndex, pickBest, onReady) }
    }

    private fun routeOpen(episode: Episode, links: List<VideoLink>, startIndex: Int, pickBest: Boolean, onReady: () -> Unit) {
        if (links.isEmpty()) {
            _uiState.value = _uiState.value.copy(message = "Aucun lien à ouvrir pour cet épisode")
            return
        }
        val preference = prefs.titleQuality(mediaId) ?: prefs.preferredPlaybackQuality.value
        val index = if (pickBest) preferredOpenIndex(links, preference) else startIndex.coerceIn(0, links.lastIndex)
        val chosen = links[index]
        val title = episode.title.orEmpty().ifBlank { buildEpisodeTitle(episode) }
        when (openKind(chosen.url, chosen.streamType)) {
            OpenKind.TORRENT -> dev.endlesssea.app.ui.player.PlayConfirm.request(title) {
                val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, chosen.url, title)
                _uiState.value = _uiState.value.copy(
                    message = if (ok) "Lien torrent de l'extension envoyé au moteur. Ouvre Téléchargements, puis Torrents, pour lancer la lecture."
                    else "Données mobiles désactivées dans Statistiques.",
                )
            }
            OpenKind.PAGE -> dev.endlesssea.app.ui.player.PlayConfirm.request(title) {
                context.startActivity(
                    android.content.Intent(context, TrailerActivity::class.java)
                        .putExtra("url", chosen.url)
                        .putExtra("title", title)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            OpenKind.EXTERNAL -> dev.endlesssea.app.ui.player.PlayConfirm.request(title) {
                if (!viewExternal(context, chosen.url)) {
                    _uiState.value = _uiState.value.copy(message = "Aucune application ne peut ouvrir ce lien")
                }
            }
            OpenKind.PLAYER -> {
                dev.endlesssea.app.ui.player.PlayerLaunchStore.set(
                    title = buildEpisodeTitle(episode), mediaId = mediaId, episodeId = episode.id,
                    links = links, startIndex = index,
                )
                onReady()
            }
        }
    }

    /** Téléchargement en un clic : met en file le lien choisi (spec §14). */
    fun enqueue(episode: Episode, link: VideoLink, scheduleOffPeak: Boolean = false) = viewModelScope.launch {
        runCatching { enqueueAndWait(episode, link, scheduleOffPeak = scheduleOffPeak) }
            .onSuccess { fileName ->
                val label = if (scheduleOffPeak) "Programmé en heures creuses : $fileName" else "Téléchargement ajouté : $fileName"
                _uiState.value = _uiState.value.copy(message = label)
            }
            .onFailure { error -> _uiState.value = _uiState.value.copy(message = error.message ?: "Téléchargement impossible") }
    }

    /**
     * « Tout télécharger » : pour chaque épisode, résout les liens et met en file
     * un fichier direct ou HLS compatible avec les filtres. Les embeds restent
     * réservés à la lecture.
     */
    private suspend fun resolveBatchLinks(episode: Episode, ignoreCache: Boolean = false): List<VideoLink> {
        if (!ignoreCache) {
            _uiState.value.linksByEpisode[episode.id]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val links = mutableListOf<VideoLink>()
        val sourceNsfw = isSourceNsfw()
        dev.endlesssea.app.withCaptchaRetry {
            withTimeoutOrNull(45_000) {
                withContext(Dispatchers.IO) {
                    registry.instance(extensionId)
                        .linksFlowCompat(
                            LinkRequest(episode = episode, mediaId = mediaId),
                            sharedExtractors = sharedExtractors,
                            allowNsfw = sourceNsfw,
                        )
                        .collect { link -> if (links.none { it.url == link.url }) links += link }
                }
            }
        }
        if (links.isEmpty()) {
            val details = _uiState.value.details
            if (details != null) {
                val extra = runCatching {
                    sharedExtractors.resolveMissingResources(
                        sourceExtId = extensionId,
                        request = dev.endlesssea.extensions.api.model.MissingResourceRequest(
                            title = details.title,
                            year = details.year,
                            mediaType = details.type,
                            episodeNumber = episode.number.takeIf { it.isFinite() },
                            season = episode.season,
                            needed = setOf(dev.endlesssea.extensions.api.model.ResourceKind.STREAM),
                            hintUrl = episode.data ?: episode.id,
                        ),
                        allowNsfw = sourceNsfw,
                    )
                }.getOrNull()
                if (extra != null && extra.links.isNotEmpty()) {
                    sharedExtractors.expandLinks(extra.links, allowNsfw = sourceNsfw).forEach { link ->
                        if (links.none { it.url == link.url }) links += link
                    }
                }
            }
        }
        val expanded = upgradeEmbedsForDownload(links, sourceNsfw)
        val resolved = orderByLangPref(expanded.distinctBy { Triple(it.url, it.audioLang, it.quality) })
        if (resolved.isNotEmpty()) {
            _uiState.update { it.copy(linksByEpisode = it.linksByEpisode + (episode.id to resolved)) }
        }
        return resolved
    }

    /** Tente d'extraire des flux directs (.m3u8/.mp4/.mpd) à partir d'embeds ou pages quand aucun lien direct n'existe. */
    private suspend fun upgradeEmbedsForDownload(raw: List<VideoLink>, sourceNsfw: Boolean): List<VideoLink> {
        if (raw.isEmpty() || raw.any { dev.endlesssea.app.downloads.SourcePriorityEngine.isDirectlyDownloadable(it) }) {
            return raw
        }
        val out = raw.toMutableList()
        val embeds = raw.filter {
            it.streamType == dev.endlesssea.extensions.api.model.StreamType.EMBED &&
                (it.url.startsWith("http://", true) || it.url.startsWith("https://", true))
        }.take(3)
        for (embed in embeds) {
            val referer = embed.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value
            val fromExtractors = runCatching {
                sharedExtractors.resolveEmbed(embed.url, referer, allowNsfw = sourceNsfw)
            }.getOrDefault(emptyList())
            val directFromExt = fromExtractors.filter {
                dev.endlesssea.app.downloads.SourcePriorityEngine.isDirectlyDownloadable(it)
            }.map { extracted ->
                extracted.copy(
                    server = extracted.server.ifBlank { embed.server },
                    audioLang = if (extracted.audioLang == dev.endlesssea.extensions.api.model.AudioLang.OTHER) embed.audioLang else extracted.audioLang,
                    subtitles = (extracted.subtitles + embed.subtitles).distinctBy { it.url },
                )
            }
            if (directFromExt.isNotEmpty()) {
                directFromExt.forEach { d -> if (out.none { it.url == d.url }) out += d }
                break
            }
            val sniffed = dev.endlesssea.app.downloads.HeadlessStreamSniffer.sniff(
                context = context,
                pageUrl = embed.url,
                initialHeaders = embed.headers,
            )
            if (sniffed != null) {
                val streamType = when (sniffed.streamKind) {
                    "HLS" -> dev.endlesssea.extensions.api.model.StreamType.HLS
                    "DASH" -> dev.endlesssea.extensions.api.model.StreamType.DASH
                    else -> dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE
                }
                val upgraded = embed.copy(url = sniffed.url, streamType = streamType, headers = embed.headers + sniffed.headers)
                if (out.none { it.url == upgraded.url }) out += upgraded
                break
            }
        }
        return out
    }

    /**
     * Résolution en streaming : dès qu'un lien directement téléchargeable arrive, on le renvoie ;
     * sinon les embeds/pages recueillis passent par les extracteurs + sniffer headless.
     */
    private suspend fun resolveUntilDownloadable(
        episode: Episode,
        serverPriority: List<String>,
        excludedServers: Set<String>,
        language: dev.endlesssea.extensions.api.model.AudioLang?,
        quality: dev.endlesssea.extensions.api.model.Quality?,
        preferredQuality: String,
        preferredLanguage: String,
    ): List<VideoLink> {
        val criteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            prefs.downloadPriorityOrder.value,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        )
        val combinedPriority = prefs.sourcePriority.value + serverPriority
        fun candidates(links: List<VideoLink>, includeEmbeds: Boolean = false) = rankBatchDownloadCandidates(
            links = links,
            priority = combinedPriority,
            excluded = excludedServers,
            language = language,
            quality = quality,
            preferredQuality = preferredQuality,
            preferredLanguage = preferredLanguage,
            serverRanks = prefs.serverRanks.value,
            languageOrder = prefs.languagePriority.value,
            downloadCriteria = criteria,
            preferDirectDownloads = prefs.preferDirectDownload.value,
            includeEmbedsFallback = includeEmbeds,
        )

        val cached = _uiState.value.linksByEpisode[episode.id].orEmpty()
        val cachedDirect = candidates(cached, includeEmbeds = false)
        if (cachedDirect.isNotEmpty()) return cachedDirect

        val collected = cached.toMutableList()
        fun distinct() = collected.distinctBy { Triple(it.url, it.audioLang, it.quality) }
        val sourceNsfw = isSourceNsfw()
        dev.endlesssea.app.withCaptchaRetry {
            var readyDirect: List<VideoLink> = emptyList()
            withTimeoutOrNull(45_000) {
                try {
                    registry.instance(extensionId)
                        .linksFlowCompat(
                            LinkRequest(episode = episode, mediaId = mediaId),
                            sharedExtractors = sharedExtractors,
                            allowNsfw = sourceNsfw,
                        )
                        .collect { link ->
                            if (collected.none { it.url == link.url }) collected += link
                            val ready = distinct()
                            _uiState.update { it.copy(linksByEpisode = it.linksByEpisode + (episode.id to orderByLangPref(ready))) }
                            val direct = candidates(ready, includeEmbeds = false)
                            if (direct.isNotEmpty()) {
                                readyDirect = direct
                                throw kotlinx.coroutines.CancellationException("link ready")
                            }
                        }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    if (readyDirect.isEmpty()) throw cancelled
                }
            }
        }

        if (collected.isEmpty()) {
            resolveBatchLinks(episode, ignoreCache = true).forEach { link ->
                if (collected.none { it.url == link.url }) collected += link
            }
        }
        val upgraded = upgradeEmbedsForDownload(distinct(), sourceNsfw)
        if (upgraded.isNotEmpty()) {
            _uiState.update { it.copy(linksByEpisode = it.linksByEpisode + (episode.id to orderByLangPref(upgraded))) }
        }
        return candidates(upgraded, includeEmbeds = true)
    }

    val batchScanProgress = MutableStateFlow<String?>(null)
    private var batchScanJob: kotlinx.coroutines.Job? = null

    fun scanBatchServers() {
        if (batchScanJob?.isActive == true) return
        startServerScan(ignoreCache = false)
    }

    /** Vide le cache et relance la recherche, sans attendre la fin du scan précédent. */
    fun rescanServers() = startServerScan(ignoreCache = true)

    private fun startServerScan(ignoreCache: Boolean) {
        batchScanJob?.cancel()
        if (ignoreCache) _uiState.update { it.copy(linksByEpisode = emptyMap(), linksLoadingEpisode = null) }
        batchScanJob = viewModelScope.launch {
            val failed = AtomicInteger()
            try {
                val episodes = _uiState.value.episodes
                val done = AtomicInteger()
                batchScanProgress.value = "Scan des serveurs : 0/${episodes.size}"
                val gate = Semaphore(2)
                coroutineScope {
                    episodes.map { episode ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                ensureActive()
                                val downloaded = downloadedFor(episode.id) != null
                                try { resolveBatchLinks(episode, ignoreCache || downloaded) }
                                catch (e: CancellationException) { throw e }
                                catch (e: Exception) { failed.incrementAndGet() }
                                val n = done.incrementAndGet()
                                batchScanProgress.value = "Scan des serveurs : $n/${episodes.size}"
                            }
                        }
                    }.forEach { job ->
                        runCatching { job.await() }.onFailure { if (it is CancellationException) throw it }
                    }
                }
                if (failed.get() > 0) _uiState.update { it.copy(message = "${failed.get()} épisode(s) sans réponse pendant le scan") }
            } finally { batchScanProgress.value = null }
        }
    }
    fun cancelBatchScan() { batchScanJob?.cancel() }

    fun enqueueAll(
        episodes: List<Episode> = this._uiState.value.episodes,
        serverPriority: List<String> = prefs.serverOrder.value,
        excludedServers: Set<String> = emptySet(),
        language: dev.endlesssea.extensions.api.model.AudioLang? = null,
        quality: dev.endlesssea.extensions.api.model.Quality? = null,
        redownloadExisting: Boolean = false,
        allAudio: Boolean = false,
        scheduleOffPeak: Boolean = false,
    ) = viewModelScope.launch {
        if (_uiState.value.batchRunning || episodes.isEmpty()) return@launch
        batchScanJob?.cancel()
        _uiState.update { it.copy(batchRunning = true, message = "Démarrage immédiat des épisodes prêts…") }
        val added = AtomicInteger()
        val streamOnly = AtomicInteger()
        val failed = AtomicInteger()
        val alreadyThere = AtomicInteger()
        val preferredQuality = prefs.titleQuality(mediaId) ?: prefs.preferredPlaybackQuality.value
        val preferredLanguage = prefs.titleAudio(mediaId) ?: prefs.preferredAudioLang.value
        val ranks = prefs.serverRanks.value
        val criteria = dev.endlesssea.app.downloads.PriorityCriterion.decode(
            prefs.downloadPriorityOrder.value,
            dev.endlesssea.app.downloads.PriorityCriterion.DEFAULT_DOWNLOAD,
        )
        val combinedPriority = prefs.sourcePriority.value + serverPriority
        val preferDirect = prefs.preferDirectDownload.value

        fun selectSingleCandidates(pool: List<VideoLink>, includeEmbeds: Boolean): List<VideoLink> =
            rankBatchDownloadCandidates(
                links = pool,
                priority = combinedPriority,
                excluded = excludedServers,
                language = language,
                quality = quality,
                preferredQuality = preferredQuality,
                preferredLanguage = preferredLanguage,
                serverRanks = ranks,
                languageOrder = prefs.languagePriority.value,
                downloadCriteria = criteria,
                preferDirectDownloads = preferDirect,
                includeEmbedsFallback = includeEmbeds,
            )

        fun selectPerLang(pool: List<VideoLink>): List<VideoLink> = pool
            .filter { dev.endlesssea.app.downloads.SourcePriorityEngine.isDirectlyDownloadable(it) }
            .groupBy { it.audioLang }
            .mapNotNull { (_, group) ->
                selectBatchDownload(
                    links = group,
                    priority = combinedPriority,
                    excluded = excludedServers,
                    language = null,
                    quality = quality,
                    preferredQuality = preferredQuality,
                    preferredLanguage = preferredLanguage,
                    serverRanks = ranks,
                    languageOrder = prefs.languagePriority.value,
                    downloadCriteria = criteria,
                    preferDirectDownloads = preferDirect,
                ) ?: group.maxByOrNull { it.quality.pixels }
            }

        try {
            // 1) Séparer immédiatement ce qui est déjà prêt de ce qui reste à résoudre.
            val readyEpisodes = mutableListOf<Pair<Episode, List<VideoLink>>>()
            val unresolvedEpisodes = mutableListOf<Episode>()
            for (episode in episodes) {
                val already = downloadedFor(episode.id) != null
                if (already && !redownloadExisting) {
                    alreadyThere.incrementAndGet()
                    continue
                }
                val cached = _uiState.value.linksByEpisode[episode.id].orEmpty()
                val readyLinks = if (allAudio) selectPerLang(cached) else selectSingleCandidates(cached, includeEmbeds = false).take(1)
                if (readyLinks.isNotEmpty()) {
                    readyEpisodes += episode to readyLinks
                } else {
                    unresolvedEpisodes += episode
                }
            }

            // 2) Phase 1 : lancer SANS ATTENDRE tous les épisodes déjà résolus !
            for ((episode, pickedLinks) in readyEpisodes) {
                ensureActive()
                runCatching {
                    pickedLinks.forEach { link ->
                        val name = enqueueAndWait(episode, link, scheduleOffPeak = scheduleOffPeak)
                        val count = added.incrementAndGet()
                        _uiState.update { it.copy(message = "$count lancé(s) · $name") }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    failed.incrementAndGet()
                }
            }

            if (unresolvedEpisodes.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        message = if (added.get() > 0) {
                            "${added.get()} lancé(s) · résolution de ${unresolvedEpisodes.size} épisode(s) en cours…"
                        } else {
                            "Résolution de ${unresolvedEpisodes.size} épisode(s)…"
                        },
                    )
                }
                // 3) Phase 2 : résoudre et mettre en file chaque épisode restant au fur et à mesure, sans blocage global.
                coroutineScope {
                    val gate = Semaphore(3)
                    unresolvedEpisodes.map { episode ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                ensureActive()
                                try {
                                    if (allAudio) {
                                        val pool = resolveBatchLinks(episode)
                                        val perLang = selectPerLang(pool).ifEmpty {
                                            selectSingleCandidates(pool, includeEmbeds = true).take(1)
                                        }
                                        if (perLang.isEmpty()) {
                                            streamOnly.incrementAndGet()
                                        } else {
                                            perLang.forEach { chosen ->
                                                val name = enqueueAndWait(episode, chosen, scheduleOffPeak = scheduleOffPeak)
                                                val count = added.incrementAndGet()
                                                _uiState.update { it.copy(message = "$count lancé(s) · $name") }
                                            }
                                        }
                                    } else {
                                        val ranked = resolveUntilDownloadable(
                                            episode = episode,
                                            serverPriority = serverPriority,
                                            excludedServers = excludedServers,
                                            language = language,
                                            quality = quality,
                                            preferredQuality = preferredQuality,
                                            preferredLanguage = preferredLanguage,
                                        )
                                        if (ranked.isEmpty()) {
                                            streamOnly.incrementAndGet()
                                        } else {
                                            var enqueued = false
                                            for (candidate in ranked.take(3)) {
                                                val attempt = runCatching {
                                                    val name = enqueueAndWait(episode, candidate, scheduleOffPeak = scheduleOffPeak)
                                                    val count = added.incrementAndGet()
                                                    _uiState.update { it.copy(message = "$count téléchargement(s) lancé(s) · $name") }
                                                    enqueued = true
                                                }
                                                if (attempt.isSuccess) break
                                                val err = attempt.exceptionOrNull()
                                                if (err is CancellationException) throw err
                                                dev.endlesssea.app.downloads.SourcePriorityEngine.recordServerFailure(candidate.server)
                                            }
                                            if (!enqueued) failed.incrementAndGet()
                                        }
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    failed.incrementAndGet()
                                }
                            }
                        }
                    }.forEach { job ->
                        runCatching { job.await() }.onFailure { if (it is CancellationException) throw it }
                    }
                }
            }

            val parts = buildList {
                val n = added.get()
                if (n > 0) add("$n téléchargement${if (n > 1) "s" else ""} ajouté${if (n > 1) "s" else ""}")
                if (streamOnly.get() > 0) add("${streamOnly.get()} sans lien téléchargeable")
                if (failed.get() > 0) add("${failed.get()} sans réponse de la source")
                if (alreadyThere.get() > 0) add("${alreadyThere.get()} déjà sur l'appareil")
            }
            _uiState.update {
                it.copy(
                    batchRunning = false,
                    message = if (parts.isEmpty()) "Aucun fichier téléchargeable trouvé" else parts.joinToString(" · "),
                )
            }
        } finally { _uiState.update { it.copy(batchRunning = false) } }
    }

    fun enqueueExtra(label: String, url: String) = viewModelScope.launch {
        val trimmed = url.trim()
        val direct = dev.endlesssea.app.downloads.ExtraFiles.mediaUrl(trimmed)
        val resolvedLink = if (direct != null) {
            val type = when (dev.endlesssea.app.downloads.ExtraFiles.streamType(direct)) {
                "HLS" -> dev.endlesssea.extensions.api.model.StreamType.HLS
                "DASH" -> dev.endlesssea.extensions.api.model.StreamType.DASH
                else -> dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE
            }
            dev.endlesssea.extensions.api.model.VideoLink(
                url = direct,
                streamType = type,
                quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
                server = "Extra",
            )
        } else {
            val sourceNsfw = isSourceNsfw()
            val fromExtractors = runCatching {
                sharedExtractors.resolveEmbed(trimmed, allowNsfw = sourceNsfw)
            }.getOrDefault(emptyList())
            val best = fromExtractors.firstOrNull {
                it.streamType != dev.endlesssea.extensions.api.model.StreamType.EMBED
            } ?: fromExtractors.firstOrNull()
            when {
                best != null -> best
                trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) ->
                    dev.endlesssea.extensions.api.model.VideoLink(
                        url = trimmed,
                        streamType = dev.endlesssea.extensions.api.model.StreamType.EMBED,
                        quality = dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
                        server = "Extra",
                    )
                else -> null
            }
        }
        if (resolvedLink == null) {
            _uiState.value = _uiState.value.copy(message = "Lien invalide pour « $label ».")
            return@launch
        }
        val episode = dev.endlesssea.extensions.api.model.Episode(
            id = "extra:${resolvedLink.url.hashCode()}",
            number = 0f,
            title = label,
            data = resolvedLink.url,
        )
        val fileName = runCatching { enqueueAndWait(episode, resolvedLink) }.getOrElse { error ->
            _uiState.value = _uiState.value.copy(message = error.message ?: "Téléchargement impossible")
            return@launch
        }
        _uiState.value = _uiState.value.copy(message = "Téléchargement ajouté : $fileName")
    }

    fun downloadEpisodeSubtitle(
        episodeTitle: String,
        track: dev.endlesssea.extensions.api.model.SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ) = viewModelScope.launch {
        val seriesTitle = _uiState.value.details?.title ?: mediaKey
        _uiState.update { it.copy(message = "Téléchargement du sous-titre…") }
        val result = dev.endlesssea.app.downloads.SubtitleDownloader.downloadSubtitleTrack(
            context = context,
            http = http,
            storageRoot = prefs.storageRoot.value,
            seriesTitle = seriesTitle,
            episodeTitle = episodeTitle,
            track = track,
            headers = headers,
        )
        _uiState.update {
            it.copy(
                message = result.fold(
                    onSuccess = { saved -> "Sous-titre enregistré : ${saved.fileName}" },
                    onFailure = { err -> "Sous-titre impossible : ${err.message ?: "erreur"}" },
                ),
            )
        }
    }

    fun enqueueThemeSongs() = viewModelScope.launch {
        val songs = titleExtras.value.themes.filter { it.videoUrl != null || it.qualities.isNotEmpty() }
        if (songs.isEmpty()) {
            _uiState.value = _uiState.value.copy(message = "Aucun opening ou ending avec un fichier direct.")
            return@launch
        }
        songs.forEach { song ->
            val url = song.qualities.firstOrNull()?.url ?: song.videoUrl ?: return@forEach
            enqueueExtra("${song.kind} ${song.sequence ?: ""} ${song.title}".trim(), url)
        }
    }

    private suspend fun enqueueAndWait(episode: Episode, link: VideoLink, scheduleOffPeak: Boolean = false): String {
        if (dev.endlesssea.app.torrent.ExtensionTorrent.isTorrent(link)) {
            val title = episode.title.orEmpty()
            val ok = dev.endlesssea.app.torrent.ExtensionTorrent.start(context, link.url, title)
            if (!ok) error("Données mobiles désactivées dans Statistiques")
            return "torrent ${title.ifBlank { link.server }}"
        }
        if (!dev.endlesssea.app.net.MobileData.allowed(context)) {
            error("Données mobiles désactivées dans Statistiques")
        }
        val quality = link.quality.name
        val details = _uiState.value.details
        val fileName = FileNames.videoName(details?.title ?: mediaKey,
            movie = details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE,
            year = details?.year, season = episode.season, episode = episode.number,
            episodeTitle = episode.title, quality = link.quality.takeUnless { it == dev.endlesssea.extensions.api.model.Quality.UNKNOWN }?.label.orEmpty(), language = link.audioLang.name,
            extension = extensionFor(link))
        val sourceName = runCatching { registry.instance(extensionId).info.name }
            .getOrDefault(extensionId)
        val seriesName = _uiState.value.details?.title ?: mediaId
        val relDirs = listOf(
            dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR,
            sourceName, seriesName,
        )
        writeOfflineMetadata(relDirs, sourceName, seriesName)
        val dir = File(context.getExternalFilesDir(null), "EndlessSea").apply { mkdirs() }
        val task = DownloadTaskEntity(
            id = "dl-${System.currentTimeMillis()}-${episode.id.hashCode()}-${(0..9999).random()}",
            mediaId = mediaId, episodeId = episode.id,
            url = link.url,
            headersJson = if (link.headers.isEmpty()) "{}" else org.json.JSONObject(link.headers).toString(),
            server = link.server, quality = quality,
            streamType = link.streamType.name,
            targetUri = File(dir, fileName).toURI().toString(),
            fileName = fileName,
            displayPath = (relDirs + fileName).joinToString("/"),
            subtitlesJson = dev.endlesssea.core.subtitle.encodeSidecars(
                link.subtitles.map {
                    dev.endlesssea.core.subtitle.SidecarTrack(it.url, it.lang, it.label, it.format.name)
                },
            ),
            status = "QUEUED",
        )
        if (scheduleOffPeak) {
            val triggerAt = dev.endlesssea.downloader.OffPeakDownloadWorker.nextTriggerEpochMs(
                startHour = prefs.net.downloadScheduleStartHour.value,
                endHour = prefs.net.downloadScheduleEndHour.value,
            )
            downloads.schedule(task, triggerAt)
            val policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)
                .copy(offPeakOnly = true)
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.scheduleOffPeak(
                context = context,
                policy = policy,
            )
        } else {
            downloads.enqueue(task)
            startDownloadService()
        }
        return fileName
    }

    /**
     * §service-telechargement (conversation 10) : la file était purement
     * en mémoire — écran éteint, Android pouvait la geler. On remonte le moteur
     * en service au premier plan (wake-lock + notifications) dès le premier
     * épisode mis en file.
     */
    private fun startDownloadService() {
        runCatching {
            dev.endlesssea.downloader.DownloadService.start(context, downloads)
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value),
            )
        }.onFailure { e ->
            dev.endlesssea.core.diag.EsLog.e(
                "Download", "service", "Impossible de démarrer le service",
                e.message ?: e.javaClass.simpleName,
            )
        }
    }

    fun clearMessage() { _uiState.value = _uiState.value.copy(message = null) }

    private fun buildEpisodeTitle(episode: Episode): String {
        val base = _uiState.value.details?.title ?: mediaKey
        if (_uiState.value.details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE) return base
        val e = if (episode.number.isFinite()) "E${episode.number.toString().removeSuffix(".0")}" else episode.title.orEmpty()
        val s = episode.season?.let { "S$it:" } ?: ""
        return "$base $s$e"
    }

    /** One AniZip or Jikan call, and at most one TMDB season, only when titles or stills are missing. */
    private fun fillMissingEpisodeCatalog(
        details: dev.endlesssea.extensions.api.model.MediaDetails,
        episodes: List<dev.endlesssea.extensions.api.model.Episode>,
    ) {
        val needsLookup = episodes.isNotEmpty() && (
            isLocal || episodes.any { it.title.isNullOrBlank() || it.thumbnailUrl.isNullOrBlank() }
        )
        if (!needsLookup) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val ids = details.externalIds
            fun safeId(raw: String?) = raw?.trim()?.takeIf { it.matches(Regex("[A-Za-z0-9:_-]{1,40}")) }
            val link = runCatching { trackers.linkOf(mediaId) }.getOrNull()
            var anilist = safeId(ids["anilist"] ?: ids["anilist_id"])
                ?: link?.takeIf { it.service == "ANILIST" }?.let { safeId(it.remoteId.substringAfter(':')) }
            var mal = safeId(ids["mal"] ?: ids["mal_id"])
                ?: link?.takeIf { it.service == "MAL" }?.let { safeId(it.remoteId.substringAfter(':')) }
            if (anilist == null && mal == null && details.title.isNotBlank()) {
                val dollar = '$'
                val payload = org.json.JSONObject()
                    .put("query", "query(${dollar}search:String){Page(perPage:1){media(search:${dollar}search,type:ANIME,sort:SEARCH_MATCH){id idMal}}}")
                    .put("variables", org.json.JSONObject().put("search", dev.endlesssea.app.skip.cleanPlaybackTitle(details.title).ifBlank { details.title }.take(80)))
                val raw = runCatching {
                    http.newCall(
                        okhttp3.Request.Builder()
                            .url("https://graphql.anilist.co")
                            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                            .header("Accept", "application/json")
                            .header("User-Agent", "EndlessSea")
                            .build(),
                    ).execute().use { response -> if (response.isSuccessful) response.body?.string() else null }
                }.getOrNull()
                raw?.let { body ->
                    val media = org.json.JSONObject(body).optJSONObject("data")
                        ?.optJSONObject("Page")?.optJSONArray("media")?.optJSONObject(0)
                    anilist = media?.optInt("id")?.takeIf { it > 0 }?.toString()
                    mal = media?.optInt("idMal")?.takeIf { it > 0 }?.toString()
                }
            }
            val catalog = when {
                !anilist.isNullOrBlank() -> getJson("https://api.ani.zip/mappings?anilist_id=$anilist")?.let {
                    dev.endlesssea.app.tracking.parseAniZipEpisodes(it)
                }
                !mal.isNullOrBlank() -> getJson("https://api.ani.zip/mappings?mal_id=$mal")?.let {
                    dev.endlesssea.app.tracking.parseAniZipEpisodes(it)
                } ?: getJson("https://api.jikan.moe/v4/anime/$mal/episodes?page=1")?.let {
                    dev.endlesssea.app.tracking.parseJikanEpisodes(it)
                }
                else -> null
            }.orEmpty()
            var merged = dev.endlesssea.app.tracking.mergeCatalog(episodes, catalog)
            val tmdb = ids["tmdb"] ?: ids["tmdb_id"]
            val needsStill = merged.any { it.thumbnailUrl.isNullOrBlank() }
            if (needsStill && !tmdb.isNullOrBlank()) {
                val account = runCatching { trackers.accounts.first() }.getOrNull()
                    ?.firstOrNull { it.service == "TMDB" && it.enabled && !it.apiKey.isNullOrBlank() }
                val key = account?.apiKey
                val season = (merged.firstOrNull { it.thumbnailUrl.isNullOrBlank() }?.season ?: 1).coerceIn(1, 20)
                val tmdbId = safeId(tmdb)
                if (!key.isNullOrBlank() && tmdbId != null && details.type != dev.endlesssea.extensions.api.model.MediaType.MOVIE) {
                    val encoded = java.net.URLEncoder.encode(key, "UTF-8")
                    getJson(
                        "https://api.themoviedb.org/3/tv/$tmdbId/season/$season?api_key=$encoded&language=${prefs.metadataLanguage.value}",
                    )?.let { dev.endlesssea.app.tracking.parseTmdbSeason(it) }?.let {
                        merged = dev.endlesssea.app.tracking.mergeCatalog(merged, it)
                    }
                }
            }
            if (merged != episodes) {
                _uiState.value = _uiState.value.copy(episodes = merged)
                if (isLocal) {
                    runCatching {
                        episodeDao.upsertAll(merged.map { ep -> ep.toEntity(mediaId) })
                    }
                }
            }
        }
    }

    private fun getJson(url: String): String? = runCatching {
        http.newCall(
            okhttp3.Request.Builder().url(url).header("Accept", "application/json")
                .header("User-Agent", "EndlessSea").build(),
        ).execute().use { response ->
            if (!response.isSuccessful) {
                dev.endlesssea.core.diag.EsLog.e("Metadata", "EpisodeCatalog", "HTTP ${response.code}", url.substringBefore('?'))
                return null
            }
            response.body?.string()
        }
    }.onFailure {
        dev.endlesssea.core.diag.EsLog.e("Metadata", "EpisodeCatalog", "Catalogue indisponible", it.javaClass.simpleName)
    }.getOrNull()

    private fun extensionFor(link: VideoLink): String = when (link.streamType) {
        dev.endlesssea.extensions.api.model.StreamType.HLS -> ".ts"   // segments MPEG-TS assemblés
        dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE ->
            runCatching { java.net.URI(link.url).path.substringAfterLast('.', "").lowercase() }.getOrDefault("")
                .let { if (it in setOf("mp4","mkv","webm","ts","m4v","avi","mov")) ".$it" else ".mp4" }
        else -> ".mp4"
    }

    private fun MediaDetails.toEntity() = MediaEntity(
        id = mediaId, extensionId = extensionId, type = type.name,
        title = title, titleKey = FileNames.normalizedKey(title),
        synopsis = synopsis, posterUrl = posterUrl, bannerUrl = bannerUrl,
        year = year, status = status.name, rating = rating,
        episodeCount = episodeCount, durationMin = durationMin,
        genresJson = genres.joinToString(",", "[", "]") { "\"${it.replace("\"", "'")}\"" },
        altTitlesJson = altTitles.joinToString(",", "[", "]") { "\"${it.replace("\"", "'")}\"" },
        studiosJson = studios.joinToString(",", "[", "]") { "\"${it.replace("\"", "'")}\"" },
        languagesJson = languages.joinToString(",", "[", "]") { "\"${it.name}\"" },
        externalIdsJson = org.json.JSONObject(externalIds).toString(),
    )

    private fun Episode.toEntity(parentMediaId: String) = EpisodeEntity(
        id = id, mediaId = parentMediaId, season = season, number = number,
        title = title, thumbnailUrl = thumbnailUrl, durationMs = durationMs, data = data,
    )

    /** §hors-ligne : re-hydrate un épisode de la base (affichage sans la source). */
    private fun EpisodeEntity.toEpisode() = Episode(
        id = id, number = number, season = season, title = title,
        thumbnailUrl = thumbnailUrl, durationMs = durationMs, data = data,
    )

    private fun MediaEntity.toDetails() = MediaDetails(
        id = mediaId, url = mediaKey, title = customTitle ?: title,
        altTitles = runCatching { val a = org.json.JSONArray(altTitlesJson); (0 until a.length()).map { a.getString(it) } }
            .getOrDefault(emptyList()),
        synopsis = synopsis,
        posterUrl = customCoverUri ?: posterUrl, bannerUrl = bannerUrl,
        type = runCatching { dev.endlesssea.extensions.api.model.MediaType.valueOf(type) }
            .getOrDefault(dev.endlesssea.extensions.api.model.MediaType.ANIME),
        year = year,
        status = runCatching { dev.endlesssea.extensions.api.model.MediaStatus.valueOf(status ?: "UNKNOWN") }
            .getOrDefault(dev.endlesssea.extensions.api.model.MediaStatus.UNKNOWN),
        episodeCount = episodeCount, durationMin = durationMin,
        studios = runCatching { val a = org.json.JSONArray(studiosJson); (0 until a.length()).map { a.getString(it) } }.getOrDefault(emptyList()),
        genres = genresJson.removeSurrounding("[", "]").split(",")
            .map { it.trim().removeSurrounding("\"") }.filter { it.isNotBlank() },
        languages = runCatching {
            val a = org.json.JSONArray(languagesJson)
            (0 until a.length()).mapNotNull { index ->
                runCatching { dev.endlesssea.extensions.api.model.AudioLang.valueOf(a.getString(index)) }.getOrNull()
            }
        }.getOrDefault(emptyList()),
        externalIds = runCatching {
            val obj = org.json.JSONObject(externalIdsJson)
            obj.keys().asSequence().associateWith { key -> obj.optString(key) }
        }.getOrDefault(emptyMap()),
    ).apply {
        this.rating = this@toDetails.rating
    }
}
