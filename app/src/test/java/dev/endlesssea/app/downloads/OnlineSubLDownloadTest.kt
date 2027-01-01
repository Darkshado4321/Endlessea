package dev.endlesssea.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Chantier L — téléchargement/décompression des sous-titres en ligne. */
class OnlineSubLDownloadTest {

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun srt(text: String) =
        "1\n00:00:01,000 --> 00:00:04,000\n$text\n"

    @Test
    fun zipPackPicksExactEpisodeAndLanguage() {
        val zip = zipOf(
            "Serie.S01E02.fre.srt" to srt("Mauvais épisode"),
            "Serie.S01E03.eng.srt" to srt("Wrong language"),
            "Serie.S01E03.fre.srt" to srt("Bon épisode"),
            "readme.txt" to "rien",
        )
        val decoded = SubtitleDownloader.decodeSubtitleBytes(
            rawBytes = zip,
            season = 1,
            episode = 3,
            langCode = "fr",
            formatHint = "zip",
            url = "https://dl.example/pack.zip",
        )
        assertTrue(decoded.text.contains("Bon épisode"))
        assertEquals("srt", decoded.extension)
    }

    @Test
    fun zipWithoutSubtitleIsRejectedClearly() {
        val zip = zipOf("affiche.jpg" to "pas un sous-titre")
        assertNull(
            SubtitleDownloader.pickZipSubtitleEntry(zip, 1, 3, "fr"),
        )
        assertThrows(IllegalArgumentException::class.java) {
            SubtitleDownloader.decodeSubtitleBytes(zip)
        }
    }

    @Test
    fun rarArchiveIsRejectedWithExplanation() {
        val rar = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
        val error = assertThrows(IllegalArgumentException::class.java) {
            SubtitleDownloader.decodeSubtitleBytes(rar)
        }
        assertTrue(error.message.orEmpty().contains("RAR"))
    }

    @Test
    fun zipEntryNamesCannotEscapeThroughPaths() {
        // L'entrée est lue en mémoire, jamais extraite par son nom :
        // un nom « ../../evil.srt » reste un simple libellé.
        val zip = zipOf("../../Serie.S01E03.fre.srt" to srt("En mémoire"))
        val picked = SubtitleDownloader.pickZipSubtitleEntry(zip, 1, 3, "fr")
        assertTrue(picked != null)
        assertTrue(String(picked!!.second, Charsets.UTF_8).contains("En mémoire"))
    }
}
