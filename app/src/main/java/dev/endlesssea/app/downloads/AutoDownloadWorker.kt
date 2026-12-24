package dev.endlesssea.app.downloads

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * §es-113 — passe automatique en arrière-plan, **opt-in explicite**
 * (réglage « Passe en arrière-plan », défaut inactif).
 *
 * Période 6 h, contraintes : réseau non mesuré si « Wi-Fi uniquement »
 * (défaut), sinon réseau quelconque ; batterie non faible. La passe
 * elle-même est bornée par [AutoDownloadRunner] (séries interrogées,
 * timeouts, plafond de mise en file) et ne fait rien si l'opt-in a été
 * retiré ou si le hors-ligne strict (§es-117) est actif — dans ce cas le
 * travail se termine en succès sans réessai agressif : la prochaine
 * période réévaluera. Aucune télémétrie, aucun service hébergé.
 */
class AutoDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entryPoint = runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                applicationContext,
                AutoDownloadEntryPoint::class.java,
            )
        }.getOrNull() ?: return Result.success()
        val prefs = entryPoint.prefs()
        if (!prefs.net.autoDownloadBackground.value) return Result.success()
        if (prefs.net.strictOffline.value) return Result.success()
        if (prefs.net.autoDownloadSeries.value.isEmpty() &&
            prefs.net.autoDownloadCategories.value.isEmpty() &&
            !prefs.net.autoDeleteWatchedDownloads.value
        ) {
            return Result.success()
        }
        // Échec réel = retry WorkManager avec backoff, pas un succès avalé.
        return runCatching { entryPoint.runner().runPass() }
            .fold(
                onSuccess = { result ->
                    if (result.failures > 0) Result.retry() else Result.success()
                },
                onFailure = { Result.retry() },
            )
    }
}

object AutoDownloadWork {

    const val UNIQUE_WORK_NAME = "endless_sea_auto_download"
    const val PERIOD_HOURS = 6L

    /**
     * (Re)programme ou annule la passe selon l'opt-in. Appelé quand le
     * réglage change et à l'ouverture de l'écran Téléchargements (pour
     * réaligner les contraintes Wi-Fi après un changement de réglage).
     */
    fun sync(context: Context, enabled: Boolean, wifiOnly: Boolean) {
        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return@runCatching
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
                )
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoDownloadWorker>(
                PERIOD_HOURS, TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .addTag(UNIQUE_WORK_NAME)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
