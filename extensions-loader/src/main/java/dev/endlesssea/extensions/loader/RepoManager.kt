package dev.endlesssea.extensions.loader

import dev.endlesssea.data.db.RepoDao
import dev.endlesssea.data.db.RepoEntity
import dev.endlesssea.extensions.api.manifest.ManifestParser
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import dev.endlesssea.extensions.api.manifest.RepositoryIndex
import kotlinx.coroutines.CancellationException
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
 * Extension repositories (spec §18, docs/en/04 §4) : any HTTPS URL serving an index.json.
 * Add / remove / enable / refresh ; conditional GET via stored ETag ; parallel sync ; offline cache.
 */
class RepoManager(
    private val dao: RepoDao,
    private val http: OkHttpClient,
    private val cacheDir: java.io.File? = null,
) {

    sealed interface SyncResult {
        /** [rejectedEntries]: lignes d'index écartées, le reste est utilisable (§corpus-J). */
        data class Fresh(
            val url: String,
            val index: RepositoryIndex,
            val rejectedEntries: Int = 0,
            /** Raisons des entrées écartées (échantillon borné, sans nom d'extension). */
            val rejectedReasons: List<String> = emptyList(),
        ) : SyncResult
        data class NotModified(val url: String) : SyncResult
        data class Failed(val url: String, val reason: String) : SyncResult
    }

    suspend fun addRepository(url: String): Result<RepositoryIndex> = try {
        Result.success(addRepositoryOrThrow(url))
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private suspend fun addRepositoryOrThrow(url: String): RepositoryIndex = run {
        // §chantier-E : runCatching avalait CancellationException, un ajout
        // annulé continuait en arrière-plan et écrivait le dépôt.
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
        if (!file.exists() || file.length() > MAX_INDEX_BYTES) return null
        return runCatching {
            ManifestParser.parseRepoIndexTolerant(file.readText()).index
        }.getOrNull()
    }

    suspend fun removeRepository(url: String) {
        dao.delete(url)
        // §corpus-J : sans cela le cache survivait à la suppression et un
        // ré-ajout (ou l'auto-update) relisait un index que l'utilisateur
        // croyait parti.
        runCatching { cacheFile(url)?.delete() }
    }

    /** Reads an index without creating a second repository row. */
    suspend fun peekIndex(url: String): RepositoryIndex? = try {
        when (val result = fetch(url, etag = null)) {
            // §corpus-J : un simple coup d'œil ne doit pas écrire de cache
            // pour un dépôt jamais ajouté.
            is FetchResult.Fresh -> result.index
            else -> null
        }
    } catch (c: CancellationException) {
        throw c
    } catch (_: Throwable) {
        null
    }

    /** Keeps one row when a stored address has to move to a working index URL. */
    suspend fun replaceRepositoryUrl(oldUrl: String, newUrl: String, index: RepositoryIndex) {
        if (oldUrl == newUrl) return
        val current = dao.all().firstOrNull { it.url == oldUrl }
        dao.delete(oldUrl)
        runCatching { cacheFile(oldUrl)?.delete() }
        dao.upsert(
            RepoEntity(
                url = newUrl,
                name = index.name.ifBlank { newUrl.substringAfterLast('/') },
                enabled = current?.enabled ?: true,
                addedAt = current?.addedAt ?: System.currentTimeMillis(),
                lastSyncAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Refreshes one repository ; 304 = cheap cache hit (still updates lastSyncAt cleanly). */
    suspend fun sync(url: String): SyncResult = try {
        syncOrThrow(url)
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        SyncResult.Failed(url, EngineGuards.redactUrls(t.message ?: "Erreur réseau"))
    }

    private suspend fun syncOrThrow(url: String): SyncResult = run {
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
                SyncResult.Fresh(url, result.index, result.rejectedEntries, result.rejectedReasons)
            }
            is FetchResult.NotModified -> {
                if (current != null) {
                    dao.upsert(current.copy(lastSyncAt = now))
                }
                SyncResult.NotModified(url)
            }
        }
    }

    /** Refreshes multiple repositories in parallel (bounded concurrency) for a fast hub sync. */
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
        data class Fresh(
            val index: RepositoryIndex,
            val etag: String?,
            val raw: String,
            val rejectedEntries: Int = 0,
            val rejectedReasons: List<String> = emptyList(),
        ) : FetchResult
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
            // Écriture atomique : un crash en pleine écriture laissait un
            // cache tronqué, illisible au redémarrage.
            // Nom temporaire unique : deux syncs du même dépôt en parallèle
            // se marchaient dessus avec un ".tmp" partagé.
            val tmp = java.io.File(
                file.parentFile,
                file.name + "." + Thread.currentThread().id + ".tmp",
            )
            tmp.writeText(raw)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private suspend fun fetch(url: String, etag: String?): FetchResult = withContext(Dispatchers.IO) {
        // §corpus-J : un index en clair peut être réécrit (URL + empreinte
        // substituées ensemble) ; HTTPS obligatoire, localhost excepté pour
        // le développement d'extensions.
        require(ManifestParser.isHttpsOrLocalhost(url)) {
            "Adresse de dépôt non HTTPS refusée"
        }
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            try {
                val req = Request.Builder().url(url)
                    .header("User-Agent", dev.endlesssea.core.net.HttpClients.USER_AGENT)
                    .header("Accept", "application/json, text/plain, */*")
                    .apply { if (etag != null) header("If-None-Match", etag) }
                    .build()
                var retryAfterMs: Long? = null
                val result = http.newCall(req).execute().use { res ->
                    // Une redirection HTTPS -> HTTP clair réécrirait l'index
                    // (URL + empreinte substituées ensemble) : refusée.
                    val finalUrl = res.request.url.toString()
                    if (!ManifestParser.isHttpsOrLocalhost(finalUrl)) {
                        throw IllegalStateException("Redirection de dépôt vers une adresse non HTTPS refusée")
                    }
                    when {
                        res.code == 304 -> FetchResult.NotModified
                        res.code == 429 || res.code in 500..599 -> {
                            // Avant : error levait IllegalStateException,
                            // relancée telle quelle — le retry ne servait
                            // jamais sur 429/5xx, précisément ses cas.
                            retryAfterMs = EngineGuards.retryAfterMs(
                                res.header("Retry-After"),
                                System.currentTimeMillis(),
                            )?.coerceAtMost(5_000L)
                            lastError = IOException("HTTP ${res.code}")
                            null
                        }
                        !res.isSuccessful -> throw IllegalStateException("HTTP ${res.code}")
                        else -> {
                            val body = res.body ?: error("HTTP ${res.code} : corps vide")
                            val raw = body.byteStream().use { input ->
                                dev.endlesssea.core.net.readBoundedText(input, MAX_INDEX_BYTES)
                            }
                            val parsed = runCatching { ManifestParser.parseRepoIndexTolerant(raw) }
                                .getOrElse { throw IllegalStateException("Index JSON invalide") }
                            if (parsed.rejectedTotal > 0) {
                                dev.endlesssea.core.diag.EsLog.w(
                                    "Extension", "RepoManager",
                                    "${parsed.rejectedTotal} entrée(s) d'index écartée(s)",
                                    parsed.rejected.take(5).joinToString("; ") {
                                        "#${it.position} ${it.reason}"
                                    },
                                )
                            }
                            FetchResult.Fresh(
                                parsed.index, res.header("ETag"), raw,
                                rejectedEntries = parsed.rejectedTotal,
                                rejectedReasons = parsed.rejected.map {
                                    "#${it.position} ${it.reason}"
                                },
                            )
                        }
                    }
                }
                if (result != null) return@withContext result
                if (attempt == 0) delay(retryAfterMs ?: 300L)
            } catch (c: CancellationException) {
                throw c
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == 0) delay(300)
            }
        }
        throw (lastError ?: IllegalStateException("Erreur de synchronisation"))
    }

    companion object {
        /** Index réel audité : 207 Kio / 197 entrées. Plafond large mais fini. */
        const val MAX_INDEX_BYTES: Long = 8L * 1024 * 1024
    }
}
