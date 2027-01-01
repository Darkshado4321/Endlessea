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
    private val failureCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val openUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun recordOutcome(pkg: String, success: Boolean) {
        if (success) {
            failureCounts.remove(pkg)
            openUntilMs.remove(pkg)
        } else {
            val count = (failureCounts[pkg] ?: 0) + 1
            failureCounts[pkg] = count
            if (count >= 3) {
                // 2-minute cooldown after 3 consecutive failures
                openUntilMs[pkg] = System.currentTimeMillis() + 120_000L
                // Sans cette trace, une extension disparaissait des resultats
                // pendant deux minutes sans aucun message visible.
                dev.endlesssea.core.diag.EsLog.e(
                    "Extension",
                    pkg,
                    "extension masquee 120 s",
                    "3 echecs consecutifs",
                    recoverable = true,
                )
            }
        }
    }

    fun isCircuitOpen(pkg: String): Boolean {
        val until = openUntilMs[pkg] ?: return false
        if (System.currentTimeMillis() >= until) {
            openUntilMs.remove(pkg)
            failureCounts.remove(pkg)
            return false
        }
        return true
    }

    fun addOnChangeListener(listener: () -> Unit) {
        onChangeListeners += listener
    }

    /** (displayName → extension) for every ENABLED installed extension. */
    suspend fun enabledExtensions(): List<Pair<String, EsExtension>> = withContext(Dispatchers.IO) {
        extensionDao.enabled().filterNot { isCircuitOpen(it.pkg) }.mapNotNull { row ->
            runCatching { row.name to instance(row.pkg) }
                .onSuccess { recordOutcome(row.pkg, true) }
                .onFailure {
                    recordOutcome(row.pkg, false)
                    extensionDao.logError(row.pkg, it.message)
                }
                .getOrNull()
        }
    }

    /**
     * Extensions enabled that actually offer a catalog to browse.
     *
     * Un paquet d'extracteurs ne déclare aucun type de média : il n'a ni
     * catalogue, ni recherche, et ne sert qu'à fournir des `ExtractorApi`.
     * Le lister dans Explorer ou la recherche n'afficherait qu'une source
     * vide, et une erreur « aucun résultat » à chaque requête. Les extracteurs
     * restent collectés par [collectExtractors], qui part de
     * [enabledExtensions] et voit donc toujours ces paquets.
     */
    suspend fun enabledCatalogExtensions(): List<Pair<String, EsExtension>> =
        enabledExtensions().filterNot { (_, ext) ->
            runCatching { ext.info.types.isEmpty() }.getOrDefault(false)
        }.filterNot { (_, ext) ->
            // §filtre-catalogue : un seul point de passage, pour que l'accueil,
            // Explorer et la recherche soient d'accord entre eux. Un filtre
            // pose dans chaque ecran finit toujours par diverger.
            runCatching {
                (ext.info.nsfw && AppEnv.hideNsfwCatalog) || ext.info.id in AppEnv.hiddenCatalogSources
            }.getOrDefault(false)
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
        cache[pkg] ?: createInstance(pkg).also { cache[pkg] = it }
    }

    /**
     * Instancie une extension uniquement pour une opération bornée, puis libère
     * immédiatement ses ressources natives (notamment QuickJS).
     *
     * Les contrôles de santé peuvent parcourir plusieurs centaines de sources.
     * Les mettre toutes dans [cache] conservait autant de runtimes JavaScript et
     * finissait par épuiser le tas Android sur les appareils limités à 384 Mio.
     */
    suspend fun transientInstance(pkg: String): EsExtension = createInstance(pkg)

    fun releaseTransientInstance(extension: EsExtension) {
        closeExtension(extension)
    }

    private suspend fun createInstance(pkg: String): EsExtension {
        val row = extensionDao.byId(pkg) ?: error("extension $pkg not installed")
        val dir = File(File(context.filesDir, "extensions"), "${row.pkg}/${row.version}")
        val jsFile = File(dir, "${row.pkg}.js")
        val jsonFile = File(dir, "${row.pkg}.json")
        val esxFile = File(dir, "${row.pkg}.esx")
        val pkgFile = when {
            jsFile.exists() -> jsFile
            jsonFile.exists() -> jsonFile
            esxFile.exists() -> esxFile
            else -> jsFile
        }
        val manifest = loader.inspectPackage(pkgFile)?.first ?: error("manifest unreadable for $pkg")
        return loader.instantiate(pkgFile, manifest, locale = context.resources.configuration.locales[0].language)
    }

    private fun closeExtension(extension: EsExtension) {
        runCatching { (extension as? AutoCloseable)?.close() }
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

    /**
     * §pas-de-serveur : « Relancer la recherche » doit repartir d'un état sain,
     * mais **sans** fermer l'instance : `invalidate` ferme le moteur QuickJS
     * pendant qu'une extraction peut encore s'y exécuter, et l'écran reste alors
     * bloqué sur « Recherche des serveurs… ». Ici on ne touche qu'au disjoncteur.
     */
    fun resetHealth(pkg: String? = null) {
        if (pkg == null) {
            failureCounts.clear()
            openUntilMs.clear()
        } else {
            failureCounts.remove(pkg)
            openUntilMs.remove(pkg)
        }
    }

    suspend fun invalidate(pkg: String) {
        failureCounts.remove(pkg)
        openUntilMs.remove(pkg)
        val removed = mutex.withLock { cache.remove(pkg) }
        removed?.let(::closeExtension)
        onChangeListeners.forEach { it() }
    }

    suspend fun clear() {
        failureCounts.clear()
        openUntilMs.clear()
        val removed = mutex.withLock {
            cache.values.toList().also { cache.clear() }
        }
        removed.forEach(::closeExtension)
        onChangeListeners.forEach { it() }
    }
}
