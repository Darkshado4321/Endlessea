package dev.endlesssea.app.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Chantier C — téléchargement de pistes de sous-titres. */
class ReliabilityCSubtitleDownloadTest {

    @Test
    fun contentFormatWinsOverWrongHint() {
        assertEquals(
            "vtt",
            SubtitleDownloader.resolveExtension(
                "srt",
                "https://cdn.example/subs.srt",
                "WEBVTT\n\n00:01.000 --> 00:02.000\nSalut",
            ),
        )
    }

    @Test
    fun episodeNumberSurvivesInFileName() {
        assertEquals(
            "Episode.01.fr.srt",
            SubtitleDownloader.buildFileName("Episode.01", "fr", "srt"),
        )
        assertEquals(
            "France.fr.srt",
            SubtitleDownloader.buildFileName("France", "fr", "srt"),
        )
    }

    @Test
    fun jsonErrorPageIsNotSavedAsSubtitle() {
        assertThrows(IllegalArgumentException::class.java) {
            SubtitleDownloader.decodeAndValidateSubtitleText(
                "{\"error\":\"not found\"}".toByteArray(Charsets.UTF_8),
            )
        }
    }
}
