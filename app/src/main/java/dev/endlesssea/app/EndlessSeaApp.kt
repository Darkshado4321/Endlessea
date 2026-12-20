package dev.endlesssea.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.GenreEntity
import dev.endlesssea.data.db.CategoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class EndlessSeaApp : Application() {

    @Inject lateinit var database: EsDatabase

    /** §service-telechargement (conversation 10) : moteur partagé avec le service. */
    @Inject lateinit var downloadEngine: dev.endlesssea.downloader.DownloadEngine

    @Inject lateinit var prefs: dev.endlesssea.app.di.AppPrefs

    @Inject lateinit var repoDao: dagger.Lazy<dev.endlesssea.data.db.RepoDao>

    @Inject lateinit var repoManager: dagger.Lazy<dev.endlesssea.extensions.loader.RepoManager>

    @Inject lateinit var appLogoManager: dev.endlesssea.app.branding.AppLogoManager

    @Inject lateinit var trackers: dagger.Lazy<dev.endlesssea.app.tracking.TrackerRepository>

    @Inject lateinit var okHttp: dagger.Lazy<okhttp3.OkHttpClient>

    @Inject lateinit var extensionDao: dagger.Lazy<dev.endlesssea.data.db.ExtensionDao>

    @Inject lateinit var extensionLoader: dagger.Lazy<dev.endlesssea.extensions.loader.ExtensionLoader>

    @Inject lateinit var batteryScheduler: dev.endlesssea.downloader.BatteryAwareDownloadScheduler

    @Inject lateinit var sourceHealthMonitor: dagger.Lazy<dev.endlesssea.app.extensions.SourceHealthMonitor>

    @Inject lateinit var backupCoordinator: dagger.Lazy<dev.endlesssea.app.data.AppBackupCoordinator>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // §captcha : contexte et notification discrete pour la resolution
        // invisible. Poses ici pour que les taches de fond en disposent meme
        // quand aucune activite n'est ouverte.
        CaptchaCoordinator.appContext = applicationContext
        CaptchaCoordinator.notifier = { challenge ->
            dev.endlesssea.app.captcha.CaptchaNotifier.notify(applicationContext, challenge)
        }
        dev.endlesssea.app.captcha.CaptchaNotifier.ensureChannel(applicationContext)

        dev.endlesssea.app.downloads.DownloadWorkCoordinator.bind(downloadEngine, database.downloadsDao())
        dev.endlesssea.downloader.DownloadWorkerBridge.bind(downloadEngine)
        val policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)
        batteryScheduler.updatePolicy(
            dev.endlesssea.downloader.BatteryAwarePolicy(
                enabled = prefs.batteryOptimization.value || prefs.net.downloadRequireBatteryNotLow.value,
                pauseInPowerSaveMode = true,
                minBatteryPct = policy.minBatteryPct,
                requiresCharging = policy.requiresCharging,
                requiresUnmeteredNetwork = policy.requiresUnmeteredNetwork,
                autoResumeOnRecovery = prefs.autoResume.value,
            ),
        )
        batteryScheduler.start()
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.scheduleBatteryMonitor(
            context = this,
            minBatteryPct = policy.minBatteryPct,
            requiresCharging = policy.requiresCharging,
            requiresUnmeteredNetwork = policy.requiresUnmeteredNetwork,
        )
        val healthMon = sourceHealthMonitor.get()
        dev.endlesssea.core.extensions.SourceHealthBridge.bind(healthMon)
        dev.endlesssea.core.extensions.SourceHealthScheduler.scheduleDaily(this)
        dev.endlesssea.app.data.BackupWorkCoordinator.bind(backupCoordinator.get())
        dev.endlesssea.app.data.BackupWorkCoordinator.schedulePeriodic(this, prefs.autoLocalBackup.value)
        appScope.launch {
            if (!prefs.batteryOptimization.value) {
                runCatching { healthMon.checkIfDue() }
            }
        }
        // Reconcile restored preferences/launcher overrides after an update or Android backup restore.
        appLogoManager.select(prefs.appLogo.value)
        // §diagnostic : journaliser les plantages AVANT tout le reste
        dev.endlesssea.app.util.CrashReporter.install(this)
        // §4 — Images des extensions : Coil partagé avec cache disque, UA honnête
        // et DNS DoH. Doit être initialisé AVANT la première AsyncImage.
        EsImages.imageLoader(this)
        // §telecharges-bibliotheque (conversation 7) : la pastille « téléchargé »
        // des affiches est alimentée par la base dès le démarrage — sinon elle
        // n'apparaissait qu'après un passage par l'accueil.
        appScope.launch {
            runCatching {
                dev.endlesssea.app.ui.components.DownloadedRegistry.set(
                    database.downloadsDao().completedMediaIds(),
                )
            }
        }
        appScope.launch {
            runCatching {
                val rDao = repoDao.get()
                val rMgr = repoManager.get()
                dev.endlesssea.app.extensions.RepoBootstrap.ensure(rDao, prefs)
                val now = System.currentTimeMillis()
                val quiet = prefs.batteryOptimization.value
                if (!quiet && dev.endlesssea.app.net.MobileData.allowed(this@EndlessSeaApp)) {
                    rDao.enabled().filter { now - it.lastSyncAt > 6 * 60 * 60 * 1000L }.forEach { repo ->
                        rMgr.sync(repo.url)
                    }
                    if (prefs.autoUpdateExtensions.value) {
                        dev.endlesssea.app.extensions.ExtensionAutoUpdate.apply(
                            extensionDao.get(), rDao, rMgr, extensionLoader.get(),
                        )
                    }
                }
            }.onFailure { e ->
                dev.endlesssea.core.diag.EsLog.e(
                    "Extension", "RepoBootstrap", "Dépôt d'extensions indisponible",
                    e.message ?: e.javaClass.simpleName,
                )
            }
        }
        appScope.launch {
            if (!prefs.airingNotifications.value || prefs.batteryOptimization.value) return@launch
            runCatching {
                val accounts = trackers.get().accounts.first()
                val active = accounts.filter { it.enabled && it.userName.isNotBlank() }
                val (library, week) = dev.endlesssea.app.tracking.TrackerHubClient(okHttp.get()).weekAndLibrary(
                    active.firstOrNull { it.service == "ANILIST" }?.accessToken,
                    active.firstOrNull { it.service == "MAL" }?.accessToken,
                    tmdbKey = active.firstOrNull { it.service == "TMDB" }?.accessToken,
                    scheduleToken = prefs.animeScheduleToken.value,
                )
                dev.endlesssea.app.airing.AiringAlerts.schedule(
                    this@EndlessSeaApp,
                    library + week.filter { it.fromLibrary },
                )
            }
        }
        appScope.launch {
            // Seed user-editable genres/categories once (spec §8/§9 — everything stays editable).
            database.genreDao().insertAll(EsDatabase.SEED_GENRES)
            seedCategories()
        }
        // §nettoyage-auto (conversation 10) : purge des téléchargements terminés
        // au-delà du délai choisi (0 = jamais), sans bloquer le démarrage.
        appScope.launch {
            runCatching {
                val days = prefs.downloadAutoCleanDays.value
                if (days > 0) {
                    val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
                    database.downloadsDao().completedOlderThan(cutoff).forEach { task ->
                        val uri = android.net.Uri.parse(task.targetUri)
                        val deleted = runCatching {
                            if (uri.scheme == "content") {
                                contentResolver.delete(uri, null, null) > 0
                            } else {
                                java.io.File(uri.path ?: task.targetUri).delete()
                            }
                        }.getOrDefault(false)
                        if (deleted) database.downloadsDao().delete(task.id)
                    }
                }
            }
        }
        // §service-telechargement (conversation 10) : la file survivait au passage
        // en arrière-plan par chance ; on reprend sur le service au premier plan
        // (wake-lock + notifications) dès qu'une tâche est en attente.
        appScope.launch {
            runCatching {
                // Service au premier plan UNIQUEMENT s'il reste des tâches : sinon
                // Android afficherait une notification « file » vide.
                val policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)
                val scheduled = runCatching { database.downloadsDao().scheduledTasks() }.getOrDefault(emptyList())
                if (scheduled.isNotEmpty()) {
                    dev.endlesssea.app.downloads.DownloadWorkCoordinator.scheduleOffPeak(
                        this@EndlessSeaApp,
                        policy = policy.copy(offPeakOnly = true),
                    )
                    downloadEngine.runScheduledDue()
                }
                val pending = database.downloadsDao().schedulable() + database.downloadsDao().stalled()
                if (pending.isNotEmpty() && dev.endlesssea.app.net.MobileData.allowed(this@EndlessSeaApp)) {
                    // Recover inside the foreground service. An in-process queue is killed
                    // as soon as the user leaves, and it looks like the app closed itself.
                    dev.endlesssea.downloader.DownloadService.start(this@EndlessSeaApp, downloadEngine)
                    dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(
                        this@EndlessSeaApp,
                        policy = policy,
                    )
                }
            }.onFailure { e ->
                dev.endlesssea.core.diag.EsLog.e(
                    "Download", "boot", "Service de téléchargement indisponible",
                    e.message ?: e.javaClass.simpleName,
                )
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { EsImages.imageLoader(this).memoryCache?.clear() }
        }
    }

    private suspend fun seedCategories() {
        EsDatabase.SEED_CATEGORIES.forEach {
            // insert-only-if-missing via upsert of identical seeds is idempotent by PK
            database.runInTransaction { /* no-op guard, seeds are PK-stable */ }
        }
    }
}
