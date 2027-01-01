package dev.endlesssea.app.torrent

import java.io.File
import java.net.InetSocketAddress

/**
 * Logique pure du client torrent existant (chantier C, P8 existant).
 * Extraite de TorrentSession pour être testable sans réseau ni Android :
 * choix des pièces, assemblage des blocs, filtrage des pairs, URL
 * d'annonce tracker, marqueur de reprise. Aucun streaming progressif,
 * aucun debrid (D2 exclu) : téléchargement puis lecture, comme avant.
 */

object TorrentLimits {
    const val MAX_TRACKERS = 24
    const val MAX_WEB_SEEDS = 8
    const val MAX_FILES = 10_000
    const val MAX_PATH_DEPTH = 12
    const val TRACKER_BODY_MAX_BYTES = 256L * 1024
    const val TORRENT_FILE_MAX_BYTES = 8L * 1024 * 1024
    const val DISCOVER_DEADLINE_MS = 45_000L
    const val PIECE_DEADLINE_MS = 90_000L
}

class PiecePicker(private val count: Int) {
    private val have = BooleanArray(count)
    private val assigned = BooleanArray(count)
    private var doneCount = 0
    private var cursor = 0

    fun next(): Int? = synchronized(this) {
        // Balayage depuis le dernier index servi : l'ancien code repartait
        // de 0 à chaque appel (O(n²) sur les gros torrents).
        for (step in 0 until count) {
            val index = (cursor + step) % count
            if (!have[index] && !assigned[index]) {
                assigned[index] = true
                cursor = index + 1
                return index
            }
        }
        null
    }

    fun done(index: Int) = synchronized(this) {
        if (index in 0 until count && !have[index]) {
            have[index] = true
            doneCount++
        }
        if (index in 0 until count) assigned[index] = false
    }

    fun fail(index: Int) = synchronized(this) {
        // Un échec tardif ne doit pas « dé-valider » une pièce déjà reçue
        // d'un autre pair entre-temps.
        if (index in 0 until count && !have[index]) {
            assigned[index] = false
            cursor = index
        }
    }

    fun isDone(index: Int): Boolean = synchronized(this) { index in 0 until count && have[index] }
    fun donePieces(): Int = synchronized(this) { doneCount }
    fun complete(): Boolean = synchronized(this) { doneCount >= count }
}

/**
 * Assemblage d'une pièce à partir de blocs reçus d'un pair.
 *
 * L'ancien code comptait les octets reçus et marquait un bloc de 16 Kio
 * comme « eu » dès le premier fragment : un pair envoyant des fragments
 * non alignés ou partiellement recouvrants faisait atteindre la taille
 * de la pièce avec des trous (zéros), le SHA-1 échouait, et toute la
 * pièce était jetée. Ici on suit les intervalles réellement remplis :
 * seuls les octets nouveaux comptent, la pièce n'est complète que sans trou.
 */
class BlockAssembler(val size: Int) {
    val buffer = ByteArray(size)
    private val intervals = mutableListOf<IntRange>()
    var filledBytes: Int = 0
        private set

    val complete: Boolean get() = filledBytes >= size

    /** @return octets nouvellement remplis, ou -1 si le fragment est invalide. */
    fun accept(begin: Int, data: ByteArray): Int {
        if (begin < 0 || data.isEmpty() || begin + data.size > size) return -1
        val end = begin + data.size // exclusif
        var fresh = data.size
        for (range in intervals) {
            val overlapStart = maxOf(begin, range.first)
            val overlapEnd = minOf(end, range.last + 1)
            if (overlapEnd > overlapStart) fresh -= overlapEnd - overlapStart
        }
        if (fresh <= 0) return 0
        data.copyInto(buffer, begin)
        intervals += begin until end
        mergeIntervals()
        filledBytes += fresh
        return fresh
    }

    private fun mergeIntervals() {
        if (intervals.size < 2) return
        intervals.sortBy { it.first }
        val merged = mutableListOf<IntRange>()
        for (range in intervals) {
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) {
                merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
            } else {
                merged += range
            }
        }
        intervals.clear()
        intervals += merged
    }
}

/**
 * Pair utilisable ? Les adresses viennent des trackers/DHT/PEX, donc de
 * tiers : on refuse loopback, « ce réseau », lien-local (dont le point
 * de métadonnées cloud 169.254.169.254), multicast et broadcast, qui ne
 * sont jamais un pair légitime et servaient de scan du réseau local.
 * Les adresses privées RFC1918 restent acceptées : un pair du LAN
 * (seed domestique) est un usage réel du client existant.
 */
fun isUsablePeerAddress(ip: String, port: Int): Boolean {
    if (port !in 1..65535) return false
    val parts = ip.split('.')
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull()?.takeIf { v -> v in 0..255 } ?: return false }
    val (a, b) = octets[0] to octets[1]
    return when {
        a == 0 -> false
        a == 127 -> false
        a == 169 && b == 254 -> false
        a >= 224 -> false
        ip == "255.255.255.255" -> false
        else -> true
    }
}

internal fun compactPeers(bytes: ByteArray, limit: Int = 200): List<InetSocketAddress> = buildList {
    var offset = 0
    while (offset + 6 <= bytes.size && size < limit) {
        val ip = bytes.copyOfRange(offset, offset + 4).joinToString(".") { (it.toInt() and 0xFF).toString() }
        val port = ((bytes[offset + 4].toInt() and 0xFF) shl 8) or (bytes[offset + 5].toInt() and 0xFF)
        if (isUsablePeerAddress(ip, port)) add(InetSocketAddress(ip, port))
        offset += 6
    }
}

private val ANNOUNCE_KEYS = setOf(
    "info_hash", "peer_id", "port", "uploaded", "downloaded", "left",
    "compact", "numwant", "event",
)

/**
 * URL d'annonce HTTP en préservant la requête existante du tracker.
 *
 * L'ancien code faisait `substringBefore('?')` puis rajoutait ses
 * paramètres : la passkey des trackers privés (`?passkey=…`) était
 * jetée, l'annonce était refusée, et l'utilisateur voyait « aucun pair »
 * sans cause. On conserve les paramètres inconnus, on remplace les
 * paramètres d'annonce connus par les valeurs fraîches.
 */
fun trackerAnnounceUrl(
    tracker: String,
    infoHash: ByteArray,
    peerId: ByteArray,
    leftBytes: Long,
    event: String = "started",
): String {
    val base = tracker.substringBefore('?')
    val kept = tracker.substringAfter('?', "")
        .split('&')
        .filter { it.isNotBlank() }
        .filter { it.substringBefore('=').lowercase() !in ANNOUNCE_KEYS }
    val params = kept + listOf(
        "info_hash=${percentEncode(infoHash)}",
        "peer_id=${percentEncode(peerId)}",
        "port=6881",
        "uploaded=0",
        "downloaded=0",
        "left=${leftBytes.coerceAtLeast(0)}",
        "compact=1",
        "numwant=40",
        "event=$event",
    )
    return base + "?" + params.joinToString("&")
}

fun infoHashHex(infoHash: ByteArray): String =
    infoHash.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

/**
 * Marqueur de reprise : prouve qu'au moins une pièce validée (ou des
 * octets web-seed) existe dans le dossier, et à quel torrent il appartient.
 *
 * Avant, hasResumableData échantillonnait le fichier préalloué à la
 * recherche d'un octet non nul, par sauts de length/8 : des pièces
 * valides hors des zones sondées pouvaient être effacées à
 * l'interruption. Le marqueur rend la décision déterministe. Il ne sert
 * jamais à faire confiance aux données : la reprise revérifie chaque
 * pièce en SHA-1 comme avant.
 */
const val RESUME_MARKER_NAME = ".es-resume"

fun writeResumeMarker(dir: File, infoHash: ByteArray) {
    runCatching {
        File(dir, RESUME_MARKER_NAME).writeText(infoHashHex(infoHash))
    }
}

fun resumeMarkerInfoHash(dir: File): String? = runCatching {
    File(dir, RESUME_MARKER_NAME).takeIf { it.isFile && it.length() in 1..128 }
        ?.readText()?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
}.getOrNull()

/**
 * Vrai si le dossier contient quelque chose à reprendre : marqueur de
 * reprise, ou (anciens dossiers sans marqueur) octet non nul échantillonné.
 */
internal fun hasResumableData(dir: File): Boolean {
    if (!dir.isDirectory) return false
    if (resumeMarkerInfoHash(dir) != null) return true
    val files = dir.walkTopDown().filter { it.isFile }.toList()
    if (files.isEmpty()) return false
    // openFiles préalloue les fichiers à leur taille finale : leur simple
    // présence ne prouve rien, d'où la recherche d'un octet non nul.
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
 * Dossier de destination d'un torrent.
 *
 * Avant : `destRoot/<nom>` seul. Deux torrents de même nom (versions
 * différentes d'un même épisode) partageaient le dossier et se
 * détruisaient mutuellement les données partielles. Désormais le nom
 * porte un préfixe d'empreinte ; un ancien dossier n'est réutilisé que
 * si son marqueur prouve qu'il appartient à ce torrent — sinon il est
 * laissé intact (jamais effacé ni écrasé en silence).
 */
fun torrentDirFor(destRoot: File, meta: TorrentMeta): File {
    val hash = infoHashHex(meta.infoHash)
    val hashed = File(destRoot, "${meta.name}-${hash.take(8)}")
    if (hashed.isDirectory) return hashed
    val legacy = File(destRoot, meta.name)
    if (legacy.isDirectory && resumeMarkerInfoHash(legacy) == hash) return legacy
    return hashed
}
