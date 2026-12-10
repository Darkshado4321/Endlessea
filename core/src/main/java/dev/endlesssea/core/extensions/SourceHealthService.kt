package dev.endlesssea.core.extensions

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

enum class SourceHealthStatus {
    UNKNOWN,
    CHECKING,
    HEALTHY,
    DEGRADED,
    DOWN,
}

data class SourceHealthReport(
    val pkg: String,
    val name: String,
    val status: SourceHealthStatus,
    val latencyMs: Long = 0L,
    val catalogItems: Int = 0,
    val searchOk: Boolean = false,
    val linksCount: Int = 0,
    val detail: String = "",
    val checkedAtMs: Long = System.currentTimeMillis(),
    val lastLinksProbeAtMs: Long = 0L,
)

/**
 * Contrat implémenté par le moniteur concret côté `:app` afin que `:core` puisse
 * exécuter la vérification quotidienne WorkManager sans dépendre du module `:data` ou `:extensions-loader`.
 */
interface SourceHealthChecker {
    suspend fun runScheduledCheck(): Boolean
}

/**
 * Pont thread-safe entre le moniteur Hilt de l'application et [SourceHealthWorker] dans `:core`.
 */
object SourceHealthBridge {
    private val ref = AtomicReference<SourceHealthChecker?>(null)

    fun bind(checker: SourceHealthChecker) {
        ref.set(checker)
    }

    fun checker(): SourceHealthChecker? = ref.get()
}

/**
 * Worker quotidien (toutes les 24 h, réseau connecté + batterie suffisante) chargé de
 * tester la santé des sources par rotation.
 */
class SourceHealthWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val checker = SourceHealthBridge.checker() ?: return Result.success()
        return runCatching {
            val executed = checker.runScheduledCheck()
            if (executed) Result.success() else Result.retry()
        }.getOrElse {
            Result.retry()
        }
    }
}

object SourceHealthScheduler {
    const val UNIQUE_WORK_NAME = "endlesssea_source_health_daily"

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
