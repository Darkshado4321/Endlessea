package dev.endlesssea.extensions.loader

import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.extensions.api.manifest.ManifestParser
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import dev.endlesssea.extensions.api.manifest.RepositoryIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Extension repositories (spec §18, docs/en/04 §4): any HTTPS URL serving an index.json.
 * Add / remove / enable / refresh; conditional GET via stored ETag; parallel sync; offline cache.
 */
class RepoManager(
    private val dao: RepoDao,
    private val http: OkHttpClient,
    private val cacheDir: java.io.File? = null,
) {

    sealed interface SyncResult {
        data class Fresh(val url: String, val index: RepositoryIndex) : SyncResult
        data class NotModified(val url: String) : SyncResult
        data class Failed(val url: String, val reason: String) : SyncResult
    }

    suspend fun addRepository(url: String): Result<RepositoryIndex> = runCatching {
        when (val r = fetch(url, etag = null)) {
            FetchResult.NotModified -> error("Référentiel vide (304 inattendu sur ajout)")
            is FetchResult.Fresh -> {
                dao.upsert(
                    RepoEntity(
                        url = url,
                        name = r.index.name.ifBlank { url.substringAfterLast('/') },
                        etag = r.etag,
                        lastSyncAt = System.currentTimeMillis(),
                    ),
                )
                writeCache(url, r.raw)
                r.index
            }
        }
    }

    /** Last index saved on disk, so the extension list survives a restart without asking for the URL again. */
    fun cachedIndex(url: String): RepositoryIndex? {
        val file = cacheFile(url) ?: return null
        return runCatching { ManifestParser.parseRepoIndex(file.readText()) }.getOrNull()
    }

    suspend fun removeRepository(url: String) = dao.delete(url)

    /** Reads an index without creating a second repository row. */
    suspend fun peekIndex(url: String): RepositoryIndex? = runCatching {
        when (val result = fetch(url, etag = null)) {
            is FetchResult.Fresh -> {
                writeCache(url, result.raw)
                result.index
            }
            else -> null
        }
    }.getOrNull()

    /** Keeps one row when a stored address has to move to a working index URL. */
    suspend fun replaceRepositoryUrl(oldUrl: String, newUrl: String, index: RepositoryIndex) {
        if (oldUrl == newUrl) return
        val current = dao.all().firstOrNull { it.url == oldUrl }
        dao.delete(oldUrl)
        dao.upsert(
            RepoEntity(
                url = newUrl,
                name = index.name.ifBlank { newUrl.substringAfterLast('/') },
                enabled = current?.enabled ?: true,
                lastSyncAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Refreshes one repository; 304 = cheap cache hit (still updates lastSyncAt cleanly). */
    suspend fun sync(url: String): SyncResult = runCatching {
        val current = dao.all().firstOrNull { it.url == url }
        val result = fetch(url, current?.etag)
        val now = System.currentTimeMillis()
        when (result) {
            is FetchResult.Fresh -> {
                dao.upsert(
                    RepoEntity(
                        url = url,
                        name = result.index.name.ifBlank { current?.name ?: url },
                        etag = result.etag,
                        enabled = current?.enabled ?: true,
                        addedAt = current?.addedAt ?: now,
                        lastSyncAt = now,
                    ),
                )
                writeCache(url, result.raw)
                SyncResult.Fresh(url, result.index)
            }
            is FetchResult.NotModified -> {
                if (current != null) {
                    dao.upsert(current.copy(lastSyncAt = now))
                }
                SyncResult.NotModified(url)
            }
        }
    }.getOrElse { SyncResult.Failed(url, it.message ?: "Erreur réseau") }

    /** Refreshes multiple repositories in parallel (bounded concurrency) for fast CloudStream-style hub sync. */
    suspend fun syncAll(urls: List<String>): Map<String, SyncResult> = coroutineScope {
        val gate = Semaphore(4)
        urls.distinct().map { url ->
            async {
                gate.withPermit { url to sync(url) }
            }
        }.awaitAll().toMap()
    }

    /** New versions available online vs installed rows (badge « Mise à jour »). */
    fun pendingUpdates(
        online: List<RepoExtensionEntry>,
        installedVersions: Map<String, Int>,
    ): List<RepoExtensionEntry> =
        online.filter { (installedVersions[it.id] ?: 0) in 1 until it.version }

    // ----------------------------------------------------------------

    private sealed interface FetchResult {
        data class Fresh(val index: RepositoryIndex, val etag: String?, val raw: String) : FetchResult
        data object NotModified : FetchResult
    }

    private fun cacheFile(url: String): java.io.File? {
        val dir = cacheDir ?: return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return java.io.File(dir, "$digest.json")
    }

    private fun writeCache(url: String, raw: String) {
        val file = cacheFile(url) ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(raw)
        }
    }

    private suspend fun fetch(url: String, etag: String?): FetchResult = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                val req = Request.Builder().url(url)
                    .header("User-Agent", dev.endlesssea.core.net.HttpClients.USER_AGENT)
                    .header("Accept", "application/json, text/plain, */*")
                    .apply { if (etag != null) header("If-None-Match", etag) }
                    .build()
                http.newCall(req).execute().use { res ->
                    return@withContext when {
                        res.code == 304 -> FetchResult.NotModified
                        res.code == 429 || res.code in 500..599 -> {
                            error("HTTP ${res.code}")
                        }
                        !res.isSuccessful -> throw IllegalStateException("HTTP ${res.code}")
                        else -> {
                            val raw = res.body?.string() ?: error("HTTP ${res.code} : corps vide")
                            val parsed = runCatching { ManifestParser.parseRepoIndex(raw) }
                                .getOrElse { throw IllegalStateException("Index JSON invalide") }
                            FetchResult.Fresh(parsed, res.header("ETag"), raw)
                        }
                    }
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt == 0) delay(300)
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0) delay(300)
            }
        }
        throw (lastError ?: IllegalStateException("Erreur de synchronisation"))
    }
}
