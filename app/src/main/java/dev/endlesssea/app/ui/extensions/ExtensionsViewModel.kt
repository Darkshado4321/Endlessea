package dev.endlesssea.app.ui.extensions

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.extensions.ExtensionVersions
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.ExtensionEntity
import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.extensions.api.manifest.ExtensionManifest
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import dev.endlesssea.extensions.api.manifest.RepositoryIndex
import dev.endlesssea.extensions.loader.ExtensionLoader
import dev.endlesssea.extensions.loader.RepoManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import javax.inject.Inject

data class RepoUi(
    val url: String,
    val name: String,
    val enabled: Boolean,
    val iconUrl: String? = null,
    val lastSyncAt: Long = 0L,
    val error: String? = null,
)

data class ExtensionUi(
    val pkg: String,
    val name: String,
    val version: Int,
    val versionName: String,
    val enabled: Boolean,
    val permissions: List<String>,
    val lastError: String?,
    val iconUrl: String? = null,
    val author: String = "",
    val description: String = "",
    val origin: String = "",
    val sourceUrl: String? = null,
    val packageSha256: String = "",
    val languages: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val format: String = ".esx",
    val canMigrateToJs: Boolean = false,
)

data class RepoEntryUi(
    val entry: RepoExtensionEntry,
    val repoUrl: String,
    val installedVersion: Int,
    val installedVersionName: String = "",
    val installedSha: String = "",
    val repoName: String = "",
)

data class ExtensionsUiState(
    val repos: List<RepoUi> = emptyList(),
    val extensions: List<ExtensionUi> = emptyList(),
    val repoEntries: List<RepoEntryUi> = emptyList(),
    val busy: Boolean = false,
    val installingIds: Set<String> = emptySet(),
    val batchProgress: Pair<Int, Int>? = null,
    val message: String? = null,
    /** Boîte de réglages d'extension ouverte (déclaration chargée à la demande). */
    val editingExt: dev.endlesssea.app.ui.settings.ExtSettingsUi? = null,
)

@HiltViewModel
class ExtensionsViewModel @Inject constructor(
    private val repoDao: RepoDao,
    private val extensionDao: ExtensionDao,
    private val repoManager: RepoManager,
    private val loader: ExtensionLoader,
    private val registry: dev.endlesssea.extensions.loader.ExtensionRegistry,
    private val sharedExtractors: dev.endlesssea.extensions.loader.SharedExtractorRegistry,
    private val extSettingsStore: dev.endlesssea.app.data.ExtensionSettingsStore,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val healthMonitor: dev.endlesssea.app.extensions.SourceHealthMonitor,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    companion object {
        /** Dépôt de démonstration servi publiquement par le dépôt GitHub Endless Sea. */
        const val DEMO_REPO_URL =
            "https://raw.githubusercontent.com/Darkshado4321/endlesssea-extensions/main/index.json"
    }

    /** §langues-extensions : filtre de langue des sources (vide = toutes). */
    val languages: StateFlow<Set<String>> = prefs.extLanguages
    fun toggleLanguage(code: String) = prefs.toggleExtLanguage(code)
    fun clearLanguages() = prefs.clearExtLanguages()
    val autoUpdateExtensions = prefs.autoUpdateExtensions
    fun setAutoUpdateExtensions(v: Boolean) = prefs.setAutoUpdateExtensions(v)
    val favoriteExtensions = prefs.favoriteExtensions
    fun toggleFavoriteExtension(id: String) = prefs.toggleFavoriteExtension(id)
    val sourcePriority = prefs.sourcePriority
    val languagePriority = prefs.languagePriority
    val playbackPriorityOrder = prefs.playbackPriorityOrder
    val downloadPriorityOrder = prefs.downloadPriorityOrder
    val preferDirectDownload = prefs.preferDirectDownload
    fun saveSourcePriority(sources: List<String>, languages: List<String>) {
        prefs.setSourcePriority(sources)
        prefs.setLanguagePriority(languages)
    }
    fun savePriorityCriteria(playbackIds: List<String>, downloadIds: List<String>, preferDirect: Boolean) {
        prefs.setPlaybackPriorityOrder(playbackIds)
        prefs.setDownloadPriorityOrder(downloadIds)
        prefs.setPreferDirectDownload(preferDirect)
    }
    val showNsfw = prefs.showNsfw
    fun setShowNsfw(v: Boolean) = prefs.setShowNsfw(v)
    val analyticsSummary = analytics.summary
    fun setAnalyticsOptIn(enabled: Boolean) {
        analytics.setOptIn(enabled)
        _uiState.value = _uiState.value.copy(
            message = if (enabled) "Analytique locale activée (sans PII)" else "Analytique locale désactivée",
        )
    }
    fun purgeAnalytics() {
        analytics.purgeData(keepOptInChoice = true)
        _uiState.value = _uiState.value.copy(message = "Statistiques d'extensions effacées")
    }
    fun exportAnalyticsJson(): String = analytics.exportAnonymizedJson()

    private val _uiState = MutableStateFlow(ExtensionsUiState())
    val uiState: StateFlow<ExtensionsUiState> = _uiState

    private val _contributedExtractors = MutableStateFlow<List<dev.endlesssea.extensions.loader.SharedExtractorRegistry.ContributedExtractorInfo>>(emptyList())
    val contributedExtractors: StateFlow<List<dev.endlesssea.extensions.loader.SharedExtractorRegistry.ContributedExtractorInfo>> = _contributedExtractors

    private val _extractorTestResult = MutableStateFlow<String?>(null)
    val extractorTestResult: StateFlow<String?> = _extractorTestResult

    val healthReports = healthMonitor.reports
    val healthChecking = healthMonitor.checking

    fun checkAllSourcesHealth() = safeLaunch {
        healthMonitor.checkAllEnabled()
        val values = healthMonitor.reports.value.values
        val ok = values.count { it.status == dev.endlesssea.app.extensions.SourceHealthStatus.HEALTHY }
        val down = values.count { it.status == dev.endlesssea.app.extensions.SourceHealthStatus.DOWN }
        _uiState.value = _uiState.value.copy(
            message = "Santé des sources : $ok OK" + if (down > 0) " · $down en panne" else "",
        )
    }

    fun checkSingleSourceHealth(pkg: String) = safeLaunch {
        val rep = healthMonitor.checkSingle(pkg)
        _uiState.value = _uiState.value.copy(
            message = "${rep.name} : ${rep.detail} (${rep.latencyMs} ms)",
        )
    }

    /** Derniers index synchronisés (mémoire — re-synchronisation manuelle possible). */
    private val cachedIndexes = linkedMapOf<String, RepositoryIndex>()
    private val repoErrors = linkedMapOf<String, String>()
    private val extSettingsLoading = MutableStateFlow(false)

    init {
        refreshContributedExtractors()
        safeLaunch {
            runCatching { dev.endlesssea.app.extensions.RepoBootstrap.ensure(repoDao, prefs) }
            repoDao.all().forEach { repo ->
                repoManager.cachedIndex(repo.url)?.let { cachedIndexes[repo.url] = it }
            }
            if (cachedIndexes.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(repoEntries = buildEntries(_uiState.value.extensions.toEntities()))
            }
            syncAllNow()
        }
        safeLaunch {
            repoDao.observeAll().collect { repos ->
                _uiState.value = _uiState.value.copy(
                    repos = repos.map {
                        RepoUi(
                            url = it.url,
                            name = it.name,
                            enabled = it.enabled,
                            iconUrl = cachedIndexes[it.url]?.iconUrl,
                            lastSyncAt = it.lastSyncAt,
                            error = repoErrors[it.url],
                        )
                    },
                )
            }
        }
        safeLaunch {
            extensionDao.observeInstalled().collect { exts ->
                val icons = cachedIndexes.values.flatMap { it.extensions }.associate { it.id to it.iconUrl }
                _uiState.value = _uiState.value.copy(
                    extensions = exts.map { e -> e.toUi().let { u -> u.copy(iconUrl = u.iconUrl ?: icons[e.pkg]) } },
                    repoEntries = buildEntries(exts),
                )
                refreshContributedExtractors()
            }
        }
    }

    private fun ExtensionEntity.toUi(): ExtensionUi {
        val published = cachedIndexes.entries.firstNotNullOfOrNull { (url, index) ->
            index.extensions.firstOrNull { it.id == pkg }?.let { url to it }
        }
        val source = published?.first ?: repoUrl
        val authorName = published?.second?.author?.name?.ifBlank { null } ?: author
        val description = published?.second?.description?.get("fr")
            ?: published?.second?.description?.values?.firstOrNull()
            ?: descriptionJson.substringAfter(":", "").trim().trim('"').trim('{', '}')
        val langs = published?.second?.languages?.takeIf { it.isNotEmpty() } ?: parseJsonStringList(languagesJson)
        val mediaTypes = published?.second?.types?.takeIf { it.isNotEmpty() } ?: parseJsonStringList(typesJson)
        val extDir = File(File(context.filesDir, "extensions"), "$pkg/$version")
        val hasJs = File(extDir, "$pkg.js").exists()
        val hasJson = File(extDir, "$pkg.json").exists()
        val detectedFormat = when {
            hasJs -> ".js"
            hasJson -> ".json"
            File(extDir, "$pkg.esx").exists() -> ".esx"
            published?.second?.apkUrl?.substringBefore('?')?.endsWith(".js", true) == true -> ".js"
            published?.second?.apkUrl?.substringBefore('?')?.endsWith(".json", true) == true -> ".json"
            else -> ".esx"
        }
        return ExtensionUi(
            pkg = pkg,
            name = name,
            version = version,
            versionName = versionName,
            enabled = status == "ENABLED",
            packageSha256 = packageSha256,
            iconUrl = iconUrl ?: published?.second?.iconUrl,
            permissions = parseJsonStringList(permissionsJson),
            lastError = lastError,
            author = authorName,
            description = description,
            origin = dev.endlesssea.app.extensions.ExtensionOrigin.label(source, authorName),
            sourceUrl = source,
            languages = langs,
            types = mediaTypes,
            format = detectedFormat,
            canMigrateToJs = !hasJs && hasJson,
        )
    }

    private fun parseJsonStringList(raw: String): List<String> =
        raw.removeSurrounding("[", "]")
            .split(",")
            .map { p -> p.trim().removeSurrounding("\"") }
            .filter { it.isNotBlank() }

    private fun buildEntries(installed: List<ExtensionEntity>): List<RepoEntryUi> {
        val byPkg = installed.associateBy { it.pkg }
        return cachedIndexes.entries.flatMap { (repoUrl, index) ->
            val label = index.name.ifBlank { repoUrl.substringAfterLast('/') }
            index.extensions.map { entry ->
                val current = byPkg[entry.id]
                RepoEntryUi(
                    entry = entry,
                    repoUrl = repoUrl,
                    installedVersion = current?.version ?: 0,
                    installedVersionName = current?.versionName.orEmpty(),
                    installedSha = current?.packageSha256.orEmpty(),
                    repoName = label,
                )
            }
        }.sortedBy { it.entry.name }
    }

    // ------------------------------------------------------------------ dépôts

    fun addRepo(url: String) = safeLaunch {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            _uiState.value = _uiState.value.copy(message = "Collez une adresse HTTPS : index.json, dépôt GitHub ou fichier .js / .esx / .json")
            return@safeLaunch
        }
        if (!trimmed.startsWith("http")) {
            _uiState.value = _uiState.value.copy(message = "Adresse invalide : elle doit commencer par http:// ou https://")
            return@safeLaunch
        }
        if (dev.endlesssea.app.extensions.ExtensionAddress.isDirectPackage(trimmed)) {
            installPackageUrl(trimmed)
            return@safeLaunch
        }
        val candidates = dev.endlesssea.app.extensions.ExtensionAddress.indexCandidates(trimmed)
        _uiState.value = _uiState.value.copy(busy = true, message = "Recherche du dépôt…")
        var last = "index introuvable"
        for (candidate in candidates) {
            val result = repoManager.addRepository(candidate)
            if (result.isSuccess) {
                val index = result.getOrThrow()
                cachedIndexes[candidate] = index
                repoErrors.remove(candidate)
                prefs.rememberExtensionRepo(candidate)
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    message = "Dépôt ajouté : ${index.name} (${index.extensions.size} extension(s))",
                    repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
                )
                return@safeLaunch
            }
            last = result.exceptionOrNull()?.message ?: last
        }
        _uiState.value = _uiState.value.copy(
            busy = false,
            message = "Aucun index trouvé ($last). Une release n'est pas obligatoire : collez index.json ou un fichier .js / .esx / .json.",
        )
    }

    private suspend fun installPackageUrl(url: String) {
        _uiState.value = _uiState.value.copy(busy = true, message = "Téléchargement du paquet…")
        val startedMs = System.currentTimeMillis()
        val file = runCatching { downloadPackage(url) }.getOrElse { err ->
            analytics.recordInstall(
                extensionId = url,
                source = dev.endlesssea.core.analytics.ExtensionInstallSource.DIRECT_URL,
                success = false,
                rawErrorReason = err.message,
                throwable = err,
                durationMs = System.currentTimeMillis() - startedMs,
            )
            _uiState.value = _uiState.value.copy(busy = false, message = "Téléchargement impossible : ${err.message ?: "erreur"}")
            return
        }
        pendingSha = ""
        pendingNsfw = false
        val result = loader.installLocal(
            src = file,
            locale = locale(),
            source = dev.endlesssea.core.analytics.ExtensionInstallSource.DIRECT_URL,
        )
        file.delete()
        handleInstallResult(result)
    }

    private suspend fun downloadPackage(url: String): File = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", dev.endlesssea.core.net.HttpClients.USER_AGENT)
        conn.connect()
        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
        val bytes = conn.inputStream.use { it.readBytes() }
        if (bytes.size > 32 * 1024 * 1024) error("paquet trop volumineux")
        val isZip = bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val isJson = bytes.firstOrNull { !it.toInt().toChar().isWhitespace() }?.toInt()?.toChar() == '{'
        val headText = runCatching { String(bytes.take(4096).toByteArray(), Charsets.UTF_8) }.getOrDefault("")
        val isJs = !isZip && !isJson && (
            url.substringBefore('?').substringBefore('#').endsWith(".js", true) ||
                headText.contains("@manifest")
            )
        if (!isZip && !isJson && !isJs) error("ce lien n'est ni un script .js, ni un paquet .esx, ni un module .json")
        val ext = when {
            isJs -> "js"
            isJson -> "json"
            else -> "esx"
        }
        File(context.cacheDir, "ext-${System.currentTimeMillis()}.$ext").apply { writeBytes(bytes) }
    }

    private fun List<ExtensionUi>.toEntities() = map {
        ExtensionEntity(
            pkg = it.pkg, name = it.name, version = it.version, versionName = it.versionName,
            apiVersion = 1, status = if (it.enabled) "ENABLED" else "DISABLED",
            iconUrl = it.iconUrl,
        )
    }

    fun syncAll() = safeLaunch { syncAllNow() }

    fun syncRepo(url: String) = safeLaunch {
        _uiState.value = _uiState.value.copy(busy = true)
        when (val result = repoManager.sync(url)) {
            is RepoManager.SyncResult.Fresh -> {
                cachedIndexes[url] = result.index
                repoErrors.remove(url)
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
                    message = "Dépôt « ${result.index.name} » synchronisé (${result.index.extensions.size} extension(s))",
                )
            }
            is RepoManager.SyncResult.NotModified -> {
                repoManager.cachedIndex(url)?.let { cachedIndexes[url] = it }
                repoErrors.remove(url)
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
                    message = "Dépôt déjà à jour",
                )
            }
            is RepoManager.SyncResult.Failed -> {
                val recovered = recoverIndex(url)
                if (recovered != null) {
                    repoErrors.remove(url)
                    _uiState.value = _uiState.value.copy(
                        busy = false,
                        repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
                        message = "Dépôt récupéré et synchronisé (${recovered.extensions.size})",
                    )
                } else {
                    repoErrors[url] = result.reason
                    refreshRepoUiErrors()
                    _uiState.value = _uiState.value.copy(
                        busy = false,
                        message = "Échec de synchronisation : ${result.reason}",
                    )
                }
            }
        }
    }

    private suspend fun syncAllNow() {
        val repos = repoDao.enabled()
        if (repos.isEmpty()) {
            _uiState.value = _uiState.value.copy(message = "Aucun dépôt activé à synchroniser")
            return
        }
        _uiState.value = _uiState.value.copy(busy = true)
        val results = repoManager.syncAll(repos.map { it.url })
        var ok = 0
        var failed = 0
        results.forEach { (url, result) ->
            when (result) {
                is RepoManager.SyncResult.Fresh -> {
                    cachedIndexes[url] = result.index
                    repoErrors.remove(url)
                    ok++
                }
                is RepoManager.SyncResult.NotModified -> {
                    repoManager.cachedIndex(url)?.let { cachedIndexes[url] = it }
                    repoErrors.remove(url)
                    ok++
                }
                is RepoManager.SyncResult.Failed -> {
                    val recovered = recoverIndex(url)
                    if (recovered != null) {
                        repoErrors.remove(url)
                        ok++
                    } else {
                        repoManager.cachedIndex(url)?.let { cachedIndexes[url] = it }
                        repoErrors[url] = result.reason
                        failed++
                    }
                }
            }
        }
        val updated = if (prefs.autoUpdateExtensions.value && dev.endlesssea.app.net.MobileData.allowed(context)) {
            runCatching {
                dev.endlesssea.app.extensions.ExtensionAutoUpdate.apply(
                    extensionDao, repoDao, repoManager, loader, registry,
                )
            }.getOrDefault(0)
        } else 0
        refreshRepoUiErrors()
        _uiState.value = _uiState.value.copy(
            busy = false,
            repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
            message = if (failed == 0) {
                "Synchronisation terminée ($ok dépôt(s))" +
                    if (updated > 0) " · $updated mise(s) à jour appliquée(s)" else ""
            } else {
                "$ok synchronisé(s), $failed en échec (cache local conservé)"
            },
        )
    }

    private fun refreshRepoUiErrors() {
        _uiState.value = _uiState.value.copy(
            repos = _uiState.value.repos.map { r ->
                r.copy(error = repoErrors[r.url], iconUrl = cachedIndexes[r.url]?.iconUrl ?: r.iconUrl)
            },
        )
    }

    private suspend fun recoverIndex(url: String): RepositoryIndex? {
        val candidates = dev.endlesssea.app.extensions.ExtensionAddress.indexCandidates(url).filter { it != url }.take(3)
        for (candidate in candidates) {
            val index = repoManager.peekIndex(candidate) ?: continue
            repoManager.replaceRepositoryUrl(url, candidate, index)
            cachedIndexes.remove(url)
            cachedIndexes[candidate] = index
            prefs.forgetExtensionRepo(url)
            prefs.rememberExtensionRepo(candidate)
            return index
        }
        return null
    }

    fun setRepoEnabled(url: String, enabled: Boolean) = safeLaunch {
        repoDao.setEnabled(url, enabled)
        _uiState.value = _uiState.value.copy(message = if (enabled) "Dépôt activé" else "Dépôt désactivé")
    }

    fun removeRepo(url: String) = safeLaunch {
        repoManager.removeRepository(url)
        prefs.forgetExtensionRepo(url)
        cachedIndexes.remove(url)
        repoErrors.remove(url)
        _uiState.value = _uiState.value.copy(
            repoEntries = buildEntries(_uiState.value.extensions.toEntities()),
            message = "Dépôt supprimé",
        )
    }

    // ------------------------------------------------------------------ install & updates

    fun updateAllInstalled() = safeLaunch {
        _uiState.value = _uiState.value.copy(busy = true, message = "Vérification des mises à jour…")
        syncAllNow()
        val installed = _uiState.value.extensions
        val pending = _uiState.value.repoEntries
            .filter { row ->
                val cur = installed.firstOrNull { it.pkg == row.entry.id } ?: return@filter false
                ExtensionVersions.isNewer(
                    cur.version, cur.versionName,
                    row.entry.version, row.entry.versionName,
                    cur.packageSha256, row.entry.sha256,
                )
            }
            .distinctBy { it.entry.id }
        if (pending.isEmpty()) {
            _uiState.value = _uiState.value.copy(busy = false, batchProgress = null, message = "Toutes les extensions sont à jour")
            return@safeLaunch
        }
        var updated = 0
        pending.forEachIndexed { idx, row ->
            _uiState.value = _uiState.value.copy(
                installingIds = _uiState.value.installingIds + row.entry.id,
                batchProgress = (idx + 1) to pending.size,
            )
            val pinned = extensionDao.byId(row.entry.id)?.certSha256
            when (
                val res = loader.install(
                    url = row.entry.apkUrl,
                    expectedSha256 = row.entry.sha256,
                    pinnedCertSha256 = pinned,
                    locale = locale(),
                    extensionIdHint = row.entry.id,
                    source = dev.endlesssea.core.analytics.ExtensionInstallSource.REPOSITORY,
                )
            ) {
                is ExtensionLoader.InstallResult.Success -> {
                    pendingRepoUrl = row.repoUrl
                    pendingSha = row.entry.sha256
                    pendingNsfw = row.entry.nsfw
                    persistExtension(res.manifest)
                    registry.invalidate(res.manifest.id)
                    updated++
                }
                is ExtensionLoader.InstallResult.Rejected -> {
                    extensionDao.logError(row.entry.id, res.reason)
                }
            }
            _uiState.value = _uiState.value.copy(installingIds = _uiState.value.installingIds - row.entry.id)
        }
        _uiState.value = _uiState.value.copy(
            busy = false,
            batchProgress = null,
            message = "$updated/${pending.size} extension(s) mise(s) à jour",
        )
    }

    private var pendingRepoUrl: String? = null
    private var pendingSha: String = ""
    private var pendingNsfw: Boolean = false

    fun installEntry(entry: RepoExtensionEntry, repoUrlHint: String? = null) = safeLaunch {
        _uiState.value = _uiState.value.copy(
            installingIds = _uiState.value.installingIds + entry.id,
        )
        pendingRepoUrl = repoUrlHint ?: _uiState.value.repoEntries.firstOrNull { it.entry.id == entry.id }?.repoUrl
        pendingSha = entry.sha256
        pendingNsfw = entry.nsfw
        val pinned = extensionDao.byId(entry.id)?.certSha256
        val result = loader.install(
            url = entry.apkUrl,
            expectedSha256 = entry.sha256,
            pinnedCertSha256 = pinned,
            locale = locale(),
            extensionIdHint = entry.id,
            source = dev.endlesssea.core.analytics.ExtensionInstallSource.REPOSITORY,
        )
        _uiState.value = _uiState.value.copy(installingIds = _uiState.value.installingIds - entry.id)
        handleInstallResult(result)
    }

    fun installFromFile(src: File) = safeLaunch {
        pendingSha = ""
        pendingNsfw = false
        _uiState.value = _uiState.value.copy(busy = true)
        val result = loader.installLocal(src, locale())
        handleInstallResult(result)
    }

    private suspend fun handleInstallResult(result: ExtensionLoader.InstallResult) = when (result) {
        is ExtensionLoader.InstallResult.Rejected ->
            _uiState.value = _uiState.value.copy(
                busy = false,
                message = "Installation refusée : ${result.reason}",
            )
        is ExtensionLoader.InstallResult.Success -> {
            persistExtension(result.manifest)
            registry.invalidate(result.manifest.id)
            _uiState.value = _uiState.value.copy(
                busy = false,
                message = "« ${result.manifest.name} » v${result.manifest.versionName} installée",
            )
        }
    }

    private suspend fun persistExtension(manifest: ExtensionManifest) {
        val escape: (String) -> String = { s -> s.replace("\"", "'") }
        val jsonList: (List<String>) -> String = { parts ->
            parts.joinToString(",", "[", "]") { p -> "\"${escape(p)}\"" }
        }
        val previous = extensionDao.byId(manifest.id)
        val description = manifest.description["fr"] ?: manifest.description.values.firstOrNull() ?: ""
        val previousNsfw = previous?.capabilitiesJson?.contains("\"nsfw\":true", ignoreCase = true) == true
        val isNsfw = manifest.nsfw || pendingNsfw || previousNsfw
        pendingNsfw = false
        extensionDao.upsert(
            ExtensionEntity(
                pkg = manifest.id, name = manifest.name,
                version = manifest.version, versionName = manifest.versionName,
                apiVersion = manifest.apiVersion,
                author = manifest.author.name,
                descriptionJson = "{\"fr\":\"${escape(description)}\"}",
                iconUrl = manifest.iconUrl,
                languagesJson = jsonList(manifest.languages),
                typesJson = jsonList(manifest.types),
                capabilitiesJson = "{\"search\":${manifest.capabilities.search},\"servers\":${manifest.capabilities.servers},\"nsfw\":$isNsfw}",
                repoUrl = pendingRepoUrl ?: previous?.repoUrl,
                status = previous?.status ?: "ENABLED",
                trust = "USER_INSTALLED",
                permissionsJson = jsonList(manifest.permissions),
                certSha256 = previous?.certSha256,
                packageSha256 = pendingSha.ifBlank { previous?.packageSha256.orEmpty() },
                lastError = null,
            ),
        )
    }

    fun setExtensionEnabled(pkg: String, enabled: Boolean) = safeLaunch {
        extensionDao.setStatus(pkg, if (enabled) "ENABLED" else "DISABLED")
        registry.invalidate(pkg)
    }

    fun setAllExtensionsEnabled(enabled: Boolean) = safeLaunch {
        val status = if (enabled) "ENABLED" else "DISABLED"
        _uiState.value.extensions.forEach { ext ->
            if (ext.enabled != enabled) {
                extensionDao.setStatus(ext.pkg, status)
                registry.invalidate(ext.pkg)
            }
        }
        _uiState.value = _uiState.value.copy(
            message = if (enabled) "Toutes les extensions activées" else "Toutes les extensions désactivées",
        )
    }

    fun clearExtensionError(pkg: String) = safeLaunch {
        extensionDao.logError(pkg, null)
        registry.invalidate(pkg)
        _uiState.value = _uiState.value.copy(message = "Erreur effacée, source prête")
    }

    fun uninstall(pkg: String) = safeLaunch {
        extensionDao.delete(pkg)
        registry.invalidate(pkg)
        _uiState.value = _uiState.value.copy(message = "Extension désinstallée")
    }

    fun convertExtensionToJs(pkg: String) = safeLaunch {
        val row = extensionDao.byId(pkg) ?: run {
            _uiState.value = _uiState.value.copy(message = "Extension introuvable")
            return@safeLaunch
        }
        val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            migratePackageToJs(row)
        }
        if (ok) {
            registry.invalidate(pkg)
            extensionDao.logError(pkg, null)
            _uiState.value = _uiState.value.copy(
                extensions = _uiState.value.extensions.map { ext ->
                    if (ext.pkg == pkg) ext.copy(format = ".js", canMigrateToJs = false) else ext
                },
                message = "« ${row.name} » migrée vers JavaScript (.js)",
            )
        } else {
            _uiState.value = _uiState.value.copy(
                message = "« ${row.name} » utilise déjà JS ou du bytecode natif .esx",
            )
        }
    }

    fun convertAllJsonToJs() = safeLaunch {
        _uiState.value = _uiState.value.copy(busy = true)
        val snapshot = _uiState.value.extensions
        val convertedPkgs = linkedSetOf<String>()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            snapshot.forEach { ext ->
                val row = extensionDao.byId(ext.pkg) ?: return@forEach
                if (migratePackageToJs(row)) {
                    convertedPkgs += ext.pkg
                }
            }
        }
        convertedPkgs.forEach { pkg ->
            registry.invalidate(pkg)
            extensionDao.logError(pkg, null)
        }
        _uiState.value = _uiState.value.copy(
            busy = false,
            extensions = _uiState.value.extensions.map { ext ->
                if (ext.pkg in convertedPkgs) ext.copy(format = ".js", canMigrateToJs = false) else ext
            },
            message = if (convertedPkgs.isNotEmpty()) {
                "${convertedPkgs.size} extension(s) migrée(s) en .js"
            } else {
                "Aucune extension .json à migrer"
            },
        )
    }

    private fun migratePackageToJs(row: ExtensionEntity): Boolean {
        val dir = File(File(context.filesDir, "extensions"), "${row.pkg}/${row.version}")
        val jsFile = File(dir, "${row.pkg}.js")
        if (jsFile.exists()) return false
        val jsonFile = File(dir, "${row.pkg}.json")
        val rawRules = when {
            jsonFile.exists() -> jsonFile.readText()
            else -> return false
        }
        if (!dev.endlesssea.extensions.loader.JsonToJsConverter.canConvert(rawRules)) return false
        val jsCode = dev.endlesssea.extensions.loader.JsonToJsConverter.convertRulesToJs(rawRules)
        jsFile.writeText(jsCode, Charsets.UTF_8)
        jsonFile.delete()
        return true
    }

    // ------------------------------------------------- réglages par extension

    fun openExtSettings(pkg: String, name: String) = safeLaunch {
        if (extSettingsLoading.value) return@safeLaunch
        extSettingsLoading.value = true
        runCatching { registry.instance(pkg).settings() }
            .onSuccess { decl ->
                if (decl.isEmpty()) {
                    _uiState.value = _uiState.value.copy(message = "« $name » ne déclare aucun réglage")
                } else {
                    val values = extSettingsStore.getAll(pkg)
                    _uiState.value = _uiState.value.copy(
                        editingExt = dev.endlesssea.app.ui.settings.ExtSettingsUi(
                            pkg = pkg, name = name,
                            entries = decl.map { s ->
                                dev.endlesssea.app.ui.settings.ExtSettingEntryUi(
                                    key = s.key, title = s.title, summary = s.summary,
                                    type = s.type, value = values[s.key] ?: s.defaultValue,
                                    options = s.options,
                                )
                            },
                        ),
                    )
                }
            }
            .onFailure {
                _uiState.value = _uiState.value.copy(
                    message = "Impossible de lire les réglages de « $name » : ${it.message}",
                )
            }
        extSettingsLoading.value = false
    }

    fun saveExtSetting(pkg: String, key: String, value: String) {
        extSettingsStore.set(pkg, key, value)
        safeLaunch { registry.invalidate(pkg) }
        _uiState.value = _uiState.value.copy(
            editingExt = _uiState.value.editingExt?.let { cur ->
                cur.copy(entries = cur.entries.map { if (it.key == key) it.copy(value = value) else it })
            },
            message = "Réglage enregistré",
        )
    }

    fun closeExtSettings() { _uiState.value = _uiState.value.copy(editingExt = null) }

    fun refreshContributedExtractors() = safeLaunch {
        _contributedExtractors.value = runCatching {
            sharedExtractors.listContributedExtractors()
        }.getOrDefault(emptyList())
    }

    fun testSharedExtractor(rawUrl: String) = safeLaunch {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            _extractorTestResult.value = "Collez une URL HTTP/HTTPS valide à résoudre."
            return@safeLaunch
        }
        _extractorTestResult.value = "Résolution en cours via les extracteurs d'extensions…"
        val matches = runCatching { sharedExtractors.canResolve(url) }.getOrDefault(false)
        val resolved = runCatching { sharedExtractors.resolveEmbed(url) }.getOrDefault(emptyList())
        _extractorTestResult.value = when {
            resolved.isNotEmpty() -> buildString {
                append("${resolved.size} flux résolu(s) :\n")
                resolved.take(4).forEach { link ->
                    append("• ${link.server} [${link.quality.label}/${link.streamType.name}] -> ${link.url.take(72)}\n")
                }
            }.trim()
            matches -> "Un extracteur correspond à l'hôte, mais aucun flux actif n'a été renvoyé."
            else -> "Aucun extracteur d'extension ne revendique ce domaine (le sniffer universel prendra le relais au téléchargement)."
        }
    }

    fun exportSharedExtractorPackScript(): String {
        val list = _contributedExtractors.value
        val arr = org.json.JSONArray()
        list.distinctBy { it.extractorName }.forEach { info ->
            arr.put(
                org.json.JSONObject().apply {
                    put("name", info.extractorName)
                    put("mainUrl", info.mainUrl)
                    put("hosts", org.json.JSONArray(info.hosts))
                    put("priority", 0)
                    put("requiresReferer", true)
                },
            )
        }
        return buildString {
            appendLine("""// @manifest {"id":"dev.endlesssea.shared.extractors","name":"Pack Extracteurs Partagés","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr","en"],"types":["ANIME","SERIES","MOVIE"],"permissions":["INTERNET","EXTRACTORS"]}""")
            appendLine("// @extractors $arr")
            appendLine()
            appendLine("// Pack d'extracteurs partagés généré par Endless Sea.")
            appendLine("// Toute source .js peut appeler : await extractors.resolve(url, referer)")
            appendLine("async function categories() { return []; }")
            appendLine("async function search() { return { items: [], hasNextPage: false }; }")
            appendLine("async function resolveExtractor(name, url, referer) {")
            appendLine("  return await extractors.resolve(url, referer);")
            appendLine("}")
        }
    }

    fun clearExtractorTestResult() { _extractorTestResult.value = null }

    fun clearMessage() { _uiState.value = _uiState.value.copy(message = null) }

    private fun locale(): String = Locale.getDefault().language
}
