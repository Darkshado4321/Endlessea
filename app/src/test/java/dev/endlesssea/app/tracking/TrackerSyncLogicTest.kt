package dev.endlesssea.app.tracking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §p6-suivi : décisions de synchronisation, file hors ligne, conflits. */
class TrackerSyncLogicTest {

    private fun state(progress: Int, status: String = "WATCHING") =
        TrackerSyncLogic.State(progress, status)

    @Test
    fun `only local diverged pushes, only remote diverged pulls`() {
        assertThat(
            TrackerSyncLogic.decide(state(5), state(3), state(3), localPending = true),
        ).isEqualTo(TrackerSyncLogic.Decision.Push)
        assertThat(
            TrackerSyncLogic.decide(state(3), state(5), state(3), localPending = false),
        ).isEqualTo(TrackerSyncLogic.Decision.Pull)
        assertThat(
            TrackerSyncLogic.decide(state(5), state(5), state(3), localPending = true),
        ).isEqualTo(TrackerSyncLogic.Decision.InSync)
    }

    @Test
    fun `both diverged is a conflict, never a silent overwrite`() {
        assertThat(
            TrackerSyncLogic.decide(state(5), state(7), state(3), localPending = true),
        ).isEqualTo(TrackerSyncLogic.Decision.Conflict)
        // Même progression, statuts divergents des deux côtés : conflit aussi.
        assertThat(
            TrackerSyncLogic.decide(
                state(5, "COMPLETED"), state(5, "DROPPED"), state(5), localPending = true,
            ),
        ).isEqualTo(TrackerSyncLogic.Decision.Conflict)
    }

    @Test
    fun `without baseline pending local against different remote conflicts`() {
        assertThat(
            TrackerSyncLogic.decide(state(5), state(7), null, localPending = true),
        ).isEqualTo(TrackerSyncLogic.Decision.Conflict)
        assertThat(
            TrackerSyncLogic.decide(state(5), state(7), null, localPending = false),
        ).isEqualTo(TrackerSyncLogic.Decision.Pull)
        assertThat(
            TrackerSyncLogic.decide(state(5), null, null, localPending = true),
        ).isEqualTo(TrackerSyncLogic.Decision.Push)
    }

    @Test
    fun `mutation queue coalesces per title and backs off`() {
        fun mutation(progress: Int, at: Long) = TrackerMutation(
            mediaId = "m1", service = "ANILIST", remoteId = "42", title = "Titre",
            progress = progress, status = "WATCHING", queuedAtMs = at,
        )
        var queue = TrackerMutationQueueLogic.enqueue(emptyList(), mutation(3, 100))
        queue = TrackerMutationQueueLogic.enqueue(queue, mutation(4, 200))
        assertThat(queue).hasSize(1)
        assertThat(queue.single().progress).isEqualTo(4)
        assertThat(queue.single().coalesced).isEqualTo(1)
        assertThat(queue.single().queuedAtMs).isEqualTo(100)

        queue = TrackerMutationQueueLogic.recordFailure(queue, "m1", nowMs = 1_000)
        assertThat(queue.single().attempts).isEqualTo(1)
        assertThat(queue.single().nextRetryAtMs).isGreaterThan(1_000)
        assertThat(TrackerMutationQueueLogic.due(queue, nowMs = 1_000)).isEmpty()
        assertThat(
            TrackerMutationQueueLogic.due(queue, nowMs = Long.MAX_VALUE / 2),
        ).hasSize(1)
        assertThat(TrackerSyncLogic.retryDelayMs(100))
            .isEqualTo(30L * 60_000L)
    }

    @Test
    fun `conflict and mutation json round trip`() {
        val conflict = TrackerConflict(
            mediaId = "m1", service = "ANILIST", remoteId = "42", title = "Titre",
            localProgress = 5, localStatus = "WATCHING",
            remoteProgress = 7, remoteStatus = "WATCHING", detectedAtMs = 123,
        )
        assertThat(TrackerConflict.fromJson(conflict.toJson())).isEqualTo(conflict)
        val mutation = TrackerMutation(
            mediaId = "m1", service = "MAL", remoteId = "7", title = "Titre",
            progress = 5, status = "WATCHING", queuedAtMs = 100,
            attempts = 2, nextRetryAtMs = 500, coalesced = 3,
        )
        assertThat(TrackerMutation.fromJson(mutation.toJson())).isEqualTo(mutation)
    }
}
