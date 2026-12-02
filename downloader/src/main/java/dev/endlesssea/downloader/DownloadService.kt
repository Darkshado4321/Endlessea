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
 * Starts on first active task, self-stops after idle; holds a partial wakelock only
 * while segments transfer. Actions: Pause / Resume / Cancel per notification.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var engine: DownloadEngine? = null        // injected by the app (Binder)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
            engine?.progress?.collectLatest { p ->
                if (p.status == DownloadStatus.DOWNLOADING && p.taskId.isNotBlank()) {
                    notifyProgress(p)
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
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(n.taskId.hashCode(), resultNotification(n))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch(Dispatchers.IO) {
            runCatching {
                when (intent?.action) {
                    null, ACTION_RESUME_ALL -> engine?.recoverQueue()
                    ACTION_PAUSE -> intent.getStringExtra(EXTRA_TASK_ID)?.let { engine?.pause(it) }
                    ACTION_RESUME -> intent.getStringExtra(EXTRA_TASK_ID)?.let { engine?.resume(it) }
                    ACTION_CANCEL -> intent.getStringExtra(EXTRA_TASK_ID)?.let { engine?.cancel(it) }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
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
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULTS, "Résultats", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun ongoingNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Endless Sea")
            .setContentText(text)
            .setOngoing(true)
            .build()

    private fun notifyProgress(p: dev.endlesssea.core.model.DownloadProgress) {
        val pct = (p.fraction * 100).toInt()
        val n = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Téléchargement en cours")
            .setContentText(progressText(p, pct))
            .setProgress(100, pct, p.totalBytes <= 0 && p.totalSegments <= 0)
            .setOngoing(true)
            .addAction(0, "Pause", actionIntent(ACTION_PAUSE, p.taskId))
            .addAction(0, "Annuler", actionIntent(ACTION_CANCEL, p.taskId))
            .build()
        getSystemService(NotificationManager::class.java).notify(ONGOING_ID, n)
    }

    private fun progressText(p: dev.endlesssea.core.model.DownloadProgress, pct: Int): String {
        val remain = dev.endlesssea.core.download.formatRemaining(p.etaSeconds)?.let { " · $it" }.orEmpty()
        return if (p.totalSegments > 0) {
            "${p.completedSegments}/${p.totalSegments} segments · taille finale inconnue$remain"
        } else {
            "$pct % · ${p.speedBytesPerSec / 1024} Ko/s$remain"
        }
    }

    private fun resultNotification(n: DownloadNotice): Notification =
        NotificationCompat.Builder(this, CHANNEL_RESULTS)
            .setSmallIcon(
                if (n.ok) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(n.title)
            .setContentText(n.message)
            .setAutoCancel(true)
            .build()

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
        /** §service : délai sans aucune tâche avant d'arrêter le service. */
        const val IDLE_STOP_MS = 45_000L

        fun start(context: Context, engine: DownloadEngine) {
            // Attach before start so a restarted service can recover the queue.
            attachedEngine = engine
            val intent = Intent(context, DownloadService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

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
