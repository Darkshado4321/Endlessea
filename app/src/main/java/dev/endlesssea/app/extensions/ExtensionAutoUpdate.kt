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
        var updated = 0
        for (ext in installed) {
            val source = repoDao.enabled().firstNotNullOfOrNull { repo ->
                val entry = repoManager.cachedIndex(repo.url)?.extensions
                    ?.firstOrNull {
                        it.id == ext.pkg && ExtensionVersions.isNewer(
                            ext.version, ext.versionName, it.version, it.versionName, ext.packageSha256, it.sha256,
                        )
                    }
                if (entry == null) null else repo.url to entry
            } ?: continue
            val (repoUrl, entry) = source
            if (entry.sha256.isBlank() || entry.apkUrl.isBlank()) continue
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
                            packageSha256 = entry.sha256.ifBlank { ext.packageSha256 },
                            lastError = null,
                        ),
                    )
                    registry?.invalidate(result.manifest.id)
                    updated++
                }
                is ExtensionLoader.InstallResult.Rejected -> Unit
            }
        }
        return updated
    }
}
