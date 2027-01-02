package dev.endlesssea.player

import dev.endlesssea.core.util.Formats

import java.io.File
import java.io.RandomAccessFile

/**
 * Tranche 14-N — empreinte d'un fichier vidéo local pour la recherche
 * de sous-titres en ligne.
 *
 * Algorithme public et générique utilisé par les bases de sous-titres :
 * taille du fichier + somme des entiers 64 bits petit-boutistes des
 * 64 premiers Kio et des 64 derniers Kio. Ne lit que 128 Kio, jamais
 * le fichier entier ; ne s'applique qu'aux fichiers locaux (un flux
 * réseau n'a pas de taille stable à empreinter, et on ne télécharge
 * rien pour calculer une empreinte).
 */
object LocalFileHash {
    const val CHUNK_BYTES = 64 * 1024

    /** Empreinte hexadécimale 16 caractères, ou null si trop petit. */
    fun compute(fileSize: Long, head: ByteArray, tail: ByteArray): String? {
        if (fileSize < CHUNK_BYTES) return null
        if (head.size < CHUNK_BYTES || tail.size < CHUNK_BYTES) return null
        var hash = fileSize
        hash += sumLittleEndianLongs(head)
        hash += sumLittleEndianLongs(tail)
        return Formats.toHexLong(hash, 16)
    }

    private fun sumLittleEndianLongs(bytes: ByteArray): Long {
        var sum = 0L
        var i = 0
        while (i + 8 <= CHUNK_BYTES) {
            var value = 0L
            for (j in 7 downTo 0) {
                value = (value shl 8) or (bytes[i + j].toLong() and 0xFF)
            }
            sum += value
            i += 8
        }
        return sum
    }

    /** Lit tête et queue d'un fichier local ; null si illisible/petit. */
    fun computeForFile(file: File): Pair<String, Long>? = runCatching {
        if (!file.isFile) return null
        val size = file.length()
        if (size < CHUNK_BYTES) return null
        RandomAccessFile(file, "r").use { raf ->
            val head = ByteArray(CHUNK_BYTES)
            raf.seek(0L)
            raf.readFully(head)
            val tail = ByteArray(CHUNK_BYTES)
            raf.seek(size - CHUNK_BYTES)
            raf.readFully(tail)
            compute(size, head, tail)?.let { it to size }
        }
    }.getOrNull()

    /** Vrai si l'URI désigne un fichier local empreintable. */
    fun isLocalFileUri(uri: String?): Boolean {
        val clean = uri?.trim().orEmpty()
        return clean.startsWith("file://") || clean.startsWith("/") ||
            clean.startsWith("content://")
    }
}
