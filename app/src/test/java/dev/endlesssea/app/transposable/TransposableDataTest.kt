package dev.endlesssea.app.transposable

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier-G — tests purs (fusion sauvegarde, migration en masse,
 * historique/série, notifications, fiabilité sources). Écrits, non lancés.
 */
class TransposableDataTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun entry(
        id: String,
        updatedDaysAgo: Long,
        hash: String,
        union: Map<String, Set<String>> = emptyMap(),
    ) = MergeEntry(
        id = id, section = BackupSectionKind.LIBRARY,
        updatedAtMs = now - updatedDaysAgo * day, contentHash = hash,
        unionFields = union, label = id,
    )

    @Test
    fun `backup sections pull their dependencies`() {
        val selection = BackupSectionSelection(setOf(BackupSectionKind.HISTORY)).normalized()
        assertThat(selection.selected).containsExactly(
            BackupSectionKind.HISTORY, BackupSectionKind.LIBRARY,
        )
        val withoutLibrary = BackupSectionSelection.all().without(BackupSectionKind.LIBRARY)
        assertThat(withoutLibrary.selected).doesNotContain(BackupSectionKind.HISTORY)
        assertThat(withoutLibrary.selected).contains(BackupSectionKind.APP_SETTINGS)
    }

    @Test
    fun `merge adds updates and unions categories`() {
        val local = listOf(
            entry("a", updatedDaysAgo = 10, hash = "old", union = mapOf("categories" to setOf("perso"))),
            entry("b", updatedDaysAgo = 1, hash = "same"),
        )
        val incoming = listOf(
            entry("a", updatedDaysAgo = 1, hash = "new", union = mapOf("categories" to setOf("famille"))),
            entry("b", updatedDaysAgo = 1, hash = "same"),
            entry("c", updatedDaysAgo = 1, hash = "fresh"),
        )
        val result = BackupMergePlanner.merge(local, incoming)
        assertThat(result.preview.added).isEqualTo(1)
        assertThat(result.preview.updated).isEqualTo(1)
        assertThat(result.preview.unchanged).isEqualTo(1)
        val a = result.merged.first { it.id == "a" }
        assertThat(a.contentHash).isEqualTo("new")
        assertThat(a.unionFields["categories"]).containsExactly("perso", "famille")
    }

    @Test
    fun `tombstone only deletes when newer than data`() {
        val local = listOf(entry("a", updatedDaysAgo = 1, hash = "h"))
        val oldTomb = Tombstone("a", BackupSectionKind.LIBRARY, deletedAtMs = now - 5 * day)
        val kept = BackupMergePlanner.merge(local, emptyList(), listOf(oldTomb))
        assertThat(kept.merged.map { it.id }).containsExactly("a")
        assertThat(kept.preview.deleted).isEqualTo(0)

        val newTomb = Tombstone("a", BackupSectionKind.LIBRARY, deletedAtMs = now)
        val deleted = BackupMergePlanner.merge(local, emptyList(), listOf(newTomb))
        assertThat(deleted.merged).isEmpty()
        assertThat(deleted.preview.deleted).isEqualTo(1)
        assertThat(deleted.retainedTombstones).containsExactly(newTomb)
    }

    @Test
    fun `equal timestamps keep local and flag conflict`() {
        val local = listOf(entry("a", updatedDaysAgo = 1, hash = "local"))
        val incoming = listOf(entry("a", updatedDaysAgo = 1, hash = "incoming"))
        val result = BackupMergePlanner.merge(local, incoming)
        assertThat(result.merged.single().contentHash).isEqualTo("local")
        assertThat(result.preview.conflicts).isEqualTo(1)
    }

    @Test
    fun `unselected sections are untouched`() {
        val local = listOf(
            MergeEntry("s", BackupSectionKind.APP_SETTINGS, now, "local"),
        )
        val incoming = listOf(
            MergeEntry("s", BackupSectionKind.APP_SETTINGS, now + day, "incoming"),
        )
        val result = BackupMergePlanner.merge(
            local, incoming, selection = BackupSectionSelection.libraryOnly(),
        )
        assertThat(result.merged.single().contentHash).isEqualTo("local")
    }

    @Test
    fun `mass migration auto accepts clear match and reviews ambiguous`() {
        val entry = MigrationSourceEntry(
            mediaId = "old:1", title = "Frieren", type = "ANIME",
            year = 2023, episodeCount = 28,
        )
        val clear = MigrationCandidate(
            mediaId = "new:9", title = "Frieren", sourceId = "ext-b",
            type = "ANIME", year = 2023, episodeCount = 28, sourceReliability = 0.9,
        )
        val plan = MassMigrationPlanner.plan(
            listOf(entry), mapOf("old:1" to listOf(clear)),
        )
        assertThat(plan.autoAccepted).hasSize(1)

        val twin = clear.copy(mediaId = "new:10", sourceId = "ext-c")
        val ambiguous = MassMigrationPlanner.plan(
            listOf(entry), mapOf("old:1" to listOf(clear, twin)),
        )
        assertThat(ambiguous.needsReview).hasSize(1)

        val none = MassMigrationPlanner.plan(listOf(entry), emptyMap())
        assertThat(none.noMatch).hasSize(1)
    }

    @Test
    fun `title similarity ignores season suffix and accents`() {
        assertThat(
            MassMigrationPlanner.titleSimilarity(
                listOf("L'Attaque des Titans Saison 2"),
                listOf("l attaque des titans"),
            ),
        ).isGreaterThan(0.8)
        assertThat(
            MassMigrationPlanner.titleSimilarity(listOf("Frieren"), listOf("Naruto")),
        ).isLessThan(0.5)
    }

    @Test
    fun `merge duplicates keeps best of each`() {
        val a = MigrationSourceEntry(
            "ext-a:1", "Frieren", episodeCount = 28,
            categories = setOf("perso"), status = "WATCHING",
            watchedEpisodeNumbers = setOf(1f, 2f),
        )
        val b = MigrationSourceEntry(
            "ext-b:2", "Frieren", episodeCount = 20, favorite = true,
            categories = setOf("famille"), status = "COMPLETED",
            watchedEpisodeNumbers = setOf(3f),
        )
        val (merged, absorbed) = MassMigrationPlanner.mergeDuplicates(listOf(a, b))!!
        assertThat(merged.mediaId).isEqualTo("ext-a:1")
        assertThat(merged.favorite).isTrue()
        assertThat(merged.categories).containsExactly("perso", "famille")
        assertThat(merged.watchedEpisodeNumbers).containsExactly(1f, 2f, 3f)
        assertThat(absorbed).containsExactly("ext-b:2")
    }

    @Test
    fun `history groups by day and dedupes same title`() {
        val events = listOf(
            HistoryEvent("a", "Alpha", "E3", now, progressPercent = 40),
            HistoryEvent("a", "Alpha", "E2", now - 3_600_000, progressPercent = 90),
            HistoryEvent("b", "Beta", "E1", now - day, progressPercent = 100, finished = true),
            HistoryEvent("c", "Gamma", "E1", now - 40 * day, progressPercent = 10),
        )
        val groups = HistoryInsights.groupByDay(events, now)
        assertThat(groups.map { it.bucket }).containsExactly(
            HistoryDayBucket.TODAY, HistoryDayBucket.YESTERDAY, HistoryDayBucket.OLDER,
        )
        assertThat(groups.first().events).hasSize(1)
        assertThat(groups.first().events.single().episodeLabel).isEqualTo("E3")
    }

    @Test
    fun `streak survives unfinished today`() {
        val events = (1..4).map { offset ->
            HistoryEvent("m$offset", "Titre $offset", watchedAtMs = now - offset * day)
        }
        val streak = HistoryInsights.streak(events, now)
        assertThat(streak.currentDays).isEqualTo(4)
        assertThat(streak.longestDays).isEqualTo(4)
        assertThat(streak.last7Days).containsExactly(false, false, true, true, true, true, false)
            .inOrder()
    }

    @Test
    fun `protected profile leaks no titles to widget or shortcut`() {
        val events = listOf(HistoryEvent("a", "Secret", "E1", now, progressPercent = 50))
        val insights = HistoryInsights.widgetInsights(events, 3, protectedProfile = true, nowMs = now)
        assertThat(insights.resume).isEmpty()
        assertThat(insights.updatesCount).isEqualTo(0)
        assertThat(HistoryInsights.dynamicShortcut(events, protectedProfile = true)).isNull()
        assertThat(HistoryInsights.dynamicShortcut(events, protectedProfile = false)?.title)
            .isEqualTo("Secret")
    }

    @Test
    fun `notification digest groups dedupes and respects quiet hours`() {
        val notices = listOf(
            NewEpisodeNotice("a", "Alpha", "E5", favorite = true, discoveredAtMs = now),
            NewEpisodeNotice("a", "Alpha", "E6", favorite = true, discoveredAtMs = now),
            NewEpisodeNotice("b", "Beta", "E1", discoveredAtMs = now),
        )
        val digest = NotificationDigest.build(notices, localHour = 18)
        assertThat(digest.shouldNotify).isTrue()
        assertThat(digest.episodeCount).isEqualTo(3)
        assertThat(digest.titles.first()).isEqualTo("Alpha")

        val again = NotificationDigest.build(
            notices, alreadyNotifiedKeys = digest.notifiedKeys, localHour = 18,
        )
        assertThat(again.shouldNotify).isFalse()

        val quiet = NotificationDigest.build(notices, localHour = 2)
        assertThat(quiet.shouldNotify).isFalse()
        assertThat(quiet.deferredForQuietHours).isTrue()
        assertThat(quiet.notifiedKeys).isEmpty()
    }

    @Test
    fun `source reliability decays and circuit breaker opens`() {
        val failures = (0 until 6).map { i ->
            SourceEvent("ext-x", SourceOutcomeKind.BLOCKED, now - i * 60_000L)
        }
        val score = SourceReliability.score("ext-x", failures, now)
        assertThat(score.health).isIn(listOf(SourceHealth.FAILING, SourceHealth.DEAD))
        assertThat(score.circuit).isEqualTo(CircuitState.OPEN)
        assertThat(SourceReliability.unavailableSources(listOf(score))).containsExactly("ext-x")

        // Après le délai, un essai prudent est autorisé.
        val later = SourceReliability.score("ext-x", failures, now + 2 * 3_600_000L)
        assertThat(later.circuit).isEqualTo(CircuitState.HALF_OPEN)

        // Une vieille panne pèse moins qu'un succès récent.
        val recovered = SourceReliability.score(
            "ext-y",
            listOf(
                SourceEvent("ext-y", SourceOutcomeKind.BLOCKED, now - 60 * day),
                SourceEvent("ext-y", SourceOutcomeKind.SUCCESS, now),
                SourceEvent("ext-y", SourceOutcomeKind.SUCCESS, now),
            ),
            now,
        )
        assertThat(recovered.reliability).isGreaterThan(0.6)
        assertThat(SourceReliability.score("inconnue", emptyList(), now).health)
            .isEqualTo(SourceHealth.UNKNOWN)
    }

    @Test
    fun `source ranking prefers reliable then fast`() {
        val scores = mapOf(
            "slow-good" to SourceReliability.score(
                "slow-good",
                listOf(SourceEvent("slow-good", SourceOutcomeKind.SUCCESS, now, latencyMs = 900)),
                now,
            ),
            "fast-bad" to SourceReliability.score(
                "fast-bad",
                listOf(SourceEvent("fast-bad", SourceOutcomeKind.BLOCKED, now, latencyMs = 50)),
                now,
            ),
        )
        assertThat(SourceReliability.rank(listOf("fast-bad", "slow-good"), scores))
            .containsExactly("slow-good", "fast-bad").inOrder()
    }
}
