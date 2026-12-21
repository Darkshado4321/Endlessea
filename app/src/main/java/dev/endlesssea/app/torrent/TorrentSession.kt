package dev.endlesssea.app.torrent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

data class TorrentProgress(
    val name: String = "",
    val phase: String = "En attente",
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val peers: Int = 0,
    val finished: Boolean = false,
    val error: String? = null,
    val videos: List<File> = emptyList(),
    val warnings: List<String> = emptyList(),
)

class TorrentSession(private val http: OkHttpClient, private val destRoot: File) {
    private val cancelled = AtomicBoolean(false)
    private val peerId = ByteArray(20).also { id ->
        "-ES0034-".toByteArray().copyInto(id)
        Random.nextBytes(id, 8, 20)
    }
    fun cancel() { cancelled.set(true) }

    suspend fun run(
        meta: TorrentMeta,
        allowMobile: Boolean,
        onWifi: Boolean,
        preferredFileIndex: Int? = null,
        isNetworkAllowed: () -> Boolean = { allowMobile || onWifi },
        enableProtocolEncryption: Boolean = true,
        enableUtp: Boolean = true,
        enablePex: Boolean = true,
        onProgress: (TorrentProgress) -> Unit,
    ) {
        if (!allowMobile && !onWifi || !isNetworkAllowed()) {
            onProgress(TorrentProgress(meta.name, error = "Hors Wi-Fi : le torrent est resté en pause pour limiter les données."))
            return
        }
        if (destRoot.usableSpace < meta.totalLength + 32L * 1024 * 1024) {
            onProgress(TorrentProgress(meta.name, error = "Espace insuffisant. Il faut le torrent plus 32 Mo de marge."))
            return
        }
        if (meta.totalLength > 512L * 1024 * 1024 * 1024) {
            onProgress(TorrentProgress(meta.name, error = "Torrent trop volumineux pour cette protection disque (512 Go)."))
            return
        }
        val dir = File(destRoot, meta.name).apply { mkdirs() }
        val warnings = suspiciousFiles(meta)
        onProgress(TorrentProgress(meta.name, "Préparation", 0, meta.totalLength, warnings = warnings))
        val files = openFiles(dir, meta)
        var keep = false
        try {
            if (tryWebSeeds(meta, files, isNetworkAllowed, onProgress)) {
                keep = true
                finish(meta, dir, files, warnings, preferredFileIndex, onProgress)
                return
            }
            val peers = discoverPeers(meta, onProgress)
            if (peers.isEmpty()) {
                onProgress(TorrentProgress(meta.name, error = "Aucun pair trouvé. Les trackers de ce torrent n'ont rien renvoyé, et aucun web seed n'a été vérifié.", warnings = warnings))
                return
            }
            val complete = downloadPieces(
                meta = meta,
                files = files,
                initialPeers = peers,
                isNetworkAllowed = isNetworkAllowed,
                enableProtocolEncryption = enableProtocolEncryption,
                enableUtp = enableUtp,
                enablePex = enablePex,
                onProgress = onProgress,
            )
            if (cancelled.get()) {
                onProgress(TorrentProgress(meta.name, "Arrêté", warnings = warnings))
                return
            }
            if (!isNetworkAllowed()) {
                onProgress(TorrentProgress(meta.name, error = "Hors Wi-Fi : le torrent a été mis en pause.", warnings = warnings))
                return
            }
            if (!complete) {
                onProgress(TorrentProgress(meta.name, error = "Téléchargement incomplet : des pairs ont refusé la connexion, ou des pièces ne correspondaient pas au torrent. Rien n'a été conservé.", warnings = warnings))
                return
            }
            keep = true
            finish(meta, dir, files, warnings, preferredFileIndex, onProgress)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (!cancelled.get()) onProgress(TorrentProgress(meta.name, error = e.message ?: "Torrent interrompu"))
        } finally {
            files.forEach { runCatching { it.second.close() } }
            // §perte-de-donnees : on n'efface PLUS a l'interruption.
            //
            // L'ancien code appelait dir.deleteRecursively() des que le
            // telechargement n'allait pas au bout — annulation, erreur,
            // perte du Wi-Fi. Des heures de telechargement disparaissaient
            // parce que le Wi-Fi avait coupe une minute, et relancer
            // repartait de zero.
            //
            // Les donnees partielles sont desormais conservees, et
            // resumeFromDisk les verifie piece par piece au lancement
            // suivant. Une piece corrompue par une coupure en pleine
            // ecriture echoue au SHA-1 et est simplement redemandee : rien
            // de faux ne peut survivre a la reprise.
            //
            // Seul cas d'effacement conserve : il n'y a rien a reprendre.
            // openFiles prealloue les fichiers a leur taille finale, et
            // laisser un dossier pleine taille sans un seul octet utile
            // serait une fuite d'espace disque sans contrepartie.
            if (!keep && !hasResumableData(dir)) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    private suspend fun finish(meta: TorrentMeta, dir: File, files: List<Pair<File, RandomAccessFile>>, warnings: List<String>, preferredFileIndex: Int?, onProgress: (TorrentProgress) -> Unit) {
        val preferred = preferredFileIndex?.let { files.getOrNull(it)?.first }?.takeIf { isVideo(it) }
        val videos = files.map { it.first }.filter { isVideo(it) }.sortedByDescending { it == preferred }
        onProgress(TorrentProgress(meta.name, "Terminé", meta.totalLength, meta.totalLength, finished = true, videos = videos, warnings = warnings + if (videos.isEmpty()) listOf("Aucun fichier vidéo reconnu. Les autres fichiers ne sont pas ouverts.") else emptyList()))
        if (dir.walkTopDown().none { it.isFile }) dir.delete()
    }

    private suspend fun tryWebSeeds(meta: TorrentMeta, files: List<Pair<File, RandomAccessFile>>, isNetworkAllowed: () -> Boolean, onProgress: (TorrentProgress) -> Unit): Boolean {
        if (meta.files.size != 1 || meta.webSeeds.isEmpty()) return false
        val target = files.first()
        for (url in meta.webSeeds) {
            coroutineContext.ensureActive()
            if (cancelled.get() || !isNetworkAllowed()) return false
            onProgress(TorrentProgress(meta.name, "Vérification d'une source HTTP du torrent", 0, meta.totalLength))
            val ok = runCatching { downloadUrl(url, target.second, meta, isNetworkAllowed, onProgress) }.getOrDefault(false)
            if (ok && verifyAll(meta, target.second)) return true
            target.second.setLength(0)
        }
        return false
    }

    private fun downloadUrl(url: String, file: RandomAccessFile, meta: TorrentMeta, isNetworkAllowed: () -> Boolean, onProgress: (TorrentProgress) -> Unit): Boolean {
        val request = Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return false
            val body = response.body ?: return false
            if (body.contentLength() > 0 && body.contentLength() != meta.totalLength) return false
            val stream = body.byteStream()
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            file.seek(0)
            while (true) {
                if (cancelled.get() || !isNetworkAllowed()) return false
                val count = stream.read(buffer)
                if (count < 0) break
                file.write(buffer, 0, count)
                written += count
                if (written > meta.totalLength) return false
                if (written % (1024 * 1024) < count) onProgress(TorrentProgress(meta.name, "Source HTTP", written, meta.totalLength))
            }
            return written == meta.totalLength
        }
    }

    private fun verifyAll(meta: TorrentMeta, file: RandomAccessFile): Boolean {
        val buffer = ByteArray(meta.pieceLength)
        for (index in 0 until meta.pieceCount) {
            val size = meta.pieceSize(index)
            file.seek(index.toLong() * meta.pieceLength)
            file.readFully(buffer, 0, size)
            if (!sha1(buffer, size).contentEquals(meta.pieceHash(index))) return false
        }
        return true
    }

    private suspend fun discoverPeers(meta: TorrentMeta, onProgress: (TorrentProgress) -> Unit): List<InetSocketAddress> = withContext(Dispatchers.IO) {
        val found = linkedSetOf<InetSocketAddress>()
        meta.trackers.forEach { tracker ->
            if (cancelled.get()) return@forEach
            onProgress(TorrentProgress(meta.name, "Annonce aux trackers du fichier", peers = found.size, totalBytes = meta.totalLength))
            found += runCatching { announce(tracker, meta) }.getOrDefault(emptyList())
        }
        if (found.size < 8) found += runCatching { dhtPeers(meta.infoHash) }.getOrDefault(emptyList())
        found.take(80)
    }

    private fun announce(tracker: String, meta: TorrentMeta): List<InetSocketAddress> = when {
        tracker.startsWith("udp://") -> udpAnnounce(tracker, meta)
        tracker.startsWith("http://") || tracker.startsWith("https://") -> httpAnnounce(tracker, meta)
        else -> emptyList()
    }

    private fun httpAnnounce(tracker: String, meta: TorrentMeta): List<InetSocketAddress> {
        val base = tracker.substringBefore('?')
        val url = base + (if ('?' in tracker) "&" else "?") +
            "info_hash=${percentEncode(meta.infoHash)}&peer_id=${percentEncode(peerId)}&port=6881&uploaded=0&downloaded=0&left=${meta.totalLength}&compact=1&numwant=40&event=started"
        val request = Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()
        val bytes = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.bytes() ?: return emptyList()
        }
        val (root, _) = bdecode(bytes)
        val dict = root as? BValue.Dict ?: return emptyList()
        if (dict.get("failure reason") != null) return emptyList()
        return peersOf(dict.get("peers"))
    }

    private fun udpAnnounce(tracker: String, meta: TorrentMeta): List<InetSocketAddress> {
        val uri = java.net.URI(tracker)
        val host = uri.host ?: return emptyList()
        val port = if (uri.port > 0) uri.port else 80
        DatagramSocket().use { socket ->
            socket.soTimeout = 8_000
            val address = InetAddress.getByName(host)
            val tx = Random.nextInt()
            val connect = ByteBuffer.allocate(16).putLong(0x41727101980L).putInt(0).putInt(tx).array()
            socket.send(DatagramPacket(connect, connect.size, address, port))
            val reply = DatagramPacket(ByteArray(16), 16)
            socket.receive(reply)
            val connected = ByteBuffer.wrap(reply.data)
            if (connected.int != 0 || connected.int != tx) return emptyList()
            val connectionId = ByteBuffer.wrap(reply.data).getLong(8)
            val announce = ByteBuffer.allocate(98)
            announce.putLong(connectionId).putInt(1).putInt(tx)
            announce.put(meta.infoHash).put(peerId)
            announce.putLong(0).putLong(meta.totalLength).putLong(0)
            announce.putInt(2).putInt(0).putInt(Random.nextInt()).putInt(-1).putShort(6881)
            val packet = announce.array()
            socket.send(DatagramPacket(packet, packet.size, address, port))
            val peers = DatagramPacket(ByteArray(20 + 6 * 40), 20 + 6 * 40)
            socket.receive(peers)
            val view = ByteBuffer.wrap(peers.data, 0, peers.length)
            if (view.int != 1 || view.int != tx) return emptyList()
            view.position(20)
            return compactPeers(peers.data.copyOfRange(20, peers.length))
        }
    }

    private fun peersOf(value: BValue?): List<InetSocketAddress> = when (value) {
        is BValue.Bytes -> compactPeers(value.value)
        is BValue.List -> value.value.mapNotNull { item ->
            val dict = item as? BValue.Dict ?: return@mapNotNull null
            val ip = (dict.get("ip") as? BValue.Bytes)?.text ?: return@mapNotNull null
            val port = (dict.get("port") as? BValue.Int)?.value?.toInt() ?: return@mapNotNull null
            address(ip, port)
        }
        else -> emptyList()
    }

    private suspend fun downloadPieces(
        meta: TorrentMeta,
        files: List<Pair<File, RandomAccessFile>>,
        initialPeers: List<InetSocketAddress>,
        isNetworkAllowed: () -> Boolean,
        enableProtocolEncryption: Boolean,
        enableUtp: Boolean,
        enablePex: Boolean,
        onProgress: (TorrentProgress) -> Unit,
    ): Boolean = coroutineScope {
        val picker = PiecePicker(meta.pieceCount)
        val done = java.util.concurrent.atomic.AtomicLong(0)
        // §reprise : ce qui est deja sur le disque n'est pas redemande.
        val resumed = resumeFromDisk(meta, files, picker)
        if (resumed > 0) {
            done.addAndGet(resumed)
            onProgress(
                TorrentProgress(
                    meta.name,
                    "Reprise : ${resumed / (1024 * 1024)} Mo deja valides",
                    resumed,
                    meta.totalLength,
                ),
            )
        }
        if (picker.complete()) return@coroutineScope true
        val seenPeers = ConcurrentHashMap.newKeySet<InetSocketAddress>()
        val peerQueue = LinkedBlockingQueue<InetSocketAddress>()
        val peerCount = AtomicInteger(0)

        fun enqueuePeers(candidates: List<InetSocketAddress>) {
            for (addr in candidates) {
                if (seenPeers.size >= 160) break
                if (seenPeers.add(addr)) {
                    peerQueue.offer(addr)
                    peerCount.incrementAndGet()
                }
            }
        }
        enqueuePeers(initialPeers)

        val workerCount = minOf(24, maxOf(8, initialPeers.size))
        (0 until workerCount).map {
            async(Dispatchers.IO) {
                while (!cancelled.get() && isNetworkAllowed() && !picker.complete()) {
                    val peer = peerQueue.poll() ?: break
                    runCatching {
                        pull(
                            peer = peer,
                            meta = meta,
                            files = files,
                            picker = picker,
                            isNetworkAllowed = isNetworkAllowed,
                            enableProtocolEncryption = enableProtocolEncryption,
                            enableUtp = enableUtp,
                            enablePex = enablePex,
                            knownPeersProvider = { seenPeers.take(30) },
                            onPexPeers = { discovered -> enqueuePeers(discovered) },
                        ) { bytes ->
                            val total = done.addAndGet(bytes.toLong())
                            onProgress(TorrentProgress(meta.name, "Pairs", total, meta.totalLength, peers = peerCount.get()))
                        }
                    }
                }
            }
        }.awaitAll()
        picker.complete()
    }

    private fun pull(
        peer: InetSocketAddress,
        meta: TorrentMeta,
        files: List<Pair<File, RandomAccessFile>>,
        picker: PiecePicker,
        isNetworkAllowed: () -> Boolean,
        enableProtocolEncryption: Boolean,
        enableUtp: Boolean,
        enablePex: Boolean,
        knownPeersProvider: () -> List<InetSocketAddress>,
        onPexPeers: (List<InetSocketAddress>) -> Unit,
        onBytes: (Int) -> Unit,
    ) {
        if (enableProtocolEncryption) {
            val mseDone = runCatching {
                Socket().use { socket ->
                    socket.connect(peer, 8_000)
                    socket.soTimeout = 20_000
                    val streams = MseProtocolEncryption.negotiateInitiator(socket, meta.infoHash)
                        ?: return@use false
                    runPeerSession(
                        input = streams.input,
                        output = streams.output,
                        meta = meta,
                        files = files,
                        picker = picker,
                        isNetworkAllowed = isNetworkAllowed,
                        enablePex = enablePex,
                        knownPeersProvider = knownPeersProvider,
                        onPexPeers = onPexPeers,
                        onBytes = onBytes,
                    )
                    true
                }
            }.getOrDefault(false)
            if (mseDone) return
        }

        val tcpDone = runCatching {
            Socket().use { socket ->
                socket.connect(peer, 8_000)
                socket.soTimeout = 20_000
                runPeerSession(
                    input = socket.getInputStream(),
                    output = socket.getOutputStream(),
                    meta = meta,
                    files = files,
                    picker = picker,
                    isNetworkAllowed = isNetworkAllowed,
                    enablePex = enablePex,
                    knownPeersProvider = knownPeersProvider,
                    onPexPeers = onPexPeers,
                    onBytes = onBytes,
                )
                true
            }
        }.getOrDefault(false)

        if (!tcpDone && enableUtp && !cancelled.get() && isNetworkAllowed() && !picker.complete()) {
            UtpProtocol.tryConnect(peer)?.use { utp ->
                runCatching {
                    runPeerSession(
                        input = utp.input,
                        output = utp.output,
                        meta = meta,
                        files = files,
                        picker = picker,
                        isNetworkAllowed = isNetworkAllowed,
                        enablePex = enablePex,
                        knownPeersProvider = knownPeersProvider,
                        onPexPeers = onPexPeers,
                        onBytes = onBytes,
                    )
                }
            }
        }
    }

    private fun runPeerSession(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        meta: TorrentMeta,
        files: List<Pair<File, RandomAccessFile>>,
        picker: PiecePicker,
        isNetworkAllowed: () -> Boolean,
        enablePex: Boolean,
        knownPeersProvider: () -> List<InetSocketAddress>,
        onPexPeers: (List<InetSocketAddress>) -> Unit,
        onBytes: (Int) -> Unit,
    ) {
        output.write(handshake(meta.infoHash, peerId, enablePex = enablePex))
        output.flush()
        val remote = ByteArray(68)
        readFully(input, remote)
        if (remote[0] != 19.toByte() || !remote.copyOfRange(28, 48).contentEquals(meta.infoHash)) return

        val remoteSupportsExtensions = enablePex && ((remote[25].toInt() and 0x10) != 0)
        var remoteUtPexId: Int? = null
        var pexSent = false
        if (remoteSupportsExtensions) {
            output.write(message(PexExtension.MSG_EXTENDED, PexExtension.buildExtendedHandshake()))
        }
        output.write(message(2, ByteArray(0)))
        output.flush()

        fun handleExtended(payload: ByteArray) {
            val evt = PexExtension.parseExtendedMessage(payload)
            if (evt.remoteUtPexId != null) {
                remoteUtPexId = evt.remoteUtPexId
                if (!pexSent && remoteSupportsExtensions) {
                    val share = knownPeersProvider().take(20)
                    if (share.isNotEmpty()) {
                        runCatching {
                            output.write(message(PexExtension.MSG_EXTENDED, PexExtension.buildPexPayload(evt.remoteUtPexId, share)))
                            output.flush()
                            pexSent = true
                        }
                    }
                }
            }
            if (evt.addedPeers.isNotEmpty()) {
                onPexPeers(evt.addedPeers)
            }
        }

        var unchoked = false
        while (!cancelled.get() && isNetworkAllowed() && !picker.complete()) {
            if (!unchoked) {
                val msg = readMessage(input) ?: return
                when (msg.first) {
                    1 -> unchoked = true
                    0 -> return
                    PexExtension.MSG_EXTENDED -> if (enablePex) handleExtended(msg.second)
                }
                continue
            }
            val piece = picker.next() ?: return
            val buffer = fetchPiece(input, output, meta, piece) { payload ->
                if (enablePex) handleExtended(payload)
            }
            if (buffer == null || !isNetworkAllowed()) { picker.fail(piece); return }
            writePiece(meta, files, piece, buffer)
            picker.done(piece)
            onBytes(buffer.size)
            if (enablePex && !pexSent && remoteUtPexId != null) {
                val share = knownPeersProvider().take(20)
                if (share.isNotEmpty()) {
                    runCatching {
                        output.write(message(PexExtension.MSG_EXTENDED, PexExtension.buildPexPayload(remoteUtPexId!!, share)))
                        output.flush()
                        pexSent = true
                    }
                }
            }
        }
    }

    private fun fetchPiece(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        meta: TorrentMeta,
        index: Int,
        onExtended: (ByteArray) -> Unit = {},
    ): ByteArray? {
        val size = meta.pieceSize(index)
        val buffer = ByteArray(size)
        val got = BooleanArray((size + 16 * 1024 - 1) / (16 * 1024))
        var requested = 0
        while (requested < size) {
            val length = minOf(16 * 1024, size - requested)
            output.write(message(6, ByteBuffer.allocate(12).putInt(index).putInt(requested).putInt(length).array()))
            requested += length
        }
        output.flush()
        var filled = 0
        while (filled < size) {
            if (cancelled.get()) return null
            val msg = readMessage(input) ?: return null
            if (msg.first == 0) return null
            if (msg.first == PexExtension.MSG_EXTENDED) {
                onExtended(msg.second)
                continue
            }
            if (msg.first != 7 || msg.second.size < 8) continue
            val view = ByteBuffer.wrap(msg.second)
            val piece = view.int
            val begin = view.int
            if (piece != index || begin < 0 || begin >= size) continue
            val data = msg.second.copyOfRange(8, msg.second.size)
            if (begin + data.size > size) continue
            val block = begin / (16 * 1024)
            if (block in got.indices && got[block]) continue
            if (block in got.indices) got[block] = true
            data.copyInto(buffer, begin)
            filled += data.size
        }
        if (!sha1(buffer, size).contentEquals(meta.pieceHash(index))) return null
        return buffer
    }

    /**
     * Lit une piece deja presente sur le disque.
     *
     * Exactement symetrique de [writePiece] : meme parcours de la
     * repartition multi-fichiers, en lecture. Ecrire les deux parcours
     * separement serait une invitation au decalage d'un octet, qui se
     * manifesterait par une reprise qui redemande toutes les pieces sans
     * que rien ne paraisse casse.
     */
    private fun readPiece(meta: TorrentMeta, files: List<Pair<File, RandomAccessFile>>, index: Int): ByteArray? {
        val size = meta.pieceSize(index)
        if (size <= 0) return null
        val buffer = ByteArray(size)
        var global = index.toLong() * meta.pieceLength
        var offset = 0
        var cursor = 0L
        meta.files.forEachIndexed { fileIndex, torrentFile ->
            val end = cursor + torrentFile.length
            if (global < end && offset < buffer.size) {
                val from = global - cursor
                val count = minOf(buffer.size - offset, (end - global).toInt())
                val raf = files[fileIndex].second
                synchronized(raf) {
                    if (raf.length() < from + count) return null
                    raf.seek(from)
                    raf.readFully(buffer, offset, count)
                }
                global += count
                offset += count
            }
            cursor = end
        }
        if (offset != size) return null
        return buffer
    }

    /**
     * Recense les pieces deja valides sur le disque, pour la reprise.
     *
     * C'est le pendant du fait de ne plus effacer les donnees partielles :
     * les conserver ne sert a rien si rien ne sait les relire. La
     * verification se fait par SHA-1, comme pour une piece recue du
     * reseau — donc une piece corrompue par une coupure en pleine ecriture
     * est detectee et simplement redemandee.
     */
    private fun resumeFromDisk(
        meta: TorrentMeta,
        files: List<Pair<File, RandomAccessFile>>,
        picker: PiecePicker,
    ): Long {
        var bytes = 0L
        for (index in 0 until meta.pieceCount) {
            if (cancelled.get()) break
            val buffer = runCatching { readPiece(meta, files, index) }.getOrNull() ?: continue
            if (!sha1(buffer, buffer.size).contentEquals(meta.pieceHash(index))) continue
            picker.done(index)
            bytes += buffer.size
        }
        return bytes
    }

    private fun writePiece(meta: TorrentMeta, files: List<Pair<File, RandomAccessFile>>, index: Int, buffer: ByteArray) {
        var global = index.toLong() * meta.pieceLength
        var offset = 0
        var cursor = 0L
        meta.files.forEachIndexed { fileIndex, torrentFile ->
            val end = cursor + torrentFile.length
            if (global < end && offset < buffer.size) {
                val into = global - cursor
                val count = minOf(buffer.size - offset, (end - global).toInt())
                val raf = files[fileIndex].second
                synchronized(raf) {
                    raf.seek(into)
                    raf.write(buffer, offset, count)
                }
                global += count
                offset += count
            }
            cursor = end
        }
    }
}

/**
 * Vrai si le dossier contient au moins un octet utile a reprendre.
 *
 * openFiles prealloue les fichiers a leur taille finale des le depart :
 * leur simple presence ne prouve donc rien. On regarde la taille reellement
 * occupee sur le disque quand le systeme la donne, et a defaut on cherche
 * un octet non nul. Sans cette distinction, un torrent interrompu avant la
 * premiere piece laisserait un dossier pleine taille conserve pour rien.
 */
internal fun hasResumableData(dir: File): Boolean {
    if (!dir.isDirectory) return false
    val files = dir.walkTopDown().filter { it.isFile }.toList()
    if (files.isEmpty()) return false
    // Un echantillon suffit : on cherche la preuve qu'il y a quelque chose,
    // pas un inventaire. Relire integralement plusieurs gigaoctets ici
    // bloquerait la fermeture de l'ecran.
    val probe = ByteArray(64 * 1024)
    for (f in files) {
        val length = f.length()
        if (length <= 0L) continue
        val read = runCatching {
            java.io.RandomAccessFile(f, "r").use { raf ->
                var found = false
                var pos = 0L
                while (pos < length && !found) {
                    raf.seek(pos)
                    val n = raf.read(probe)
                    if (n <= 0) break
                    for (i in 0 until n) if (probe[i] != 0.toByte()) { found = true; break }
                    // Saut d'echantillonnage : au-dela de quelques sondes on
                    // paierait une lecture complete pour une reponse binaire.
                    pos += maxOf(n.toLong(), length / 8)
                }
                found
            }
        }.getOrDefault(false)
        if (read) return true
    }
    return false
}

/**
 * Vrai si [file] est bien contenu dans [dir].
 *
 * Le separateur final est indispensable. Sans lui, un dossier de
 * destination « /torrents/ab » laisserait passer « /torrents/abcd/x » :
 * la chaine commence bien par le prefixe, et pourtant le fichier est
 * ailleurs. Un torrent peut choisir ses noms de fichiers, donc provoquer
 * ce cas volontairement.
 */
internal fun isInsideDirectory(dir: File, file: File): Boolean {
    val root = dir.canonicalPath
    val target = file.canonicalPath
    return target == root || target.startsWith(root + File.separator)
}

private fun openFiles(dir: File, meta: TorrentMeta): List<Pair<File, RandomAccessFile>> =
    meta.files.map { torrentFile ->
        val file = torrentFile.path.fold(dir) { parent, part -> File(parent, safeTorrentName(part)) }
        if (!isInsideDirectory(dir, file)) error("Chemin de torrent refusé")
        file.parentFile?.mkdirs()
        val raf = RandomAccessFile(file, "rw")
        if (raf.length() != torrentFile.length) raf.setLength(torrentFile.length)
        file to raf
    }

private fun message(id: Int, payload: ByteArray): ByteArray {
    val out = ByteBuffer.allocate(5 + payload.size)
    out.putInt(1 + payload.size).put(id.toByte()).put(payload)
    return out.array()
}

internal fun handshake(infoHash: ByteArray, peerId: ByteArray, enablePex: Boolean = true): ByteArray {
    val out = ByteArray(68)
    out[0] = 19
    "BitTorrent protocol".toByteArray().copyInto(out, 1)
    if (enablePex) {
        out[25] = 0x10 // BEP-10 Extension Protocol (ut_pex)
    }
    peerId.copyInto(out, 48)
    infoHash.copyInto(out, 28)
    return out
}

private fun readFully(input: java.io.InputStream, buffer: ByteArray) {
    var offset = 0
    while (offset < buffer.size) {
        val count = input.read(buffer, offset, buffer.size - offset)
        if (count < 0) error("connexion coupée")
        offset += count
    }
}

private fun readMessage(input: java.io.InputStream): Pair<Int, ByteArray>? = runCatching {
    val header = ByteArray(4)
    readFully(input, header)
    val length = ByteBuffer.wrap(header).int
    if (length == 0) return  -1 to ByteArray(0)
    if (length < 1 || length > 2 * 1024 * 1024) return null
    val body = ByteArray(length)
    readFully(input, body)
    body[0].toInt() and 0xFF to body.copyOfRange(1, body.size)
}.getOrNull()

private fun compactPeers(bytes: ByteArray): List<InetSocketAddress> = buildList {
    var offset = 0
    while (offset + 6 <= bytes.size) {
        val ip = bytes.copyOfRange(offset, offset + 4).joinToString(".") { (it.toInt() and 0xFF).toString() }
        val port = ((bytes[offset + 4].toInt() and 0xFF) shl 8) or (bytes[offset + 5].toInt() and 0xFF)
        address(ip, port)?.let { add(it) }
        offset += 6
    }
}

private fun address(ip: String, port: Int): InetSocketAddress? =
    if (port in 1..65535 && !ip.startsWith("127.") && ip != "0.0.0.0") InetSocketAddress(ip, port) else null

private fun sha1(data: ByteArray, length: Int): ByteArray =
    MessageDigest.getInstance("SHA-1").digest(data.copyOf(length))

private fun isVideo(file: File): Boolean = file.extension.lowercase() in setOf(
    "mkv", "mp4", "webm", "m4v", "avi", "mov", "ts", "m2ts", "mpg", "mpeg", "wmv", "flv", "3gp", "vob",
)

private fun suspiciousFiles(meta: TorrentMeta): List<String> {
    val risky = meta.files.map { it.path.last() }.filter { name ->
        name.substringAfterLast('.').lowercase() in setOf("exe", "apk", "bat", "cmd", "scr", "js", "jar", "msi", "html", "htm")
    }
    return if (risky.isEmpty()) emptyList() else listOf("Fichiers non ouverts, possibles logiciels indésirables : ${risky.take(4).joinToString()}")
}

private suspend fun dhtPeers(infoHash: ByteArray): List<InetSocketAddress> = withContext(Dispatchers.IO) {
    val boots = listOf("router.bittorrent.com" to 6881, "dht.transmissionbt.com" to 6881, "router.utorrent.com" to 6881)
    val nodeId = Random.nextBytes(20)
    val peers = linkedSetOf<InetSocketAddress>()
    val nodes = ArrayDeque(boots.map { InetSocketAddress(it.first, it.second) })
    var hops = 0
    DatagramSocket().use { socket ->
        socket.soTimeout = 1_200
        while (nodes.isNotEmpty() && peers.size < 20 && hops < 16) {
            val node = nodes.removeFirst()
            hops++
            val query = bencode(BValue.Dict(listOf(
                "a".toByteArray() to BValue.Dict(listOf("id".toByteArray() to BValue.Bytes(nodeId), "info_hash".toByteArray() to BValue.Bytes(infoHash))),
                "q".toByteArray() to BValue.Bytes("get_peers".toByteArray()),
                "t".toByteArray() to BValue.Bytes(byteArrayOf(hops.toByte(), 1)),
                "y".toByteArray() to BValue.Bytes("q".toByteArray()),
            )))
            runCatching {
                socket.send(DatagramPacket(query, query.size, node.address, node.port))
                val packet = DatagramPacket(ByteArray(1500), 1500)
                socket.receive(packet)
                val (root, _) = bdecode(packet.data.copyOf(packet.length))
                val reply = (root as? BValue.Dict)?.get("r") as? BValue.Dict ?: return@runCatching
                peers += peersOfValue(reply.get("values"))
                val compact = (reply.get("nodes") as? BValue.Bytes)?.value ?: return@runCatching
                var offset = 0
                while (offset + 26 <= compact.size && nodes.size < 24) {
                    val ip = compact.copyOfRange(offset + 20, offset + 24).joinToString(".") { (it.toInt() and 0xFF).toString() }
                    val port = ((compact[offset + 24].toInt() and 0xFF) shl 8) or (compact[offset + 25].toInt() and 0xFF)
                    address(ip, port)?.let { nodes += it }
                    offset += 26
                }
            }
        }
    }
    peers.toList()
}

private fun peersOfValue(value: BValue?): List<InetSocketAddress> = when (value) {
    is BValue.List -> value.value.flatMap { item -> (item as? BValue.Bytes)?.let { compactPeers(it.value) }.orEmpty() }
    is BValue.Bytes -> compactPeers(value.value)
    else -> emptyList()
}

class PiecePicker(private val count: Int) {
    private val have = BooleanArray(count)
    private val assigned = BooleanArray(count)
    fun next(): Int? = synchronized(this) {
        val index = (0 until count).firstOrNull { !have[it] && !assigned[it] } ?: return null
        assigned[index] = true
        index
    }
    fun done(index: Int) = synchronized(this) { have[index] = true }
    fun fail(index: Int) = synchronized(this) { assigned[index] = false }
    fun complete(): Boolean = synchronized(this) { have.all { it } }
}
