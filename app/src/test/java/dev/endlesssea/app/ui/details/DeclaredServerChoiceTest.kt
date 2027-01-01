package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.ServerRef
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Test

class DeclaredServerChoiceTest {
    @Test
    fun `declared servers are cleaned before being shown`() {
        val options = declaredServerOptions(
            listOf(
                ServerRef("vid", "VidCloud"),
                ServerRef("vid", "Duplicate"),
                ServerRef("", "Filemoon"),
                ServerRef("", ""),
            ),
        )
        assertThat(options.map { it.name }).containsExactly("VidCloud", "Filemoon").inOrder()
    }

    @Test
    fun `chosen declared server selects its resolved link`() {
        val links = listOf(
            VideoLink("https://a.test", StreamType.HLS, server = "Filemoon"),
            VideoLink("https://b.test", StreamType.HLS, server = "VidCloud 1080p"),
        )
        assertThat(preferredServerLinkIndex(links, ServerRef("vidcloud", "VidCloud"))).isEqualTo(1)
    }

    @Test
    fun `missing server safely falls back to first link`() {
        val links = listOf(VideoLink("https://a.test", StreamType.HLS, server = "Other"))
        assertThat(preferredServerLinkIndex(links, ServerRef("wanted", "Wanted"))).isEqualTo(0)
    }
}
