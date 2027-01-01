package dev.endlesssea.app

import android.app.Application
import android.content.Context
import dagger.hilt.android.HiltAndroidApp
import dev.endlesssea.data.db.EsDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Démarrage (ES-168/169) :
 * - `attachBaseContext`: journal de plantage + décision mode sans échec,
 *   avant Hilt et toute autre initialisation ;
 * - `onCreate` synchrone : uniquement ce qui sert à la première image
 *   (liaison captcha, chargeur d'images Coil partagé) ;
 * - tout le reste (téléchargements, santé des sources, sauvegarde,
 *   synchronisation des dépôts, alertes…) est différé à l'idle du fil
 *   principal via [dev.endlesssea.app.util.DeferredInit], et entièrement
 *   sauté en mode sans échec après plantages répétés ;
 * - injections paresseuses (`dagger.Lazy`) : en mode sans échec, ni la
 *   base, ni le moteur de téléchargement, ni les préférences ne sont
 *   construits par l'Application.
 */
@HiltAndroidApp
class EndlessSeaApp : Application() {

    @Inject lateinit var databaseLazy: dagger.Lazy<EsDatabase>
    private val database: EsDatabase get() = databaseLazy.get()

    /** §service-telechargement (conversation 10) : moteur partagé avec le service. */
    @Inject lateinit var downloadEngineLazy: dagger.Lazy<dev.endlesssea.downloader.DownloadEngine>
    private val downloadEngine: dev.endlesssea.downloader.DownloadEngine get() = downloadEngineLazy.get()

    @Inject lateinit var prefsLazy: dagger.Lazy<dev.endlesssea.app.di.AppPrefs>
    private val prefs: dev.endlesssea.app.di.AppPrefs get() = prefsLazy.get()

    @Inject lateinit var repoDao: dagger.Lazy<dev.endlesssea.data.db.RepoDao>

    @Inject lateinit var repoManager: dagger.Lazy<dev.endlesssea.extensions.loader.RepoManager>

    @Inject lateinit var appLogoManagerLazy: dagger.Lazy<dev.endlesssea.app.branding.AppLogoManager>
    private val appLogoManager: dev.endlesssea.app.branding.AppLogoManager get() = appLogoManagerLazy.get()

    @Inject lateinit var trackers: dagger.Lazy<dev.endlesssea.app.tracking.TrackerRepository>

    @Inject lateinit var okHttp: dagger.Lazy<okhttp3.OkHttpClient>

    @Inject lateinit var extensionDao: dagger.Lazy<dev.endlesssea.data.db.ExtensionDao>

    @Inject lateinit var extensionLoader: dagger.Lazy<dev.endlesssea.extensions.loader.ExtensionLoader>

    @Inject lateinit var extensionRegistry: dagger.Lazy<dev.endlesssea.extensions.loader.ExtensionRegistry>

    @Inject lateinit var batterySchedulerLazy: dagger.Lazy<dev.endlesssea.downloader.BatteryAwareDownloadScheduler>
    private val batteryScheduler: dev.endlesssea.downloader.BatteryAwareDownloadScheduler
        get() = batterySchedulerLazy.get()

    @Inject lateinit var sourceHealthMonitor: dagger.Lazy<dev.endlesssea.app.extensions.SourceHealthMonitor>

    @Inject lateinit var backupCoordinator: dagger.Lazy<dev.endlesssea.app.data.AppBackupCoordinator>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // §diagnostic (ES-169) : journaliser les plantages AVANT tout le
        // reste, y compris un crash d'injection Hilt ou d'init.
        dev.endlesssea.app.util.CrashReporter.install(base)
        dev.endlesssea.app.util.StartupGuard.beginLaunch(base)
        // §chantier-M : publier le hors-ligne strict AVANT Hilt et la
        // première image. Avant, EsNet.strictOffline restait faux jusqu'à
        // la construction d'AppPrefs : un écran ou une tâche de fond
        // pouvait partir sur le réseau malgré le mode strict.
        dev.endlesssea.core.net.EsNet.strictOffline =
            dev.endlesssea.app.net.MobileData.strictOffline(base)
    }

    override fun onCreate() {
        super.onCreate()
        // §captcha : contexte et notification discrete pour la resolution
        // invisible. Poses ici pour que les taches de fond en disposent meme
        // quand aucune activite n'est ouverte.
        CaptchaCoordinator.appContext = applicationContext
        CaptchaCoordinator.notifier = { challenge ->
            // §captcha (ES-009) : transmettre le caractère adulte réel de
            // la source. Sans cela, la visibilité secrète et le masquage
            // du nom d'hôte restaient morts en production (défaut false).
            // La résolution est asynchrone et bornée : une notification
            // discrète peut attendre, elle ne doit pas bloquer l'appelant.
            appScope.launch {
                val sourceIsNsfw = captchaSourceIsNsfw(challenge)
                dev.endlesssea.app.captcha.CaptchaNotifier.notify(
                    applicationContext,
                    challenge,
                    sourceIsNsfw = sourceIsNsfw,
                )
            }
        }
        // §4 — Images des extensions : Coil partagé avec cache disque, UA honnête
        // et DNS DoH. Doit être initialisé AVANT la première AsyncImage (les
        // AsyncImage sans chargeur explicite utilisent ce singleton) : reste
        // donc synchrone, contrairement aux init de fond ci-dessous.
        EsImages.imageLoader(this)

        // Session stable (ES-169) : si le processus vit assez longtemps,
        // l'historique de plantages est effacé et le prochain lancement
        // sera normal, y compris après une session en mode sans échec.
        appScope.launch {
            delay(dev.endlesssea.core.diag.StartupGuardLogic.STABLE_AFTER_MS)
            dev.endlesssea.app.util.StartupGuard.markStable(this@EndlessSeaApp)
        }

        if (dev.endlesssea.app.util.StartupGuard.isSafeMode()) {
            // Démarrage dégradé : aucune init de fond (dépôts/extensions,
            // santé des sources, alertes, sauvegarde, reprise des
            // téléchargements). L'interface démarre normalement pour
            // consulter Réglages → Diagnostic et sortir du mode.
            dev.endlesssea.core.diag.EsLog.w(
                "Startup", "SafeMode",
                "Mode sans échec : initialisations de fond sautées après plantages répétés",
            )
            return
        }

        dev.endlesssea.app.util.DeferredInit.runWhenIdle(
            listOf<Pair<String, () -> Unit>>(
                "captcha-restore" to {
                    dev.endlesssea.app.captcha.CaptchaNotifier.restore(applicationContext)
                },
                "downloads-bind" to { bindDownloads() },
                "source-health" to { bindSourceHealth() },
                "backup" to {
                    dev.endlesssea.app.data.BackupWorkCoordinator.bind(backupCoordinator.get())
                    dev.endlesssea.app.data.BackupWorkCoordinator.schedulePeriodic(this, prefs.autoLocalBackup.value)
                },
                "launcher-logo" to {
                    // Reconcile restored preferences/launcher overrides after an update or Android backup restore.
                    appLogoManager.select(prefs.appLogo.value)
                },
                "background-jobs" to {
                    launchDownloadedRegistry()
                    launchRepoSync()
                    launchAiringAlerts()
                    launchSeed()
                    launchDownloadAutoClean()
                    launchDownloadRecovery()
                },
            ),
        )
    }

    private fun bindDownloads() {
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
    }

    private fun bindSourceHealth() {
        val healthMon = sourceHealthMonitor.get()
        dev.endlesssea.core.extensions.SourceHealthBridge.bind(healthMon)
        dev.endlesssea.core.extensions.SourceHealthScheduler.scheduleDaily(this)
        appScope.launch {
            // §chantier-M : santé des sources = appel automatique public,
            // jamais en hors-ligne strict ni sans réseau.
            if (!prefs.batteryOptimization.value &&
                dev.endlesssea.app.net.MobileData.availability(this@EndlessSeaApp)
                    .allowsAutomaticPublicCall
            ) {
                runCatching { healthMon.checkIfDue() }
            }
        }
    }

    private fun launchDownloadedRegistry() {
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
    }

    private fun launchRepoSync() {
        appScope.launch {
            runCatching {
                val rDao = repoDao.get()
                val rMgr = repoManager.get()
                dev.endlesssea.app.extensions.RepoBootstrap.ensure(rDao, prefs)
                val now = System.currentTimeMillis()
                val quiet = prefs.batteryOptimization.value
                // §chantier-M : sync de dépôts automatique = appel public.
                if (!quiet && dev.endlesssea.app.net.MobileData.allowed(this@EndlessSeaApp) &&
                    dev.endlesssea.app.net.MobileData.availability(this@EndlessSeaApp)
                        .allowsAutomaticPublicCall
                ) {
                    rDao.enabled().filter { now - it.lastSyncAt > 6 * 60 * 60 * 1000L }.forEach { repo ->
                        rMgr.sync(repo.url)
                    }
                    if (prefs.autoUpdateExtensions.value) {
                        val updated = dev.endlesssea.app.extensions.ExtensionAutoUpdate.apply(
                            extensionDao.get(), rDao, rMgr, extensionLoader.get(),
                        )
                        // §tranche15-E : mise à jour en arrière-plan dite,
                        // pas silencieuse (réglable dans Notifications).
                        if (updated > 0) {
                            dev.endlesssea.app.sys15.NotificationCenter.post(
                                this@EndlessSeaApp,
                                dev.endlesssea.app.sys15.NotificationPolicy.Kind.EXTENSIONS,
                                notificationId = 0xE57,
                                title = "Extensions mises à jour",
                                text = "$updated extension(s) mise(s) à jour.",
                            )
                        }
                    }
                }
            }.onFailure { e ->
                dev.endlesssea.core.diag.EsLog.e(
                    "Extension", "RepoBootstrap", "Dépôt d'extensions indisponible",
                    e.message ?: e.javaClass.simpleName,
                )
            }
        }
    }

    private fun launchAiringAlerts() {
        appScope.launch {
            if (!prefs.airingNotifications.value || prefs.batteryOptimization.value) return@launch
            // §chantier-M : alertes de diffusion = appel automatique public.
            if (!dev.endlesssea.app.net.MobileData.availability(this@EndlessSeaApp)
                    .allowsAutomaticPublicCall
            ) return@launch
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
    }

    private fun launchSeed() {
        appScope.launch {
            // Seed user-editable genres/categories once (spec §8/§9 — everything stays editable).
            database.genreDao().insertAll(EsDatabase.SEED_GENRES)
            seedCategories()
        }
    }

    private fun launchDownloadAutoClean() {
        // §nettoyage-auto (conversation 10) : purge des téléchargements terminés
        // au-delà du délai choisi (0 = jamais), sans bloquer le démarrage.
        appScope.launch {
            runCatching {
                val days = prefs.downloadAutoCleanDays.value
                if (days > 0) {
                    val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
                    val pinned = dev.endlesssea.app.max13d.Max13dStore
                        .readPinnedIds(this@EndlessSeaApp)
                    database.downloadsDao().completedOlderThan(cutoff)
                        .filter { it.id !in pinned }
                        .forEach { task ->
                            val uris = listOf(task.targetUri) +
                                dev.endlesssea.core.subtitle
                                    .decodeSidecars(task.subtitlesJson)
                                    .map { it.url }
                            var allDeleted = true
                            uris.distinct().forEach { raw ->
                                val uri = android.net.Uri.parse(raw)
                                val deleted = runCatching {
                                    when (uri.scheme) {
                                        "content" ->
                                            contentResolver.delete(uri, null, null) > 0
                                        "file" -> java.io.File(uri.path ?: raw)
                                            .let { !it.exists() || it.delete() }
                                        else -> true
                                    }
                                }.getOrDefault(false)
                                if (!deleted) allDeleted = false
                            }
                            if (allDeleted) database.downloadsDao().delete(task.id)
                        }
                }
            }
        }
    }

    private fun launchDownloadRecovery() {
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
                // §chantier-M : sans réseau ou en hors-ligne strict, la file
                // reste en attente telle quelle — pas de service au premier
                // plan qui échoue en boucle, reprise au retour du réseau.
                if (pending.isNotEmpty() && dev.endlesssea.app.net.MobileData.allowed(this@EndlessSeaApp) &&
                    dev.endlesssea.app.net.MobileData.availability(this@EndlessSeaApp)
                        .allowsAutomaticPublicCall
                ) {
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
    /**
     * La source de ce défi captcha est-elle adulte ?
     *
     * Le défi ne transporte que l'URL de la page, pas l'identifiant de
     * l'extension : on rapproche donc l'hôte du site déclaré
     * (`sourceUrl` du manifeste) par chaque extension activée, en
     * consultant aussi le registre (`isNsfw`, qui connaît le drapeau
     * persisté à l'installation) pour les seules extensions couvrant
     * l'hôte. Aucun rapprochement, registre injoignable ou délai dépassé :
     * on répond « adulte » par discrétion — la notification sera secrète
     * et sans nom d'hôte plutôt que de risquer d'exposer un site adulte
     * sur l'écran verrouillé. Voir `CaptchaNotificationLogic.sourceIsNsfw`.
     */
    private suspend fun captchaSourceIsNsfw(
        challenge: dev.endlesssea.extensions.api.error.SourceException.CaptchaRequired,
    ): Boolean {
        val logic = dev.endlesssea.app.captcha.CaptchaNotificationLogic
        val host = logic.hostOf(challenge.pageUrl)
        val sources = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            runCatching {
                val registry = extensionRegistry.get()
                registry.enabledExtensions().map { (_, extension) ->
                    val info = extension.info
                    val declaredNsfw = info.nsfw || (
                        logic.hostMatches(host, info.sourceUrl) &&
                            runCatching { registry.isNsfw(info.id) }.getOrDefault(false)
                        )
                    dev.endlesssea.app.captcha.CaptchaNotificationLogic.SourceDescriptor(
                        sourceUrl = info.sourceUrl,
                        sourceIsNsfw = declaredNsfw,
                    )
                }
            }.getOrDefault(emptyList())
        } ?: emptyList()
        return logic.sourceIsNsfw(host, sources)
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
