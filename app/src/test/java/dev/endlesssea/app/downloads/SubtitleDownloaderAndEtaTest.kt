package dev.endlesssea.app.downloads

import dev.endlesssea.app.ui.player.themes.formatEstimatedFinishTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class SubtitleDownloaderAndEtaTest {

    @Test
    fun `decodeAndValidateSubtitleText decodes plain and gzipped subtitles`() {
        val sampleSrt = "1\n00:00:01,000 --> 00:00:04,000\nBonjour le monde\n"
        val plain = SubtitleDownloader.decodeAndValidateSubtitleText(sampleSrt.toByteArray(Charsets.UTF_8))
        assertTrue(plain.contains("Bonjour le monde"))

        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(sampleSrt.toByteArray(Charsets.UTF_8)) }
        val unzipped = SubtitleDownloader.decodeAndValidateSubtitleText(gzOut.toByteArray())
        assertTrue(unzipped.contains("Bonjour le monde"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `decodeAndValidateSubtitleText rejects HTML error pages`() {
        SubtitleDownloader.decodeAndValidateSubtitleText("<!DOCTYPE html><html><body>404</body></html>".toByteArray())
    }

    @Test
    fun `resolveExtension detects format from hint, url, or content header`() {
        assertEquals("ass", SubtitleDownloader.resolveExtension("ASS", "https://cdn.example/s", ""))
        assertEquals("vtt", SubtitleDownloader.resolveExtension("", "https://cdn.example/subs.vtt?token=1", ""))
        assertEquals("vtt", SubtitleDownloader.resolveExtension("", "https://cdn.example/raw", "WEBVTT\n\n00:01.000 --> 00:03.000\nSalut"))
        assertEquals("ass", SubtitleDownloader.resolveExtension("", "https://cdn.example/raw", "[Script Info]\nTitle: Demo"))
        assertEquals("srt", SubtitleDownloader.resolveExtension("", "https://cdn.example/raw", "1\n00:00:01,000 --> 00:00:02,000\nHi"))
    }

    @Test
    fun `buildFileName sanitizes base name and avoids duplicating language suffix`() {
        assertEquals("Episode 1.fr.srt", SubtitleDownloader.buildFileName("Episode 1", "fr", "srt"))
        assertEquals("Episode 1 fr.srt", SubtitleDownloader.buildFileName("Episode 1 fr.srt", "fr", "srt"))
        assertEquals("Ep_1.fr.srt", SubtitleDownloader.buildFileName("Ep:1", "fr", "srt"))
    }

    @Test
    fun `formatEstimatedFinishTime formats live finish ETA adjusted by playback speed`() {
        assertEquals("", formatEstimatedFinishTime(remainingMs = 0L, speed = 1f, nowMs = 1_765_100_000_000L))
        val eta1x = formatEstimatedFinishTime(remainingMs = 1_200_000L, speed = 1f, nowMs = 1_765_100_000_000L)
        assertTrue(eta1x.startsWith("Fin ~"))
        assertTrue(eta1x.contains(":"))

        val eta2x = formatEstimatedFinishTime(remainingMs = 1_200_000L, speed = 2f, nowMs = 1_765_100_000_000L)
        assertTrue(eta2x.startsWith("Fin ~"))
    }
}
