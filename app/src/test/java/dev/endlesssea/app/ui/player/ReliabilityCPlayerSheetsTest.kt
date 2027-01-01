package dev.endlesssea.app.ui.player

import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier C — en-têtes des pistes et qualité affichée. */
class ReliabilityCPlayerSheetsTest {

    @Test
    fun cookiesStayOnTheSourceHostOnly() {
        val headers = mapOf(
            "Cookie" to "session=secret",
            "Authorization" to "Bearer secret",
            "Referer" to "https://embed.example/watch",
            "User-Agent" to "EndlessSea",
        )
        val sameHost = subtitleTrackHeaders(
            headers,
            "https://cdn.example/video.mp4",
            "https://cdn.example/subs.fr.srt",
        )
        assertEquals("session=secret", sameHost["Cookie"])

        val otherHost = subtitleTrackHeaders(
            headers,
            "https://cdn.example/video.mp4",
            "https://subs.example/subs.fr.srt",
        )
        assertFalse(otherHost.containsKey("Cookie"))
        assertFalse(otherHost.containsKey("Authorization"))
        assertTrue(otherHost.containsKey("Referer"))
        assertTrue(otherHost.containsKey("User-Agent"))
    }

    @Test
    fun resolvedQualityIgnoresNumbersOutsideTheFileName() {
        val tokenLink = VideoLink(
            url = "https://cdn.example/2024p/token123/video.mp4?quality=2160p",
            streamType = StreamType.DIRECT_FILE,
            quality = Quality.UNKNOWN,
            server = "cdn",
        )
        assertEquals(Quality.UNKNOWN, resolvedQuality(tokenLink, false, 0))

        val namedLink = tokenLink.copy(url = "https://cdn.example/Film.1080p.WEB.mkv")
        assertEquals(Quality.Q1080, resolvedQuality(namedLink, false, 0))
    }
}
