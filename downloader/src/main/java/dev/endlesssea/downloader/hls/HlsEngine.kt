package dev.endlesssea.downloader.hls

import dev.endlesssea.downloader.segment.SegmentEngine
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
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Téléchargeur de flux HLS (`#EXTM3U`) : la playlist est résolue
 * (qualité explicite respectée, meilleure variante seulement en mode
 * automatique), chaque segment est récupéré avec reprise après coupure
 * (checkpoint par index), puis assemblé dans un fichier unique
 * (`.ts` MPEG-TS, ou `.mp4` si fMP4/`EXT-X-MAP`).
 *
 * §tranche15, défauts corrigés par rapport à l'existant :
 * - **rotation de clés** : chaque segment porte sa propre clé/IV
 *   (avant, seule la dernière `#EXT-X-KEY` de la playlist était
 *   appliquée à tous les segments — fichier corrompu dès la première
 *   rotation, et `METHOD=NONE` après AES n'était pas honoré) ;
 * - **`EXT-X-BYTERANGE`** pris en charge (avant : refus pur et simple) ;
 * - **init fMP4 par segment** (`EXT-X-MAP` répété après discontinuité) ;
 * - **fenêtre de préchargement streamée sur disque** : les segments
 *   parallèles ne vivent plus entiers en RAM (un segment de 100 Mo en
 *   batch de 4 pouvait tuer le processus), et la largeur de fenêtre
 *   suit le réglage « segments par fichier » au lieu d'un 4 codé en dur ;
 * - retries classifiés : un 404 de segment n'est plus retenté, un
 *   429 honore `Retry-After` borné.
 */
class HlsEngine(private val client: OkHttpClient) {

    data class Segment(
        val idx: Int,
        val url: String,
        val durationSeconds: Double? = null,
        /** Clé AES-128 applicable à CE segment (rotation honorée). */
        val keyUri: String? = null,
        val keyIv: ByteArray? = null,
        /** Init fMP4 à écrire avant ce segment, si elle change ici. */
        val initUrl: String? = null,
        val initByteRange: Pair<Long, Long>? = null,
        /** Plage d'octets du segment dans [url] (`EXT-X-BYTERANGE`). */
        val byteRangeOffset: Long? = null,
        val byteRangeLength: Long? = null,
    )

    data class Plan(
        val mediaPlaylistUrl: String,
        val segments: List<Segment>,
        val keyUri: String?,
        val keyIv: ByteArray?,
        val mediaSequence: Long,
        val initUrl: String?,
        val endList: Boolean = false,
        /** Débit de la variante choisie (0 = inconnu), pour l'estimation. */
        val bandwidthBps: Long = 0L,
    ) {
        val isFmp4: Boolean get() = initUrl != null || segments.any { it.initUrl != null }

        /** Durée totale déclarée, ou null si un segment ne la déclare pas. */
        val durationSeconds: Double?
            get() = if (segments.all { it.durationSeconds != null }) {
                segments.sumOf { it.durationSeconds ?: 0.0 }
            } else {
                null
            }

        /** Taille estimée par débit × durée, 0 si inconnue. */
        val estimatedBytes: Long
            get() {
                val duration = durationSeconds ?: return 0L
                if (bandwidthBps <= 0L || duration <= 0.0) return 0L
                return (bandwidthBps * duration / 8.0).toLong()
            }
    }

    class HlsError(message: String) : Exception(message)

    private fun get(
        url: String,
        headers: Map<String, String>,
        extraHeaders: Map<String, String> = emptyMap(),
    ): okhttp3.Response {
        val full = dev.endlesssea.downloader.DownloadHeaders.withBrowserDefaults(url, headers)
        val req = Request.Builder().url(url)
            .apply {
                if (full.keys.none { it.equals("Accept", true) }) header("Accept", "*/*")
                if (full.keys.none { it.equals("Accept-Language", true) }) {
                    header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
                }
                full.forEach { (k, v) -> header(k, v) }
                extraHeaders.forEach { (k, v) -> header(k, v) }
            }.build()
        val res = client.newCall(req).execute()
        if (res.code !in 200..299) {
            val retryAfter = res.header("Retry-After")
            res.close()
            throw HttpStatusError(res.code, retryAfter)
        }
        return res
    }

    /** Erreur HTTP avec code et `Retry-After` exploitables par la classification. */
    class HttpStatusError(val code: Int, val retryAfter: String?) :
        SegmentEngine.SourceError("HTTP $code")

    /** Lecture bornée d'un manifeste : jamais tout le corps en RAM sans plafond. */
    private fun readBoundedText(response: okhttp3.Response, maxBytes: Int): String {
        val input = response.body?.byteStream() ?: return ""
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        input.use { stream ->
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size() + count > maxBytes) {
                    throw HlsError("Playlist HLS trop volumineuse")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toString("UTF-8")
    }

    /** Subtitle playlists from a master manifest. A media playlist returns none. */
    suspend fun listAudio(url: String, headers: Map<String, String> = emptyMap()): List<HlsAudioTrack> =
        withContext(Dispatchers.IO) {
            get(url, headers).use { response ->
                val body = readBoundedText(response, 512 * 1024)
                if (!body.contains("#EXT-X-STREAM-INF:")) return@withContext emptyList()
                hlsAudioTracks(body, response.request.url.toString())
            }
        }

    suspend fun listSubtitles(url: String, headers: Map<String, String> = emptyMap()): List<HlsSubtitleTrack> =
        withContext(Dispatchers.IO) {
            get(url, headers).use { response ->
                val body = readBoundedText(response, 512 * 1024)
                if (!body.contains("#EXT-X-STREAM-INF:")) return@withContext emptyList()
                hlsSubtitleTracks(body, response.request.url.toString())
            }
        }

    /** Resolve the requested rendition ; UNKNOWN retains automatic highest-bandwidth selection. */
    suspend fun resolve(url: String, headers: Map<String, String> = emptyMap(), requestedHeight: Int = 0): Plan =
        withContext(Dispatchers.IO) {
            var current = url
            var bandwidth = 0L
            val visited = mutableSetOf<String>()
            repeat(4) {
                coroutineContext.ensureActive()
                val (base, body) = get(current, headers).use { response ->
                    response.request.url.toString() to
                        readBoundedText(response, 2 * 1024 * 1024)
                            .removePrefix("\uFEFF").trim()
                }
                if (!visited.add(base)) throw HlsError("Boucle dans les playlists HLS")
                if (!body.startsWith("#EXTM3U")) throw HlsError("Ce n'est pas un flux HLS (.m3u8)")
                if (!body.contains("#EXT-X-STREAM-INF:")) {
                    return@withContext parseMediaPlaylist(base, body)
                        .copy(bandwidthBps = bandwidth)
                }
                val variant = selectHlsVariant(hlsVariants(body), requestedHeight)
                    ?: throw HlsError(if (requestedHeight > 0)
                        "Aucune variante ${requestedHeight}p identifiable dans ce manifeste. Choisis une autre qualité."
                        else "Playlist maître sans variante exploitable")
                bandwidth = variant.bandwidth
                current = resolveUrl(base, variant.uri)
            }
            throw HlsError("Trop de playlists HLS imbriquées")
        }

    /**
     * Identité du plan pour la reprise. Les URLs signées changent à
     * chaque régénération de lien : l'empreinte compare donc les
     * chemins sans la query (le contenu d'un segment est désigné par
     * son chemin ; un jeton renouvelé ne force plus un redémarrage
     * complet), plus séquence, clés, init et plages d'octets.
     */
    fun fingerprint(plan: Plan): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        fun add(value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
            digest.update(bytes)
        }
        fun pathOf(url: String): String =
            runCatching { URL(url).path }.getOrDefault(url.substringBefore('?'))
        add(pathOf(plan.mediaPlaylistUrl)); add(plan.mediaSequence.toString())
        add(plan.initUrl?.let(::pathOf).orEmpty())
        if (plan.segments.any { it.keyUri != null }) add("aes128-pkcs7-v3")
        plan.segments.forEach { seg ->
            add(seg.idx.toString()); add(pathOf(seg.url))
            add(seg.keyUri?.let(::pathOf).orEmpty())
            add(seg.keyIv?.joinToString(",") ?: "")
            add(seg.initUrl?.let(::pathOf).orEmpty())
            add("${seg.byteRangeOffset ?: -1}:${seg.byteRangeLength ?: -1}")
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun parseMediaPlaylist(baseUrl: String, body: String): Plan {
        val segments = mutableListOf<Segment>()
        var keyUri: String? = null
        var keyIv: ByteArray? = null
        var mediaSequence = 0L
        var initUrl: String? = null
        var initRange: Pair<Long, Long>? = null
        var pendingInit: Pair<String, Pair<Long, Long>?>? = null
        var idx = 0
        var duration: Double? = null
        var endList = false
        var byteRange: Pair<Long, Long>? = null
        var lastByteRangeEnd = 0L
        var lastByteRangeUrl: String? = null
        for (line in body.lines()) {
            val t = line.trim()
            when {
                t == "#EXT-X-ENDLIST" -> endList = true
                t.startsWith("#EXTINF:") -> duration = t.substringAfter(':').substringBefore(',').trim()
                    .toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
                t.startsWith("#EXT-X-MEDIA-SEQUENCE") ->
                    mediaSequence = t.substringAfter(':').trim().toLongOrNull()?.takeIf { it >= 0 }
                        ?: throw HlsError("Séquence HLS invalide ou hors plage prise en charge")
                t.startsWith("#EXT-X-KEY") -> {
                    val method = attr(t, "METHOD")?.uppercase()
                    when {
                        method == "NONE" -> {
                            keyUri = null
                            keyIv = null
                        }
                        method == "AES-128" -> {
                            keyUri = attr(t, "URI")?.let { resolveUrl(baseUrl, it) }
                                ?: throw HlsError("Clé AES-128 sans URI dans la playlist")
                            keyIv = attr(t, "IV")?.removePrefix("0x")?.removePrefix("0X")?.hexToBytes()
                        }
                        else -> throw HlsError(
                            "Flux chiffré ${method ?: "inconnu"} non supporté (DRM ou méthode inconnue)",
                        )
                    }
                }
                t.startsWith("#EXT-X-BYTERANGE:") -> {
                    val spec = t.substringAfter(':').trim()
                    val length = spec.substringBefore('@').trim().toLongOrNull()
                        ?.takeIf { it > 0 }
                        ?: throw HlsError("Plage d'octets HLS invalide")
                    val offset = spec.substringAfter('@', "").trim().toLongOrNull()
                    byteRange = length to (offset ?: -1L)
                }
                t.startsWith("#EXT-X-MAP") -> {
                    val uri = attr(t, "URI")?.let { resolveUrl(baseUrl, it) }
                        ?: throw HlsError("Initialisation HLS sans URI")
                    val range = attr(t, "BYTERANGE")?.let { spec ->
                        val length = spec.substringBefore('@').trim().toLongOrNull()
                            ?.takeIf { it > 0 }
                            ?: throw HlsError("Plage d'initialisation HLS invalide")
                        val offset = spec.substringAfter('@', "0").trim().toLongOrNull() ?: 0L
                        offset to length
                    }
                    if (initUrl == null) {
                        initUrl = uri
                        initRange = range
                    }
                    // Une init qui change (discontinuité) est portée par
                    // le prochain segment ; la première reste celle du plan.
                    if (segments.isEmpty() && pendingInit == null) {
                        pendingInit = uri to range
                    } else if (uri != initUrl || range != initRange) {
                        pendingInit = uri to range
                    }
                }
                t.isNotBlank() && !t.startsWith("#") -> {
                    val url = resolveUrl(baseUrl, t)
                    val rangeOffset: Long?
                    val rangeLength: Long?
                    if (byteRange != null) {
                        val (length, declaredOffset) = byteRange!!
                        rangeLength = length
                        rangeOffset = if (declaredOffset >= 0) declaredOffset
                        else if (url == lastByteRangeUrl) lastByteRangeEnd else 0L
                        lastByteRangeEnd = rangeOffset + length
                        lastByteRangeUrl = url
                        byteRange = null
                    } else {
                        rangeOffset = null
                        rangeLength = null
                    }
                    segments += Segment(
                        idx = idx++,
                        url = url,
                        durationSeconds = duration,
                        keyUri = keyUri,
                        keyIv = keyIv,
                        initUrl = pendingInit?.first,
                        initByteRange = pendingInit?.second,
                        byteRangeOffset = rangeOffset,
                        byteRangeLength = rangeLength,
                    )
                    pendingInit = null
                    duration = null
                }
            }
        }
        if (segments.isEmpty()) throw HlsError("Flux HLS sans segment (lien expiré ?)")
        if (segments.size > MAX_SEGMENTS) {
            throw HlsError("Flux HLS trop long (${segments.size} segments) : téléchargement refusé")
        }
        return Plan(
            mediaPlaylistUrl = baseUrl,
            segments = segments,
            keyUri = segments.firstOrNull()?.keyUri,
            keyIv = segments.firstOrNull()?.keyIv,
            mediaSequence = mediaSequence,
            initUrl = initUrl,
            endList = endList,
        )
    }

    private fun attr(tag: String, name: String): String? {
        val regex = Regex("""(?:^|[:,])\s*$name=("[^"]+"|[^,]+)""")
        return regex.find(tag)?.groupValues?.get(1)?.trim('"')
    }

    private fun resolveUrl(base: String, child: String): String =
        runCatching { URL(URL(base), child).toString() }.getOrDefault(child)

    private fun String.hexToBytes(): ByteArray {
        if (length !in 1..32 || any { it !in "0123456789abcdefABCDEF" }) {
            throw HlsError("IV AES-128 invalide : entier hexadécimal de 128 bits maximum attendu")
        }
        return padStart(32, '0').chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private fun ivForSegment(ivHex: ByteArray?, mediaSequence: Long, idx: Int): ByteArray =
        ivHex ?: ByteArray(16).apply {
            if (mediaSequence < 0 || idx < 0 || mediaSequence > Long.MAX_VALUE - idx) {
                throw HlsError("Séquence HLS hors plage prise en charge")
            }
            val seq = mediaSequence + idx
            for (i in 0..7) this[15 - i] = ((seq ushr (i * 8)) and 0xFF).toByte()
        }

    /**
     * Télécharge [plan] dans [target] à partir de [fromIdx] (reprise).
     * [onSegment] est appelé après chaque segment écrit et flushé
     * (checkpoint par le gestionnaire). Retourne le total d'octets.
     *
     * Fenêtre de préchargement : au plus [parallelism] segments sont
     * récupérés en avance, streamés dans des fichiers temporaires —
     * jamais entiers en RAM — puis appendus dans l'ordre. Un segment
     * préchargé mais non appendu n'est jamais checkpointé : après une
     * coupure, la reprise repart du dernier checkpoint, pas d'un état
     * intermédiaire.
     */
    suspend fun download(
        plan: Plan,
        headers: Map<String, String>,
        target: File,
        fromIdx: Int,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle? = null,
        hostGate: dev.endlesssea.downloader.HostConnectionGate? = null,
        hostCapProvider: () -> Int = { dev.endlesssea.downloader.MAX_PER_HOST_CONNECTIONS },
        onHostRateLimited: (host: String) -> Unit = {},
        parallelism: Int = 4,
        onSegment: suspend (idx: Int) -> Unit,
    ): Long = coroutineScope {
        ensureActive()
        val pending = plan.segments.filter { it.idx >= fromIdx }
        target.parentFile?.mkdirs()
        if (fromIdx == 0) {
            withContext(Dispatchers.IO) {
                FileOutputStream(target, false).use { /* tronque */ }
            }
        }
        val window = if (plan.endList) parallelism.coerceIn(1, 8) else 1
        val keyCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        // Charge chaque clé une seule fois avant la fenêtre parallèle. Sans cela,
        // plusieurs segments chiffrés pouvaient demander simultanément la même
        // clé, épuiser les connexions du serveur et finir en faux timeout.
        pending.mapNotNull { it.keyUri }.distinct().forEach { keyUri ->
            keyBytes(keyUri, headers, keyCache)
        }
        val tempFiles = java.util.concurrent.ConcurrentHashMap.newKeySet<File>()
        try {
            withContext(Dispatchers.IO) {
                FileOutputStream(target, true).use { fos ->
                    var cursor = 0
                    while (cursor < pending.size) {
                        coroutineContext.ensureActive()
                        val batch = pending.subList(
                            cursor, minOf(cursor + window, pending.size),
                        )
                        val fetched = batch.map { seg ->
                            async {
                                val tmp = File(
                                    target.parentFile,
                                    ".seg-${target.name.hashCode()}-${seg.idx}.tmp",
                                )
                                tempFiles += tmp
                                fetchSegmentToFile(
                                    plan, seg, headers, tmp, keyCache,
                                    sharedThrottle, hostGate, hostCapProvider,
                                    onHostRateLimited,
                                )
                                seg to tmp
                            }
                        }.awaitAll()
                        for ((seg, tmp) in fetched) {
                            withContext(NonCancellable) {
                                if (seg.initUrl != null &&
                                    (seg.idx == 0 || fromIdx <= seg.idx)
                                ) {
                                    writeInit(fos, seg, headers, sharedThrottle)
                                }
                                tmp.inputStream().use { input ->
                                    input.copyTo(fos, 128 * 1024)
                                }
                                fos.flush()
                                tmp.delete()
                                tempFiles -= tmp
                                onSegment(seg.idx)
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

    private suspend fun writeInit(
        fos: FileOutputStream,
        seg: Segment,
        headers: Map<String, String>,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle?,
    ) {
        val initUrl = seg.initUrl ?: return
        val extra = seg.initByteRange?.let { (offset, length) ->
            mapOf("Range" to "bytes=$offset-${offset + length - 1}")
        } ?: emptyMap()
        get(initUrl, headers, extra).use { response ->
            val body = response.body ?: throw HlsError("Initialisation HLS vide")
            body.byteStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var remaining = seg.initByteRange?.second ?: Long.MAX_VALUE
                while (remaining > 0) {
                    val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                    if (read < 0) break
                    fos.write(buf, 0, read)
                    sharedThrottle?.consume(read.toLong())
                    remaining -= read
                }
            }
        }
        fos.flush()
    }

    private suspend fun keyBytes(
        keyUri: String,
        headers: Map<String, String>,
        cache: MutableMap<String, ByteArray>,
    ): ByteArray {
        cache[keyUri]?.let { return it }
        val bytes = withContext(Dispatchers.IO) {
            get(keyUri, headers).use { response ->
                val body = response.body ?: throw HlsError("Clé HLS vide")
                val out = java.io.ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buf = ByteArray(1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        if (out.size() + read > 1024) {
                            throw HlsError("Clé HLS de taille invalide")
                        }
                        out.write(buf, 0, read)
                    }
                }
                out.toByteArray()
            }
        }
        if (bytes.size != 16) throw HlsError("Clé AES-128 de ${bytes.size} octets (16 attendus)")
        cache[keyUri] = bytes
        return bytes
    }

    private suspend fun fetchSegmentToFile(
        plan: Plan,
        seg: Segment,
        headers: Map<String, String>,
        tmp: File,
        keyCache: MutableMap<String, ByteArray>,
        sharedThrottle: dev.endlesssea.downloader.GlobalDownloadThrottle?,
        hostGate: dev.endlesssea.downloader.HostConnectionGate?,
        hostCapProvider: () -> Int,
        onHostRateLimited: (host: String) -> Unit,
    ) {
        var last: Exception? = null
        for (attempt in 0..2) {
            try {
                currentCoroutineContext().ensureActive()
                val fetch: suspend () -> Unit = {
                    val extra = if (seg.byteRangeOffset != null && seg.byteRangeLength != null) {
                        mapOf(
                            "Range" to "bytes=${seg.byteRangeOffset}-" +
                                "${seg.byteRangeOffset + seg.byteRangeLength - 1}",
                        )
                    } else {
                        emptyMap()
                    }
                    get(seg.url, headers, extra).use { response ->
                        val body = response.body
                            ?: throw HlsError("Segment ${seg.idx + 1} vide")
                        val ranged = seg.byteRangeLength != null
                        if (ranged && response.code == 206) {
                            val announced = response.header("Content-Range")
                            if (dev.endlesssea.downloader.contentRangeConflicts(
                                    announced, seg.byteRangeOffset ?: 0L, 0L,
                                )
                            ) {
                                throw HlsError("Plage HLS refusée par le serveur")
                            }
                        }
                        val secret = seg.keyUri?.let {
                            SecretKeySpec(keyBytes(it, headers, keyCache), "AES")
                        }
                        body.byteStream().use { rawInput ->
                            val input = if (secret != null) {
                                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                                cipher.init(
                                    Cipher.DECRYPT_MODE, secret,
                                    IvParameterSpec(
                                        ivForSegment(seg.keyIv, plan.mediaSequence, seg.idx),
                                    ),
                                )
                                CipherInputStream(rawInput, cipher)
                            } else {
                                rawInput
                            }
                            FileOutputStream(tmp, false).use { out ->
                                val buf = ByteArray(64 * 1024)
                                var remaining = seg.byteRangeLength ?: Long.MAX_VALUE
                                // Serveur qui ignore Range (200) : on
                                // saute l'offset puis on borne la lecture.
                                if (ranged && response.code == 200 && secret != null) {
                                    throw HlsError("Plage HLS chiffrée refusée par le serveur")
                                }
                                var toSkip = if (ranged && response.code == 200) {
                                    seg.byteRangeOffset ?: 0L
                                } else {
                                    0L
                                }
                                while (remaining > 0) {
                                    currentCoroutineContext().ensureActive()
                                    val want = minOf(buf.size.toLong(), remaining).toInt()
                                    val read = input.read(buf, 0, want)
                                    if (read < 0) break
                                    if (toSkip > 0) {
                                        val skipped = minOf(toSkip, read.toLong())
                                        toSkip -= skipped
                                        val kept = read - skipped.toInt()
                                        if (kept > 0) {
                                            out.write(buf, skipped.toInt(), kept)
                                            remaining -= kept
                                            sharedThrottle?.consume(kept.toLong())
                                        }
                                    } else {
                                        out.write(buf, 0, read)
                                        remaining -= read
                                        sharedThrottle?.consume(read.toLong())
                                    }
                                }
                                out.flush()
                            }
                        }
                    }
                }
                if (hostGate != null) {
                    hostGate.withPermit(seg.url, hostCapProvider) { fetch() }
                } else {
                    fetch()
                }
                if (!tmp.isFile || tmp.length() <= 0L) {
                    throw HlsError("Segment ${seg.idx + 1} vide")
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is HttpStatusError && (e.code == 429 || e.code == 503)) {
                    onHostRateLimited(
                        dev.endlesssea.downloader.DownloadManager.hostOf(seg.url),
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
        throw SegmentEngine.SourceError(
            "Segment ${seg.idx + 1} indisponible : ${last?.message ?: "réseau"}",
        )
    }

    companion object {
        const val MAX_SEGMENTS = 20_000
    }
}
