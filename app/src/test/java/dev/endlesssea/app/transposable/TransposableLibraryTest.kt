package dev.endlesssea.app.transposable

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier-G — tests purs des idées transposées (bibliothèque, filtres,
 * mise à jour intelligente, erreurs). Écrits, non lancés dans ce chantier.
 */
class TransposableLibraryTest {

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun item(
        id: String,
        title: String = id,
        status: String = "WATCHING",
        favorite: Boolean = false,
        genres: Set<String> = emptySet(),
        unseen: Int = 0,
        downloaded: Int = 0,
        started: Boolean = true,
        addedDaysAgo: Long = 100,
        watchedDaysAgo: Long? = 1,
    ) = LibrarySnapshotItem(
        mediaId = id, title = title, type = "ANIME", sourceId = "ext-a",
        status = status, favorite = favorite, genres = genres,
        unseenCount = unseen, downloadedCount = downloaded, started = started,
        addedAtMs = now - addedDaysAgo * day,
        lastWatchedAtMs = watchedDaysAgo?.let { now - it * day },
    )

    @Test
    fun `dynamic category matches all rules and folds accents`() {
        val cat = DynamicCategory(
            id = "c1", label = "Action à rattraper",
            rules = listOf(
                CategoryRule(RuleField.GENRE, setOf("action")),
                CategoryRule(RuleField.HAS_UNSEEN),
            ),
        )
        val items = listOf(
            item("a", genres = setOf("Action"), unseen = 2),
            item("b", genres = setOf("Action"), unseen = 0),
            item("c", genres = setOf("Drame"), unseen = 5),
        )
        val groups = DynamicCategories.group(items, listOf(cat), nowMs = now)
        assertThat(groups.first().items.map { it.mediaId }).containsExactly("a")
        // Le reste va dans « Sans catégorie ».
        assertThat(groups.last().label).isEqualTo(DynamicCategories.UNGROUPED_LABEL)
        assertThat(groups.last().items.map { it.mediaId }).containsExactly("b", "c")
    }

    @Test
    fun `hidden dynamic categories are excluded unless requested`() {
        val cat = DynamicCategory(
            id = "h", label = "Masquée", hidden = true,
            rules = listOf(CategoryRule(RuleField.FAVORITE)),
        )
        val items = listOf(item("a", favorite = true))
        assertThat(
            DynamicCategories.group(items, listOf(cat), DynamicGroupingMode.ALL, now),
        ).isEmpty()
        assertThat(
            DynamicCategories.group(items, listOf(cat), DynamicGroupingMode.ALL, now, includeHidden = true),
        ).hasSize(1)
    }

    @Test
    fun `dynamic category codec round trips`() {
        val cats = listOf(
            DynamicCategory(
                id = "x;1", label = "Films, récents=oui", position = 2, matchAny = true,
                rules = listOf(
                    CategoryRule(RuleField.TYPE, setOf("FILM")),
                    CategoryRule(RuleField.GENRE, setOf("Horreur"), negated = true),
                ),
            ),
        )
        assertThat(DynamicCategoryCodec.decode(DynamicCategoryCodec.encode(cats)))
            .isEqualTo(cats)
        assertThat(DynamicCategoryCodec.decode(null)).isEmpty()
        assertThat(DynamicCategoryCodec.decode("garbage")).isEmpty()
    }

    @Test
    fun `presets are valid`() {
        DynamicCategories.presets().forEach { preset ->
            assertThat(DynamicCategories.validate(preset)).isEmpty()
        }
    }

    @Test
    fun `tri state filters include and exclude`() {
        val items = listOf(
            item("a", downloaded = 3, favorite = true),
            item("b", downloaded = 0, favorite = true),
            item("c", downloaded = 1, favorite = false),
        )
        val onlyDownloadedFavorites = LibraryFilterSet(
            downloaded = TriState.INCLUDE, favorite = TriState.INCLUDE,
        )
        assertThat(onlyDownloadedFavorites.apply(items).map { it.mediaId })
            .containsExactly("a")
        val notDownloaded = LibraryFilterSet(downloaded = TriState.EXCLUDE)
        assertThat(notDownloaded.apply(items).map { it.mediaId }).containsExactly("b")
        assertThat(TriState.IGNORED.next()).isEqualTo(TriState.INCLUDE)
        assertThat(TriState.EXCLUDE.next()).isEqualTo(TriState.IGNORED)
    }

    @Test
    fun `filter codec round trips`() {
        val set = LibraryFilterSet(
            downloaded = TriState.INCLUDE, unseen = TriState.EXCLUDE,
            genre = "Science-fiction", minRating = 7.5, query = "a&b=c",
        )
        assertThat(LibraryFilterCodec.decode(LibraryFilterCodec.encode(set))).isEqualTo(set)
        assertThat(LibraryFilterCodec.decode("")).isEqualTo(LibraryFilterSet())
    }

    @Test
    fun `bulk actions report changes and keep undo snapshot`() {
        val items = listOf(item("a"), item("b", favorite = true))
        val result = BulkLibraryActions.setFavorite(items, setOf("a", "b"), favorite = true)
        assertThat(result.changedIds).containsExactly("a")
        assertThat(result.items.all { it.favorite }).isTrue()
        assertThat(result.undoSnapshot).isEqualTo(items)
    }

    @Test
    fun `release estimator finds weekly rhythm`() {
        val dates = (0..7).map { now - (7 - it) * 7 * day }
        val estimate = ReleaseScheduleEstimator.estimate(dates, now)
        assertThat(estimate.intervalDays).isEqualTo(7)
        assertThat(estimate.dominantWeekday).isNotNull()
        assertThat(estimate.nextReleaseMs).isGreaterThan(now)
    }

    @Test
    fun `smart update skips completed and paces per source`() {
        val candidates = listOf(
            UpdateCandidate("done", "Terminé", "ext-a", status = "COMPLETED", episodeCount = 12),
            UpdateCandidate("a1", "Alpha", "ext-a", episodeCount = 3, started = true),
            UpdateCandidate("a2", "Beta", "ext-a", episodeCount = 3, started = true),
            UpdateCandidate("b1", "Gamma", "ext-b", episodeCount = 3, started = true),
        )
        val plan = SmartLibraryUpdate.plan(candidates, nowMs = now, perSourceDelayMs = 1_000)
        assertThat(plan.skipped["done"]).isEqualTo(UpdateSkipReason.COMPLETED)
        val delays = plan.toCheck.associate { it.candidate.mediaId to it.delayBeforeMs }
        // Même source : étalés ; source différente : repart à zéro.
        assertThat(delays.values).containsExactly(0L, 1_000L, 0L)
    }

    @Test
    fun `smart update respects category exclusion and unavailable source`() {
        val candidates = listOf(
            UpdateCandidate("x", "X", "ext-a", categories = setOf("kids")),
            UpdateCandidate("y", "Y", "ext-dead"),
        )
        val plan = SmartLibraryUpdate.plan(
            candidates,
            restrictions = UpdateRestrictions(excludedCategories = setOf("kids")),
            nowMs = now,
            unavailableSources = setOf("ext-dead"),
        )
        assertThat(plan.skipped["x"]).isEqualTo(UpdateSkipReason.CATEGORY_EXCLUDED)
        assertThat(plan.skipped["y"]).isEqualTo(UpdateSkipReason.SOURCE_UNAVAILABLE)
        assertThat(plan.toCheck).isEmpty()
    }

    @Test
    fun `update errors classify group and dedupe`() {
        val errors = listOf(
            UpdateError("a", "Alpha", "ext-a", "HTTP 404 not found", now - day),
            UpdateError("a", "Alpha", "ext-a", "HTTP 404 not found", now),
            UpdateError("b", "Beta", "ext-b", "timeout", now),
            UpdateError("c", "Gamma", "ext-b", "Cloudflare captcha", now),
        )
        val groups = UpdateErrors.group(errors, now)
        // Groupes de même taille : triés par libellé.
        assertThat(groups.map { it.kind }).containsExactly(
            UpdateErrorKind.SOURCE_BLOCKED, UpdateErrorKind.NETWORK, UpdateErrorKind.SOURCE_GONE,
        )
        val gone = groups.first { it.kind == UpdateErrorKind.SOURCE_GONE }
        assertThat(gone.errors.single().attempts).isEqualTo(2)
        assertThat(gone.suggestedActions).contains(UpdateErrorAction.MIGRATE)
    }

    @Test
    fun `snoozed errors are hidden until expiry`() {
        val error = UpdateErrors.snooze(
            UpdateError("a", "Alpha", "ext-a", "timeout", now), now, days = 7,
        )
        assertThat(UpdateErrors.group(listOf(error), now)).isEmpty()
        assertThat(UpdateErrors.group(listOf(error), now + 8 * day)).hasSize(1)
    }

    @Test
    fun `range selection works both directions`() {
        val ids = listOf("a", "b", "c", "d", "e")
        assertThat(UpdateErrors.rangeSelection(ids, 1, 3)).containsExactly("b", "c", "d")
        assertThat(UpdateErrors.rangeSelection(ids, 3, 1)).containsExactly("b", "c", "d")
        assertThat(UpdateErrors.rangeSelection(emptyList(), 0, 2)).isEmpty()
    }
}
