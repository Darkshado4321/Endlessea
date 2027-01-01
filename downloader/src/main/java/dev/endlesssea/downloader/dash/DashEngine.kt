package dev.endlesssea.downloader.dash

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Télécharge un manifeste DASH statique en un fichier vidéo, plus
 * pistes audio et texte optionnelles.
 *
 * §tranche15 : fenêtre de préchargement streamée sur disque (avant :
 * batch fixe de 3 segments entiers en RAM, ou chemin séquentiel dont
 * le retry ré-appendait un segment partiellement écrit — corruption),
 * largeur suivant le réglage « segments par fichier », plages
 * d'octets honorées, retries classifiés avec `Retry-After` borné.
 */
class DashEngine(private val client: OkHttpClient) {

    class HttpStatusError(val code: Int, val retryAfter: String?) :
        DashError("HTTP $code")

    suspend fun resolve(
        url: String,
        headers: Map<String, String> = emptyMap(),
        requestedHeight: Int = 0,
    ): DashPlan = withContext(Dispatchers.IO) {
        get(url, headers).use { response ->
            val body = response.body?.byteStream()?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > 4 * 1024 * 1024) {
                        throw DashError("Manifeste DASH trop volumineux")
                    }
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            } ?: throw DashError("Manifeste DASH vide")
            dashPlan(body, response.request.url.toString(), requestedHeight)
        }
    }

    /**
     * Append [track] dans [target] à partir du segment [fromIdx].
     * Au plus [parallelism] segments sont préchargés, streamés dans
     * des fichiers temporaires puis appendus dans l'ordre ; un segment
     * n'est checkpointé qu'après append + flush.
     */
    suspend fun download(
        track: DashTrack,
        headers: Map<String, String>,
        target: File,
        fromIdx: Int,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle? = null,
        hostGate: dev.endlesssea.downloader.HostConnectionGate? = null,
        hostCapProvider: () -> Int = { dev.endlesssea.downloader.MAX_PER_HOST_CONNECTIONS },
        onHostRateLimited: (host: String) -> Unit = {},
        parallelism: Int = 3,
        onSegment: suspend (Int) -> Unit,
    ): Long = coroutineScope {
        target.parentFile?.mkdirs()
        if (fromIdx == 0 && target.exists()) {
            withContext(Dispatchers.IO) { target.delete() }
        }
        val pending = track.segments.filter { it.idx >= fromIdx }
        val window = parallelism.coerceIn(1, 8)
        val tempFiles = java.util.concurrent.ConcurrentHashMap.newKeySet<File>()
        try {
            withContext(Dispatchers.IO) {
                FileOutputStream(target, true).use { fos ->
                    if (fromIdx == 0 && track.initUrl != null) {
                        streamToFile(
                            track.initUrl, headers, fos, null,
                            sharedThrottle, hostGate, hostCapProvider, onHostRateLimited,
                        )
                        fos.flush()
                    }
                    var cursor = 0
                    while (cursor < pending.size) {
                        coroutineContext.ensureActive()
                        val batch = pending.subList(
                            cursor, minOf(cursor + window, pending.size),
                        )
                        val fetched = batch.map { segment ->
                            async {
                                val tmp = File(
                                    target.parentFile,
                                    ".seg-${target.name.hashCode()}-${segment.idx}.tmp",
                                )
                                tempFiles += tmp
                                fetchSegmentToTemp(
                                    segment, headers, tmp, sharedThrottle,
                                    hostGate, hostCapProvider, onHostRateLimited,
                                )
                                segment to tmp
                            }
                        }.awaitAll()
                        for ((segment, tmp) in fetched) {
                            withContext(NonCancellable) {
                                if (segment.initUrl != null) {
                                    streamToFile(
                                        segment.initUrl, headers, fos,
                                        segment.initByteRange, sharedThrottle,
                                        hostGate, hostCapProvider, onHostRateLimited,
                                    )
                                }
                                tmp.inputStream().use { it.copyTo(fos, 128 * 1024) }
                                fos.flush()
                                tmp.delete()
                                tempFiles -= tmp
                                onSegment(segment.idx)
                            }
                        }
                        cursor += batch.size
                    }
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                tempFiles.forEach { runCatching { it.delete() } }
            }
        }
        withContext(Dispatchers.IO) { target.length() }
    }

    private suspend fun fetchSegmentToTemp(
        segment: DashSegment,
        headers: Map<String, String>,
        tmp: File,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle?,
        hostGate: dev.endlesssea.downloader.HostConnectionGate?,
        hostCapProvider: () -> Int,
        onHostRateLimited: (host: String) -> Unit,
    ) {
        var last: Exception? = null
        for (attempt in 0..2) {
            try {
                currentCoroutineContext().ensureActive()
                FileOutputStream(tmp, false).use { out ->
                    val range = if (segment.byteRangeOffset != null &&
                        segment.byteRangeLength != null
                    ) {
                        segment.byteRangeOffset to segment.byteRangeLength
                    } else {
                        null
                    }
                    streamToFile(
                        segment.url, headers, out, range, sharedThrottle,
                        hostGate, hostCapProvider, onHostRateLimited,
                    )
                }
                if (!tmp.isFile || tmp.length() <= 0L) throw DashError("Segment vide")
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is HttpStatusError && (e.code == 429 || e.code == 503)) {
                    onHostRateLimited(
                        dev.endlesssea.downloader.DownloadManager.hostOf(segment.url),
                    )
                }
                last = e
                val verdict = dev.endlesssea.downloader.StallAndRetryPolicy.classify(e.message)
                if (verdict == dev.endlesssea.downloader.RetryVerdict.PERMANENT ||
                    verdict == dev.endlesssea.downloader.RetryVerdict.REFRESH_LINK ||
                    attempt >= 2
                ) {
                    break
                }
                val retryAfterMs = (e as? HttpStatusError)?.let {
                    dev.endlesssea.downloader.StallAndRetryPolicy.parseRetryAfterMs(
                        it.retryAfter, System.currentTimeMillis(),
                    )
                }
                delay(
                    dev.endlesssea.downloader.StallAndRetryPolicy
                        .segmentBackoffMs(attempt, retryAfterMs),
                )
            }
        }
        throw DashError("Segment indisponible : ${last?.message ?: "réseau"}")
    }

    /** Streame [url] (plage optionnelle) vers [out], permis d'hôte et débit comptés. */
    private suspend fun streamToFile(
        url: String,
        headers: Map<String, String>,
        out: FileOutputStream,
        range: Pair<Long, Long>?,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle?,
        hostGate: dev.endlesssea.downloader.HostConnectionGate?,
        hostCapProvider: () -> Int,
        onHostRateLimited: (host: String) -> Unit,
    ) {
        val fetch: suspend () -> Unit = {
            val extra = range?.let { (offset, length) ->
                mapOf("Range" to "bytes=$offset-${offset + length - 1}")
            } ?: emptyMap()
            get(url, headers, extra).use { response ->
                val body = response.body ?: throw DashError("Segment vide")
                if (range != null && response.code == 206 &&
                    dev.endlesssea.downloader.contentRangeConflicts(
                        response.header("Content-Range"), range.first, 0L,
                    )
                ) {
                    throw DashError("Plage DASH refusée par le serveur")
                }
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var remaining = range?.second ?: Long.MAX_VALUE
                    var toSkip = if (range != null && response.code == 200) range.first else 0L
                    while (remaining > 0) {
                        currentCoroutineContext().ensureActive()
                        val want = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, want)
                        if (read < 0) break
                        if (read == 0) continue
                        if (toSkip > 0) {
                            val skipped = minOf(toSkip, read.toLong())
                            toSkip -= skipped
                            val kept = read - skipped.toInt()
                            if (kept > 0) {
                                out.write(buffer, skipped.toInt(), kept)
                                remaining -= kept
                                sharedThrottle?.consume(kept.toLong())
                            }
                        } else {
                            out.write(buffer, 0, read)
                            remaining -= read
                            sharedThrottle?.consume(read.toLong())
                        }
                    }
                }
            }
        }
        if (hostGate != null) {
            hostGate.withPermit(url, hostCapProvider) { fetch() }
        } else {
            fetch()
        }
    }

    private fun get(
        url: String,
        headers: Map<String, String>,
        extraHeaders: Map<String, String> = emptyMap(),
    ): okhttp3.Response {
        val full = dev.endlesssea.downloader.DownloadHeaders.withBrowserDefaults(url, headers)
        val request = Request.Builder().url(url).apply {
            if (full.keys.none { it.equals("Accept", true) }) header("Accept", "*/*")
            if (full.keys.none { it.equals("Accept-Language", true) }) {
                header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            full.forEach { (name, value) -> header(name, value) }
            extraHeaders.forEach { (name, value) -> header(name, value) }
        }.build()
        val response = client.newCall(request).execute()
        if (response.code !in 200..299) {
            val retryAfter = response.header("Retry-After")
            response.close()
            throw HttpStatusError(response.code, retryAfter)
        }
        return response
    }
}
