package dev.endlesssea.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.endlesssea.core.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground "dataSync" service hosting active downloads (docs/en/06 §8, doc 10 §1).
 * Starts on first active task, self-stops after idle ; holds a partial wakelock only
 * while segments transfer. Actions : Pause / Resume / Cancel per notification.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var engine: DownloadEngine? = null        // injected by the app (Binder)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        serviceAlive = true
        starting.set(false)
        attachEngineIfNeeded()
        createChannels()
        val foreground = runCatching {
            ServiceCompat.startForeground(
                this, ONGOING_ID, ongoingNotification("Préparation de la file…"),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        }.isSuccess
        if (!foreground) {
            stopSelf()
            return
        }
        scope.launch {
            runCatching {
                engine?.progress?.collectLatest { p ->
                    if (p.status == DownloadStatus.DOWNLOADING && p.taskId.isNotBlank()) {
                        runCatching { notifyProgress(p) }
                    }
                }
            }
        }
        // §service : arrêt automatique quand la file est au repos — plus de
        // notification permanente quand il ne se passe rien.
        scope.launch {
            var idleSince = 0L
            engine?.runningCount?.collectLatest { running ->
                if (running > 0) {
                    idleSince = 0L
                    acquireWakeLock()
                    return@collectLatest
                }
                releaseWakeLock()
                if (idleSince == 0L) idleSince = System.currentTimeMillis()
                kotlinx.coroutines.delay(IDLE_STOP_MS)
                if (idleSince != 0L && System.currentTimeMillis() - idleSince >= IDLE_STOP_MS) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        scope.launch {
            engine?.notifications?.collectLatest { n ->
                runCatching {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm.notify(n.taskId.hashCode(), resultNotification(n))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val taskId = intent?.getStringExtra(EXTRA_TASK_ID)
                when (DownloadServiceCommands.describe(intent?.action, taskId != null)) {
                    "start", "resume-queue" -> engine?.recoverQueue()
                    "pause" -> taskId?.let { engine?.pause(it) }
                    "resume" -> taskId?.let { engine?.resume(it) }
                    "cancel" -> taskId?.let { engine?.deleteTask(it) }
                    "pause-all" -> engine?.pauseAllActive()
                    else -> Unit
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceAlive = false
        starting.set(false)
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------- wakelock (doc 06 §8)

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock?.isHeld == true) return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "endlesssea:downloads")
            .apply { setReferenceCounted(false); acquire(30 * 60 * 1000L) }
    }

    private fun releaseWakeLock() = wakeLock?.takeIf { it.isHeld }?.release()

    // ------------------------------------------------- notifications

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Téléchargements", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Progression des téléchargements en cours" },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULTS, "Résultats", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Téléchargements terminés ou en échec" },
        )
    }

    /** §tranche15-B : toucher une notification ouvre l'application. */
    private fun openAppIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            } ?: return null
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ongoingNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("EndlessSea")
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setGroup("downloads")
            .setOngoing(true)
            .build()

    private var lastNotifyMs = 0L
    private var lastNotifyPct = -1

    private fun notifyProgress(p: dev.endlesssea.core.model.DownloadProgress) {
        val pct = (p.fraction * 100).toInt()
        // §plantage-2.0.9 : le moteur emet une progression par segment et par
        // partie. Sans ce frein, `NotificationManager.notify` etait appele
        // des centaines de fois par seconde, ce qui sature le system_server
        // (meme cause racine que la DeadSystemException ci-dessus).
        val now = System.currentTimeMillis()
        if (pct == lastNotifyPct && now - lastNotifyMs < NOTIFY_MIN_INTERVAL_MS) return
        if (now - lastNotifyMs < NOTIFY_FLOOR_MS) return
        lastNotifyMs = now
        lastNotifyPct = pct
        val n = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Téléchargement en cours")
            .setContentText(progressText(p, pct))
            .setContentIntent(openAppIntent())
            .setGroup("downloads")
            .setProgress(100, pct, p.totalBytes <= 0 && p.totalSegments <= 0)
            .setOngoing(true)
            .addAction(0, "Pause", actionIntent(ACTION_PAUSE, p.taskId))
            .addAction(0, "Tout mettre en pause", actionIntent(ACTION_PAUSE_ALL, ""))
            .addAction(0, "Annuler", actionIntent(ACTION_CANCEL, p.taskId))
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(ONGOING_ID, n) }
    }

    private fun progressText(p: dev.endlesssea.core.model.DownloadProgress, pct: Int): String {
        val remain = dev.endlesssea.core.download.formatRemaining(p.etaSeconds)?.let { " · $it" }.orEmpty()
        return if (p.totalSegments > 0) {
            "${p.completedSegments}/${p.totalSegments} segments · taille finale inconnue$remain"
        } else {
            "$pct % · ${p.speedBytesPerSec / 1024} Ko/s$remain"
        }
    }

    private fun resultNotification(n: DownloadNotice): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_RESULTS)
            .setSmallIcon(
                if (n.ok) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(n.title)
            .setContentText(n.message)
            .setContentIntent(openAppIntent())
            .setGroup("downloads")
            .setAutoCancel(true)
        // §es-118 : un échec se relance depuis la notification (reprise
        // au segment, lien expiré régénéré par le moteur si possible).
        if (!n.ok && n.taskId.isNotBlank()) {
            builder.addAction(0, "Reprendre", actionIntent(ACTION_RESUME, n.taskId))
            builder.addAction(0, "Annuler", actionIntent(ACTION_CANCEL, n.taskId))
        }
        return builder.build()
    }

    private fun actionIntent(action: String, taskId: String): PendingIntent =
        PendingIntent.getService(
            this, taskId.hashCode() + action.hashCode(),
            Intent(this, DownloadService::class.java).setAction(action).putExtra(EXTRA_TASK_ID, taskId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val CHANNEL_PROGRESS = "downloads"
        const val CHANNEL_RESULTS = "downloads_results"
        const val ONGOING_ID = 4201
        const val EXTRA_TASK_ID = "taskId"
        const val ACTION_RESUME_ALL = DownloadServiceCommands.RESUME_ALL
        const val ACTION_PAUSE = DownloadServiceCommands.PAUSE
        const val ACTION_RESUME = DownloadServiceCommands.RESUME
        const val ACTION_CANCEL = DownloadServiceCommands.CANCEL
        const val ACTION_PAUSE_ALL = DownloadServiceCommands.PAUSE_ALL
        /** §service : délai sans aucune tâche avant d'arrêter le service. */
        const val IDLE_STOP_MS = 45_000L

        /** Progression : une notification au plus toutes les 900 ms a pourcentage egal. */
        const val NOTIFY_MIN_INTERVAL_MS = 900L

        /** Plancher absolu entre deux notifications, meme si le pourcentage change. */
        const val NOTIFY_FLOOR_MS = 350L

        /**
         * §plantage-2.0.9 : `ensureService` est appele a CHAQUE operation de
         * file (ajout, pause, reprise, priorite...). Un telechargement groupe
         * de 20 episodes declenchait donc 20 `startForegroundService` en
         * rafale. Sur Android 12 (realme/ColorOS) cette rafale fait rendre au
         * systeme une `DeadSystemException` dans `handleServiceArgs`: elle
         * remonte depuis le framework, aucun `runCatching` applicatif ne peut
         * l'attraper, et l'application se ferme seule.
         *
         * On ne demarre donc le service que s'il ne tourne pas deja, et jamais
         * plus d'une fois par seconde.
         */
        private val starting = java.util.concurrent.atomic.AtomicBoolean(false)

        @Volatile
        private var lastStartMs = 0L

        @Volatile
        internal var serviceAlive = false

        fun start(context: Context, engine: DownloadEngine) {
            // Attach before start so a restarted service can recover the queue.
            attachedEngine = engine
            if (serviceAlive) return
            val now = System.currentTimeMillis()
            if (now - lastStartMs < MIN_START_INTERVAL_MS) return
            // Si un demarrage precedent n'a jamais abouti (systeme occupe,
            // restriction d'arriere-plan), on relache le verrou au bout de
            // STARTING_EXPIRY_MS : sans cela la file resterait bloquee.
            if (!starting.compareAndSet(false, true)) {
                if (now - lastStartMs < STARTING_EXPIRY_MS) return
                starting.set(true)
            }
            lastStartMs = now
            runCatching {
                val intent = Intent(context, DownloadService::class.java)
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                // Demarrage refuse (restrictions d'arriere-plan) : la file
                // continue en memoire, on ne tue pas l'application pour autant.
                starting.set(false)
                dev.endlesssea.core.diag.EsLog.e(
                    "Download", "service", "Service de telechargement non demarre",
                    it.message ?: it.javaClass.simpleName,
                )
            }
        }

        /** Intervalle minimal entre deux demandes de demarrage. */
        const val MIN_START_INTERVAL_MS = 1_000L

        /** Au-dela, un demarrage reste sans reponse est considere comme perdu. */
        const val STARTING_EXPIRY_MS = 10_000L

        /** Process-wide engine reference (binder-free scaffold). */
        var attachedEngine: DownloadEngine? = null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Engine persistence in Room guarantees recovery on next boot (doc 06 §3).
    }

    init {
        // Pick up the engine attached before the service was created.
        if (attachedEngine != null) { /* assigned in onCreate scope */ }
    }

    private fun attachEngineIfNeeded() { if (engine == null) engine = attachedEngine }
}
