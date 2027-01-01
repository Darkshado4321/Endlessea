package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Chantier C — choix de source/qualité/audio sans perdre sa place. */
class ReliabilityCPlaybackTest {

    private fun link(
        server: String,
        quality: Quality,
        lang: AudioLang = AudioLang.VOSTFR,
        subtitles: Int = 0,
    ) = VideoLink(
        url = "https://example.test/$server",
        streamType = StreamType.DIRECT_FILE,
        quality = quality,
        server = server,
        audioLang = lang,
        subtitles = List(subtitles) {
            SubtitleTrack("https://example.test/$server.$it.srt", "fr", "FR", SubtitleFormat.SRT)
        },
    )

    @Test
    fun qualityPreferenceAcceptsSuffixedAnd4kForms() {
        assertEquals(1080, playbackQualityTarget("1080p"))
        assertEquals(2160, playbackQualityTarget("4K"))
        assertNull(playbackQualityTarget("auto"))
        val links = listOf(link("q720", Quality.Q720), link("q1080", Quality.Q1080), link("q4k", Quality.Q4K))
        assertEquals("q1080", preferredPlaybackLink(links, "1080p")?.server)
    }

    @Test
    fun preferredLinkSkipsBlankUrlAndPrefersSubtitledCopyAtSameQuality() {
        val blank = link("blank", Quality.Q1080).copy(url = "")
        val plain = link("plain", Quality.Q1080)
        val subtitled = link("subtitled", Quality.Q1080, subtitles = 1)
        assertEquals(
            "subtitled",
            preferredPlaybackLink(listOf(blank, plain, subtitled), "1080")?.server,
        )
    }

    @Test
    fun latestHistoryEntryWinsOverOlderWatchedFlag() {
        val episodes = listOf(
            PlayableEpisode("e1", 1, 1f),
            PlayableEpisode("e2", 1, 2f),
        )
        val next = nextEpisodeToPlay(
            episodes,
            listOf(
                WatchPoint("e1", 1_200_000, watched = true, updatedAt = 10),
                // Dé-marqué ensuite : e1 redevient le prochain à lire.
                WatchPoint("e1", 0, watched = false, updatedAt = 20),
            ),
        )
        assertEquals("e1", next?.id)
    }

    @Test
    fun duplicateEpisodesAndLinksAreDeduplicated() {
        val episodes = listOf(
            PlayableEpisode("e1", 1, 1f),
            PlayableEpisode("e1", 1, 1f),
            PlayableEpisode("e2", 1, Float.NaN),
        )
        assertEquals(listOf("e1", "e2"), orderedEpisodes(episodes).map { it.id })

        val vf = link("vf", Quality.Q720, AudioLang.VF)
        val groups = playbackLanguageGroups(listOf(vf, vf, link("vostfr", Quality.Q720)))
        assertEquals(1, groups.first { it.first == AudioLang.VF }.second.size)
    }
}
