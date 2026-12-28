package dev.endlesssea.app.ui.downloads

import dev.endlesssea.app.ui.common.safeLaunch
import dev.endlesssea.app.ui.details.linksFlowCompat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.core.download.downloadSourceKind
import dev.endlesssea.core.download.formatRemaining
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.core.download.DownloadSourceKind
import dev.endlesssea.data.db.DownloadSegmentSnapshot
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.downloader.DownloadEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import javax.inject.Inject

enum class DownloadFilter(val label: String) {
    TOUS("Tous"),
    EN_COURS("En cours"),
    PAUSE("En pause"),
    PLANIFIE("Planifiés"),
    ECHEC("Échoués"),
    TERMINE("Terminés"),
}

enum class DownloadSort(val label: String) {
    DATE("Date"),
    TAILLE("Taille"),
    NOM("Nom"),
    SERVEUR("Serveur"),
}

data class DownloadSegmentUi(
    val idx: Int,
    val fraction: Float,
    val done: Boolean,
)

data class DownloadStorageSummaryUi(
    val volumeLabel: String = "Stockage interne",
    val totalBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val completedDownloadsBytes: Long = 0L,
    val queuedRemainingBytes: Long = 0L,
    val pausedCount: Int = 0,
    val safAuthorizedCount: Int = 0,
    val hasSdCardVolume: Boolean = false,
    val hasMissingCriticalPermission: Boolean = false,
)

data class DownloadsUiState(
    /** Rangées déjà filtrées + triées pour l'affichage. */
    val rows: List<DownloadRowUi> = emptyList(),
    /** Message d'action (export/déplacement, erreur ou confirmation). */
    val notice: String? = null,
    val filter: DownloadFilter = DownloadFilter.TOUS,
    val sort: DownloadSort = DownloadSort.DATE,
    val ascending: Boolean = false,
    val totalCount: Int = 0,
    val activeCount: Int = 0,
    val queuedCount: Int = 0,
    val pausedCount: Int = 0,
    val failedCount: Int = 0,
    val totalSpeedBytesPerSec: Long = 0L,
    val networkStateLabel: String = "Wi-Fi",
    val filterCounts: Map<DownloadFilter, Int> = emptyMap(),
    val storageSummary: DownloadStorageSummaryUi = DownloadStorageSummaryUi(),
    /** §es-114 : suppressions programmées (taskId -> échéance), annulables. */
    val pendingAutoDelete: Map<String, Long> = emptyMap(),
    /** File d'attente (QUEUED) dans l'ordre de priorité réel, pour le glisser-déposer. */
    val queueRows: List<DownloadRowUi> = emptyList(),
    /** §max13d : toutes les lignes non filtrées, pour l'audit hors-ligne. */
    val allRows: List<DownloadRowUi> = emptyList(),
    /** Tâches actives sans progression récente (moteur, queueState). */
    val stalledIds: Set<String> = emptySet(),
    /** Contraintes actives lisibles (Wi-Fi, charge, horaire…). */
    val constraintLabels: List<String> = emptyList(),
)

/**
 * Onglet Téléchargements : file temps réel (moteur + Room), filtres par statut,
 * tri date/taille/nom, réorganisation de la file (priorités).
 */
@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val dao: DownloadsDao,
    private val episodeDao: dev.endlesssea.data.db.EpisodeDao,
    private val mediaDao: dev.endlesssea.data.db.MediaDao,
    private val engine: DownloadEngine,
    private val batteryScheduler: dev.endlesssea.downloader.BatteryAwareDownloadScheduler,
    private val registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
    private val sharedExtractors: dev.endlesssea.extensions.loader.SharedExtractorRegistry,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val autoRunner: dev.endlesssea.app.downloads.AutoDownloadRunner,
    private val profileRepository: dev.endlesssea.app.profiles.ProfileRepository,
) : ViewModel() {

    /** Dernier instantané brut (avant filtre/tri) pour re-appliquer la vue sans perdre de lignes. */
    private var rawRows: List<DownloadRowUi> = emptyList()

    private val _uiState = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = _uiState

    val batteryStatus: StateFlow<dev.endlesssea.downloader.BatterySchedulerStatus> = batteryScheduler.status
    val wifiOnly: StateFlow<Boolean> = prefs.wifiOnly
    val allowMobileData: StateFlow<Boolean> = prefs.allowMobileData
    val torrentMobileData: StateFlow<Boolean> = prefs.net.torrentMobileData
    val requireCharging: StateFlow<Boolean> = prefs.net.downloadRequireCharging
    val requireBatteryNotLow: StateFlow<Boolean> = prefs.net.downloadRequireBatteryNotLow
    val requireStorageNotLow: StateFlow<Boolean> = prefs.net.downloadRequireStorageNotLow
    val powerProfile: StateFlow<String> = prefs.net.downloadPowerProfile
    val scheduleEnabled: StateFlow<Boolean> = prefs.net.downloadScheduleEnabled
    val scheduleStartHour: StateFlow<Int> = prefs.net.downloadScheduleStartHour
    val scheduleEndHour: StateFlow<Int> = prefs.net.downloadScheduleEndHour

    // §es-113/114 : automatique (opt-in, Wi-Fi par défaut, plafond explicite)
    val autoDownloadSeries: StateFlow<Set<String>> = prefs.net.autoDownloadSeries
    val autoDownloadCategories: StateFlow<Set<String>> = prefs.net.autoDownloadCategories
    val autoDownloadWifiOnly: StateFlow<Boolean> = prefs.net.autoDownloadWifiOnly
    val autoDownloadCap: StateFlow<Int> = prefs.net.autoDownloadCap
    val preDownloadNextCount: StateFlow<Int> = prefs.net.preDownloadNextCount
    val autoDeleteWatched: StateFlow<Boolean> = prefs.net.autoDeleteWatchedDownloads
    val autoDeleteDelayHours: StateFlow<Int> = prefs.net.autoDeleteDelayHours
    // §chantier-C : seuil et exclusions, déjà honorés par le runner.
    val autoDeleteThresholdPct: StateFlow<Int> = prefs.net.autoDeleteThresholdPct
    val autoDownloadExcludedSeries: StateFlow<Set<String>> =
        prefs.net.autoDownloadExcludedSeries
    /** §es-113 : passe arrière-plan opt-in ; §es-117 : hors-ligne strict. */
    val autoDownloadBackground: StateFlow<Boolean> = prefs.net.autoDownloadBackground
    val strictOffline: StateFlow<Boolean> = prefs.net.strictOffline
    /** §tranche15-B : délai réel du nettoyage, affiché avant confirmation. */
    val downloadAutoCleanDays: StateFlow<Int> = prefs.downloadAutoCleanDays

    // §max13d (chantier D) : audit hors-ligne, quota, garder-N, doublons,
    // pack voyage, journal — opt-in maître désactivé par défaut, fichier
    // de préférences dédié, aucune suppression sans confirmation UI.
    private val max13dStore = dev.endlesssea.app.max13d.Max13dStore(context)
    val max13d: StateFlow<dev.endlesssea.app.max13d.Max13dSettings> = max13dStore.settings

    fun setMax13dEnabled(v: Boolean) = max13dStore.setEnabled(v)
    fun setMax13dQuotaGb(v: Int) = max13dStore.setQuotaGb(v)
    fun setMax13dKeepPerSeries(v: Int) = max13dStore.setKeepPerSeries(v)
    fun setMax13dStaleDays(v: Int) = max13dStore.setStaleDays(v)
    fun setMax13dPinned(id: String, pinned: Boolean) = max13dStore.setPinned(id, pinned)
    fun clearMax13dJournal() = max13dStore.clearJournal()

    /** Applique une proposition confirmée : suppression réelle via le moteur. */
    fun applyMax13dDeletion(ids: List<String>, reason: String) = safeLaunch {
        if (!max13dStore.settings.value.enabled || ids.isEmpty()) return@safeLaunch
        val rows = rawRows.filter { it.id in ids }
        var deleted = 0
        rows.forEach { row ->
            if (runCatching { engine.deleteTask(row.id) }.getOrDefault(false)) {
                deleted++
                max13dStore.record("delete:$reason", row.title)
            }
        }
        _uiState.value = _uiState.value.copy(
            notice = "$deleted fichier(s) supprimé(s) ($reason)" +
                if (deleted < rows.size) {
                    " ; ${rows.size - deleted} non supprimé(s) (fichier inaccessible)."
                } else {
                    "."
                },
        )
    }

    /** Pack voyage : réordonne réellement la file selon le plan confirmé. */
    fun applyMax13dTripPack(orderedIds: List<String>) = safeLaunch {
        if (!max13dStore.settings.value.enabled || orderedIds.isEmpty()) return@safeLaunch
        val waitingIds = rawRows
            .filter { it.status == DownloadStatus.QUEUED.name }
            .map { it.id }.toSet()
        orderedIds.filter { it in waitingIds }
            .forEachIndexed { index, id -> engine.moveInQueue(id, index) }
        max13dStore.record("trip-pack", "${orderedIds.size} en tête de file")
        _uiState.value = _uiState.value.copy(
            notice = "Pack voyage : ${orderedIds.size} téléchargement(s) en tête de file.",
        )
    }

    /** Inventaire hors-ligne portable (texte local, sans URI privée). */
    fun max13dInventoryText(): String =
        dev.endlesssea.app.local.OfflineInventory.build(
            rawRows.filter { it.status == DownloadStatus.COMPLETED.name }.map { row ->
                dev.endlesssea.app.local.OfflineInventory.Entry(
                    seriesTitle = row.seriesTitle,
                    title = row.title,
                    bytes = row.totalBytes,
                    hasLocalSubtitles = row.hasLocalSubtitles,
                )
            },
        )

    private fun currentConstraintPolicy() =
        prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)

    init {
        safeLaunch {
            // Room fournit la file ordonnée et l'état des segments ; le moteur pousse la progression live
            combine(
                dao.observeAllOrdered(),
                engine.progressByTask,
                dao.observeSegmentSnapshots(),
                dao.observeAllSegments(),
            ) { tasks, live, saved, allSegments ->
                val segsByTask = allSegments.groupBy { it.taskId }
                Pair(tasks, Triple(live, saved.associateBy { it.taskId }, segsByTask))
            }.collect { (tasks, bundle) ->
                val (liveMap, savedMap, segsByTask) = bundle
                // §balayage-I : médias/épisodes résolus en 2 requêtes par
                // lot (avant : 2 requêtes PAR tâche à chaque tick de
                // progression). Lots de 400 = sous la limite de binds SQLite.
                val mediaById = tasks.mapNotNull { it.mediaId }.distinct()
                    .chunked(400).flatMap { ids ->
                        runCatching { mediaDao.byIds(ids) }.getOrDefault(emptyList())
                    }.associateBy { it.id }
                val episodeById = tasks.mapNotNull { it.episodeId }.distinct()
                    .chunked(400).flatMap { ids ->
                        runCatching { episodeDao.byIds(ids) }.getOrDefault(emptyList())
                    }.associateBy { it.id }
                rawRows = tasks.map { t ->
                    val live = liveMap[t.id]
                        ?.takeIf { t.status in setOf(DownloadStatus.DOWNLOADING.name, DownloadStatus.PAUSED.name) }
                    val saved = savedMap[t.id]
                    val rawSegs = segsByTask[t.id].orEmpty()
                    val segmentUis = toSegmentUiList(rawSegs)
                    val completedSegs = when {
                        live != null && live.totalSegments > 0 -> live.completedSegments
                        segmentUis.isNotEmpty() -> segmentUis.count { it.done }
                        else -> saved?.doneCount?.toInt() ?: 0
                    }
                    val totalSegs = when {
                        live != null && live.totalSegments > 0 -> live.totalSegments
                        segmentUis.isNotEmpty() -> segmentUis.size
                        else -> saved?.totalCount?.toInt() ?: 0
                    }
                    val media = t.mediaId?.let { mediaById[it] }
                    val episode = t.episodeId?.let { episodeById[it] }
                    val kind = downloadSourceKind(t.streamType, t.url)
                    DownloadRowUi(
                        id = t.id,
                        title = t.fileName.removeSuffix(".part"),
                        thumbUrl = episode?.thumbnailUrl ?: media?.customCoverUri ?: media?.posterUrl ?: media?.bannerUrl,
                        sourceUrl = t.url,
                        streamType = t.streamType,
                        headersRequired = headersRequired(t.headersJson),
                        server = t.server.ifBlank { "Source" },
                        quality = t.quality.ifBlank { "?" },
                        language = detectLanguageBadge(t.fileName, t.server, t.displayPath),
                        speedBytesPerSec = if (t.status == DownloadStatus.DOWNLOADING.name) (live?.speedBytesPerSec ?: 0L) else 0L,
                        etaSeconds = if (t.status == DownloadStatus.DOWNLOADING.name) (live?.etaSeconds ?: 0L) else 0L,
                        canSwitchServer = !t.episodeId.isNullOrBlank(),
                        detail = "${t.server} · ${t.quality}" +
                            (if (t.totalBytes > 0) " · ${formatBytes(t.totalBytes)}" else "") +
                            (t.displayPath.substringBeforeLast('/')
                                .takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                        status = t.status,
                        fraction = when {
                            t.status == DownloadStatus.COMPLETED.name -> 1f
                            live != null -> live.fraction
                            else -> savedFraction(t.streamType, t.url, t.totalBytes, saved)
                        },
                        progressLabel = buildProgressLabel(
                            status = t.status,
                            kind = kind,
                            totalBytes = t.totalBytes,
                            live = live,
                            saved = saved,
                            completedSegments = completedSegs,
                            totalSegments = totalSegs,
                        ),
                        error = t.error,
                        createdAt = t.createdAt,
                        totalBytes = t.totalBytes,
                        targetUri = t.targetUri,
                        seriesKey = t.mediaId ?: t.displayPath.substringBeforeLast('/').ifBlank { t.id },
                        seriesTitle = t.displayPath.substringBeforeLast('/').substringAfterLast('/').ifBlank { "Téléchargements" },
                        scheduledAtEpochMs = t.scheduledAtEpochMs,
                        mediaId = t.mediaId,
                        episodeId = t.episodeId,
                        segments = segmentUis,
                        completedSegments = completedSegs,
                        totalSegments = totalSegs,
                        season = episode?.season,
                        profileId = t.profileId,
                        // §max13d : audit hors-ligne — sous-titres locaux
                        // (URI fichier/contenu dans subtitlesJson) et SHA.
                        hasLocalSubtitles = dev.endlesssea.core.subtitle
                            .decodeSidecars(t.subtitlesJson).any { track ->
                                track.format != "AUDIO" &&
                                    (track.url.startsWith("content://") ||
                                        track.url.startsWith("file://"))
                            },
                        hasSha256 = !t.sha256.isNullOrBlank(),
                        updatedAt = t.updatedAt,
                    )
                }
                applyView(rawRows)
                publishDownloadsWidget(tasks)
                if (tasks.any { it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name || it.status == DownloadStatus.PROBING.name }) {
                    dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                        context,
                        policy = currentConstraintPolicy(),
                    )
                }
            }
        }
    }

    init {
        safeLaunch {
            engine.queueState.collect { queue ->
                _uiState.value = _uiState.value.copy(
                    stalledIds = queue.stalled.map { it.id }.toSet(),
                    constraintLabels = currentConstraintPolicy()
                        .activeConstraintLabels(),
                )
            }
        }
        // §es-113/114 : une passe automatique à l'ouverture de l'écran
        // (opt-in seulement ; découverte bornée aux sources existantes).
        runAutoChecks()
        // Réaligne la passe arrière-plan opt-in sur les réglages courants.
        dev.endlesssea.app.downloads.AutoDownloadWork.sync(
            context,
            enabled = prefs.net.autoDownloadBackground.value,
            wifiOnly = prefs.net.autoDownloadWifiOnly.value,
        )
    }

    /** Re-applique filtre + tri sur la liste brute fournie. */
    private fun applyView(rows: List<DownloadRowUi>) {
        val st = _uiState.value
        val counts = computeFilterCounts(rows)
        val filtered = rows.filter { row -> matchesFilter(row, st.filter) }
        val sorted = when (st.sort) {
            DownloadSort.DATE -> filtered.sortedBy { it.createdAt }
            DownloadSort.TAILLE -> filtered.sortedBy { it.totalBytes }
            DownloadSort.NOM -> filtered.sortedBy { it.title.lowercase() }
            DownloadSort.SERVEUR -> filtered.sortedWith(compareBy({ it.server.lowercase() }, { it.title.lowercase() }))
        }.let { if (st.ascending) it else it.reversed() }
        val activeCount = rows.count {
            it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PROBING.name
        }
        val queuedCount = rows.count { it.status == DownloadStatus.QUEUED.name }
        val pausedCount = rows.count { it.status == DownloadStatus.PAUSED.name }
        val totalSpeed = rows.sumOf { it.speedBytesPerSec.coerceAtLeast(0L) }
        val stalledCount = _uiState.value.stalledIds.size
        val networkLabel = resolveNetworkLabel() +
            if (stalledCount > 0) " · $stalledCount bloqué(s)" else ""
        _uiState.value = st.copy(
            rows = sorted,
            totalCount = rows.size,
            activeCount = activeCount,
            queuedCount = queuedCount,
            pausedCount = pausedCount,
            failedCount = counts[DownloadFilter.ECHEC] ?: 0,
            totalSpeedBytesPerSec = totalSpeed,
            networkStateLabel = networkLabel,
            filterCounts = counts,
            // Ordre brut = priorité DESC (observeAllOrdered) : c'est l'ordre
            // réel de la file, indépendant du tri d'affichage choisi.
            queueRows = rows.filter { it.status == DownloadStatus.QUEUED.name },
            allRows = rows,
        )
        refreshStorageSummary(rows)
    }

    private fun resolveNetworkLabel(): String = when {
        !dev.endlesssea.app.net.MobileData.isNetworkConnected(context) -> "Hors ligne"
        dev.endlesssea.app.net.MobileData.isUnmeteredWifi(context) -> "Wi-Fi"
        else -> "Données mobiles"
    }

    val storageRoot: StateFlow<String?> = prefs.storageRoot

    private var storageJob: kotlinx.coroutines.Job? = null
    private var lastStorageSignature: Long? = null
    private var lastStorageAtMs: Long = 0L

    fun refreshStorageSummary(rows: List<DownloadRowUi> = rawRows, force: Boolean = false) {
        // §balayage-I : borné (signature/intervalle) et dernier calcul gagne.
        val signature = StorageSummaryThrottle.signature(rows)
        val now = System.currentTimeMillis()
        if (!StorageSummaryThrottle.shouldRefresh(
                lastStorageSignature, lastStorageAtMs, signature, now, force,
            )
        ) return
        lastStorageSignature = signature
        lastStorageAtMs = now
        storageJob?.cancel()
        storageJob = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val summary = computeStorageSummary(rows)
            _uiState.value = _uiState.value.copy(storageSummary = summary)
        }
    }

    fun onStorageFolderAuthorized(uriString: String) = safeLaunch {
        prefs.setStorageRoot(uriString)
        val dirs = prefs.localVideoDirs.value
        if (uriString !in dirs) prefs.setLocalVideoDirs(dirs + uriString)
        refreshStorageSummary(rawRows, force = true)
        _uiState.value = _uiState.value.copy(notice = "Dossier / carte SD enregistré pour les téléchargements")
    }

    private fun computeStorageSummary(rows: List<DownloadRowUi>): DownloadStorageSummaryUi {
        val snap = dev.endlesssea.app.local.StoragePermissionsHelper.inspect(context, prefs.storageRoot.value)
        val activeUri = prefs.storageRoot.value
        val matchedVol = snap.volumes.firstOrNull { vol ->
            val pfx = vol.rootDocumentPrefix
            !activeUri.isNullOrBlank() && pfx != null && activeUri.contains(pfx, ignoreCase = true)
        } ?: snap.volumes.firstOrNull { it.isPrimary } ?: snap.volumes.firstOrNull()

        val rootDir = context.getExternalFilesDir(null) ?: context.filesDir
        val fallbackStat = runCatching { android.os.StatFs(rootDir.absolutePath) }.getOrNull()
        val total = matchedVol?.totalBytes?.takeIf { it > 0L } ?: fallbackStat?.totalBytes ?: 0L
        val free = matchedVol?.availableBytes?.takeIf { it > 0L } ?: fallbackStat?.availableBytes ?: 0L

        val completedBytes = rows.filter { it.status == DownloadStatus.COMPLETED.name }
            .sumOf { it.totalBytes.coerceAtLeast(0L) }
        val queuedBytes = rows.filter {
            it.status in setOf(
                DownloadStatus.DOWNLOADING.name,
                DownloadStatus.PROBING.name,
                DownloadStatus.QUEUED.name,
                DownloadStatus.PAUSED.name,
            ) && it.totalBytes > 0L
        }.sumOf { row ->
            val remFrac = (1f - row.fraction.coerceIn(0f, 1f))
            (row.totalBytes * remFrac).toLong().coerceAtLeast(0L)
        }
        val pausedCount = rows.count { it.status == DownloadStatus.PAUSED.name }
        val activeFolderName = snap.safFolders.firstOrNull { it.uriString == activeUri }?.displayName
        val label = when {
            activeFolderName != null && matchedVol?.isRemovable == true -> "Carte SD · $activeFolderName"
            activeFolderName != null -> "${matchedVol?.label ?: "Dossier"} · $activeFolderName"
            matchedVol != null -> matchedVol.label
            else -> "Stockage interne"
        }

        return DownloadStorageSummaryUi(
            volumeLabel = label,
            totalBytes = total,
            freeBytes = free,
            completedDownloadsBytes = completedBytes,
            queuedRemainingBytes = queuedBytes,
            pausedCount = pausedCount,
            safAuthorizedCount = snap.safFolders.count { it.canWrite },
            hasSdCardVolume = snap.hasSdOrRemovableVolume,
            hasMissingCriticalPermission = snap.missingRecommendedCount > 0,
        )
    }

    fun retryFailed() = safeLaunch {
        val failed = rawRows.filter { it.status == DownloadStatus.FAILED.name }
        if (failed.isEmpty()) return@safeLaunch
        // §max13d : reprise intelligente opt-in — un échec permanent
        // (404, stockage plein…) n'est pas relancé en boucle ; il est
        // compté et dit. Maître désactivé = comportement d'avant.
        val toRetry = if (max13dStore.settings.value.enabled) {
            val smart = failed.filter { row ->
                dev.endlesssea.downloader.StallAndRetryPolicy.classify(row.error) !=
                    dev.endlesssea.downloader.RetryVerdict.PERMANENT
            }
            val skipped = failed.size - smart.size
            if (skipped > 0) {
                _uiState.value = _uiState.value.copy(
                    notice = "$skipped échec(s) permanent(s) non relancé(s) " +
                        "(lien mort ou stockage) ; ${smart.size} reprise(s).",
                )
            }
            smart
        } else {
            failed
        }
        toRetry.forEach { row ->
            engine.resume(row.id)
            max13dStore.record("retry", row.title)
        }
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
            context,
            policy = currentConstraintPolicy(),
        )
    }

    fun pauseAll() = safeLaunch {
        engine.pauseAllActive()
    }

    fun resumeAll() = safeLaunch {
        if (rawRows.none { it.status == DownloadStatus.PAUSED.name }) return@safeLaunch
        engine.resumeAllPaused()
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
            context,
            policy = currentConstraintPolicy(),
        )
    }

    fun setFilter(filter: DownloadFilter) {
        _uiState.value = _uiState.value.copy(filter = filter)
        applyView(rawRows)
    }

    fun setSort(sort: DownloadSort) {
        _uiState.value = _uiState.value.copy(sort = sort)
        applyView(rawRows)
    }

    fun toggleOrder() {
        _uiState.value = _uiState.value.copy(ascending = !_uiState.value.ascending)
        applyView(rawRows)
    }

    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null) }

    /**
     * §integrite (conversation 10) : recalcule l'empreinte SHA-256 des fichiers
     * terminés et la compare à celle enregistrée au téléchargement. Un fichier
     * tronqué ou remplacé est signalé clairement ; une empreinte absente (tâche
     * terminée avant la mise à jour) est simplement enregistrée.
     */
    fun verifyIntegrity() = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val completed = rawRows.filter { it.status == DownloadStatus.COMPLETED.name }
        if (completed.isEmpty()) {
            _uiState.value = _uiState.value.copy(notice = "Aucun fichier terminé à vérifier.")
            return@safeLaunch
        }
        var ok = 0
        var missing = 0
        var broken = 0
        completed.forEach { row ->
            val task = dao.byId(row.id) ?: return@forEach
            val stream = openStream(task.targetUri) ?: run { missing++; return@forEach }
            val hash = runCatching {
                stream.use { input ->
                    val md = java.security.MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n)
                    }
                    md.digest().joinToString("") { b -> "%02x".format(b) }
                }
            }.getOrNull() ?: run { missing++; return@forEach }
            if (task.sha256.isNullOrBlank()) { dao.setHash(task.id, hash); ok++ }
            else if (task.sha256 == hash) ok++ else broken++
        }
        _uiState.value = _uiState.value.copy(
            notice = "Vérification : $ok conforme(s)" +
                (if (missing > 0) ", $missing introuvable(s)" else "") +
                (if (broken > 0) ", $broken corrompu(s) — retélécharge-les" else "") + ".",
        )
    }

    /** Ouvre un flux de lecture sur un fichier terminé (SAF ou file://). */
    private fun openStream(uriString: String): java.io.InputStream? = runCatching {
        val uri = android.net.Uri.parse(uriString)
        when (uri.scheme) {
            "content" -> context.contentResolver.openInputStream(uri)
            else -> java.io.File(uri.path ?: uriString).takeIf { it.exists() }?.inputStream()
        }
    }.getOrNull()

    /**
     * §nettoyage (conversation 10) : purge les fichiers temporaires orphelins
     * et les téléchargements terminés au-delà du délai configuré.
     */
    fun tidy() = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val days = prefs.downloadAutoCleanDays.value
        var freed = 0L
        var removed = 0
        if (days > 0) {
            val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
            val pinned = max13dStore.settings.value.pinnedIds
            runCatching { dao.completedOlderThan(cutoff) }.getOrDefault(emptyList())
                .filter { it.id !in pinned }
                .forEach { task ->
                    if (runCatching { engine.deleteTask(task.id) }.getOrDefault(false)) {
                        freed += task.totalBytes
                        removed++
                    }
                }
        }
        // §max13d audit : activeFileNames ignore FAILED/VERIFYING/
        // MERGING ; leurs.part sont reprenables, jamais orphelins.
        val activeNames = runCatching { dao.activeFileNames().toSet() }
            .getOrDefault(emptySet()) + rawRows.filter {
                it.status in setOf(
                    DownloadStatus.FAILED.name,
                    DownloadStatus.VERIFYING.name,
                    DownloadStatus.MERGING.name,
                )
            }.map { it.title }.toSet()
        val tempSummary = dev.endlesssea.app.downloads.CacheMaintenance.clearOrphanIncompleteDownloads(context, activeNames)
        refreshStorageSummary(rawRows)
        _uiState.value = _uiState.value.copy(
            notice = if (removed == 0) {
                tempSummary
            } else {
                "$removed fichier(s) supprimé(s) · ${formatBytes(freed)} libérés · $tempSummary"
            },
        )
    }

    fun tidyTempFiles() = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        // §max13d audit : activeFileNames ignore FAILED/VERIFYING/
        // MERGING ; leurs.part sont reprenables, jamais orphelins.
        val activeNames = runCatching { dao.activeFileNames().toSet() }
            .getOrDefault(emptySet()) + rawRows.filter {
                it.status in setOf(
                    DownloadStatus.FAILED.name,
                    DownloadStatus.VERIFYING.name,
                    DownloadStatus.MERGING.name,
                )
            }.map { it.title }.toSet()
        val tempSummary = dev.endlesssea.app.downloads.CacheMaintenance.clearOrphanIncompleteDownloads(context, activeNames)
        refreshStorageSummary(rawRows)
        _uiState.value = _uiState.value.copy(notice = tempSummary)
    }

    /** §retrouver-téléchargements : lecture directe d'un fichier terminé (file:// ou SAF). */
    fun play(id: String, onReady: () -> Unit) = safeLaunch {
        val task = dao.byId(id) ?: run {
            _uiState.value = _uiState.value.copy(
                notice = "Téléchargement introuvable : il a peut-être été supprimé.",
            )
            return@safeLaunch
        }
        if (task.status != DownloadStatus.COMPLETED.name) {
            _uiState.value = _uiState.value.copy(
                notice = "Téléchargement pas encore terminé : lecture impossible pour l'instant.",
            )
            return@safeLaunch
        }
        val related = dao.observeAllOrdered().first().filter {
            it.status == DownloadStatus.COMPLETED.name &&
                (if (task.mediaId != null) it.mediaId == task.mediaId
                 else it.displayPath.substringBeforeLast('/') == task.displayPath.substringBeforeLast('/'))
        }
        val seriesTitle = task.mediaId?.let { mediaDao.byId(it)?.title }?.takeIf { it.isNotBlank() }
        // File limitée aux fichiers réellement lisibles : un épisode
        // supprimé/déplacé ne doit pas casser l'enchaînement automatique.
        val queue = related.mapNotNull { download ->
            val episode = download.episodeId?.let { episodeDao.byId(it) }
            val uri = dev.endlesssea.app.local.DownloadLocator.resolve(context, download.targetUri, download.fileName,
                listOfNotNull(prefs.storageRoot.value) + prefs.storageHistory.value)
                ?.takeIf { dev.endlesssea.app.local.DownloadLocator.isPlayable(context, it) }
                ?: return@mapNotNull null
            val number = episode?.number?.takeIf { it > 0f }?.let { n ->
                if (n % 1f == 0f) n.toInt().toString()
                else n.toString().trimEnd('0').trimEnd('.')
            }
            val season = episode?.season?.takeIf { it > 0 } ?: 1
            val label = when {
                seriesTitle != null && number != null -> "$seriesTitle S${season}E$number"
                seriesTitle != null -> seriesTitle
                else -> download.fileName.substringBeforeLast('.')
            }
            dev.endlesssea.app.ui.player.PlayerLaunchStore.QueueItem(
                title = label, episodeId = download.episodeId ?: download.id, mediaId = download.mediaId,
                episodeNumber = episode?.number, season = episode?.season, downloaded = true,
                links = listOf(dev.endlesssea.extensions.api.model.VideoLink(url = uri,
                    streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                    quality = runCatching {
                        dev.endlesssea.extensions.api.model.Quality.valueOf(download.quality.trim().uppercase())
                    }.getOrDefault(dev.endlesssea.extensions.api.model.Quality.UNKNOWN),
                    server = "Téléchargé",
                    subtitles = localSubtitles(download.subtitlesJson))),
            )
        }.sortedWith(compareBy({ it.season ?: 0 }, { it.episodeNumber ?: Float.MAX_VALUE }, { it.title }))
        // Viser la copie tapée (même épisode téléchargé en deux qualités),
        // pas simplement la première de la file pour cet épisode.
        val taskUri = dev.endlesssea.app.local.DownloadLocator.resolve(
            context, task.targetUri, task.fileName,
            listOfNotNull(prefs.storageRoot.value) + prefs.storageHistory.value,
        )
        val currentIndex = queue.indexOfFirst { it.links.firstOrNull()?.url == taskUri }
            .takeIf { it >= 0 }
            ?: queue.indexOfFirst { it.episodeId == (task.episodeId ?: task.id) }
        if (currentIndex < 0) {
            _uiState.value = _uiState.value.copy(
                notice = "Fichier introuvable ou incomplet sur l'appareil : " +
                    "il a peut-être été déplacé ou supprimé.",
            )
            return@safeLaunch
        }
        dev.endlesssea.app.ui.player.PlayerLaunchStore.resolver = null
        dev.endlesssea.app.ui.player.PlayerLaunchStore.setQueue(queue, currentIndex)
        val current = queue.getOrNull(currentIndex)
        dev.endlesssea.app.ui.player.PlayerLaunchStore.set(
            title = current?.title ?: seriesTitle ?: task.fileName.removeSuffix(".part"),
            mediaId = task.mediaId, episodeId = task.episodeId ?: id,
            links = listOf(
                dev.endlesssea.extensions.api.model.VideoLink(
                    // §emplacement : fichier retrouvé même si le dossier de
                    // téléchargement a changé entre-temps.
                    url = current?.links?.firstOrNull()?.url ?: task.targetUri,
                    streamType = dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE,
                    quality = current?.links?.firstOrNull()?.quality
                        ?: dev.endlesssea.extensions.api.model.Quality.UNKNOWN,
                    server = "Téléchargé",
                    subtitles = localSubtitles(task.subtitlesJson),
                ),
            ),
            startIndex = 0,
        )
        onReady()
    }

    /** §deplacer-téléchargement : copie vers un répertoire SAF (carte SD incluse) puis
     * réoriente la tâche vers la nouvelle URI et supprime l'original local. */
    fun exportToTree(id: String, treeUri: String) = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val task = dao.byId(id) ?: return@safeLaunch
        if (task.status != DownloadStatus.COMPLETED.name) return@safeLaunch
        val resolver = context.contentResolver
        val u = android.net.Uri.parse(task.targetUri)
        val srcFile = if (u.scheme == null || u.scheme == "file") {
            java.io.File(u.path ?: task.targetUri.removePrefix("file://"))
        } else {
            null
        }
        val mime = when {
            task.fileName.endsWith(".mkv", true) -> "video/x-matroska"
            task.fileName.endsWith(".webm", true) -> "video/webm"
            else -> "video/mp4"
        }
        val displayName = task.fileName.removeSuffix(".part")
        val result = runCatching {
            val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(
                context, android.net.Uri.parse(treeUri),
            ) ?: error("Dossier illisible")
            val doc = tree.createFile(mime, displayName) ?: error("Création du fichier impossible")
            resolver.openOutputStream(doc.uri, "rwt")?.use { out ->
                if (srcFile != null) {
                    srcFile.inputStream().use { it.copyTo(out) }
                } else {
                    resolver.openInputStream(u)?.use { it.copyTo(out) } ?: error("Source introuvable")
                }
            } ?: error("Ouverture de la destination impossible")
            val folder = tree.name ?: "dossier choisi"
            dao.setTarget(id, doc.uri.toString(), "$folder/$displayName")
            runCatching { srcFile?.delete() }
            "Déplacé vers « $folder » — visible dans vos dossiers."
        }
        _uiState.value = _uiState.value.copy(notice = result.getOrElse { "Déplacement impossible : ${it.message}" })
    }

    fun extractArchive(id: String) = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val task = dao.byId(id) ?: return@safeLaunch
        val baseName = task.fileName.removeSuffix(".part").substringBeforeLast('.').ifBlank { "archive" }
        val resolved = dev.endlesssea.app.local.DownloadLocator.resolve(
            context,
            task.targetUri,
            task.fileName,
            listOfNotNull(prefs.storageRoot.value) + prefs.storageHistory.value,
        ) ?: task.targetUri
        extractZipInternal(resolved, baseName)
    }

    fun extractZipUri(uriString: String) = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val u = android.net.Uri.parse(uriString)
        val display = runCatching {
            androidx.documentfile.provider.DocumentFile.fromSingleUri(context, u)?.name
        }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "archive.zip"
        val baseName = display.substringBeforeLast('.').ifBlank { "archive" }
        extractZipInternal(uriString, baseName)
    }

    private fun extractZipInternal(uriString: String, baseName: String) {
        val cleanName = baseName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "archive" }
        val rootParent = File(context.getExternalFilesDir(null) ?: context.filesDir, "extracted")
        val destDir = File(rootParent, cleanName)
        var tempFile: File? = null
        val outcome = runCatching {
            val uri = android.net.Uri.parse(uriString)
            val sourceFile = if (uri.scheme == null || uri.scheme == "file") {
                File(uri.path ?: uriString.removePrefix("file://"))
            } else {
                val tmp = File(context.cacheDir, "extract_tmp_${System.currentTimeMillis()}.zip")
                tempFile = tmp
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Archive illisible")
                input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
                tmp
            }
            val extracted = dev.endlesssea.app.downloads.ArchiveExtractor.extractZip(sourceFile, destDir)
            "Archive extraite (${extracted.files.size} fichier(s) · ${extracted.subtitles.size} sous-titre(s) · ${extracted.videos.size} vidéo(s)) dans extracted/$cleanName"
        }
        runCatching { tempFile?.delete() }
        _uiState.value = _uiState.value.copy(
            notice = outcome.getOrElse { "Extraction impossible : ${it.message}" },
        )
    }

    private fun localSubtitles(json: String) =
        dev.endlesssea.core.subtitle.decodeSidecars(json)
            // Hors-ligne strict : aucune piste distante (casse comprise),
            // aucun sidecar audio, partiel ou disparu — une piste morte
            // proposée dans le lecteur échoue sans message.
            .filter {
                it.url.isNotBlank() &&
                    !it.url.startsWith("http://", ignoreCase = true) &&
                    !it.url.startsWith("https://", ignoreCase = true) &&
                    it.format.uppercase() !in setOf("AUDIO", "M4A", "MP3", "AAC", "OPUS", "OGG", "FLAC") &&
                    dev.endlesssea.app.local.DownloadLocator.isPlayable(context, it.url)
            }
            .distinctBy { it.url }
            .map {
                dev.endlesssea.extensions.api.model.SubtitleTrack(
                    url = it.url,
                    lang = it.lang.ifBlank { "und" },
                    label = it.label.ifBlank { it.lang },
                    format = runCatching {
                        dev.endlesssea.extensions.api.model.SubtitleFormat.valueOf(it.format.trim().uppercase())
                    }.getOrDefault(dev.endlesssea.extensions.api.model.SubtitleFormat.UNKNOWN),
                )
            }

    /**
     * §tranche14-H : en-têtes relus au moment de l'envoi extérieur,
     * jamais stockés dans l'état UI ni affichés. Échec = map vide,
     * l'avertissement de la feuille couvre le cas 403.
     */
    fun loadExternalHeaders(id: String, onResult: (Map<String, String>) -> Unit) =
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val headers = runCatching {
                dao.byId(id)?.headersJson?.let { parseHeadersJson(it) }.orEmpty()
            }.getOrDefault(emptyMap())
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(headers)
            }
        }

    fun pause(id: String) = safeLaunch {
        engine.pause(id)
        rawRows.firstOrNull { it.id == id }?.let { max13dStore.record("pause", it.title) }
    }
    fun resume(id: String) = safeLaunch {
        // §chantier-M : reprise demandée hors ligne — le dire tout de
        // suite plutôt que laisser la tâche échouer sans cause claire.
        // La tâche reste en file et repartira au retour du réseau.
        val availability = dev.endlesssea.app.net.MobileData.availability(context)
        if (!availability.allowsAutomaticPublicCall) {
            _uiState.value = _uiState.value.copy(
                notice = availability.emptyStateMessage() +
                    " Le téléchargement reste en file.",
            )
        }
        engine.resume(id)
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
            context,
            policy = currentConstraintPolicy(),
        )
    }
    fun cancel(id: String) = safeLaunch {
        rawRows.firstOrNull { it.id == id }?.let { max13dStore.record("cancel", it.title) }
        engine.cancel(id)
    }
    /** §tranche15-B : suppression/annulation de la sélection multiple. */
    fun deleteSelected(ids: Set<String>) = safeLaunch {
        val targets = rawRows.filter { it.id in ids }
        var deleted = 0
        targets.forEach { row ->
            max13dStore.record("cancel", row.title)
            if (runCatching { engine.deleteTask(row.id) }.getOrDefault(false)) deleted++
        }
        if (targets.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(
                notice = "$deleted élément(s) supprimé(s)" +
                    if (deleted < targets.size) {
                        " ; ${targets.size - deleted} fichier(s) inaccessible(s)."
                    } else {
                        "."
                    },
            )
        }
    }
    fun reorder(id: String, up: Boolean) = safeLaunch { engine.reorder(id, up) }

    /** §file-glisser : déplace une tâche en attente à l'index cible (priorités persistées). */
    fun moveInQueue(id: String, targetIndex: Int) = safeLaunch {
        engine.moveInQueue(id, targetIndex)
    }

    fun updateTaskLink(id: String, newUrl: String) = safeLaunch {
        val clean = newUrl.trim()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) {
            _uiState.value = _uiState.value.copy(notice = "Lien invalide : HTTP ou HTTPS requis.")
            return@safeLaunch
        }
        val ok = engine.updateTaskLink(id, clean, emptyMap(), resumeImmediately = true)
        if (ok) {
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = currentConstraintPolicy(),
            )
        }
        _uiState.value = _uiState.value.copy(
            notice = if (ok) "Lien mis à jour — reprise conservée à l'octet existant" else "Impossible de mettre à jour ce lien",
        )
    }

    fun refreshTaskLink(id: String) = safeLaunch {
        _uiState.value = _uiState.value.copy(notice = "Régénération du lien en cours…")
        val ok = engine.refreshTaskLink(id)
        if (ok) {
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = currentConstraintPolicy(),
            )
        }
        _uiState.value = _uiState.value.copy(
            notice = if (ok) "Nouveau lien trouvé — reprise lancée" else "Impossible de régénérer automatiquement. Essayez un serveur alternatif ou modifiez le lien.",
        )
    }

    fun switchToAlternativeServer(id: String) = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val task = dao.byId(id) ?: return@safeLaunch
        val epId = task.episodeId
        if (epId.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(notice = "Aucun épisode associé pour trouver un serveur alternatif.")
            return@safeLaunch
        }
        _uiState.value = _uiState.value.copy(notice = "Recherche d'un serveur alternatif prioritaire…")
        dev.endlesssea.app.downloads.SourcePriorityEngine.recordServerFailure(
            server = task.server,
            evidenceKey = listOfNotNull(task.mediaId, epId).joinToString("|"),
        )
        val mediaId = task.mediaId ?: epId.substringBefore(":S", "")
        val extId = mediaId.substringBefore(':', "")
        val epEntity = episodeDao.byId(epId)
        if (extId.isBlank() || epEntity == null) {
            _uiState.value = _uiState.value.copy(notice = "Impossible d'interroger l'extension pour cet épisode.")
            return@safeLaunch
        }
        val episode = dev.endlesssea.extensions.api.model.Episode(
            id = epEntity.id,
            number = epEntity.number,
            season = epEntity.season,
            title = epEntity.title,
            thumbnailUrl = epEntity.thumbnailUrl,
            durationMs = epEntity.durationMs,
            data = epEntity.data,
        )
        val sourceNsfw = runCatching { registry.isNsfw(extId) }.getOrDefault(false)
        val links = runCatching {
            registry.instance(extId)
                .linksFlowCompat(
                    dev.endlesssea.extensions.api.model.LinkRequest(episode = episode, mediaId = mediaId),
                    sharedExtractors = sharedExtractors,
                    allowNsfw = sourceNsfw,
                )
                .toList()
        }.getOrDefault(emptyList())
        val baseConfig = prefs.buildPriorityConfig(mediaId)
        val ranked = dev.endlesssea.app.downloads.SourcePriorityEngine.rankCandidatesForDownload(
            links = links,
            config = baseConfig.copy(
                excludedServers = baseConfig.excludedServers + task.server,
            ),
            includeEmbedsFallback = true,
        )
        val alt = ranked.firstOrNull { !it.server.equals(task.server, ignoreCase = true) }
            ?: ranked.firstOrNull { it.url != task.url }
        if (alt == null) {
            _uiState.value = _uiState.value.copy(notice = "Aucun autre serveur compatible trouvé pour cet épisode.")
            return@safeLaunch
        }
        val switched = engine.switchTaskSource(
            taskId = task.id,
            newUrl = alt.url,
            newServer = alt.server,
            newQuality = alt.quality.name,
            newStreamType = alt.streamType.name,
            headers = alt.headers,
            resumeImmediately = true,
        )
        if (switched) {
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                context,
                policy = currentConstraintPolicy(),
            )
        }
        _uiState.value = _uiState.value.copy(
            notice = if (switched) "Basculé vers ${alt.server} (${alt.quality.label})" else "Échec de la bascule vers ${alt.server}.",
        )
    }

    /**
     * §max13d audit : scheduleTaskWindow n'avait aucun appelant UI
     * (fonction morte). Branchée via le chip « Heures creuses » de la
     * carte, sur la fenêtre configurée par l'utilisateur.
     */
    fun scheduleTaskOffPeak(id: String) {
        val trigger = dev.endlesssea.downloader.OffPeakDownloadWorker
            .nextTriggerEpochMs(
                startHour = prefs.net.downloadScheduleStartHour.value,
                endHour = prefs.net.downloadScheduleEndHour.value,
            )
        scheduleTaskWindow(id, trigger)
    }

    fun scheduleTaskWindow(id: String, triggerAtEpochMs: Long) = safeLaunch {
        dao.markScheduled(id, triggerAtEpochMs)
        val policy = currentConstraintPolicy().copy(offPeakOnly = true)
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.scheduleOffPeak(context, policy)
        _uiState.value = _uiState.value.copy(notice = "Téléchargement planifié pour la plage choisie")
    }

    fun updateGlobalSchedule(
        enabled: Boolean,
        startHour: Int,
        endHour: Int,
        wifiOnly: Boolean,
        requireCharging: Boolean,
        requireBatteryNotLow: Boolean,
    ) = safeLaunch {
        prefs.setWifiOnly(wifiOnly)
        prefs.net.setDownloadScheduleEnabled(enabled)
        prefs.net.setDownloadScheduleStartHour(startHour)
        prefs.net.setDownloadScheduleEndHour(endHour)
        prefs.net.setDownloadRequireCharging(requireCharging)
        prefs.net.setDownloadRequireBatteryNotLow(requireBatteryNotLow)

        val policy = currentConstraintPolicy()
        batteryScheduler.updatePolicy(
            dev.endlesssea.downloader.BatteryAwarePolicy(
                enabled = prefs.batteryOptimization.value || requireBatteryNotLow || requireCharging,
                pauseInPowerSaveMode = true,
                minBatteryPct = prefs.net.downloadMinBattery.value,
                requiresCharging = requireCharging,
                requiresUnmeteredNetwork = policy.requiresUnmeteredNetwork,
                autoResumeOnRecovery = prefs.autoResume.value,
            ),
        )
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(context, policy)
        if (enabled) {
            dev.endlesssea.app.downloads.DownloadWorkCoordinator.scheduleOffPeak(context, policy)
        }
        _uiState.value = _uiState.value.copy(
            notice = if (enabled) {
                "Planification active (${startHour}h–${endHour}h)"
            } else {
                "Planification horaire mise à jour"
            },
        )
    }


    // ------------------------------------------------------------ §es-115 masse par groupe

    fun pauseGroup(rows: List<DownloadRowUi>) = safeLaunch {
        engine.pauseMany(rows.filter {
            it.status == DownloadStatus.DOWNLOADING.name ||
                it.status == DownloadStatus.PROBING.name ||
                it.status == DownloadStatus.QUEUED.name
        }.map { it.id })
    }

    fun resumeGroup(rows: List<DownloadRowUi>) = safeLaunch {
        engine.resumeMany(rows.filter {
            it.status == DownloadStatus.PAUSED.name || it.status == DownloadStatus.FAILED.name
        }.map { it.id })
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
            context, policy = currentConstraintPolicy(),
        )
    }

    // ------------------------------------------------------------ §es-113/114 automatique

    fun setAutoDownloadSeries(mediaId: String, enabled: Boolean) {
        prefs.net.setAutoDownloadSeries(mediaId, enabled)
        if (enabled) runAutoChecks()
    }

    fun setAutoDownloadCategory(category: String, enabled: Boolean) {
        prefs.net.setAutoDownloadCategory(category, enabled)
        if (enabled) runAutoChecks()
    }

    fun setAutoDownloadWifiOnly(v: Boolean) {
        prefs.net.setAutoDownloadWifiOnly(v)
        dev.endlesssea.app.downloads.AutoDownloadWork.sync(
            context, enabled = prefs.net.autoDownloadBackground.value, wifiOnly = v,
        )
    }
    fun setAutoDownloadCap(v: Int) = prefs.net.setAutoDownloadCap(v)
    fun setPreDownloadNextCount(v: Int) = prefs.net.setPreDownloadNextCount(v)
    fun setAutoDeleteWatched(v: Boolean) {
        prefs.net.setAutoDeleteWatchedDownloads(v)
        runAutoChecks()
    }
    fun setAutoDeleteDelayHours(v: Int) = prefs.net.setAutoDeleteDelayHours(v)
    fun setAutoDeleteThresholdPct(v: Int) = prefs.net.setAutoDeleteThresholdPct(v)
    fun setAutoDownloadExcluded(mediaId: String, excluded: Boolean) =
        prefs.net.setAutoDownloadExcluded(mediaId, excluded)

    fun setAutoDownloadBackground(v: Boolean) {
        prefs.net.setAutoDownloadBackground(v)
        dev.endlesssea.app.downloads.AutoDownloadWork.sync(
            context, enabled = v, wifiOnly = prefs.net.autoDownloadWifiOnly.value,
        )
        if (v) runAutoChecks()
    }

    fun setStrictOffline(v: Boolean) {
        prefs.net.setStrictOffline(v)
        _uiState.value = _uiState.value.copy(
            notice = if (v) {
                "Hors-ligne strict activé : seules les requêtes locales passent."
            } else {
                "Hors-ligne strict désactivé."
            },
        )
    }

    /** §es-114 : annule une suppression programmée, définitivement pour cette tâche. */
    fun cancelAutoDelete(taskId: String) {
        prefs.net.cancelAutoDelete(taskId)
        prefs.net.setAutoDeleteScheduled(prefs.net.autoDeleteScheduled.value - taskId)
        _uiState.value = _uiState.value.copy(
            pendingAutoDelete = prefs.net.autoDeleteScheduled.value,
            notice = "Suppression automatique annulée pour ce fichier.",
        )
    }

    /**
     * §es-113/114 : passe partagée écran/arrière-plan ([autoRunner]) —
     * découverte bornée des nouveaux épisodes aux sources en opt-in,
     * plafond, Wi-Fi par défaut, suppression après visionnage annulable.
     */
    fun runAutoChecks() = safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
        val result = autoRunner.runPass()
        _uiState.value = _uiState.value.copy(
            pendingAutoDelete = result.pendingAutoDelete,
            notice = when {
                result.deleted > 0 ->
                    "${result.deleted} épisode(s) vu(s) supprimé(s) · " +
                        "${formatBytes(result.freedBytes)} libérés."
                result.scheduledDeletes > 0 ->
                    "${result.scheduledDeletes} suppression(s) automatique(s) " +
                        "programmée(s) — annulable ci-dessous."
                result.enqueued > 0 ->
                    "${result.enqueued} épisode(s) mis en file automatiquement" +
                        (if (result.discovered > 0) {
                            " (${result.discovered} nouveau(x) découvert(s))"
                        } else {
                            ""
                        }) +
                        " — plafond ${prefs.net.autoDownloadCap.value}."
                result.discovered > 0 ->
                    "${result.discovered} nouvel épisode découvert, aucun mis en file " +
                        "(plafond, fenêtre ou déjà vu/téléchargé)."
                else -> _uiState.value.notice
            },
        )
    }

    private var lastWidgetSignature: String? = null

    /**
     * §widget-téléchargements (ES-046/219) : instantané borné pour le
     * widget, profil actif du propriétaire, PIN/enfant = aucun titre.
     * Publié seulement quand le résumé change (pas à chaque tick de
     * progression : signature sur statuts + pourcentages entiers).
     */
    private suspend fun publishDownloadsWidget(
        tasks: List<dev.endlesssea.data.db.DownloadTaskEntity>,
    ) {
        val profileId = prefs.activeProfileId.value
        val mine = tasks.filter { it.profileId == profileId }
        val signature = mine.joinToString("|") { task ->
            val pct = if (task.totalBytes > 0 && task.status == DownloadStatus.DOWNLOADING.name) {
                rawRows.firstOrNull { it.id == task.id }
                    ?.let { (it.fraction * 100).toInt() } ?: 0
            } else {
                0
            }
            "${task.id}:${task.status}:$pct"
        } + "@" + profileId
        if (signature == lastWidgetSignature) return
        lastWidgetSignature = signature
        runCatching {
            val profile = profileRepository.profile(profileId)
            val extras = profileRepository.extras(profileId)
            val protectedProfile =
                profile?.pinHash?.isNotEmpty() == true || extras.child
            val items = mine
                .filter { it.status != DownloadStatus.COMPLETED.name }
                .take(dev.endlesssea.app.appwidget.WidgetSnapshot.MAX_ITEMS)
                .map { task ->
                    val row = rawRows.firstOrNull { it.id == task.id }
                    dev.endlesssea.app.appwidget.WidgetSnapshot.DownloadItem(
                        mediaId = task.mediaId.orEmpty(),
                        title = task.fileName.removeSuffix(".part"),
                        status = task.status,
                        progressPercent = ((row?.fraction ?: 0f) * 100)
                            .toInt().coerceIn(0, 100),
                    )
                }
            dev.endlesssea.app.appwidget.WidgetSnapshot.publishDownloads(
                context,
                dev.endlesssea.app.appwidget.WidgetSnapshot.DownloadsSnapshot(
                    profileId = profileId,
                    profileName = profile?.name.orEmpty(),
                    protectedProfile = protectedProfile,
                    activeCount = mine.count {
                        it.status == DownloadStatus.DOWNLOADING.name ||
                            it.status == DownloadStatus.PROBING.name
                    },
                    queuedCount = mine.count { it.status == DownloadStatus.QUEUED.name },
                    pausedCount = mine.count { it.status == DownloadStatus.PAUSED.name },
                    completedCount = mine.count {
                        it.status == DownloadStatus.COMPLETED.name
                    },
                    items = items,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    companion object {
        /** En-têtes stockés (JSON) → map, sans jamais les afficher. */
        fun parseHeadersJson(json: String): Map<String, String> {
            val raw = json.trim()
            if (raw.isEmpty() || raw == "{}") return emptyMap()
            return runCatching {
                val obj = org.json.JSONObject(raw)
                buildMap {
                    obj.keys().forEach { key ->
                        obj.optString(key).takeIf { it.isNotBlank() }
                            ?.let { put(key, it) }
                    }
                }
            }.getOrDefault(emptyMap())
        }

        /** Vrai si des en-têtes transmissibles existent pour ce lien. */
        fun headersRequired(json: String): Boolean =
            dev.endlesssea.app.downloads.ExternalDownloadSpec
                .sanitizeHeaders(parseHeadersJson(json)).isNotEmpty()

        fun matchesFilter(row: DownloadRowUi, filter: DownloadFilter): Boolean = when (filter) {
            DownloadFilter.TOUS -> true
            DownloadFilter.EN_COURS -> row.status in setOf(
                DownloadStatus.QUEUED.name, DownloadStatus.PROBING.name,
                DownloadStatus.DOWNLOADING.name, DownloadStatus.VERIFYING.name,
                DownloadStatus.MERGING.name,
            )
            DownloadFilter.PAUSE -> row.status == DownloadStatus.PAUSED.name && row.scheduledAtEpochMs == null && row.error != "off_peak_wait"
            // §max13d audit : un terminé/échec avec un reste de
            // planification n'est pas « planifié ».
            DownloadFilter.PLANIFIE ->
                (row.scheduledAtEpochMs != null || row.error == "off_peak_wait") &&
                    row.status in setOf(
                        DownloadStatus.PAUSED.name, DownloadStatus.QUEUED.name,
                    )
            DownloadFilter.ECHEC -> row.status == DownloadStatus.FAILED.name
            DownloadFilter.TERMINE -> row.status == DownloadStatus.COMPLETED.name
        }

        fun computeFilterCounts(rows: List<DownloadRowUi>): Map<DownloadFilter, Int> =
            DownloadFilter.entries.associateWith { filter -> rows.count { matchesFilter(it, filter) } }

        fun toSegmentUiList(segments: List<dev.endlesssea.data.db.DownloadSegmentEntity>): List<DownloadSegmentUi> =
            segments.sortedBy { it.idx }.map { seg ->
                val span = (seg.endByte - seg.startByte + 1L)
                val frac = when {
                    seg.done -> 1f
                    seg.endByte >= seg.startByte && span > 0L -> (seg.downloadedBytes.toFloat() / span).coerceIn(0f, 1f)
                    seg.downloadedBytes > 0L -> 0.5f
                    else -> 0f
                }
                DownloadSegmentUi(idx = seg.idx, fraction = frac, done = seg.done)
            }

        fun buildProgressLabel(
            status: String,
            kind: DownloadSourceKind,
            totalBytes: Long,
            live: dev.endlesssea.core.model.DownloadProgress?,
            saved: DownloadSegmentSnapshot?,
            completedSegments: Int,
            totalSegments: Int,
        ): String {
            if (live != null) {
                val segSuffix = if (totalSegments > 1) " · $completedSegments/$totalSegments seg." else ""
                val speedSuffix = if (live.speedBytesPerSec > 0) " · ${formatBytes(live.speedBytesPerSec)}/s" else ""
                val eta = remainingSuffix(live.etaSeconds)
                return when {
                    live.totalBytes > 0 ->
                        "${formatBytes(live.downloadedBytes)} / ${formatBytes(live.totalBytes)}$segSuffix$speedSuffix$eta"
                    live.totalSegments > 0 ->
                        "${formatBytes(live.downloadedBytes)} téléchargés · ${live.completedSegments}/${live.totalSegments} segments$speedSuffix$eta"
                    live.downloadedBytes > 0 ->
                        "${formatBytes(live.downloadedBytes)} téléchargés$speedSuffix$eta"
                    else -> ""
                }
            }
            if (status == DownloadStatus.COMPLETED.name && totalBytes > 0) {
                return formatBytes(totalBytes)
            }
            if (kind == DownloadSourceKind.HLS || kind == DownloadSourceKind.DASH) {
                val countLabel = saved?.takeIf { it.totalCount > 0 }?.let { "${it.doneCount}/${it.totalCount} segments" }
                return countLabel.orEmpty()
            }
            if (saved != null && saved.bytes > 0 && totalBytes > 0) {
                val segSuffix = if (totalSegments > 1) " · $completedSegments/$totalSegments seg." else ""
                return "${formatBytes(saved.bytes)} / ${formatBytes(totalBytes)}$segSuffix"
            }
            if (saved != null && saved.bytes > 0) {
                return "${formatBytes(saved.bytes)} téléchargés"
            }
            return ""
        }

        fun remainingSuffix(etaSeconds: Long): String =
            formatRemaining(etaSeconds)?.let { " · $it" }.orEmpty()

        fun savedFraction(streamType: String, url: String, totalBytes: Long, saved: DownloadSegmentSnapshot?): Float {
            if (saved == null) return 0f
            val kind = downloadSourceKind(streamType, url)
            return when {
                kind == DownloadSourceKind.HLS || kind == DownloadSourceKind.DASH ->
                    if (saved.totalCount > 0) (saved.doneCount.toFloat() / saved.totalCount).coerceIn(0f, 1f) else 0f
                totalBytes > 0 && saved.bytes > 0 -> (saved.bytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                else -> 0f
            }
        }

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.1f Go", bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f Mo", bytes / (1L shl 20).toDouble())
            else -> String.format(Locale.ROOT, "%.0f Ko", bytes / 1024.0)
        }

        fun detectLanguageBadge(title: String, server: String = "", displayPath: String = ""): String {
            val upper = "$title $server $displayPath".uppercase(Locale.ROOT)
            return when {
                "VOSTFR" in upper -> "VOSTFR"
                "VFQ" in upper -> "VFQ"
                "MULTI" in upper -> "MULTI"
                Regex("\\bVF\\b").containsMatchIn(upper) -> "VF"
                "VOSTEN" in upper -> "VOSTEN"
                Regex("\\bVO\\b").containsMatchIn(upper) -> "VO"
                else -> "Autre"
            }
        }
    }
}
