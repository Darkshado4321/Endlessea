package dev.endlesssea.app.downloads

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.downloader.DownloadEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.lang.ref.WeakReference

/**
 * Pont léger entre le moteur Hilt ([DownloadEngine] + [DownloadsDao]) et [WorkManager],
 * sans modifier l'initialiseur par défaut de WorkManager.
 */
object DownloadWorkCoordinator {
    const val UNIQUE_WORK_NAME = "endless_sea_active_downloads"
    const val TAG_ACTIVE_DOWNLOADS = "active_downloads_tracker"

    const val KEY_ACTIVE_COUNT = "active_count"
    const val KEY_QUEUED_COUNT = "queued_count"
    const val KEY_PAUSED_COUNT = "paused_count"
    const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
    const val KEY_EXPECTED_BYTES = "expected_bytes"
    const val KEY_PROGRESS_PERCENT = "progress_percent"
    const val KEY_SPEED_BPS = "speed_bps"
    const val KEY_CURRENT_TITLE = "current_title"
    const val KEY_STATUS_LABEL = "status_label"

    @Volatile
    private var engineRef: WeakReference<DownloadEngine>? = null

    @Volatile
    private var daoRef: WeakReference<DownloadsDao>? = null

    fun bind(engine: DownloadEngine, dao: DownloadsDao) {
        engineRef = WeakReference(engine)
        daoRef = WeakReference(dao)
    }

    internal fun engine(): DownloadEngine? = engineRef?.get()
    internal fun dao(): DownloadsDao? = daoRef?.get()

    fun enqueueOrRefresh(
        context: Context,
        policy: dev.endlesssea.downloader.DownloadConstraintPolicy,
    ) {
        runCatching {
            val constraints = policy.toWorkManagerConstraints(enforceBatteryAndCharging = true)
            val request = OneTimeWorkRequestBuilder<ActiveDownloadsWorker>()
                .setConstraints(constraints)
                .addTag(TAG_ACTIVE_DOWNLOADS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
            dev.endlesssea.downloader.DownloadConstraintScheduler.applyPolicy(
                context = context,
                policy = policy,
                hasWaitingTasks = true,
            )
        }
    }

    fun enqueueOrRefresh(context: Context, wifiOnly: Boolean = true) {
        enqueueOrRefresh(
            context = context,
            policy = dev.endlesssea.downloader.DownloadConstraintPolicy(
                requiresUnmeteredNetwork = wifiOnly,
            ),
        )
    }

    fun scheduleBatteryMonitor(
        context: Context,
        minBatteryPct: Int = 15,
        requiresCharging: Boolean = false,
        requiresUnmeteredNetwork: Boolean = true,
    ) {
        dev.endlesssea.downloader.LowBatteryDownloadPauseWorker.scheduleMonitor(
            context = context,
            minBatteryPct = minBatteryPct,
            requiresCharging = requiresCharging,
            requiresUnmeteredNetwork = requiresUnmeteredNetwork,
        )
    }

    fun scheduleOffPeak(
        context: Context,
        policy: dev.endlesssea.downloader.DownloadConstraintPolicy,
    ) {
        dev.endlesssea.downloader.OffPeakDownloadWorker.schedule(context, policy)
    }

    fun scheduleOffPeak(
        context: Context,
        wifiOnly: Boolean = true,
        startHour: Int = dev.endlesssea.downloader.OffPeakDownloadWorker.DEFAULT_START_HOUR,
        endHour: Int = dev.endlesssea.downloader.OffPeakDownloadWorker.DEFAULT_END_HOUR,
    ) {
        dev.endlesssea.downloader.OffPeakDownloadWorker.schedule(
            context = context,
            wifiOnly = wifiOnly,
            startHour = startHour,
            endHour = endHour,
        )
    }
}

/**
 * Worker [WorkManager] dédié au suivi temps réel de la file de téléchargements actifs.
 * Publie des snapshots [setProgress] tant que des tâches sont en cours, en file ou en sonde.
 */
class ActiveDownloadsWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = DownloadWorkCoordinator.dao() ?: return Result.success()
        val engine = DownloadWorkCoordinator.engine() ?: return Result.success()

        // Laisse quelques instants au moteur pour amorcer une tâche fraîchement mise en file.
        var idleTicks = 0
        while (!isStopped) {
            val activeTasks = runCatching { dao.observeActive().first() }.getOrDefault(emptyList())
            val progressMap = runCatching { engine.progressByTask.first() }.getOrDefault(emptyMap())

            val downloading = activeTasks.filter {
                it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.PROBING.name
            }
            val queued = activeTasks.filter { it.status == DownloadStatus.QUEUED.name }
            val paused = activeTasks.filter { it.status == DownloadStatus.PAUSED.name }

            var totalDownloaded = 0L
            var totalExpected = 0L
            var totalSpeed = 0L

            activeTasks.forEach { task ->
                val live = progressMap[task.id]
                val expected = (live?.totalBytes ?: 0L).takeIf { it > 0L } ?: task.totalBytes
                val downloaded = live?.downloadedBytes ?: 0L
                if (expected > 0L) totalExpected += expected
                totalDownloaded += downloaded.coerceAtLeast(0L)
                if (task.status == DownloadStatus.DOWNLOADING.name) {
                    totalSpeed += (live?.speedBytesPerSec ?: 0L).coerceAtLeast(0L)
                }
            }

            val percent = when {
                totalExpected > 0L -> ((totalDownloaded * 100L) / totalExpected).toInt().coerceIn(0, 100)
                downloading.isNotEmpty() -> {
                    val avg = downloading.mapNotNull { progressMap[it.id]?.fraction }
                        .filter { it.isFinite() && it >= 0f }
                        .average()
                    if (avg.isNaN()) 0 else (avg * 100.0).toInt().coerceIn(0, 100)
                }
                else -> 0
            }

            val primaryTitle = (downloading.firstOrNull() ?: queued.firstOrNull() ?: paused.firstOrNull())
                ?.fileName
                ?.removeSuffix(".part")
                .orEmpty()

            val statusLabel = when {
                downloading.isNotEmpty() -> "Téléchargement actif"
                queued.isNotEmpty() -> "En file d'attente"
                paused.any { it.error == "off_peak_wait" } -> "Programmé (heures creuses)"
                paused.any { it.error == "low_battery" } -> "En pause (batterie faible)"
                paused.isNotEmpty() -> "En pause"
                else -> "Terminé"
            }

            setProgress(
                workDataOf(
                    DownloadWorkCoordinator.KEY_ACTIVE_COUNT to downloading.size,
                    DownloadWorkCoordinator.KEY_QUEUED_COUNT to queued.size,
                    DownloadWorkCoordinator.KEY_PAUSED_COUNT to paused.size,
                    DownloadWorkCoordinator.KEY_DOWNLOADED_BYTES to totalDownloaded,
                    DownloadWorkCoordinator.KEY_EXPECTED_BYTES to totalExpected,
                    DownloadWorkCoordinator.KEY_PROGRESS_PERCENT to percent,
                    DownloadWorkCoordinator.KEY_SPEED_BPS to totalSpeed,
                    DownloadWorkCoordinator.KEY_CURRENT_TITLE to primaryTitle,
                    DownloadWorkCoordinator.KEY_STATUS_LABEL to statusLabel,
                ),
            )

            // §chantier-M : file en attente sans rien d'actif (hors ligne,
            // contraintes non remplies) — avant, la boucle tournait sans
            // fin. On publie l'état puis on s'arrête ; un nouvel enqueue
            // relancera le suivi quand une tâche démarrera vraiment.
            if (downloading.isEmpty()) {
                idleTicks++
                if (idleTicks >= if (queued.isEmpty()) 3 else 45) break
            } else {
                idleTicks = 0
            }
            delay(650)
        }
        return Result.success()
    }
}
