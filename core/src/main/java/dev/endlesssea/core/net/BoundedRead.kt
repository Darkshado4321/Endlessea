package dev.endlesssea.core.net

import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset

/**
 * Lectures réseau bornées (chantier C, P8 existant).
 *
 * Plusieurs surfaces existantes faisaient `body.string`,
 * `body.bytes` ou `readText` sans plafond : une liste M3U, un EPG
 * XMLTV, une réponse Xtream/tracker ou un fichier.torrent servis par
 * un hôte hostile (ou simplement cassé, ex. page HTML de plusieurs
 * centaines de Mio) pouvaient épuiser la mémoire. Ici on compte les
 * octets en lisant et on échoue avec un message visible dès que le
 * plafond est dépassé, sans jamais matérialiser plus que le plafond.
 *
 * Déplacé dans `core/net` à l'intégration tranches 5-6 (le chantier C
 * ne pouvait pas toucher `core/`) : un seul exemplaire, partagé par
 * IPTV, torrent et trackers.
 */

class ResponseTooLargeException(val maxBytes: Long) :
    IllegalStateException(
        "Réponse trop volumineuse (plafond ${maxBytes / (1024 * 1024)} Mio) : " +
            "la source renvoie plus de données qu'attendu, chargement interrompu.",
    )

fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray {
    require(maxBytes > 0)
    val out = ByteArrayOutputStream(minOf(maxBytes, 64L * 1024).toInt())
    val buffer = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

fun readBoundedText(
    input: InputStream,
    maxBytes: Long,
    charset: Charset = Charsets.UTF_8,
): String = readBoundedBytes(input, maxBytes).toString(charset).removePrefix("\uFEFF")

/** Corps OkHttp borné ; le charset annoncé par le serveur est honoré. */
fun ResponseBody.readBoundedText(maxBytes: Long): String {
    val charset = contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
    return byteStream().use { readBoundedText(it, maxBytes, charset) }
}

fun ResponseBody.readBoundedBytes(maxBytes: Long): ByteArray =
    byteStream().use { readBoundedBytes(it, maxBytes) }
