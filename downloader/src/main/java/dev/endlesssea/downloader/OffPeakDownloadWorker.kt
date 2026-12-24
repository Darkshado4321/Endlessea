package dev.endlesssea.downloader

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that launches downloads scheduled for off-peak hours
 * once the target window opens.
 */
class OffPeakDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // §chantier-M : hors-ligne strict lu depuis la préférence
        // persistée (ce module ne connaît pas AppPrefs) — les tâches
        // programmées restent en attente, sans échec en boucle.
        val strictOffline = applicationContext
            .getSharedPreferences("endless_sea_prefs", Context.MODE_PRIVATE)
            .getBoolean("dl_strict_offline", false)
        if (strictOffline) return Result.success()
        val engine = DownloadWorkerBridge.engine() ?: return Result.retry()
        engine.runScheduledDue()
        return Result.success()
    }

    companion object {
        const val DEFAULT_START_HOUR = 23
        const val DEFAULT_END_HOUR = 7
        const val UNIQUE_WORK_NAME = "endless_sea_off_peak_downloads"
        const val TAG_OFF_PEAK = "off_peak_downloads"
        const val KEY_START_HOUR = "start_hour"
        const val KEY_END_HOUR = "end_hour"

        fun isHourInOffPeakWindow(
            hourOfDay: Int,
            startHour: Int = DEFAULT_START_HOUR,
            endHour: Int = DEFAULT_END_HOUR,
        ): Boolean {
            val h = hourOfDay.coerceIn(0, 23)
            val s = startHour.coerceIn(0, 23)
            val e = endHour.coerceIn(0, 23)
            if (s == e) return true
            return if (s < e) {
                h in s until e
            } else {
                h >= s || h < e
            }
        }

        fun computeDelayMsUntilOffPeak(
            nowEpochMs: Long = System.currentTimeMillis(),
            startHour: Int = DEFAULT_START_HOUR,
            endHour: Int = DEFAULT_END_HOUR,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long {
            val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), zone)
            val s = startHour.coerceIn(0, 23)
            val e = endHour.coerceIn(0, 23)
            if (isHourInOffPeakWindow(now.hour, s, e)) return 0L
            var candidate = now.withHour(s).withMinute(0).withSecond(0).withNano(0)
            if (!candidate.isAfter(now)) {
                candidate = candidate.plusDays(1)
            }
            return (candidate.toInstant().toEpochMilli() - nowEpochMs).coerceAtLeast(0L)
        }

        fun nextTriggerEpochMs(
            nowEpochMs: Long = System.currentTimeMillis(),
            startHour: Int = DEFAULT_START_HOUR,
            endHour: Int = DEFAULT_END_HOUR,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Long = nowEpochMs + computeDelayMsUntilOffPeak(nowEpochMs, startHour, endHour, zone)

        fun buildRequest(
            policy: DownloadConstraintPolicy,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): androidx.work.OneTimeWorkRequest {
            val delayMs = computeDelayMsUntilOffPeak(
                nowEpochMs = nowEpochMs,
                startHour = policy.offPeakStartHour,
                endHour = policy.offPeakEndHour,
            )
            return OneTimeWorkRequestBuilder<OffPeakDownloadWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(policy.toWorkManagerConstraints(enforceBatteryAndCharging = true))
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .setInputData(
                    workDataOf(
                        KEY_START_HOUR to policy.offPeakStartHour,
                        KEY_END_HOUR to policy.offPeakEndHour,
                    ),
                )
                .addTag(TAG_OFF_PEAK)
                .build()
        }

        fun schedule(
            context: Context,
            policy: DownloadConstraintPolicy,
            nowEpochMs: Long = System.currentTimeMillis(),
        ) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        buildRequest(policy, nowEpochMs),
                    )
            }
        }

        fun schedule(
            context: Context,
            wifiOnly: Boolean = true,
            startHour: Int = DEFAULT_START_HOUR,
            endHour: Int = DEFAULT_END_HOUR,
            nowEpochMs: Long = System.currentTimeMillis(),
            requiresCharging: Boolean = false,
            requiresBatteryNotLow: Boolean = true,
            requiresStorageNotLow: Boolean = true,
        ) {
            schedule(
                context = context,
                policy = DownloadConstraintPolicy(
                    requiresUnmeteredNetwork = wifiOnly,
                    requiresCharging = requiresCharging,
                    requiresBatteryNotLow = requiresBatteryNotLow,
                    requiresStorageNotLow = requiresStorageNotLow,
                    offPeakOnly = true,
                    offPeakStartHour = startHour,
                    offPeakEndHour = endHour,
                ),
                nowEpochMs = nowEpochMs,
            )
        }
    }
}
