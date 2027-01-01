package dev.endlesssea.app.downloads

import java.io.File
import java.util.zip.ZipInputStream

data class ExtractedArchiveResult(
    val rootDir: File,
    val files: List<File>,
    val subtitles: List<File>,
    val videos: List<File>,
)

/**
 * Safe ZIP archive extractor with zip-slip canonical path protection for subtitle packs & offline bundles.
 */
object ArchiveExtractor {

    private val SUB_EXTS = setOf("srt", "vtt", "ass", "ssa", "ttml")
    private val VID_EXTS = setOf("mp4", "mkv", "webm", "avi", "mov", "ts", "m4v")
    private const val MAX_ENTRIES = 10_000

    fun extractZip(archive: File, destDir: File): ExtractedArchiveResult {
        require(archive.isFile) { "Archive introuvable : ${archive.name}" }
        destDir.mkdirs()
        val canonicalDest = destDir.canonicalPath
        val extracted = mutableListOf<File>()

        ZipInputStream(archive.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            var totalBytes = 0L
            var entryCount = 0
            val buf = ByteArray(16 * 1024)
            while (entry != null) {
                // §max13d audit : borne le nombre d'entrées (archive
                // piégée à millions de petits fichiers), pas que les octets.
                if (++entryCount > MAX_ENTRIES) {
                    error("Archive refusée : trop d'entrées (> $MAX_ENTRIES)")
                }
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest + File.separator) &&
                    outFile.canonicalPath != canonicalDest
                ) {
                    error("Chemin ZIP refusé (zip-slip) : ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().buffered().use { out ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n < 0) break
                            totalBytes += n
                            if (totalBytes > 4L * 1024 * 1024 * 1024) {
                                error("Archive trop volumineuse (> 4 Go)")
                            }
                            out.write(buf, 0, n)
                        }
                    }
                    extracted += outFile
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val subs = extracted.filter { it.extension.lowercase() in SUB_EXTS }
        val vids = extracted.filter { it.extension.lowercase() in VID_EXTS }
        return ExtractedArchiveResult(destDir, extracted, subs, vids)
    }
}
