package dev.endlesssea.app.ui.player

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Test

class PlaybackFallbackTest {
    @Test fun choosesNextUntriedCandidateAndWraps() {
        assertThat(nextFallbackIndex(4, 1, setOf(1, 2))).isEqualTo(3)
        assertThat(nextFallbackIndex(4, 3, setOf(3))).isEqualTo(0)
    }

    @Test fun stopsWhenEveryCandidateWasAttempted() {
        assertThat(nextFallbackIndex(3, 2, setOf(0, 1, 2))).isNull()
        assertThat(nextFallbackIndex(1, 0, setOf(0))).isNull()
    }

    @Test fun failureSummaryContainsOnlyDistinctServerNames() {
        val links = listOf(
            link("Alpha", "/signed-a?token=secret"),
            link("alpha", "/signed-b?token=other"),
            link("Beta", "/signed-c?token=hidden"),
        )

        val summary = attemptedServersSummary(links, setOf(0, 1, 2, 99))

        assertThat(summary).isEqualTo("Alpha, Beta")
        assertThat(summary).doesNotContain("token")
        assertThat(summary).doesNotContain("https://")
    }

    @Test fun lateVerifiedCandidatesAreMergedWithoutSecretsInIdentity() {
        PlayerLaunchStore.set("Episode", "media", "episode", listOf(link("A", "/a")), 0)

        PlayerLaunchStore.offerCandidates(
            "media",
            "episode",
            listOf(link("A", "/a"), link("B", "/b")),
        )

        val launch = PlayerLaunchStore.consumePending()
        assertThat(launch!!.links.map { it.server }).containsExactly("A", "B").inOrder()
    }

    private fun link(server: String, path: String) = VideoLink(
        url = "https://example.test$path",
        streamType = StreamType.DIRECT_FILE,
        server = server,
    )
}
