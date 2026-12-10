package dev.endlesssea.app.extensions

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Pont léger entre [SourceHealthMonitor] (Hilt) et [SourceHealthWorker] (WorkManager).
 */
object SourceHealthWorkerBridge {
    private val ref = AtomicReference<SourceHealthMonitor?>(null)

    fun bind(monitor: SourceHealthMonitor) {
        ref.set(monitor)
    }

    internal fun monitor(): SourceHealthMonitor? = ref.get()
}

/**
 * Contrôle quotidien automatique en arrière-plan de la santé des sources activées
 * (recherche + résolution de liens).
 */
class SourceHealthWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val monitor = SourceHealthWorkerBridge.monitor() ?: return Result.success()
        if (!dev.endlesssea.app.net.MobileData.allowed(applicationContext)) return Result.retry()
        return runCatching {
            monitor.checkAllEnabled()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}

object SourceHealthScheduler {
    private const val UNIQUE_WORK_NAME = "endlesssea_source_health_daily"

    fun scheduleDaily(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<SourceHealthWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
        }
    }
}
