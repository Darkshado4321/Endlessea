package dev.endlesssea.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.endlesssea.core.diag.EsLog
import java.lang.ref.WeakReference
import java.util.concurrent.TimeUnit

/**
 * Pont entre [AppBackupCoordinator] (Hilt) et [WorkManager] pour assurer
 * la rotation périodique en arrière-plan des instantanés JSON v2.
 */
object BackupWorkCoordinator {
    private const val UNIQUE_PERIODIC_BACKUP = "endless_sea_periodic_backup_v2"

    @Volatile
    private var coordinatorRef: WeakReference<AppBackupCoordinator>? = null

    fun bind(coordinator: AppBackupCoordinator) {
        coordinatorRef = WeakReference(coordinator)
    }

    internal fun coordinator(): AppBackupCoordinator? = coordinatorRef?.get()

    fun schedulePeriodic(context: Context, enabled: Boolean) {
        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_PERIODIC_BACKUP)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<BackupWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_BACKUP,
                ExistingPeriodicWorkPolicy.UPDATE,
                req,
            )
        }.onFailure { err ->
            EsLog.w("Backup", "BackupWorker", "Planification WorkManager ignorée: ${err.message}")
        }
    }
}

class BackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val coordinator = BackupWorkCoordinator.coordinator() ?: return Result.success()
        runCatching {
            coordinator.backupIfDue(maxAgeMs = 11L * 3_600_000L)
        }.onFailure { err ->
            EsLog.w("Backup", "BackupWorker", "Sauvegarde périodique différée: ${err.message}")
            // §tranche15-E : échec dit à l'utilisateur (réglable), sans
            // aucun détail de contenu dans la notification.
            dev.endlesssea.app.sys15.NotificationCenter.post(
                applicationContext,
                dev.endlesssea.app.sys15.NotificationPolicy.Kind.BACKUP,
                notificationId = 0xBAC,
                title = "Sauvegarde automatique en échec",
                text = "La copie périodique n'a pas pu être écrite. " +
                    "Ouvrez Réglages → Données pour vérifier le dossier.",
            )
            return Result.retry()
        }
        return Result.success()
    }
}
