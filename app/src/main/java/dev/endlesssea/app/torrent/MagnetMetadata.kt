package dev.endlesssea.app.torrent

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
    magnet.trackers.forEach { tracker ->
        peers += runCatching { magnetPeers(http, tracker, magnet.infoHash) }.getOrDefault(emptyList())
    }
    if (peers.size < 8) peers += runCatching { dhtPeersFor(magnet.infoHash) }.getOrDefault(emptyList())
    if (peers.isEmpty()) error("Aucun pair pour ce magnet. Importe le fichier .torrent si tu l'as.")
    onProgress(TorrentProgress(magnet.name, "Métadonnées auprès des pairs", peers = peers.size))
    val raw = peers.take(12).firstNotNullOfOrNull { peer -> runCatching { metadataFromPeer(peer, magnet.infoHash) }.getOrNull() }
        ?: error("Les pairs n'ont pas envoyé les métadonnées. Importe le fichier .torrent.")
    val wrapped = "d4:info".toByteArray() + "${raw.size}:".toByteArray() + raw + "e".toByteArray()
    val parsed = parseTorrent(wrapped)
    if (!parsed.infoHash.contentEquals(magnet.infoHash)) error("Les métadonnées reçues ne correspondent pas au magnet. Rien n'a été téléchargé.")
    parsed.copy(trackers = (parsed.trackers + magnet.trackers).distinct(), name = if (magnet.name == "magnet") parsed.name else magnet.name)
}

private fun magnetPeers(http: OkHttpClient, tracker: String, infoHash: ByteArray): List<InetSocketAddress> {
    if (!tracker.startsWith("http")) return emptyList()
    val peer = Random.nextBytes(20).also { "-ES0034-".toByteArray().copyInto(it) }
    val url = tracker.substringBefore('?') + "?info_hash=${percentEncode(infoHash)}&peer_id=${percentEncode(peer)}&port=6881&uploaded=0&downloaded=0&left=1&compact=1&event=started"
    val bytes = http.newCall(Request.Builder().url(url).header("User-Agent", "EndlessSea/2.0").build()).execute().use { response ->
        if (!response.isSuccessful) return emptyList()
        response.body?.bytes() ?: return emptyList()
    }
    val peers = (bdecode(bytes).first as? BValue.Dict)?.get("peers") ?: return emptyList()
    return when (peers) {
        is BValue.Bytes -> compact(peers.value)
        is BValue.List -> peers.value.flatMap { item -> (item as? BValue.Bytes)?.let { compact(it.value) }.orEmpty() }
        else -> emptyList()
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
        repeat(40) {
            val msg = readMsg(input) ?: return@repeat
            if (msg.first != 20 || msg.second.isEmpty()) return@repeat
            val extId = msg.second[0].toInt() and 0xFF
            val payload = msg.second.copyOfRange(1, msg.second.size)
            if (extId == 0) {
                val dict = bdecode(payload).first as? BValue.Dict ?: return@repeat
                theirId = ((dict.get("m") as? BValue.Dict)?.get("ut_metadata") as? BValue.Int)?.value?.toInt() ?: return@repeat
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
                val dict = header as? BValue.Dict ?: return@repeat
                if ((dict.get("msg_type") as? BValue.Int)?.value != 1L) return@repeat
                val index = (dict.get("piece") as? BValue.Int)?.value?.toInt() ?: return@repeat
                pieces[index] = payload.copyOfRange(consumed, payload.size)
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

private fun compact(bytes: ByteArray): List<InetSocketAddress> = buildList {
    var offset = 0
    while (offset + 6 <= bytes.size) {
        val ip = bytes.copyOfRange(offset, offset + 4).joinToString(".") { (it.toInt() and 0xFF).toString() }
        val port = ((bytes[offset + 4].toInt() and 0xFF) shl 8) or (bytes[offset + 5].toInt() and 0xFF)
        if (port in 1..65535 && !ip.startsWith("127.")) add(InetSocketAddress(ip, port))
        offset += 6
    }
}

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

internal fun dhtPeersFor(infoHash: ByteArray): List<InetSocketAddress> = kotlinx.coroutines.runBlocking { dhtGet(infoHash) }

private suspend fun dhtGet(infoHash: ByteArray): List<InetSocketAddress> = withContext(Dispatchers.IO) {
    // Reuse the session DHT by a tiny local query. Kept separate so magnet resolution does not need a meta object.
    val socket = java.net.DatagramSocket()
    socket.soTimeout = 1_200
    val peers = linkedSetOf<InetSocketAddress>()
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
            values?.value?.forEach { item -> if (item is BValue.Bytes) peers += compact(item.value) }
        }
    }
    socket.close()
    peers.toList()
}
