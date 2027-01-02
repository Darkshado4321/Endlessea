package dev.endlesssea.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.endlesssea.core.net.HttpClients
import dev.endlesssea.data.db.EsDatabase
import dev.endlesssea.data.db.DownloadsDao
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.GenreDao
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.data.db.WatchHistoryDao
import dev.endlesssea.downloader.DownloadEngine
import dev.endlesssea.downloader.DownloadManager
import dev.endlesssea.extensions.loader.ExtensionLoader
import dev.endlesssea.extensions.loader.RepoManager
import dev.endlesssea.app.ui.details.linksFlowCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    // §optimisation-ram : scope supervisor partagé pour les callbacks réseau.
    // Avant, on créait un CoroutineScope(Dispatchers.IO) AVANT à chaque
    // événement réseau disponible : scope jamais annulé → fuite de coroutine
    // et de job à chaque connexion. Un scope unique, supervisé, évite cela.
    private val networkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides @Singleton
    fun provideOkHttp(prefs: AppPrefs): OkHttpClient =
        HttpClients.baseBuilder().build() // EsNet.dnsMode déjà synchronisé par AppPrefs

    /** v1 → v2 : colonne watchlist `status` (aucune donnée perdue, migration additive). */
    private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE library ADD COLUMN status TEXT NOT NULL DEFAULT 'NONE'")
        }
    }

    /** v2 → v3 : icône d'extension persistée (§4). */
    private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE extensions ADD COLUMN iconUrl TEXT")
        }
    }

    /** v3 → v4 : métadonnées éditées sur les sources (§métadonnées-éditées). */
    private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE media ADD COLUMN customTitle TEXT")
            db.execSQL("ALTER TABLE media ADD COLUMN customCoverUri TEXT")
        }
    }

    /** v4 → v5 : Megaskip — cache des segments + boutons de saut personnalisés. */
    private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `skip_cache` (" +
                    "`cacheKey` TEXT NOT NULL, `provider` TEXT NOT NULL, `mediaKey` TEXT NOT NULL, " +
                    "`season` INTEGER NOT NULL DEFAULT 0, `episode` INTEGER NOT NULL DEFAULT 0, " +
                    "`json` TEXT NOT NULL, `fetchedAt` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`cacheKey`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_skip_cache_mediaKey` ON `skip_cache` (`mediaKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_skip_cache_fetchedAt` ON `skip_cache` (`fetchedAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `skip_buttons` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, " +
                    "`seconds` INTEGER NOT NULL, `position` INTEGER NOT NULL DEFAULT 0, " +
                    "`enabled` INTEGER NOT NULL DEFAULT 1)",
            )
        }
    }

    /** v5 → v6 : empreinte SHA-256 des téléchargements (conversation 10). */
    private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE download_tasks ADD COLUMN sha256 TEXT")
        }
    }

    /** v6 → v7 : comptes et rattachements des services de suivi (conversation 11). */
    private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tracker_accounts` (" +
                    "`service` TEXT NOT NULL, `userName` TEXT NOT NULL DEFAULT '', " +
                    "`accessToken` TEXT, `refreshToken` TEXT, `clientId` TEXT, `apiKey` TEXT, " +
                    "`expiresAt` INTEGER NOT NULL DEFAULT 0, `enabled` INTEGER NOT NULL DEFAULT 1, " +
                    "`connectedAt` INTEGER NOT NULL DEFAULT 0, `lastError` TEXT, " +
                    "PRIMARY KEY(`service`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tracker_links` (" +
                    "`mediaId` TEXT NOT NULL, `service` TEXT NOT NULL, `remoteId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL DEFAULT '', `totalEpisodes` INTEGER NOT NULL DEFAULT 0, " +
                    "`progress` INTEGER NOT NULL DEFAULT 0, `status` TEXT NOT NULL DEFAULT 'PLANNING', " +
                    "`lastEpisodeId` TEXT NOT NULL DEFAULT '', `pendingSync` INTEGER NOT NULL DEFAULT 0, " +
                    "`updatedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`mediaId`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tracker_links_service` ON `tracker_links` (`service`)")
        }
    }

    /** v7 → v8 : correspondance explicite, désactivée pour les anciens liens. */
    private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tracker_links` ADD COLUMN `autoMatchEpisodes` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `tracker_links` ADD COLUMN `autoMatchSeason` INTEGER")
        }
    }

    /** v8 → v9 : historique de recherche persistant dans Room. */
    private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `search_history` (" +
                    "`query` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`query`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_timestamp` ON `search_history` (`timestamp`)")
        }
    }

    /** v9 → v10 : planification heures creuses sur download_tasks. */
    private val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `scheduledAtEpochMs` INTEGER DEFAULT NULL")
        }
    }

    /**
     * v10 → v11 : table `profiles` et profil « Moi » par défaut.
     *
     * Aucune autre table n'est modifiée à cette étape : les données existantes
     * restent exactement où elles sont, et l'application se comporte comme avant.
     */
    private val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `profiles` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `avatarUri` TEXT, " +
                    "`accentColor` INTEGER, `pinHash` TEXT, `pinSalt` TEXT, " +
                    "`nsfwAllowed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `profiles` " +
                    "(`id`, `name`, `avatarUri`, `accentColor`, `pinHash`, `pinSalt`, `nsfwAllowed`, `createdAt`, `position`) " +
                    "VALUES ('default', 'Moi', NULL, NULL, NULL, NULL, 0, " + System.currentTimeMillis() + ", 0)",
            )
        }
    }

    /**
     * v11 → v12 : `search_history` rattaché à un profil.
     *
     * SQLite ne sait pas modifier une clé primaire : la table est recréée et son
     * contenu recopié au profil par défaut, donc **aucune recherche n'est perdue**.
     */
    private val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `search_history_new` (" +
                    "`query` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `profileId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`profileId`, `query`))",
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `search_history_new` (`query`, `timestamp`, `profileId`) " +
                    "SELECT `query`, `timestamp`, 'default' FROM `search_history`",
            )
            db.execSQL("DROP TABLE `search_history`")
            db.execSQL("ALTER TABLE `search_history_new` RENAME TO `search_history`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_timestamp` ON `search_history` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_profileId` ON `search_history` (`profileId`)")
        }
    }

    /**
     * v12 → v13 : `library` rattachée à un profil. Table recréée (SQLite ne sait
     * pas changer une clé primaire), contenu recopié au profil par défaut :
     * aucune fiche de bibliothèque n'est perdue.
     */
    private val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `library_new` (" +
                    "`mediaId` TEXT NOT NULL, `category` TEXT NOT NULL, `favorite` INTEGER NOT NULL, " +
                    "`addedAt` INTEGER NOT NULL, `customGenresJson` TEXT, `sortOverride` TEXT, " +
                    "`status` TEXT NOT NULL, `profileId` TEXT NOT NULL, " +
                    "PRIMARY KEY(`profileId`, `mediaId`))",
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `library_new` " +
                    "(`mediaId`, `category`, `favorite`, `addedAt`, `customGenresJson`, `sortOverride`, `status`, `profileId`) " +
                    "SELECT `mediaId`, `category`, `favorite`, `addedAt`, `customGenresJson`, `sortOverride`, `status`, 'default' FROM `library`",
            )
            db.execSQL("DROP TABLE `library`")
            db.execSQL("ALTER TABLE `library_new` RENAME TO `library`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_library_profileId` ON `library` (`profileId`)")
        }
    }

    /** v13 → v14 : `watch_history` rattaché à un profil (reprise et progression). */
    private val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `watch_history_new` (" +
                    "`episodeId` TEXT NOT NULL, `mediaId` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, `watched` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "`profileId` TEXT NOT NULL, PRIMARY KEY(`profileId`, `episodeId`))",
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `watch_history_new` " +
                    "(`episodeId`, `mediaId`, `positionMs`, `durationMs`, `watched`, `updatedAt`, `profileId`) " +
                    "SELECT `episodeId`, `mediaId`, `positionMs`, `durationMs`, `watched`, `updatedAt`, 'default' " +
                    "FROM `watch_history`",
            )
            db.execSQL("DROP TABLE `watch_history`")
            db.execSQL("ALTER TABLE `watch_history_new` RENAME TO `watch_history`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_history_updatedAt` ON `watch_history` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_history_profileId` ON `watch_history` (`profileId`)")
        }
    }

    /**
     * v14 → v15 : boutons de saut rattachés à un profil. La clé primaire est
     * auto-générée donc inchangée : un simple ajout de colonne suffit.
     */
    private val MIGRATION_14_15 = object : androidx.room.migration.Migration(14, 15) {
        override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `skip_buttons` ADD COLUMN `profileId` TEXT NOT NULL DEFAULT 'default'")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_skip_buttons_profileId` ON `skip_buttons` (`profileId`)")
        }
    }

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EsDatabase =
        Room.databaseBuilder(context, EsDatabase::class.java, EsDatabase.NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
            .build()

    @Provides fun provideMediaDao(db: EsDatabase): MediaDao = db.mediaDao()
    @Provides fun provideEpisodeDao(db: EsDatabase): dev.endlesssea.data.db.EpisodeDao = db.episodeDao()
    @Provides fun provideLibraryDao(db: EsDatabase): LibraryDao = db.libraryDao()
    @Provides fun provideHistoryDao(db: EsDatabase): WatchHistoryDao = db.watchHistoryDao()
    @Provides fun provideDownloadsDao(db: EsDatabase): DownloadsDao = db.downloadsDao()
    @Provides fun provideGenreDao(db: EsDatabase): GenreDao = db.genreDao()
    @Provides fun provideRepoDao(db: EsDatabase): RepoDao = db.repoDao()
    @Provides fun provideExtensionDao(db: EsDatabase): ExtensionDao = db.extensionDao()
    @Provides fun provideSkipDao(db: EsDatabase): dev.endlesssea.data.db.SkipDao = db.skipDao()
    @Provides fun provideProfileDao(db: EsDatabase): dev.endlesssea.data.db.ProfileDao = db.profileDao()
    @Provides fun provideSearchHistoryDao(db: EsDatabase): dev.endlesssea.data.db.SearchHistoryDao = db.searchHistoryDao()

    /** §suivi (conversation 11) : comptes et rattachements des services. */
    @Provides fun provideTrackerDao(db: EsDatabase): dev.endlesssea.data.db.TrackerDao = db.trackerDao()

    @Provides @Singleton
    fun provideDataBackupRepository(db: EsDatabase): dev.endlesssea.data.backup.DataBackupRepository =
        dev.endlesssea.data.backup.DataBackupRepository(db)

    @Provides @Singleton
    fun provideDownloadEngine(
        dao: DownloadsDao,
        episodeDao: dev.endlesssea.data.db.EpisodeDao,
        registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
        sharedExtractors: dev.endlesssea.extensions.loader.SharedExtractorRegistry,
        http: OkHttpClient,
        @ApplicationContext context: Context,
        prefs: dev.endlesssea.app.di.AppPrefs,
    ): DownloadEngine {
        lateinit var engine: DownloadManager
        engine = DownloadManager(
            dao = dao, http = http, tempDirProvider = { context.filesDir },
            // §debit (conversation 10) : plafond de débit réglable (0 = illimité).
            throttleBytesPerSec = { prefs.downloadSpeedLimitKb.value.toLong() * 1024L },
            parallelism = {
                val memory = android.app.ActivityManager.MemoryInfo().also {
                    context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(it)
                }
                dev.endlesssea.downloader.effectiveDownloadParallelism(
                    requestedTasks = prefs.parallelTasks.value,
                    requestedParts = prefs.partsPerTask.value,
                    dataSaver = prefs.dataSaver.value,
                    availableMemoryBytes = memory.availMem,
                    requestedPerSource = prefs.tasksPerSource.value,
                    // §telechargements : AniZen retombe a 8 segments par fichier
                    // sur un appareil declare « peu de memoire » par le systeme.
                    lowRamDevice = context.getSystemService(android.app.ActivityManager::class.java)
                        ?.isLowRamDevice == true,
                )
            },
            sidecarPublisher = { task, file, fileName ->
                val dirs = task.displayPath.substringBeforeLast('/', "")
                    .split('/').filter { it.isNotBlank() }
                    .ifEmpty { listOf(dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR) }
                dev.endlesssea.app.local.DownloadStorage.publishSidecar(
                    context, prefs.storageRoot.value, dirs, fileName, file,
                )
            },
            // §espace-disque : refuser un téléchargement qui ne tiendra pas.
            freeSpaceProvider = { context.filesDir.usableSpace },
            networkAllowed = {
                val wifiOk = !prefs.wifiOnly.value || prefs.allowMobileData.value ||
                    dev.endlesssea.app.net.MobileData.isUnmeteredWifi(context)
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                val schedOk = prefs.net.isInScheduledWindow(hour)
                val batteryOk = dev.endlesssea.app.net.MobileData.isChargingAndBatteryOk(
                    context,
                    minBattery = if (prefs.net.downloadRequireBatteryNotLow.value) prefs.net.downloadMinBattery.value else 0,
                    requireCharging = prefs.net.downloadRequireCharging.value,
                )
                val storageOk = !prefs.net.downloadRequireStorageNotLow.value ||
                    context.filesDir.usableSpace >= 128L * 1024L * 1024L
                wifiOk && schedOk && batteryOk && storageOk
            },
            networkBlockedReason = {
                val wifiOk = !prefs.wifiOnly.value || prefs.allowMobileData.value ||
                    dev.endlesssea.app.net.MobileData.isUnmeteredWifi(context)
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                val storageOk = !prefs.net.downloadRequireStorageNotLow.value ||
                    context.filesDir.usableSpace >= 128L * 1024L * 1024L
                when {
                    !wifiOk -> "En attente du Wi-Fi"
                    !storageOk -> "Espace de stockage faible (< 128 Mo)"
                    !prefs.net.isInScheduledWindow(hour) -> "En attente de la plage horaire programmée"
                    prefs.net.downloadRequireCharging.value -> "En attente du branchement secteur"
                    else -> "En attente de batterie suffisante (${prefs.net.downloadMinBattery.value} % min)"
                }
            },
            // Stockage public structuré : downloads/<Source>/<Série>/<Épisode>/fichier.
            publisher = { task, file ->
                val dirs = task.displayPath.substringBeforeLast('/', "")
                    .split('/').filter { it.isNotBlank() }
                    .ifEmpty { listOf(dev.endlesssea.app.local.DownloadStorage.DOWNLOADS_DIR) }
                dev.endlesssea.app.local.DownloadStorage.publish(
                    context = context,
                    rootUri = prefs.storageRoot.value,
                    relativeDirs = dirs,
                    fileName = task.fileName.removeSuffix(".part"),
                    source = file,
                )
            },
            ensureService = { dev.endlesssea.downloader.DownloadService.start(context, engine) },
            urlExtractor = { rawUrl, headers ->
                val referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value
                val resolved = runCatching { sharedExtractors.resolveEmbed(rawUrl, referer) }.getOrDefault(emptyList())
                val direct = resolved.firstOrNull {
                    it.streamType != dev.endlesssea.extensions.api.model.StreamType.EMBED
                }
                if (direct != null) {
                    direct.url to (headers + direct.headers)
                } else {
                    val target = resolved.firstOrNull()?.url ?: rawUrl
                    val sniffed = dev.endlesssea.app.downloads.HeadlessStreamSniffer.sniff(
                        context = context,
                        pageUrl = target,
                        initialHeaders = headers,
                    )
                    if (sniffed != null) {
                        sniffed.url to (headers + sniffed.headers)
                    } else {
                        resolved.firstOrNull()?.let { it.url to (headers + it.headers) }
                    }
                }
            },
            isBatterySaverActive = {
                prefs.net.downloadPowerProfile.value == dev.endlesssea.downloader.DownloadPowerProfile.BATTERY_SAVER.id ||
                    dev.endlesssea.downloader.BatteryAwareDownloadScheduler.readSystemSnapshot(context).let {
                        it.isPowerSaveMode || (!it.isCharging && it.levelPct in 1..19)
                    }
            },
            onServerOutcome = { server, success ->
                if (success) dev.endlesssea.app.downloads.SourcePriorityEngine.recordServerSuccess(server)
                else dev.endlesssea.app.downloads.SourcePriorityEngine.recordServerFailure(server)
            },
            linkRefresher = { task ->
                val epId = task.episodeId ?: return@DownloadManager null
                val mediaId = task.mediaId ?: epId.substringBefore(":S", "")
                val extId = mediaId.substringBefore(':', "")
                if (extId.isBlank()) return@DownloadManager null
                val epEntity = episodeDao.byId(epId) ?: return@DownloadManager null
                val episode = dev.endlesssea.extensions.api.model.Episode(
                    id = epEntity.id,
                    number = epEntity.number,
                    season = epEntity.season,
                    title = epEntity.title,
                    thumbnailUrl = epEntity.thumbnailUrl,
                    durationMs = epEntity.durationMs,
                    data = epEntity.data,
                )
                val sourceNsfw = runCatching { registry.isNsfw(extId) }.getOrDefault(false)
                val links = runCatching {
                    registry.instance(extId)
                        .linksFlowCompat(
                            dev.endlesssea.extensions.api.model.LinkRequest(episode = episode, mediaId = mediaId),
                            sharedExtractors = sharedExtractors,
                            allowNsfw = sourceNsfw,
                        )
                        .toList()
                }.getOrDefault(emptyList())
                val ranked = dev.endlesssea.app.downloads.SourcePriorityEngine.rankCandidatesForDownload(
                    links = links,
                    config = prefs.buildPriorityConfig(mediaId),
                    includeEmbedsFallback = true,
                )
                val candidate = ranked.firstOrNull {
                    it.server.equals(task.server, true) && it.quality.name == task.quality
                } ?: ranked.firstOrNull {
                    it.server.equals(task.server, true)
                } ?: ranked.firstOrNull()
                candidate?.let { it.url to it.headers }
            },
        )
        dev.endlesssea.downloader.DownloadWorkerBridge.bind(engine)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        runCatching {
            val req = android.net.NetworkRequest.Builder()
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                .build()
            cm?.registerNetworkCallback(
                req,
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) {
                        networkScope.launch {
                            engine.resumeNetworkWaitingTasks()
                        }
                    }
                },
            )
        }
        return engine
    }

    @Provides @Singleton
    fun provideBatteryAwareDownloadScheduler(
        @ApplicationContext context: Context,
        engine: DownloadEngine,
        prefs: dev.endlesssea.app.di.AppPrefs,
    ): dev.endlesssea.downloader.BatteryAwareDownloadScheduler =
        dev.endlesssea.downloader.BatteryAwareDownloadScheduler(
            context = context,
            engine = engine,
            initialPolicy = dev.endlesssea.downloader.BatteryAwarePolicy(
                enabled = prefs.batteryOptimization.value || prefs.net.downloadRequireBatteryNotLow.value,
                pauseInPowerSaveMode = true,
                minBatteryPct = prefs.net.downloadMinBattery.value,
                requiresCharging = prefs.net.downloadRequireCharging.value,
                requiresUnmeteredNetwork = prefs.wifiOnly.value && !prefs.allowMobileData.value,
                autoResumeOnRecovery = prefs.autoResume.value,
            ),
        )

    @Provides @Singleton
    fun provideExtensionAnalyticsTracker(
        @ApplicationContext context: Context,
    ): dev.endlesssea.core.analytics.ExtensionAnalyticsTracker =
        dev.endlesssea.core.analytics.ExtensionAnalyticsTracker(
            storage = dev.endlesssea.core.analytics.FileAnalyticsStorage(
                java.io.File(context.filesDir, "analytics/extension_analytics.json"),
            ),
            externalSink = null,
        )

    @Provides @Singleton
    fun provideExtensionLoader(
        @ApplicationContext context: Context,
        http: OkHttpClient,
        store: dev.endlesssea.app.data.ExtensionSettingsStore,
        analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    ): ExtensionLoader = ExtensionLoader(
        context = context,
        http = http,
        settingsProvider = store.provider,
        analytics = analytics,
        renderedFetcher = dev.endlesssea.app.webview.WebViewRenderedFetcher(
            context = context,
            userAgent = dev.endlesssea.core.net.HttpClients.USER_AGENT,
        ),
    )

    @Provides @Singleton
    fun provideRepoManager(
        @ApplicationContext context: Context,
        dao: RepoDao,
        http: OkHttpClient,
    ): RepoManager = RepoManager(dao, http, cacheDir = java.io.File(context.filesDir, "repo-index"))

    @Provides @Singleton
    fun provideExtensionRegistry(
        @ApplicationContext context: Context,
        loader: ExtensionLoader,
        extensionDao: ExtensionDao,
    ): dev.endlesssea.extensions.loader.ExtensionRegistry =
        dev.endlesssea.extensions.loader.ExtensionRegistry(context, loader, extensionDao)

    @Provides @Singleton
    fun provideSharedExtractorRegistry(
        registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
        loader: ExtensionLoader,
        @ApplicationContext context: Context,
    ): dev.endlesssea.extensions.loader.SharedExtractorRegistry =
        dev.endlesssea.extensions.loader.SharedExtractorRegistry(registry).also { shared ->
            shared.registerBuiltInFallbacks(loader.sharedHttpClient)
            loader.sharedExtractorResolver = { url, referer -> shared.resolveEmbed(url, referer) }
            loader.sharedExtractorHosts = { shared.listContributedExtractors().flatMap { it.hosts }.distinct() }

            // Filet universel : quand aucun extracteur nommé ne sait traiter l'adresse
            // (hébergeur inconnu, ou hébergeur connu qui a changé son code), on charge
            // la page dans un WebView hors écran et on intercepte le flux réellement joué.
            shared.lastResortResolver = { url, referer ->
                val headers = buildMap {
                    if (!referer.isNullOrBlank()) put("Referer", referer)
                }
                val sniffed = dev.endlesssea.app.downloads.HeadlessStreamSniffer.sniff(
                    context = context,
                    pageUrl = url,
                    initialHeaders = headers,
                )
                if (sniffed == null) {
                    emptyList()
                } else {
                    listOf(
                        dev.endlesssea.extensions.api.model.VideoLink(
                            url = sniffed.url,
                            streamType = when (sniffed.streamKind.lowercase()) {
                                "hls", "m3u8" -> dev.endlesssea.extensions.api.model.StreamType.HLS
                                "dash", "mpd" -> dev.endlesssea.extensions.api.model.StreamType.DASH
                                else -> dev.endlesssea.extensions.api.model.StreamType.DIRECT_FILE
                            },
                            server = "Détection automatique",
                            headers = headers + sniffed.headers,
                        ),
                    )
                }
            }
        }
}
