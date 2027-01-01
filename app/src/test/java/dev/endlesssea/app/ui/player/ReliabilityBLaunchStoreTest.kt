package dev.endlesssea.app.ui.player

import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityBLaunchStoreTest {

    @After fun reset() {
        PlayerLaunchStore.consume()
        PlayerLaunchStore.consumePrivate()
        PlayerLaunchStore.clearSession()
        PlayerLaunchStore.setQueue(emptyList(), -1)
        PlayerLaunchStore.resolver = null
    }

    private fun link(server: String) = VideoLink(
        url = "https://example.test/$server",
        streamType = StreamType.DIRECT_FILE,
        server = server,
    )

    @Test fun privateFlagIsStickyAndCapturedIntoLaunch() {
        // Chemin fiche : « lecture privée » pose true, puis le chemin
        // normal réaffecte la préférence globale (false) avant set().
        PlayerLaunchStore.privateWatch = true
        PlayerLaunchStore.privateWatch = false
        PlayerLaunchStore.set("Ep", "show", "e1", listOf(link("A")), 0)
        val launch = PlayerLaunchStore.consumePending()
        assertTrue(launch!!.privateWatch)
        // Capturé puis effacé : le lancement suivant n'est pas privé.
        assertFalse(PlayerLaunchStore.privateWatch)
        PlayerLaunchStore.set("Ep2", "show", "e2", listOf(link("A")), 0)
        assertFalse(PlayerLaunchStore.consumePending()!!.privateWatch)
    }

    @Test fun matchingQueueItemReceivesFreshLinksAndMarkers() {
        PlayerLaunchStore.setQueue(
            listOf(
                PlayerLaunchStore.QueueItem("One", "e1", mediaId = "show"),
                PlayerLaunchStore.QueueItem("Two", "e2", mediaId = "show"),
            ),
            0,
        )
        PlayerLaunchStore.resolver = null
        PlayerLaunchStore.set(
            "Two", "show", "e2", listOf(link("B")), 0,
            markers = PlayerLaunchStore.SkipMarkers(introStartSec = 5, introEndSec = 85),
        )
        assertEquals(1, PlayerLaunchStore.queueIndex)
        val item = PlayerLaunchStore.queue[1]
        assertEquals(listOf("B"), item.links.map { it.server })
        assertEquals(85, item.markers.introEndSec)
        PlayerLaunchStore.consumePending()
    }

    @Test fun clearSessionReleasesQueueAndResolverButKeepsPendingLaunch() {
        PlayerLaunchStore.setQueue(
            listOf(PlayerLaunchStore.QueueItem("One", "e1", mediaId = "show")),
            0,
        )
        PlayerLaunchStore.resolver = { emptyList() }
        PlayerLaunchStore.clearSession()
        assertTrue(PlayerLaunchStore.queue.isEmpty())
        assertEquals(-1, PlayerLaunchStore.queueIndex)
        assertNull(PlayerLaunchStore.resolver)

        // Double lancement pendant la fermeture : le lancement en attente
        // (prochaine session) ne doit pas être effacé.
        PlayerLaunchStore.set("Next", "show2", "e9", listOf(link("A")), 0)
        PlayerLaunchStore.clearSession()
        assertTrue(PlayerLaunchStore.hasPendingLaunch())
        assertEquals("e9", PlayerLaunchStore.consumePending()?.episodeId)
    }

    @Test fun autoAdvanceGateReleaseAllowsExplicitRetry() {
        val gate = PlaybackAutoAdvanceGate()
        assertEquals(1, gate.nextIndex(generation = 7, queueSize = 3, currentIndex = 0, loading = false))
        // Échec de résolution : génération rendue, relance possible.
        gate.release(7)
        assertEquals(1, gate.nextIndex(generation = 7, queueSize = 3, currentIndex = 0, loading = false))
        // Sans release, le doublon reste bloqué.
        assertNull(gate.nextIndex(generation = 7, queueSize = 3, currentIndex = 1, loading = false))
        // Release d'une autre génération : sans effet.
        gate.release(99)
        assertNull(gate.nextIndex(generation = 7, queueSize = 3, currentIndex = 1, loading = false))
    }

    @Test fun chaptersAreClampedToDuration() {
        val chapters = buildMedia3Chapters(
            skipSegments = emptyList(),
            introStartSec = 10,
            introEndSec = 90,
            outroStartSec = 1_400,
            durationMs = 1_440_000L,
        )
        assertEquals(2, chapters.size)
        assertEquals(1_440_000L, chapters.last().endMs)
        // Outro au-delà de la durée : chapitre écarté, pas étendu.
        val beyond = buildMedia3Chapters(emptyList(), null, null, 2_000, 1_440_000L)
        assertTrue(beyond.isEmpty())
    }

    @Test fun scriptSeekIsBounded() {
        val action = parsePlayerScriptCommand("seek 999999999")
        assertEquals(PlayerScriptAction.Seek(86_400), action)
    }
}
