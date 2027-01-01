package dev.endlesssea.app.torrent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dev.endlesssea.core.diag.DiagnosticRedactor
import dev.endlesssea.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit

object TorrentHub {
    private val _state = MutableStateFlow(TorrentProgress())
    val state: StateFlow<TorrentProgress> = _state
    @Volatile var session: TorrentSession? = null

    fun update(value: TorrentProgress) { _state.value = value }
    fun clear() { _state.value = TorrentProgress() }
}

class TorrentService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startForeground(NOTIF, note("Préparation du torrent"))
        when (intent?.action) {
            ACTION_STOP -> {
                TorrentHub.session?.cancel()
                job?.cancel()
                TorrentHub.update(TorrentHub.state.value.copy(phase = "Arrêté", finished = false))
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
            ACTION_START -> startDownload(intent)
        }
        return START_NOT_STICKY
    }

    private fun startDownload(intent: Intent) {
        // §chantier-M : un torrent parle à des pairs publics (DHT, trackers,
        // sockets directs) — aucun ne passe par l'intercepteur OkHttp. En
        // hors-ligne strict, refus net et visible plutôt qu'un contournement.
        if (dev.endlesssea.app.net.MobileData.strictOffline(this)) {
            TorrentHub.update(
                TorrentProgress(
                    phase = "Arrêté",
                    error = "Mode hors-ligne strict : torrent non démarré. " +
                        "Désactivez-le dans Téléchargements pour reprendre.",
                ),
            )
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return
        }
        // Annuler aussi la session : annuler le seul job laissait l'ancien
        // téléchargement écrire dans le même dossier que le nouveau.
        TorrentHub.session?.cancel()
        job?.cancel()
        val allowMobile = intent.getBooleanExtra(EXTRA_MOBILE, false)
        val magnet = intent.getStringExtra(EXTRA_MAGNET)
        val path = intent.getStringExtra(EXTRA_FILE)
        job = scope.launch {
            // Client partagé : intercepteur hors-ligne strict, cookies, DNS.
            val http = dev.endlesssea.core.net.HttpClients.baseBuilder()
                .callTimeout(30, TimeUnit.SECONDS).build()
            val dest = File(getExternalFilesDir(null), "torrents").apply { mkdirs() }
            val session = TorrentSession(http, dest)
            TorrentHub.session = session
            try {
                val meta = when {
                    !magnet.isNullOrBlank() -> {
                        TorrentHub.update(TorrentProgress(phase = "Recherche des métadonnées du magnet"))
                        resolveMagnet(http, magnet) { TorrentHub.update(it) }
                    }
                    !path.isNullOrBlank() -> {
                        val file = File(path)
                        if (file.length() > TorrentLimits.TORRENT_FILE_MAX_BYTES) {
                            error("Fichier torrent trop volumineux")
                        }
                        parseTorrent(file.readBytes())
                    }
                    else -> error("Aucun torrent fourni")
                }
                val preferred = magnet?.let { runCatching { parseMagnet(it).fileIndex }.getOrNull() }
                session.run(
                    meta = meta,
                    allowMobile = allowMobile,
                    onWifi = isWifi(this@TorrentService),
                    preferredFileIndex = preferred,
                    isNetworkAllowed = { allowMobile || isWifi(this@TorrentService) },
                ) { progress ->
                    TorrentHub.update(progress)
                    val label = if (progress.error != null) "Torrent en pause ou en échec — ouvre EndlessSea" else "${progress.phase} · ${percent(progress)}"
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIF, note(label))
                }
            } catch (e: Exception) {
                TorrentHub.update(TorrentProgress(error = DiagnosticRedactor.redactMessage(e.message).ifBlank { "Torrent impossible" }))
            } finally {
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) != null) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Torrents personnels", NotificationManager.IMPORTANCE_LOW))
    }

    private fun note(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Torrent personnel")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "endlesssea_torrent"
        private const val NOTIF = 44
        private const val ACTION_START = "dev.endlesssea.torrent.START"
        private const val ACTION_STOP = "dev.endlesssea.torrent.STOP"
        private const val EXTRA_MAGNET = "magnet"
        private const val EXTRA_FILE = "file"
        private const val EXTRA_MOBILE = "mobile"

        fun start(context: Context, magnet: String?, file: String?, allowMobile: Boolean) {
            val intent = Intent(context, TorrentService::class.java).setAction(ACTION_START)
                .putExtra(EXTRA_MAGNET, magnet)
                .putExtra(EXTRA_FILE, file)
                .putExtra(EXTRA_MOBILE, allowMobile)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TorrentService::class.java).setAction(ACTION_STOP))
        }
    }
}

internal fun isWifi(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}

private fun percent(progress: TorrentProgress): String {
    if (progress.totalBytes <= 0) return progress.phase
    return "${(100 * progress.doneBytes / progress.totalBytes).toInt()} %"
}
