package dev.endlesssea.extensions.loader

import android.content.Context
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.ExtractorApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Runtime registry : instantiates activated extensions on demand and caches them.
 * Read path for every UI feature (search fan-out, home rows, details, links).
 *
 * §chantier-E : le disjoncteur d'ici ne couvre que les échecs de
 * **chargement** (paquet illisible, classe absente). La santé des appels
 * (recherche/fiche/liens) vit dans `SourceHealthMonitor` côté app : deux
 * niveaux, deux rôles, plus de double comptage incohérent.
 */
class ExtensionRegistry(
    private val context: Context,
    private val loader: ExtensionLoader,
    private val extensionDao: ExtensionDao,
) {
    /**
     * §corpus-J : cache borné. Chaque instance JS retient son script (~70 Kio
     * dans le corpus) + une VM QuickJS + un cache HTML ; avec 197 sources
     * activées, le cache illimité gardait tout en mémoire pour toujours.
     * Éviction LRU avec libération des ressources (l'instance reste
     * utilisable par un appelant qui la détient : la VM se recrée à la
     * demande, voir `JsProviderEngine.close`).
     */
    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, EsExtension>(MAX_CACHED_ENGINES + 1, 0.75f, true)

    /** Verrous d'instanciation par extension : un chargement lent n'en bloque plus 196 autres. */
    private val instanceLocks = ConcurrentHashMap<String, Mutex>()
    private val onChangeListeners = CopyOnWriteArrayList<() -> Unit>()
    private val breaker = CircuitBreaker(threshold = 3, baseCooldownMs = 120_000L)

    /** Cache NSFW par (pkg, version) : avant, chaque test relisait tout le paquet. */
    private val nsfwCache = ConcurrentHashMap<String, Pair<Int, Boolean>>()

    fun recordOutcome(pkg: String, success: Boolean) {
        val opened = breaker.record(pkg, success)
        if (opened) {
            // Sans cette trace, une extension disparaissait des resultats
            // pendant deux minutes sans aucun message visible.
            val snapshot = breaker.snapshot(pkg)
            dev.endlesssea.core.diag.EsLog.e(
                "Extension",
                pkg,
                "extension en pause (échecs de chargement répétés)",
                "${snapshot.consecutiveFailures} échecs, reprise dans " +
                    "${snapshot.remainingMs(System.currentTimeMillis()) / 1000} s",
                recoverable = true,
            )
        }
    }

    fun isCircuitOpen(pkg: String): Boolean = breaker.isOpen(pkg)

    /** État du disjoncteur de chargement, pour un affichage visible (pas un écart silencieux). */
    fun circuitSnapshot(pkg: String): CircuitBreaker.Snapshot = breaker.snapshot(pkg)

    fun addOnChangeListener(listener: () -> Unit) {
        onChangeListeners += listener
    }

    /** (displayName → extension) for every ENABLED installed extension. */
    suspend fun enabledExtensions(): List<Pair<String, EsExtension>> = withContext(Dispatchers.IO) {
        val rows = extensionDao.enabled().filterNot { isCircuitOpen(it.pkg) }
        // Instanciation parallèle bornée : en séquentiel, 197 manifestes à
        // relire avant la première recherche. L'ordre des lignes est conservé.
        val gate = Semaphore(8)
        coroutineScope {
            rows.map { row ->
                async {
                    gate.withPermit {
                        runCatching { row.name to instance(row.pkg) }
                            // §corpus-J : instancier n'est pas réussir un appel — avant,
                            // chaque énumération remettait le disjoncteur à zéro.
                            .onFailure {
                                recordOutcome(row.pkg, false)
                                extensionDao.logError(
                                    row.pkg,
                                    EngineGuards.redactUrls(
                                        it.message ?: it.javaClass.simpleName,
                                    ),
                                )
                            }
                            .getOrNull()
                    }
                }
            }.awaitAll().filterNotNull().filter { (_, ext) ->
                AppEnv.showNsfw || !runCatching { ext.info.nsfw }.getOrDefault(false)
            }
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
        } catch (t: Throwable) {
            dev.endlesssea.core.diag.EsLog.e(
                "Extension",
                runCatching { ext.info.id }.getOrDefault(name),
                "extracteurs illisibles",
                t.javaClass.simpleName,
                recoverable = true,
            )
            emptyList()
        }
    }

    suspend fun instance(pkg: String): EsExtension {
        synchronized(cacheLock) { cache[pkg]?.let { return it } }
        val lock = instanceLocks.getOrPut(pkg) { Mutex() }
        return lock.withLock {
            synchronized(cacheLock) { cache[pkg]?.let { return@withLock it } }
            val row = extensionDao.byId(pkg) ?: error("extension $pkg not installed")
            val dir = File(File(context.filesDir, "extensions"), "${row.pkg}/${row.version}")
            val pkgFile = listOf("js", "json", "esx")
                .map { File(dir, "${row.pkg}.$it") }
                .firstOrNull { it.exists() }
                ?: error("fichier d'extension introuvable pour $pkg (réinstallez la source)")
            val manifest = loader.inspectPackage(pkgFile)?.first
                ?: error("manifeste illisible pour $pkg (réinstallez la source)")
            val created = loader.instantiate(
                pkgFile,
                manifest,
                locale = context.resources.configuration.locales[0].language,
            )
            val evicted = synchronized(cacheLock) {
                cache[pkg] = created
                val out = mutableListOf<EsExtension>()
                while (cache.size > MAX_CACHED_ENGINES) {
                    val eldestKey = cache.keys.firstOrNull() ?: break
                    if (eldestKey == pkg) break
                    cache.remove(eldestKey)?.let { out += it }
                }
                out
            }
            evicted.forEach { (it as? AutoCloseable)?.let { c -> runCatching { c.close() } } }
            created
        }
    }

    suspend fun isNsfw(pkg: String): Boolean = withContext(Dispatchers.IO) {
        val loadedNsfw = synchronized(cacheLock) { cache[pkg] }
            ?.let { runCatching { it.info.nsfw }.getOrDefault(false) } ?: false
        if (loadedNsfw) return@withContext true
        val row = runCatching { extensionDao.byId(pkg) }.getOrNull() ?: return@withContext false
        nsfwCache[pkg]?.let { (version, nsfw) ->
            if (version == row.version) return@withContext nsfw
        }
        val fromRow = row.capabilitiesJson.contains("\"nsfw\":true", ignoreCase = true)
        val result = if (fromRow) {
            true
        } else {
            // §corpus-J : lire le manifeste du fichier, sans instancier le moteur
            // (avant : un simple test NSFW créait une VM QuickJS par source).
            val dir = File(File(context.filesDir, "extensions"), "${row.pkg}/${row.version}")
            val pkgFile = listOf("js", "json", "esx")
                .map { File(dir, "${row.pkg}.$it") }
                .firstOrNull { it.exists() }
            pkgFile?.let { loader.inspectPackage(it)?.first?.nsfw } ?: false
        }
        nsfwCache[pkg] = row.version to result
        result
    }

    suspend fun invalidate(pkg: String) {
        breaker.reset(pkg)
        nsfwCache.remove(pkg)
        // §corpus-J : libérer le moteur évincé (VM QuickJS + cache HTML),
        // avant il fuyait à chaque mise à jour/désactivation.
        synchronized(cacheLock) { cache.remove(pkg) }
            ?.let { (it as? AutoCloseable)?.let { c -> runCatching { c.close() } } }
        onChangeListeners.forEach { it() }
    }

    suspend fun clear() {
        breaker.clear()
        nsfwCache.clear()
        val all = synchronized(cacheLock) {
            val values = cache.values.toList()
            cache.clear()
            values
        }
        all.forEach { (it as? AutoCloseable)?.let { c -> runCatching { c.close() } } }
        onChangeListeners.forEach { it() }
    }

    companion object {
        const val MAX_CACHED_ENGINES: Int = 24
    }
}
