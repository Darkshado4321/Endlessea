package dev.endlesssea.app.ui.details

import dev.endlesssea.app.ui.common.safeLaunch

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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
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
    private val themeDataStore: dev.endlesssea.app.ui.theme.ThemeDataStore,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val http: okhttp3.OkHttpClient,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val rawId: String = savedStateHandle.get<String>("id")
        ?: dev.endlesssea.app.local.LocalMediaIds.series(checkNotNull(savedStateHandle.get<String>("folder")))
    val mediaId: String = if (rawId.contains("%3A", ignoreCase = true) && !rawId.contains(':')) {
        android.net.Uri.decode(rawId)
    } else rawId
    val isLocal: Boolean = mediaId.startsWith("local:")
    val localFolder: String? = mediaId.removePrefix("local:").takeIf { isLocal }
    var localFiles: List<dev.endlesssea.app.ui.library.LocalVideoUi> = emptyList()
        private set
    private var loadJob: kotlinx.coroutines.Job? = null

    private val _uiState = MutableStateFlow(DetailsUiState())
    private val streamProbe = StreamProbe(http)

    /** §glisser-serveurs : ordre de priorité persistant des serveurs. */
    /** §progression-immersive : épisodes terminés / total (carte « Watching progress »). */
    val watchedCount = MutableStateFlow(0)
    val resumeEpisodeId = MutableStateFlow<String?>(null)
    val watchedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())

    /** §use-poster-color : teinte émotionnelle extraite de l'affiche (Réglages → Thème). */
    val usePosterColor = prefs.usePosterColor

    /**
     * §3 : distinct de [usePosterColor], qui ne colore que le halo derriere
     * l'affiche. Celui-ci fait suivre **tout le theme**. Deux reglages
     * separes parce que ce sont deux effets d'ampleur tres differente, et
     * que le halo est actif par defaut depuis longtemps.
     */
    val followCoverTheme = prefs.followCoverTheme
    /** §tranche15-C : collections du profil actif (fil du titre sur la fiche). */
    val homeSectionPrefs = prefs.homeSectionPrefs
    /** §tranche15-C : dernier visionnage de ce titre (récap « Où vous en étiez »). */
    val lastWatchedAtMs = MutableStateFlow(0L)
    val lastEpisodeProgress = MutableStateFlow<Float?>(null)

    /** Thème global (mode + intensité couleur d'affiche, tranche 14-M). */
    val themeConfig = themeDataStore.themeConfig
    val enableAnimation = prefs.enableAnimation

    val serverOrder = prefs.serverOrder

    /** §serveur-principal : fenetre de selection en attente, null si aucune. */
    data class ServerChoiceRequest(
        val episode: Episode,
        val links: List<VideoLink>,
        val options: List<ServerOption>,
        val onReady: () -> Unit,
    )
    private val _serverChoice = MutableStateFlow<ServerChoiceRequest?>(null)
    val serverChoice: StateFlow<ServerChoiceRequest?> = _serverChoice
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

    /**
     * §restes-t2 (ES-055) : similaires locaux par genres partagés,
     * depuis le cache média déjà présent — aucun appel réseau.
     */
    private val _localSimilar =
        kotlinx.coroutines.flow.MutableStateFlow<List<DetailsRelatedTitle>>(emptyList())
    val localSimilar: StateFlow<List<DetailsRelatedTitle>> = _localSimilar

    private suspend fun refreshLocalSimilar() {
        val details = _uiState.value.details ?: return
        if (details.genres.isEmpty()) {
            _localSimilar.value = emptyList()
            return
        }
        // §balayage-I : plafond appliqué en SQL (recentBounded), plus de
        // chargement de toute la table média pour n'en garder que 1000.
        val candidates = runCatching { mediaDao.recentBounded(1000) }
            .getOrDefault(emptyList())
            .map { media ->
                LocalSimilarCandidate(
                    mediaId = media.id,
                    title = media.customTitle?.takeIf { it.isNotBlank() }
                        ?: media.title,
                    posterUrl = media.customCoverUri?.takeIf { it.isNotBlank() }
                        ?: media.posterUrl,
                    year = media.year,
                    rating = media.rating,
                    genres = runCatching {
                        val array = org.json.JSONArray(media.genresJson)
                        (0 until minOf(array.length(), 12)).mapNotNull { i ->
                            array.optString(i).trim().takeIf { it.isNotEmpty() }
                        }
                    }.getOrDefault(emptyList()),
                )
            }
        _localSimilar.value = DetailsSimilar.localSimilar(
            currentMediaId = mediaId,
            currentGenres = details.genres,
            candidates = candidates,
        )
    }
    private val _titleExtras = MutableStateFlow(dev.endlesssea.app.tracking.TitleExtras())
    val titleExtras: StateFlow<dev.endlesssea.app.tracking.TitleExtras> = _titleExtras

    /** §presentations-modulaires : presentation choisie pour la fiche. */
    val detailsSkin: kotlinx.coroutines.flow.StateFlow<String> = prefs.sectionSkins
        .map { chosen ->
            dev.endlesssea.app.ui.skins.SectionSkins
                .section(dev.endlesssea.app.ui.skins.SectionSkins.SECTION_DETAILS)
                ?.normalize(chosen[dev.endlesssea.app.ui.skins.SectionSkins.SECTION_DETAILS])
                ?: "ambiance"
        }
        .stateIn(
            viewModelScope,
            kotlinx.coroutines.flow.SharingStarted.Eagerly,
            dev.endlesssea.app.ui.skins.SectionSkins
                .section(dev.endlesssea.app.ui.skins.SectionSkins.SECTION_DETAILS)
                ?.normalize(prefs.sectionSkins.value[dev.endlesssea.app.ui.skins.SectionSkins.SECTION_DETAILS])
                ?: "ambiance",
        )

    /** Paquet d'extension associé (préfixe avant le premier «: »). */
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
        safeLaunch {
            val name = runCatching { registry.instance(extensionId).info.name }.getOrNull()
            if (!name.isNullOrBlank()) sourceNameState.value = name
        }
        safeLaunch { trackers.links.collect { list -> _trackerLink.value = list.firstOrNull { it.mediaId == mediaId } } }
        safeLaunch {
            prefs.activeProfileId
                .flatMapLatest { historyDao.observeForMedia(it, mediaId) }
                .collect { rows ->
                watchedEpisodeIds.value = rows.filter { it.watched }.map { it.episodeId }.toSet()
                watchedCount.value = watchedEpisodeIds.value.size
                val latest = rows.maxByOrNull { it.updatedAt }
                lastWatchedAtMs.value = latest?.updatedAt ?: 0L
                lastEpisodeProgress.value = latest?.takeIf { it.durationMs > 0L }
                    ?.let { (it.positionMs.toFloat() / it.durationMs.toFloat()).coerceIn(0f, 1f) }
            }
        }
    }

    fun load(keepVisible: Boolean = false): kotlinx.coroutines.Job {
        loadJob?.cancel()
        return safeLaunch {
        val startedMs = System.currentTimeMillis()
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
                val localDetailsModel = catalog.media.toDetails(mediaKey)
                localDetailsModel.trailerUrl = localDetailsModel.externalIds["trailer"]?.takeIf { it.startsWith("https://") }
                applyStoredExtras(localDetailsModel)
                val localElapsedMs = dev.endlesssea.core.diag.PerformanceTracker.record(
                    operation = "details_local_load",
                    component = "local",
                    elapsedMs = System.currentTimeMillis() - startedMs,
                    detail = "id=$mediaId · ${episodes.size} fichier(s)",
                )
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    details = localDetailsModel,
                    episodes = episodes,
                    loadDurationMs = localElapsedMs,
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
                watchedCount.value = historyDao.watchedCount(prefs.activeProfileId.value, mediaId)
                resumeEpisodeId.value =
                    historyDao.resumeForMedia(prefs.activeProfileId.value, mediaId)?.episodeId
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    error = "Dossier inaccessible. Vérifiez que le dossier " +
                        "est toujours autorisé, puis réessayez.",
                )
            }
            return@safeLaunch
        }
        // §transition-fiche : contenu local AFFICHÉ TOUT DE SUITE (titre, affiche, épisodes
        // déjà vus, fichiers sur l'appareil) puis la source rafraîchit par-dessus.
        val cachedPair = withContext(Dispatchers.IO) {
            mediaDao.byId(mediaId) to episodeDao.ofMedia(mediaId).first()
        }
        cachedPair.first?.let { cached ->
            if (_uiState.value.details == null) {
                val shown = cached.toDetails(mediaKey)
                applyStoredExtras(shown)
                _uiState.value = _uiState.value.copy(details = shown)
                refreshLibraryFlags()
            }
        }
        // §hors-ligne : épisodes déjà en cache Room (la fiche n'apparaît jamais vide hors-ligne)
        if (_uiState.value.episodes.isEmpty() && cachedPair.second.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(
                episodes = cachedPair.second.map { it.toEpisode() },
            )
        }
        refreshDeviceFiles()
        // §suivi : rattachement + services connectés (bloc « Suivi » de la fiche)
        refreshTracker()
        // §progression-immersive : compteur d'épisodes terminés (carte « Watching progress »)
        safeLaunch(Dispatchers.IO) {
            val profileId = prefs.activeProfileId.value
            watchedCount.value = runCatching { historyDao.watchedCount(profileId, mediaId) }.getOrDefault(0)
            resumeEpisodeId.value =
                runCatching { historyDao.resumeForMedia(profileId, mediaId)?.episodeId }.getOrNull()
        }
        val remote = runCatching {
            withContext(Dispatchers.IO) {
                kotlinx.coroutines.withTimeout(15_000L) {
                    dev.endlesssea.app.withCaptchaRetry {
                        val ext = registry.instance(extensionId)
                        ext.load(mediaKey)
                    }
                }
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
            // `var` hors constructeur : data-class.copy ne les recopie pas.
            val displayed = details.copy(
                title = stored?.customTitle ?: details.title,
                posterUrl = stored?.customCoverUri ?: details.posterUrl,
                bannerUrl = if (metadataPinned) stored?.bannerUrl else details.bannerUrl,
                synopsis = if (metadataPinned) stored?.synopsis else details.synopsis,
                genres = if (metadataPinned) stored?.toDetails(mediaKey)?.genres.orEmpty() else details.genres,
                year = if (metadataPinned) stored?.year else details.year,
            ).also { copy ->
                copy.rating = details.rating
                copy.ratingCount = details.ratingCount
                copy.trailerUrl = details.trailerUrl
                copy.characters = details.characters; copy.related = details.related
            }
            applyStoredExtras(displayed)
            val elapsedMs = dev.endlesssea.core.diag.PerformanceTracker.record(
                operation = "details_remote_load",
                component = extensionId,
                elapsedMs = System.currentTimeMillis() - startedMs,
                detail = "id=$mediaId · ${episodes.size} ép.",
            )
            _uiState.value = _uiState.value.copy(
                loading = false, details = displayed, episodes = episodes,
                trailerLoading = displayed.trailerUrl.isNullOrBlank(),
                loadDurationMs = elapsedMs,
                episodesPage = 1,
                // On propose « charger plus » des qu'une liste existe : seule
                // la source sait s'il y a une suite, et elle ne le dira qu'en
                // repondant a la page 2. Une source sans pagination rend une
                // page vide, et le bouton disparait alors de lui-meme.
                canLoadMoreEpisodes = episodes.isNotEmpty(),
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
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
            dev.endlesssea.core.diag.EsLog.e(
                "Performance",
                extensionId,
                "Échec ouverture fiche (${elapsedMs} ms)",
                "id=$mediaId · ${e.message.orEmpty()}",
                recoverable = false,
            )
            // Repli sur le cache local (hors-ligne)
            val cached = mediaDao.byId(mediaId)
            if (cached != null) {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    details = cached.toDetails(mediaKey),
                    loadDurationMs = elapsedMs,
                    // §chantier-M : pas de message technique brut.
                    error = "Source injoignable : fiche locale affichée. " +
                        dev.endlesssea.core.net.OfflinePolicy.humanMessage(e),
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    loadDurationMs = elapsedMs,
                    error = "Impossible de charger cette fiche. " +
                        dev.endlesssea.core.net.OfflinePolicy.humanMessage(e),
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
        val incoming = details.toEntity(mediaId, extensionId)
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
    fun refreshDeviceFiles() = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        if (isLocal) return@safeLaunch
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
    ) = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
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
    private fun refreshResume() = safeLaunch {
        val history = runCatching { historyDao.observeForMedia(prefs.activeProfileId.value, mediaId).first() }
            .getOrDefault(emptyList())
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

    /**
     * §episodes-en-continu : ajoute la page d'episodes SUIVANTE a celle deja
     * affichee, sans rien remplacer.
     *
     * Pensé pour les sites a defilement infini, ou la fiche ne sert qu'un
     * premier lot. Les episodes deja presents sont conserves et la fusion se
     * fait par identifiant, pour qu'un chevauchement entre deux pages ne
     * produise pas de doublon.
     */
    fun loadMoreEpisodes() {
        val st = _uiState.value
        if (st.loadingMoreEpisodes || !st.canLoadMoreEpisodes) return
        val url = st.details?.url?.takeIf { it.isNotBlank() } ?: return
        if (isLocal) return

        _uiState.value = st.copy(loadingMoreEpisodes = true)
        viewModelScope.launch {
            val nextPage = st.episodesPage + 1
            val page = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    registry.instance(extensionId).loadEpisodes(url, nextPage)
                }
            }.getOrNull()

            val fetched = page?.items.orEmpty()
            if (fetched.isEmpty()) {
                // Rien de plus a offrir : on retire le bouton plutot que de
                // laisser l'utilisateur appuyer dans le vide.
                _uiState.value = _uiState.value.copy(
                    loadingMoreEpisodes = false,
                    canLoadMoreEpisodes = false,
                    message = if (page == null) "Cette source ne sait pas charger plus d'épisodes" else null,
                )
                return@launch
            }

            val merged = (_uiState.value.episodes + fetched)
                .distinctBy { it.id }
                .sortedWith(compareBy({ it.season ?: 0 }, { it.number }))
            _uiState.value = _uiState.value.copy(
                episodes = merged,
                episodesPage = nextPage,
                loadingMoreEpisodes = false,
                canLoadMoreEpisodes = page?.hasNextPage == true,
            )
        }
    }

    private fun refreshLibraryFlags() = safeLaunch {
        val profileId = prefs.activeProfileId.value
        val inLib = libraryDao.contains(profileId, mediaId)
        val fav = libraryDao.observeFavorites(profileId).first().any { it.mediaId == mediaId }
        val status = if (inLib) libraryDao.byMediaId(profileId, mediaId)?.status ?: "NONE" else "NONE"
        _uiState.value = _uiState.value.copy(inLibrary = inLib, favorite = fav, libraryStatus = status)
    }

    /** §29 : change le statut watchlist de la fiche (impose l'appartenance bibliothèque). */
    fun setLibraryStatus(status: String) = safeLaunch {
        if (status !in WATCH_STATUSES) return@safeLaunch
        if (!_uiState.value.inLibrary) {
            libraryDao.upsert(
                LibraryEntity(
                    mediaId = mediaId,
                    category = _uiState.value.details?.type?.name ?: "ANIME",
                    profileId = prefs.activeProfileId.value,
                ),
            )
            _uiState.value = _uiState.value.copy(inLibrary = true)
        }
        libraryDao.setStatus(prefs.activeProfileId.value, mediaId, status)
        _uiState.value = _uiState.value.copy(libraryStatus = status)
    }

    // --- Fiche de personnage (modele la référence) --------------------------------

    private val characterLookup = dev.endlesssea.app.people.CharacterLookup(http)
    private val _characterProfile =
        kotlinx.coroutines.flow.MutableStateFlow<dev.endlesssea.app.people.CharacterProfile?>(null)
    val characterProfile: kotlinx.coroutines.flow.StateFlow<dev.endlesssea.app.people.CharacterProfile?> =
        _characterProfile

    /** Ouvre la fiche d'un personnage du casting et va chercher ses details. */
    fun openCharacter(credit: dev.endlesssea.extensions.api.model.CharacterCredit) {
        // On affiche tout de suite ce que la fiche connait deja, puis on
        // complete : l'utilisateur ne reste pas devant une feuille vide.
        _characterProfile.value = dev.endlesssea.app.people.CharacterProfile(
            name = credit.name,
            imageUrl = credit.imageUrl,
            voiceActor = credit.voiceActor,
            loading = true,
        )
        safeLaunch {
            // Clef TMDB du compte si l'utilisateur en a configure une : elle
            // sert au repli pour les oeuvres absentes d'AniList.
            val tmdbKey = runCatching { trackers.accounts.first() }.getOrNull()
                ?.firstOrNull { it.service == "TMDB" && it.enabled && !it.apiKey.isNullOrBlank() }
                ?.apiKey
            val full = characterLookup.profile(
                credit.name,
                _uiState.value.details?.title,
                tmdbKey,
            )
            _characterProfile.value = full.copy(
                imageUrl = full.imageUrl ?: credit.imageUrl,
                voiceActor = credit.voiceActor ?: full.voiceActor,
                loading = false,
            )
        }
    }

    /**
     * §personnes : ouvre la fiche de la PERSONNE qui prete sa voix.
     *
     * Le nom du doubleur etait affiche en texte inerte. Chez la référence, les
     * personnages et les personnes partagent un meme modele, ce qui rend la
     * navigation croisee gratuite : un personnage mene a sa voix, qui mene
     * a ses autres roles.
     */
    fun openVoiceActor(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        // On empile le personnage courant pour pouvoir y revenir : ne jamais
        // retirer un point d'entree sans prevoir le chemin de retour.
        previousCharacter = _characterProfile.value
        _characterProfile.value = dev.endlesssea.app.people.CharacterProfile(
            name = clean,
            isPerson = true,
            loading = true,
        )
        safeLaunch {
            _characterProfile.value = characterLookup.personProfile(clean).copy(loading = false)
        }
    }

    /** Fiche depuis laquelle on a ouvert une personne, pour y revenir. */
    private var previousCharacter: dev.endlesssea.app.people.CharacterProfile? = null

    fun closeCharacter() {
        // Retour au personnage s'il y en avait un, sinon fermeture.
        val back = previousCharacter
        previousCharacter = null
        _characterProfile.value = back
    }

    // --- Categories de bibliotheque (modele la référence) ------------------------

    /** Categories personnelles disponibles pour ranger un titre. */
    val customCategories: kotlinx.coroutines.flow.StateFlow<List<String>> get() = prefs.customCategories

    /** Categories qui contiennent deja ce titre. */
    fun categoriesOfThisTitle(): Set<String> =
        prefs.customCategories.value.filterTo(mutableSetOf()) { mediaId in prefs.categoryItems(it) }

    fun createCategory(name: String) = prefs.addCustomCategory(name)

    /**
     * Range le titre dans exactement les categories cochees, et l'ajoute a la
     * bibliotheque s'il n'y etait pas. Decocher tout le retire des categories
     * sans le sortir de la bibliotheque.
     */
    fun applyCategories(chosen: Set<String>, fallbackCategory: String) = safeLaunch {
        prefs.customCategories.value.forEach { name ->
            val items = prefs.categoryItems(name)
            val has = mediaId in items
            val want = name in chosen
            if (want && !has) prefs.setCategoryItems(name, items + mediaId)
            if (!want && has) prefs.setCategoryItems(name, items - mediaId)
        }
        if (!_uiState.value.inLibrary) {
            libraryDao.upsert(
                LibraryEntity(mediaId = mediaId, category = fallbackCategory, profileId = prefs.activeProfileId.value),
            )
        }
        _uiState.value = _uiState.value.copy(
            inLibrary = true,
            message = when {
                chosen.isEmpty() -> "Ajouté à la bibliothèque"
                chosen.size == 1 -> "Ajouté à « ${chosen.first()} »"
                else -> "Ajouté à ${chosen.size} catégories"
            },
        )
    }

    fun toggleLibrary(category: String) = safeLaunch {
        if (_uiState.value.inLibrary) {
            libraryDao.remove(prefs.activeProfileId.value, mediaId)
        } else {
            libraryDao.upsert(
                LibraryEntity(mediaId = mediaId, category = category, profileId = prefs.activeProfileId.value),
            )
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
    /**
     * §chantier-M : les enrichissements automatiques (AniList/TMDB/
     * extensions publiques, catalogue d'épisodes, extras tracker) sont des
     * appels publics imposés à l'ouverture d'une fiche — y compris locale.
     * Hors ligne, la fiche locale/cache s'affiche seule, sans spinner.
     */
    private fun automaticPublicAllowed(): Boolean =
        dev.endlesssea.app.net.MobileData.availability(context)
            .allowsAutomaticPublicCall

    private fun refreshTitleExtras(anilistOverride: Int? = null, malOverride: Int? = null) {
        if (!automaticPublicAllowed()) {
            _titleExtras.value = _titleExtras.value.copy(
                loading = false,
                error = dev.endlesssea.app.net.MobileData.availability(context)
                    .emptyStateMessage(),
            )
            _uiState.update { it.copy(trailerLoading = false) }
            return
        }
        safeLaunch {
            val active = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() }
            val title = _uiState.value.details?.title?.takeIf { it.isNotBlank() } ?: return@safeLaunch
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
            runCatching { refreshLocalSimilar() }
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

    private suspend fun persistTitleMedia(trailer: String?, themes: List<dev.endlesssea.app.tracking.ThemeSong>) =
        DetailsEnrichmentHelper.persistTitleMedia(mediaDao, mediaId, trailer, themes)

    private fun enrichFromPublicSources(details: MediaDetails) {
        if (!automaticPublicAllowed()) {
            _uiState.update { it.copy(trailerLoading = false) }
            return
        }
        if (details.title.isBlank()) return
        val needsMeta = details.posterUrl.isNullOrBlank() || details.bannerUrl.isNullOrBlank() ||
            details.synopsis.isNullOrBlank() || details.genres.isEmpty() || details.trailerUrl.isNullOrBlank()
        val needsIds = details.externalIds["anilist"].isNullOrBlank() ||
            details.externalIds["mal"].isNullOrBlank() ||
            details.externalIds["imdb"].isNullOrBlank()
        if (!needsMeta && !needsIds) return
        safeLaunch(Dispatchers.IO) {
            // §fiches-nsfw : les six autres chemins d'enrichissement passent
            // deja par isSourceNsfw, celui-ci etait le seul a l'ignorer. Le
            // titre d'une scene adulte n'existe evidemment pas sur AniList ou
            // TMDB, mais la recherche par titre rendait quand meme le
            // « meilleur » resultat approchant : on collait une affiche et un
            // synopsis d'anime sans rapport sur la fiche.
            if (isSourceNsfw()) return@safeLaunch
            val publicMeta = dev.endlesssea.app.tracking.MetadataEnricher.resolve(
                http = http,
                title = details.title,
                existingIds = details.externalIds,
                needMediaMeta = needsMeta,
                needEpisodes = false,
            ) ?: return@safeLaunch
            val current = _uiState.value.details ?: return@safeLaunch
            val merged = dev.endlesssea.app.tracking.MetadataEnricher.applyMissingToDetails(current, publicMeta)
            _uiState.update { it.copy(details = merged, trailerLoading = false) }
            DetailsEnrichmentHelper.persistPublicMetadata(mediaDao, mediaId, merged, publicMeta)
        }
    }

    private fun enrichMissingFromExtensions(details: MediaDetails) {
        if (!automaticPublicAllowed()) {
            _uiState.update { it.copy(trailerLoading = false) }
            return
        }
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
        safeLaunch(Dispatchers.IO) {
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
            }.getOrNull() ?: return@safeLaunch
            val current = _uiState.value.details ?: return@safeLaunch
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
        if (!automaticPublicAllowed()) {
            _uiState.update { it.copy(trailerLoading = false) }
            return
        }
        val needsArt = prefs.enrichWithTmdb.value &&
            (details.posterUrl == null || details.bannerUrl == null || details.trailerUrl == null)
        val needsTrailer = details.trailerUrl.isNullOrBlank()
        if (!needsArt && !needsTrailer) return
        safeLaunch {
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
                    return@safeLaunch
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
        safeLaunch {
            val url = runCatching { TrailerLookup.find(http, details.title) }.getOrNull()
            val latest = _uiState.value.details ?: return@safeLaunch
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
        metadataSearchJob = safeLaunch {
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

    private fun refreshTracker() = safeLaunch {
        _trackerLink.value = trackers.linkOf(mediaId)
        _connectedServices.value = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() && it.service != "TMDB" }
            .map { it.service }
    }

    fun dismissTrackerSearch() { _trackerSearch.value = TrackerSearchState() }

    /** Rattachement manuel : recherche le titre de la fiche sur le service choisi. */
    private fun restartAutoTrackerSearch(title: String) = safeLaunch {
        val accounts = trackers.accounts.first().filter { it.enabled && it.userName.isNotBlank() }
        val service = trackers.getDefaultService()?.takeIf { chosen -> accounts.any { it.service == chosen } }
            ?: _trackerLink.value?.service
            ?: accounts.firstOrNull()?.service
            ?: return@safeLaunch
        searchTracker(service, title)
    }

    fun searchTracker(service: String, query: String? = null) = safeLaunch {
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
        safeLaunch {
            val linked = trackers.link(mediaId, service, hit, status = "WATCHING", autoMatchEpisodes = autoMatch, autoMatchSeason = season)
            if (!linked) {
                _uiState.value = _uiState.value.copy(message = "Rattachement annulé : impossible de vérifier la progression distante. Réessayez.")
                return@safeLaunch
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

    /**
     * §import-selectif : importe seulement les champs coches par l'utilisateur.
     *
     * Un import global ecrasait l'affiche alors qu'on ne voulait que le
     * synopsis. `fields` contient les cles de [MetadataField]; par defaut
     * tout est repris, comme avant.
     */
    fun importTrackerMetadata(service: String, remoteId: String,
        fields: Set<String> = MetadataField.ALL) = safeLaunch { try {
            logMetadataImportEvent(service, "Debut", mediaId, remoteId, fields)
            val hasAccount = trackers.accounts.first().any { it.service == service &&
                it.enabled && it.userName.isNotBlank() }
            // Un jeton AniList expiré ne bloque pas ses métadonnées publiques.
            val accountMetadata = if (hasAccount)
                runCatching { trackers.metadata(service, remoteId) }.getOrNull() else null
            val metadata = accountMetadata ?: if (service == "ANILIST") remoteId
                .toIntOrNull()?.let { dev.endlesssea.app.tracking.MetadataEnricher.detailsAniList(http, it) }
                else null
            if (metadata == null) error("Métadonnées non fournies par ce service")
            // Repli sur l'etat affiche si la mise en cache n'est pas encore terminee.
            val old = mediaDao.byId(mediaId) ?: _uiState.value.details
                ?.toEntity(mediaId, extensionId) ?: error("Fiche indisponible")
            val ids = mutableExternalIds(old.externalIdsJson)
            val wantTitle = MetadataField.TITLE in fields
            val wantCover = MetadataField.COVER in fields
            val title = if (!wantTitle) old.customTitle else old.customTitle
                ?.takeUnless { it == ids.optString("metadata_import_title") } ?: metadata.title ?: old.customTitle
            val cover = if (!wantCover) old.customCoverUri else old.customCoverUri
                ?.takeUnless { it == ids.optString("metadata_import_cover") } ?: metadata.posterUrl ?: old.customCoverUri
            ids.put("metadata_provider",service).put("metadata_remote_id",remoteId)
            if (wantTitle) ids.put("metadata_import_title", metadata.title)
            if (wantCover) ids.put("metadata_import_cover", metadata.posterUrl)
            val imported = old.copy(customTitle = title, customCoverUri = cover,
                // La sélection explicite gagne ; titre/affiche manuels restent prioritaires.
                synopsis = if (MetadataField.SYNOPSIS !in fields) old.synopsis else metadata.synopsis ?: old.synopsis,
                bannerUrl = if (MetadataField.BANNER in fields) metadata.bannerUrl ?: old.bannerUrl else old.bannerUrl,
                year = if (MetadataField.YEAR in fields) metadata.year ?: old.year else old.year,
                genresJson = if (MetadataField.GENRES !in fields || metadata.genres.isEmpty()) old.genresJson else org.json.JSONArray(metadata.genres).toString(),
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
            // No source reload : importing metadata must not wait on the video extension,
            // and must preserve its existing episodes and playback identifiers.
            val display = imported.toDetails(mediaKey)
            if (!trailer.isNullOrBlank()) display.trailerUrl = trailer
            _uiState.value = _uiState.value.copy(details = (_uiState.value.details ?: display).copy(
                title = display.title, posterUrl = display.posterUrl, bannerUrl = display.bannerUrl,
                synopsis = display.synopsis, genres = display.genres, year = display.year).also {
                if (!trailer.isNullOrBlank()) it.trailerUrl = trailer; it.related = (_uiState.value.details ?: display).related
            })
            _trackerSearch.value = TrackerSearchState()
            trackerTick.value += 1
            insights.forget(mediaId)
            if (isLocal) insights.refresh(mediaId, display.title, force = true)
            else refreshTitleExtras()
            fillMissingEpisodeCatalog(display, _uiState.value.episodes)
            restartAutoTrackerSearch(display.title)
            logMetadataImportEvent(service, "Succes", mediaId, remoteId)
            _uiState.value = _uiState.value.copy(message = "Métadonnées importées. La recherche tracker automatique reprend avec le nouveau titre.")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            logMetadataImportFailure(service, mediaId, remoteId, fields, e)
            _uiState.value = _uiState.value.copy(message = "Import impossible (${service.lowercase()}): " +
                (e.message ?: "erreur inconnue"))
        }
    }
    fun setEpisodeMatching(enabled: Boolean, season: Int?) = safeLaunch {
        trackers.setEpisodeMatching(mediaId, enabled, season)
        refreshTracker()
    }

    /** Action explicite sur l'historique local ; ne modifie pas le compte distant. */
    fun markAllWatched() = markEpisodesWatched(_uiState.value.episodes.map { it.id }.toSet())

    /** Marque une sélection d'épisodes comme vue, sans modifier le tracker distant. */
    fun markEpisodesWatched(episodeIds: Set<String>) = safeLaunch {
        val episodes = _uiState.value.episodes.filter { it.id in episodeIds }
        if (episodes.isEmpty()) return@safeLaunch
        historyDao.upsertAll(episodes.map { ep ->
            val old = historyDao.byEpisode(prefs.activeProfileId.value, ep.id)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = ep.id, mediaId = mediaId,
                positionMs = old?.positionMs ?: 0L,
                durationMs = ep.durationMs ?: old?.durationMs ?: 0L, watched = true,
                profileId = prefs.activeProfileId.value,
            )
        })
        watchedCount.value = historyDao.watchedCount(prefs.activeProfileId.value, mediaId)
        if (resumeEpisodeId.value?.let { it in episodeIds } == true) resumeEpisodeId.value = null
        refreshResume()
    }

    fun unmarkEpisodesWatched(episodeIds: Set<String>) = safeLaunch {
        val episodes = _uiState.value.episodes.filter { it.id in episodeIds }
        if (episodes.isEmpty()) return@safeLaunch
        historyDao.upsertAll(episodes.map { ep ->
            val old = historyDao.byEpisode(prefs.activeProfileId.value, ep.id)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = ep.id, mediaId = mediaId,
                positionMs = 0L,
                durationMs = ep.durationMs ?: old?.durationMs ?: 0L,
                watched = false,
                profileId = prefs.activeProfileId.value,
            )
        })
        refreshResume()
    }

    fun unlinkTracker() = safeLaunch {
        trackers.unlink(mediaId)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Rattachement supprimé")
    }

    fun trackLocally() = safeLaunch {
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

    fun updateCustomDisplay(customTitle: String?, customCoverUri: String?) = updateCustomMetadata(MetadataEditDraft(title = customTitle, coverUri = customCoverUri))

    /** Édition locale complète, image importée comprise. */
    internal fun updateCustomMetadata(draft: MetadataEditDraft) = safeLaunch {
        val old = mediaDao.byId(mediaId) ?: _uiState.value.details?.toEntity(mediaId, extensionId) ?: return@safeLaunch
        val title = draft.title?.trim()?.takeIf(String::isNotBlank); val cover = draft.coverUri?.trim()?.takeIf(String::isNotBlank)
        val synopsis = draft.synopsis?.trim()?.takeIf(String::isNotBlank) ?: old.synopsis
        val year = draft.year?.takeIf { it in 1800..2200 } ?: old.year
        val genres = draft.genres ?: _uiState.value.details?.genres.orEmpty(); val studios = draft.studios ?: _uiState.value.details?.studios.orEmpty()
        val status = draft.status?.takeIf(String::isNotBlank) ?: old.status; fun json(v: List<String>) = org.json.JSONArray(v).toString()
        mediaDao.upsertAll(listOf(old.copy(customTitle = title, customCoverUri = cover, synopsis = synopsis, year = year,
            genresJson = json(genres), studiosJson = json(studios), status = status)))
        val cur = _uiState.value.details
        if (cur != null) {
            val statusValue = runCatching { dev.endlesssea.extensions.api.model.MediaStatus.valueOf(status.orEmpty()) }.getOrDefault(cur.status)
            val edited = cur.copy(title = title ?: old.title, posterUrl = cover ?: old.posterUrl, synopsis = synopsis,
                year = year, genres = genres, studios = studios, status = statusValue).also { copy ->
                copy.trailerUrl = cur.trailerUrl; copy.characters = cur.characters
                copy.rating = cur.rating; copy.ratingCount = cur.ratingCount
            }
            _uiState.value = _uiState.value.copy(details = edited, message = "Fiche mise à jour")
        }
    }
    fun setTrackerProgress(progress: Int) = safeLaunch {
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
    ) = safeLaunch {
        if (season <= 0 || service.isBlank() || hit.remoteId.isBlank()) return@safeLaunch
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

    fun unfollowSeason(season: Int, lang: String = "") = safeLaunch {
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
    fun markNextWatched() = safeLaunch {
        val link = _trackerLink.value
        if (link == null) {
            _uiState.value = _uiState.value.copy(
                message = "Rattache d'abord cette fiche à un service (bloc Suivi).",
            )
            return@safeLaunch
        }
        trackers.setProgress(mediaId, link.progress + 1)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Progression : ${link.progress + 1} épisode(s) vu(s)")
    }

    /** Changement de statut : En cours / Terminé / À voir / Abandonné. */
    fun setTrackerStatus(status: String) = safeLaunch {
        val link = _trackerLink.value
        if (link == null) {
            _uiState.value = _uiState.value.copy(message = "Rattache d'abord cette fiche à un service.")
            return@safeLaunch
        }
        val progress = if (status == "COMPLETED") {
            link.totalEpisodes.takeIf { it > 0 } ?: link.progress
        } else link.progress
        trackers.setProgress(mediaId, progress, status)
        refreshTracker()
        trackerTick.value += 1
        _uiState.value = _uiState.value.copy(message = "Statut mis à jour")
    }

    fun toggleFavorite() = safeLaunch {
        val fav = !_uiState.value.favorite
        libraryDao.upsert(
            LibraryEntity(
                mediaId = mediaId,
                category = _uiState.value.details?.type?.name ?: "ANIME",
                favorite = fav,
                profileId = prefs.activeProfileId.value,
            ),
        )
        _uiState.value = _uiState.value.copy(
            favorite = fav, inLibrary = true,
            message = if (fav) "Ajouté aux favoris" else "Retiré des favoris",
        )
    }

    /** Résout les liens d'un épisode (serveurs × qualités, spec §14) avec mise en cache mémoire. */
    /**
     * Résout les lecteurs d'un épisode **au fil de l'eau**: chaque serveur prêt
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
            ?: if (!force) dev.endlesssea.app.player.NextEpisodePreloadCache.get(episode.id)?.let(::orderByLangPref) else null
        val cachedStatuses = _uiState.value.streamVerificationByEpisode[episode.id].orEmpty()
        val cachedVerified = cached.orEmpty().filter { cachedStatuses[it.url] == StreamVerification.VERIFIED }
        if (!force && cachedVerified.isNotEmpty()) {
            if (_uiState.value.linksByEpisode[episode.id] == null && cached != null) {
                _uiState.update { it.copy(linksByEpisode = it.linksByEpisode + (episode.id to cached)) }
            }
            onDone(orderByLangPref(cachedVerified))
            return
        }
        val running = linkJobs[episode.id]
        if (!force && running?.isActive == true) return
        val generation = (linkGeneration[episode.id] ?: 0) + 1
        linkGeneration[episode.id] = generation
        running?.cancel()
        _uiState.update {
            it.copy(
                linksLoadingEpisode = episode.id,
                linksByEpisode = if (force) it.linksByEpisode - episode.id else it.linksByEpisode,
                streamVerificationByEpisode = if (force) {
                    it.streamVerificationByEpisode - episode.id
                } else it.streamVerificationByEpisode,
            )
        }
        linkJobs[episode.id] = safeLaunch {
            val startedAt = System.currentTimeMillis()
            val sourceNsfw = isSourceNsfw()
            val collected = cached.orEmpty().toMutableList()
            val verified = mutableListOf<VideoLink>()
            val probeJobs = mutableListOf<kotlinx.coroutines.Deferred<Unit>>()
            val callbackSent = java.util.concurrent.atomic.AtomicBoolean(false)
            val lock = Any()
            fun publishLinks() {
                val snapshot = synchronized(lock) { orderByLangPref(collected.toList()) }
                _uiState.update { state ->
                    if (linkGeneration[episode.id] != generation) state
                    else state.copy(linksByEpisode = state.linksByEpisode + (episode.id to snapshot))
                }
            }
            fun setVerification(link: VideoLink, status: StreamVerification) {
                _uiState.update { state ->
                    if (linkGeneration[episode.id] != generation) state else {
                        val episodeStates = state.streamVerificationByEpisode[episode.id].orEmpty() + (link.url to status)
                        state.copy(streamVerificationByEpisode = state.streamVerificationByEpisode + (episode.id to episodeStates))
                    }
                }
            }
            fun register(link: VideoLink) {
                val added = synchronized(lock) {
                    if (collected.any { it.url == link.url }) false else { collected += link; true }
                }
                if (!added && cachedStatuses[link.url] == StreamVerification.VERIFIED) {
                    synchronized(lock) { if (verified.none { it.url == link.url }) verified += link }
                    return
                }
                if (added) publishLinks()
                if (!isProbeableStream(link)) {
                    setVerification(link, StreamVerification.EXTRACTED)
                    return
                }
                setVerification(link, StreamVerification.VERIFYING)
                probeJobs += async(Dispatchers.IO) {
                    val result = streamProbe.verify(link)
                    if (linkGeneration[episode.id] != generation) return@async
                    setVerification(link, if (result.verified) StreamVerification.VERIFIED else StreamVerification.REJECTED)
                    if (result.verified) {
                        val ready = synchronized(lock) {
                            if (verified.none { it.url == link.url }) verified += link
                            orderByLangPref(verified.toList())
                        }
                        // La première preuve suffit pour démarrer. L'extraction et
                        // les sondes déjà lancées continuent dans ce job et
                        // enrichissent le cache pour les replis suivants.
                        if (callbackSent.compareAndSet(false, true)) {
                            withContext(Dispatchers.Main.immediate) { onDone(ready) }
                        }
                        // Les candidats arrivés après l'ouverture restent
                        // disponibles au lecteur pour son repli automatique.
                        dev.endlesssea.app.ui.player.PlayerLaunchStore.offerCandidates(
                            mediaId = mediaId,
                            episodeId = episode.id,
                            links = ready,
                        )
                    } else {
                        dev.endlesssea.core.diag.EsLog.e(
                            "StreamProbe", extensionId,
                            "Candidat extrait mais non vérifié",
                            safeStreamDiagnostic(link, result),
                            recoverable = true,
                        )
                    }
                }
            }
            cached.orEmpty().forEach(::register)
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
                                .collect(::register)
                        }
                    }
                }
            }.exceptionOrNull()
            if (failure is CancellationException) throw failure
            if (linkGeneration[episode.id] != generation) return@safeLaunch
            val currentDetails = _uiState.value.details
            val needStream = synchronized(lock) { collected.isEmpty() }
            val needSub = synchronized(lock) { collected.isNotEmpty() && collected.all { it.subtitles.isEmpty() } }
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
                        sharedExtractors.expandLinks(extra.links, allowNsfw = sourceNsfw).forEach(::register)
                    }
                    if (extra.subtitles.isNotEmpty()) {
                        synchronized(lock) {
                            for (i in collected.indices) {
                                val item = collected[i]
                                collected[i] = item.copy(
                                    subtitles = (item.subtitles + extra.subtitles).distinctBy { it.url },
                                )
                            }
                        }
                        publishLinks()
                    }
                }
            }
            probeJobs.forEach { it.await() }
            if (linkGeneration[episode.id] != generation) return@safeLaunch
            val finalLinks = synchronized(lock) { orderByLangPref(collected.toList()) }
            val finalVerified = synchronized(lock) { orderByLangPref(verified.toList()) }
            analytics.recordUsage(
                extensionId = extensionId,
                action = dev.endlesssea.core.analytics.ExtensionUsageAction.EXTRACTION,
                success = finalVerified.isNotEmpty(),
                rawErrorReason = failure?.message,
                throwable = failure,
                durationMs = System.currentTimeMillis() - startedAt,
                resultCount = finalVerified.size,
            )
            if (finalLinks.isEmpty()) {
                _uiState.update {
                    it.copy(
                        linksLoadingEpisode = if (it.linksLoadingEpisode == episode.id) null else it.linksLoadingEpisode,
                        linksByEpisode = it.linksByEpisode - episode.id,
                        message = when {
                            failure != null -> "Lecture impossible : " +
                                (failure.message?.replace(Regex("https?://\\S+"), "[url]")?.take(120)
                                    ?: failure::class.java.simpleName)
                            else -> "Cette source n'a renvoyé aucun serveur pour cet épisode"
                        },
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        linksLoadingEpisode = if (it.linksLoadingEpisode == episode.id) null else it.linksLoadingEpisode,
                        linksByEpisode = it.linksByEpisode + (episode.id to finalLinks),
                        message = if (finalVerified.isEmpty()) {
                            "${finalLinks.size} lien(s) extrait(s), mais aucun flux n'a répondu à la vérification"
                        } else it.message,
                    )
                }
                if (finalVerified.isNotEmpty() && callbackSent.compareAndSet(false, true)) onDone(finalVerified)
                else if (finalVerified.isEmpty() && finalLinks.none(::isProbeableStream)) onDone(finalLinks)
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
    fun deleteDeviceFile(f: DeviceFileUi) = safeLaunch {
        if (!deleteDeviceFileNow(f)) {
            _uiState.value = _uiState.value.copy(message = "Suppression impossible : le fichier hors ligne est conservé.")
            return@safeLaunch
        }
        if (isLocal) load() else refreshDeviceFiles()
        _uiState.value = _uiState.value.copy(message = if (isLocal) "Fichier local supprimé." else "Fichier hors ligne supprimé ; l'épisode reste disponible depuis sa source.")
    }

    /** Supprime plusieurs téléchargements terminés après une confirmation explicite. */
    fun deleteDeviceFiles(files: List<DeviceFileUi>) = safeLaunch {
        val uniqueFiles = files.filter { it.managedDownload }.distinctBy { it.targetUri }
        if (uniqueFiles.isEmpty()) return@safeLaunch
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
    fun openEpisode(episode: Episode, onReady: () -> Unit, onChooseServer: () -> Unit) = safeLaunch {
        refreshEpisodeAvailability(episode.id)
        if (downloadedFor(episode.id) != null) {
            playEpisode(episode, onReady = onReady)
            return@safeLaunch
        }
        if (isLocal) {
            _uiState.value = _uiState.value.copy(message = "Fichier local inaccessible. Vérifiez le stockage et ses autorisations.")
            return@safeLaunch
        }
        val cached = _uiState.value.linksByEpisode[episode.id]
        if (!cached.isNullOrEmpty()) {
            playEpisode(episode, onReady = onReady)
            return@safeLaunch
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

    fun setLocalScore(score: Int) = safeLaunch {
        val saved = insights.setScore(mediaId, score) ?: run {
            _uiState.update { it.copy(message = "La note est gardée dès qu'un titre public est reconnu.") }
            return@safeLaunch
        }
        val link = trackers.linkOf(mediaId)
        val account = link?.let { row -> trackers.accounts.first().firstOrNull { it.service == row.service && it.enabled && !it.accessToken.isNullOrBlank() } }
        val remoteId = link?.remoteId
        val pushed = if (account != null && !remoteId.isNullOrBlank()) {
            dev.endlesssea.app.tracking.pushScore(http, account, remoteId, score)
        } else false
        _uiState.update { it.copy(message = if (pushed) "Note $score/10 envoyée à ${account?.service}" else "Note ${saved.score}/10 gardée sur l'appareil") }
    }

    fun enqueueAllAudio(episode: Episode, scheduleOffPeak: Boolean = false) = safeLaunch {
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
            return@safeLaunch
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
        safeLaunch {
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
            ) ?: return@safeLaunch
            enqueueAndWait(next, best)
            _uiState.update { it.copy(message = "Prochain épisode préchargé en Wi-Fi") }
        }
    }

    val privatePlayback = prefs.privatePlayback
    fun setPrivatePlayback(enabled: Boolean) = prefs.setPrivatePlayback(enabled)

    fun toggleEpisodeWatched(episodeId: String) = safeLaunch {
        val episode = _uiState.value.episodes.firstOrNull { it.id == episodeId } ?: return@safeLaunch
        val old = historyDao.byEpisode(prefs.activeProfileId.value, episodeId)
        val next = old?.watched != true
        historyDao.upsert(
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = episodeId,
                mediaId = mediaId,
                positionMs = if (next) old?.durationMs ?: episode.durationMs ?: 1L else 0L,
                durationMs = episode.durationMs ?: old?.durationMs ?: 0L,
                watched = next,
                profileId = prefs.activeProfileId.value,
            ),
        )
        if (next && resumeEpisodeId.value == episodeId) resumeEpisodeId.value = null
        refreshResume()
    }

    fun playEpisode(episode: Episode, startIndex: Int = 0, pickBest: Boolean = true, onReady: () -> Unit = {}) = safeLaunch {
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
                _uiState.value.linksByEpisode[id]
                    ?: dev.endlesssea.app.player.NextEpisodePreloadCache.get(id)?.let(::orderByLangPref)
                    ?: withContext(Dispatchers.IO) {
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
            return@safeLaunch
        }
        if (isLocal) {
            _uiState.value = _uiState.value.copy(message = "Fichier local inaccessible. Vérifiez le stockage.")
            return@safeLaunch
        }
        val existing = _uiState.value.linksByEpisode[episode.id]
        if (existing != null) {
            routeOpen(episode, existing, startIndex, pickBest, onReady)
            return@safeLaunch
        }
        loadLinks(episode) { links -> routeOpen(episode, links, startIndex, pickBest, onReady) }
    }
    private fun routeOpen(episode: Episode, links: List<VideoLink>, startIndex: Int, pickBest: Boolean, onReady: () -> Unit) {
        if (links.isEmpty()) {
            _uiState.value = _uiState.value.copy(message = "Aucun lien à ouvrir pour cet épisode")
            return
        }
        // §serveur-principal : tant qu'aucun serveur n'a ete confirme pour ce
        // titre, on laisse l'utilisateur choisir au lieu de partir sur le
        // premier lien venu. Un serveur confirme court-circuite la fenetre.
        if (pickBest && prefs.askServerBeforePlay.value) {
            val confirmed = prefs.confirmedServer(mediaId)
            val options = serverOptions(links, prefs.serverOrder.value)
            val match = confirmed?.let { name ->
                options.firstOrNull { it.server.equals(name, ignoreCase = true) }
            }
            if (match == null && options.size > 1) {
                _serverChoice.value = ServerChoiceRequest(episode, links, options, onReady)
                return
            }
            if (match != null) {
                val target = links.indexOf(match.links.first())
                if (target >= 0) {
                    openAt(episode, links, target, onReady)
                    return
                }
            }
        }
        val preference = prefs.titleQuality(mediaId) ?: prefs.preferredPlaybackQuality.value
        val index = if (pickBest) preferredOpenIndex(links, preference) else startIndex.coerceIn(0, links.lastIndex)
        openAt(episode, links, index, onReady)
    }
    /**
     * §serveur-principal : repond a la fenetre de selection. [remember] a vrai
     * enregistre ce serveur comme principal pour ce titre : les lectures
     * suivantes ne reposeront plus la question.
     */
    fun chooseServer(option: ServerOption, remember: Boolean) {
        val request = _serverChoice.value ?: return
        _serverChoice.value = null
        if (remember) prefs.setConfirmedServer(mediaId, option.server)
        val index = request.links.indexOf(option.links.first()).coerceAtLeast(0)
        openAt(request.episode, request.links, index, request.onReady)
    }
    fun dismissServerChoice() { _serverChoice.value = null }
    fun hasConfirmedServer(): Boolean = prefs.confirmedServer(mediaId) != null
    /** Oublie le serveur principal de ce titre : la question sera reposee. */
    fun forgetConfirmedServer() {
        prefs.setConfirmedServer(mediaId, null)
        _uiState.value = _uiState.value.copy(message = "Serveur principal oublié pour ce titre")
    }
    private fun openAt(episode: Episode, links: List<VideoLink>, index: Int, onReady: () -> Unit) {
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
    fun enqueue(episode: Episode, link: VideoLink, scheduleOffPeak: Boolean = false) = safeLaunch {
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
    private suspend fun upgradeEmbedsForDownload(raw: List<VideoLink>, sourceNsfw: Boolean): List<VideoLink> =
        DetailsDownloadHelper.upgradeEmbedsForDownload(context, sharedExtractors, raw, sourceNsfw)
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
        batchScanJob = safeLaunch {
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
    ) = safeLaunch {
        if (_uiState.value.batchRunning || episodes.isEmpty()) return@safeLaunch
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

    fun enqueueExtra(label: String, url: String) = safeLaunch {
        val resolvedLink = DetailsExtraResolver.resolve(
            raw = url,
            sharedExtractors = sharedExtractors,
            allowNsfw = isSourceNsfw(),
        )
        if (resolvedLink == null) {
            _uiState.value = _uiState.value.copy(message = "Lien invalide pour « $label ».")
            return@safeLaunch
        }
        val episode = dev.endlesssea.extensions.api.model.Episode(
            id = "extra:${resolvedLink.url.hashCode()}",
            number = 0f,
            title = label,
            data = resolvedLink.url,
        )
        val fileName = runCatching { enqueueAndWait(episode, resolvedLink) }.getOrElse { error ->
            _uiState.value = _uiState.value.copy(message = error.message ?: "Téléchargement impossible")
            return@safeLaunch
        }
        _uiState.value = _uiState.value.copy(message = "Téléchargement ajouté : $fileName")
    }

    fun downloadEpisodeSubtitle(
        episodeTitle: String,
        track: dev.endlesssea.extensions.api.model.SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ) = safeLaunch {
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

    fun enqueueThemeSongs() = safeLaunch {
        val songs = titleExtras.value.themes.filter { it.videoUrl != null || it.qualities.isNotEmpty() }
        if (songs.isEmpty()) {
            _uiState.value = _uiState.value.copy(message = "Aucun opening ou ending avec un fichier direct.")
            return@safeLaunch
        }
        songs.forEach { song ->
            val url = song.qualities.firstOrNull()?.url ?: song.videoUrl ?: return@forEach
            enqueueExtra("${song.kind} ${song.sequence ?: ""} ${song.title}".trim(), url)
        }
    }

    private suspend fun enqueueAndWait(episode: Episode, link: VideoLink, scheduleOffPeak: Boolean = false): String =
        DetailsDownloadHelper.enqueueEpisodeDownload(
            context = context,
            downloads = downloads,
            registry = registry,
            prefs = prefs,
            extensionId = extensionId,
            mediaId = mediaId,
            mediaKey = mediaKey,
            details = _uiState.value.details,
            episode = episode,
            link = link,
            scheduleOffPeak = scheduleOffPeak,
            writeOfflineMetadata = ::writeOfflineMetadata,
        )

    private fun startDownloadService() = DetailsDownloadHelper.startDownloadService(context, downloads, prefs)

    fun clearMessage() { _uiState.value = _uiState.value.copy(message = null) }

    private fun buildEpisodeTitle(episode: Episode): String {
        val base = _uiState.value.details?.title ?: mediaKey
        if (_uiState.value.details?.type == dev.endlesssea.extensions.api.model.MediaType.MOVIE) return base
        val e = if (episode.number.isFinite()) "E${episode.number.toString().removeSuffix(".0")}" else episode.title.orEmpty()
        val s = episode.season?.let { "S$it:" } ?: ""
        return "$base $s$e"
    }

    /** Complète titres et vignettes sans laisser le ViewModel porter le protocole des API. */
    private fun fillMissingEpisodeCatalog(
        details: MediaDetails,
        episodes: List<Episode>,
    ) {
        if (!automaticPublicAllowed()) return
        val needsLookup = episodes.isNotEmpty() &&
            (isLocal || episodes.any { it.title.isNullOrBlank() || it.thumbnailUrl.isNullOrBlank() })
        if (!needsLookup) return
        safeLaunch(Dispatchers.IO) {
            val merged = DetailsEpisodeCatalogEnricher.enrich(
                details = details,
                episodes = episodes,
                isLocal = isLocal,
                mediaId = mediaId,
                trackers = trackers,
                http = http,
                metadataLanguage = prefs.metadataLanguage.value,
            )
            if (merged != episodes) {
                _uiState.value = _uiState.value.copy(episodes = merged)
                if (isLocal) {
                    runCatching { episodeDao.upsertAll(merged.map { episode -> episode.toEntity(mediaId) }) }
                }
            }
        }
    }

}
