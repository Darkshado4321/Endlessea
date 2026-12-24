package dev.endlesssea.app.extensions

import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.extensions.loader.ExtensionLoader
import dev.endlesssea.extensions.loader.ExtensionRegistry
import dev.endlesssea.extensions.loader.RepoManager
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Met à jour uniquement les extensions déjà installées, depuis le dépôt qui les publie.
 * N'installe jamais une extension nouvelle sans un appui.
 */
object ExtensionAutoUpdate {
    suspend fun apply(
        extensionDao: ExtensionDao,
        repoDao: RepoDao,
        repoManager: RepoManager,
        loader: ExtensionLoader,
        registry: ExtensionRegistry? = null,
    ): Int {
        val installed = extensionDao.observeInstalled().first()
        // §corpus-J : index parsés une fois — avant, chaque extension
        // installée re-parsait chaque index (197 × 207 Kio dans le corpus).
        val indexes = repoDao.enabled().mapNotNull { repo ->
            repoManager.cachedIndex(repo.url)?.let { repo.url to it }
        }
        var updated = 0
        for (ext in installed) {
            // §chantier-E : origine épinglée. Avant, n'importe quel dépôt
            // ajouté pouvait « mettre à jour » n'importe quelle extension
            // installée en publiant le même id en version supérieure.
            // On ne suit que le dépôt d'installation ; sans origine connue
            // (fichier local), pas de mise à jour automatique.
            val originUrl = ext.repoUrl ?: continue
            val originIndex = indexes.firstOrNull { (repoUrl, _) -> repoUrl == originUrl }
                ?.second ?: continue
            val source = originIndex.extensions
                .firstOrNull {
                    it.id == ext.pkg && ExtensionVersions.isNewer(
                        ext.version, ext.versionName, it.version, it.versionName, ext.packageSha256, it.sha256,
                    )
                }
                ?.let { originUrl to it } ?: continue
            val (repoUrl, entry) = source
            if (entry.sha256.isBlank() || entry.apkUrl.isBlank()) continue
            // Compatibilité annoncée vérifiée avant téléchargement.
            if (entry.apiVersion != dev.endlesssea.extensions.api.model.API_VERSION) {
                extensionDao.logError(
                    ext.pkg,
                    "mise à jour ignorée : apiVersion ${entry.apiVersion} incompatible",
                )
                continue
            }
            when (
                val result = loader.install(
                    url = entry.apkUrl,
                    expectedSha256 = entry.sha256,
                    pinnedCertSha256 = ext.certSha256,
                    locale = Locale.getDefault().language,
                    extensionIdHint = ext.pkg,
                    source = dev.endlesssea.core.analytics.ExtensionInstallSource.AUTO_UPDATE,
                )
            ) {
                is ExtensionLoader.InstallResult.Success -> {
                    extensionDao.upsert(
                        ext.copy(
                            version = result.manifest.version,
                            versionName = result.manifest.versionName,
                            author = result.manifest.author.name.ifBlank { ext.author },
                            repoUrl = repoUrl,
                            iconUrl = result.manifest.iconUrl ?: ext.iconUrl,
                            // §corpus-J : une republication peut changer le
                            // drapeau adulte ; il ne doit jamais redescendre
                            // silencieusement, ni rester périmé.
                            capabilitiesJson = run {
                                val wasNsfw = ext.capabilitiesJson
                                    .contains("\"nsfw\":true", ignoreCase = true)
                                val isNsfw = result.manifest.nsfw || entry.nsfw || wasNsfw
                                "{\"search\":${result.manifest.capabilities.search}," +
                                    "\"servers\":${result.manifest.capabilities.servers}," +
                                    "\"subtitles\":${result.manifest.capabilities.subtitles}," +
                                    "\"downloads\":${result.manifest.capabilities.downloads}," +
                                    "\"auth\":${result.manifest.capabilities.auth}," +
                                    "\"nsfw\":$isNsfw}"
                            },
                            packageSha256 = entry.sha256.ifBlank { ext.packageSha256 },
                            // Épinglage du signataire enfin amorcé.
                            certSha256 = result.certSha256 ?: ext.certSha256,
                            lastError = null,
                        ),
                    )
                    registry?.invalidate(result.manifest.id)
                    updated++
                }
                is ExtensionLoader.InstallResult.Rejected -> {
                    // Échec visible et journalisé, pas retenté en silence à
                    // chaque démarrage sans trace.
                    extensionDao.logError(ext.pkg, "mise à jour refusée : ${result.reason}")
                    dev.endlesssea.core.diag.EsLog.e(
                        "Extension",
                        ext.pkg,
                        "mise à jour automatique refusée",
                        result.reason.take(200),
                        recoverable = true,
                    )
                }
            }
        }
        return updated
    }
}
