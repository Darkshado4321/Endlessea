package dev.endlesssea.app.torrent

import dev.endlesssea.core.net.readBoundedBytes
import dev.endlesssea.core.diag.DiagnosticRedactor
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

/**
 * §fantomes (tranche 1) : reglages DHT/PEX de l'utilisateur, publies par
 * NetworkDownloadPrefs (a la construction et a chaque changement).
 *
 * TorrentSession ne recoit ni Context ni preferences — son appelant,
 * TorrentService, ne les lui transmet pas — donc la lecture passe par ce
 * relais, sur le meme principe que les globales EsNet. AppPrefs (et donc
 * NetworkDownloadPrefs) est construit des le demarrage de l'application,
 * avant tout demarrage de session ; si ce n'etait pas le cas, les defauts
 * true/true reproduisent exactement le comportement 2.0.29 (DHT et PEX
 * toujours actifs). Un changement de reglage pendant une session en cours
 * ne s'applique qu'a la session suivante : [TorrentSession.run] lit les
 * valeurs une fois, au depart.
 */
object TorrentPeerDiscovery {
    @Volatile var dhtEnabled: Boolean = true
    @Volatile var pexEnabled: Boolean = true
}

class TorrentSession(private val http: OkHttpClient, private val destRoot: File) {
    private val cancelled = AtomicBoolean(false)
    private val peerId = ByteArray(20).also { id ->
        "-ES0034-".toByteArray().copyInto(id)
        Random.nextBytes(id, 8, 20)
    }
    fun cancel() { cancelled.set(true) }

    // Marqueur de reprise du dossier courant, écrit dès la première
    // pièce validée (voir TorrentLogic.writeResumeMarker).
    @Volatile private var resumeDir: File? = null
    @Volatile private var resumeInfoHash: ByteArray? = null
    private val resumeMarked = AtomicBoolean(false)

    private fun markResumable() {
        val dir = resumeDir ?: return
        val hash = resumeInfoHash ?: return
        if (resumeMarked.compareAndSet(false, true)) writeResumeMarker(dir, hash)
    }

    suspend fun run(
        meta: TorrentMeta,
        allowMobile: Boolean,
        onWifi: Boolean,
        preferredFileIndex: Int? = null,
        isNetworkAllowed: () -> Boolean = { allowMobile || onWifi },
        enableProtocolEncryption: Boolean = true,
        enableUtp: Boolean = true,
        // Null (defaut) = suivre le reglage utilisateur publie dans
        // TorrentPeerDiscovery ; un appelant peut toujours forcer.
        enableDht: Boolean? = null,
        enablePex: Boolean? = null,
        onProgress: (TorrentProgress) -> Unit,
    ) {
        val dhtOn = enableDht ?: TorrentPeerDiscovery.dhtEnabled
        val pexOn = enablePex ?: TorrentPeerDiscovery.pexEnabled
        if (!allowMobile && !onWifi || !isNetworkAllowed()) {
            onProgress(TorrentProgress(meta.name, error = "Hors Wi-Fi : le torrent est resté en pause pour limiter les données."))
            return
        }
        if (meta.totalLength > 512L * 1024 * 1024 * 1024) {
            onProgress(TorrentProgress(meta.name, error = "Torrent trop volumineux pour cette protection disque (512 Go)."))
            return
        }
        // Dossier par empreinte : deux torrents de même nom ne se
        // détruisent plus mutuellement (voir torrentDirFor).
        val dir = torrentDirFor(destRoot, meta).apply { mkdirs() }
        resumeDir = dir
        resumeInfoHash = meta.infoHash
        // Espace requis net de ce qui est déjà alloué par une reprise :
        // l'ancien contrôle exigeait la taille complète en plus des
        // données déjà présentes et refusait des reprises légitimes.
        val alreadyAllocated = meta.files.sumOf { torrentFile ->
            val existing = torrentFile.path.fold(dir) { parent, part -> File(parent, safeTorrentName(part)) }
            if (existing.isFile) minOf(existing.length(), torrentFile.length) else 0L
        }
        val stillNeeded = (meta.totalLength - alreadyAllocated).coerceAtLeast(0) + 32L * 1024 * 1024
        if (destRoot.usableSpace in 1 until stillNeeded) {
            onProgress(TorrentProgress(meta.name, error = "Espace insuffisant pour terminer ce torrent (plus 32 Mo de marge)."))
            return
        }
        val warnings = suspiciousFiles(meta).toMutableList()
        onProgress(TorrentProgress(meta.name, "Préparation", 0, meta.totalLength, warnings = warnings))
        val files = openFiles(dir, meta)
        var keep = false
        try {
            // §reprise d'abord : ce qui est déjà valide sur le disque est
            // recensé AVANT tout web-seed. Avant, un web-seed réécrivait
            // le fichier depuis zéro (et le tronquait en cas d'échec),
            // détruisant une reprise pourtant valide.
            val picker = PiecePicker(meta.pieceCount)
            val resumed = resumeFromDisk(meta, files, picker, onProgress, warnings)
            if (picker.complete()) {
                keep = true
                finish(meta, dir, files, warnings, preferredFileIndex, onProgress)
                return
            }
            if (resumed == 0L && tryWebSeeds(meta, files, isNetworkAllowed, onProgress)) {
                keep = true
                finish(meta, dir, files, warnings, preferredFileIndex, onProgress)
                return
            }
            val discovery = discoverPeers(meta, dhtOn, meta.totalLength - resumed, onProgress)
            warnings += discovery.warnings
            val peers = discovery.peers
            if (peers.isEmpty()) {
                onProgress(
                    TorrentProgress(
                        meta.name,
                        doneBytes = resumed,
                        totalBytes = meta.totalLength,
                        error = buildString {
                            append("Aucun pair trouvé. Les trackers de ce torrent n'ont rien renvoyé")
                            append(if (meta.webSeeds.isEmpty()) "." else ", et aucun web seed n'a été vérifié.")
                            if (resumed > 0) {
                                append(" Les ${resumed / (1024 * 1024)} Mo déjà validés sont conservés : relance plus tard pour reprendre.")
                            }
                        },
                        warnings = warnings,
                    ),
                )
                return
            }
            val complete = downloadPieces(
                meta = meta,
                files = files,
                picker = picker,
                resumedBytes = resumed,
                initialPeers = peers,
                isNetworkAllowed = isNetworkAllowed,
                enableProtocolEncryption = enableProtocolEncryption,
                enableUtp = enableUtp,
                enablePex = pexOn,
                onProgress = onProgress,
            )
            val doneNow = pickerDoneBytes(meta, picker)
            if (cancelled.get()) {
                onProgress(TorrentProgress(meta.name, "Arrêté — données conservées, relance pour reprendre", doneNow, meta.totalLength, warnings = warnings))
                return
            }
            if (!isNetworkAllowed()) {
                onProgress(TorrentProgress(meta.name, doneBytes = doneNow, totalBytes = meta.totalLength, error = "Hors Wi-Fi : le torrent a été mis en pause. Les données validées sont conservées.", warnings = warnings))
                return
            }
            if (!complete) {
                // Message corrigé : les données partielles SONT conservées
                // (l'ancien texte affirmait le contraire).
                onProgress(TorrentProgress(meta.name, doneBytes = doneNow, totalBytes = meta.totalLength, error = "Téléchargement incomplet : des pairs ont refusé la connexion, ou des pièces ne correspondaient pas au torrent. Les ${doneNow / (1024 * 1024)} Mo validés sont conservés : relance pour reprendre.", warnings = warnings))
                return
            }
            keep = true
            finish(meta, dir, files, warnings, preferredFileIndex, onProgress)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            if (!cancelled.get()) onProgress(TorrentProgress(meta.name, error = DiagnosticRedactor.redactMessage(e.message).ifBlank { "Torrent interrompu" }))
        } finally {
            files.forEach { runCatching { it.second.close() } }
            // §perte-de-donnees : on n'efface PLUS a l'interruption.
            //
            // L'ancien code appelait dir.deleteRecursively des que le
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
        runCatching { File(dir, RESUME_MARKER_NAME).delete() }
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
            // Pas de troncature : les pièces complètes déjà reçues du
            // web-seed seront validées en SHA-1 par la reprise/pairs.
            // L'ancien setLength(0) jetait tout, y compris du valide.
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
                markResumable()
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

    private data class Discovery(val peers: List<InetSocketAddress>, val warnings: List<String>)

    private suspend fun discoverPeers(
        meta: TorrentMeta,
        enableDht: Boolean,
        leftBytes: Long,
        onProgress: (TorrentProgress) -> Unit,
    ): Discovery = withContext(Dispatchers.IO) {
        val found = linkedSetOf<InetSocketAddress>()
        val failures = mutableListOf<String>()
        // Bornes : nombre de trackers et échéance globale. Avant, un
        // torrent déclarant 200 trackers morts bloquait la découverte
        // des minutes, échecs avalés en silence.
        val trackers = meta.trackers.take(TorrentLimits.MAX_TRACKERS)
        val deadline = System.currentTimeMillis() + TorrentLimits.DISCOVER_DEADLINE_MS
        for (tracker in trackers) {
            if (cancelled.get() || found.size >= 80) break
            if (System.currentTimeMillis() > deadline) {
                failures += "délai de découverte dépassé"
                break
            }
            onProgress(TorrentProgress(meta.name, "Annonce aux trackers du fichier", peers = found.size, totalBytes = meta.totalLength))
            runCatching { announce(tracker, meta, leftBytes) }
                .onSuccess { found += it }
                .onFailure { err ->
                    val host = runCatching { java.net.URI(tracker).host }.getOrNull() ?: "tracker"
                    failures += "$host : ${DiagnosticRedactor.redactMessage(err.message ?: err.javaClass.simpleName, 100)}"
                }
        }
        // DHT desactive par l'utilisateur : aucune requete vers les noeuds
        // d'amorcage, seuls les trackers du torrent sont annonces.
        if (enableDht && found.size < 8 && !cancelled.get()) {
            runCatching { dhtPeers(meta.infoHash) }
                .onSuccess { found += it }
                .onFailure { failures += "DHT : ${DiagnosticRedactor.redactMessage(it.message ?: it.javaClass.simpleName, 100)}" }
        }
        val warnings = if (failures.isEmpty()) emptyList() else listOf(
            "${failures.size} source(s) de pairs sans réponse — ${failures.take(3).joinToString(" ; ")}",
        )
        Discovery(found.take(80), warnings)
    }

    private fun announce(tracker: String, meta: TorrentMeta, leftBytes: Long): List<InetSocketAddress> = when {
        tracker.startsWith("udp://") -> udpAnnounce(tracker, meta, leftBytes)
        tracker.startsWith("http://") || tracker.startsWith("https://") -> httpAnnounce(tracker, meta, leftBytes)
        else -> emptyList()
    }

    private fun httpAnnounce(tracker: String, meta: TorrentMeta, leftBytes: Long): List<InetSocketAddress> {
        // Requête existante préservée (passkey des trackers privés) et
        // left = restant réel après reprise, pas la taille totale.
        val url = trackerAnnounceUrl(tracker, meta.infoHash, peerId, leftBytes)
        val request = Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()
        val bytes = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.readBoundedBytes(TorrentLimits.TRACKER_BODY_MAX_BYTES)
                ?: error("réponse vide")
        }
        val (root, _) = bdecode(bytes)
        val dict = root as? BValue.Dict ?: error("réponse tracker illisible")
        (dict.get("failure reason") as? BValue.Bytes)?.text?.takeIf { it.isNotBlank() }?.let {
            error("refus du tracker : ${DiagnosticRedactor.redactMessage(it, 120)}")
        }
        return peersOf(dict.get("peers"))
    }

    private fun udpAnnounce(tracker: String, meta: TorrentMeta, leftBytes: Long): List<InetSocketAddress> {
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
            if (reply.length < 16) error("réponse UDP tronquée")
            val connected = ByteBuffer.wrap(reply.data, 0, reply.length)
            if (connected.int != 0 || connected.int != tx) error("réponse UDP inattendue")
            val connectionId = ByteBuffer.wrap(reply.data, 0, reply.length).getLong(8)
            val announce = ByteBuffer.allocate(98)
            announce.putLong(connectionId).putInt(1).putInt(tx)
            announce.put(meta.infoHash).put(peerId)
            announce.putLong(0).putLong(leftBytes.coerceAtLeast(0)).putLong(0)
            announce.putInt(2).putInt(0).putInt(Random.nextInt()).putInt(-1).putShort(6881)
            val packet = announce.array()
            socket.send(DatagramPacket(packet, packet.size, address, port))
            val peers = DatagramPacket(ByteArray(20 + 6 * 40), 20 + 6 * 40)
            socket.receive(peers)
            if (peers.length < 20) error("réponse UDP tronquée")
            val view = ByteBuffer.wrap(peers.data, 0, peers.length)
            if (view.int != 1 || view.int != tx) error("réponse UDP inattendue")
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
            if (isUsablePeerAddress(ip, port)) InetSocketAddress(ip, port) else null
        }
        else -> emptyList()
    }

    private suspend fun downloadPieces(
        meta: TorrentMeta,
        files: List<Pair<File, RandomAccessFile>>,
        picker: PiecePicker,
        resumedBytes: Long,
        initialPeers: List<InetSocketAddress>,
        isNetworkAllowed: () -> Boolean,
        enableProtocolEncryption: Boolean,
        enableUtp: Boolean,
        enablePex: Boolean,
        onProgress: (TorrentProgress) -> Unit,
    ): Boolean = coroutineScope {
        // La reprise a déjà été recensée dans run (avant tout web-seed).
        val done = java.util.concurrent.atomic.AtomicLong(resumedBytes)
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
        if (size <= 0) return null
        val assembler = BlockAssembler(size)
        var requested = 0
        while (requested < size) {
            val length = minOf(16 * 1024, size - requested)
            output.write(message(6, ByteBuffer.allocate(12).putInt(index).putInt(requested).putInt(length).array()))
            requested += length
        }
        output.flush()
        // Bornes : un pair qui goutte des keep-alive/extended sans jamais
        // livrer la pièce bloquait un worker indéfiniment (le timeout
        // socket ne couvre que l'inactivité). Échéance + plafond de messages.
        val deadline = System.currentTimeMillis() + TorrentLimits.PIECE_DEADLINE_MS
        var messages = 0
        val maxMessages = (size / (16 * 1024) + 2) * 4 + 64
        while (!assembler.complete) {
            if (cancelled.get() || System.currentTimeMillis() > deadline) return null
            if (++messages > maxMessages) return null
            val msg = readMessage(input) ?: return null
            if (msg.first == 0) return null
            if (msg.first == PexExtension.MSG_EXTENDED) {
                onExtended(msg.second)
                continue
            }
            if (msg.first == -1) continue // keep-alive
            if (msg.first != 7 || msg.second.size < 8) continue
            val view = ByteBuffer.wrap(msg.second)
            val piece = view.int
            val begin = view.int
            if (piece != index) continue
            val data = msg.second.copyOfRange(8, msg.second.size)
            // Fragment invalide/recouvrant : ignoré sans compter de faux
            // octets (voir BlockAssembler).
            assembler.accept(begin, data)
        }
        if (!sha1(assembler.buffer, size).contentEquals(meta.pieceHash(index))) return null
        return assembler.buffer
    }

    /**
     * Lit une piece deja presente sur le disque.
     *
     * Exactement symetrique de [writePiece]: meme parcours de la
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
        onProgress: (TorrentProgress) -> Unit,
        warnings: List<String>,
    ): Long {
        var bytes = 0L
        var lastReport = 0L
        for (index in 0 until meta.pieceCount) {
            if (cancelled.get()) break
            val buffer = runCatching { readPiece(meta, files, index) }.getOrNull() ?: continue
            if (!sha1(buffer, buffer.size).contentEquals(meta.pieceHash(index))) continue
            picker.done(index)
            bytes += buffer.size
            // Vérifier plusieurs Gio en SHA-1 prend du temps : le dire,
            // au lieu d'un écran figé sur « Préparation ».
            if (bytes - lastReport >= 64L * 1024 * 1024) {
                lastReport = bytes
                onProgress(
                    TorrentProgress(
                        meta.name,
                        "Vérification de la reprise : ${bytes / (1024 * 1024)} Mo déjà valides",
                        bytes,
                        meta.totalLength,
                        warnings = warnings,
                    ),
                )
            }
        }
        if (bytes > 0) {
            markResumable()
            onProgress(
                TorrentProgress(
                    meta.name,
                    "Reprise : ${bytes / (1024 * 1024)} Mo déjà valides",
                    bytes,
                    meta.totalLength,
                    warnings = warnings,
                ),
            )
        }
        return bytes
    }

    private fun pickerDoneBytes(meta: TorrentMeta, picker: PiecePicker): Long {
        var bytes = 0L
        for (index in 0 until meta.pieceCount) {
            if (picker.isDone(index)) bytes += meta.pieceSize(index)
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
        markResumable()
    }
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
                    if (isUsablePeerAddress(ip, port)) nodes += InetSocketAddress(ip, port)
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
