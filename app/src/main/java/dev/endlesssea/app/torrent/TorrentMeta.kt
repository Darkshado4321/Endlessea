package dev.endlesssea.app.torrent

import java.security.MessageDigest

data class TorrentFile(val path: List<String>, val length: Long)

data class TorrentMeta(
    val name: String,
    val pieceLength: Int,
    val pieces: ByteArray,
    val files: List<TorrentFile>,
    val trackers: List<String>,
    val webSeeds: List<String>,
    val infoHash: ByteArray,
    val totalLength: Long,
) {
    val pieceCount: Int get() = pieces.size / 20
    fun pieceHash(index: Int): ByteArray = pieces.copyOfRange(index * 20, index * 20 + 20)
    fun pieceSize(index: Int): Int {
        val start = index.toLong() * pieceLength
        return (totalLength - start).coerceAtMost(pieceLength.toLong()).toInt()
    }

    override fun equals(other: Any?) = other is TorrentMeta && infoHash.contentEquals(other.infoHash)
    override fun hashCode() = infoHash.contentHashCode()
}

fun parseTorrent(bytes: ByteArray): TorrentMeta {
    if (bytes.size > 8 * 1024 * 1024) error("Fichier torrent trop volumineux")
    val (root, infoBytes) = bdecode(bytes, "info")
    val dict = root as? BValue.Dict ?: error("Torrent illisible")
    val info = dict.get("info") as? BValue.Dict ?: error("Ce torrent n'a pas de dictionnaire info")
    val raw = infoBytes ?: error("Empreinte info impossible à calculer")
    val name = (info.get("name") as? BValue.Bytes)?.text?.takeIf { it.isNotBlank() } ?: "torrent"
    val pieceLength = (info.get("piece length") as? BValue.Int)?.value?.toInt()
        ?: error("Taille de pièce absente")
    if (pieceLength !in 16 * 1024..64 * 1024 * 1024) error("Taille de pièce inhabituelle")
    val pieces = (info.get("pieces") as? BValue.Bytes)?.value ?: error("Empreintes de pièces absentes")
    if (pieces.isEmpty() || pieces.size % 20 != 0) error("Empreintes de pièces illisibles")
    val files = torrentFiles(info, name)
    if (files.size > TorrentLimits.MAX_FILES) error("Trop de fichiers dans ce torrent")
    if (files.any { it.length < 0 }) error("Taille de fichier négative dans ce torrent")
    // Somme vérifiée : un total qui déborde Long fausserait tous les
    // contrôles disque en aval.
    val total = files.fold(0L) { acc, file ->
        if (acc > Long.MAX_VALUE - file.length) error("Taille totale du torrent illisible")
        acc + file.length
    }
    if (total <= 0L) error("Torrent vide")
    val expectedPieces = ((total + pieceLength - 1) / pieceLength).toInt()
    if (expectedPieces != pieces.size / 20) error("Le nombre de pièces ne correspond pas aux fichiers")
    return TorrentMeta(
        name = safeTorrentName(name),
        pieceLength = pieceLength,
        pieces = pieces,
        files = files,
        trackers = trackersOf(dict),
        webSeeds = webSeedsOf(dict),
        infoHash = MessageDigest.getInstance("SHA-1").digest(raw),
        totalLength = total,
    )
}

private fun torrentFiles(info: BValue.Dict, fallback: String): List<TorrentFile> {
    val single = (info.get("length") as? BValue.Int)?.value
    if (single != null) return listOf(TorrentFile(listOf(safeTorrentName(fallback)), single))
    val list = (info.get("files") as? BValue.List)?.value ?: error("Fichiers du torrent absents")
    if (list.size > TorrentLimits.MAX_FILES) error("Trop de fichiers dans ce torrent")
    return list.map { item ->
        val file = item as? BValue.Dict ?: error("Fichier torrent illisible")
        val length = (file.get("length") as? BValue.Int)?.value ?: error("Taille de fichier absente")
        val rawPath = (file.get("path") as? BValue.List)?.value.orEmpty()
        if (rawPath.size > TorrentLimits.MAX_PATH_DEPTH) error("Chemin de fichier trop profond dans ce torrent")
        val path = rawPath.map {
            safeTorrentName((it as? BValue.Bytes)?.text ?: "fichier")
        }.ifEmpty { listOf(safeTorrentName(fallback)) }
        TorrentFile(path, length)
    }
}

private fun trackersOf(root: BValue.Dict): List<String> {
    val direct = (root.get("announce") as? BValue.Bytes)?.text
    val lists = (root.get("announce-list") as? BValue.List)?.value.orEmpty().flatMap { tier ->
        when (tier) {
            is BValue.List -> tier.value.mapNotNull { (it as? BValue.Bytes)?.text }
            is BValue.Bytes -> listOf(tier.text)
            else -> emptyList()
        }
    }
    return (listOfNotNull(direct) + lists).map { it.trim() }
        .filter { it.length <= 2_048 && (it.startsWith("http://") || it.startsWith("https://") || it.startsWith("udp://")) }
        .distinct().take(TorrentLimits.MAX_TRACKERS)
}

private fun webSeedsOf(root: BValue.Dict): List<String> {
    val raw = root.get("url-list") ?: return emptyList()
    val urls = when (raw) {
        is BValue.Bytes -> listOf(raw.text)
        is BValue.List -> raw.value.mapNotNull { (it as? BValue.Bytes)?.text }
        else -> emptyList()
    }
    return urls.map { it.trim() }
        .filter { it.length <= 2_048 && (it.startsWith("https://") || it.startsWith("http://")) }
        .distinct().take(TorrentLimits.MAX_WEB_SEEDS)
}

data class MagnetLink(val infoHash: ByteArray, val name: String, val trackers: List<String>, val fileIndex: Int? = null) {
    override fun equals(other: Any?) = other is MagnetLink && infoHash.contentEquals(other.infoHash)
    override fun hashCode() = infoHash.contentHashCode()
}

fun parseMagnet(uri: String): MagnetLink {
    val raw = uri.trim()
    if (raw.length > 16_384) error("Lien magnet trop long")
    if (!raw.startsWith("magnet:?", ignoreCase = true)) error("Ce n'est pas un lien magnet")
    val params = raw.substringAfter('?').split('&').mapNotNull { part ->
        val key = part.substringBefore('=').lowercase()
        val value = runCatching { java.net.URLDecoder.decode(part.substringAfter('='), "UTF-8") }.getOrDefault(part.substringAfter('='))
        key to value
    }
    val xt = params.firstOrNull { it.first == "xt" }?.second ?: error("Empreinte magnet absente")
    if (xt.contains("urn:btmh:", ignoreCase = true)) {
        // Magnet v2 seul : le dire, au lieu d'un « illisible » trompeur.
        // (Pas d'ajout de format : v2 reste non pris en charge.)
        error("Magnet BitTorrent v2 seul : non pris en charge, importe le fichier .torrent.")
    }
    val hash = xt.substringAfter("urn:btih:", "").ifBlank { error("Empreinte magnet absente") }
    val info = decodeInfoHash(hash)
    val name = params.firstOrNull { it.first == "dn" }?.second?.take(200)?.takeIf { it.isNotBlank() } ?: "magnet"
    val trackers = params.filter { it.first == "tr" }.map { it.second.trim() }
        .filter { it.length <= 2_048 && (it.startsWith("http://") || it.startsWith("https://") || it.startsWith("udp://")) }
        .take(TorrentLimits.MAX_TRACKERS)
    val fileIndex = params.firstOrNull { it.first == "index" || it.first == "so" }?.second?.toIntOrNull()?.takeIf { it >= 0 }
    return MagnetLink(info, safeTorrentName(name), trackers.distinct(), fileIndex)
}

fun decodeInfoHash(raw: String): ByteArray {
    val clean = raw.trim()
    return when (clean.length) {
        40 -> clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        32 -> decodeBase32(clean)
        else -> error("Empreinte magnet illisible")
    }.also { if (it.size != 20) error("Empreinte magnet illisible") }
}

fun decodeBase32(raw: String): ByteArray {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    val clean = raw.uppercase().trimEnd('=')
    var buffer = 0
    var bits = 0
    val out = ArrayList<Byte>(20)
    clean.forEach { char ->
        val value = alphabet.indexOf(char)
        if (value < 0) error("Empreinte magnet illisible")
        buffer = (buffer shl 5) or value
        bits += 5
        if (bits >= 8) {
            bits -= 8
            out += ((buffer shr bits) and 0xFF).toByte()
        }
    }
    return out.toByteArray()
}

// §optimisation-vitesse : Regex pré-compilés une fois (nettoyage de nom torrent).
private val reTorrentLeaf = Regex("""[^A-Za-z0-9._ ()\[\]+-]""")

fun safeTorrentName(raw: String): String {
    val leaf = raw.replace('\\', '/').substringAfterLast('/').trim()
    val cleaned = leaf.replace(reTorrentLeaf, "_").trim('.', ' ')
    if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return "fichier"
    return cleaned.take(80)
}

fun percentEncode(bytes: ByteArray): String = buildString(bytes.size * 3) {
    bytes.forEach { byte ->
        val value = byte.toInt() and 0xFF
        if (value in '0'.code..'9'.code || value in 'A'.code..'Z'.code || value in 'a'.code..'z'.code || value == '-'.code || value == '_'.code || value == '.'.code || value == '~'.code) {
            append(value.toChar())
        } else append("%%%02X".format(value))
    }
}

fun hostsOf(urls: List<String>): List<String> = urls.mapNotNull { url ->
    runCatching { java.net.URI(url).host }.getOrNull()
}.distinct()
