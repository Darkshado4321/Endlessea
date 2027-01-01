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

    @Test
    fun `duplicate declared names include their stable id`() {
        val servers = listOf(ServerRef("north", "Mirror"), ServerRef("south", "Mirror"))
        assertThat(declaredServerDisplayName(servers.first(), servers)).isEqualTo("Mirror · north")
        assertThat(declaredServerDisplayName(servers.last(), servers)).isEqualTo("Mirror · south")
    }

    @Test
    fun `resolution progress counts each stream state by server`() {
        val links = listOf(
            VideoLink("https://a.test", StreamType.HLS, server = "Mirror"),
            VideoLink("https://b.test", StreamType.HLS, server = "Mirror"),
            VideoLink("https://c.test", StreamType.HLS, server = "Direct"),
        )
        val progress = serverResolutionProgress(
            links,
            mapOf(
                "https://a.test" to StreamVerification.VERIFIED,
                "https://b.test" to StreamVerification.VERIFYING,
                "https://c.test" to StreamVerification.REJECTED,
            ),
        )
        assertThat(progress).containsExactly(
            ServerResolutionProgress(
                "Mirror", listOf("a.test", "b.test"), extracted = 0, verifying = 1, verified = 1, rejected = 0,
            ),
            ServerResolutionProgress(
                "Direct", listOf("c.test"), extracted = 0, verifying = 0, verified = 0, rejected = 1,
            ),
        ).inOrder()
        assertThat(serverResolutionPhase(progress)).isEqualTo(ServerResolutionPhase.READY)
    }

    @Test
    fun `resolution phase distinguishes extraction from verification`() {
        assertThat(serverResolutionPhase(emptyList())).isEqualTo(ServerResolutionPhase.EXTRACTION)
        assertThat(
            serverResolutionPhase(
                listOf(ServerResolutionProgress("Mirror", emptyList(), 1, 0, 0, 0)),
            ),
        ).isEqualTo(ServerResolutionPhase.VERIFICATION)
    }

    @Test
    fun `server options merge casing variants and expose safe origins`() {
        val links = listOf(
            VideoLink("https://www.cdn-one.test/a.m3u8?token=secret", StreamType.HLS, server = "Mirror"),
            VideoLink("https://cdn-two.test/b.m3u8", StreamType.HLS, server = " mirror "),
        )
        val options = serverOptions(links, emptyList())
        assertThat(options).hasSize(1)
        assertThat(options.single().server).isEqualTo("Mirror")
        assertThat(options.single().origins).containsExactly("cdn-one.test", "cdn-two.test").inOrder()
        assertThat(options.single().origins.joinToString()).doesNotContain("secret")
    }

    @Test
    fun `non network links do not invent an origin`() {
        val links = listOf(VideoLink("content://library/video/1", StreamType.DIRECT_FILE, server = "Local"))
        assertThat(streamOrigins(links)).isEmpty()
    }
}
