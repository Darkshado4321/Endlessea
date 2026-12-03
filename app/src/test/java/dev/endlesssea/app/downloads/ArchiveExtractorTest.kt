package dev.endlesssea.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractsSubtitlesAndVideosIntoTargetDirectory() {
        val zipFile = tempFolder.newFile("bundle.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("subs/ep01.srt"))
            zos.write("1\n00:00:01,000 --> 00:00:03,000\nBonjour\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("video/ep01.mp4"))
            zos.write(byteArrayOf(0, 0, 0, 24))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("notes".toByteArray())
            zos.closeEntry()
        }

        val dest = File(tempFolder.root, "out")
        val result = ArchiveExtractor.extractZip(zipFile, dest)
        assertEquals(3, result.files.size)
        assertEquals(1, result.subtitles.size)
        assertEquals(1, result.videos.size)
        assertTrue(result.subtitles.first().name == "ep01.srt")
        assertTrue(result.videos.first().name == "ep01.mp4")
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsZipSlipPathTraversalEntries() {
        val evilZip = tempFolder.newFile("evil.zip")
        ZipOutputStream(evilZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../../outside.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        ArchiveExtractor.extractZip(evilZip, File(tempFolder.root, "safe"))
    }
}
