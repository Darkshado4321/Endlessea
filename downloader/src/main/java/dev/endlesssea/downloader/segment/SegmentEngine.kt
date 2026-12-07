package dev.endlesssea.downloader.segment

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/**
 * Multi-connection HTTP download engine (docs/en/06). Blueprint credit: AB Download Manager
 * (Apache-2.0) — probe → plan → Range workers → positioned writes into ONE .part file.
 *
 * Pure Kotlin + OkHttp: fully unit-testable with MockWebServer (docs/en/12).
 * Pause = cancelling the calling coroutine. Resume = caller passes back the persisted
 * segment table; workers re-request only their missing tail.
 */
class SegmentEngine(private val client: OkHttpClient) {

    // ---------------------------------------------------------------- probe

    data class Probe(
        val url: String,
        val suggestedName: String?,
        val contentLength: Long,      // -1 = unknown/sizeless
        val acceptRanges: Boolean,
        val etag: String?,
        /** Content-Type annoncé (jàge anti « page HTML renvoyée à la place de la vidéo »). */
        val contentType: String? = null,
    )

    suspend fun probe(url: String, headers: Map<String, String> = emptyMap()): Probe =
        withContext(Dispatchers.IO) {
            // 1) HEAD first…
            try {
                client.newCall(request(url, "HEAD", headers)).execute().use { res ->
                    if (res.isSuccessful) return@withContext toProbe(url, res::header)
                }
            } catch (e: SourceError) {
                // §6 : verdict clair (page de site, taille dérisoire) — on le remonte,
                // sinon il serait avalé par le `catch (IOException)` ci-dessous
                // (SourceError est un IOException) et noyé dans un repli inutile.
                throw e
            } catch (_: IOException) { /* HEAD refusé → repli sur GET avec Range */ }
            // 2) …fallback: ranged GET (some CDNs reject HEAD)
            client.newCall(request(url, "GET", headers + ("Range" to "bytes=0-0"))).execute()
                .use { res ->
                    if (res.code !in 200..299) throw SourceError("HTTP ${res.code}")
                    // §6 : magic bytes — une page HTML/JSON renvoyée en 200 se détecte
                    // au PREMIER octet, avant tout téléchargement.
                    val first = res.body?.bytes()
                    if (first != null && first.isNotEmpty()) {
                        val b0 = first[0].toInt() and 0xFF
                        if (b0 == 0x3C /* '<' */ || b0 == 0x7B /* '{' */) {
                            throw SourceError(
                                "Le serveur a renvoyé du texte (page ou JSON) au lieu d'une vidéo. " +
                                    "Le lien a probablement expiré — régénère le lien et réessaie.",
                            )
                        }
                    }
                    toProbe(res.request.url.toString(), res::header)
                }
        }

    private fun toProbe(url: String, header: (String) -> String?): Probe {
        val range = header("Content-Range") // "bytes 0-0/1234567"
        val total = range?.substringAfter('/')?.toLongOrNull()
            ?: header("Content-Length")?.toLongOrNull() ?: -1L
        val ranges = total != -1L && total > 0 &&
            (range != null || header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true)
        val name = header("Content-Disposition")
            ?.let { Regex("filename=\"?([^\";]+)").find(it)?.groupValues?.get(1) }
        val type = header("Content-Type")?.lowercase()
        // Garde critique (spec §6 « fichiers de 36 Ko ») : une page HTML à la place de la
        // vidéo (blocage lecteur, erreur 403 stylée, anti-bot) ne doit JAMAIS aller plus loin.
        if (type != null && (type.startsWith("text/html") || type.startsWith("application/xhtml") ||
                type.startsWith("application/json") || type.startsWith("text/plain"))) {
            throw SourceError(
                "Téléchargement invalide : le serveur a renvoyé une page de site au lieu d'un " +
                    "fichier vidéo (HTTP/Content-Type=$type). Le lien a sans doute expiré ou " +
                    "est réservé à la lecture en ligne.",
            )
        }
        // §6 : taille déclarée dérisoire = pas une vidéo. On coupe avant la file d'attente.
        if (total in 1..99_999) {
            throw SourceError(
                "Le serveur annonce un fichier de ${total / 1024} Ko — aucune vidéo ne fait " +
                    "cette taille. Lien expiré ou bloqué par un anti-bot.",
            )
        }
        return Probe(url, name, total, ranges, header("ETag"), contentType = type)
    }

    class SourceError(msg: String) : IOException(msg)
    class IntegrityError(expected: Long, actual: Long) :
        IOException("size mismatch: expected $expected, got $actual")

    // ---------------------------------------------------------------- plan

    data class Segment(val idx: Int, val start: Long, val end: Long, var downloaded: Long = 0) {
        val total: Long get() = end - start + 1
        val done: Boolean get() = downloaded >= total
        val remaining: Long get() = total - downloaded
    }

    /** IDM-style adaptive plan: 1 segment below 8 MiB / without ranges, else 4–8 (mobile-bounded). */
    fun plan(contentLength: Long, acceptRanges: Boolean, maxParts: Int = 0): List<Segment> {
        if (contentLength <= 0) return emptyList()
        val parts = when {
            !acceptRanges || contentLength < MIN_SPLIT_BYTES -> 1
            // §debit : les Réglages proposent « 1 segment par fichier » ; honorer ce
            // choix (une seule connexion) au lieu de planter sur coerceIn(2, 1).
            maxParts == 1 -> 1
            else -> (contentLength / PART_TARGET_BYTES).toInt()
                .coerceIn(2, if (maxParts > 0) maxParts else DEFAULT_MAX_PARTS)
        }
        val size = contentLength / parts
        return (0 until parts).map { i ->
            Segment(i, i * size, if (i == parts - 1) contentLength - 1 else (i + 1) * size - 1)
        }
    }

    // ---------------------------------------------------------------- run

    /**
     * Downloads [segments] into [target] (.part file), writing each worker at its own
     * absolute offset (no merge step). [onCheckpoint] is throttled per segment; it MUST be
     * cheap (engine calls it under IO). Throws on unrecoverable errors; callers persist
     * the segment table + map failures (doc 06 §3).
     */
    suspend fun download(
        url: String,
        headers: Map<String, String>,
        segments: List<Segment>,
        target: java.io.File,
        /** §debit : plafond partagé par toute la tâche (0 = illimité), en octets/s. */
        throttleBytesPerSec: Long = 0L,
        etag: String? = null,
        onCheckpoint: (Segment) -> Unit,
    ) = coroutineScope {
        val throttle = Throttle(throttleBytesPerSec)
        RandomAccessFile(target, "rw").use { raf ->
            raf.setLength(segments.last().end + 1) // preallocate
            val channel: FileChannel = raf.channel
            val expectedTotal = segments.last().end + 1
            segments.filter { !it.done }.map { seg ->
                async(Dispatchers.IO) {
                    worker(url, headers, seg, channel, onCheckpoint, throttle = throttle, etag = etag, expectedTotal = expectedTotal)
                }
            }.forEach { job ->
                if (job.await().downloaded <= 0 && segments.sumOf { it.downloaded } <= 0) {
                    // server lied about ranges → whole-task single-connection fallback happens
                    // one level up (DownloadManager); here we just stop early
                    throw SourceError("no bytes received (ranges denied?)")
                }
            }
            channel.force(false)
        }
        verify(segments, target.length())
    }

    /**
     * §debit (conversation 10) — limitation de bande passante « seau à jetons »
     * partagée par tous les segments de la tâche : sans partage, 4 segments à
     * 500 Ko/s donneraient 2 Mo/s au lieu de 500 Ko/s.
     */
    class Throttle(private val bytesPerSec: Long) {
        private val lock = Any()
        private var windowStart = System.currentTimeMillis()
        private var windowBytes = 0L

        suspend fun consume(bytes: Int) {
            if (bytesPerSec <= 0L || bytes <= 0) return
            val waitMs: Long
            synchronized(lock) {
                val now = System.currentTimeMillis()
                if (now - windowStart >= 1_000L) {
                    windowStart = now
                    windowBytes = 0L
                }
                windowBytes += bytes
                waitMs = if (windowBytes > bytesPerSec) {
                    (windowBytes - bytesPerSec) * 1_000L / bytesPerSec
                } else 0L
            }
            if (waitMs > 0L) kotlinx.coroutines.delay(waitMs.coerceAtMost(1_000L))
        }
    }

    private tailrec suspend fun worker(
        url: String,
        headers: Map<String, String>,
        seg: Segment,
        channel: FileChannel,
        onCheckpoint: (Segment) -> Unit,
        attempt: Int = 0,
        throttle: Throttle? = null,
        etag: String? = null,
        expectedTotal: Long = 0,
    ): Segment {
        currentCoroutineContext().ensureActive()
        val from = seg.start + seg.downloaded
        val rangeHeaders = buildMap {
            putAll(headers)
            put("Range", "bytes=$from-${seg.end}")
            put("Accept-Encoding", "identity")
            if (from > seg.start && !etag.isNullOrBlank() && keys.none { it.equals("If-Range", true) }) {
                put("If-Range", etag)
            }
        }
        try {
            client.newCall(request(url, "GET", rangeHeaders))
                .execute().use { res ->
                    if (res.code == 416 && seg.done) return seg     // already complete
                    if (res.code == 429 || res.code == 503) throw RateLimit(res.header("Retry-After")?.toIntOrNull())
                    if (res.code !in 200..299) throw SourceError("HTTP ${res.code}")
                    if (res.code == 200 && (from > seg.start || seg.start > 0)) {
                        throw SourceError("Les octets distants ont changé. Annule et relance le téléchargement.")
                    }
                    val announced = res.header("Content-Range")
                    if (res.code == 206 && dev.endlesssea.downloader.contentRangeConflicts(announced, from, expectedTotal)) {
                        throw SourceError("Les octets distants ont changé. Annule et relance le téléchargement.")
                    }
                    val body = res.body ?: throw SourceError("HTTP ${res.code} : corps de réponse vide")
                    if (res.code == 200) {
                        val length = body.contentLength()
                        if (length > seg.total) {
                            throw SourceError("Les octets distants ont changé. Annule et relance le téléchargement.")
                        }
                    }
                    body.byteStream().use { input ->
                        val buf = ByteArray(128 * 1024)
                        val wrapped = ByteBuffer.wrap(buf)
                        var lastFlush = System.currentTimeMillis()
                        var absolute = from
                        while (seg.downloaded < seg.total) {
                            currentCoroutineContext().ensureActive()
                            val want = min(buf.size.toLong(), seg.remaining).toInt()
                            val read = input.read(buf, 0, want)
                            if (read < 0) break
                            wrapped.clear(); wrapped.limit(read)
                            while (wrapped.hasRemaining()) {
                                val written = channel.write(wrapped, absolute)
                                if (written <= 0) throw IOException("écriture interrompue")
                                absolute += written
                            }
                            seg.downloaded += read
                            throttle?.consume(read)
                            val now = System.currentTimeMillis()
                            if (now - lastFlush >= CHECKPOINT_MS) {
                                lastFlush = now
                                onCheckpoint(seg)
                            }
                        }
                        onCheckpoint(seg) // final per-segment checkpoint
                    }
                }
            if (!seg.done) throw IOException("segment ${seg.idx} ended short")
            return seg
        } catch (e: CancellationException) {
            throw e                                     // pause = cancel, byte-exact resume
        } catch (e: RateLimit) {
            if (attempt >= MAX_RETRIES) throw SourceError("rate limited")
            backoff((e.retryAfterSec ?: DEFAULT_BACKOFF[attempt]).toLong() * 1000)
        } catch (e: IOException) {
            if (attempt >= MAX_RETRIES) throw e
            backoff(DEFAULT_BACKOFF[attempt].toLong() * 1000)
        }
        return worker(url, headers, seg, channel, onCheckpoint, attempt + 1, throttle, etag, expectedTotal)
    }

    private fun verify(segments: List<Segment>, fileLength: Long) {
        val expected = segments.last().end + 1
        val downloaded = segments.sumOf { it.downloaded }
        if (fileLength != expected || downloaded != expected) throw IntegrityError(expected, downloaded)
    }

    private suspend fun backoff(ms: Long) = kotlinx.coroutines.delay(ms)

    private class RateLimit(val retryAfterSec: Int?) : IOException("rate limited")

    private fun request(url: String, method: String, headers: Map<String, String>): Request =
        Request.Builder().url(url).method(method, null)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

    companion object {
        const val MIN_SPLIT_BYTES = 2L * 1024 * 1024          // < 2 MiB → single connection
        const val PART_TARGET_BYTES = 4L * 1024 * 1024        // ~4 MiB per part target
        const val DEFAULT_MAX_PARTS = 12                      // tuned multi-connection ceiling
        const val CHECKPOINT_MS = 1000L
        const val MAX_RETRIES = 3
        val DEFAULT_BACKOFF = intArrayOf(30, 120, 600)        // retries: 30s → 2min → 10min
    }
}
