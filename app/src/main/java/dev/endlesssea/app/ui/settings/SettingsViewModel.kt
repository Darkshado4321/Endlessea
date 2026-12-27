package dev.endlesssea.app.ui.settings

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.data.db.GenreDao
import dev.endlesssea.data.db.GenreEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GenreUi(val id: Long, val name: String, val visible: Boolean, val position: Int)

/** Une entrée éditable déclarée par une extension + sa valeur courante. */
data class ExtSettingEntryUi(
    val key: String,
    val title: String,
    val summary: String?,
    val type: dev.endlesssea.extensions.api.model.ExtensionSetting.Type,
    val value: String,
    /** Choix proposés quand type = LIST (puces sélectionnables). */
    val options: List<String> = emptyList(),
    /** §tranche15-E : curseur, catégorie et valeur par défaut déclarés. */
    val minValue: Float = 0f,
    val maxValue: Float = 100f,
    val stepValue: Float = 1f,
    val category: String = "",
    val defaultValue: String = "",
)

/** Ensemble de réglages d'une extension, ouvert dans la boîte de dialogue. */
data class ExtSettingsUi(
    val pkg: String,
    val name: String,
    val entries: List<ExtSettingEntryUi>,
)

data class SettingsRepoUi(
    val url: String,
    val name: String,
    val enabled: Boolean,
    val lastSyncAt: Long = 0L,
    val extensionCount: Int = 0,
    val error: String? = null,
)

data class SettingsUiState(
    val storageUri: String? = null,
    val wifiOnly: Boolean = true,
    val partsPerTask: Int = 4,
    val parallelTasks: Int = 2,
    /** §telechargements : taches simultanees sur une meme source. */
    val tasksPerSource: Int = dev.endlesssea.downloader.DEFAULT_TASKS_PER_SOURCE,
    val dataSaver: Boolean = false,
    val defaultSpeed: Float = 1f,
    val autoResume: Boolean = true,
    val skipSeconds: Int = 10,
    val themeMode: Int = AppPrefs.THEME_SYSTEM,
    val glassOverlay: Int = 12,
    val glassScrim: Int = 25,
    val glassVariant: String = "auto",
    val logoTint: String = "original",
    val fontId: String = "system",
    val dnsMode: String = "system",
    val cardStyle: String = "detail",
    /** §personnalisation : reglages fins de la carte (CardStyleSpec), en JSON. */
    val cardSpecJson: String = "",
    /** §recherche : ordre d'affichage des resultats multi-extensions. */
    val searchResultOrder: String = "INTERLEAVED",
    val barTabs: Set<String> = AppPrefs.DEFAULT_TABS,
    val tabOrder: List<String> = AppPrefs.ALL_TAB_ROUTES,
    val barMargin: Int = 16,
    val accent: String = AppPrefs.DEFAULT_ACCENT,
    val palette: String = "mer",
    val bgImageUri: String? = null,
    val bgDim: Int = 35,
    val preferredAudioLang: String = "auto",
    val preferredPlaybackQuality: String = "auto",
    val genres: List<GenreUi> = emptyList(),
    val updateAutoCheck: Boolean = true,
    val availableUpdate: dev.endlesssea.app.update.AppUpdateInfo? = null,
    /** Dernière MAJ tentée — permet le « Réessayer » du dialogue d'échec. */
    val lastFailedUpdate: dev.endlesssea.app.update.AppUpdateInfo? = null,
    val updateChecking: Boolean = false,
    /** Extensions activées (pkg → nom) proposées pour les réglages par extension. */
    val extWithSettings: List<Pair<String, String>> = emptyList(),
    /** §filtre-catalogue : (pkg → nom) de chaque extension active, pour la liste a cocher. */
    val installedSources: List<Pair<String, String>> = emptyList(),
    /** Dépôts configurés pour les modules d'extension (.esx /.json). */
    val repos: List<SettingsRepoUi> = emptyList(),
    val reposSyncing: Boolean = false,
    /** Boîte de dialogue de réglages d'extension actuellement ouverte. */
    val editingExt: ExtSettingsUi? = null,
    val extSettingsLoading: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: AppPrefs,
    private val themeDataStore: dev.endlesssea.app.ui.theme.ThemeDataStore,
    private val themeManager: dev.endlesssea.app.ui.theme.ThemeManager,
    private val uiConfigRepository: dev.endlesssea.app.ui.config.UiConfigRepository,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val batteryScheduler: dev.endlesssea.downloader.BatteryAwareDownloadScheduler,
    private val genreDao: GenreDao,
    private val updateChecker: dev.endlesssea.app.update.UpdateChecker,
    private val extensionDao: dev.endlesssea.data.db.ExtensionDao,
    private val appLogoManager: dev.endlesssea.app.branding.AppLogoManager,
    private val extSettingsStore: dev.endlesssea.app.data.ExtensionSettingsStore,
    private val registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
    private val skipRepository: dev.endlesssea.app.skip.SkipRepository,
    private val repoDao: dev.endlesssea.data.db.RepoDao,
    private val repoManager: dev.endlesssea.extensions.loader.RepoManager,
    private val backupCoordinator: dev.endlesssea.app.data.AppBackupCoordinator,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val okHttp: okhttp3.OkHttpClient,
) : ViewModel() {

    // ----------------------------------------------- lecteur avance (libmpv)

    /**
     * §mpv-a-la-demande : etat du telechargement des bibliotheques natives.
     * `progress` vaut -1 quand aucun telechargement n'est en cours.
     */
    data class MpvState(
        val installed: Boolean = false,
        val supported: Boolean = false,
        val sizeBytes: Long = 0L,
        val progress: Float = -1f,
        val error: String? = null,
    )

    private val _mpv = MutableStateFlow(MpvState())
    val mpv: StateFlow<MpvState> = _mpv

    fun refreshMpvState() {
        _mpv.value = _mpv.value.copy(
            installed = dev.endlesssea.player.MpvNativeInstaller.isInstalled(context),
            supported = dev.endlesssea.player.MpvNativeInstaller.isSupported(),
            sizeBytes = dev.endlesssea.player.MpvNativeInstaller.downloadSizeBytes(),
        )
    }

    fun installMpv() {
        if (_mpv.value.progress >= 0f) return
        _mpv.value = _mpv.value.copy(progress = 0f, error = null)
        viewModelScope.launch {
            val res = dev.endlesssea.player.MpvNativeInstaller.install(context, okHttp) { p ->
                _mpv.value = _mpv.value.copy(progress = p.coerceIn(0f, 1f))
            }
            _mpv.value = _mpv.value.copy(
                progress = -1f,
                installed = dev.endlesssea.player.MpvNativeInstaller.isInstalled(context),
                error = res.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName },
            )
            if (res.isSuccess) {
                toastState("Lecteur avance installe. Il servira a la prochaine lecture.")
            } else {
                toastState("Telechargement du lecteur avance impossible")
            }
        }
    }

    fun removeMpv() {
        dev.endlesssea.player.MpvNativeInstaller.uninstall(context)
        refreshMpvState()
        toastState("Lecteur avance supprime")
    }

    val extra = prefs.extra
    val net = prefs.net
    val themeConfig: StateFlow<dev.endlesssea.app.ui.theme.ThemeConfig> = themeManager.themeConfig
    val customThemes: StateFlow<List<dev.endlesssea.app.ui.theme.CustomUserTheme>> = themeManager.customThemes
    val analyticsSummary: StateFlow<dev.endlesssea.core.analytics.ExtensionAnalyticsSummary> = analytics.summary
    val autoLocalBackup: StateFlow<Boolean> = prefs.autoLocalBackup
    /** Profil actif, pour nommer la copie locale du fond (ES-040). */
    val activeProfileId: StateFlow<String> = prefs.activeProfileId
    val autoBackupStatus: StateFlow<dev.endlesssea.app.data.AutoBackupStatus> = backupCoordinator.autoStatus

    data class PendingBackupImport(
        val rawContent: String,
        val preview: dev.endlesssea.data.backup.BackupPreview,
        val fromAutoSnapshot: Boolean = false,
        val password: String? = null,
    )

    data class PendingBackupUnlock(
        val rawContent: String,
        val fromAutoSnapshot: Boolean = false,
        val error: String? = null,
    )

    private val _pendingBackupImport = MutableStateFlow<PendingBackupImport?>(null)
    val pendingBackupImport: StateFlow<PendingBackupImport?> = _pendingBackupImport

    private val _pendingBackupUnlock = MutableStateFlow<PendingBackupUnlock?>(null)
    val pendingBackupUnlock: StateFlow<PendingBackupUnlock?> = _pendingBackupUnlock

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy

    val appLogo get() = prefs.appLogo
    fun setAppLogo(id: String) {
        appLogoManager.select(id).onSuccess {
            toastState("Logo sélectionné : ${dev.endlesssea.app.branding.AppLogos.resolve(id).label}")
        }.onFailure { toastState("Impossible de changer l'icône : ${it.message}") }
    }

    val floatingDebugOverlay = prefs.floatingDebugOverlay
    fun setFloatingDebugOverlay(enabled: Boolean) = prefs.setFloatingDebugOverlay(enabled)

    // ---- Thème & style global d'interface exposés en direct
    val interfaceStyle: kotlinx.coroutines.flow.StateFlow<String> = prefs.interfaceStyle
    fun setInterfaceStyle(v: String) {
        prefs.setInterfaceStyle(v)
        toastState(
            when (v) {
                "epure_m3" -> "Interface : Épuré M3"
                "minimal" -> "Interface : Minimal"
                else -> "Interface : Endless Sea"
            },
        )
    }
    val usePosterColor = prefs.usePosterColor
    val followCoverTheme = prefs.followCoverTheme
    fun setFollowCoverTheme(v: Boolean) = prefs.setFollowCoverTheme(v)
    /** Intensité couleur d'affiche (thème global, tranche 14-M). */
    fun setPosterColorIntensity(v: Float) = themeManager.setPosterColorIntensity(v)
    fun setUsePosterColor(v: Boolean) = prefs.setUsePosterColor(v)
    val bloom = prefs.bloom
    fun setBloom(v: Boolean) = prefs.setBloom(v)
    val grain = prefs.grain
    fun setGrain(v: Boolean) = prefs.setGrain(v)
    val navBarStyle = prefs.navBarStyle
    fun setNavBarStyle(v: String) = prefs.setNavBarStyle(v)

    // ------------------------------------------------ Page « Interface »
    val historyCardStyle: kotlinx.coroutines.flow.StateFlow<String> = prefs.historyCardStyle
    fun setHistoryCardStyle(v: String) = prefs.setHistoryCardStyle(v)
    val carouselStyle: kotlinx.coroutines.flow.StateFlow<String> = prefs.carouselStyle
    fun setCarouselStyle(v: String) = prefs.setCarouselStyle(v)
    /** §habillages-lecteur : habillage des commandes du lecteur. */
    val playerTheme: kotlinx.coroutines.flow.StateFlow<String> = prefs.playerTheme
    fun setPlayerTheme(v: String) = prefs.setPlayerTheme(v)

    /** §verre-dynamique : fond reprenant la banniere du dernier titre. */
    val glassBgFollowBanner: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.glassBgFollowBanner
    fun setGlassBgFollowBanner(v: Boolean) = prefs.setGlassBgFollowBanner(v)

    /** §presentations-modulaires : presentation retenue par section. */
    val sectionSkins: kotlinx.coroutines.flow.StateFlow<Map<String, String>> = prefs.sectionSkins
    fun setSectionSkin(sectionId: String, skinId: String) = prefs.setSectionSkin(sectionId, skinId)
    val glowMultiplier: kotlinx.coroutines.flow.StateFlow<Float> = prefs.glowMultiplier
    fun setGlowMultiplier(v: Float) = prefs.setGlowMultiplier(v)
    val radiusMultiplier: kotlinx.coroutines.flow.StateFlow<Float> = prefs.radiusMultiplier
    fun setRadiusMultiplier(v: Float) = prefs.setRadiusMultiplier(v)
    val blurMultiplier: kotlinx.coroutines.flow.StateFlow<Float> = prefs.blurMultiplier
    fun setBlurMultiplier(v: Float) = prefs.setBlurMultiplier(v)
    val cardRoundness: kotlinx.coroutines.flow.StateFlow<Float> = prefs.cardRoundness
    fun setCardRoundness(v: Float) = prefs.setCardRoundness(v)
    val cardAnimation: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.cardAnimation
    fun setCardAnimation(v: Boolean) = prefs.setCardAnimation(v)
    val showRowSourceIcons: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.showRowSourceIcons
    fun setShowRowSourceIcons(v: Boolean) = prefs.setShowRowSourceIcons(v)
    val autoTranslate: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.autoTranslate
    fun setAutoTranslate(v: Boolean) = prefs.setAutoTranslate(v)
    val enableAnimation: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.enableAnimation
    fun setEnableAnimation(v: Boolean) = prefs.setEnableAnimation(v)
    val translucentNav: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.translucentNav
    fun setTranslucentNav(v: Boolean) = prefs.setTranslucentNav(v)
    val immersiveModeFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.immersiveMode
    val immersiveMode = prefs.immersiveMode
    fun setImmersiveMode(v: Boolean) = prefs.setImmersiveMode(v)

    val settingsEssentialMode: StateFlow<Boolean> = prefs.settingsEssentialMode
    fun setSettingsEssentialMode(v: Boolean) = prefs.setSettingsEssentialMode(v)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    init {
        safeLaunch { prefs.storageUri.collect { v -> set { copy(storageUri = v) } } }
        safeLaunch { prefs.wifiOnly.collect { v -> set { copy(wifiOnly = v) } } }
        safeLaunch { prefs.partsPerTask.collect { v -> set { copy(partsPerTask = v) } } }
        safeLaunch { prefs.dataSaver.collect { v -> set { copy(dataSaver = v) } } }
        safeLaunch { prefs.parallelTasks.collect { v -> set { copy(parallelTasks = v) } } }
        safeLaunch { prefs.tasksPerSource.collect { v -> set { copy(tasksPerSource = v) } } }
        safeLaunch { prefs.defaultSpeed.collect { v -> set { copy(defaultSpeed = v) } } }
        safeLaunch { prefs.autoResume.collect { v -> set { copy(autoResume = v) } } }
        safeLaunch {
            themeDataStore.themeConfig.collect { tc ->
                set {
                    copy(
                        themeMode = tc.themeMode,
                        accent = tc.accentKey,
                        palette = tc.paletteId,
                        fontId = tc.fontId,
                    )
                }
            }
        }
        safeLaunch { prefs.glassOverlay.collect { v -> set { copy(glassOverlay = v) } } }
        safeLaunch { prefs.glassScrim.collect { v -> set { copy(glassScrim = v) } } }
        safeLaunch { prefs.glassVariant.collect { v -> set { copy(glassVariant = v) } } }
        safeLaunch { prefs.logoTint.collect { v -> set { copy(logoTint = v) } } }
        safeLaunch { prefs.dnsMode.collect { v -> set { copy(dnsMode = v) } } }
        safeLaunch { prefs.cardStyle.collect { v -> set { copy(cardStyle = v) } } }
        safeLaunch { prefs.cardSpecJson.collect { v -> set { copy(cardSpecJson = v) } } }
        safeLaunch { prefs.searchResultOrder.collect { v -> set { copy(searchResultOrder = v) } } }
        safeLaunch { prefs.barTabs.collect { v -> set { copy(barTabs = v) } } }
        safeLaunch { prefs.tabOrder.collect { v -> set { copy(tabOrder = v) } } }
        safeLaunch { prefs.skipSeconds.collect { v -> set { copy(skipSeconds = v) } } }
        safeLaunch { prefs.bgImageUri.collect { v -> set { copy(bgImageUri = v) } } }
        safeLaunch { prefs.bgDim.collect { v -> set { copy(bgDim = v) } } }
        safeLaunch { prefs.preferredAudioLang.collect { v -> set { copy(preferredAudioLang = v) } } }
        safeLaunch { prefs.preferredPlaybackQuality.collect { v -> set { copy(preferredPlaybackQuality = v) } } }
        safeLaunch { prefs.barMargin.collect { v -> set { copy(barMargin = v) } } }
        safeLaunch { prefs.updateAutoCheck.collect { v -> set { copy(updateAutoCheck = v) } } }
        safeLaunch {
            extensionDao.observeInstalled().collect { list ->
                set {
                    val active = list.filter { it.status == "ENABLED" }
                    copy(
                        extWithSettings = active.map { it.pkg to it.name },
                        installedSources = active.map { it.pkg to it.name }.sortedBy { it.second.lowercase() },
                    )
                }
            }
        }
        safeLaunch {
            genreDao.observeAll()
                .catch { /* la table est créée par seed — jamais vide de fait */ }
                .collect { g -> set { copy(genres = g.map { GenreUi(it.id, it.name, it.visible, it.position) }) } }
        }
        safeLaunch {
            runCatching { dev.endlesssea.app.extensions.RepoBootstrap.ensure(repoDao, prefs) }
            repoDao.observeAll().collect { repoList ->
                set {
                    copy(
                        repos = repoList.map { r ->
                            SettingsRepoUi(
                                url = r.url,
                                name = r.name,
                                enabled = r.enabled,
                                lastSyncAt = r.lastSyncAt,
                                extensionCount = repoManager.cachedIndex(r.url)?.extensions?.size ?: 0,
                                error = repoErrors[r.url],
                            )
                        },
                    )
                }
            }
        }
    }

    private val repoErrors = linkedMapOf<String, String>()

    private inline fun set(block: SettingsUiState.() -> SettingsUiState) {
        _uiState.value = _uiState.value.block()
    }

    // ----------------------------------------------------------- préférences

    fun onStorageChosen(uri: String?) {
        prefs.setStorageUri(uri)
        toastState(if (uri != null) "Emplacement enregistré" else "Emplacement réinitialisé")
    }

    fun refreshDownloadWorkConstraints() {
        val policy = prefs.net.buildConstraintPolicy(prefs.wifiOnly.value, prefs.allowMobileData.value)
        dev.endlesssea.app.downloads.DownloadWorkCoordinator.enqueueOrRefresh(context, policy = policy)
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
    }

    fun setWifiOnly(v: Boolean) {
        prefs.setWifiOnly(v)
        refreshDownloadWorkConstraints()
        toastState(if (v) "Wi-Fi uniquement activé" else "Téléchargement sur données mobiles autorisé")
    }
    fun setDataSaver(v: Boolean) {
        prefs.setDataSaver(v)
        toastState(if (v) "Économie de données : une seule connexion" else "Connexions normales rétablies")
    }
    val batteryOptimization = prefs.batteryOptimization
    fun setBatteryOptimization(v: Boolean) {
        prefs.setBatteryOptimization(v)
        refreshDownloadWorkConstraints()
        toastState(if (v) "Optimisation batterie activée" else "Optimisation batterie coupée")
    }
    fun setPartsPerTask(v: Int) { prefs.setPartsPerTask(v); toastState("$v segments par fichier") }
    fun setParallelTasks(v: Int) { prefs.setParallelTasks(v); toastState("$v tâche(s) simultanée(s)") }
    fun setTasksPerSource(v: Int) { prefs.setTasksPerSource(v); toastState("$v tâche(s) par source") }
    fun setDefaultSpeed(v: Float) { prefs.setDefaultSpeed(v); toastState("Vitesse par défaut : ${v}×") }
    fun setAutoResume(v: Boolean) {
        prefs.setAutoResume(v)
        refreshDownloadWorkConstraints()
        toastState(if (v) "Reprise automatique activée" else "Reprise automatique désactivée")
    }
    fun setThemeMode(mode: Int) {
        themeManager.setThemeMode(mode)
    }
    fun toggleDarkLightMode(systemIsDark: Boolean) {
        val next = themeManager.toggleDarkLightMode(systemIsDark)
        toastState(
            when (next) {
                AppPrefs.THEME_LIGHT -> "Mode clair activé"
                AppPrefs.THEME_DARK -> "Mode sombre activé"
                else -> "Mode AMOLED activé"
            },
        )
    }
    /**
     * §personnalisation : import d'un thème JSON.
     *
     * Le message rend compte de ce qui a ete repris ET de ce qui a ete
     * ecarte : un import partiellement applique sans rien dire laisserait
     * l'utilisateur chercher pourquoi « ca n'a pas marche ».
     */
    fun importThemeJson(json: String) {
        val result = runCatching { themeManager.applyImportedTheme(json) }
        result.onSuccess { r ->
            when {
                r == null -> toastState("Thème importé retiré")
                r.rejected.isEmpty() -> toastState("Thème appliqué : ${r.appliedCount} couleur(s)")
                else -> toastState(
                    "Thème appliqué : ${r.appliedCount} couleur(s), " +
                        "${r.rejected.size} ignorée(s) (${r.rejected.keys.take(3).joinToString(", ")})",
                )
            }
        }.onFailure { e ->
            toastState(e.message ?: "Thème illisible")
        }
    }

    /** Retire le thème importé et revient à l'ambiance choisie. */
    fun clearImportedTheme() {
        themeManager.clearImportedTheme()
        toastState("Thème importé retiré")
    }

    /** Thème courant au format JSON, à retoucher puis réimporter. */
    fun exportCurrentThemeJson(): String = themeManager.exportCurrentTheme()

    /** §personnalisation : enregistre les reglages fins de la carte. */
    fun setCardSpecJson(json: String) { prefs.setCardSpecJson(json) }

    /** §recherche : tourniquet entre sources, ou bloc par source. */
    fun setSearchInterleaved(enabled: Boolean) {
        val mode = if (enabled) {
            dev.endlesssea.app.ui.search.SearchOrdering.Mode.INTERLEAVED
        } else {
            dev.endlesssea.app.ui.search.SearchOrdering.Mode.GROUPED
        }
        prefs.setSearchResultOrder(mode.name)
    }

    fun saveCustomTheme(name: String) {
        val saved = themeManager.saveCustomTheme(name)
        toastState(if (saved != null) "Thème « ${saved.name} » enregistré" else "Nom du thème invalide")
    }
    fun applyCustomTheme(id: String, name: String) {
        if (themeManager.applyCustomTheme(id)) {
            toastState("Thème « $name » appliqué")
        }
    }
    fun deleteCustomTheme(id: String) {
        if (themeManager.deleteCustomTheme(id)) {
            toastState("Thème personnalisé supprimé")
        }
    }
    fun setDynamicColor(enabled: Boolean) {
        themeManager.setDynamicColor(enabled)
        toastState(if (enabled) "Material You (couleurs système) activé" else "Couleurs personnalisées rétablies")
    }
    fun setCustomAccentArgb(argb: Long) {
        themeManager.setCustomAccentArgb(argb)
    }
    fun setPaletteStyle(style: dev.endlesssea.app.ui.theme.PaletteStyle) {
        themeManager.setPaletteStyle(style)
    }
    fun setContrastLevel(level: dev.endlesssea.app.ui.theme.ThemeContrastLevel) {
        themeManager.setContrastLevel(level)
    }
    fun setAnalyticsOptIn(enabled: Boolean) {
        analytics.setOptIn(enabled)
        toastState(
            if (enabled) "Analytique locale activée (aucune donnée personnelle)"
            else "Analytique locale désactivée",
        )
    }
    fun purgeExtensionAnalytics() {
        analytics.purgeData(keepOptInChoice = true)
        toastState("Données analytiques des extensions effacées")
    }
    fun exportExtensionAnalyticsJson(): String = analytics.exportAnonymizedJson()

    fun setAutoLocalBackup(enabled: Boolean) {
        prefs.setAutoLocalBackup(enabled)
        if (enabled) runAutoLocalBackupNow(silent = true)
        toastState(if (enabled) "Sauvegarde automatique locale activée" else "Sauvegarde automatique locale désactivée")
    }

    fun setBackupTreeUri(uri: String?) {
        backupCoordinator.setCustomBackupTreeUri(uri)
        if (!uri.isNullOrBlank() && prefs.autoLocalBackup.value) {
            runAutoLocalBackupNow(silent = true)
        }
        toastState(if (uri.isNullOrBlank()) "Dossier externe personnalisé retiré" else "Dossier de sauvegarde externe enregistré")
    }

    suspend fun generateBackupJson(
        includeRepos: Boolean = true,
        includeExtensions: Boolean = true,
        includeSkipButtons: Boolean = true,
        includePreferences: Boolean = true,
        password: String? = null,
    ): Result<String> = backupCoordinator.exportJson(
        writeLocalSnapshot = password.isNullOrBlank(),
        includeRepos = includeRepos,
        includeExtensions = includeExtensions,
        includeSkipButtons = includeSkipButtons,
        includePreferences = includePreferences,
        password = password,
    )

    fun runAutoLocalBackupNow(silent: Boolean = false) = safeLaunch {
        _backupBusy.value = true
        backupCoordinator.writeLocalBackupNow()
            .onSuccess { if (!silent) toastState("Instantané local + externe enregistré") }
            .onFailure { if (!silent) toastState("Échec de la sauvegarde locale : ${it.message}") }
        _backupBusy.value = false
    }

    fun inspectBackupRaw(raw: String, fromAutoSnapshot: Boolean = false) {
        if (backupCoordinator.isEncryptedBackup(raw)) {
            _pendingBackupUnlock.value = PendingBackupUnlock(
                rawContent = raw,
                fromAutoSnapshot = fromAutoSnapshot,
            )
            return
        }
        backupCoordinator.inspect(raw)
            .onSuccess { preview ->
                _pendingBackupImport.value = PendingBackupImport(
                    rawContent = raw,
                    preview = preview,
                    fromAutoSnapshot = fromAutoSnapshot,
                )
            }
            .onFailure { err ->
                if (err is dev.endlesssea.data.backup.BackupPasswordRequiredException) {
                    _pendingBackupUnlock.value = PendingBackupUnlock(
                        rawContent = raw,
                        fromAutoSnapshot = fromAutoSnapshot,
                    )
                } else {
                    toastState("Sauvegarde invalide : ${err.message ?: "format non reconnu"}")
                }
            }
    }

    fun openLatestLocalBackup() = safeLaunch {
        _backupBusy.value = true
        backupCoordinator.readLatestLocalBackup()
            .onSuccess { raw -> inspectBackupRaw(raw, fromAutoSnapshot = true) }
            .onFailure { err -> toastState(err.message ?: "Aucune sauvegarde locale") }
        _backupBusy.value = false
    }

    fun dismissBackupUnlock() {
        _pendingBackupUnlock.value = null
    }

    fun unlockEncryptedBackup(password: String) = safeLaunch {
        val unlock = _pendingBackupUnlock.value ?: return@safeLaunch
        val cleanPwd = password.trim()
        if (cleanPwd.isEmpty()) {
            _pendingBackupUnlock.value = unlock.copy(error = "Saisissez le mot de passe")
            return@safeLaunch
        }
        _backupBusy.value = true
        backupCoordinator.inspect(unlock.rawContent, password = cleanPwd)
            .onSuccess { preview ->
                _pendingBackupUnlock.value = null
                _pendingBackupImport.value = PendingBackupImport(
                    rawContent = unlock.rawContent,
                    preview = preview,
                    fromAutoSnapshot = unlock.fromAutoSnapshot,
                    password = cleanPwd,
                )
            }
            .onFailure { err ->
                _pendingBackupUnlock.value = unlock.copy(
                    error = err.message ?: "Mot de passe incorrect",
                )
            }
        _backupBusy.value = false
    }

    fun dismissBackupImport() {
        _pendingBackupImport.value = null
    }

    fun confirmBackupImport(merge: Boolean) = safeLaunch {
        val pending = _pendingBackupImport.value ?: return@safeLaunch
        _backupBusy.value = true
        backupCoordinator.restore(pending.rawContent, merge, password = pending.password)
            .onSuccess { restored ->
                _pendingBackupImport.value = null
                val summary = if (restored.sourceLinesOnly > 0) {
                    "${restored.sourceLinesOnly} source(s) importée(s)"
                } else {
                    "${restored.libraryCount} bibliothèque · ${restored.historyCount} historique · ${restored.repoCount} dépôts"
                }
                toastState((if (merge) "Sauvegarde fusionnée" else "Sauvegarde restaurée") + " ($summary)")
            }
            .onFailure { err ->
                toastState("Restauration impossible : ${err.message ?: "erreur"}")
            }
        _backupBusy.value = false
    }
    fun setGlassOverlay(v: Int) { prefs.setGlassOverlay(v) }
    val glassEnabled: StateFlow<Boolean> = prefs.glassEnabled
    val cardScale: StateFlow<Float> = prefs.cardScale
    val cardGap: StateFlow<Int> = prefs.cardGap
    val logoScale: StateFlow<Float> = prefs.logoScale
    val wifiPrefetch: StateFlow<Boolean> = prefs.wifiPrefetch
    val pipEnabled: StateFlow<Boolean> = prefs.pipEnabled
    val jimakuKey: StateFlow<String> = prefs.jimakuKey
    fun setGlassEnabled(v: Boolean) { prefs.setGlassEnabled(v) }
    fun setCardScale(v: Float) { prefs.setCardScale(v) }
    fun setCardGap(v: Int) { prefs.setCardGap(v) }
    fun setLogoScale(v: Float) { prefs.setLogoScale(v) }
    // §chantier-L : opt-ins F–K (défaut désactivé, consommateurs branchés).
    val compassEnabled = prefs.compassEnabled
    fun setCompassEnabled(v: Boolean) = prefs.setCompassEnabled(v)
    val memoriesEnabled = prefs.memoriesEnabled
    fun setMemoriesEnabled(v: Boolean) = prefs.setMemoriesEnabled(v)
    val weeklyGoalTarget = prefs.weeklyGoalTarget
    fun setWeeklyGoalTarget(v: Int) = prefs.setWeeklyGoalTarget(v)
    val dynamicCategoriesEnabled = prefs.dynamicCategoriesEnabled
    fun setDynamicCategoriesEnabled(v: Boolean) = prefs.setDynamicCategoriesEnabled(v)
    val historyInsightsEnabled = prefs.historyInsightsEnabled
    fun setHistoryInsightsEnabled(v: Boolean) = prefs.setHistoryInsightsEnabled(v)
    val spoilerLevel = prefs.spoilerLevel
    fun setSpoilerLevel(v: String) = prefs.setSpoilerLevel(v)
    val trustExplainedEnabled = prefs.trustExplainedEnabled
    fun setTrustExplainedEnabled(v: Boolean) = prefs.setTrustExplainedEnabled(v)
    fun setWifiPrefetch(v: Boolean) { prefs.setWifiPrefetch(v) }
    fun setPipEnabled(v: Boolean) { prefs.setPipEnabled(v) }
    fun setJimakuKey(v: String) { prefs.setJimakuKey(v) }
        /** §verre-liquide : intensité du reflet « lentille » des cartes verre (0..100). */
    val liquidGlass: StateFlow<Int> = prefs.liquidGlass
    /** §couleurs : liaison accent → verre (fusion demandée). */
    val accentGlassLink: StateFlow<Boolean> = prefs.accentLinkedToGlass
    fun setGlassVariant(v: String) { prefs.setGlassVariant(v) }
    fun setLiquidGlass(v: Int) { prefs.setLiquidGlass(v) }
    /** §mégaskip / §auto-skip / §orientation-lecteur */
    val megaSkipSeconds: StateFlow<Int> = prefs.megaSkipSeconds

    /** §debit (conversation 10) : plafond de bande passante des téléchargements. */
    val downloadSpeedLimitKb: StateFlow<Int> = prefs.downloadSpeedLimitKb
    fun setDownloadSpeedLimitKb(kb: Int) = prefs.setDownloadSpeedLimitKb(kb)

    /** §netto-automatique (conversation 10) : purge des fichiers terminés (jours). */
    val downloadAutoCleanDays: StateFlow<Int> = prefs.downloadAutoCleanDays
    fun setDownloadAutoCleanDays(days: Int) = prefs.setDownloadAutoCleanDays(days)
    val autoSkipMarkers: StateFlow<Boolean> = prefs.autoSkipMarkers
    val playerOrientation: StateFlow<String> = prefs.playerOrientation
    fun setMegaSkipSeconds(v: Int) { prefs.setMegaSkipSeconds(v) }
    fun setAutoSkipMarkers(v: Boolean) { prefs.setAutoSkipMarkers(v) }

    // ---- §megaskip : segments communautaires + boutons de saut personnalisés
    val skipAutoIntro: StateFlow<Boolean> = prefs.skipAutoIntro
    val skipAutoRecap: StateFlow<Boolean> = prefs.skipAutoRecap
    val skipAutoCredits: StateFlow<Boolean> = prefs.skipAutoCredits
    val skipAutoPreview: StateFlow<Boolean> = prefs.skipAutoPreview
    val skipCountdown: StateFlow<Int> = prefs.skipCountdown
    val skipShowButton: StateFlow<Boolean> = prefs.skipShowButton
    val skipProviderTheIntroDb: StateFlow<Boolean> = prefs.skipProviderTheIntroDb
    val skipProviderIntroDb: StateFlow<Boolean> = prefs.skipProviderIntroDb
    val skipProviderAniSkip: StateFlow<Boolean> = prefs.skipProviderAniSkip
    fun setSkipAutoIntro(v: Boolean) { prefs.setSkipAutoIntro(v) }
    fun setSkipAutoRecap(v: Boolean) { prefs.setSkipAutoRecap(v) }
    fun setSkipAutoCredits(v: Boolean) { prefs.setSkipAutoCredits(v) }
    fun setSkipAutoPreview(v: Boolean) { prefs.setSkipAutoPreview(v) }
    fun setSkipCountdown(v: Int) { prefs.setSkipCountdown(v) }
    fun setSkipShowButton(v: Boolean) { prefs.setSkipShowButton(v) }
    fun setSkipProviderTheIntroDb(v: Boolean) { prefs.setSkipProviderTheIntroDb(v) }
    fun setSkipProviderIntroDb(v: Boolean) { prefs.setSkipProviderIntroDb(v) }
    fun setSkipProviderAniSkip(v: Boolean) { prefs.setSkipProviderAniSkip(v) }

    // ---- §gestes-lecteur + §stats
    val pinchZoom: StateFlow<Boolean> = prefs.pinchZoom
    val swapVolumeBrightness: StateFlow<Boolean> = prefs.swapVolumeBrightness
    val playerStats: StateFlow<Boolean> = prefs.playerStats
    fun setPinchZoom(v: Boolean) { prefs.setPinchZoom(v) }
    fun setSwapVolumeBrightness(v: Boolean) { prefs.setSwapVolumeBrightness(v) }
    fun setPlayerStats(v: Boolean) { prefs.setPlayerStats(v) }

    /** §gestes-lecteur : actions assignables (double appui par zone, appui long). */
    val doubleTapLeft: StateFlow<String> = prefs.doubleTapLeft
    val doubleTapCenter: StateFlow<String> = prefs.doubleTapCenter
    val doubleTapRight: StateFlow<String> = prefs.doubleTapRight
    val longPressAction: StateFlow<String> = prefs.longPressAction
    fun setDoubleTapLeft(v: String) { prefs.setDoubleTapLeft(v) }
    fun setDoubleTapCenter(v: String) { prefs.setDoubleTapCenter(v) }
    fun setDoubleTapRight(v: String) { prefs.setDoubleTapRight(v) }
    fun setLongPressAction(v: String) { prefs.setLongPressAction(v) }

    /** Boutons de saut personnalisés (table locale — disponibles hors-ligne). */
    val skipButtons: kotlinx.coroutines.flow.Flow<List<dev.endlesssea.app.skip.CustomSkipButton>> =
        skipRepository.observeButtons()
    fun addSkipButton(label: String, seconds: Int) = safeLaunch {
        skipRepository.addButton(label, seconds)
    }
    fun updateSkipButton(button: dev.endlesssea.app.skip.CustomSkipButton) = safeLaunch {
        skipRepository.updateButton(button)
    }
    fun deleteSkipButton(id: Long) = safeLaunch { skipRepository.deleteButton(id) }
    fun clearSkipCache() = safeLaunch {
        skipRepository.clearCache()
        _uiState.value = _uiState.value.copy(message = "Cache Megaskip vidé")
    }

    fun clearAllCaches() {
        val message = dev.endlesssea.app.downloads.CacheMaintenance.clearCaches(context)
        safeLaunch { skipRepository.clearCache() }
        _uiState.value = _uiState.value.copy(message = message)
    }

    fun clearIncompleteDownloads() {
        _uiState.value = _uiState.value.copy(message = dev.endlesssea.app.downloads.CacheMaintenance.clearIncompleteDownloads(context))
    }

    fun resetAllSettings() {
        // Le redemarrage n'a lieu qu'une fois le theme reellement reinitialise ;
        // avant, un runBlocking gelait l'interface le temps de l'ecriture disque.
        viewModelScope.launch {
            prefs.resetKeepingPersonalData()
            runCatching { themeManager.resetTheme() }
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: return@launch
            launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(launch)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
    /** Réinitialise seulement l'apparence et la composition de l'interface. */
    fun resetInterfaceSettings() {
        viewModelScope.launch {
            runCatching { themeManager.resetTheme() }
            // Remove visual assets and banner-following explicitly: a default
            // preset must not inherit the illustrated background of the last preset.
            prefs.setBgImage(null)
            prefs.setGlassBgFollowBanner(false)
            prefs.setBgDim(35)
            prefs.setBgBlur(0)
            uiConfigRepository.restoreDefaultInterface()
            _uiState.value = _uiState.value.copy(
                message = "Interface réinitialisée. Bibliothèque, comptes et lecture conservés.",
            )
        }
    }

    fun setPlayerOrientation(v: String) { prefs.setPlayerOrientation(v) }

    // §barre-progression / §mégaskip
    val megaSkipSide: StateFlow<String> = prefs.megaSkipSide
    val progressThickness: StateFlow<Int> = prefs.progressThickness
    val progressRounded: StateFlow<Boolean> = prefs.progressRounded
    val videoEnhance: StateFlow<String> = prefs.videoEnhance
    val videoScale: StateFlow<Float> = prefs.videoScale
    val videoSharpen: StateFlow<Float> = prefs.videoSharpen
    fun setVideoScale(v: Float) = prefs.setVideoScale(v)
    fun setVideoSharpen(v: Float) = prefs.setVideoSharpen(v)

    /** §upscale-niveaux : niveau global (off / auto / performance / quality). */
    val upscaleLevel: StateFlow<String> = prefs.upscaleLevel
    fun setUpscaleLevel(v: String) {
        prefs.setUpscaleLevel(v)
        // Le niveau applique immédiatement l'échelle et les contours.
        val level = dev.endlesssea.player.UpscalingLevel.of(v)
        prefs.setVideoScale(level.scale)
        prefs.setVideoSharpen(level.sharpen)
    }

    val upscaleTarget: StateFlow<Int> = prefs.upscaleTarget
    fun setUpscaleTarget(v: Int) {
        prefs.setUpscaleTarget(v)
        if (v == 720 || v == 1080) prefs.setVideoRender("texture")
    }
    val forYouPlace: StateFlow<String> = prefs.forYouPlace

    /**
     * §chantier-C : choix du serveur avant lecture. Le consommateur
     * existait (DetailsViewModel.routeOpen) mais aucun écran ne
     * permettait de changer la valeur : réglage réel inaccessible.
     */
    val askServerBeforePlay: StateFlow<Boolean> = prefs.askServerBeforePlay
    fun setAskServerBeforePlay(v: Boolean) = prefs.setAskServerBeforePlay(v)

    /** §accueil : sections masquees, pour pouvoir les retablir. */
    val hiddenHomeSections: StateFlow<List<dev.endlesssea.app.ui.home.HomeSectionPref>> =
        prefs.homeSectionPrefs
            .map { all -> all.values.filterNot { it.enabled }.sortedBy { it.key } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun showHomeSection(key: String) = prefs.setHomeSectionEnabled(key, enabled = true)
    fun resetHomeSections() = prefs.resetHomeSectionPrefs()
    fun setForYouPlace(v: String) = prefs.setForYouPlace(v)

    /** §thermique : garde-fou de chauffe. */
    val thermalGuard: StateFlow<Boolean> = prefs.thermalGuard
    fun setThermalGuard(v: Boolean) = prefs.setThermalGuard(v)
    // §fusion-filtres : les filtres vidéo vivent avec les autres réglages du lecteur
    val videoContrast: StateFlow<Float> = prefs.videoContrast
    val videoGamma: StateFlow<Float> = prefs.videoGamma
    val videoSharp: StateFlow<Float> = prefs.videoSharp
    val videoTemp: StateFlow<Float> = prefs.videoTemp
    fun setVideoAdvanced(contrast: Float, gamma: Float, sharp: Float, temp: Float) =
        prefs.setVideoAdvanced(contrast, gamma, sharp, temp)
    val borderStrength: StateFlow<Int> = prefs.borderStrength
    fun setMegaSkipSide(v: String) = prefs.setMegaSkipSide(v)
    fun setProgressThickness(v: Int) = prefs.setProgressThickness(v)
    fun setProgressRounded(v: Boolean) = prefs.setProgressRounded(v)
    fun setVideoEnhance(v: String) = prefs.setVideoEnhance(v)
    fun setBorderStrength(v: Int) = prefs.setBorderStrength(v)

    // §fond-flou / §historique-local / §fichiers-caches / §reprise-fiche
    val uiBrightness: StateFlow<Int> = prefs.uiBrightness
    val textOutline: StateFlow<Boolean> = prefs.textOutline
    fun setTextOutline(v: Boolean) {
        prefs.setTextOutline(v)
        themeDataStore.setTextOutline(v)
    }
    fun setUiBrightness(v: Int) {
        prefs.setUiBrightness(v)
        themeDataStore.setUiBrightness(v)
    }
    val storageRoot: StateFlow<String?> = prefs.storageRoot
    fun setStorageRoot(uri: String?) = prefs.setStorageRoot(uri)
    val bgBlur: StateFlow<Int> = prefs.bgBlur
    fun setBgBlur(v: Int) = prefs.setBgBlur(v)
    val localInHistory: StateFlow<Boolean> = prefs.localInHistory
    fun setLocalInHistory(v: Boolean) = prefs.setLocalInHistory(v)
    val showHiddenFiles: StateFlow<Boolean> = prefs.showHiddenFiles
    fun setShowHiddenFiles(v: Boolean) = prefs.setShowHiddenFiles(v)
    val resumePrompt: StateFlow<Boolean> = prefs.resumePrompt
    fun setResumePrompt(v: Boolean) = prefs.setResumePrompt(v)
    val playConfirm: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.playConfirm
    fun setPlayConfirm(v: Boolean) = prefs.setPlayConfirm(v)
    val showNsfw = prefs.showNsfw
    val hiddenSources = prefs.hiddenSources
    // §captcha-non-intrusif
    val captchaAutoOpen = prefs.captchaAutoOpen
    fun setCaptchaAutoOpen(v: Boolean) = prefs.setCaptchaAutoOpen(v)
    val captchaMutedHosts = prefs.captchaMutedHosts
    fun muteCaptchaHost(raw: String) = prefs.muteCaptchaHost(raw)
    fun unmuteCaptchaHost(raw: String) = prefs.unmuteCaptchaHost(raw)
    val hideNsfwCatalog = prefs.hideNsfwCatalog
    fun setHideNsfwCatalog(v: Boolean) = prefs.setHideNsfwCatalog(v)
    fun setSourceHidden(id: String, hidden: Boolean) = prefs.setSourceHidden(id, hidden)
    fun showAllSources() = prefs.showAllSources()
    fun setShowNsfw(v: Boolean) = prefs.setShowNsfw(v)
    val hideFloatingBar = prefs.hideFloatingBar
    fun setHideFloatingBar(v: Boolean) = prefs.setHideFloatingBar(v)
    val floatingBar = prefs.floatingBar
    fun setFloatingBar(v: Boolean) = prefs.setFloatingBar(v)
    val navLabelMode = prefs.navLabelMode
    fun setNavLabelMode(v: String) = prefs.setNavLabelMode(v)
    val barScale = prefs.barScale
    fun setBarScale(v: Float) = prefs.setBarScale(v)
    val barLift = prefs.barLift
    fun setBarLift(v: Int) = prefs.setBarLift(v)
    val barWide = prefs.barWide
    fun setBarWide(v: Boolean) = prefs.setBarWide(v)
    val subScale = prefs.subScale
    fun setSubScale(v: Float) = prefs.setSubScale(v)
    val subBgAlpha = prefs.subBgAlpha
    fun setSubBgAlpha(v: Int) = prefs.setSubBgAlpha(v)
    val subBottom = prefs.subBottom
    fun setSubBottom(v: Int) = prefs.setSubBottom(v)
    val subTextColor = prefs.subTextColor
    fun setSubTextColor(v: Int) = prefs.setSubTextColor(v)
    val customDohUrl = prefs.customDohUrl
    fun setCustomDohUrl(v: String) = prefs.setCustomDohUrl(v)
    val posterShape: kotlinx.coroutines.flow.StateFlow<String> = prefs.posterShape
    fun setPosterShape(v: String) = prefs.setPosterShape(v)
    val seasonPosterShape: kotlinx.coroutines.flow.StateFlow<String> = prefs.seasonPosterShape
    fun setSeasonPosterShape(v: String) = prefs.setSeasonPosterShape(v)
    val localPosterShape: kotlinx.coroutines.flow.StateFlow<String> = prefs.localPosterShape
    fun setLocalPosterShape(v: String) = prefs.setLocalPosterShape(v)
    val privatePlayback: kotlinx.coroutines.flow.StateFlow<Boolean> = prefs.privatePlayback
    fun setPrivatePlayback(v: Boolean) = prefs.setPrivatePlayback(v)

    val autoFrameRate: StateFlow<Boolean> = prefs.autoFrameRate
    fun setAutoFrameRate(v: Boolean) {
        prefs.setAutoFrameRate(v)
        toastState(if (v) "Fréquence d'images auto (Hz) activée" else "Fréquence d'images auto désactivée")
    }
    val autoUpdateExtensions: StateFlow<Boolean> = prefs.autoUpdateExtensions
    fun setAutoUpdateExtensions(v: Boolean) {
        prefs.setAutoUpdateExtensions(v)
        toastState(if (v) "Mises à jour auto des extensions activées" else "Mises à jour auto des extensions désactivées")
    }
    val mergeLocalLibrary: StateFlow<Boolean> = prefs.mergeLocalLibrary
    fun setMergeLocalLibrary(v: Boolean) {
        prefs.setMergeLocalLibrary(v)
        toastState(if (v) "Fusion bibliothèque locale & en ligne activée" else "Séparation bibliothèque locale & en ligne")
    }
    val allowMobileData: StateFlow<Boolean> = prefs.allowMobileData
    fun setAllowMobileData(v: Boolean) {
        prefs.setAllowMobileData(v)
        refreshDownloadWorkConstraints()
    }
    val airingNotifications: StateFlow<Boolean> = prefs.airingNotifications
    fun setAiringNotifications(v: Boolean) = prefs.setAiringNotifications(v)
    val autoMarkWatched: StateFlow<Boolean> = prefs.autoMarkWatched
    fun setAutoMarkWatched(v: Boolean) = prefs.setAutoMarkWatched(v)
    val enrichWithTmdb: StateFlow<Boolean> = prefs.enrichWithTmdb
    fun setEnrichWithTmdb(v: Boolean) = prefs.setEnrichWithTmdb(v)

    /** §rendu-vidéo : TextureView (filtres) ou SurfaceView (perf/HDR). */
    val videoRender: StateFlow<String> = prefs.videoRender
    fun setVideoRender(v: String) { prefs.setVideoRender(v) }

    // ---------------------------------------------------------------- §1 Décodeur, §1.1 Deband, §2–2.3 HDR & hdr-toys
    val isVulkanSupported: Boolean = prefs.isVulkanSupported
    val playerProfile: StateFlow<String> = prefs.playerProfile
    fun setPlayerProfile(v: String) = prefs.setPlayerProfile(v)
    val tryHwDec: StateFlow<Boolean> = prefs.tryHwDec
    fun setTryHwDec(v: Boolean) = prefs.setTryHwDec(v)
    val requestedDecoder: StateFlow<String> = prefs.requestedDecoder
    fun setRequestedDecoder(v: String) = prefs.setRequestedDecoder(v)
    val mediacodecEmbed: StateFlow<Boolean> = prefs.mediacodecEmbed
    fun setMediacodecEmbed(v: Boolean) = prefs.setMediacodecEmbed(v)

    /** §shaders : chaine multi-passes, liste ORDONNEE d'identifiants. */
    val shaderChain: StateFlow<List<String>> = prefs.shaderChain
    fun setShaderChain(ids: List<String>) = prefs.setShaderChain(ids)
    val gpuNext: StateFlow<Boolean> = prefs.gpuNext
    fun setGpuNext(v: Boolean) = prefs.setGpuNext(v)
    val useVulkan: StateFlow<Boolean> = prefs.useVulkan
    fun setUseVulkan(v: Boolean) = prefs.setUseVulkan(v)
    val vulkanFrameImport: StateFlow<String> = prefs.vulkanFrameImport
    fun setVulkanFrameImport(v: String) = prefs.setVulkanFrameImport(v)
    val dolbyVisionDirect: StateFlow<Boolean> = prefs.dolbyVisionDirect
    fun setDolbyVisionDirect(v: Boolean) = prefs.setDolbyVisionDirect(v)
    val doviProfile7: StateFlow<String> = prefs.doviProfile7
    fun setDoviProfile7(v: String) = prefs.setDoviProfile7(v)
    val keepVideoFrameBetweenFiles: StateFlow<Boolean> = prefs.keepVideoFrameBetweenFiles
    fun setKeepVideoFrameBetweenFiles(v: Boolean) = prefs.setKeepVideoFrameBetweenFiles(v)
    val useYuv420p: StateFlow<Boolean> = prefs.useYuv420p
    fun setUseYuv420p(v: Boolean) = prefs.setUseYuv420p(v)
    val playbackEngine: StateFlow<String> = prefs.playbackEngine
    fun setPlaybackEngine(v: String) = prefs.setPlaybackEngine(v)

    val debanding: StateFlow<String> = prefs.debanding
    fun setDebanding(v: String) = prefs.setDebanding(v)
    val debandIterations: StateFlow<Int> = prefs.debandIterations
    fun setDebandIterations(v: Int) = prefs.setDebandIterations(v)
    val debandThreshold: StateFlow<Int> = prefs.debandThreshold
    fun setDebandThreshold(v: Int) = prefs.setDebandThreshold(v)
    val debandRange: StateFlow<Int> = prefs.debandRange
    fun setDebandRange(v: Int) = prefs.setDebandRange(v)
    val debandGrain: StateFlow<Int> = prefs.debandGrain
    fun setDebandGrain(v: Int) = prefs.setDebandGrain(v)

    val hdrScreenOutput: StateFlow<Boolean> = prefs.hdrScreenOutput
    fun setHdrScreenOutput(v: Boolean) = prefs.setHdrScreenOutput(v)
    val hdrScreenMode: StateFlow<String> = prefs.hdrScreenMode
    fun setHdrScreenMode(v: String) = prefs.setHdrScreenMode(v)
    val hdrLastSelectedMode: StateFlow<String> = prefs.hdrLastSelectedMode
    val boostSdrToHdr: StateFlow<Boolean> = prefs.boostSdrToHdr
    fun setBoostSdrToHdr(v: Boolean) = prefs.setBoostSdrToHdr(v)
    // §fantomes (tranche 1) : liquidGlassInHdr retiré de l'UI (aucun
    // consommateur) ; le stockage AppPrefs est conservé.
    val enableHdrToys: StateFlow<Boolean> = prefs.enableHdrToys
    fun setEnableHdrToys(v: Boolean) = prefs.setEnableHdrToys(v)
    val hdrToysToneMapping: StateFlow<String> = prefs.hdrToysToneMapping
    fun setHdrToysToneMapping(v: String) = prefs.setHdrToysToneMapping(v)
    val astraRefWhite: StateFlow<Float> = prefs.astraRefWhite
    fun setAstraRefWhite(v: Float) = prefs.setAstraRefWhite(v)
    val astraContrastRatio: StateFlow<Float> = prefs.astraContrastRatio
    fun setAstraContrastRatio(v: Float) = prefs.setAstraContrastRatio(v)
    val astraAutoExpAnchor: StateFlow<Float> = prefs.astraAutoExpAnchor
    fun setAstraAutoExpAnchor(v: Float) = prefs.setAstraAutoExpAnchor(v)
    val astraAutoExpLimitNeg: StateFlow<Float> = prefs.astraAutoExpLimitNeg
    fun setAstraAutoExpLimitNeg(v: Float) = prefs.setAstraAutoExpLimitNeg(v)
    val astraAutoExpLimitPos: StateFlow<Float> = prefs.astraAutoExpLimitPos
    fun setAstraAutoExpLimitPos(v: Float) = prefs.setAstraAutoExpLimitPos(v)
    val astraAutoExpLimitInput: StateFlow<Boolean> = prefs.astraAutoExpLimitInput
    fun setAstraAutoExpLimitInput(v: Boolean) = prefs.setAstraAutoExpLimitInput(v)
    val astraExposureValue: StateFlow<Float> = prefs.astraExposureValue
    fun setAstraExposureValue(v: Float) = prefs.setAstraExposureValue(v)
    val astraShadowWeight: StateFlow<Float> = prefs.astraShadowWeight
    fun setAstraShadowWeight(v: Float) = prefs.setAstraShadowWeight(v)
    val hdrToysGamutMapping: StateFlow<String> = prefs.hdrToysGamutMapping
    fun setHdrToysGamutMapping(v: String) = prefs.setHdrToysGamutMapping(v)
    val nativeToneMapping: StateFlow<String> = prefs.nativeToneMapping
    fun setNativeToneMapping(v: String) = prefs.setNativeToneMapping(v)
    val targetPeak: StateFlow<Int> = prefs.targetPeak
    fun setTargetPeak(v: Int) = prefs.setTargetPeak(v)
    val hdrComputePeak: StateFlow<Boolean> = prefs.hdrComputePeak
    fun setHdrComputePeak(v: Boolean) = prefs.setHdrComputePeak(v)
    val gamutMappingMode: StateFlow<String> = prefs.gamutMappingMode
    fun setGamutMappingMode(v: String) = prefs.setGamutMappingMode(v)
    val inverseToneMapping: StateFlow<Boolean> = prefs.inverseToneMapping
    fun setInverseToneMapping(v: Boolean) = prefs.setInverseToneMapping(v)
    val mpvSharpen: StateFlow<Float> = prefs.mpvSharpen
    fun setMpvSharpen(v: Float) = prefs.setMpvSharpen(v)
    fun currentRenderConfig(): dev.endlesssea.player.PlayerRenderConfig = prefs.buildPlayerRenderConfig()

    fun setAccentGlassLink(v: Boolean) { prefs.setAccentLinkedToGlass(v) }
    fun setLogoTint(v: String) { prefs.setLogoTint(v); toastState(if (v == "original") "Logo original" else "Logo teinté $v") }
    fun setFontId(v: String) {
        prefs.setFontId(v)
        themeDataStore.setFontId(v)
        toastState("Police appliquée")
    }
    fun setDnsMode(v: String) {
        prefs.setDnsMode(v)
        val label = when (v) {
            "system" -> "DNS système (par défaut)"
            "cloudflare" -> "DNS Cloudflare (1.1.1.1)"
            "google" -> "DNS Google (8.8.8.8)"
            "quad9" -> "DNS Quad9"
            "adguard" -> "DNS AdGuard"
            "mullvad" -> "DNS Mullvad"
            "custom" -> "DNS personnalisé (DoH)"
            else -> "DNS mis à jour"
        }
        toastState(if (v == "system") label else "$label — actif au prochain redémarrage")
    }
    /** Choisit / retire l'image de fond (URI pris en charge en dur pour survire aux redémarrages). */
    fun setBgImage(uri: String?) { prefs.setBgImage(uri); toastState(if (uri != null) "Image de fond appliquée" else "Image de fond retirée") }
    fun setBgDim(v: Int) { prefs.setBgDim(v) }
    fun setPreferredAudioLang(v: String) {
        prefs.setPreferredAudioLang(v)
        toastState("Langue préférée : " + when (v) { "vf" -> "VF"; "vostfr" -> "VOSTFR"; "vo" -> "VO"; else -> "Auto" })
    }
    fun setPreferredPlaybackQuality(v: String) {
        prefs.setPreferredPlaybackQuality(v)
        toastState("Qualité de lecture préférée : " + if (v == "auto") "Auto" else "${v}p")
    }
    fun setGlassScrim(v: Int) { prefs.setGlassScrim(v) }
    fun setCardStyle(v: String) { prefs.setCardStyle(v) }
    fun setSkipSeconds(v: Int) { prefs.setSkipSeconds(v) }
    fun setBarTab(route: String, enabled: Boolean) { prefs.setBarTab(route, enabled) }
    fun moveTab(route: String, delta: Int) { prefs.moveTab(route, delta) }
    fun setBarMargin(dp: Int) { prefs.setBarMargin(dp) }
    val startTab = prefs.startTab
    fun setStartTab(v: String) = prefs.setStartTab(v)
    val blockCapture = prefs.blockCapture
    fun setBlockCapture(v: Boolean) = prefs.setBlockCapture(v)
    val playerScreenBrightness = prefs.playerScreenBrightness
    fun setPlayerScreenBrightness(v: Int) = prefs.setPlayerScreenBrightness(v)
    fun setAccent(name: String) {
        prefs.setAccent(name)
        themeDataStore.setAccentPreset(name)
    }
    fun setPalette(id: String) {
        val palette = dev.endlesssea.app.ui.theme.AppPalettes.byId(id)
        prefs.setPalette(palette.id)
        prefs.setAccent(dev.endlesssea.app.ui.theme.ThemeConfig.ACCENT_FOLLOW_PALETTE)
        themeDataStore.setPaletteId(palette.id)
        toastState("Ambiance ${palette.label}")
    }

    // ------------------------------------------------- réglages par extension

    /** Ouvre la boîte des réglages de l'extension [pkg] (déclaration chargée à la demande). */
    fun openExtSettings(pkg: String, name: String) = safeLaunch {
        set { copy(extSettingsLoading = true, editingExt = null) }
        val decl = runCatching { registry.instance(pkg).settings() }
            .onFailure { toastState("Impossible de lire les réglages de « $name » : ${it.message}") }
            .getOrNull()
        if (!decl.isNullOrEmpty()) {
            val values = extSettingsStore.getAll(pkg)
            set {
                copy(
                    editingExt = ExtSettingsUi(
                        pkg = pkg, name = name,
                        entries = decl.map { s ->
                            ExtSettingEntryUi(
                                key = s.key, title = s.title, summary = s.summary, type = s.type,
                                options = s.options,
                                minValue = s.minValue, maxValue = s.maxValue,
                                stepValue = s.stepValue, category = s.category,
                                defaultValue = s.defaultValue,
                                value = s.sanitizeValue(values[s.key] ?: s.defaultValue),
                            )
                        },
                    ),
                )
            }
        } else if (decl != null) {
            toastState("« $name » ne déclare aucun réglage")
        }
        set { copy(extSettingsLoading = false) }
    }

    /** Écrit une valeur, invalide l'instance (l'extension la relira au prochain appel). */
    fun saveExtSetting(pkg: String, key: String, value: String) {
        extSettingsStore.set(pkg, key, value)
        safeLaunch { registry.invalidate(pkg) }
        set {
            copy(
                editingExt = editingExt?.let { cur ->
                    cur.copy(entries = cur.entries.map { if (it.key == key) it.copy(value = value) else it })
                },
            )
        }
        toastState("Réglage enregistré — pris en compte à la prochaine ouverture")
    }

    /** §tranche15-E : réinitialise les réglages de l'extension (défauts déclarés). */
    fun resetExtSettings(pkg: String) {
        extSettingsStore.clear(pkg)
        safeLaunch { registry.invalidate(pkg) }
        set {
            copy(
                editingExt = editingExt?.let { cur ->
                    cur.copy(entries = cur.entries.map { it.copy(value = it.defaultValue) })
                },
            )
        }
        toastState("Réglages de l'extension réinitialisés")
    }

    fun closeExtSettings() { set { copy(editingExt = null) } }

    // ---------------------------------------------------------------- genres

    fun addGenre(name: String) = safeLaunch {
        val trimmed = name.trim()
        if (trimmed.isBlank()) { toastState("Nom de genre vide"); return@safeLaunch }
        val nextPosition = (genreDao.observeAll().first().maxOfOrNull { it.position } ?: -1) + 1
        genreDao.upsert(GenreEntity(name = trimmed, position = nextPosition, visible = true))
        toastState("Genre « $trimmed » ajouté")
    }

    fun renameGenre(id: Long, newName: String) = safeLaunch {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) { toastState("Nom vide — rien renommé"); return@safeLaunch }
        genreDao.rename(id, trimmed)
        toastState("Genre renommé en « $trimmed »")
    }

    fun deleteGenre(id: Long) = safeLaunch {
        genreDao.delete(id)
        toastState("Genre supprimé")
    }

    fun toggleGenre(id: Long, visible: Boolean) = safeLaunch {
        genreDao.setVisible(id, visible)
    }

    fun moveGenre(id: Long, delta: Int) = safeLaunch {
        val all = genreDao.observeAll().first()
        val idx = all.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in all.indices) return@safeLaunch
        genreDao.reorder(all[idx].id, all[target].position)
        genreDao.reorder(all[target].id, all[idx].position)
    }

    // --------------------------------------------------------- mises à jour

    fun setUpdateAutoCheck(v: Boolean) {
        prefs.setUpdateAutoCheck(v)
        toastState(if (v) "Recherche de mises à jour automatique activée" else "Recherche automatique désactivée")
    }

    /** Vérification manuelle (« Vérifier les mises à jour »). */
    fun checkForUpdate() = safeLaunch {
        set { copy(updateChecking = true, availableUpdate = null) }
        val latest = updateChecker.latest()
        when {
            latest == null -> toastState("Vérification impossible pour l'instant (réseau ?)")
            updateChecker.isNewer(latest.tag) -> set { copy(availableUpdate = latest) }
            else -> toastState("Vous êtes déjà à jour")
        }
        set { copy(updateChecking = false) }
    }

    fun dismissUpdate() { set { copy(availableUpdate = null) } }

    /** §5 : démarre le téléchargement in-app avec dialogue de progression. */
    fun startUpdate(context: android.content.Context) {
        val info = _uiState.value.availableUpdate ?: return
        set { copy(availableUpdate = null, lastFailedUpdate = info) }
        safeLaunch { updateChecker.downloadUpdate(context, info) }
    }

    fun retryUpdateDownload(context: android.content.Context, update: dev.endlesssea.app.update.AppUpdateInfo) {
        safeLaunch { updateChecker.downloadUpdate(context, update) }
    }

    fun setAppLockCode(code: String) {
        prefs.setAppLockCode(code)
        toastState(if (code.trim().length < 4) "Code retiré" else "Code enregistré")
    }

    fun toastState(message: String) { set { copy(message = message) } }
    fun applyQuickPreset(preset: String) {
        when (preset) {
            "balanced" -> {
                setPreferredPlaybackQuality("auto")
                setWifiOnly(false)
                setWifiPrefetch(true)
                setEnableAnimation(true)
                setCardAnimation(true)
                toastState("Préréglage appliqué : Équilibré")
            }
            "eco" -> {
                setPreferredPlaybackQuality("720")
                setWifiOnly(true)
                setWifiPrefetch(false)
                setEnableAnimation(false)
                setCardAnimation(false)
                toastState("Préréglage appliqué : Économie batterie & data")
            }
            "cinema" -> {
                setPreferredPlaybackQuality("1080")
                setWifiOnly(false)
                setWifiPrefetch(true)
                setEnableAnimation(true)
                setCardAnimation(true)
                toastState("Préréglage appliqué : Qualité max")
            }
        }
    }

    fun clearMessage() { set { copy(message = null) } }
    val uiLanguage = prefs.uiLanguage
    fun setUiLanguage(code: String) = prefs.setUiLanguage(code)

    // --------------------------------------------------------- dépôts d'extensions

    fun addRepo(url: String) = safeLaunch {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            toastState("Collez une adresse HTTPS de dépôt (index.json ou dépôt GitHub)")
            return@safeLaunch
        }
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
            toastState("Adresse invalide : elle doit commencer par http:// ou https://")
            return@safeLaunch
        }
        val candidates = dev.endlesssea.app.extensions.ExtensionAddress.indexCandidates(trimmed)
        set { copy(reposSyncing = true) }
        var lastError = "index introuvable"
        for (candidate in candidates) {
            val res = repoManager.addRepository(candidate)
            if (res.isSuccess) {
                val index = res.getOrThrow()
                repoErrors.remove(candidate)
                prefs.rememberExtensionRepo(candidate)
                set { copy(reposSyncing = false) }
                refreshRepoSnapshots()
                toastState("Dépôt ajouté : ${index.name} (${index.extensions.size} module(s))")
                return@safeLaunch
            }
            lastError = res.exceptionOrNull()?.message ?: lastError
        }
        set { copy(reposSyncing = false) }
        toastState("Impossible d'ajouter ce dépôt ($lastError)")
    }

    fun addDemoRepo() {
        addRepo(dev.endlesssea.app.ui.extensions.ExtensionsViewModel.DEMO_REPO_URL)
    }

    fun setRepoEnabled(url: String, enabled: Boolean) = safeLaunch {
        repoDao.setEnabled(url, enabled)
        toastState(if (enabled) "Dépôt activé" else "Dépôt désactivé")
    }

    fun syncRepo(url: String) = safeLaunch {
        set { copy(reposSyncing = true) }
        when (val result = repoManager.sync(url)) {
            is dev.endlesssea.extensions.loader.RepoManager.SyncResult.Fresh -> {
                repoErrors.remove(url)
                toastState("Dépôt « ${result.index.name} » synchronisé (${result.index.extensions.size})")
            }
            is dev.endlesssea.extensions.loader.RepoManager.SyncResult.NotModified -> {
                repoErrors.remove(url)
                toastState("Dépôt déjà à jour")
            }
            is dev.endlesssea.extensions.loader.RepoManager.SyncResult.Failed -> {
                repoErrors[url] = dev.endlesssea.core.net.OfflinePolicy.humanMessage(result.reason)
                toastState("Échec synchronisation : " + dev.endlesssea.core.net.OfflinePolicy.humanMessage(result.reason) + " Cache local conservé.")
            }
        }
        set { copy(reposSyncing = false) }
        refreshRepoSnapshots()
    }

    fun syncAllRepos() = safeLaunch {
        val enabled = repoDao.enabled()
        if (enabled.isEmpty()) {
            toastState("Aucun dépôt activé à synchroniser")
            return@safeLaunch
        }
        set { copy(reposSyncing = true) }
        val results = repoManager.syncAll(enabled.map { it.url })
        var ok = 0
        var failed = 0
        results.forEach { (url, res) ->
            when (res) {
                is dev.endlesssea.extensions.loader.RepoManager.SyncResult.Fresh,
                is dev.endlesssea.extensions.loader.RepoManager.SyncResult.NotModified -> {
                    repoErrors.remove(url)
                    ok++
                }
                is dev.endlesssea.extensions.loader.RepoManager.SyncResult.Failed -> {
                    repoErrors[url] = res.reason
                    failed++
                }
            }
        }
        set { copy(reposSyncing = false) }
        refreshRepoSnapshots()
        toastState(
            if (failed == 0) "Synchronisation terminée ($ok dépôt(s))"
            else "$ok synchronisé(s), $failed en échec",
        )
    }

    fun removeRepo(url: String) = safeLaunch {
        repoManager.removeRepository(url)
        prefs.forgetExtensionRepo(url)
        repoErrors.remove(url)
        toastState("Dépôt supprimé")
    }

    private suspend fun refreshRepoSnapshots() {
        val current = repoDao.all()
        set {
            copy(
                repos = current.map { r ->
                    SettingsRepoUi(
                        url = r.url,
                        name = r.name,
                        enabled = r.enabled,
                        lastSyncAt = r.lastSyncAt,
                        extensionCount = repoManager.cachedIndex(r.url)?.extensions?.size ?: 0,
                        error = repoErrors[r.url],
                    )
                },
            )
        }
    }
}
