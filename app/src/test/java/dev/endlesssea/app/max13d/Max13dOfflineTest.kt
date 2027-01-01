package dev.endlesssea.app.max13d

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.local.OfflineInventory
import org.junit.Test

/** §max13d : audit hors-ligne, planificateurs, préflight, journal. */
class Max13dOfflineTest {

    private fun item(
        id: String,
        status: String = "COMPLETED",
        bytes: Long = 100L,
        createdAt: Long = 1_000L,
        uri: String = "file:///dl/$id.mkv",
        episodeId: String? = "ep-$id",
        seriesKey: String = "s1",
        title: String = "Épisode $id",
        subs: Boolean = true,
        sha: Boolean = true,
        fraction: Float = 1f,
        quality: String = "1080p",
    ) = DlItem(
        id = id, title = title, seriesKey = seriesKey, seriesTitle = "Série",
        status = status, totalBytes = bytes, fraction = fraction,
        createdAt = createdAt, targetUri = uri, episodeId = episodeId,
        quality = quality, hasLocalSubtitles = subs, hasSha256 = sha, error = null,
    )

    @Test
    fun `audit counts only readable completed as ready`() {
        val audit = OfflineAuditEngine.audit(
            listOf(
                item("a"),
                item("b", uri = ""),
                item("c", uri = "file:///dl/c.mkv.part", subs = false, sha = false),
                item("d", status = "QUEUED", bytes = 0L, fraction = 0f),
                item("e", status = "FAILED"),
            ),
            nowMs = 2_000L, staleAfterDays = 0, freeBytes = 10_000_000_000L,
        )
        assertThat(audit.readyCount).isEqualTo(1)
        assertThat(audit.readinessScore).isEqualTo(33)
        assertThat(audit.issues[AuditIssue.MISSING_URI]).isEqualTo(1)
        assertThat(audit.issues[AuditIssue.PARTIAL_FILE]).isEqualTo(1)
        assertThat(audit.issues[AuditIssue.NO_LOCAL_SUBTITLES]).isEqualTo(1)
        assertThat(audit.pendingCount).isEqualTo(1)
        // Taille inconnue en attente : estimation par qualité, jamais 0.
        assertThat(audit.pendingRemainingBytes).isGreaterThan(0L)
        assertThat(audit.failedCount).isEqualTo(1)
    }

    @Test
    fun `audit flags stale only when threshold chosen`() {
        val old = item("old", createdAt = 1L)
        val now = 200L * 86_400_000L
        assertThat(
            OfflineAuditEngine.audit(listOf(old), now, 0, 0L).staleIds,
        ).isEmpty()
        assertThat(
            OfflineAuditEngine.audit(listOf(old), now, 90, 0L).staleIds,
        ).containsExactly("old")
    }

    @Test
    fun `duplicates keep newest and never propose pinned`() {
        val items = listOf(
            item("old", episodeId = "ep1", createdAt = 1L, bytes = 500L),
            item("new", episodeId = "ep1", createdAt = 2L, bytes = 300L),
            item("other", episodeId = "ep2"),
        )
        val proposal = DuplicatePlanner.propose(items, emptySet())
        assertThat(proposal.ids).containsExactly("old")
        assertThat(proposal.releasableBytes).isEqualTo(500L)
        assertThat(DuplicatePlanner.propose(items, setOf("old")).ids).isEmpty()
    }

    @Test
    fun `duplicates by normalized title without episode id`() {
        val items = listOf(
            item("a", episodeId = null, title = "L'Épisode !", createdAt = 1L),
            item("b", episodeId = null, title = "l episode", createdAt = 2L),
        )
        assertThat(DuplicatePlanner.propose(items, emptySet()).ids)
            .containsExactly("a")
    }

    @Test
    fun `quota proposes oldest first until under quota, pinned excluded`() {
        val items = listOf(
            item("a", bytes = 400L, createdAt = 1L),
            item("b", bytes = 400L, createdAt = 2L),
            item("c", bytes = 400L, createdAt = 3L),
        )
        assertThat(QuotaPlanner.propose(items, 0L, emptySet()).ids).isEmpty()
        assertThat(QuotaPlanner.propose(items, 800L, emptySet()).ids)
            .containsExactly("a")
        assertThat(QuotaPlanner.propose(items, 800L, setOf("a")).ids)
            .containsExactly("b")
        assertThat(QuotaPlanner.propose(items, 5_000L, emptySet()).ids).isEmpty()
    }

    @Test
    fun `keep next per series keeps earliest upcoming episodes`() {
        val items = (1..5).map { item("e$it", createdAt = it.toLong()) } +
            item("film", seriesKey = "film", createdAt = 1L)
        val proposal = KeepNextPlanner.propose(items, 2, emptySet())
        assertThat(proposal.ids).containsExactly("e3", "e4", "e5").inOrder()
        assertThat(KeepNextPlanner.propose(items, 0, emptySet()).ids).isEmpty()
        assertThat(KeepNextPlanner.propose(items, 2, setOf("e1")).ids)
            .containsExactly("e3", "e4", "e5").inOrder()
    }

    @Test
    fun `trip pack fits smallest remaining first within budget and free space`() {
        val items = listOf(
            item("big", status = "QUEUED", bytes = 900L, fraction = 0f),
            item("small", status = "PAUSED", bytes = 100L, fraction = 0.5f),
            item("mid", status = "QUEUED", bytes = 300L, fraction = 0f),
            item("done", status = "COMPLETED"),
        )
        val plan = TripPackPlanner.plan(items, budgetBytes = 400L, freeBytes = 10_000L)
        assertThat(plan.orderedIds).containsExactly("small", "mid").inOrder()
        assertThat(plan.skippedIds).containsExactly("big")
        // L'espace libre réel borne aussi le budget.
        val capped = TripPackPlanner.plan(items, budgetBytes = 10_000L, freeBytes = 60L)
        assertThat(capped.orderedIds).containsExactly("small")
        assertThat(TripPackPlanner.plan(items, 0L, 10_000L).orderedIds).isEmpty()
    }

    @Test
    fun `preflight explains blockers`() {
        val strict = DownloadPreflight.check(
            pendingCount = 2, pendingRemainingBytes = 100L, freeBytes = 1_000L,
            strictOffline = true, networkConnected = false,
            unmeteredWifi = false, wifiOnly = true,
        )
        assertThat(strict.canStart).isFalse()
        assertThat(strict.blockers).contains(PreflightBlocker.STRICT_OFFLINE)

        val mobile = DownloadPreflight.check(
            pendingCount = 1, pendingRemainingBytes = 100L, freeBytes = 1_000L,
            strictOffline = false, networkConnected = true,
            unmeteredWifi = false, wifiOnly = true,
        )
        assertThat(mobile.blockers)
            .containsExactly(PreflightBlocker.WIFI_ONLY_BUT_MOBILE)

        val ok = DownloadPreflight.check(
            pendingCount = 1, pendingRemainingBytes = 100L, freeBytes = 1_000L,
            strictOffline = false, networkConnected = true,
            unmeteredWifi = true, wifiOnly = true,
        )
        assertThat(ok.canStart).isTrue()
        assertThat(DownloadPreflight.etaSeconds(1_000L, 100L)).isEqualTo(10L)
        assertThat(DownloadPreflight.etaSeconds(1_000L, 0L)).isEqualTo(-1L)
    }

    @Test
    fun `journal codec round trips, sanitizes and caps`() {
        val entries = listOf(
            JournalEntry(1L, "pause", "Titre\tavec\nsauts"),
            JournalEntry(2L, "retry", "Autre"),
        )
        val decoded = DownloadJournalCodec.decode(DownloadJournalCodec.encode(entries))
        assertThat(decoded).hasSize(2)
        assertThat(decoded[0].title).doesNotContain("\t")
        assertThat(DownloadJournalCodec.decode("garbage\n\n3\tok\tTitre"))
            .containsExactly(JournalEntry(3L, "ok", "Titre"))
        val many = (1..300).map { JournalEntry(it.toLong(), "a", "t$it") }
        assertThat(DownloadJournalCodec.decode(DownloadJournalCodec.encode(many)))
            .hasSize(DownloadJournalCodec.MAX_ENTRIES)
    }

    @Test
    fun `inventory is portable text without private paths`() {
        val text = OfflineInventory.build(
            listOf(
                OfflineInventory.Entry("Série", "S01E02", 700_000_000L, true),
                OfflineInventory.Entry("Série", "S01E01", 650_000_000L, false),
            ),
        )
        assertThat(text).contains("2 fichiers")
        assertThat(text.indexOf("S01E01")).isLessThan(text.indexOf("S01E02"))
        assertThat(text).doesNotContain("file://")
        assertThat(OfflineInventory.build(emptyList())).contains("aucun")
    }
}
