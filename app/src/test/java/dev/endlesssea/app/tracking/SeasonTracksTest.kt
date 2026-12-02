package dev.endlesssea.app.tracking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SeasonTracksTest {
    @Test
    fun twoSeasonsStaySeparate() {
        val raw = SeasonTracks.write(
            listOf(
                SeasonTrack(1, "ANILIST", "10", "Saison 1", progress = 4, total = 12),
                SeasonTrack(2, "ANILIST", "20", "Saison 2", progress = 1, total = 13),
            ),
        )
        val parsed = SeasonTracks.parse(raw)
        assertThat(parsed.map { it.season to it.remoteId }).containsExactly(1 to "10", 2 to "20").inOrder()
        assertThat(parsed[0].progress).isEqualTo(4)
    }

    @Test
    fun aBrokenPayloadDoesNotInventALink() {
        assertThat(SeasonTracks.parse("not-json")).isEmpty()
        assertThat(SeasonTracks.parse("[{\"season\":0,\"remoteId\":\"1\",\"service\":\"ANILIST\"}]")).isEmpty()
    }
}
