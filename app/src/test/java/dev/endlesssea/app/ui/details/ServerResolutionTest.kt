package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Test

class ServerResolutionTest {
    @Test
    fun resolutionsStayWithTheirServerAndHighestFirst() {
        val links = listOf(
            link("A", Quality.Q720),
            link("A", Quality.Q1080),
            link("B", Quality.Q480),
            link("", Quality.Q720),
        )
        assertThat(serverResolutions(links)).containsExactly("A", "1080p · 720p", "B", "480p")
        assertThat(episodeServerLine(links)).contains("A 1080p/720p")
        assertThat(episodeServerLine(links)).contains("B 480p")
    }

    private fun link(server: String, quality: Quality) = VideoLink(
        url = "https://example.com/$server-${quality.label}",
        streamType = StreamType.DIRECT_FILE,
        quality = quality,
        server = server,
    )
}
