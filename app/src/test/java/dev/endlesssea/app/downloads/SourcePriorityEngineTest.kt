package dev.endlesssea.app.downloads

import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SourcePriorityEngineTest {

    @Before
    fun setUp() {
        SourcePriorityEngine.clearServerHealth()
    }

    @After
    fun tearDown() {
        SourcePriorityEngine.clearServerHealth()
    }

    @Test
    fun `playback and download can prioritize completely different criterion orders`() {
        val hlsFrench = VideoLink(
            url = "https://cdn.example/stream.m3u8",
            streamType = StreamType.HLS,
            quality = Quality.Q1080,
            server = "Alpha",
            audioLang = AudioLang.VF,
        )
        val mp4English = VideoLink(
            url = "https://cdn.example/video.mp4",
            streamType = StreamType.DIRECT_FILE,
            quality = Quality.Q720,
            server = "Beta",
            audioLang = AudioLang.VO,
        )

        val config = PriorityConfig(
            playbackCriteria = listOf(
                PriorityCriterion.LANGUAGE,
                PriorityCriterion.QUALITY,
                PriorityCriterion.SERVER,
                PriorityCriterion.STREAM_RELIABILITY,
            ),
            downloadCriteria = listOf(
                PriorityCriterion.STREAM_RELIABILITY,
                PriorityCriterion.SERVER,
                PriorityCriterion.LANGUAGE,
                PriorityCriterion.QUALITY,
            ),
            preferredLanguage = "vf",
            preferDirectDownloads = true,
        )

        val playbackRanked = SourcePriorityEngine.rankForPlayback(listOf(mp4English, hlsFrench), config)
        assertEquals(hlsFrench, playbackRanked.first())

        val downloadPicked = SourcePriorityEngine.selectForDownload(listOf(hlsFrench, mp4English), config)
        assertEquals(mp4English, downloadPicked)
    }

    @Test
    fun `repeated server failures demote broken server and success clears penalty`() {
        val flaky = VideoLink(
            url = "https://cdn.example/flaky.mp4",
            streamType = StreamType.DIRECT_FILE,
            quality = Quality.Q1080,
            server = "FlakyHost",
            audioLang = AudioLang.VOSTFR,
        )
        val steady = VideoLink(
            url = "https://cdn.example/steady.mp4",
            streamType = StreamType.DIRECT_FILE,
            quality = Quality.Q720,
            server = "SteadyHost",
            audioLang = AudioLang.VOSTFR,
        )

        val cfg = PriorityConfig(
            downloadCriteria = listOf(
                PriorityCriterion.STREAM_RELIABILITY,
                PriorityCriterion.QUALITY,
                PriorityCriterion.SERVER,
                PriorityCriterion.LANGUAGE,
            ),
            includeHealthPenalty = true,
        )

        assertEquals(flaky, SourcePriorityEngine.selectForDownload(listOf(steady, flaky), cfg))

        SourcePriorityEngine.recordServerFailure("FlakyHost")
        SourcePriorityEngine.recordServerFailure("FlakyHost")
        assertTrue(SourcePriorityEngine.healthPenalty("FlakyHost") >= 2)
        assertEquals(steady, SourcePriorityEngine.selectForDownload(listOf(flaky, steady), cfg))

        SourcePriorityEngine.recordServerSuccess("FlakyHost")
        assertEquals(0, SourcePriorityEngine.healthPenalty("FlakyHost"))
        assertEquals(flaky, SourcePriorityEngine.selectForDownload(listOf(steady, flaky), cfg))
    }

    @Test
    fun `retries of one episode count once while distinct episodes add evidence`() {
        val now = 1_000_000L

        SourcePriorityEngine.recordServerFailure("Mirror", now, "show:episode-1")
        SourcePriorityEngine.recordServerFailure("Mirror", now + 1_000L, "show:episode-1")
        assertEquals(1, SourcePriorityEngine.healthPenalty("Mirror", now + 1_000L))

        SourcePriorityEngine.recordServerFailure("Mirror", now + 2_000L, "show:episode-2")
        assertEquals(2, SourcePriorityEngine.healthPenalty("Mirror", now + 2_000L))

        SourcePriorityEngine.recordServerSuccess("Mirror", now + 3_000L)
        SourcePriorityEngine.recordServerFailure("Mirror", now + 4_000L, "show:episode-1")
        assertEquals(1, SourcePriorityEngine.healthPenalty("Mirror", now + 4_000L))
    }

    @Test
    fun `embeds are excluded from download pool unless fallback flag is enabled`() {
        val embed = VideoLink(
            url = "https://embed.example/e/123",
            streamType = StreamType.EMBED,
            quality = Quality.Q1080,
            server = "EmbedOnly",
        )
        val cfg = PriorityConfig()

        assertNull(SourcePriorityEngine.selectForDownload(listOf(embed), cfg, includeEmbedsFallback = false))
        assertEquals(embed, SourcePriorityEngine.selectForDownload(listOf(embed), cfg, includeEmbedsFallback = true))
    }

    @Test
    fun `multi language matcher supports non French languages aliases subtitles and custom codes`() {
        val spanishServer = VideoLink(
            url = "https://cdn.example/es.m3u8",
            streamType = StreamType.HLS,
            server = "AnimeLatino (ESP)",
            audioLang = AudioLang.OTHER,
        )
        val japaneseWithGermanSub = VideoLink(
            url = "https://cdn.example/raw.m3u8",
            streamType = StreamType.HLS,
            server = "SubsPlease",
            audioLang = AudioLang.VO,
            subtitles = listOf(SubtitleTrack("https://cdn.example/de.ass", lang = "de", label = "Deutsch", format = SubtitleFormat.ASS)),
        )
        val thaiCustom = VideoLink(
            url = "https://cdn.example/th.m3u8",
            streamType = StreamType.HLS,
            server = "Stream [th]",
            audioLang = AudioLang.OTHER,
        )

        assertTrue(MultiLanguageMatcher.matches("es", spanishServer))
        assertFalse(MultiLanguageMatcher.matches("vf", spanishServer))
        assertTrue(MultiLanguageMatcher.matches("de", japaneseWithGermanSub))
        assertTrue(MultiLanguageMatcher.matches("th", thaiCustom))
        assertTrue(MultiLanguageMatcher.isNeutral("auto"))
        assertFalse(MultiLanguageMatcher.matches("auto", spanishServer))
    }

    @Test
    fun `priority criterion decode appends missing criteria safely`() {
        val decoded = PriorityCriterion.decode(listOf("quality", "unknown", "language"), PriorityCriterion.DEFAULT_DOWNLOAD)
        assertEquals(
            listOf(
                PriorityCriterion.QUALITY,
                PriorityCriterion.LANGUAGE,
                PriorityCriterion.STREAM_RELIABILITY,
                PriorityCriterion.SERVER,
            ),
            decoded,
        )
    }
}
