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
        /** Content-Type annoncé (jauge anti « page HTML renvoyée à la place de la vidéo »). */
        val contentType: String? = null,
        /** Type de flux détecté même sans extension d'URL (.m3u8 / .mpd masqué). */
        val detectedStreamType: String? = null,
    )

    suspend fun probe(url: String, headers: Map<String, String> = emptyMap()): Probe =
        probeInternal(url, headers, depth = 0)

    private suspend fun probeInternal(
        url: String,
        headers: Map<String, String>,
        depth: Int,
    ): Probe = withContext(Dispatchers.IO) {
        // 1) HEAD first…
        var pendingHtmlError: SourceError? = null
        try {
            client.newCall(request(url, "HEAD", headers)).execute().use { res ->
                if (res.isSuccessful) {
                    val finalUrl = res.request.url.toString()
                    val ct = res.header("Content-Type")?.lowercase().orEmpty()
                    val headLen = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    manifestKindFromContentType(ct)?.let { manifestKind ->
                        return@withContext Probe(
                            url = finalUrl,
                            suggestedName = filenameFromHeader(res::header),
                            contentLength = -1L,
                            acceptRanges = false,
                            etag = res.header("ETag"),
                            contentType = ct,
                            detectedStreamType = manifestKind,
                        )
                    }
                    if (!isHtmlType(ct)) {
                        return@withContext toProbe(finalUrl, res::header)
                    }
                    val probeResult = runCatching { toProbe(finalUrl, res::header) }
                    val htmlErr = probeResult.exceptionOrNull() as? SourceError
                    // Si HEAD annonce une page HTML vide (ex. 200 sans corps) ou qu'on est au max de profondeur, rejeter tout de suite.
                    if (depth >= 2 || headLen == 0L) {
                        if (htmlErr != null) throw htmlErr
                        return@withContext probeResult.getOrThrow()
                    }
                    pendingHtmlError = htmlErr
                }
            }
        } catch (e: SourceError) {
            throw e
        } catch (_: IOException) { /* HEAD refusé → repli sur GET */ }

        // 2) Fallback: ranged GET (some CDNs reject HEAD or return an embed HTML page)
        val sniffOutcome = try {
            client.newCall(request(url, "GET", headers + ("Range" to "bytes=0-262143")))
                .execute()
                .use { res ->
                    if (res.code !in 200..299) throw SourceError("HTTP ${res.code}")
                    val finalUrl = res.request.url.toString()
                    val contentType = res.header("Content-Type")?.lowercase()
                    manifestKindFromContentType(contentType)?.let { manifestKind ->
                        return@use Pair<String?, Probe?>(
                            null,
                            Probe(
                                url = finalUrl,
                                suggestedName = filenameFromHeader(res::header),
                                contentLength = -1L,
                                acceptRanges = false,
                                etag = res.header("ETag"),
                                contentType = contentType,
                                detectedStreamType = manifestKind,
                            ),
                        )
                    }
                    val previewBytes = res.body?.source()?.let { src ->
                        src.request(262_144L)
                        val buffer = src.buffer.clone()
                        val count = minOf(buffer.size, 262_144L).toInt()
                        val arr = ByteArray(count)
                        buffer.readFully(arr)
                        arr
                    } ?: ByteArray(0)

                    val previewText = runCatching {
                        String(previewBytes, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                    }.getOrDefault("")
                    manifestKindFromBody(previewText)?.let { manifestKind ->
                        return@use Pair<String?, Probe?>(
                            null,
                            Probe(
                                url = finalUrl,
                                suggestedName = filenameFromHeader(res::header),
                                contentLength = -1L,
                                acceptRanges = false,
                                etag = res.header("ETag"),
                                contentType = contentType,
                                detectedStreamType = manifestKind,
                            ),
                        )
                    }

                    val startsLikeMarkup = isMarkupText(previewText)

                    if ((isHtmlType(contentType) || startsLikeMarkup) && depth < 2) {
                        val extracted = extractMediaUrlFromHtml(previewText, finalUrl)
                        if (extracted != null && extracted != url && extracted != finalUrl) {
                            return@use Pair<String?, Probe?>(extracted, null)
                        }
                    }

                    if (startsLikeMarkup) {
                        throw SourceError(
                            "Le serveur a renvoyé du texte (page ou JSON) au lieu d'une vidéo. " +
                                "Le lien a probablement expiré — régénère le lien et réessaie.",
                        )
                    }
                    Pair<String?, Probe?>(null, toProbe(finalUrl, res::header))
                }
        } catch (e: IOException) {
            if (e is SourceError) throw e
            pendingHtmlError?.let { throw it }
            throw e
        }

        val redirectedMedia = sniffOutcome.first
        if (redirectedMedia != null) {
            return@withContext probeInternal(redirectedMedia, headers + ("Referer" to url), depth + 1)
        }
        sniffOutcome.second
            ?: throw SourceError("Réponse illisible du serveur : ni fichier, ni flux, ni redirection exploitable.")
    }

    private fun isHtmlType(type: String?): Boolean {
        val t = type?.lowercase() ?: return false
        return t.startsWith("text/html") || t.startsWith("application/xhtml")
    }

    private fun manifestKindFromContentType(type: String?): String? {
        val t = type?.lowercase() ?: return null
        return when {
            t.contains("mpegurl") || t.contains("m3u8") -> "HLS"
            t.contains("dash+xml") -> "DASH"
            else -> null
        }
    }

    private fun manifestKindFromBody(trimmedText: String): String? {
        if (trimmedText.isEmpty()) return null
        if (trimmedText.startsWith("#EXTM3U", ignoreCase = true)) return "HLS"
        val head = trimmedText.take(256)
        if (head.contains("<MPD", ignoreCase = true) && head.contains("urn:mpeg:dash:schema:mpd", ignoreCase = true)) {
            return "DASH"
        }
        return null
    }

    private fun isMarkupText(trimmedText: String): Boolean {
        if (trimmedText.isEmpty()) return false
        val first = trimmedText[0]
        if (first == '{') return true
        if (first != '<') return false
        val head = trimmedText.take(64).lowercase()
        return head.startsWith("<!doctype") ||
            head.startsWith("<html") ||
            head.startsWith("<head") ||
            head.startsWith("<body") ||
            head.startsWith("<script") ||
            head.startsWith("<?xml") ||
            head.startsWith("<error") ||
            head.startsWith("<title")
    }

    private fun filenameFromHeader(header: (String) -> String?): String? =
        header("Content-Disposition")
            ?.let { Regex("filename=\"?([^\";]+)").find(it)?.groupValues?.get(1) }

    private fun toProbe(url: String, header: (String) -> String?): Probe {
        val range = header("Content-Range") // "bytes 0-0/1234567"
        val total = range?.substringAfter('/')?.toLongOrNull()
            ?: header("Content-Length")?.toLongOrNull() ?: -1L
        val ranges = total != -1L && total > 0 &&
            (range != null || header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true)
        val name = filenameFromHeader(header)
        val type = header("Content-Type")?.lowercase()
        // Garde critique (spec §6 « fichiers de 36 Ko ») : une page HTML sans flux vidéo
        // ne doit JAMAIS être enregistrée comme vidéo.
        if (type != null && (type.startsWith("text/html") || type.startsWith("application/xhtml") ||
                type.startsWith("application/json") || type.startsWith("text/plain"))) {
            throw SourceError(
                "Téléchargement invalide : le serveur a renvoyé une page de site au lieu d'un " +
                    "fichier vidéo (HTTP/Content-Type=$type). Mets à jour le lien et réessaie.",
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
        isBatterySaver: () -> Boolean = { false },
        onCheckpoint: (Segment) -> Unit,
    ) = coroutineScope {
        val throttle = Throttle(throttleBytesPerSec)
        RandomAccessFile(target, "rw").use { raf ->
            raf.setLength(segments.last().end + 1) // preallocate
            val channel: FileChannel = raf.channel
            val expectedTotal = segments.last().end + 1
            segments.filter { !it.done }.map { seg ->
                async(Dispatchers.IO) {
                    worker(
                        url = url,
                        headers = headers,
                        seg = seg,
                        channel = channel,
                        onCheckpoint = onCheckpoint,
                        throttle = throttle,
                        etag = etag,
                        expectedTotal = expectedTotal,
                        isBatterySaver = isBatterySaver,
                    )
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
     * Progressive single-connection download when the server omits `Content-Length`
     * (transfer-encoding: chunked). Keeps writing sequentially into [target] and
     * notifies [onBytes] at throttled checkpoints.
     */
    suspend fun downloadUnknownLength(
        url: String,
        headers: Map<String, String>,
        target: java.io.File,
        throttleBytesPerSec: Long = 0L,
        isBatterySaver: () -> Boolean = { false },
        onBytes: (Long) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val throttle = Throttle(throttleBytesPerSec)
        val reqHeaders = buildMap {
            putAll(headers)
            put("Accept-Encoding", "identity")
        }
        var writtenTotal = 0L
        client.newCall(request(url, "GET", reqHeaders)).execute().use { res ->
            if (res.code !in 200..299) throw SourceError("HTTP ${res.code}")
            val type = res.header("Content-Type")?.lowercase()
            if (type != null && (isHtmlType(type) || type.startsWith("application/json") || type.startsWith("text/plain"))) {
                throw SourceError("Téléchargement invalide : le serveur a renvoyé une page ($type) au lieu d'une vidéo.")
            }
            val body = res.body ?: throw SourceError("HTTP ${res.code} : corps de réponse vide")
            target.parentFile?.mkdirs()
            target.outputStream().use { out ->
                val buf = ByteArray(128 * 1024)
                var lastFlush = System.currentTimeMillis()
                body.byteStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buf)
                        if (read < 0) break
                        if (read == 0) continue
                        out.write(buf, 0, read)
                        writtenTotal += read
                        throttle.consume(read)
                        val now = System.currentTimeMillis()
                        val interval = if (isBatterySaver()) BATTERY_SAVER_CHECKPOINT_MS else CHECKPOINT_MS
                        if (now - lastFlush >= interval) {
                            lastFlush = now
                            onBytes(writtenTotal)
                        }
                    }
                }
                out.flush()
            }
        }
        onBytes(writtenTotal)
        writtenTotal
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
        isBatterySaver: () -> Boolean = { false },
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
                            val interval = if (isBatterySaver()) BATTERY_SAVER_CHECKPOINT_MS else CHECKPOINT_MS
                            if (now - lastFlush >= interval) {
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
        return worker(url, headers, seg, channel, onCheckpoint, attempt + 1, throttle, etag, expectedTotal, isBatterySaver)
    }

    private fun verify(segments: List<Segment>, fileLength: Long) {
        val expected = segments.last().end + 1
        val downloaded = segments.sumOf { it.downloaded }
        if (fileLength != expected || downloaded != expected) throw IntegrityError(expected, downloaded)
    }

    private suspend fun backoff(ms: Long) = kotlinx.coroutines.delay(ms)

    private class RateLimit(val retryAfterSec: Int?) : IOException("rate limited")

    private fun request(url: String, method: String, headers: Map<String, String>): Request {
        val full = dev.endlesssea.downloader.DownloadHeaders.withBrowserDefaults(url, headers)
        return Request.Builder().url(url).method(method, null)
            .apply {
                if (full.keys.none { it.equals("Accept", true) }) {
                    header("Accept", "*/*")
                }
                if (full.keys.none { it.equals("Accept-Language", true) }) {
                    header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                }
                full.forEach { (k, v) -> header(k, v) }
            }
            .build()
    }

    companion object {
        const val MIN_SPLIT_BYTES = 2L * 1024 * 1024          // < 2 MiB → single connection
        const val PART_TARGET_BYTES = 4L * 1024 * 1024        // ~4 MiB per part target
        const val DEFAULT_MAX_PARTS = 12                      // tuned multi-connection ceiling
        const val CHECKPOINT_MS = 1000L
        const val BATTERY_SAVER_CHECKPOINT_MS = 3000L
        const val MAX_RETRIES = 3
        val DEFAULT_BACKOFF = intArrayOf(30, 120, 600)        // retries: 30s → 2min → 10min

        private val STREAM_REGEX = Regex(
            """(?:src|file|source|url|hls|mp4|stream|playlist|sources)\s*[:=]\s*["'](https?://[^"'\s]+\.(?:m3u8|mpd|mp4|mkv|webm|ts|m4v)(?:\?[^"'\s]*)?)["']|["'](https?:\\/\\/[^"'\s]+\.(?:m3u8|mpd|mp4|mkv|webm|m4v)(?:\?[^"'\s]*)?)["']|["'](https?://[^"'\s]+\.(?:m3u8|mpd|mp4|mkv|webm|m4v)(?:\?[^"'\s]*)?)["']|<source[^>]+src=["']([^"'\s]+)["']|<video[^>]+src=["']([^"'\s]+)["']""",
            RegexOption.IGNORE_CASE,
        )

        /** Extracts an embedded direct video/HLS/DASH URL from HTML player/embed markup. */
        fun extractMediaUrlFromHtml(html: String, baseUrl: String): String? {
            if (html.isBlank()) return null
            val match = STREAM_REGEX.find(html) ?: return null
            val raw = (1..5).firstNotNullOfOrNull { idx -> match.groupValues.getOrNull(idx)?.takeIf { it.isNotBlank() } }
                ?.replace("\\/", "/")
                ?: return null
            val cleaned = raw.trim()
            if (cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true)) return cleaned
            return runCatching { java.net.URL(java.net.URL(baseUrl), cleaned).toString() }.getOrNull()
        }
    }
}
