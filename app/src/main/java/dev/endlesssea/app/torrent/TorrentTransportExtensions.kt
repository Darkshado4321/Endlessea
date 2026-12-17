package dev.endlesssea.app.torrent

import dev.endlesssea.core.diag.EsLog
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * RC4 stream cipher (BEP-7 / MSE-PE compatible, avec discard des 1024 premiers octets).
 */
class Rc4Cipher(key: ByteArray) {
    private val s = IntArray(256) { it }
    private var i = 0
    private var j = 0

    init {
        require(key.isNotEmpty()) { "Cle RC4 vide" }
        var k = 0
        for (idx in 0 until 256) {
            k = (k + s[idx] + (key[idx % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[idx]
            s[idx] = s[k]
            s[k] = tmp
        }
    }

    fun skip(count: Int) {
        repeat(count) { nextByte() }
    }

    fun nextByte(): Int {
        i = (i + 1) and 0xFF
        j = (j + s[i]) and 0xFF
        val tmp = s[i]
        s[i] = s[j]
        s[j] = tmp
        return s[(s[i] + s[j]) and 0xFF]
    }

    fun process(input: ByteArray, offset: Int = 0, length: Int = input.size - offset): ByteArray {
        val out = ByteArray(length)
        for (idx in 0 until length) {
            out[idx] = ((input[offset + idx].toInt() and 0xFF) xor nextByte()).toByte()
        }
        return out
    }
}

/**
 * Message Stream Encryption / Protocol Encryption (BEP-7 / Azureus MSE-PE).
 * Chiffre l'échange BitTorrent via Diffie-Hellman 768 bits + RC4-drop1024 pour éviter le bridage DPI.
 */
object MseProtocolEncryption {
    private val DH_PRIME = BigInteger(
        "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD1" +
            "29024E088A67CC74020BBEA63B139B22514A08798E3404DD" +
            "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245" +
            "E485B576625E7EC6F44C42E9A63A3620FFFFFFFFFFFFFFFF",
        16,
    )
    private val DH_GENERATOR = BigInteger.valueOf(2L)
    private val VC = ByteArray(8)
    private const val CRYPTO_PLAINTEXT = 0x01
    private const val CRYPTO_RC4 = 0x02

    data class EncryptedStreams(
        val input: InputStream,
        val output: OutputStream,
        val encrypted: Boolean,
    )

    fun deriveKeystreams(sharedSecret: ByteArray, infoHash: ByteArray, initiator: Boolean = true): Pair<Rc4Cipher, Rc4Cipher> {
        val keyA = sha1("keyA".toByteArray(Charsets.US_ASCII) + sharedSecret + infoHash)
        val keyB = sha1("keyB".toByteArray(Charsets.US_ASCII) + sharedSecret + infoHash)
        val rc4Out = Rc4Cipher(if (initiator) keyA else keyB).apply { skip(1024) }
        val rc4In = Rc4Cipher(if (initiator) keyB else keyA).apply { skip(1024) }
        return rc4Out to rc4In
    }

    fun computeReq1Hash(sharedSecret: ByteArray): ByteArray =
        sha1("req1".toByteArray(Charsets.US_ASCII) + sharedSecret)

    fun computeReq2XorReq3(infoHash: ByteArray, sharedSecret: ByteArray): ByteArray {
        val req2 = sha1("req2".toByteArray(Charsets.US_ASCII) + infoHash)
        val req3 = sha1("req3".toByteArray(Charsets.US_ASCII) + sharedSecret)
        return ByteArray(20) { idx -> (req2[idx].toInt() xor req3[idx].toInt()).toByte() }
    }

    fun bigIntToFixed96(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(96)
        when {
            raw.size == 96 -> raw.copyInto(out)
            raw.size > 96 -> raw.copyOfRange(raw.size - 96, raw.size).copyInto(out)
            else -> raw.copyInto(out, 96 - raw.size)
        }
        return out
    }

    /**
     * Tente une négociation MSE/PE côté initiateur sur la socket déjà connectée.
     * En cas de refus ou format non MSE, l'appelant peut ouvrir une connexion TCP standard.
     */
    fun negotiateInitiator(
        socket: Socket,
        infoHash: ByteArray,
    ): EncryptedStreams? = runCatching {
        val rawIn = socket.getInputStream()
        val rawOut = socket.getOutputStream()
        val rng = SecureRandom()
        val privBytes = ByteArray(20).also(rng::nextBytes)
        val xa = BigInteger(1, privBytes)
        val ya = DH_GENERATOR.modPow(xa, DH_PRIME)
        val padA = ByteArray(rng.nextInt(48)).also(rng::nextBytes)
        rawOut.write(bigIntToFixed96(ya) + padA)
        rawOut.flush()

        val ybBytes = ByteArray(96)
        readFullyExact(rawIn, ybBytes)
        val yb = BigInteger(1, ybBytes)
        val sharedSecret = bigIntToFixed96(yb.modPow(xa, DH_PRIME))

        val (encOut, encIn) = deriveKeystreams(sharedSecret, infoHash, initiator = true)
        val req1 = computeReq1Hash(sharedSecret)
        val req2Xor3 = computeReq2XorReq3(infoHash, sharedSecret)

        val padC = ByteArray(rng.nextInt(32)).also(rng::nextBytes)
        val header = ByteBuffer.allocate(8 + 4 + 2 + padC.size + 2)
            .put(VC)
            .putInt(CRYPTO_RC4 or CRYPTO_PLAINTEXT)
            .putShort(padC.size.toShort())
            .put(padC)
            .putShort(0) // len(IA) = 0
            .array()

        rawOut.write(req1)
        rawOut.write(req2Xor3)
        rawOut.write(encOut.process(header))
        rawOut.flush()

        // Rechercher VC chiffré dans le flux entrant (le pair peut envoyer PadB en clair avant VC)
        val targetVc = encIn.process(VC)
        val syncBuffer = ByteArray(512 + 8)
        var matched = 0
        var scanned = 0
        while (matched < targetVc.size && scanned < syncBuffer.size) {
            val b = rawIn.read()
            if (b < 0) return@runCatching null
            scanned++
            val byteVal = b.toByte()
            if (byteVal == targetVc[matched]) {
                matched++
            } else {
                matched = if (byteVal == targetVc[0]) 1 else 0
            }
        }
        if (matched < targetVc.size) return@runCatching null

        val metaBuf = ByteArray(6)
        readFullyExact(rawIn, metaBuf)
        val decryptedMeta = ByteBuffer.wrap(encIn.process(metaBuf))
        val selectedCrypto = decryptedMeta.int
        val padDLength = decryptedMeta.short.toInt() and 0xFFFF
        if (padDLength > 0) {
            val padD = ByteArray(padDLength)
            readFullyExact(rawIn, padD)
            encIn.process(padD) // consommer l'état du flux
        }

        val useRc4 = (selectedCrypto and CRYPTO_RC4) != 0
        if (!useRc4 && (selectedCrypto and CRYPTO_PLAINTEXT) == 0) return@runCatching null

        val finalIn = if (useRc4) Rc4InputStream(rawIn, encIn) else rawIn
        val finalOut = if (useRc4) Rc4OutputStream(rawOut, encOut) else rawOut
        EncryptedStreams(finalIn, finalOut, encrypted = useRc4)
    }.onFailure { err ->
        EsLog.w("Torrent", "MSE", "MSE handshake fallback: ${err.message}")
    }.getOrNull()

    private class Rc4InputStream(
        private val delegate: InputStream,
        private val cipher: Rc4Cipher,
    ) : FilterInputStream(delegate) {
        override fun read(): Int {
            val b = delegate.read()
            return if (b < 0) -1 else (b xor cipher.nextByte())
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count <= 0) return count
            for (k in off until off + count) {
                b[k] = ((b[k].toInt() and 0xFF) xor cipher.nextByte()).toByte()
            }
            return count
        }
    }

    private class Rc4OutputStream(
        private val delegate: OutputStream,
        private val cipher: Rc4Cipher,
    ) : FilterOutputStream(delegate) {
        override fun write(b: Int) {
            delegate.write(b xor cipher.nextByte())
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            val enc = cipher.process(b, off, len)
            delegate.write(enc)
        }
    }
}

/**
 * BEP-29 Micro Transport Protocol (uTP) over UDP :
 * framing standard 20 octets avec fallback transparent vers TCP si le pair ne répond pas.
 */
object UtpProtocol {
    const val TYPE_DATA = 0
    const val TYPE_FIN = 1
    const val TYPE_STATE = 2
    const val TYPE_RESET = 3
    const val TYPE_SYN = 4
    private const val HEADER_SIZE = 20

    data class Packet(
        val type: Int,
        val version: Int = 1,
        val extension: Int = 0,
        val connectionId: Int,
        val timestampUs: Int,
        val timestampDiffUs: Int,
        val windowSize: Int,
        val seqNr: Int,
        val ackNr: Int,
        val payload: ByteArray = ByteArray(0),
    )

    fun encode(packet: Packet): ByteArray {
        val buf = ByteBuffer.allocate(HEADER_SIZE + packet.payload.size)
        buf.put((((packet.type and 0x0F) shl 4) or (packet.version and 0x0F)).toByte())
        buf.put(packet.extension.toByte())
        buf.putShort(packet.connectionId.toShort())
        buf.putInt(packet.timestampUs)
        buf.putInt(packet.timestampDiffUs)
        buf.putInt(packet.windowSize)
        buf.putShort(packet.seqNr.toShort())
        buf.putShort(packet.ackNr.toShort())
        if (packet.payload.isNotEmpty()) buf.put(packet.payload)
        return buf.array()
    }

    fun decode(bytes: ByteArray, length: Int = bytes.size): Packet? {
        if (length < HEADER_SIZE) return null
        val buf = ByteBuffer.wrap(bytes, 0, length)
        val typeVer = buf.get().toInt() and 0xFF
        val type = (typeVer ushr 4) and 0x0F
        val version = typeVer and 0x0F
        if (version != 1 || type !in TYPE_DATA..TYPE_SYN) return null
        val ext = buf.get().toInt() and 0xFF
        val connId = buf.short.toInt() and 0xFFFF
        val tsUs = buf.int
        val tsDiff = buf.int
        val wnd = buf.int
        val seq = buf.short.toInt() and 0xFFFF
        val ack = buf.short.toInt() and 0xFFFF
        var offset = HEADER_SIZE
        var nextExt = ext
        while (nextExt != 0 && offset + 2 <= length) {
            nextExt = bytes[offset].toInt() and 0xFF
            val extLen = bytes[offset + 1].toInt() and 0xFF
            offset += 2 + extLen
        }
        val payload = if (offset < length) bytes.copyOfRange(offset, length) else ByteArray(0)
        return Packet(type, version, ext, connId, tsUs, tsDiff, wnd, seq, ack, payload)
    }

    /**
     * Sonde rapide uTP vers un pair UDP et ouvre un adaptateur InputStream/OutputStream BEP-29.
     * Renvoie null si le pair ne répond pas en uTP dans [connectTimeoutMs].
     */
    fun tryConnect(peer: InetSocketAddress, connectTimeoutMs: Int = 2_500): UtpConnection? = runCatching {
        val socket = DatagramSocket()
        socket.soTimeout = connectTimeoutMs
        val connIdRecv = Random.nextInt(1, 65000)
        val connIdSend = (connIdRecv + 1) and 0xFFFF
        val initialSeq = 1
        val syn = encode(
            Packet(
                type = TYPE_SYN,
                connectionId = connIdRecv,
                timestampUs = (System.nanoTime() / 1000L).toInt(),
                timestampDiffUs = 0,
                windowSize = 256 * 1024,
                seqNr = initialSeq,
                ackNr = 0,
            ),
        )
        socket.send(DatagramPacket(syn, syn.size, peer.address, peer.port))
        val buf = ByteArray(2048)
        val replyPkt = DatagramPacket(buf, buf.size)
        socket.receive(replyPkt)
        val reply = decode(replyPkt.data, replyPkt.length) ?: run {
            socket.close()
            return@runCatching null
        }
        if (reply.type != TYPE_STATE && reply.type != TYPE_DATA) {
            socket.close()
            return@runCatching null
        }
        socket.soTimeout = 15_000
        UtpConnection(
            socket = socket,
            peer = peer,
            sendConnId = connIdSend,
            recvConnId = connIdRecv,
            initialSendSeq = initialSeq + 1,
            initialAckNr = reply.seqNr,
        )
    }.getOrNull()

    class UtpConnection(
        private val socket: DatagramSocket,
        private val peer: InetSocketAddress,
        private val sendConnId: Int,
        private val recvConnId: Int,
        initialSendSeq: Int,
        initialAckNr: Int,
    ) : AutoCloseable {
        private var sendSeq = initialSendSeq
        private var ackNr = initialAckNr
        private val incomingQueue = LinkedBlockingQueue<Byte>()
        @Volatile private var closed = false

        val input: InputStream = object : InputStream() {
            override fun read(): Int {
                val single = ByteArray(1)
                val n = read(single, 0, 1)
                return if (n < 0) -1 else (single[0].toInt() and 0xFF)
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                if (incomingQueue.isEmpty() && !pumpIncoming()) return -1
                var count = 0
                while (count < len) {
                    val next = incomingQueue.poll() ?: break
                    b[off + count] = next
                    count++
                }
                return if (count > 0) count else -1
            }
        }

        val output: OutputStream = object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

            override fun write(b: ByteArray, off: Int, len: Int) {
                if (closed) error("Flux uTP fermé")
                var cursor = off
                val end = off + len
                while (cursor < end) {
                    val chunkLen = minOf(1300, end - cursor)
                    val chunk = b.copyOfRange(cursor, cursor + chunkLen)
                    val pkt = encode(
                        Packet(
                            type = TYPE_DATA,
                            connectionId = sendConnId,
                            timestampUs = (System.nanoTime() / 1000L).toInt(),
                            timestampDiffUs = 0,
                            windowSize = 256 * 1024,
                            seqNr = sendSeq and 0xFFFF,
                            ackNr = ackNr and 0xFFFF,
                            payload = chunk,
                        ),
                    )
                    sendSeq = (sendSeq + 1) and 0xFFFF
                    socket.send(DatagramPacket(pkt, pkt.size, peer.address, peer.port))
                    cursor += chunkLen
                }
            }
        }

        private fun pumpIncoming(): Boolean {
            if (closed) return false
            val buf = ByteArray(4096)
            while (!closed) {
                val raw = DatagramPacket(buf, buf.size)
                runCatching { socket.receive(raw) }.getOrElse { return false }
                val pkt = decode(raw.data, raw.length) ?: continue
                if (pkt.connectionId != recvConnId && pkt.connectionId != sendConnId) continue
                when (pkt.type) {
                    TYPE_FIN, TYPE_RESET -> {
                        closed = true
                        return false
                    }
                    TYPE_DATA -> {
                        ackNr = pkt.seqNr
                        pkt.payload.forEach { incomingQueue.offer(it) }
                        val ack = encode(
                            Packet(
                                type = TYPE_STATE,
                                connectionId = sendConnId,
                                timestampUs = (System.nanoTime() / 1000L).toInt(),
                                timestampDiffUs = 0,
                                windowSize = 256 * 1024,
                                seqNr = sendSeq and 0xFFFF,
                                ackNr = ackNr and 0xFFFF,
                            ),
                        )
                        runCatching { socket.send(DatagramPacket(ack, ack.size, peer.address, peer.port)) }
                        if (pkt.payload.isNotEmpty()) return true
                    }
                    TYPE_STATE -> {
                        ackNr = pkt.ackNr
                    }
                }
            }
            return false
        }

        override fun close() {
            if (closed) return
            closed = true
            runCatching {
                val fin = encode(
                    Packet(
                        type = TYPE_FIN,
                        connectionId = sendConnId,
                        timestampUs = (System.nanoTime() / 1000L).toInt(),
                        timestampDiffUs = 0,
                        windowSize = 0,
                        seqNr = sendSeq and 0xFFFF,
                        ackNr = ackNr and 0xFFFF,
                    ),
                )
                socket.send(DatagramPacket(fin, fin.size, peer.address, peer.port))
            }
            runCatching { socket.close() }
        }
    }
}

/**
 * BEP-10 Extension Protocol + BEP-11 Peer Exchange (ut_pex).
 */
object PexExtension {
    const val MSG_EXTENDED = 20
    const val LOCAL_UT_PEX_ID = 1

    data class ExtendedEvent(
        val remoteUtPexId: Int? = null,
        val addedPeers: List<InetSocketAddress> = emptyList(),
    )

    fun buildExtendedHandshake(pexId: Int = LOCAL_UT_PEX_ID): ByteArray {
        val mDict = BValue.Dict(
            listOf("ut_pex".toByteArray(Charsets.US_ASCII) to BValue.Int(pexId.toLong())),
        )
        val root = BValue.Dict(
            listOf(
                "m".toByteArray(Charsets.US_ASCII) to mDict,
                "v".toByteArray(Charsets.US_ASCII) to BValue.Bytes("EndlessSea 2.0".toByteArray(Charsets.US_ASCII)),
            ),
        )
        val body = bencode(root)
        return byteArrayOf(0.toByte()) + body
    }

    fun buildPexPayload(remoteUtPexId: Int, peers: List<InetSocketAddress>): ByteArray {
        val compact = ByteArray(peers.size * 6)
        val flags = ByteArray(peers.size) { 0x01 } // 0x01 = supporte encryption
        var validCount = 0
        peers.forEach { addr ->
            val raw = addr.address?.address ?: return@forEach
            if (raw.size != 4 || addr.port !in 1..65535) return@forEach
            val base = validCount * 6
            raw.copyInto(compact, base)
            compact[base + 4] = ((addr.port ushr 8) and 0xFF).toByte()
            compact[base + 5] = (addr.port and 0xFF).toByte()
            validCount++
        }
        val dict = BValue.Dict(
            listOf(
                "added".toByteArray(Charsets.US_ASCII) to BValue.Bytes(compact.copyOf(validCount * 6)),
                "added.f".toByteArray(Charsets.US_ASCII) to BValue.Bytes(flags.copyOf(validCount)),
            ),
        )
        return byteArrayOf(remoteUtPexId.toByte()) + bencode(dict)
    }

    fun parseExtendedMessage(payload: ByteArray): ExtendedEvent {
        if (payload.isEmpty()) return ExtendedEvent()
        val extId = payload[0].toInt() and 0xFF
        val body = payload.copyOfRange(1, payload.size)
        val dict = runCatching { bdecode(body).first as? BValue.Dict }.getOrNull() ?: return ExtendedEvent()
        return if (extId == 0) {
            val m = dict.get("m") as? BValue.Dict
            val pexId = (m?.get("ut_pex") as? BValue.Int)?.value?.toInt()?.takeIf { it > 0 }
            ExtendedEvent(remoteUtPexId = pexId)
        } else {
            val added = (dict.get("added") as? BValue.Bytes)?.value
            val peers = if (added != null) parseCompactIpv4Peers(added) else emptyList()
            ExtendedEvent(addedPeers = peers)
        }
    }

    fun parseCompactIpv4Peers(bytes: ByteArray): List<InetSocketAddress> = buildList {
        var offset = 0
        while (offset + 6 <= bytes.size) {
            val ip = bytes.copyOfRange(offset, offset + 4).joinToString(".") { (it.toInt() and 0xFF).toString() }
            val port = ((bytes[offset + 4].toInt() and 0xFF) shl 8) or (bytes[offset + 5].toInt() and 0xFF)
            if (port in 1..65535 && !ip.startsWith("127.") && ip != "0.0.0.0") {
                add(InetSocketAddress(ip, port))
            }
            offset += 6
        }
    }
}

private fun sha1(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-1").digest(data)

private fun readFullyExact(input: InputStream, buffer: ByteArray) {
    var offset = 0
    while (offset < buffer.size) {
        val count = input.read(buffer, offset, buffer.size - offset)
        if (count < 0) error("Connexion coupée prématurément")
        offset += count
    }
}
