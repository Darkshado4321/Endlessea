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
 * Multi-connection HTTP download engine (docs/en/06).
 * (Apache-2.0) — probe → plan → Range workers → positioned writes into ONE.part file.
 *
 * Pure Kotlin + OkHttp : fully unit-testable with MockWebServer (docs/en/12).
 * Pause = cancelling the calling coroutine. Resume = caller passes back the persisted
 * segment table ; workers re-request only their missing tail.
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
        /** Type de flux détecté même sans extension d'URL (.m3u8 /.mpd masqué). */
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

        // 2) Fallback : ranged GET (some CDNs reject HEAD or return an embed HTML page)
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
                    Pair<String?, Probe?>(null, toProbe(finalUrl, res::header, partialBody = res.code == 206))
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

    private fun toProbe(url: String, header: (String) -> String?, partialBody: Boolean = false): Probe {
        val range = header("Content-Range") // "bytes 0-0/1234567"
        // §tranche15 : sur un GET partiel (206) sans Content-Range, le
        // Content-Length est celui du morceau sondé, pas du fichier :
        // le prendre pour le total tronquait le téléchargement à la
        // taille de la sonde. Total inconnu dans ce cas.
        val total = range?.substringAfter('/')?.trim()?.toLongOrNull()
            ?: if (partialBody) -1L
            else header("Content-Length")?.toLongOrNull() ?: -1L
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

    open class SourceError(msg: String) : IOException(msg)
    class IntegrityError(expected: Long, actual: Long) :
        IOException("size mismatch: expected $expected, got $actual")

    // ---------------------------------------------------------------- plan

    data class Segment(val idx: Int, val start: Long, val end: Long, var downloaded: Long = 0) {
        val total: Long get() = end - start + 1
        val done: Boolean get() = downloaded >= total
        val remaining: Long get() = total - downloaded
    }

    /** IDM-style adaptive plan : 1 segment below 8 MiB / without ranges, else 4–8 (mobile-bounded). */
    fun plan(contentLength: Long, acceptRanges: Boolean, maxParts: Int = 0): List<Segment> {
        if (contentLength <= 0) return emptyList()
        val parts = when {
            !acceptRanges || contentLength < MIN_SPLIT_BYTES -> 1
            // §debit : les Réglages proposent « 1 segment par fichier » ; honorer ce
            // choix (une seule connexion) au lieu de planter sur coerceIn(2, 1).
            maxParts == 1 -> 1
            else -> (contentLength / PART_TARGET_BYTES).toInt()
                .coerceIn(2, if (maxParts > 1) maxParts else DEFAULT_MAX_PARTS)
        }.coerceAtMost(contentLength.coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(1))
        val size = contentLength / parts
        return (0 until parts).map { i ->
            Segment(i, i * size, if (i == parts - 1) contentLength - 1 else (i + 1) * size - 1)
        }
    }

    // ---------------------------------------------------------------- run

    /**
     * Downloads [segments] into [target] (.part file), writing each worker at its own
     * absolute offset (no merge step). [onCheckpoint] is throttled per segment ; it MUST be
     * cheap (engine calls it under IO). Throws on unrecoverable errors ; callers persist
     * the segment table + map failures (doc 06 §3).
     */
    suspend fun download(
        url: String,
        headers: Map<String, String>,
        segments: List<Segment>,
        target: java.io.File,
        /** §debit : plafond partagé par toute la tâche (0 = illimité), en octets/s. */
        throttleBytesPerSec: Long = 0L,
        /** §es-120 : seau global partagé entre tâches/moteurs (prioritaire sur [throttleBytesPerSec]). */
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle? = null,
        /** §es-111 : borne de connexions par hôte, segments compris. */
        hostGate: dev.endlesssea.downloader.HostConnectionGate? = null,
        hostCapProvider: () -> Int = { dev.endlesssea.downloader.MAX_PER_HOST_CONNECTIONS },
        onHostRateLimited: (host: String) -> Unit = {},
        etag: String? = null,
        isBatterySaver: () -> Boolean = { false },
        onCheckpoint: suspend (Segment) -> Unit,
    ) = coroutineScope {
        require(segments.isNotEmpty()) { "Aucun segment à télécharger" }
        val throttle = sharedThrottle
            ?: dev.endlesssea.downloader.GlobalDownloadThrottle({ throttleBytesPerSec })
        RandomAccessFile(target, "rw").use { raf ->
            val expectedTotal = segments.maxOf { it.end } + 1
            // Préallocation sans tronquer une reprise plus longue que le
            // plan (le contrôle d'intégrité final tranche).
            if (raf.length() < expectedTotal) raf.setLength(expectedTotal)
            val channel: FileChannel = raf.channel
            // §optimisation-ram : au lieu de créer UN coroutine par segment
            // (des milliers pour une longue vidéo HLS → surcharge mémoire),
            // on spawn par lots bornés. Le parallélisme réseau est conservé
            // (le hostGate limite déjà les connexions à MAX_PER_HOST_CONNECTIONS),
            // mais on ne crée que [MAX_ACTIVE_SEGMENT_WORKERS] coroutines à la
            // fois au lieu d'en spawner tous d'un coup.
            val pending = segments.filter { !it.done }
            val batchSize = MAX_ACTIVE_SEGMENT_WORKERS.coerceIn(1, pending.size.coerceAtLeast(1))
            for (batchStart in pending.indices step batchSize) {
                val batch = pending.subList(batchStart, min(batchStart + batchSize, pending.size))
                batch.map { seg ->
                    async(Dispatchers.IO) {
                        worker(
                            url = url,
                            headers = headers,
                            seg = seg,
                            channel = channel,
                            onCheckpoint = onCheckpoint,
                            throttle = throttle,
                            hostGate = hostGate,
                            hostCapProvider = hostCapProvider,
                            onHostRateLimited = onHostRateLimited,
                            etag = etag,
                            expectedTotal = expectedTotal,
                            isBatterySaver = isBatterySaver,
                        )
                    }
                }.forEach { job ->
                    if (job.await().downloaded <= 0 && segments.sumOf { it.downloaded } <= 0) {
                        // server lied about ranges → whole-task single-connection fallback happens
                        // one level up (DownloadManager) ; here we just stop early
                        throw SourceError("no bytes received (ranges denied?)")
                    }
                }
            }
            channel.force(false)
        }
        verify(segments, target.length())
    }

    /** Nombre max de coroutines de segments actifs simultanément (évite de spawner des milliers de coroutines). */
    private const val MAX_ACTIVE_SEGMENT_WORKERS = 16

    /**
     * Progressive single-connection download when the server omits `Content-Length`
     * (transfer-encoding : chunked). Keeps writing sequentially into [target] and
     * notifies [onBytes] at throttled checkpoints.
     */
    suspend fun downloadUnknownLength(
        url: String,
        headers: Map<String, String>,
        target: java.io.File,
        throttleBytesPerSec: Long = 0L,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle? = null,
        hostGate: dev.endlesssea.downloader.HostConnectionGate? = null,
        hostCapProvider: () -> Int = { dev.endlesssea.downloader.MAX_PER_HOST_CONNECTIONS },
        isBatterySaver: () -> Boolean = { false },
        onBytes: (Long) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val throttle = sharedThrottle
            ?: dev.endlesssea.downloader.GlobalDownloadThrottle({ throttleBytesPerSec })
        val reqHeaders = buildMap {
            putAll(headers)
            put("Accept-Encoding", "identity")
        }
        var writtenTotal = 0L
        val gate = hostGate
        if (gate != null) {
            // §es-111 : la connexion unique compte aussi dans la borne par hôte.
            return@withContext gate.withPermit(url, hostCapProvider) {
                downloadUnknownLengthGated(url, reqHeaders, target, throttle, isBatterySaver, onBytes)
            }
        }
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
                        throttle.consume(read.toLong())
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


    /** Corps de [downloadUnknownLength] exécuté sous permis d'hôte. */
    private suspend fun downloadUnknownLengthGated(
        url: String,
        reqHeaders: Map<String, String>,
        target: java.io.File,
        throttle: dev.endlesssea.downloader.GlobalDownloadThrottle,
        isBatterySaver: () -> Boolean,
        onBytes: (Long) -> Unit,
    ): Long {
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
                        throttle.consume(read.toLong())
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
        return writtenTotal
    }

    private tailrec suspend fun worker(
        url: String,
        headers: Map<String, String>,
        seg: Segment,
        channel: FileChannel,
        onCheckpoint: suspend (Segment) -> Unit,
        attempt: Int = 0,
        throttle: dev.endlesssea.downloader.GlobalDownloadThrottle? = null,
        hostGate: dev.endlesssea.downloader.HostConnectionGate? = null,
        hostCapProvider: () -> Int = { dev.endlesssea.downloader.MAX_PER_HOST_CONNECTIONS },
        onHostRateLimited: (host: String) -> Unit = {},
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
            if (from > 0 && !etag.isNullOrBlank() && keys.none { it.equals("If-Range", true) }) {
                put("If-Range", etag)
            }
        }
        try {
            // §es-111 : chaque segment prend un permis d'hôte pour la durée
            // de sa connexion ; le backoff de retry se fait hors permis.
            val gate = hostGate
            if (gate != null) {
                return gate.withPermit(url, hostCapProvider) {
                    workerAttempt(url, seg, channel, onCheckpoint, throttle, expectedTotal, isBatterySaver, rangeHeaders, from)
                }
            }
            return workerAttempt(url, seg, channel, onCheckpoint, throttle, expectedTotal, isBatterySaver, rangeHeaders, from)
        } catch (e: CancellationException) {
            throw e                                     // pause = cancel, byte-exact resume
        } catch (e: RateLimit) {
            // §es-111 : l'hôte proteste — l'AIMD divise son plafond tout de
            // suite, sans attendre l'échec complet de la tâche.
            onHostRateLimited(dev.endlesssea.downloader.DownloadManager.hostOf(url))
            if (attempt >= MAX_RETRIES) throw SourceError("HTTP 429 rate limited")
            backoff(
                dev.endlesssea.downloader.StallAndRetryPolicy
                    .segmentBackoffMs(attempt, e.retryAfterMs),
            )
        } catch (e: IOException) {
            // §tranche15 : un échec permanent ou un lien expiré ne se
            // retente pas ici — avant, un 404 gardait son créneau
            // 30 s + 2 min + 10 min avant d'échouer. Le gestionnaire
            // régénère le lien ou échoue tout de suite.
            val verdict = dev.endlesssea.downloader.StallAndRetryPolicy.classify(e.message)
            if (verdict == dev.endlesssea.downloader.RetryVerdict.PERMANENT ||
                verdict == dev.endlesssea.downloader.RetryVerdict.REFRESH_LINK ||
                attempt >= MAX_RETRIES
            ) throw e
            backoff(
                dev.endlesssea.downloader.StallAndRetryPolicy.segmentBackoffMs(attempt),
            )
        }
        return worker(url, headers, seg, channel, onCheckpoint, attempt + 1, throttle, hostGate, hostCapProvider, onHostRateLimited, etag, expectedTotal, isBatterySaver)
    }


    /** Une tentative de segment, exécutée sous permis d'hôte si un gate est fourni. */
    private suspend fun workerAttempt(
        url: String,
        seg: Segment,
        channel: FileChannel,
        onCheckpoint: suspend (Segment) -> Unit,
        throttle: dev.endlesssea.downloader.GlobalDownloadThrottle?,
        expectedTotal: Long,
        isBatterySaver: () -> Boolean,
        rangeHeaders: Map<String, String>,
        from: Long,
    ): Segment {
        client.newCall(request(url, "GET", rangeHeaders))
            .execute().use { res ->
                if (res.code == 416 && seg.done) return seg     // already complete
                if (res.code == 429 || res.code == 503) {
                    throw RateLimit(
                        dev.endlesssea.downloader.StallAndRetryPolicy.parseRetryAfterMs(
                            res.header("Retry-After"), System.currentTimeMillis(),
                        ),
                    )
                }
                if (res.code !in 200..299) throw SourceError("HTTP ${res.code}")
                if (res.code == 200 && (from > seg.start || seg.start > 0)) {
                    throw SourceError("Les octets distants ont changé. Annule et relance le téléchargement.")
                }
                val announced = res.header("Content-Range")
                if (res.code == 206 && announced.isNullOrBlank() && from > 0) {
                    throw SourceError("Les octets distants ont changé. Annule et relance le téléchargement.")
                }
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
                        throttle?.consume(read.toLong())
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
    }

    private fun verify(segments: List<Segment>, fileLength: Long) {
        val expected = segments.maxOf { it.end } + 1
        val downloaded = segments.sumOf { it.downloaded }
        if (fileLength != expected || downloaded != expected) throw IntegrityError(expected, downloaded)
    }

    private suspend fun backoff(ms: Long) = kotlinx.coroutines.delay(ms)

    private class RateLimit(val retryAfterMs: Long?) : IOException("rate limited")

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
