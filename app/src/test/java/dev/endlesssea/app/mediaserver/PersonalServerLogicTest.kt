package dev.endlesssea.app.mediaserver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier H — tests purs (écrits, non lancés dans ce chantier). */
class PersonalServerLogicTest {

    @Test
    fun `normalize adds scheme and strips web path`() {
        val lan = PersonalServerLogic.normalizeServerUrl("192.168.1.10:8096")!!
        assertEquals("http://192.168.1.10:8096", lan.baseUrl)
        assertTrue(lan.isPrivateHost)
        assertEquals(
            PersonalServerLogic.UrlWarning.HTTP_ON_PRIVATE_NETWORK,
            PersonalServerLogic.serverUrlWarning(lan),
        )
        val pasted = PersonalServerLogic.normalizeServerUrl("https://media.example.com/web/index.html")!!
        assertEquals("https://media.example.com", pasted.baseUrl)
        assertEquals(PersonalServerLogic.UrlWarning.NONE, PersonalServerLogic.serverUrlWarning(pasted))
        assertNull(PersonalServerLogic.normalizeServerUrl(""))
        assertNull(PersonalServerLogic.normalizeServerUrl("ftp://example.com"))
        assertNull(PersonalServerLogic.normalizeServerUrl("http://host:99999"))
    }

    @Test
    fun `http on public host warns`() {
        val url = PersonalServerLogic.normalizeServerUrl("http://media.example.com:8096")!!
        assertFalse(url.isPrivateHost)
        assertEquals(
            PersonalServerLogic.UrlWarning.HTTP_ON_PUBLIC_NETWORK,
            PersonalServerLogic.serverUrlWarning(url),
        )
    }

    @Test
    fun `ticks conversion and resume sanitation`() {
        assertEquals(10_000L, PersonalServerLogic.msToTicks(1L))
        assertEquals(90_000L, PersonalServerLogic.ticksToMs(PersonalServerLogic.msToTicks(90_000L)))
        assertEquals(0L, PersonalServerLogic.sanitizeResumeMs(5_000L, 3_600_000L))
        assertEquals(0L, PersonalServerLogic.sanitizeResumeMs(3_590_000L, 3_600_000L))
        assertEquals(600_000L, PersonalServerLogic.sanitizeResumeMs(600_000L, 3_600_000L))
    }

    @Test
    fun `authorization header hides token when redacted`() {
        val header = PersonalServerLogic.authorizationHeader(
            "EndlessSea", "TV", "device-1", "2.0.29", "secret-token",
        )
        assertTrue(header.contains("Token=\"secret-token\""))
        assertFalse(PersonalServerLogic.redacted("secret-token").contains("secret"))
    }

    @Test
    fun `direct play decision explains transcode`() {
        val caps = PersonalServerLogic.DeviceCaps(
            containers = setOf("mp4", "mkv"),
            videoCodecs = setOf("h264", "hevc"),
            audioCodecs = setOf("aac", "ac3"),
            maxBitrateBps = 20_000_000L,
        )
        val ok = PersonalServerLogic.decidePlaybackMode(
            PersonalServerLogic.MediaStreamInfo("mkv", "hevc", "ac3", 8_000_000L, 1920, 1080),
            caps, onMeteredNetwork = false,
        )
        assertEquals(PersonalServerLogic.PlaybackMode.DIRECT_PLAY, ok.mode)
        val remux = PersonalServerLogic.decidePlaybackMode(
            PersonalServerLogic.MediaStreamInfo("avi", "h264", "aac", 2_000_000L, 1280, 720),
            caps, onMeteredNetwork = false,
        )
        assertEquals(PersonalServerLogic.PlaybackMode.DIRECT_STREAM, remux.mode)
        val transcode = PersonalServerLogic.decidePlaybackMode(
            PersonalServerLogic.MediaStreamInfo("mkv", "av1", "aac", 8_000_000L, 1920, 1080),
            caps, onMeteredNetwork = false,
        )
        assertEquals(PersonalServerLogic.PlaybackMode.TRANSCODE, transcode.mode)
        assertTrue(transcode.reasons.isNotEmpty())
    }

    @Test
    fun `report throttle spaces progress reports`() {
        val throttle = PersonalServerLogic.PlaybackReportThrottle(minIntervalMs = 10_000L)
        assertTrue(throttle.shouldReport(nowMs = 0L, positionMs = 0L, force = false))
        assertFalse(throttle.shouldReport(nowMs = 5_000L, positionMs = 5_000L, force = false))
        assertTrue(throttle.shouldReport(nowMs = 6_000L, positionMs = 6_000L, force = true))
        assertTrue(throttle.shouldReport(nowMs = 20_000L, positionMs = 20_000L, force = false))
    }

    @Test
    fun `continue watching merge keeps most recent and drops finished`() {
        val local = listOf(
            PersonalServerLogic.ContinueItem("a", "A", 600_000L, 3_600_000L, 100L, false),
            PersonalServerLogic.ContinueItem("done", "Done", 3_590_000L, 3_600_000L, 300L, false),
        )
        val server = listOf(
            PersonalServerLogic.ContinueItem("a", "A", 900_000L, 3_600_000L, 200L, true),
            PersonalServerLogic.ContinueItem("b", "B", 300_000L, 1_800_000L, 150L, true),
        )
        val merged = PersonalServerLogic.mergeContinueWatching(local, server)
        assertEquals(listOf("a", "b"), merged.map { it.key })
        assertEquals(900_000L, merged.first().positionMs)
    }

    @Test
    fun `segment policy skips only when crossing start`() {
        val segments = MediaSegmentPolicy.sanitize(
            listOf(MediaSegmentPolicy.Segment("op", MediaSegmentPolicy.Category.INTRO, 90_000L, 180_000L)),
            durationMs = 1_440_000L,
        )
        val actions = mapOf(MediaSegmentPolicy.Category.INTRO to MediaSegmentPolicy.Action.SKIP)
        val crossed = MediaSegmentPolicy.decide(91_000L, 89_500L, segments, actions)
        assertEquals(MediaSegmentPolicy.Action.SKIP, crossed.action)
        assertEquals(180_000L, crossed.seekToMs)
        // Seek volontaire dans l'intro : on propose, on ne passe pas d'office.
        val seekedIn = MediaSegmentPolicy.decide(120_000L, 10_000L, segments, actions)
        assertEquals(MediaSegmentPolicy.Action.ASK_TO_SKIP, seekedIn.action)
        // Déjà traité : silence.
        val again = MediaSegmentPolicy.decide(
            91_000L, 89_500L, segments, actions, alreadyHandledIds = setOf("op"),
        )
        assertEquals(MediaSegmentPolicy.Action.NOTHING, again.action)
        assertEquals(
            MediaSegmentPolicy.Category.CREDITS,
            MediaSegmentPolicy.categoryOf("Outro"),
        )
    }
}
