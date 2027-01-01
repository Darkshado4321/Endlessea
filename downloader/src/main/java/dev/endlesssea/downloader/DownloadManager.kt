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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * Queue + lifecycle over [SegmentEngine] (docs/en/06 §3, §7).
 *
 * - DB is the source of truth; in-memory jobs mirror active tasks only.
 * - Boot recovery: tasks left PROBING/DOWNLOADING return to QUEUED and resume from the
 *   segment table + real on-disk bytes (honest resume).
 * - Swap target: implement [DownloadEngine] to replace this engine (docs/en/02 §7).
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
    suspend fun recoverQueue()

    /** Réorganise la file : [up]=true fait remonter la tâche (prioritaire). */
    suspend fun reorder(taskId: String, up: Boolean)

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
    private val partsPerTask: Int = DEFAULT_PARTS_PER_TASK,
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
) : DownloadEngine {

    private val engine = SegmentEngine(http)
    private val hlsEngine = dev.endlesssea.downloader.hls.HlsEngine(http)
    private val dashEngine = dev.endlesssea.downloader.dash.DashEngine(http)
    private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val slotLock = Any()
    private var activeSlots = 0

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

    /** Publie une progression : flux global + table par tâche (plusieurs téléchargements). */
    private fun publishProgress(p: DownloadProgress) {
        progressFlow.value = p
        progressMap.value = progressMap.value + (p.taskId to p)
    }
    override val notifications: Flow<DownloadNotice> = notices.receiveAsFlow()

    // ------------------------------------------------------------ commands

    override suspend fun enqueue(task: DownloadTaskEntity): String {
        val id = task.id.ifBlank { UUID.randomUUID().toString() }
        dao.upsert(task.copy(id = id, status = DownloadStatus.QUEUED.name, scheduledAtEpochMs = null))
        kick(id)
        return id
    }

    override suspend fun schedule(task: DownloadTaskEntity, triggerAtEpochMs: Long): String {
        val now = System.currentTimeMillis()
        if (triggerAtEpochMs <= now) return enqueue(task)
        val id = task.id.ifBlank { UUID.randomUUID().toString() }
        dao.upsert(
            task.copy(
                id = id,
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
        dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "user")
        jobs[taskId]?.cancelAndJoin() // Wait for an in-flight HLS append/checkpoint.
    }

    override suspend fun resume(taskId: String) {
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
        jobs[taskId]?.cancelAndJoin()
        if (deleteFiles) partFile(dao.byId(taskId)?.fileName ?: return).delete()
        dao.delete(taskId)
    }

    /** Called on app boot: restore interrupted tasks (doc 06 §3). */
    override suspend fun recoverQueue() {
        runCatching { runScheduledDue() }
        if (!networkAllowed()) {
            val active = dao.schedulable()
            active.forEach { dao.updateStatus(it.id, DownloadStatus.PAUSED.name, "wifi_wait") }
            return
        }
        runCatching { ensureService?.invoke() }
        val pending = (dao.schedulable() + dao.stalled().filter { canRecover(it) })
            .distinctBy { it.id }
            .filter { !jobs.containsKey(it.id) }
        pending.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        pending.forEach { kick(it.id) }
        // §nettoyage (conversation 10) : les .part sans tâche associée (annulation
        // interrompue, changement de nom…) restaient à vie dans .tmp.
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
                it.error in setOf("wifi_wait", "low_battery", "charging_wait", "storage_wait")
        }
        if (waiting.isEmpty()) return
        waiting.forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name, null) }
        runCatching { ensureService?.invoke() }
        waiting.forEach { kick(it.id) }
    }

    private fun canRecover(task: DownloadTaskEntity): Boolean {
        val scheduledAt = task.scheduledAtEpochMs
        if (scheduledAt != null && scheduledAt > System.currentTimeMillis()) {
            return false
        }
        if (task.status == DownloadStatus.PAUSED.name) {
            return task.error != "user" && task.error != "off_peak_wait" && task.error != "low_battery"
        }
        if (task.status != DownloadStatus.FAILED.name) return false
        val msg = task.error.orEmpty().lowercase()
        val hasExpiredHttp = Regex("\\b(401|403|404|410)\\b").containsMatchIn(msg)
        if (hasExpiredHttp && linkRefresher != null && !task.episodeId.isNullOrBlank()) {
            return true
        }
        if (msg.contains("invalide") || msg.contains("espace") || msg.contains("integrity") ||
            msg.contains("ont changé") || msg.contains("ne fournit pas") || hasExpiredHttp
        ) return false
        return true
    }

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
        if (error.message == "wifi_wait") {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "wifi_wait")
            notices.trySend(DownloadNotice(taskId, name, networkBlockedReason(), ok = false))
            return
        }
        if (isTransient(error)) {
            dao.updateStatus(taskId, DownloadStatus.QUEUED.name, "interrupted")
            throw error
        }
        dao.updateStatus(taskId, DownloadStatus.FAILED.name, error.message)
        notices.trySend(DownloadNotice(taskId, name, "Téléchargement interrompu : ${error.message}", ok = false))
    }

    private fun isTransient(error: Throwable): Boolean {
        if (error is SegmentEngine.IntegrityError) return false
        val msg = (error.message ?: "").lowercase()
        if (msg.contains("espace") || msg.contains("invalide") || msg.contains("integrity") ||
            msg.contains("ont changé") || msg.contains("ne fournit pas") ||
            Regex("\\b(401|403|404|410)\\b").containsMatchIn(msg)
        ) return false
        return error is java.io.IOException ||
            msg.contains("timeout") || msg.contains("reset") || msg.contains("connect") ||
            msg.contains("unreachable") || msg.contains("stream") || msg.contains("software caused") ||
            msg.contains("failed to") || msg.contains("unexpected end")
    }

    /** Supprime les fichiers temporaires qu'aucune tâche n'utilise plus. */
    suspend fun purgeOrphanParts(deleteFiles: Boolean = true): Int =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val tmp = tempDirProvider().resolve(".tmp")
            val files = tmp.listFiles()?.filter { it.isFile && it.name.endsWith(".part") } ?: return@withContext 0
            // On ne garde que les .part réellement utiles : tâches en file ou en pause.
            val known = runCatching { dao.activeFileNames() }.getOrDefault(emptyList())
                .map { "${it.removeSuffix(".part")}.part" }.toSet()
            var removed = 0
            files.forEach { file ->
                if (file.name !in known) {
                    if (deleteFiles && file.delete()) removed++
                }
            }
            removed
        }

    override suspend fun reorder(taskId: String, up: Boolean) {
        val queue = dao.schedulable()
        if (queue.isEmpty()) return
        if (up) {
            dao.setPriority(taskId, (queue.maxOfOrNull { it.priority } ?: 0) + 1)
        } else {
            dao.setPriority(taskId, (queue.minOfOrNull { it.priority } ?: 0) - 1)
        }
    }

    // ------------------------------------------------------------ scheduling

    private fun kick(taskId: String) {
        if (jobs.containsKey(taskId)) return
        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val host = hostOf(dao.byId(taskId)?.url)
            try {
                acquireSlot(host)
                try {
                    var attempt = 0
                    while (true) {
                        try {
                            runTask(taskId)
                            // §telechargements : l'hote a tenu, on tente de
                            // relever sa limite (lentement, apres une serie).
                            noteHostSuccess(host)
                            break
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            // §telechargements : l'hote a refuse ou coupe — on
                            // divise sa limite par deux avant de reessayer.
                            noteHostFailure(host)
                            val task = dao.byId(taskId)
                            if (task?.status != DownloadStatus.QUEUED.name || attempt >= 6) {
                                if (task?.status == DownloadStatus.QUEUED.name) {
                                    dao.updateStatus(taskId, DownloadStatus.FAILED.name, e.message)
                                }
                                break
                            }
                            attempt++
                            kotlinx.coroutines.delay(1_500L * attempt)
                        }
                    }
                } finally {
                    releaseSlot(host)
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
        if (!networkAllowed()) {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "wifi_wait")
            notices.trySend(DownloadNotice(taskId, task.fileName, networkBlockedReason(), ok = false))
            return
        }
        var workingTask = task
        // §abyss : un lien `esabyss://` n'est pas une URL mais une charge à
        // déchiffrer. La sonde HTTP et le découpage en tranches n'ont rien à y
        // faire : le fichier est écrit au fil du déchiffrement (voir runAbyssTask).
        if (dev.endlesssea.core.abyss.EsAbyss.estLien(workingTask.url)) {
            runAbyssTask(taskId, workingTask)
            return
        }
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
            dao.upsert(workingTask.copy(url = probedUrl, totalBytes = expected, etag = probe.etag))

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

            val parts = tempDirProvider().resolve(".tmp").apply { mkdirs() }
            val part = File(parts, "${workingTask.fileName}.part")

            var table = dao.segments(taskId).ifEmpty {
                engine.plan(expected, probe.acceptRanges, parallelism().parts).map {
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
                        throttleBytesPerSec = runCatching { throttleBytesPerSec() }.getOrDefault(0L),
                        etag = workingTask.etag,
                        isBatterySaver = isBatterySaverActive,
                    ) { seg ->
                        if (!networkAllowed()) {
                            throw java.io.IOException("wifi_wait")
                        }
                        scope.launch(Dispatchers.IO) { dao.checkpoint(taskId, seg.idx, seg.downloaded, seg.done) }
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
            downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            onServerOutcome?.invoke(workingTask.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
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

    /**
     * §abyss : télécharger un lien `esabyss://`.
     *
     * Les MP4 d'Abyssplayer ont leurs **64 premiers Kio chiffrés** : une simple
     * copie d'URL rend un fichier illisible, et c'est vrai aussi pour les
     * gestionnaires externes. Le déchiffrement est donc appliqué **pendant**
     * l'écriture, avec exactement le même code que le lecteur
     * (`dev.endlesssea.core.abyss.EsAbyss`) : ce qui est enregistré est
     * directement lisible.
     *
     * Un seul flux, sans découpage : mesuré à **53 Mo/s** sur le CDN d'Abyss
     * avec une connexion, alors que quatre connexions en parallèle sont
     * refusées. Découper n'apporterait rien et multiplierait les reprises.
     */
    private suspend fun runAbyssTask(taskId: String, task: DownloadTaskEntity) {
        try {
            dao.updateStatus(taskId, DownloadStatus.PROBING.name)
            val parts = tempDirProvider().resolve(".tmp").apply { mkdirs() }
            val part = File(parts, "${task.fileName}.part")
            val deja = if (part.isFile) part.length() else 0L

            val flux = dev.endlesssea.core.abyss.EsAbyss.ouvrir(
                lien = task.url,
                position = deja,
                entetes = task.headersMap(),
                client = http,
            )
            flux.use { ouvert ->
                var total = if (ouvert.longueur > 0) deja + ouvert.longueur else task.totalBytes
                if (total < deja) total = deja

                // §espace-disque : refuser avant de saturer le stockage.
                val free = runCatching { freeSpaceProvider?.invoke() ?: -1L }.getOrDefault(-1L)
                val manque = (total - deja).coerceAtLeast(0L)
                if (total > 0 && free > 0 && manque + DISK_MARGIN_BYTES > free) {
                    val mo = (manque + DISK_MARGIN_BYTES - free) / (1024 * 1024)
                    throw SegmentEngine.SourceError(
                        "Espace insuffisant : il manque environ $mo Mo sur l'appareil " +
                            "(fichier de ${total / (1024 * 1024)} Mo).",
                    )
                }
                dao.upsert(
                    (dao.byId(taskId) ?: task).copy(
                        totalBytes = total,
                        etag = null,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                dao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)

                var lus = deja
                var fenetre = 0L
                var fenetreDebut = System.currentTimeMillis()
                val tampon = ByteArray(256 * 1024)
                java.io.FileOutputStream(part, deja > 0L).use { sortie ->
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        if (!networkAllowed()) throw java.io.IOException("wifi_wait")
                        val n = ouvert.lire(tampon)
                        if (n < 0) break
                        if (n == 0) continue
                        sortie.write(tampon, 0, n)
                        lus += n
                        fenetre += n.toLong()
                        val maintenant = System.currentTimeMillis()
                        val ecoule = maintenant - fenetreDebut
                        if (ecoule >= 500L) {
                            val vitesse = fenetre * 1000L / ecoule.coerceAtLeast(1L)
                            fenetre = 0L
                            fenetreDebut = maintenant
                            val reste = (total - lus).coerceAtLeast(0L)
                            publishProgress(
                                DownloadProgress(
                                    taskId = taskId,
                                    status = DownloadStatus.DOWNLOADING,
                                    totalBytes = total,
                                    downloadedBytes = lus,
                                    speedBytesPerSec = vitesse,
                                    etaSeconds = if (vitesse > 0 && reste > 0) reste / vitesse else -1L,
                                ),
                            )
                        }
                    }
                    sortie.flush()
                }
                if (total > 0 && lus < total) {
                    // Flux coupé avant la fin : la reprise repartira du .part.
                    throw java.io.IOException("abyss_incomplet:${lus}/${total}")
                }
                dao.upsert((dao.byId(taskId) ?: task).copy(totalBytes = lus, updatedAt = System.currentTimeMillis()))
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
                onServerOutcome?.invoke(task.server, false)
                dao.updateStatus(taskId, DownloadStatus.FAILED.name, suspiciousReason)
                notices.trySend(DownloadNotice(taskId, finalName, "Fichier suspect refusé", ok = false))
                return
            }
            val hash = runCatching { sha256(finalFile) }.getOrNull()
            if (hash != null) dao.setHash(taskId, hash)
            publishFinal(taskId, task, finalFile)
            downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            onServerOutcome?.invoke(task.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
            notices.trySend(DownloadNotice(taskId, finalName, "Téléchargement terminé", ok = true))
        } catch (e: kotlinx.coroutines.CancellationException) {
            onTaskCancelled(taskId)
            throw e
        } catch (e: Exception) {
            onServerOutcome?.invoke(task.server, false)
            dev.endlesssea.core.diag.EsLog.e(
                "Download", "runAbyssTask", "Échec de ${task.fileName}", e.message ?: e.javaClass.simpleName,
            )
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
            throttleBytesPerSec = runCatching { throttleBytesPerSec() }.getOrDefault(0L),
            isBatterySaver = isBatterySaverActive,
        ) { totalSoFar ->
            if (!networkAllowed()) throw java.io.IOException("wifi_wait")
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
            val bytes = hlsEngine.download(plan, task.headersMap(), part, fromIdx) { idx ->
                if (!networkAllowed()) throw java.io.IOException("wifi_wait")
                val curBytes = part.length()
                dao.checkpoint(taskId, idx, curBytes, true)
                doneCount++
                publishProgress(
                    DownloadProgress(
                        taskId, DownloadStatus.DOWNLOADING,
                        0, curBytes, pace.speedBytesPerSec(curBytes),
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
            downloadHlsSubtitles(task, hlsEngine)
            downloadHlsAudio(task, hlsEngine)
            downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            onServerOutcome?.invoke(task.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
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

    /** Static DASH: one video file, optional separate audio, text sidecars. DRM and live manifests fail clearly. */
    private suspend fun runDashTask(taskId: String, task: DownloadTaskEntity, linkAlreadyRefreshed: Boolean = false) {
        try {
            dao.updateStatus(taskId, DownloadStatus.PROBING.name)
            val requestedHeight = Regex("(\\d{3,4})").find(task.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val plan = dashEngine.resolve(task.url, task.headersMap(), requestedHeight)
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
            dashEngine.download(plan.video, task.headersMap(), part, fromIdx) { idx ->
                if (!networkAllowed()) throw java.io.IOException("wifi_wait")
                val curBytes = part.length()
                dao.checkpoint(taskId, idx, curBytes, true)
                doneCount++
                publishProgress(
                    DownloadProgress(
                        taskId, DownloadStatus.DOWNLOADING, 0, curBytes,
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
            // Télécharge puis remuxe jusqu'à quatre langues audio DASH dans
            // le même MP4, sans ré-encodage. Si le conteneur refuse le remux,
            // les pistes restent publiées comme fichiers audio associés.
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
                        dashEngine.download(audio, task.headersMap(), audioTemp, 0) {}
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
            if (!mergedAudio) {
                downloadableAudios.forEach { audio ->
                    val role = "audio-" + (audio.language ?: "und")
                    val audioFile = File(partsDir, sidecarName(finalName, role, "m4a"))
                    dashEngine.download(audio, task.headersMap(), audioFile, 0) {}
                    publishExtra(task, audioFile, audioFile.name)
                }
            }
            plan.subtitles.forEach { text ->
                val ext = if (text.mime.contains("ttml")) "ttml" else "vtt"
                val file = File(partsDir, sidecarName(finalName, text.language ?: "sub", ext))
                dashEngine.download(text, task.headersMap(), file, 0) {}
                publishExtra(task, file, file.name)
            }
            downloadDeclaredSubtitles(dao.byId(taskId) ?: task)
            onServerOutcome?.invoke(task.server, true)
            dao.updateStatus(taskId, DownloadStatus.COMPLETED.name)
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
    private suspend fun acquireSlot(host: String) {
        while (true) {
            val saver = isBatterySaverActive()
            val limits = parallelism()
            // §telechargements : le plafond etait fige a 10, ce qui rendait le
            // reglage « 64 taches » inoperant au-dela de 10. Il suit desormais
            // le calcul de effectiveDownloadParallelism, qui tient deja compte
            // de la memoire, du mode economie et du total de connexions.
            val max = if (saver) 1 else limits.tasks.coerceIn(1, MAX_PARALLEL_TASKS)
            // La limite par hote reste la vraie protection contre les 429 ; le
            // controleur AIMD l'abaisse encore tout seul si l'hote proteste.
            val learned = hostConcurrency.effectiveLimit(host, limits.perSource)
            val perHost = if (saver) 1 else learned.coerceAtLeast(1)
            val acquired = synchronized(slotLock) {
                val used = hostSlots[host] ?: 0
                if (activeSlots < max && (host.isEmpty() || used < perHost)) {
                    activeSlots++
                    if (host.isNotEmpty()) hostSlots[host] = used + 1
                    true
                } else false
            }
            if (acquired) return
            kotlinx.coroutines.delay(if (saver) 900L else 250L)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
        }
    }

    /** §telechargements : limite par hote apprise en marche (AIMD, facon AniZen). */
    private val hostConcurrency = HostConcurrencyController()

    /** Signale au controleur qu'un hote a refuse ou coupe la connexion. */
    internal fun noteHostFailure(host: String) {
        if (host.isNotEmpty()) hostConcurrency.recordFailure(host, parallelism().perSource)
    }

    /** Signale au controleur qu'un transfert s'est bien passe sur cet hote. */
    internal fun noteHostSuccess(host: String) {
        if (host.isNotEmpty()) hostConcurrency.recordSuccess(host, parallelism().perSource)
    }

    private fun releaseSlot(host: String) {
        synchronized(slotLock) {
            if (activeSlots > 0) activeSlots--
            if (host.isNotEmpty()) {
                val used = (hostSlots[host] ?: 0) - 1
                if (used <= 0) hostSlots.remove(host) else hostSlots[host] = used
            }
        }
    }

    private suspend fun publishExtra(task: DownloadTaskEntity, file: File, fileName: String): String? {
        if (!file.isFile || file.length() <= 0) return null
        val published = sidecarPublisher?.invoke(task, file, fileName)
            ?: if (sidecarPublisher == null) file.toURI().toString() else null
        if (published != null && !fileName.endsWith(".m4a")) {
            val current = dao.byId(task.id) ?: task
            val tracks = dev.endlesssea.core.subtitle.decodeSidecars(current.subtitlesJson) +
                dev.endlesssea.core.subtitle.SidecarTrack(
                    url = published,
                    lang = fileName.substringBeforeLast('.').substringAfterLast('.', "und"),
                    label = fileName,
                    format = fileName.substringAfterLast('.').uppercase(),
                )
            dao.upsert(current.copy(subtitlesJson = dev.endlesssea.core.subtitle.encodeSidecars(tracks.distinctBy { it.url })))
        }
        return published
    }

    private suspend fun downloadDeclaredSubtitles(task: DownloadTaskEntity) = coroutineScope {
        val tracks = dev.endlesssea.core.subtitle.decodeSidecars(task.subtitlesJson)
            .filter { it.format != "AUDIO" }
            .take(12)
        if (tracks.isEmpty()) return@coroutineScope
        val gate = Semaphore(4)
        tracks.map { track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching { saveRemoteText(task, track.url, track.lang.ifBlank { "sub" }, track.format, task.headersMap()) }
                        .onFailure {
                            dev.endlesssea.core.diag.EsLog.e("Download", "subtitles", "Sous-titre non enregistré", it.message ?: it.javaClass.simpleName)
                        }
                }
            }
        }.awaitAll()
    }

    private suspend fun downloadHlsAudio(task: DownloadTaskEntity, engine: dev.endlesssea.downloader.hls.HlsEngine) = coroutineScope {
        val tracks = runCatching { engine.listAudio(task.url, task.headersMap()) }.getOrDefault(emptyList())
        if (tracks.isEmpty()) return@coroutineScope
        val langCounts = tracks.groupingBy { it.language.ifBlank { "und" } }.eachCount()
        val gate = Semaphore(3)
        tracks.mapIndexed { idx, track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching {
                        val plan = engine.resolve(track.url, task.headersMap())
                        val ext = if (plan.isFmp4) "m4a" else "ts"
                        val baseLang = track.language.ifBlank { "und" }
                        val role = if ((langCounts[baseLang] ?: 1) > 1) "audio-$baseLang-${idx + 1}" else "audio-$baseLang"
                        val name = sidecarName(task.fileName, role, ext)
                        val file = tempDirProvider().resolve(".tmp").apply { mkdirs() }.resolve(name)
                        engine.download(plan, task.headersMap(), file, 0) {}
                        publishExtra(task, file, name)
                    }.onFailure {
                        dev.endlesssea.core.diag.EsLog.e("Download", "HlsAudio", "Piste audio non enregistrée", it.message ?: it.javaClass.simpleName)
                    }
                }
            }
        }.awaitAll()
    }

    private suspend fun downloadHlsSubtitles(task: DownloadTaskEntity, engine: dev.endlesssea.downloader.hls.HlsEngine) = coroutineScope {
        val tracks = runCatching { engine.listSubtitles(task.url, task.headersMap()) }.getOrDefault(emptyList()).take(10)
        if (tracks.isEmpty()) return@coroutineScope
        val gate = Semaphore(4)
        tracks.map { track ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    runCatching { saveRemoteText(task, track.url, track.language.ifBlank { "sub" }, "VTT", task.headersMap()) }
                        .onFailure {
                            dev.endlesssea.core.diag.EsLog.e("Download", "HlsSubtitles", "Piste HLS non enregistrée", it.message ?: it.javaClass.simpleName)
                        }
                }
            }
        }.awaitAll()
    }

    private suspend fun saveRemoteText(
        task: DownloadTaskEntity,
        url: String,
        role: String,
        format: String,
        headers: Map<String, String>,
    ) {
        val ext = when (format.uppercase()) {
            "SRT" -> "srt"
            "ASS" -> "ass"
            "SSA" -> "ssa"
            "TTML" -> "ttml"
            else -> "vtt"
        }
        val name = dev.endlesssea.core.subtitle.sidecarFileName(task.fileName, role, ext)
        val file = tempDirProvider().resolve(".tmp").apply { mkdirs() }.resolve(name)
        val request = okhttp3.Request.Builder().url(url)
            .apply { DownloadHeaders.withBrowserDefaults(url, headers).forEach { (k, v) -> header(k, v) } }.build()
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val rawBytes = response.body?.bytes() ?: return
                    if (rawBytes.isEmpty() || rawBytes.size > 16 * 1024 * 1024) return
                    val bytes = if (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()) {
                        java.util.zip.GZIPInputStream(rawBytes.inputStream()).use { it.readBytes() }
                    } else rawBytes
                    var text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
                    val probe = text.trimStart().take(64).lowercase()
                    if (probe.startsWith("<!doctype html") || probe.startsWith("<html")) {
                        error("La source a renvoyé une page HTML au lieu du sous-titre")
                    }
                    if (text.trimStart().startsWith("#EXTM3U")) {
                        text = joinHlsTextPlaylist(text, response.request.url.toString(), headers)
                    }
                    val srt = if (ext == "ass" || ext == "ssa") dev.endlesssea.core.subtitle.AssDialogue.toSrt(text) else null
                    val finalContent = srt ?: text
                    val written = if (srt != null) {
                        val srtName = name.removeSuffix(".$ext") + ".srt"
                        file.resolveSibling(srtName).also { it.writeText(finalContent, Charsets.UTF_8); file.delete() }
                    } else {
                        file.also { it.writeText(finalContent, Charsets.UTF_8) }
                    }
                    publishExtra(task, written, written.name)
                    return
                }
            } catch (e: Throwable) {
                lastError = e
                if (attempt == 0) kotlinx.coroutines.delay(300)
            }
        }
        lastError?.let { throw it }
    }

    private fun joinHlsTextPlaylist(playlist: String, playlistUrl: String, headers: Map<String, String>): String {
        val chunks = playlist.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val body = chunks.take(400).joinToString("\n") { line ->
            val absolute = dev.endlesssea.downloader.hls.resolveHlsUrl(playlistUrl, line)
            val request = okhttp3.Request.Builder().url(absolute)
                .apply { DownloadHeaders.withBrowserDefaults(absolute, headers).forEach { (k, v) -> header(k, v) } }.build()
            http.newCall(request).execute().use { it.body?.string().orEmpty() }
        }
        return if (body.contains("WEBVTT")) body else "WEBVTT\n\n$body"
    }

    private fun sidecarName(videoName: String, role: String, extension: String) =
        dev.endlesssea.core.subtitle.sidecarFileName(videoName, role, extension)

    private suspend fun publishFinal(taskId: String, task: DownloadTaskEntity, file: File) {
        val pub = publisher ?: return
        val size = file.length()
        val uri = runCatching { pub(task, file) }.getOrNull() ?: return
        dao.upsert(
            (dao.byId(taskId) ?: task).copy(
                targetUri = uri,
                totalBytes = if (size > 0) size else task.totalBytes,
                updatedAt = System.currentTimeMillis(),
            ),
        )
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
            // Matroska / WebM EBML header: 1A 45 DF A3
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
