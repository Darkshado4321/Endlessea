package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * §es-111/112/120 (tranche 4) — file déclarative, borne de connexions
 * par hôte (test compteur) et débit global.
 */
class DownloadQueueAndLimitsTest {

    private fun task(
        id: String,
        status: String = "QUEUED",
        priority: Int = 0,
        createdAt: Long = 0L,
        host: String = "cdn.test",
        error: String? = null,
        scheduledAt: Long? = null,
        hasEpisode: Boolean = true,
    ) = QueueTask(id, status, priority, createdAt, host, error, scheduledAt, hasEpisode)

    // ------------------------------------------------------------ file déclarative

    @Test
    fun `queue state is derived from room rows in priority order`() {
        val state = deriveQueue(
            listOf(
                task("b", priority = 10, createdAt = 2),
                task("a", priority = 10, createdAt = 1),
                task("c", priority = 30, createdAt = 3),
                task("done", status = "COMPLETED"),
                task("paused", status = "PAUSED", error = "user"),
                task("later", status = "PAUSED", scheduledAt = 999L),
                task("failed", status = "FAILED", error = "HTTP 500"),
            ),
            runningIds = setOf("c"),
        )
        assertThat(state.running.map { it.id }).containsExactly("c")
        assertThat(state.waiting.map { it.id }).containsExactly("a", "b").inOrder()
        assertThat(state.waitingPosition("b")).isEqualTo(2)
        assertThat(state.paused.map { it.id }).containsExactly("paused")
        assertThat(state.scheduled.map { it.id }).containsExactly("later")
        assertThat(state.failed.map { it.id }).containsExactly("failed")
        assertThat(state.completed.map { it.id }).containsExactly("done")
    }

    @Test
    fun `after process death downloading rows fall back to waiting`() {
        val rows = listOf(
            task("x", status = "DOWNLOADING", priority = 5),
            task("y", status = "PROBING", priority = 1),
        )
        // Aucun job vivant : même dérivation, file cohérente sans écriture.
        val state = deriveQueue(rows, runningIds = emptySet())
        assertThat(state.running).isEmpty()
        assertThat(state.waiting.map { it.id }).containsExactly("x", "y").inOrder()
    }

    @Test
    fun `next to start respects priority global cap and per host cap`() {
        val waiting = listOf(
            task("a1", priority = 40, host = "a.test"),
            task("a2", priority = 30, host = "a.test"),
            task("a3", priority = 20, host = "a.test"),
            task("b1", priority = 10, host = "b.test"),
        )
        val picked = nextToStart(waiting, running = emptyList(), maxTasks = 3) { 2 }
        // a3 bloquée par son hôte, b1 remplit le créneau.
        assertThat(picked.map { it.id }).containsExactly("a1", "a2", "b1").inOrder()
    }

    @Test
    fun `next to start counts already running tasks`() {
        val waiting = listOf(task("w1", priority = 9), task("w2", priority = 8))
        val running = listOf(task("r1", status = "DOWNLOADING"))
        assertThat(nextToStart(waiting, running, maxTasks = 1) { 3 }).isEmpty()
        assertThat(
            nextToStart(waiting, running, maxTasks = 2) { 3 }.map { it.id },
        ).containsExactly("w1")
    }

    @Test
    fun `reorder produces dense persisted priorities`() {
        val priorities = reorderPriorities(listOf("a", "b", "c"), movedId = "c", targetIndex = 0)
        assertThat(priorities).containsExactly("c", 30, "a", 20, "b", 10)
        assertThat(reorderPriorities(listOf("a"), movedId = "inconnu", targetIndex = 0)).isEmpty()
        // Index hors bornes borné, jamais de corruption.
        assertThat(reorderPriorities(listOf("a", "b"), "a", 99))
            .containsExactly("b", 20, "a", 10)
    }

    @Test
    fun `recovery rules after process death`() {
        val now = 1_000L
        assertThat(recoverableAfterProcessDeath(
            task("u", status = "PAUSED", error = "user"), now, hasLinkRefresher = true,
        )).isFalse()
        assertThat(recoverableAfterProcessDeath(
            task("w", status = "PAUSED", error = "wifi_wait"), now, hasLinkRefresher = true,
        )).isTrue()
        assertThat(recoverableAfterProcessDeath(
            task("s", status = "PAUSED", error = "off_peak_wait", scheduledAt = 2_000L),
            now, hasLinkRefresher = true,
        )).isFalse()
        // Lien expiré régénérable seulement si un refresher et un épisode existent.
        assertThat(recoverableAfterProcessDeath(
            task("e", status = "FAILED", error = "HTTP 403"), now, hasLinkRefresher = true,
        )).isTrue()
        assertThat(recoverableAfterProcessDeath(
            task("e", status = "FAILED", error = "HTTP 403"), now, hasLinkRefresher = false,
        )).isFalse()
        assertThat(recoverableAfterProcessDeath(
            task("i", status = "FAILED", error = "integrity:size mismatch"), now, true,
        )).isFalse()
    }

    @Test
    fun `segment table must match the probed size after link refresh`() {
        assertThat(segmentTableMatchesProbe(1_000L, 1_000L)).isTrue()
        assertThat(segmentTableMatchesProbe(1_000L, 2_000L)).isFalse()
        assertThat(segmentTableMatchesProbe(1_000L, -1L)).isTrue()
        assertThat(segmentTableMatchesProbe(0L, 2_000L)).isTrue()
    }

    // ------------------------------------------------------------ borne par hôte

    @Test
    fun `host gate counter never exceeds the cap`() {
        val gate = HostConnectionGate()
        assertThat(gate.tryAcquire("cdn.test", cap = 2)).isTrue()
        assertThat(gate.tryAcquire("CDN.TEST", cap = 2)).isTrue()
        assertThat(gate.tryAcquire("cdn.test", cap = 2)).isFalse()
        assertThat(gate.inFlight("cdn.test")).isEqualTo(2)
        // Autre hôte indépendant, hôte inconnu non borné.
        assertThat(gate.tryAcquire("autre.test", cap = 2)).isTrue()
        assertThat(gate.tryAcquire("", cap = 1)).isTrue()
        gate.release("cdn.test")
        assertThat(gate.tryAcquire("cdn.test", cap = 2)).isTrue()
    }

    @Test
    fun `segments in parallel stay under the aimd cap`() = runBlocking {
        val gate = HostConnectionGate()
        val aimd = HostConcurrencyController()
        // Un 429 a déjà divisé le plafond : 8 -> 4 connexions max.
        aimd.recordFailure("cdn.test", baseCap = 8)
        val cap = aimd.effectiveLimit("cdn.test", baseCap = 8)
        assertThat(cap).isEqualTo(4)
        val concurrent = AtomicInteger(0)
        val peak = AtomicInteger(0)
        (1..24).map {
            async {
                gate.withPermit("https://cdn.test/segment-$it.ts", { cap }) {
                    val now = concurrent.incrementAndGet()
                    peak.updateAndGet { old -> maxOf(old, now) }
                    delay(10)
                    concurrent.decrementAndGet()
                }
            }
        }.awaitAll()
        assertThat(peak.get()).isAtMost(cap)
        assertThat(gate.inFlight("cdn.test")).isEqualTo(0)
    }

    @Test
    fun `per host connection cap is derived and hard bounded`() {
        assertThat(DownloadParallelism(tasks = 2, parts = 4, perSource = 3).perHostConnections)
            .isEqualTo(12)
        assertThat(DownloadParallelism(tasks = 64, parts = 64, perSource = 64).perHostConnections)
            .isEqualTo(MAX_PER_HOST_CONNECTIONS)
        assertThat(DownloadParallelism(tasks = 1, parts = 1, perSource = 1).perHostConnections)
            .isEqualTo(1)
    }

    // ------------------------------------------------------------ débit global

    @Test
    fun `global throttle reserves across consumers`() {
        var now = 0L
        val throttle = GlobalDownloadThrottle({ 1_000L }) { now }
        // Rafale d'une seconde : les premiers 1000 octets passent sans attente,
        // quel que soit le consommateur (tâche/moteur) qui les réserve.
        assertThat(throttle.reserveWaitMs(600)).isEqualTo(0L)
        assertThat(throttle.reserveWaitMs(400)).isEqualTo(0L)
        assertThat(throttle.reserveWaitMs(500)).isEqualTo(500L)
        assertThat(throttle.reserveWaitMs(500)).isEqualTo(1_000L)
        now = 2_000L
        assertThat(throttle.reserveWaitMs(1_000)).isEqualTo(0L)
    }

    @Test
    fun `global throttle unlimited and dynamic rate`() {
        var rate = 0L
        val throttle = GlobalDownloadThrottle({ rate }) { 0L }
        assertThat(throttle.reserveWaitMs(10_000_000)).isEqualTo(0L)
        rate = 1_000L
        assertThat(throttle.reserveWaitMs(2_000)).isEqualTo(1_000L)
        rate = 0L
        assertThat(throttle.reserveWaitMs(2_000)).isEqualTo(0L)
    }
}
