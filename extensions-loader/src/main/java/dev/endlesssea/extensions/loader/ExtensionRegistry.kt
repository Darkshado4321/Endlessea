package dev.endlesssea.extensions.loader

import android.content.Context
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.ExtractorApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Runtime registry: instantiates activated extensions on demand and caches them.
 * Read path for every UI feature (search fan-out, home rows, details, links).
 */
class ExtensionRegistry(
    private val context: Context,
    private val loader: ExtensionLoader,
    private val extensionDao: ExtensionDao,
) {
    private val cache = mutableMapOf<String, EsExtension>()
    private val mutex = Mutex()
    private val onChangeListeners = CopyOnWriteArrayList<() -> Unit>()

    fun addOnChangeListener(listener: () -> Unit) {
        onChangeListeners += listener
    }

    /** (displayName → extension) for every ENABLED installed extension. */
    suspend fun enabledExtensions(): List<Pair<String, EsExtension>> = withContext(Dispatchers.IO) {
        extensionDao.enabled().mapNotNull { row ->
            runCatching { row.name to instance(row.pkg) }
                .onFailure { extensionDao.logError(row.pkg, it.message) }
                .getOrNull()
        }
    }

    /** All [ExtractorApi] resolvers contributed by currently enabled extensions. */
    suspend fun collectExtractors(): List<Pair<String, ExtractorApi>> = enabledExtensions().flatMap { (name, ext) ->
        try {
            ext.extractors().map { name to it }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun instance(pkg: String): EsExtension = mutex.withLock {
        cache.getOrPut(pkg) {
            val row = extensionDao.byId(pkg) ?: error("extension $pkg not installed")
            val dir = File(File(context.filesDir, "extensions"), "${row.pkg}/${row.version}")
            val esxFile = File(dir, "${row.pkg}.esx")
            val jsonFile = File(dir, "${row.pkg}.json")
            val pkgFile = when {
                esxFile.exists() -> esxFile
                jsonFile.exists() -> jsonFile
                else -> esxFile
            }
            val manifest = loader.inspectPackage(pkgFile)?.first ?: error("manifest unreadable for $pkg")
            loader.instantiate(pkgFile, manifest, locale = context.resources.configuration.locales[0].language)
        }
    }

    suspend fun isNsfw(pkg: String): Boolean = withContext(Dispatchers.IO) {
        val loadedNsfw = mutex.withLock { cache[pkg] }?.let { runCatching { it.info.nsfw }.getOrDefault(false) } ?: false
        if (loadedNsfw) return@withContext true
        val row = runCatching { extensionDao.byId(pkg) }.getOrNull()
        val capNsfw = row?.capabilitiesJson?.contains("\"nsfw\":true", ignoreCase = true) == true
        if (capNsfw) return@withContext true
        if (row != null) {
            return@withContext runCatching { instance(pkg).info.nsfw }.getOrDefault(false)
        }
        false
    }

    suspend fun invalidate(pkg: String) {
        mutex.withLock { cache.remove(pkg) }
        onChangeListeners.forEach { it() }
    }

    suspend fun clear() {
        mutex.withLock { cache.clear() }
        onChangeListeners.forEach { it() }
    }
}
