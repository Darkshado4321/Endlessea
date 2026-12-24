package dev.endlesssea.app.torrent

import dev.endlesssea.core.net.readBoundedBytes
import dev.endlesssea.core.diag.DiagnosticRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import kotlin.random.Random

/** Resolves a user-supplied magnet into torrent metadata. No catalog and no extra tracker is added. */
suspend fun resolveMagnet(http: OkHttpClient, magnetUri: String, onProgress: (TorrentProgress) -> Unit): TorrentMeta = withContext(Dispatchers.IO) {
    val magnet = parseMagnet(magnetUri)
    onProgress(TorrentProgress(magnet.name, "Annonce du magnet"))
    val peers = linkedSetOf<InetSocketAddress>()
    val failures = mutableListOf<String>()
    val deadline = System.currentTimeMillis() + TorrentLimits.DISCOVER_DEADLINE_MS
    for (tracker in magnet.trackers.take(TorrentLimits.MAX_TRACKERS)) {
        if (peers.size >= 80 || System.currentTimeMillis() > deadline) break
        runCatching { magnetPeers(http, tracker, magnet.infoHash) }
            .onSuccess { peers += it }
            .onFailure { err ->
                val host = runCatching { java.net.URI(tracker).host }.getOrNull() ?: "tracker"
                failures += "$host : ${DiagnosticRedactor.redactMessage(err.message ?: err.javaClass.simpleName, 100)}"
            }
    }
    // Le réglage DHT de l'utilisateur vaut aussi pour les magnets :
    // avant, la DHT était interrogée même désactivée dans les réglages.
    if (TorrentPeerDiscovery.dhtEnabled && peers.size < 8) {
        runCatching { dhtGet(magnet.infoHash) }
            .onSuccess { peers += it }
            .onFailure { failures += "DHT : ${DiagnosticRedactor.redactMessage(it.message ?: it.javaClass.simpleName, 100)}" }
    }
    if (peers.isEmpty()) {
        val detail = if (failures.isEmpty()) "" else " (${failures.take(3).joinToString(" ; ")})"
        error("Aucun pair pour ce magnet$detail. Importe le fichier .torrent si tu l'as.")
    }
    onProgress(TorrentProgress(magnet.name, "Métadonnées auprès des pairs", peers = peers.size))
    val raw = peers.take(12).firstNotNullOfOrNull { peer -> runCatching { metadataFromPeer(peer, magnet.infoHash) }.getOrNull() }
        ?: error("Les pairs n'ont pas envoyé les métadonnées. Importe le fichier .torrent.")
    val wrapped = "d4:info".toByteArray() + "${raw.size}:".toByteArray() + raw + "e".toByteArray()
    val parsed = parseTorrent(wrapped)
    if (!parsed.infoHash.contentEquals(magnet.infoHash)) error("Les métadonnées reçues ne correspondent pas au magnet. Rien n'a été téléchargé.")
    parsed.copy(trackers = (parsed.trackers + magnet.trackers).distinct(), name = if (magnet.name == "magnet") parsed.name else magnet.name)
}

private fun magnetPeers(http: OkHttpClient, tracker: String, infoHash: ByteArray): List<InetSocketAddress> {
    val peer = Random.nextBytes(20).also { "-ES0034-".toByteArray().copyInto(it) }
    return when {
        tracker.startsWith("http://") || tracker.startsWith("https://") -> {
            // Requête existante préservée (passkey), corps borné.
            val url = trackerAnnounceUrl(tracker, infoHash, peer, leftBytes = 1)
            val bytes = http.newCall(Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                response.body?.readBoundedBytes(TorrentLimits.TRACKER_BODY_MAX_BYTES) ?: error("réponse vide")
            }
            val dict = bdecode(bytes).first as? BValue.Dict ?: error("réponse tracker illisible")
            (dict.get("failure reason") as? BValue.Bytes)?.text?.takeIf { it.isNotBlank() }?.let {
                error("refus du tracker : ${DiagnosticRedactor.redactMessage(it, 120)}")
            }
            when (val peers = dict.get("peers")) {
                is BValue.Bytes -> compactPeers(peers.value)
                is BValue.List -> peers.value.flatMap { item ->
                    when (item) {
                        is BValue.Bytes -> compactPeers(item.value)
                        is BValue.Dict -> {
                            val ip = (item.get("ip") as? BValue.Bytes)?.text
                            val port = (item.get("port") as? BValue.Int)?.value?.toInt()
                            if (ip != null && port != null && isUsablePeerAddress(ip, port)) {
                                listOf(InetSocketAddress(ip, port))
                            } else emptyList()
                        }
                        else -> emptyList()
                    }
                }
                else -> emptyList()
            }
        }
        // Les trackers UDP des magnets étaient ignorés en silence :
        // un magnet à trackers UDP seuls donnait « aucun pair ».
        tracker.startsWith("udp://") -> udpMagnetPeers(tracker, infoHash, peer)
        else -> emptyList()
    }
}

private fun udpMagnetPeers(tracker: String, infoHash: ByteArray, peerId: ByteArray): List<InetSocketAddress> {
    val uri = java.net.URI(tracker)
    val host = uri.host ?: error("tracker UDP illisible")
    val port = if (uri.port > 0) uri.port else 80
    java.net.DatagramSocket().use { socket ->
        socket.soTimeout = 8_000
        val address = java.net.InetAddress.getByName(host)
        val tx = Random.nextInt()
        val connect = ByteBuffer.allocate(16).putLong(0x41727101980L).putInt(0).putInt(tx).array()
        socket.send(java.net.DatagramPacket(connect, connect.size, address, port))
        val reply = java.net.DatagramPacket(ByteArray(16), 16)
        socket.receive(reply)
        if (reply.length < 16) error("réponse UDP tronquée")
        val connected = ByteBuffer.wrap(reply.data, 0, reply.length)
        if (connected.int != 0 || connected.int != tx) error("réponse UDP inattendue")
        val connectionId = ByteBuffer.wrap(reply.data, 0, reply.length).getLong(8)
        val announce = ByteBuffer.allocate(98)
        announce.putLong(connectionId).putInt(1).putInt(tx)
        announce.put(infoHash).put(peerId)
        announce.putLong(0).putLong(1).putLong(0)
        announce.putInt(2).putInt(0).putInt(Random.nextInt()).putInt(-1).putShort(6881)
        val packet = announce.array()
        socket.send(java.net.DatagramPacket(packet, packet.size, address, port))
        val peersPacket = java.net.DatagramPacket(ByteArray(20 + 6 * 40), 20 + 6 * 40)
        socket.receive(peersPacket)
        if (peersPacket.length < 20) error("réponse UDP tronquée")
        val view = ByteBuffer.wrap(peersPacket.data, 0, peersPacket.length)
        if (view.int != 1 || view.int != tx) error("réponse UDP inattendue")
        return compactPeers(peersPacket.data.copyOfRange(20, peersPacket.length))
    }
}

private fun metadataFromPeer(peer: InetSocketAddress, infoHash: ByteArray): ByteArray {
    Socket().use { socket ->
        socket.connect(peer, 8_000)
        socket.soTimeout = 12_000
        val input = socket.getInputStream()
        val output = socket.getOutputStream()
        val handshake = ByteArray(68)
        handshake[0] = 19
        "BitTorrent protocol".toByteArray().copyInto(handshake, 1)
        handshake[25] = 0x10
        infoHash.copyInto(handshake, 28)
        Random.nextBytes(20).also { "-ES0034-".toByteArray().copyInto(it) }.copyInto(handshake, 48)
        output.write(handshake)
        val ext = bencode(BValue.Dict(listOf(
            "m".toByteArray() to BValue.Dict(listOf("ut_metadata".toByteArray() to BValue.Int(1))),
        )))
        output.write(extended(0, ext))
        output.flush()
        val remote = ByteArray(68)
        readAll(input, remote)
        if (!remote.copyOfRange(28, 48).contentEquals(infoHash)) error("pair inattendu")
        var theirId = 0
        var size = 0
        val pieces = linkedMapOf<Int, ByteArray>()
        // Plafond proportionnel à la taille annoncée : l'ancien repeat(40)
        // rendait impossibles les métadonnées de plus de ~640 Kio
        // (40 pièces de 16 Kio), pourtant admises jusqu'à 2 Mio.
        var messages = 0
        while (messages < 512) {
            messages++
            val msg = readMsg(input) ?: continue
            if (msg.first != 20 || msg.second.isEmpty()) continue
            val extId = msg.second[0].toInt() and 0xFF
            val payload = msg.second.copyOfRange(1, msg.second.size)
            if (extId == 0) {
                val dict = bdecode(payload).first as? BValue.Dict ?: continue
                theirId = ((dict.get("m") as? BValue.Dict)?.get("ut_metadata") as? BValue.Int)?.value?.toInt() ?: continue
                size = (dict.get("metadata_size") as? BValue.Int)?.value?.toInt() ?: 0
                if (size <= 0 || size > 2 * 1024 * 1024) error("métadonnées trop volumineuses")
                val count = (size + 16383) / 16384
                for (index in 0 until count) {
                    val req = bencode(BValue.Dict(listOf("msg_type".toByteArray() to BValue.Int(0), "piece".toByteArray() to BValue.Int(index.toLong()))))
                    output.write(extended(theirId, req))
                }
                output.flush()
            } else if (size > 0) {
                val (header, consumed) = bdecodeWithLength(payload)
                val dict = header as? BValue.Dict ?: continue
                if ((dict.get("msg_type") as? BValue.Int)?.value != 1L) continue
                val index = (dict.get("piece") as? BValue.Int)?.value?.toInt() ?: continue
                val count = (size + 16383) / 16384
                if (index !in 0 until count) continue
                val data = payload.copyOfRange(consumed, payload.size)
                val expected = minOf(16384, size - index * 16384)
                if (data.size != expected) continue
                pieces[index] = data
                if (pieces.size * 16384 >= size) return assemble(pieces, size)
            }
        }
        if (pieces.isEmpty() || size == 0) error("métadonnées absentes")
        return assemble(pieces, size)
    }
}

private fun assemble(pieces: Map<Int, ByteArray>, size: Int): ByteArray {
    val out = ByteArrayOutputStream(size)
    val count = (size + 16383) / 16384
    for (index in 0 until count) out.write(pieces[index] ?: error("pièce de métadonnées manquante"))
    return out.toByteArray().copyOf(size)
}

private fun extended(id: Int, payload: ByteArray): ByteArray {
    val out = ByteBuffer.allocate(6 + payload.size)
    out.putInt(2 + payload.size).put(20).put(id.toByte()).put(payload)
    return out.array()
}

private fun readAll(input: java.io.InputStream, buffer: ByteArray) {
    var offset = 0
    while (offset < buffer.size) {
        val count = input.read(buffer, offset, buffer.size - offset)
        if (count < 0) error("pair déconnecté")
        offset += count
    }
}

private fun readMsg(input: java.io.InputStream): Pair<Int, ByteArray>? = runCatching {
    val header = ByteArray(4)
    readAll(input, header)
    val length = ByteBuffer.wrap(header).int
    if (length <= 0 || length > 256 * 1024) return null
    val body = ByteArray(length)
    readAll(input, body)
    (body[0].toInt() and 0xFF) to body.copyOfRange(1, body.size)
}.getOrNull()

private fun bdecodeWithLength(bytes: ByteArray): Pair<BValue, Int> {
    val decoder = Bencode(bytes)
    val value = decoder.parse(null)
    val consumed = bytes.size - leftover(bytes, value)
    return value to consumed.coerceIn(0, bytes.size)
}

private fun leftover(bytes: ByteArray, value: BValue): Int {
    val encoded = bencode(value)
    return (bytes.size - encoded.size).coerceAtLeast(0)
}

private suspend fun dhtGet(infoHash: ByteArray): List<InetSocketAddress> = withContext(Dispatchers.IO) {
    // Reuse the session DHT by a tiny local query. Kept separate so magnet resolution does not need a meta object.
    val socket = java.net.DatagramSocket()
    socket.soTimeout = 1_200
    val peers = linkedSetOf<InetSocketAddress>()
    try {
    val nodeId = Random.nextBytes(20)
    listOf("router.bittorrent.com" to 6881, "dht.transmissionbt.com" to 6881).forEach { (host, port) ->
        runCatching {
            val query = bencode(BValue.Dict(listOf(
                "a".toByteArray() to BValue.Dict(listOf("id".toByteArray() to BValue.Bytes(nodeId), "info_hash".toByteArray() to BValue.Bytes(infoHash))),
                "q".toByteArray() to BValue.Bytes("get_peers".toByteArray()),
                "t".toByteArray() to BValue.Bytes(byteArrayOf(7, 7)),
                "y".toByteArray() to BValue.Bytes("q".toByteArray()),
            )))
            val address = java.net.InetAddress.getByName(host)
            socket.send(java.net.DatagramPacket(query, query.size, address, port))
            val packet = java.net.DatagramPacket(ByteArray(1500), 1500)
            socket.receive(packet)
            val reply = (bdecode(packet.data.copyOf(packet.length)).first as? BValue.Dict)?.get("r") as? BValue.Dict
            val values = reply?.get("values") as? BValue.List
            values?.value?.forEach { item -> if (item is BValue.Bytes) peers += compactPeers(item.value) }
        }
    }
    } finally {
        socket.close()
    }
    peers.take(40)
}
