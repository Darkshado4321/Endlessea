package dev.endlesssea.downloader

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Battery & network optimization profiles for background WorkManager downloads.
 */
enum class DownloadPowerProfile(val id: String, val label: String) {
    BATTERY_SAVER("battery_saver", "Économie batterie"),
    BALANCED("balanced", "Équilibré"),
    PERFORMANCE("performance", "Performance max"),
    CUSTOM("custom", "Personnalisé");

    companion object {
        fun of(id: String?): DownloadPowerProfile =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Centralized WorkManager constraints policy for background download execution.
 */
data class DownloadConstraintPolicy(
    val requiresUnmeteredNetwork: Boolean = true,
    val requiresCharging: Boolean = false,
    val requiresBatteryNotLow: Boolean = true,
    val requiresStorageNotLow: Boolean = true,
    val minBatteryPct: Int = LowBatteryDownloadPauseWorker.DEFAULT_MIN_BATTERY_PCT,
    val offPeakOnly: Boolean = false,
    val offPeakStartHour: Int = OffPeakDownloadWorker.DEFAULT_START_HOUR,
    val offPeakEndHour: Int = OffPeakDownloadWorker.DEFAULT_END_HOUR,
    val powerProfile: DownloadPowerProfile = DownloadPowerProfile.BALANCED,
) {
    fun toWorkManagerConstraints(enforceBatteryAndCharging: Boolean = true): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(
                if (requiresUnmeteredNetwork) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresCharging(enforceBatteryAndCharging && requiresCharging)
            .setRequiresBatteryNotLow(enforceBatteryAndCharging && requiresBatteryNotLow)
            .setRequiresStorageNotLow(requiresStorageNotLow)
            .build()
    }

    fun activeConstraintLabels(): List<String> = buildList {
        add(if (requiresUnmeteredNetwork) "Wi-Fi non mesuré" else "Réseau mobile autorisé")
        if (requiresCharging) add("En charge requise")
        if (requiresBatteryNotLow) add("Batterie ≥ ${minBatteryPct.coerceIn(5, 50)} %")
        if (requiresStorageNotLow) add("Stockage suffisant")
        if (offPeakOnly) add("${offPeakStartHour.coerceIn(0, 23)}h–${offPeakEndHour.coerceIn(0, 23)}h")
    }

    companion object {
        fun forProfile(
            profile: DownloadPowerProfile,
            offPeakOnly: Boolean = false,
            startHour: Int = OffPeakDownloadWorker.DEFAULT_START_HOUR,
            endHour: Int = OffPeakDownloadWorker.DEFAULT_END_HOUR,
        ): DownloadConstraintPolicy = when (profile) {
            DownloadPowerProfile.BATTERY_SAVER -> DownloadConstraintPolicy(
                requiresUnmeteredNetwork = true,
                requiresCharging = true,
                requiresBatteryNotLow = true,
                requiresStorageNotLow = true,
                minBatteryPct = 25,
                offPeakOnly = offPeakOnly,
                offPeakStartHour = startHour,
                offPeakEndHour = endHour,
                powerProfile = profile,
            )
            DownloadPowerProfile.BALANCED -> DownloadConstraintPolicy(
                requiresUnmeteredNetwork = true,
                requiresCharging = false,
                requiresBatteryNotLow = true,
                requiresStorageNotLow = true,
                minBatteryPct = 15,
                offPeakOnly = offPeakOnly,
                offPeakStartHour = startHour,
                offPeakEndHour = endHour,
                powerProfile = profile,
            )
            DownloadPowerProfile.PERFORMANCE -> DownloadConstraintPolicy(
                requiresUnmeteredNetwork = false,
                requiresCharging = false,
                requiresBatteryNotLow = false,
                requiresStorageNotLow = true,
                minBatteryPct = 5,
                offPeakOnly = offPeakOnly,
                offPeakStartHour = startHour,
                offPeakEndHour = endHour,
                powerProfile = profile,
            )
            DownloadPowerProfile.CUSTOM -> DownloadConstraintPolicy(
                offPeakOnly = offPeakOnly,
                offPeakStartHour = startHour,
                offPeakEndHour = endHour,
                powerProfile = profile,
            )
        }
    }
}

/**
 * Constraint-gated WorkManager worker that wakes up only when the OS confirms
 * network (unmetered/connected), charging, battery-not-low, and storage-not-low
 * constraints are satisfied, avoiding battery-draining polling loops.
 */
class ConstrainedDownloadResumeWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val engine = DownloadWorkerBridge.engine() ?: return Result.retry()
        engine.resumeConstrainedTasks()
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "endless_sea_constrained_download_resume"
        const val TAG_CONSTRAINED_DOWNLOAD = "constrained_download_resume"
        const val KEY_PROFILE = "power_profile"

        fun buildRequest(policy: DownloadConstraintPolicy): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<ConstrainedDownloadResumeWorker>()
                .setConstraints(policy.toWorkManagerConstraints(enforceBatteryAndCharging = true))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_PROFILE to policy.powerProfile.id))
                .addTag(TAG_CONSTRAINED_DOWNLOAD)
                .build()

        fun schedule(context: Context, policy: DownloadConstraintPolicy) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        buildRequest(policy),
                    )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}

/**
 * Coordinates battery guard, off-peak scheduling, and OS-constraint resume workers in :downloader.
 */
object DownloadConstraintScheduler {
    fun applyPolicy(
        context: Context,
        policy: DownloadConstraintPolicy,
        hasWaitingTasks: Boolean = true,
    ) {
        LowBatteryDownloadPauseWorker.scheduleMonitor(
            context = context,
            minBatteryPct = policy.minBatteryPct,
            requiresCharging = policy.requiresCharging,
            requiresUnmeteredNetwork = policy.requiresUnmeteredNetwork,
        )
        if (hasWaitingTasks) {
            ConstrainedDownloadResumeWorker.schedule(context, policy)
        } else {
            ConstrainedDownloadResumeWorker.cancel(context)
        }
        if (policy.offPeakOnly) {
            OffPeakDownloadWorker.schedule(context, policy)
        }
    }
}
