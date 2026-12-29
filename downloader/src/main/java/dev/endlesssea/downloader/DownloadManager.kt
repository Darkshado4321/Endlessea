package dev.endlesssea.downloader

import dev.endlesssea.core.model.DownloadProgress
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadSegmentEntity
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.downloader.segment.SegmentEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * Queue + lifecycle over [SegmentEngine] (docs/en/06 §3, §7).
 *
 * - DB is the source of truth ; in-memory jobs mirror active tasks only.
 * - Boot recovery : tasks left PROBING/DOWNLOADING return to QUEUED and resume from the
 *   segment table + real on-disk bytes (honest resume).
 * - Swap target : implement [DownloadEngine] to replace this engine (docs/en/02 §7).
 */
interface DownloadEngine {
    suspend fun enqueue(task: DownloadTaskEntity): String
    suspend fun schedule(task: DownloadTaskEntity, triggerAtEpochMs: Long): String = enqueue(task)
    suspend fun pause(taskId: String)
    suspend fun resume(taskId: String)
    suspend fun pauseAllForLowBattery() {}
    suspend fun resumeLowBatteryTasks() {}
    suspend fun resumeConstrainedTasks() {}
    suspend fun runScheduledDue(): Int = 0
    suspend fun updateTaskLink(
        taskId: String,
        newUrl: String,
        headers: Map<String, String> = emptyMap(),
        resumeImmediately: Boolean = true,
    ): Boolean = false
    suspend fun refreshTaskLink(taskId: String): Boolean = false
    suspend fun switchTaskSource(
        taskId: String,
        newUrl: String,
        newServer: String,
        newQuality: String,
        newStreamType: String,
        headers: Map<String, String> = emptyMap(),
        resumeImmediately: Boolean = true,
    ): Boolean = false
    suspend fun cancel(taskId: String, deleteFiles: Boolean = true)

    /**
     * Supprime la tâche ET ses fichiers (vidéo publiée, sidecars,
     * partiel). Renvoie false si un fichier publié n'a pas pu être
     * supprimé : l'appelant ne doit alors pas annoncer d'espace libéré.
     */
    suspend fun deleteTask(taskId: String): Boolean {
        cancel(taskId, deleteFiles = true)
        return true
    }

    suspend fun recoverQueue()

    /** Réorganise la file : [up]=true échange avec la tâche précédente en attente. */
    suspend fun reorder(taskId: String, up: Boolean)

    /** §es-112 : déplace une tâche en attente à [targetIndex] (glisser-déposer), priorités persistées. */
    suspend fun moveInQueue(taskId: String, targetIndex: Int) {}

    /** §es-115 : actions en masse (groupe titre/saison, tout). */
    suspend fun pauseMany(taskIds: Collection<String>) { taskIds.forEach { pause(it) } }

    /** §es-118 : pause/reprise globales depuis la notification. */
    suspend fun pauseAllActive() {}
    suspend fun resumeAllPaused() {}
    suspend fun resumeMany(taskIds: Collection<String>) { taskIds.forEach { resume(it) } }

    /**
     * §es-112 : état de file **dérivé de Room** (voir [deriveQueue]) —
     * l'UI affiche cet état au lieu de reconstruire le sien, et il est
     * identique après mort du processus.
     */
    val queueState: Flow<DownloadQueueState> get() = emptyFlow()

    val progress: Flow<DownloadProgress>

    /** §progression : progression de CHAQUE tâche active (clé = id de tâche). */
    val progressByTask: Flow<Map<String, DownloadProgress>>
    val notifications: Flow<DownloadNotice>

    /**
     * §service-telechargement (conversation 10) : nombre de tâches prises en
     * charge par le moteur (0 = file au repos). Le service au premier plan s'en
     * sert pour s'arrêter de lui-même au lieu de laisser une notification.
     */
    val runningCount: Flow<Int>
}

data class DownloadNotice(val taskId: String, val title: String, val message: String, val ok: Boolean)

class DownloadManager(
    private val dao: DownloadsDao,
    private val http: OkHttpClient,
    private val tempDirProvider: () -> File,
    /**
     * §stockage-public : déplace le fichier terminé vers son emplacement
     * définitif (dossier choisi par l'utilisateur / stockage public) et renvoie
     * l'URI finale. Null = on laisse le fichier là où il est.
     */
    private val publisher: ((DownloadTaskEntity, File) -> String?)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val maxParallel: Int = 2,
    private val partsPerTask: Int = 4,
    /** Re-read on every task so data-saver and low memory apply without restarting the process. */
    private val parallelism: () -> DownloadParallelism = { DownloadParallelism(maxParallel, partsPerTask) },
    /** Audio and subtitle files. Null keeps them beside the temporary video only. */
    private val sidecarPublisher: ((DownloadTaskEntity, File, String) -> String?)? = null,
    /** §debit (conversation 10) : plafond de bande passante en octets/s (0 = illimité). */
    private val throttleBytesPerSec: () -> Long = { 0L },
    /** §espace-disque : octets libres sur le volume de travail (contrôle avant départ). */
    private val freeSpaceProvider: (() -> Long)? = null,
    /** Keeps a foreground service alive so a cut download can continue. */
    private val ensureService: (() -> Unit)? = null,
    /** Strict network/schedule/battery guard (defaults to Wi-Fi-only when configured by AppModule). */
    private val networkAllowed: () -> Boolean = { true },
    private val networkBlockedReason: () -> String = { "En attente du Wi-Fi (données mobiles bloquées)" },
    /** Régénère automatiquement un lien expiré (après plusieurs jours/semaines en pause) pour reprendre au même octet. */
    private val linkRefresher: (suspend (DownloadTaskEntity) -> Pair<String, Map<String, String>>?)? = null,
    /** Résout une URL de lecteur / embed via les extracteurs partagés par les extensions. */
    private val urlExtractor: (suspend (String, Map<String, String>) -> Pair<String, Map<String, String>>?)? = null,
    /** Économie d'énergie active : ralentit les sondes et points de contrôle. */
    private val isBatterySaverActive: () -> Boolean = { false },
    /** Notifie la réussite ou l'échec d'un serveur pour ajuster sa priorité dynamique. */
    private val onServerOutcome: ((server: String, success: Boolean) -> Unit)? = null,
    /**
     * §tranche15 : supprime un fichier publié par son URI
     * (`content://` ou `file://`). Le module moteur n'a pas de
     * ContentResolver : l'application câble la suppression réelle.
     * Sans ce branchement, supprimer une tâche terminée laissait le
     * fichier orphelin en annonçant l'espace libéré.
     */
    private val uriDeleter: ((String) -> Boolean)? = null,
    /**
     * §tranche15 : admission intelligente (Wi-Fi, heures creuses,
     * quota, réserve de stockage) relue à chaque tâche. Null = seuls
     * [networkAllowed] et le contrôle d'espace direct s'appliquent.
     */
    private val admission: ((DownloadTaskEntity, Long, Long) -> DownloadAdmission)? = null,
    /** Raison sentinelle du blocage réseau courant (batterie, charge…). */
    private val blockedReasonSentinel: () -> String = { "wifi_wait" },
) : DownloadEngine {

    private val engine = SegmentEngine(http)
    private val hlsEngine = dev.endlesssea.downloader.hls.HlsEngine(http)
    private val dashEngine = dev.endlesssea.downloader.dash.DashEngine(http)
    private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /** §es-111 : compteur de connexions par hôte, segments compris. */
    internal val hostGate = HostConnectionGate()

    /** §es-120 : seau de débit unique, partagé par toutes les tâches/moteurs. */
    private val globalThrottle = GlobalDownloadThrottle(throttleBytesPerSec)

    /** Plafond de connexions courant pour [host]: réglage dérivé, resserré par l'AIMD. */
    private fun hostConnectionCap(host: String): Int {
        if (isBatterySaverActive()) return 1
        return hostConnectionConcurrency.effectiveLimit(host, parallelism().perHostConnections)
    }

    /** AIMD des connexions (segments), distinct de celui des tâches. */
    private val hostConnectionConcurrency = HostConcurrencyController()

    /** Un segment a reçu 429/503 : diviser le plafond de connexions de l'hôte. */
    internal fun noteHostRateLimited(host: String) {
        if (host.isNotEmpty()) {
            hostConnectionConcurrency.recordFailure(host, parallelism().perHostConnections)
        }
    }
    private val slotLock = Any()
    private var activeSlots = 0

    /** Tâches détenant réellement un créneau (≠ jobs en attente d'un créneau). */
    private val slotHolders: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Nombre de tâches en cours par hôte. Au-delà de quelques connexions
     * simultanées, la plupart des CDN répondent 403/429 ou coupent le flux en cours
     * de route : on fait patienter la tâche plutôt que de la faire échouer.
     *
     * Le plafond n'est plus une constante : il vient de `hostConcurrency`
     * (contrôleur AIMD), qui part du réglage « tâches par source » et
     * l'abaisse tout seul quand l'hôte proteste.
     */
    private val hostSlots = HashMap<String, Int>()
    private val _runningCount = MutableStateFlow(0)
    override val runningCount: Flow<Int> = _runningCount
    private val progressFlow = MutableStateFlow(DownloadProgress("", DownloadStatus.QUEUED, 0, 0, 0, 0))
    private val notices = Channel<DownloadNotice>(Channel.BUFFERED)
    override val progress = progressFlow
    private val progressMap = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    override val progressByTask = progressMap

    private val lastProgressMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    override val queueState: Flow<DownloadQueueState> =
        combine(dao.observeAllOrdered(), progressMap) { tasks, _ ->
            deriveQueue(
                tasks.map { it.toQueueTask() },
                slotHolders.toSet(),
                System.currentTimeMillis(),
                lastProgressMs.toMap(),
            )
        }

    private fun DownloadTaskEntity.toQueueTask(): QueueTask = QueueTask(
        id = id,
        status = status,
        priority = priority,
        createdAt = createdAt,
        host = hostOf(url),
        source = server,
        error = error,
        scheduledAtEpochMs = scheduledAtEpochMs,
        hasEpisode = !episodeId.isNullOrBlank(),
    )

    /** Publie une progression : flux global + table par tâche (plusieurs téléchargements). */
    private fun publishProgress(p: DownloadProgress) {
        progressFlow.value = p
        progressMap.value = progressMap.value + (p.taskId to p)
        if (p.downloadedBytes > 0L) lastProgressMs[p.taskId] = System.currentTimeMillis()
    }

    private val publishLocks = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()

    /**
     * Admission avant départ (quota, réserve de stockage, horaire,
     * Wi-Fi). Renvoie false si la tâche est mise en pause de
     * contrainte avec sa raison sentinelle exacte.
     */
    private suspend fun admissionAllows(task: DownloadTaskEntity, estimatedBytes: Long): Boolean {
        val provider = admission ?: return true
        val usedQuota = runCatching {
            dao.observeAllOrdered().first()
                .filter { it.status == DownloadStatus.COMPLETED.name && it.id != task.id }
                .sumOf { it.totalBytes.coerceAtLeast(0L) }
        }.getOrDefault(0L)
        val verdict = runCatching { provider(task, estimatedBytes, usedQuota) }
            .getOrDefault(DownloadAdmission.Allowed)
        if (verdict == DownloadAdmission.Allowed) return true
        dao.updateStatus(task.id, DownloadStatus.PAUSED.name, verdict.pauseReason)
        notices.trySend(
            DownloadNotice(task.id, task.fileName, networkBlockedReason(), ok = false),
        )
        return false
    }

    /** Retire l'état vif d'une tâche finie/annulée (fuite mémoire sinon). */
    private fun clearLiveState(taskId: String) {
        progressMap.value = progressMap.value - taskId
        lastProgressMs.remove(taskId)
    }
    override val notifications: Flow<DownloadNotice> = notices.receiveAsFlow()

    // ------------------------------------------------------------ commands

    override suspend fun enqueue(task: DownloadTaskEntity): String {
        // §tranche15 : déduplication moteur. Un double tap, un lot
        // relancé ou une passe automatique créaient deux tâches
        // écrivant le même .part (nommé d'après le seul fichier).
        val existing = runCatching { dao.observeAllOrdered().first() }.getOrDefault(emptyList())
        if (task.id.isNotBlank()) {
            existing.firstOrNull { it.id == task.id }?.let { already ->
                if (already.status == DownloadStatus.COMPLETED.name) return already.id
                if (already.status != DownloadStatus.FAILED.name &&
                    already.status != DownloadStatus.CANCELLED.name
                ) {
                    kick(already.id)
                    return already.id
                }
            }
        }
        val key = downloadDedupeKey(task.profileId, task.episodeId, task.fileName, task.url)
        existing.firstOrNull { other ->
            key != null &&
                other.status != DownloadStatus.FAILED.name &&
                other.status != DownloadStatus.CANCELLED.name &&
                downloadDedupeKey(other.profileId, other.episodeId, other.fileName, other.url) == key
        }?.let { duplicate ->
            if (duplicate.status != DownloadStatus.COMPLETED.name &&
                duplicate.status != DownloadStatus.PAUSED.name
            ) {
                kick(duplicate.id)
            }
            return duplicate.id
        }
        val id = task.id.ifBlank { UUID.randomUUID().toString() }
        // Ordre de lot/saison : createdAt strictement croissant, même
        // si le lot entier est créé dans la même milliseconde.
        val createdAt = monotonicCreatedAt(
            System.currentTimeMillis(),
            existing.maxOfOrNull { it.createdAt } ?: 0L,
        )
        dao.upsert(
            task.copy(
                id = id,
                status = DownloadStatus.QUEUED.name,
                scheduledAtEpochMs = null,
                createdAt = maxOf(task.createdAt, createdAt).let {
                    if (existing.any { other -> other.createdAt >= it }) createdAt else it
                },
            ),
        )
        kick(id)
        return id
    }

    override suspend fun schedule(task: DownloadTaskEntity, triggerAtEpochMs: Long): String {
        val now = System.currentTimeMillis()
        if (triggerAtEpochMs <= now) return enqueue(task)
        val existing = runCatching { dao.observeAllOrdered().first() }.getOrDefault(emptyList())
        val key = downloadDedupeKey(task.profileId, task.episodeId, task.fileName, task.url)
        existing.firstOrNull { other ->
            key != null &&
                other.status != DownloadStatus.FAILED.name &&
                other.status != DownloadStatus.CANCELLED.name &&
                downloadDedupeKey(other.profileId, other.episodeId, other.fileName, other.url) == key
        }?.let { return it.id }
        val id = task.id.ifBlank { UUID.randomUUID().toString() }
        dao.upsert(
            task.copy(
                id = id,
                createdAt = monotonicCreatedAt(
                    System.currentTimeMillis(),
                    existing.maxOfOrNull { it.createdAt } ?: 0L,
                ),
                status = DownloadStatus.PAUSED.name,
                error = "off_peak_wait",
                scheduledAtEpochMs = triggerAtEpochMs,
                updatedAt = now,
            ),
        )
        notices.trySend(DownloadNotice(id, task.fileName.removeSuffix(".part"), "Programmé pour les heures creuses", ok = true))
        return id
    }

    override suspend fun pause(taskId: String) {
        val task = dao.byId(taskId) ?: return
        // Une tâche terminée/échouée ne passe pas « en pause ».
        if (task.status == DownloadStatus.COMPLETED.name ||
            task.status == DownloadStatus.FAILED.name ||
            task.status == DownloadStatus.CANCELLED.name
        ) return
        dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "user")
        jobs[taskId]?.cancelAndJoin() // Wait for an in-flight HLS append/checkpoint.
    }

    override suspend fun resume(taskId: String) {
        val task = dao.byId(taskId) ?: return
        if (task.status == DownloadStatus.COMPLETED.name) return
        dao.clearScheduleAndQueue(taskId)
        runCatching { ensureService?.invoke() }
        kick(taskId)
    }

    override suspend fun updateTaskLink(
        taskId: String,
        newUrl: String,
        headers: Map<String, String>,
        resumeImmediately: Boolean,
    ): Boolean {
        val clean = newUrl.trim()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            return false
        }
        val task = dao.byId(taskId) ?: return false
        jobs[taskId]?.cancelAndJoin()
        val headersJson = if (headers.isEmpty()) task.headersJson else org.json.JSONObject(headers).toString()
        dao.updateSourceLink(taskId, clean, headersJson)
        if (resumeImmediately) {
            dao.clearScheduleAndQueue(taskId)
            runCatching { ensureService?.invoke() }
            kick(taskId)
        }
        notices.trySend(
            DownloadNotice(
                taskId,
                task.fileName.removeSuffix(".part"),
                "Lien de téléchargement mis à jour — reprise prête",
                ok = true,
            ),
        )
        return true
    }

    override suspend fun refreshTaskLink(taskId: String): Boolean {
        val task = dao.byId(taskId) ?: return false
        jobs[taskId]?.cancelAndJoin()
        val refreshed = tryRefreshTaskLink(task)
            ?: urlExtractor?.invoke(task.url, task.headersMap())?.let { (resolvedUrl, resolvedHeaders) ->
                val headersJson = if (resolvedHeaders.isEmpty()) task.headersJson else org.json.JSONObject(resolvedHeaders).toString()
                dao.updateSourceLink(task.id, resolvedUrl, headersJson)
                dao.byId(task.id)
            }
            ?: return false
        dao.clearScheduleAndQueue(refreshed.id)
        runCatching { ensureService?.invoke() }
        kick(refreshed.id)
        notices.trySend(
            DownloadNotice(
                taskId,
                task.fileName.removeSuffix(".part"),
                "Lien régénéré automatiquement",
                ok = true,
            ),
        )
        return true
    }

    override suspend fun switchTaskSource(
        taskId: String,
        newUrl: String,
        newServer: String,
        newQuality: String,
        newStreamType: String,
        headers: Map<String, String>,
        resumeImmediately: Boolean,
    ): Boolean {
        val clean = newUrl.trim()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            return false
        }
        val task = dao.byId(taskId) ?: return false
        jobs[taskId]?.cancelAndJoin()
        runCatching { partFile(task.fileName).delete() }
        runCatching { dao.resetSegments(taskId) }
        val headersJson = if (headers.isEmpty()) "{}" else org.json.JSONObject(headers).toString()
        dao.updateSourceAndMetadata(
            id = taskId,
            url = clean,
            server = newServer,
            quality = newQuality,
            streamType = newStreamType,
            headersJson = headersJson,
        )
        if (resumeImmediately) {
            dao.clearScheduleAndQueue(taskId)
            runCatching { ensureService?.invoke() }
            kick(taskId)
        }
        notices.trySend(
            DownloadNotice(
                taskId,
                task.fileName.removeSuffix(".part"),
                "Bascule vers $newServer ($newQuality)",
                ok = true,
            ),
        )
        return true
    }

    override suspend fun pauseAllForLowBattery() {
        val active = dao.schedulable()
        if (active.isEmpty()) return
        active.forEach { task ->
            dao.updateStatus(task.id, DownloadStatus.PAUSED.name, "low_battery")
            jobs[task.id]?.cancelAndJoin()
        }
        notices.trySend(
            DownloadNotice(
                active.first().id,
                "${active.size} téléchargement(s) en pause",
                "Batterie faible : pause automatique pour préserver l'appareil.",
                ok = false,
            ),
        )
    }

    override suspend fun resumeLowBatteryTasks() {
        if (!networkAllowed()) return
        val paused = dao.stalled().filter { it.status == DownloadStatus.PAUSED.name && it.error == "low_battery" }
        if (paused.isEmpty()) return
        paused.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        runCatching { ensureService?.invoke() }
        paused.forEach { kick(it.id) }
    }

    override suspend fun runScheduledDue(): Int {
        val due = dao.dueScheduledTasks(System.currentTimeMillis())
        if (due.isEmpty()) return 0
        due.forEach { task ->
            dao.clearScheduleAndQueue(task.id)
        }
        if (networkAllowed()) {
            runCatching { ensureService?.invoke() }
            due.forEach { kick(it.id) }
        } else {
            due.forEach { dao.updateStatus(it.id, DownloadStatus.PAUSED.name, "wifi_wait") }
        }
        return due.size
    }

    override suspend fun cancel(taskId: String, deleteFiles: Boolean) {
        deleteTaskInternal(taskId, deleteFiles)
    }

    override suspend fun deleteTask(taskId: String): Boolean =
        deleteTaskInternal(taskId, deleteFiles = true)

    /**
     * Suppression complète : partiel, marqueur de reprise, fichier
     * publié et sidecars enregistrés. Renvoie false si un fichier
     * publié subsiste (l'espace n'est alors pas libéré).
     */
    private suspend fun deleteTaskInternal(taskId: String, deleteFiles: Boolean): Boolean {
        jobs[taskId]?.cancelAndJoin()
        val task = dao.byId(taskId)
        var allDeleted = true
        if (deleteFiles && task != null) {
            runCatching { partFile(task.fileName).delete() }
            runCatching {
                val markerId = MessageDigest.getInstance("SHA-256")
                    .digest(taskId.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                tempDirProvider().resolve(".tmp/$markerId.hls-plan").delete()
            }
            val sidecars = dev.endlesssea.core.subtitle.decodeSidecars(task.subtitlesJson)
                .map { it.url }
                .filter { it.startsWith("content://") || it.startsWith("file://") }
            (listOf(task.targetUri) + sidecars).distinct().forEach { uri ->
                if (uri.isBlank()) return@forEach
                val deleted = runCatching { uriDeleter?.invoke(uri) }.getOrNull()
                    ?: runCatching {
                        if (uri.startsWith("file://")) {
                            File(java.net.URI(uri)).let { !it.exists() || it.delete() }
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                if (!deleted) allDeleted = false
            }
        }
        dao.delete(taskId)
        clearLiveState(taskId)
        return allDeleted
    }

    /** Called on app boot : restore interrupted tasks (doc 06 §3). */
    override suspend fun recoverQueue() {
        runCatching { runScheduledDue() }
        if (!networkAllowed()) {
            val active = dao.schedulable()
            active.forEach { dao.updateStatus(it.id, DownloadStatus.PAUSED.name, "wifi_wait") }
            return
        }
        runCatching { ensureService?.invoke() }
        // §es-112 : une tâche restée VERIFYING (mort pendant la
        // finalisation) n'est ni schedulable ni stalled : sans ce
        // balayage elle resterait bloquée pour toujours.
        val orphanVerifying = runCatching {
            dao.observeAllOrdered().first()
                .filter { it.status == DownloadStatus.VERIFYING.name }
        }.getOrDefault(emptyList())
        val pending = (dao.schedulable() + orphanVerifying + dao.stalled().filter { canRecover(it) })
            .distinctBy { it.id }
            .filter { !jobs.containsKey(it.id) }
        pending.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        pending.forEach { kick(it.id) }
        // §nettoyage (conversation 10) : les.part sans tâche associée (annulation
        // interrompue, changement de nom…) restaient à vie dans.tmp.
        runCatching { purgeOrphanParts() }
    }

    suspend fun resumeNetworkWaitingTasks() {
        if (!networkAllowed()) return
        val waiting = dao.stalled().filter {
            it.status == DownloadStatus.PAUSED.name && it.error == "wifi_wait"
        }
        if (waiting.isEmpty()) return
        waiting.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        runCatching { ensureService?.invoke() }
        waiting.forEach { kick(it.id) }
    }

    override suspend fun resumeConstrainedTasks() {
        runCatching { runScheduledDue() }
        if (!networkAllowed()) return
        val waiting = dao.stalled().filter {
            it.status == DownloadStatus.PAUSED.name &&
                it.error in setOf(
                    "wifi_wait", "low_battery", "charging_wait", "storage_wait",
                    "quota_wait", "off_peak_wait",
                ) && it.scheduledAtEpochMs == null
        }
        if (waiting.isEmpty()) return
        waiting.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        runCatching { ensureService?.invoke() }
        waiting.forEach { kick(it.id) }
    }

    private fun canRecover(task: DownloadTaskEntity): Boolean =
        recoverableAfterProcessDeath(task.toQueueTask(), System.currentTimeMillis(), linkRefresher != null)

    private suspend fun onTaskCancelled(taskId: String) {
        val err = dao.byId(taskId)?.error
        when (err) {
            "user" -> dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "user")
            "low_battery" -> dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "low_battery")
            "off_peak_wait" -> dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "off_peak_wait")
            else -> dao.updateStatus(taskId, DownloadStatus.QUEUED.name, "interrupted")
        }
    }

    private suspend fun onTaskFailed(taskId: String, name: String, error: Exception) {
        val sentinel = error.message
        if (sentinel in CONSTRAINT_SENTINELS) {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, sentinel)
            notices.trySend(DownloadNotice(taskId, name, networkBlockedReason(), ok = false))
            return
        }
        // §tranche15 : classification unique (StallAndRetryPolicy) —
        // avant, presque toute IOException, HTTP 500/429 compris,
        // repartait en file sans borne de tentatives par verdict.
        val verdict = if (error is SegmentEngine.IntegrityError) {
            RetryVerdict.PERMANENT
        } else {
            StallAndRetryPolicy.classify(error.message)
        }
        if (verdict == RetryVerdict.RETRY || verdict == RetryVerdict.UNKNOWN) {
            dao.updateStatus(taskId, DownloadStatus.QUEUED.name, "interrupted")
            throw error
        }
        dao.updateStatus(taskId, DownloadStatus.FAILED.name, error.message)
        clearLiveState(taskId)
        notices.trySend(DownloadNotice(taskId, name, "Téléchargement interrompu : ${error.message}", ok = false))
    }

    private fun isTransient(error: Throwable): Boolean {
        if (error is SegmentEngine.IntegrityError) return false
        val verdict = StallAndRetryPolicy.classify(error.message)
        return verdict == RetryVerdict.RETRY || verdict == RetryVerdict.UNKNOWN
    }

    /** Supprime les fichiers temporaires qu'aucune tâche n'utilise plus. */
    suspend fun purgeOrphanParts(deleteFiles: Boolean = true): Int =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val tmp = tempDirProvider().resolve(".tmp")
            val files = tmp.listFiles()?.filter { it.isFile && it.name.endsWith(".part") } ?: return@withContext 0
            // §tranche15 : tout .part d'une tâche existante est gardé,
            // échecs reprenables compris (activeFileNames les ignorait
            // et la purge au redémarrage détruisait la reprise).
            val known = runCatching { dao.observeAllOrdered().first() }
                .getOrDefault(emptyList())
                .map { "${it.fileName.removeSuffix(".part")}.part" }.toSet()
            var removed = 0
            files.forEach { file ->
                if (file.name !in known) {
                    if (deleteFiles && file.delete()) removed++
                }
            }
            removed
        }

    override suspend fun reorder(taskId: String, up: Boolean) {
        // §es-112 : échange avec le voisin en attente (avant : saut en
        // tête/queue de file, qui ne correspondait pas au libellé).
        val waiting = waitingQueue()
        val index = waiting.indexOfFirst { it.id == taskId }
        if (index < 0) return
        moveInQueue(taskId, if (up) index - 1 else index + 1)
    }

    override suspend fun moveInQueue(taskId: String, targetIndex: Int) {
        val waiting = waitingQueue()
        val priorities = reorderPriorities(waiting.map { it.id }, taskId, targetIndex)
        // Priorités denses persistées : l'ordre survit à la mort du
        // processus et nextToStart le respecte au prochain créneau.
        priorities.forEach { (id, priority) -> dao.setPriority(id, priority) }
    }

    /** Tâches en attente d'un créneau, dans l'ordre de la file. */
    private suspend fun waitingQueue(): List<DownloadTaskEntity> {
        val now = System.currentTimeMillis()
        return dao.schedulable().filter { it.id !in slotHolders }
            .sortedWith(
                compareByDescending<DownloadTaskEntity> {
                    agedPriority(it.toQueueTask(), now)
                }.thenBy { it.createdAt },
            )
    }

    override suspend fun pauseMany(taskIds: Collection<String>) {
        taskIds.forEach { pause(it) }
    }

    override suspend fun pauseAllActive() {
        pauseMany(dao.schedulable().map { it.id })
    }

    override suspend fun resumeAllPaused() {
        val paused = dao.stalled().filter {
            it.status == DownloadStatus.PAUSED.name && it.scheduledAtEpochMs == null
        }
        resumeMany(paused.map { it.id })
    }

    override suspend fun resumeMany(taskIds: Collection<String>) {
        val resumable = taskIds.filter { id ->
            dao.byId(id)?.status != DownloadStatus.COMPLETED.name
        }
        resumable.forEach { dao.clearScheduleAndQueue(it) }
        runCatching { ensureService?.invoke() }
        resumable.forEach { kick(it) }
    }

    // ------------------------------------------------------------ scheduling

    private fun kick(taskId: String) {
        if (jobs.containsKey(taskId)) return
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            // §tranche15 : l'hôte est relu après l'attente de créneau
            // (un lien régénéré peut pointer ailleurs) et à chaque
            // tentative, pour une comptabilité AIMD juste.
            var host = hostOf(dao.byId(taskId)?.url)
            var slotHost = host
            try {
                slotHost = acquireSlot(taskId)
                host = slotHost
                try {
                    var attempt = 0
                    while (true) {
                        try {
                            runTask(taskId)
                            noteHostSuccess(host)
                            break
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val verdict = StallAndRetryPolicy.classify(e.message)
                            // Seuls les échecs d'hôte resserrent l'AIMD :
                            // un disque plein n'est pas la faute du CDN.
                            if (verdict == RetryVerdict.RETRY ||
                                verdict == RetryVerdict.REFRESH_LINK
                            ) {
                                noteHostFailure(host)
                            }
                            val task = dao.byId(taskId)
                            val maxAttempts = StallAndRetryPolicy.maxTaskAttempts(verdict)
                            if (task?.status != DownloadStatus.QUEUED.name ||
                                attempt >= maxAttempts
                            ) {
                                if (task?.status == DownloadStatus.QUEUED.name) {
                                    dao.updateStatus(
                                        taskId, DownloadStatus.FAILED.name, e.message,
                                    )
                                    clearLiveState(taskId)
                                }
                                break
                            }
                            attempt++
                            host = hostOf(dao.byId(taskId)?.url)
                            kotlinx.coroutines.delay(
                                StallAndRetryPolicy.segmentBackoffMs(attempt - 1) * 2,
                            )
                        }
                    }
                } finally {
                    releaseSlot(taskId, slotHost)
                }
            } finally {
                // §service : la tâche quitte la file — le service au premier plan
                // s'arrêtera une fois la dernière terminée.
                jobs.remove(taskId)
                _runningCount.value = jobs.size
            }
        }
        if (jobs.putIfAbsent(taskId, job) != null) {
            job.cancel()
            return
        }
        runCatching { ensureService?.invoke() }
        job.start()
        _runningCount.value = jobs.size
    }

    private fun shouldRefreshExpiredLink(error: Throwable): Boolean {
        if (linkRefresher == null) return false
        val msg = (error.message ?: "").lowercase()
        return Regex("\\b(401|403|404|410)\\b").containsMatchIn(msg) ||
            msg.contains("expiré") ||
            msg.contains("page de site") ||
            msg.contains("du texte") ||
            msg.contains("ont changé")
    }

    private suspend fun tryRefreshTaskLink(task: DownloadTaskEntity): DownloadTaskEntity? {
        val refresher = linkRefresher ?: return null
        val refreshed = runCatching { refresher(task) }.getOrNull() ?: return null
        val (newUrl, newHeaders) = refreshed
        if (newUrl.isBlank()) return null
        val headersJson = if (newHeaders.isEmpty()) "{}" else org.json.JSONObject(newHeaders).toString()
        dao.updateSourceLink(task.id, newUrl, headersJson)
        return dao.byId(task.id) ?: task.copy(url = newUrl, headersJson = headersJson, etag = null, error = null)
    }

    private suspend fun runTask(
        taskId: String,
        linkAlreadyRefreshed: Boolean = false,
        extractorTried: Boolean = false,
        browserRetryTried: Boolean = false,
        hlsFreshRetry: Boolean = false,
    ) {
        val task = dao.byId(taskId) ?: return
        val scheduledAt = task.scheduledAtEpochMs
        if (scheduledAt != null && scheduledAt > System.currentTimeMillis()) {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "off_peak_wait")
            return
        }
        // §es-112 : statut changé pendant l'attente en file (pause
        // utilisateur, échec, fin) — ne jamais télécharger quand même.
        if (task.status == DownloadStatus.PAUSED.name ||
            task.status == DownloadStatus.FAILED.name ||
            task.status == DownloadStatus.COMPLETED.name
        ) return
        if (!networkAllowed()) {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, blockedReasonSentinel())
            notices.trySend(DownloadNotice(taskId, task.fileName, networkBlockedReason(), ok = false))
            return
        }
        val preEstimate = task.totalBytes.takeIf { it > 0 }
            ?: SmartDownloadPolicy.estimateBytesForQuality(task.quality)
        if (!admissionAllows(task, preEstimate)) return
        var workingTask = task
        var didExtract = extractorTried
        // Résolution préalable des liens d'embed/lecteur via les extracteurs des extensions.
        val initialKind = dev.endlesssea.core.download.downloadSourceKind(workingTask.streamType, workingTask.url)
        if (initialKind == dev.endlesssea.core.download.DownloadSourceKind.EMBED && !didExtract) {
            didExtract = true
            val resolved = runCatching { urlExtractor?.invoke(workingTask.url, workingTask.headersMap()) }.getOrNull()
            if (resolved != null && resolved.first.isNotBlank() && resolved.first != workingTask.url) {
                val headersJson = if (resolved.second.isEmpty()) workingTask.headersJson
                else org.json.JSONObject(workingTask.headersMap() + resolved.second).toString()
                dao.updateSourceLink(taskId, resolved.first, headersJson)
                workingTask = dao.byId(taskId) ?: workingTask.copy(url = resolved.first, headersJson = headersJson)
            }
        }
        // Aiguillage par type de source (un m3u8/dash mal renseigné est détecté aussi)
        val kind = dev.endlesssea.core.download.downloadSourceKind(workingTask.streamType, workingTask.url)
        val isHls = kind == dev.endlesssea.core.download.DownloadSourceKind.HLS
        val isDash = kind == dev.endlesssea.core.download.DownloadSourceKind.DASH
        if (isDash) {
            runDashTask(taskId, workingTask, linkAlreadyRefreshed)
            return
        }
        if (isHls) {
            runHlsTask(taskId, workingTask, linkAlreadyRefreshed, hlsFreshRetry)
            return
        }
        try {
            dao.updateStatus(taskId, DownloadStatus.PROBING.name)
            val probe = engine.probe(workingTask.url, workingTask.headersMap())
            val probedUrl = probe.url.takeIf { it.isNotBlank() } ?: workingTask.url
            val probedKind = when (probe.detectedStreamType) {
                "HLS" -> dev.endlesssea.core.download.DownloadSourceKind.HLS
                "DASH" -> dev.endlesssea.core.download.DownloadSourceKind.DASH
                else -> dev.endlesssea.core.download.downloadSourceKind(workingTask.streamType, probedUrl)
            }
            if (probedKind == dev.endlesssea.core.download.DownloadSourceKind.HLS ||
                probedKind == dev.endlesssea.core.download.DownloadSourceKind.DASH) {
                val updated = workingTask.copy(url = probedUrl, streamType = probedKind.name)
                dao.upsert(updated)
                if (probedKind == dev.endlesssea.core.download.DownloadSourceKind.DASH) {
                    runDashTask(taskId, updated, linkAlreadyRefreshed)
                } else {
                    runHlsTask(taskId, updated, linkAlreadyRefreshed, hlsFreshRetry)
                }
                return
            }

            val expected = if (probe.contentLength > 0) probe.contentLength else workingTask.totalBytes
            if (!admissionAllows(workingTask, expected)) return
            workingTask = workingTask.copy(url = probedUrl, totalBytes = expected, etag = probe.etag)
            dao.upsert(workingTask)

            // §espace-disque (conversation 10) : un téléchargement qui ne tient pas
            // échoue AVANT de saturer la mémoire de stockage (et proprement).
            val free = runCatching { freeSpaceProvider?.invoke() ?: -1L }.getOrDefault(-1L)
            if (expected > 0 && free > 0 && expected + DISK_MARGIN_BYTES > free) {
                val manque = (expected + DISK_MARGIN_BYTES - free) / (1024 * 1024)
                throw SegmentEngine.SourceError(
                    "Espace insuffisant : il manque environ $manque Mo sur l'appareil " +
                        "(fichier de ${expected / (1024 * 1024)} Mo).",
                )
            }

            val parts = tempDirProvider().resolve(".tmp").apply {
                mkdirs()
                // Les partiels ne doivent pas être indexés par la galerie.
                runCatching { resolve(".nomedia").takeIf { !it.exists() }?.createNewFile() }
            }
            val part = File(parts, "${workingTask.fileName}.part")

            var table = dao.segments(taskId)
            // §lien-expiré : après régénération, la source peut servir un
            // autre encodage (taille différente). Reprendre l'ancienne
            // table corromprait le fichier ; on repart proprement.
            if (table.isNotEmpty() &&
                !segmentTableMatchesProbe(table.maxOf { it.endByte } + 1, expected)
            ) {
                dao.resetSegments(taskId)
                runCatching { partFile(workingTask.fileName).delete() }
                table = emptyList()
            }
            if (table.isEmpty()) {
                table = engine.plan(expected, probe.acceptRanges, parallelism().parts).map {
                    DownloadSegmentEntity(taskId, it.idx, it.start, it.end)
                }.also { dao.upsertSegments(it) }
            }

            if (table.isEmpty()) {
                streamUnknownLength(taskId, workingTask, probedUrl, workingTask.headersMap(), part)
            } else {
                val claimed = claimedDownloadEnd(table.map { it.startByte }, table.map { it.downloadedBytes })
                if (!directPartCanResume(part.isFile, part.length(), claimed)) {
                    dao.resetSegments(taskId)
                    if (part.exists()) part.delete()
                    table = table.map { it.copy(downloadedBytes = 0, done = false) }
                }
                val progressLock = Any()
                val liveSegmentBytes = LongArray(table.size) { idx -> table[idx].downloadedBytes }
                val liveSegmentDone = BooleanArray(table.size) { idx -> table[idx].done }
                var totalDownloaded = liveSegmentBytes.sum()
                var speedWindowBytes = 0L
                var speedWindowStart = System.currentTimeMillis()

                dao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)
                try {
                    engine.download(
                        url = probedUrl,
                        headers = workingTask.headersMap(),
                        segments = table.map { SegmentEngine.Segment(it.idx, it.startByte, it.endByte, it.downloadedBytes) },
                        target = part,
                        sharedThrottle = globalThrottle,
                        hostGate = hostGate,
                        hostCapProvider = { hostConnectionCap(hostOf(probedUrl)) },
                        onHostRateLimited = { h -> noteHostRateLimited(h) },
                        etag = workingTask.etag,
                        isBatterySaver = isBatterySaverActive,
                    ) { seg ->
                        if (!networkAllowed()) {
                            throw java.io.IOException(blockedReasonSentinel())
                        }
                        // Checkpoint attendu et ordonné : un ancien
                        // checkpoint ne peut plus écraser un récent.
                        dao.checkpoint(taskId, seg.idx, seg.downloaded, seg.done)
                        val progressSnapshot = synchronized(progressLock) {
                            val prev = liveSegmentBytes.getOrNull(seg.idx) ?: 0L
                            val delta = (seg.downloaded - prev).coerceAtLeast(0L)
                            if (seg.idx in liveSegmentBytes.indices) {
                                liveSegmentBytes[seg.idx] = seg.downloaded
                                liveSegmentDone[seg.idx] = seg.done
                            }
                            totalDownloaded += delta
                            speedWindowBytes += delta
                            val now = System.currentTimeMillis()
                            var elapsed = now - speedWindowStart
                            if (elapsed > 6_000L) {
                                speedWindowStart = now - 2_000L
                                speedWindowBytes /= 2L
                                elapsed = now - speedWindowStart
                            }
                            if (elapsed > 0L) {
                                val speed = speedWindowBytes * 1_000L / elapsed
                                val remaining = (expected - totalDownloaded).coerceAtLeast(0L)
                                DownloadProgress(
                                    taskId,
                                    DownloadStatus.DOWNLOADING,
                                    expected,
                                    totalDownloaded.coerceAtMost(expected),
                                    speed,
                                    etaSeconds = if (speed > 0 && remaining > 0) remaining / speed else -1,
                                    completedSegments = liveSegmentDone.count { it },
                                    totalSegments = table.size,
                                )
                            } else null
                        }
                        progressSnapshot?.let(::publishProgress)
                    }
                } catch (rangeErr: Exception) {
                    if (rangeErr is kotlinx.coroutines.CancellationException) throw rangeErr
                    if (!isRangeRejectionError(rangeErr)) throw rangeErr
                    // Repli automatique : certains CDN refusent les requêtes Range en cours de route -> flux séquentiel complet.
                    dao.resetSegments(taskId)
                    if (part.exists()) part.delete()
                    streamUnknownLength(taskId, workingTask, probedUrl, workingTask.headersMap(), part)
                }
            }

            dao.updateStatus(taskId, DownloadStatus.VERIFYING.name)
            val finalName = task.fileName.removeSuffix(".part")
            val finalFile = part.parentFile?.resolve(finalName) ?: File(finalName)
            moveOrCopyFile(part, finalFile)
            val suspiciousReason = inspectSuspiciousDownloadedFile(finalFile, finalName)
            if (suspiciousReason != null) {
                val ko = finalFile.length() / 1024
                finalFile.delete()
                dev.endlesssea.core.diag.EsLog.e(
                    "Download", "36KB guard",
                    "Fichier suspect refusé: $finalName ($ko Ko) — $suspiciousReason",
                )
                onServerOutcome?.invoke(workingTask.server, false)
                dao.updateStatus(taskId, DownloadStatus.FAILED.name, suspiciousReason)
                notices.trySend(DownloadNotice(taskId, finalName, "Fichier suspect refusé", ok = false))
                return
            }
            // §integrite (conversation 10) : empreinte SHA-256 du fichier final,
            // conservée pour permettre une vérification ultérieure.
            val hash = runCatching { sha256(finalFile) }.getOrNull()
            if (hash != null) dao.setHash(taskId, hash)
            publishFinal(taskId, task, finalFile)
            val sidecarFailures = downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            if (sidecarFailures > 0) {
                notices.trySend(
                    DownloadNotice(
                        taskId, finalName,
                        "$sidecarFailures sous-titre(s) non récupéré(s)",
                        ok = false,
                    ),
                )
            }
            onServerOutcome?.invoke(workingTask.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
            clearLiveState(taskId)
            notices.trySend(DownloadNotice(taskId, finalName, "Téléchargement terminé", ok = true))
        } catch (e: kotlinx.coroutines.CancellationException) {
            onTaskCancelled(taskId)
            throw e
        } catch (e: SegmentEngine.IntegrityError) {
            onServerOutcome?.invoke(workingTask.server, false)
            dao.updateStatus(taskId, DownloadStatus.FAILED.name, "integrity:${e.message}")
            notices.trySend(DownloadNotice(taskId, task.fileName, "Fichier corrompu — vérification échouée", ok = false))
        } catch (e: Exception) {
            if (!browserRetryTried && isAntiBotOrForbidden(e)) {
                val boosted = augmentBrowserHeaders(workingTask.url, workingTask.headersMap())
                if (boosted != workingTask.headersMap()) {
                    dao.updateSourceLink(taskId, workingTask.url, org.json.JSONObject(boosted).toString())
                    runTask(taskId, linkAlreadyRefreshed, didExtract, browserRetryTried = true, hlsFreshRetry = hlsFreshRetry)
                    return
                }
            }
            if (!didExtract && urlExtractor != null && shouldExtractStreamFallback(e)) {
                val extracted = runCatching { urlExtractor?.invoke(workingTask.url, workingTask.headersMap()) }.getOrNull()
                if (extracted != null && extracted.first.isNotBlank() && extracted.first != workingTask.url) {
                    val merged = workingTask.headersMap() + extracted.second
                    dao.resetSegments(taskId)
                    dao.updateSourceLink(taskId, extracted.first, org.json.JSONObject(merged).toString())
                    runTask(taskId, linkAlreadyRefreshed, extractorTried = true, browserRetryTried = browserRetryTried, hlsFreshRetry = hlsFreshRetry)
                    return
                }
            }
            if (!linkAlreadyRefreshed && shouldRefreshExpiredLink(e)) {
                val refreshed = tryRefreshTaskLink(task)
                if (refreshed != null) {
                    runTask(taskId, linkAlreadyRefreshed = true, extractorTried = false, browserRetryTried = false, hlsFreshRetry = false)
                    return
                }
            }
            onServerOutcome?.invoke(workingTask.server, false)
            dev.endlesssea.core.diag.EsLog.e("Download", "runTask", "Échec de ${task.fileName}", e.message ?: e.javaClass.simpleName)
            onTaskFailed(taskId, task.fileName, e)
        }
    }

    private suspend fun streamUnknownLength(
        taskId: String,
        workingTask: DownloadTaskEntity,
        url: String,
        headers: Map<String, String>,
        part: File,
    ) {
        dao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)
        var speedWindowBytes = 0L
        var prevBytes = 0L
        var speedWindowStart = System.currentTimeMillis()
        val downloaded = engine.downloadUnknownLength(
            url = url,
            headers = headers,
            target = part,
            sharedThrottle = globalThrottle,
            hostGate = hostGate,
            hostCapProvider = { hostConnectionCap(hostOf(url)) },
            isBatterySaver = isBatterySaverActive,
        ) { totalSoFar ->
            if (!networkAllowed()) throw java.io.IOException(blockedReasonSentinel())
            val delta = (totalSoFar - prevBytes).coerceAtLeast(0L)
            prevBytes = totalSoFar
            speedWindowBytes += delta
            val now = System.currentTimeMillis()
            var elapsed = now - speedWindowStart
            if (elapsed > 6_000L) {
                speedWindowStart = now - 2_000L
                speedWindowBytes /= 2L
                elapsed = now - speedWindowStart
            }
            val speed = if (elapsed > 0L) speedWindowBytes * 1_000L / elapsed else 0L
            publishProgress(
                DownloadProgress(
                    taskId = taskId,
                    status = DownloadStatus.DOWNLOADING,
                    totalBytes = 0L,
                    downloadedBytes = totalSoFar,
                    speedBytesPerSec = speed,
                    etaSeconds = -1L,
                ),
            )
        }
        dao.upsert((dao.byId(taskId) ?: workingTask).copy(totalBytes = downloaded, updatedAt = System.currentTimeMillis()))
    }

    /** Chemin flux HLS : segments récupérés un par un avec reprise par index (diag « 36 Ko »). */
    private suspend fun runHlsTask(
        taskId: String,
        task: DownloadTaskEntity,
        linkAlreadyRefreshed: Boolean = false,
        hlsFreshRetry: Boolean = false,
    ) {
        val partsDir = tempDirProvider().resolve(".tmp").apply { mkdirs() }
        val part = File(partsDir, "${task.fileName}.part")
        val markerId = java.security.MessageDigest.getInstance("SHA-256").digest(taskId.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val marker = File(partsDir, "$markerId.hls-plan")
        try {
            dao.updateStatus(taskId, DownloadStatus.PROBING.name)
            val requestedHeight = dev.endlesssea.extensions.api.model.Quality.entries
                .firstOrNull { it.name == task.quality || it.label == task.quality }?.pixels ?: 0
            val plan = hlsEngine.resolve(task.url, task.headersMap(), requestedHeight)
            if (!plan.endList) {
                throw SegmentEngine.SourceError(
                    "Flux HLS en direct sans fin déclarée : téléchargement refusé " +
                        "(un instantané tronqué ne doit pas passer pour un épisode complet)",
                )
            }
            val hlsEstimate = plan.estimatedBytes.takeIf { it > 0 }
                ?: SmartDownloadPolicy.estimateBytesForQuality(task.quality)
            if (!admissionAllows(task, hlsEstimate)) return
            val existing = dao.segments(taskId)
            val done = existing.filter { it.done }.sortedBy { it.idx }
            try {
                if (existing.isNotEmpty() && (existing.map { it.idx } != plan.segments.map { it.idx } || done.map { it.idx } != (0 until done.size).toList())) {
                    throw java.io.IOException("Les segments HLS ont changé. Annule cette tâche et relance le téléchargement.")
                }
                dev.endlesssea.downloader.hls.prepareHlsResume(part, marker, hlsEngine.fingerprint(plan), done.lastOrNull()?.downloadedBytes)
            } catch (resumeErr: java.io.IOException) {
                if (!hlsFreshRetry) {
                    dao.resetSegments(taskId)
                    if (part.exists()) part.delete()
                    if (marker.exists()) marker.delete()
                    runHlsTask(taskId, task, linkAlreadyRefreshed, hlsFreshRetry = true)
                    return
                }
                throw resumeErr
            }
            if (existing.isEmpty()) dao.upsertSegments(plan.segments.map { DownloadSegmentEntity(taskId, it.idx, 0, 0) })
            val fromIdx = done.size
            dao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)
            var doneCount = done.size
            val totalCount = plan.segments.size
            val pace = SegmentPace(doneCount, part.length())
            publishProgress(
                DownloadProgress(
                    taskId, DownloadStatus.DOWNLOADING,
                    0, part.length(), 0, -1,
                    completedSegments = doneCount, totalSegments = totalCount,
                ),
            )
            val bytes = hlsEngine.download(
                plan, task.headersMap(), part, fromIdx,
                sharedThrottle = globalThrottle,
                hostGate = hostGate,
                hostCapProvider = { hostConnectionCap(hostOf(task.url)) },
                onHostRateLimited = { h -> noteHostRateLimited(h) },
                parallelism = if (isBatterySaverActive()) 1 else parallelism().parts,
            ) { idx ->
                if (!networkAllowed()) throw java.io.IOException(blockedReasonSentinel())
                val curBytes = part.length()
                dao.checkpoint(taskId, idx, curBytes, true)
                doneCount++
                publishProgress(
                    DownloadProgress(
                        taskId, DownloadStatus.DOWNLOADING,
                        plan.estimatedBytes, curBytes, pace.speedBytesPerSec(curBytes),
                        etaSeconds = pace.eta(doneCount, totalCount),
                        completedSegments = doneCount, totalSegments = totalCount,
                    ),
                )
            }
            dao.updateStatus(taskId, DownloadStatus.VERIFYING.name)
            val finalName = task.fileName.removeSuffix(".part")
            val finalFile = part.parentFile?.resolve(finalName) ?: File(finalName)
            moveOrCopyFile(part, finalFile)
            if (!finalFile.isFile || finalFile.length() <= 0L) {
                throw SegmentEngine.SourceError("Fichier HLS assemblé vide (0 octet)")
            }
            val hash = runCatching { sha256(finalFile) }.getOrNull()
            dao.upsert(
                task.copy(
                    totalBytes = bytes,
                    sha256 = hash,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            publishFinal(taskId, dao.byId(taskId) ?: task, finalFile)
            val sidecarFailures = downloadHlsSubtitles(task, hlsEngine) +
                downloadHlsAudio(task, hlsEngine) +
                downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            if (sidecarFailures > 0) {
                notices.trySend(
                    DownloadNotice(
                        taskId, finalName,
                        "$sidecarFailures piste(s) annexe(s) non récupérée(s)",
                        ok = false,
                    ),
                )
            }
            onServerOutcome?.invoke(task.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
            clearLiveState(taskId)
            marker.delete()
            notices.trySend(
                DownloadNotice(taskId, finalName, "Téléchargement terminé ($totalCount segments)", ok = true),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            onTaskCancelled(taskId)
            throw e
        } catch (e: Exception) {
            if (!linkAlreadyRefreshed && shouldRefreshExpiredLink(e)) {
                val refreshed = tryRefreshTaskLink(task)
                if (refreshed != null) {
                    runTask(taskId, linkAlreadyRefreshed = true)
                    return
                }
            }
            onServerOutcome?.invoke(task.server, false)
            dev.endlesssea.core.diag.EsLog.e("Download", "HlsEngine", "Échec HLS de ${task.fileName}", e.message ?: e.javaClass.simpleName)
            onTaskFailed(taskId, task.fileName, e)
        }
    }

    /** Static DASH : one video file, optional separate audio, text sidecars. DRM and live manifests fail clearly. */
    private suspend fun runDashTask(taskId: String, task: DownloadTaskEntity, linkAlreadyRefreshed: Boolean = false) {
        try {
            dao.updateStatus(taskId, DownloadStatus.PROBING.name)
            val requestedHeight = Regex("(\\d{3,4})").find(task.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val plan = dashEngine.resolve(task.url, task.headersMap(), requestedHeight)
            val dashEstimate = plan.video.estimatedBytes.takeIf { it > 0 }
                ?: SmartDownloadPolicy.estimateBytesForQuality(task.quality)
            if (!admissionAllows(task, dashEstimate)) return
            val partsDir = tempDirProvider().resolve(".tmp").apply { mkdirs() }
            val part = File(partsDir, "${task.fileName}.part")
            val existing = dao.segments(taskId)
            if (existing.isNotEmpty() && existing.size != plan.video.segments.size) {
                dao.resetSegments(taskId)
                if (part.exists()) part.delete()
            }
            val currentExisting = dao.segments(taskId)
            if (currentExisting.isEmpty()) dao.upsertSegments(plan.video.segments.map { DownloadSegmentEntity(taskId, it.idx, 0, 0) })
            var fromIdx = currentExisting.count { it.done }
            val checkpoint = currentExisting.filter { it.done }.maxOfOrNull { it.downloadedBytes } ?: 0L
            if (fromIdx > 0 && (checkpoint <= 0L || !part.isFile || part.length() < checkpoint)) {
                dao.resetSegments(taskId)
                if (part.exists()) part.delete()
                fromIdx = 0
            } else if (fromIdx > 0 && part.length() > checkpoint) {
                java.io.RandomAccessFile(part, "rw").use { it.setLength(checkpoint) }
            }
            dao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)
            var doneCount = fromIdx
            val totalCount = plan.video.segments.size
            val pace = SegmentPace(doneCount, part.length())
            dashEngine.download(
                plan.video, task.headersMap(), part, fromIdx,
                sharedThrottle = globalThrottle,
                hostGate = hostGate,
                hostCapProvider = { hostConnectionCap(hostOf(task.url)) },
                onHostRateLimited = { h -> noteHostRateLimited(h) },
                parallelism = if (isBatterySaverActive()) 1 else parallelism().parts,
            ) { idx ->
                if (!networkAllowed()) throw java.io.IOException(blockedReasonSentinel())
                val curBytes = part.length()
                dao.checkpoint(taskId, idx, curBytes, true)
                doneCount++
                publishProgress(
                    DownloadProgress(
                        taskId, DownloadStatus.DOWNLOADING,
                        plan.video.estimatedBytes, curBytes,
                        pace.speedBytesPerSec(curBytes),
                        etaSeconds = pace.eta(doneCount, totalCount),
                        completedSegments = doneCount, totalSegments = totalCount,
                    ),
                )
            }
            dao.updateStatus(taskId, DownloadStatus.VERIFYING.name)
            val finalName = task.fileName.removeSuffix(".part")
            val finalFile = part.parentFile?.resolve(finalName) ?: File(finalName)
            moveOrCopyFile(part, finalFile)
            if (!finalFile.isFile || finalFile.length() <= 0L) {
                throw SegmentEngine.SourceError("Fichier DASH assemblé vide (0 octet)")
            }
            // Remux MP4 avec toutes les langues audio DASH disponibles. Avant,
            // une seule piste était intégrée et un fichier multi-audio devenait
            // plusieurs sidecars que le lecteur ne sélectionnait pas toujours.
            var mergedAudio = false
            val downloadableAudios = plan.audios.ifEmpty { listOfNotNull(plan.audio) }
                .sortedByDescending { it.bandwidth }
                .distinctBy { it.language ?: it.segments.firstOrNull()?.url }
                .take(MAX_MUXED_AUDIO_TRACKS)
            if (downloadableAudios.isNotEmpty() &&
                Mp4Remux.canRemux(finalFile, downloadableAudios.map { File("x.m4a") })
            ) {
                val audioTemps = mutableListOf<File>()
                runCatching {
                    downloadableAudios.forEachIndexed { index, audio ->
                        val role = "audio-remux-" + (audio.language ?: "und") + "-${index + 1}"
                        val audioTemp = File(partsDir, sidecarName(finalName, role, "m4a"))
                        dashEngine.download(
                            audio, task.headersMap(), audioTemp, 0,
                            sharedThrottle = globalThrottle, hostGate = hostGate,
                            hostCapProvider = { hostConnectionCap(hostOf(task.url)) },
                            parallelism = if (isBatterySaverActive()) 1 else parallelism().parts,
                        ) {}
                        audioTemps += audioTemp
                    }
                    val merged = File(partsDir, "$finalName.multi-audio.mp4")
                    if (Mp4Remux.remux(finalFile, audioTemps, merged)) {
                        moveOrCopyFile(merged, finalFile)
                        mergedAudio = true
                    }
                }.onFailure {
                    dev.endlesssea.core.diag.EsLog.e(
                        "Download", "DashMultiAudio", "Remux multi-audio impossible",
                        it.message ?: it.javaClass.simpleName,
                    )
                }
                audioTemps.forEach { it.delete() }
            }
            val hash = runCatching { sha256(finalFile) }.getOrNull()
            dao.upsert(task.copy(totalBytes = finalFile.length(), sha256 = hash, updatedAt = System.currentTimeMillis()))
            publishFinal(taskId, dao.byId(taskId) ?: task, finalFile)
            var sidecarFailures = 0
            (if (mergedAudio) emptyList()
            else plan.audios.ifEmpty { listOfNotNull(plan.audio) })
                .sortedByDescending { it.bandwidth }.take(MAX_MUXED_AUDIO_TRACKS)
                .forEach { audio ->
                    runCatching {
                        val role = "audio-" + (audio.language ?: "und")
                        val audioFile = File(partsDir, sidecarName(finalName, role, "m4a"))
                        dashEngine.download(
                            audio, task.headersMap(), audioFile, 0,
                            sharedThrottle = globalThrottle, hostGate = hostGate,
                            hostCapProvider = { hostConnectionCap(hostOf(task.url)) },
                            parallelism = if (isBatterySaverActive()) 1
                            else parallelism().parts,
                        ) {}
                        publishExtra(
                            task, audioFile, audioFile.name,
                            lang = audio.language ?: "und", format = "AUDIO",
                        ) ?: error("Audio non publié")
                    }.onFailure { sidecarFailures++ }
                }
            plan.subtitles.take(10).forEach { text ->
                runCatching {
                    val ext = if (text.mime.contains("ttml")) "ttml" else "vtt"
                    val file = File(partsDir, sidecarName(finalName, text.language ?: "sub", ext))
                    dashEngine.download(
                        text, task.headersMap(), file, 0,
                        sharedThrottle = globalThrottle, hostGate = hostGate,
                        hostCapProvider = { hostConnectionCap(hostOf(task.url)) },
                        parallelism = if (isBatterySaverActive()) 1
                        else parallelism().parts,
                    ) {}
                    publishExtra(task, file, file.name, lang = text.language ?: "und")
                        ?: error("Sous-titre non publié")
                }.onFailure { sidecarFailures++ }
            }
            sidecarFailures += downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            if (sidecarFailures > 0) {
                notices.trySend(
                    DownloadNotice(
                        taskId, finalName,
                        "$sidecarFailures piste(s) annexe(s) non récupérée(s)",
                        ok = false,
                    ),
                )
            }
            onServerOutcome?.invoke(task.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
            clearLiveState(taskId)
            notices.trySend(DownloadNotice(taskId, finalName, "Téléchargement DASH terminé", ok = true))
        } catch (e: kotlinx.coroutines.CancellationException) {
            onTaskCancelled(taskId)
            throw e
        } catch (e: Exception) {
            if (!linkAlreadyRefreshed && shouldRefreshExpiredLink(e)) {
                val refreshed = tryRefreshTaskLink(task)
                if (refreshed != null) {
                    runTask(taskId, linkAlreadyRefreshed = true)
                    return
                }
            }
            onServerOutcome?.invoke(task.server, false)
            dev.endlesssea.core.diag.EsLog.e("Download", "DashEngine", "Échec DASH de ${task.fileName}", e.message ?: e.javaClass.simpleName)
            onTaskFailed(taskId, task.fileName, e)
        }
    }

    /**
     * Déplace le fichier vers le stockage public et met l'URI à jour en base —
     * sans ça, la vidéo restait dans le dossier privé de l'app et ne se lisait
     * pas (bug « les vidéos téléchargées ne marchent pas »).
     */
    /**
     * §es-112 : un créneau ne s'obtient que si la file déclarative
     * désigne cette tâche parmi les prochaines à démarrer — priorité
     * persistée et plafond par hôte respectés, une tâche bloquée par
     * son hôte ne bloque pas les autres. Avant, chaque tâche en
     * attente se réveillait au polling et le premier arrivé gagnait :
     * réordonner la file ne changeait rien.
     */
    /** Renvoie l'hôte comptabilisé (relu au moment de l'obtention). */
    private suspend fun acquireSlot(taskId: String): String {
        while (true) {
            val saver = isBatterySaverActive()
            val limits = parallelism()
            val max = if (saver) 1 else limits.tasks.coerceIn(1, MAX_PARALLEL_TASKS)
            val schedulable = dao.schedulable()
            val self = schedulable.firstOrNull { it.id == taskId }
            // Statut changé pendant l'attente (pause, programmation…) :
            // on laisse runTask constater et sortir sans télécharger.
            if (self == null) return hostOf(dao.byId(taskId)?.url)
            val host = hostOf(self.url)
            val running = schedulable.filter { it.id in slotHolders }
                .map { it.toQueueTask() }
            val waiting = schedulable.filter { it.id !in slotHolders }
                .map { it.toQueueTask() }
            val eligible = nextToStart(
                waiting = waiting,
                running = running,
                maxTasks = max,
                perHostCap = { h ->
                    if (saver) 1 else hostConcurrency.effectiveLimit(h, limits.perSource)
                },
                perSourceCap = if (saver) 1 else limits.perSource,
            )
            if (eligible.any { it.id == taskId }) {
                val acquired = synchronized(slotLock) {
                    val used = hostSlots[host] ?: 0
                    if (activeSlots < max) {
                        activeSlots++
                        slotHolders += taskId
                        if (host.isNotEmpty()) hostSlots[host] = used + 1
                        true
                    } else false
                }
                if (acquired) return host
            }
            // Polling espacé : chaque tâche en attente relisait Room
            // 4 fois par seconde ; 750 ms reste réactif sans marteler.
            kotlinx.coroutines.delay(if (saver) 1_500L else 750L)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
        }
    }

    /** §telechargements : limite par hote apprise en marche (AIMD, facon la référence). */
    private val hostConcurrency = HostConcurrencyController()

    /** Signale au controleur qu'un hote a refuse ou coupe la connexion. */
    internal fun noteHostFailure(host: String) {
        if (host.isNotEmpty()) {
            hostConcurrency.recordFailure(host, parallelism().perSource)
            hostConnectionConcurrency.recordFailure(host, parallelism().perHostConnections)
        }
    }

    /** Signale au controleur qu'un transfert s'est bien passe sur cet hote. */
    internal fun noteHostSuccess(host: String) {
        if (host.isNotEmpty()) {
            hostConcurrency.recordSuccess(host, parallelism().perSource)
            hostConnectionConcurrency.recordSuccess(host, parallelism().perHostConnections)
        }
    }

    private fun releaseSlot(taskId: String, host: String) {
        synchronized(slotLock) {
            if (!slotHolders.remove(taskId)) return
            if (activeSlots > 0) activeSlots--
            if (host.isNotEmpty()) {
                val used = (hostSlots[host] ?: 0) - 1
                if (used <= 0) hostSlots.remove(host) else hostSlots[host] = used
            }
        }
    }

    /**
     * Publie un sidecar et l'enregistre dans la tâche — audio compris
     * (format AUDIO) : avant, l'audio séparé était publié mais jamais
     * retrouvé ni supprimé avec la tâche.
     */
    private suspend fun publishExtra(
        task: DownloadTaskEntity,
        file: File,
        fileName: String,
        lang: String? = null,
        format: String? = null,
    ): String? {
        if (!file.isFile || file.length() <= 0) return null
        val lock = publishLocks.getOrPut(fileName.lowercase()) { Mutex() }
        return lock.withLock {
            val published = sidecarPublisher?.invoke(task, file, fileName)
                ?: if (sidecarPublisher == null) file.toURI().toString() else null
            if (published != null) {
                val current = dao.byId(task.id) ?: task
                val tracks = dev.endlesssea.core.subtitle.decodeSidecars(current.subtitlesJson) +
                    dev.endlesssea.core.subtitle.SidecarTrack(
                        url = published,
                        lang = lang ?: fileName.substringBeforeLast('.')
                            .substringAfterLast('.', "und"),
                        label = fileName,
                        format = format ?: fileName.substringAfterLast('.').uppercase(),
                    )
                dao.upsert(
                    current.copy(
                        subtitlesJson = dev.endlesssea.core.subtitle
                            .encodeSidecars(tracks.distinctBy { it.url }),
                    ),
                )
            }
            published
        }
    }

    /** Renvoie le nombre d'échecs (retour visible, jamais avalé). */
    private suspend fun downloadDeclaredSubtitles(task: DownloadTaskEntity): Int = coroutineScope {
        val tracks = dev.endlesssea.core.subtitle.decodeSidecars(task.subtitlesJson)
            .filter { it.format != "AUDIO" }
            .filter { it.url.startsWith("http://") || it.url.startsWith("https://") }
            .take(12)
        if (tracks.isEmpty()) return@coroutineScope 0
        val gate = Semaphore(4)
        tracks.map { track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        saveRemoteText(
                            task, track.url, track.lang.ifBlank { "sub" },
                            track.format, task.headersMap(),
                        )
                    }.onFailure {
                        dev.endlesssea.core.diag.EsLog.e(
                            "Download", "subtitles", "Sous-titre non enregistré",
                            it.message ?: it.javaClass.simpleName,
                        )
                    }.isFailure
                }
            }
        }.awaitAll().count { it }
    }

    private suspend fun downloadHlsAudio(
        task: DownloadTaskEntity,
        engine: dev.endlesssea.downloader.hls.HlsEngine,
    ): Int = coroutineScope {
        val tracks = runCatching { engine.listAudio(task.url, task.headersMap()) }
            .getOrDefault(emptyList()).take(4)
        if (tracks.isEmpty()) return@coroutineScope 0
        val langCounts = tracks.groupingBy { it.language.ifBlank { "und" } }.eachCount()
        val gate = Semaphore(3)
        tracks.mapIndexed { idx, track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        val plan = engine.resolve(track.url, task.headersMap())
                        val ext = if (plan.isFmp4) "m4a" else "ts"
                        val baseLang = track.language.ifBlank { "und" }
                        val role = if ((langCounts[baseLang] ?: 1) > 1) {
                            "audio-$baseLang-${idx + 1}"
                        } else {
                            "audio-$baseLang"
                        }
                        val name = sidecarName(task.fileName, role, ext)
                        val file = tempDirProvider().resolve(".tmp")
                            .apply { mkdirs() }.resolve(name)
                        engine.download(
                            plan, task.headersMap(), file, 0,
                            sharedThrottle = globalThrottle, hostGate = hostGate,
                            hostCapProvider = { hostConnectionCap(hostOf(track.url)) },
                            parallelism = if (isBatterySaverActive()) 1
                            else parallelism().parts,
                        ) {}
                        publishExtra(task, file, name, lang = baseLang, format = "AUDIO")
                            ?: error("Audio non publié")
                    }.onFailure {
                        dev.endlesssea.core.diag.EsLog.e(
                            "Download", "HlsAudio", "Piste audio non enregistrée",
                            it.message ?: it.javaClass.simpleName,
                        )
                    }.isFailure
                }
            }
        }.awaitAll().count { it }
    }

    private suspend fun downloadHlsSubtitles(
        task: DownloadTaskEntity,
        engine: dev.endlesssea.downloader.hls.HlsEngine,
    ): Int = coroutineScope {
        val tracks = runCatching { engine.listSubtitles(task.url, task.headersMap()) }
            .getOrDefault(emptyList()).take(10)
        if (tracks.isEmpty()) return@coroutineScope 0
        val gate = Semaphore(4)
        tracks.map { track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        saveRemoteText(
                            task, track.url, track.language.ifBlank { "sub" },
                            "VTT", task.headersMap(),
                        )
                    }.onFailure {
                        dev.endlesssea.core.diag.EsLog.e(
                            "Download", "HlsSubtitles", "Piste HLS non enregistrée",
                            it.message ?: it.javaClass.simpleName,
                        )
                    }.isFailure
                }
            }
        }.awaitAll().count { it }
    }

    /** Lecture bornée : le plafond s'applique pendant la lecture, pas après. */
    private fun readBounded(body: okhttp3.ResponseBody, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > maxBytes) {
                    error("Sous-titre trop volumineux (plus de ${maxBytes / (1024 * 1024)} Mio)")
                }
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private suspend fun saveRemoteText(
        task: DownloadTaskEntity,
        url: String,
        role: String,
        format: String,
        headers: Map<String, String>,
    ) {
        val declaredExt = when (format.uppercase()) {
            "SRT" -> "srt"
            "ASS" -> "ass"
            "SSA" -> "ssa"
            "TTML" -> "ttml"
            else -> "vtt"
        }
        val request = okhttp3.Request.Builder().url(url)
            .apply {
                DownloadHeaders.withBrowserDefaults(url, headers)
                    .forEach { (k, v) -> header(k, v) }
            }.build()
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                val fetch: suspend () -> Unit = {
                    http.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val body = response.body ?: error("Sous-titre vide")
                        val rawBytes = readBounded(body, 16 * 1024 * 1024)
                        if (rawBytes.isEmpty()) error("Sous-titre vide")
                        globalThrottle.consume(rawBytes.size.toLong())
                        val bytes = if (rawBytes.size >= 2 &&
                            rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()
                        ) {
                            java.util.zip.GZIPInputStream(rawBytes.inputStream()).use { gzip ->
                                val out = java.io.ByteArrayOutputStream()
                                val chunk = ByteArray(64 * 1024)
                                var total = 0
                                while (true) {
                                    val read = gzip.read(chunk)
                                    if (read < 0) break
                                    total += read
                                    if (total > 16 * 1024 * 1024) {
                                        error("Sous-titre décompressé trop volumineux")
                                    }
                                    out.write(chunk, 0, read)
                                }
                                out.toByteArray()
                            }
                        } else {
                            rawBytes
                        }
                        var text = decodeSubtitleText(bytes)
                        val probe = text.trimStart().take(64).lowercase()
                        if (probe.startsWith("<!doctype html") || probe.startsWith("<html")) {
                            error("La source a renvoyé une page HTML au lieu du sous-titre")
                        }
                        if (text.trimStart().startsWith("#EXTM3U")) {
                            text = joinHlsTextPlaylist(
                                text, response.request.url.toString(), headers,
                            )
                        }
                        // Le contenu décide de l'extension, pas la
                        // déclaration (un SRT sauvé en .vtt ne se lit pas).
                        val detectedExt = detectSubtitleExtension(text, declaredExt)
                        val srt = if (detectedExt == "ass" || detectedExt == "ssa") {
                            dev.endlesssea.core.subtitle.AssDialogue.toSrt(text)
                        } else {
                            null
                        }
                        val finalExt = if (srt != null) "srt" else detectedExt
                        val name = dev.endlesssea.core.subtitle
                            .sidecarFileName(task.fileName, role, finalExt)
                        val file = tempDirProvider().resolve(".tmp")
                            .apply { mkdirs() }.resolve(name)
                        file.writeText(srt ?: text, Charsets.UTF_8)
                        publishExtra(
                            task, file, file.name,
                            lang = role, format = finalExt.uppercase(),
                        ) ?: error("Sous-titre non publié")
                    }
                }
                hostGate.withPermit(url, { hostConnectionCap(hostOf(url)) }) { fetch() }
                return
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                if (attempt == 0) kotlinx.coroutines.delay(300)
            }
        }
        lastError?.let { throw it }
    }

    private fun decodeSubtitleText(bytes: ByteArray): String {
        val utf8 = bytes.toString(Charsets.UTF_8)
        // Beaucoup de .srt anciens sont en Windows-1252 : si l'UTF-8
        // produit des caractères de remplacement, réessayer en 1252.
        return if (utf8.count { it == '\uFFFD' } > 4) {
            bytes.toString(java.nio.charset.Charset.forName("windows-1252"))
        } else {
            utf8
        }.trimStart('\uFEFF')
    }

    private fun detectSubtitleExtension(text: String, declaredExt: String): String {
        val head = text.trimStart().take(2048)
        return when {
            head.startsWith("WEBVTT") -> "vtt"
            head.contains("[Script Info]", ignoreCase = true) ||
                head.contains("Dialogue:", ignoreCase = true) -> "ass"
            head.startsWith("<?xml") || head.contains("<tt", ignoreCase = true) -> "ttml"
            Regex("""\d{2}:\d{2}:\d{2},\d{3}\s*-->""").containsMatchIn(head) -> "srt"
            Regex("""\d{2}:\d{2}:\d{2}\.\d{3}\s*-->""").containsMatchIn(head) -> "vtt"
            else -> declaredExt
        }
    }

    private suspend fun joinHlsTextPlaylist(
        playlist: String,
        playlistUrl: String,
        headers: Map<String, String>,
    ): String {
        val chunks = playlist.lineSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }.take(400).toList()
        val parts = mutableListOf<String>()
        var total = 0
        for (line in chunks) {
            val absolute = dev.endlesssea.downloader.hls.resolveHlsUrl(playlistUrl, line)
            val request = okhttp3.Request.Builder().url(absolute)
                .apply {
                    DownloadHeaders.withBrowserDefaults(absolute, headers)
                        .forEach { (k, v) -> header(k, v) }
                }.build()
            val text = hostGate.withPermit(absolute, { hostConnectionCap(hostOf(absolute)) }) {
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body ?: error("Morceau de sous-titre vide")
                    readBounded(body, 2 * 1024 * 1024).toString(Charsets.UTF_8)
                }
            }
            globalThrottle.consume(text.length.toLong())
            total += text.length
            if (total > 16 * 1024 * 1024) error("Sous-titre HLS trop volumineux")
            // Un seul en-tête WEBVTT dans le fichier joint.
            parts += text.trimStart().removePrefix("WEBVTT").trimStart('\r', '\n')
        }
        return "WEBVTT\n\n" + parts.joinToString("\n")
    }

    private fun sidecarName(videoName: String, role: String, extension: String) =
        dev.endlesssea.core.subtitle.sidecarFileName(videoName, role, extension)

    private suspend fun publishFinal(taskId: String, task: DownloadTaskEntity, file: File) {
        val pub = publisher ?: return
        // Deux tâches de même nom final ne se marchent plus dessus.
        val lock = publishLocks.getOrPut(task.fileName.lowercase()) {
            kotlinx.coroutines.sync.Mutex()
        }
        lock.withLock {
            val size = file.length()
            val uri = runCatching { pub(task, file) }.getOrNull() ?: return@withLock
            dao.upsert(
                (dao.byId(taskId) ?: task).copy(
                    targetUri = uri,
                    totalBytes = if (size > 0) size else task.totalBytes,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    // ------------------------------------------------------------ helpers

    private fun partFile(fileName: String): File =
        tempDirProvider().resolve(".tmp/${fileName.removeSuffix(".part")}.part")

    private fun DownloadTaskEntity.headersMap(): Map<String, String> = runCatching {
        val raw = headersJson.trim()
        if (raw.isBlank() || raw == "{}") return@runCatching emptyMap()
        val obj = org.json.JSONObject(raw)
        buildMap {
            obj.keys().forEach { k ->
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) put(k, v)
            }
        }
    }.getOrElse {
        headersJson.trim().removeSurrounding("{", "}").split(",")
            .mapNotNull { kv -> kv.split(":", limit = 2).takeIf { it.size == 2 } }
            .associate { it[0].trim().removeSurrounding("\"") to it[1].trim().removeSurrounding("\"") }
    }

    companion object {
        /** §espace-disque : marge gardée libre en plus de la taille du fichier. */
        private const val DISK_MARGIN_BYTES = 64L * 1024 * 1024

        /** Raisons de pause de contrainte (jamais un échec). */
        private val CONSTRAINT_SENTINELS = setOf(
            "wifi_wait", "off_peak_wait", "charging_wait", "storage_wait",
            "quota_wait", "low_battery",
        )

        /** Hôte d'une URL, en minuscules et sans « www. », ou chaîne vide si illisible. */
        fun hostOf(url: String?): String {
            if (url.isNullOrBlank()) return ""
            return runCatching {
                java.net.URI(url).host.orEmpty().lowercase().removePrefix("www.")
            }.getOrDefault("")
        }
        private val BROWSER_FALLBACK_UA = DownloadHeaders.BROWSER_UA

        fun sha256(file: File): String =
            file.inputStream().use { input ->
                val md = MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    md.update(buf, 0, n)
                }
                md.digest().joinToString("") { "%02x".format(it) }
            }

        /** Déplacement atomique ou copie vérifiée de [src] vers [dst], sans jamais ignorer un échec renameTo. */
        internal fun moveOrCopyFile(src: File, dst: File) {
            if (!src.isFile) throw java.io.IOException("Fichier temporaire absent avant finalisation : ${src.name}")
            dst.parentFile?.mkdirs()
            if (dst.exists() && src.absolutePath != dst.absolutePath) dst.delete()
            if (src.absolutePath == dst.absolutePath) return
            val movedNio = runCatching {
                java.nio.file.Files.move(
                    src.toPath(),
                    dst.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
                true
            }.getOrDefault(false)
            if (movedNio && dst.isFile && dst.length() > 0L) return
            if (src.renameTo(dst) && dst.isFile && dst.length() > 0L) return
            val srcLen = src.length()
            src.inputStream().use { input ->
                dst.outputStream().use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                    }
                    output.flush()
                }
            }
            if (!dst.isFile || dst.length() != srcLen) {
                throw java.io.IOException("Copie finale incomplète pour ${dst.name}")
            }
            src.delete()
        }

        /** Vérifie qu'un fichier finalisé n'est pas vide ou une page d'erreur HTML/JSON déguisée. */
        internal fun inspectSuspiciousDownloadedFile(file: File, finalName: String): String? {
            if (!file.isFile || file.length() <= 0L) {
                return "Téléchargement vide (0 octet) — le serveur a coupé le flux avant l'envoi."
            }
            val size = file.length()
            val headBytes = runCatching {
                file.inputStream().use { input ->
                    val buf = ByteArray(minOf(4096L, size).toInt())
                    val n = input.read(buf)
                    if (n <= 0) ByteArray(0) else buf.copyOf(n)
                }
            }.getOrDefault(ByteArray(0))
            val textPrefix = runCatching {
                String(headBytes, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            }.getOrDefault("")
            val lowerPrefix = textPrefix.take(96).lowercase()
            val isTextPayload = lowerPrefix.startsWith("<!doctype") ||
                lowerPrefix.startsWith("<html") ||
                lowerPrefix.startsWith("<head") ||
                lowerPrefix.startsWith("<body") ||
                lowerPrefix.startsWith("<script") ||
                lowerPrefix.startsWith("<?xml") ||
                lowerPrefix.startsWith("<error") ||
                lowerPrefix.startsWith("{")
            if (isTextPayload) {
                val ko = size / 1024
                return "Téléchargement invalide : $ko Ko — le serveur a renvoyé du texte/HTML au lieu de la vidéo."
            }
            val isVideoExt = finalName.substringAfterLast('.', "").lowercase() in
                setOf("mp4", "mkv", "ts", "avi", "webm", "mov", "m4v")
            if (isVideoExt && size < 16 * 1024 && !hasVideoContainerMagic(headBytes)) {
                val ko = size / 1024
                return "Téléchargement suspect ($ko Ko seulement, en-tête vidéo absent)."
            }
            return null
        }

        private fun hasVideoContainerMagic(bytes: ByteArray): Boolean {
            if (bytes.size < 4) return false
            // MPEG-TS sync byte 0x47
            if ((bytes[0].toInt() and 0xFF) == 0x47) return true
            // Matroska / WebM EBML header : 1A 45 DF A3
            if (bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
                bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()) return true
            // MP4 / MOV 'ftyp' at offset 4
            if (bytes.size >= 8 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()) return true
            // AVI RIFF
            if (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte()) return true
            return false
        }

        internal fun isRangeRejectionError(error: Throwable): Boolean {
            val msg = (error.message ?: "").lowercase()
            return msg.contains("ranges denied") ||
                msg.contains("no bytes received") ||
                msg.contains("ont changé") ||
                Regex("\\b416\\b").containsMatchIn(msg)
        }

        internal fun isAntiBotOrForbidden(error: Throwable): Boolean {
            val msg = (error.message ?: "").lowercase()
            return Regex("\\b(401|403)\\b").containsMatchIn(msg)
        }

        internal const val MAX_MUXED_AUDIO_TRACKS = 4

        internal fun shouldExtractStreamFallback(error: Throwable): Boolean {
            val msg = (error.message ?: "").lowercase()
            return msg.contains("page de site") ||
                msg.contains("du texte") ||
                msg.contains("html") ||
                Regex("\\b(400|401|403|404)\\b").containsMatchIn(msg)
        }

        internal fun augmentBrowserHeaders(url: String, existing: Map<String, String>): Map<String, String> {
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return existing
            val scheme = uri.scheme ?: return existing
            val host = uri.host ?: return existing
            val origin = "$scheme://$host"
            return buildMap {
                putAll(existing)
                put("User-Agent", BROWSER_FALLBACK_UA)
                if (keys.none { it.equals("Referer", true) }) put("Referer", "$origin/")
                if (keys.none { it.equals("Origin", true) }) put("Origin", origin)
                if (keys.none { it.equals("Accept", true) }) put("Accept", "*/*")
            }
        }
    }
}

/** Segment rate over a short window. Resets after 8 s so a stall does not freeze the estimate. */
private class SegmentPace(startDone: Int, startBytes: Long = 0L) {
    private var startMs = System.currentTimeMillis()
    private var doneAtStart = startDone
    private var speedWindowMs = System.currentTimeMillis()
    private var bytesAtStart = startBytes
    private var lastSpeed = 0L

    fun speedBytesPerSec(bytesNow: Long): Long {
        val now = System.currentTimeMillis()
        val elapsedMs = now - speedWindowMs
        if (elapsedMs >= 1_000L && bytesNow >= bytesAtStart) {
            lastSpeed = ((bytesNow - bytesAtStart) * 1_000L) / elapsedMs
            if (elapsedMs >= 8_000L) {
                speedWindowMs = now
                bytesAtStart = bytesNow
            }
        }
        return lastSpeed
    }

    fun eta(doneNow: Int, total: Int): Long {
        val now = System.currentTimeMillis()
        val eta = dev.endlesssea.core.download.segmentEtaSeconds(now - startMs, doneNow - doneAtStart, total - doneNow)
        if (now - startMs >= 8_000 && doneNow > doneAtStart) {
            startMs = now
            doneAtStart = doneNow
        }
        return eta
    }
}
