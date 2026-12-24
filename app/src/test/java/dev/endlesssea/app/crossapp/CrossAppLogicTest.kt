package dev.endlesssea.app.crossapp

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §chantier K — tests purs des idées transposées des apps hors
 * streaming. Écrits, **non lancés** dans ce chantier (consigne : sans
 * compilation) ; à exécuter par le parent avec la suite unitaire.
 */
class CrossAppLogicTest {

    private fun entry(id: String) = QueueEntry(id, "t-$id", "Titre $id", "E$id")

    // ---- File d'attente ----

    @Test
    fun `play next inserts after current and dedupes`() {
        var q = WatchQueue(listOf(entry("a"), entry("b"), entry("c")), currentIndex = 0)
        q = q.insert(entry("x"), QueueInsert.PLAY_NEXT)
        assertThat(q.entries.map { it.id }).containsExactly("a", "x", "b", "c").inOrder()
        q = q.insert(entry("c"), QueueInsert.PLAY_NEXT)
        assertThat(q.entries.map { it.id }).containsExactly("a", "c", "x", "b").inOrder()
        q = q.insert(entry("b"), QueueInsert.ADD_TO_END)
        assertThat(q.entries.map { it.id }).containsExactly("a", "c", "x", "b").inOrder()
    }

    @Test
    fun `queue move keeps current following`() {
        val q = WatchQueue(listOf(entry("a"), entry("b"), entry("c")), currentIndex = 1)
        val moved = q.move(0, 2)
        assertThat(moved.entries.map { it.id }).containsExactly("b", "c", "a").inOrder()
        assertThat(moved.current?.id).isEqualTo("b")
    }

    @Test
    fun `shuffle keeps current and unshuffle restores`() {
        val q = WatchQueue((1..8).map { entry(it.toString()) }, currentIndex = 1)
        val shuffled = q.setShuffled(true, seed = 42L)
        assertThat(shuffled.current?.id).isEqualTo("2")
        assertThat(shuffled.entries.map { it.id }).containsExactlyElementsIn(
            q.entries.map { it.id },
        )
        val restored = shuffled.setShuffled(false)
        assertThat(restored.entries.map { it.id })
            .containsExactlyElementsIn(q.entries.map { it.id }).inOrder()
        assertThat(restored.current?.id).isEqualTo("2")
    }

    @Test
    fun `advance respects repeat modes`() {
        val q = WatchQueue(listOf(entry("a"), entry("b")), currentIndex = 1)
        assertThat(q.advance()).isEqualTo(WatchQueue.Advance.Finished)
        val all = q.withRepeat(QueueRepeat.ALL).advance()
        assertThat((all as WatchQueue.Advance.Play).queue.current?.id).isEqualTo("a")
        val one = q.withRepeat(QueueRepeat.ONE).advance()
        assertThat((one as WatchQueue.Advance.Play).queue.current?.id).isEqualTo("b")
    }

    @Test
    fun `queue codec round trips tricky titles`() {
        val q = WatchQueue(
            listOf(QueueEntry("a|1", "t", "Titre | avec, virgule\nsaut", "S01E02", 1000L, 5L)),
            currentIndex = 0, repeat = QueueRepeat.ALL,
        )
        val decoded = WatchQueueCodec.decode(WatchQueueCodec.encode(q))
        assertThat(decoded).isEqualTo(q)
        assertThat(WatchQueueCodec.decode("nimporte quoi")).isNull()
    }

    // ---- Sous-titres navigables ----

    @Test
    fun `timed text finds active line with offset and hold`() {
        val index = TimedTextIndex(
            listOf(
                TimedLine(1_000, 3_000, "Bonjour"),
                TimedLine(5_000, 7_000, "Au revoir"),
            ),
        )
        assertThat(index.activeIndex(500)).isEqualTo(-1)
        assertThat(index.activeIndex(2_000)).isEqualTo(0)
        assertThat(index.activeIndex(4_000)).isEqualTo(0) // maintien bref
        assertThat(index.activeIndex(4_900)).isEqualTo(-1)
        assertThat(index.activeIndex(4_500, offsetMs = 600)).isEqualTo(1)
        assertThat(index.search("revoir")).containsExactly(1)
        assertThat(index.seekTargetMs(1)).isEqualTo(4_750L)
    }

    @Test
    fun `offset calibrator uses median and bounds`() {
        val calibrator = SubtitleOffsetCalibrator()
        calibrator.addSample(10_000, 10_800)
        calibrator.addSample(20_000, 25_000) // raté
        calibrator.addSample(30_000, 30_700)
        assertThat(calibrator.currentOffsetMs()).isEqualTo(800L)
    }

    // ---- Balayages ----

    @Test
    fun `swipe classifier threshold flick and edge`() {
        val config = SwipeConfig.defaults(SwipeSurface.INBOX)
        val preview = SwipeClassifier.classify(config, 100f, 1000f)
        assertThat(preview).isInstanceOf(SwipeOutcome.Preview::class.java)
        val commit = SwipeClassifier.classify(config, 400f, 1000f, released = true)
        assertThat((commit as SwipeOutcome.Commit).action)
            .isEqualTo(SwipeActionKind.TOGGLE_WATCHED)
        val cancel = SwipeClassifier.classify(config, 100f, 1000f, released = true)
        assertThat(cancel).isEqualTo(SwipeOutcome.Cancel)
        val flick = SwipeClassifier.classify(
            config, -120f, 1000f, velocityPxPerSec = -1500f, released = true,
        )
        assertThat((flick as SwipeOutcome.Commit).action).isEqualTo(SwipeActionKind.SNOOZE)
        val edgeOnly = config.copy(trigger = SwipeTrigger.FROM_EDGE_ONLY)
        assertThat(
            SwipeClassifier.classify(edgeOnly, 500f, 1000f, released = true),
        ).isEqualTo(SwipeOutcome.Cancel)
    }

    @Test
    fun `swipe defaults are never destructive`() {
        for (surface in SwipeSurface.entries) {
            val config = SwipeConfig.defaults(surface)
            if (surface != SwipeSurface.QUEUE) {
                assertThat(config.startToEnd.destructive).isFalse()
                assertThat(config.endToStart.destructive).isFalse()
            }
        }
        val decoded = SwipeConfigCodec.decode(
            SwipeConfigCodec.encode(listOf(SwipeConfig.defaults(SwipeSurface.HISTORY))),
        )
        assertThat(decoded[SwipeSurface.HISTORY]?.startToEnd)
            .isEqualTo(SwipeActionKind.TOGGLE_WATCHED)
    }

    // ---- Sélection multiple ----

    @Test
    fun `selection range invert prune and summary`() {
        val ids = listOf("a", "b", "c", "d")
        var state = SelectionState().startWith("b").selectRange(ids, "d")
        assertThat(state.selectedIds).containsExactly("b", "c", "d")
        state = state.invert(ids)
        assertThat(state.selectedIds).containsExactly("a")
        state = state.pruneToVisible(listOf("b", "c"))
        assertThat(state.active).isFalse()
        val summary = SelectionState(setOf("a", "b"), active = true).summary(
            listOf(
                SelectableItem("a", sizeBytes = 1024, downloaded = true),
                SelectableItem("b", sizeBytes = null),
            ),
        )
        assertThat(summary.totalBytes).isNull()
        assertThat(summary.labelFr()).contains("au moins")
    }

    @Test
    fun `bulk plan explains skips`() {
        val items = listOf(
            SelectableItem("a", downloaded = true),
            SelectableItem("b", downloaded = false),
        )
        val plan = BulkPlanner.plan(
            BulkAction.DELETE_DOWNLOADS, items, setOf("a", "b"),
        )
        assertThat(plan.eligibleIds).containsExactly("a")
        assertThat(plan.skipped).hasSize(1)
        assertThat(plan.needsConfirmation).isTrue()
    }

    // ---- Corbeille et annulation ----

    @Test
    fun `trash purge by age then size`() {
        val now = 100 * 86_400_000L
        val entries = listOf(
            TrashEntry("old", TrashKind.DOWNLOAD, "Vieux", 10L, now - 40 * 86_400_000L, "r1"),
            TrashEntry("big", TrashKind.DOWNLOAD, "Gros", 900L, now - 86_400_000L, "r2"),
            TrashEntry("small", TrashKind.DOWNLOAD, "Petit", 50L, now, "r3"),
        )
        val (kept, purged) = TrashBin.purgePlan(
            entries, TrashPolicy(retentionDays = 30, maxBytes = 100L), now,
        )
        assertThat(kept.map { it.id }).containsExactly("small")
        assertThat(purged.map { it.id }).containsExactly("old", "big")
        val disabled = TrashBin.put(entries, entries.first(), TrashPolicy(enabled = false))
        assertThat(disabled).isInstanceOf(TrashBin.TrashPutResult.DeleteImmediately::class.java)
    }

    @Test
    fun `undo journal coalesces and expires`() {
        val journal = UndoJournal()
        journal.record("1", "Marqué vu", nowMs = 0L, coalesceKey = "watched", payload = "a")
        val merged = journal.record(
            "2", "Marqué vu", nowMs = 1_000L, coalesceKey = "watched", payload = "b",
        )
        assertThat(merged.mergedCount).isEqualTo(2)
        assertThat(journal.size).isEqualTo(1)
        assertThat(journal.pop(nowMs = 2_000L)?.payload).isEqualTo("a\nb")
        journal.record("3", "Retiré", nowMs = 0L, ttlMs = 1_000L)
        assertThat(journal.pop(nowMs = 5_000L)).isNull()
    }

    // ---- Recherche locale ----

    @Test
    fun `local search operators accents and typos`() {
        val items = listOf(
            LocalSearchItem(
                "1", LocalHitKind.LIBRARY, "L'Attaque des Titans", year = 2013,
                genres = listOf("Action"), downloaded = true,
            ),
            LocalSearchItem("2", LocalHitKind.HISTORY, "Frieren", year = 2023),
            LocalSearchItem("3", LocalHitKind.LIBRARY, "Titanic", year = 1997),
        )
        assertThat(InstantLocalSearch.search(items, "attaque").map { it.item.id })
            .containsExactly("1")
        assertThat(InstantLocalSearch.search(items, "titan année:1997").map { it.item.id })
            .containsExactly("3")
        assertThat(InstantLocalSearch.search(items, "is:téléchargé").map { it.item.id })
            .containsExactly("1")
        assertThat(InstantLocalSearch.search(items, "friern").map { it.item.id })
            .containsExactly("2")
        assertThat(InstantLocalSearch.search(items, "type:historique").map { it.item.id })
            .containsExactly("2")
        assertThat(InstantLocalSearch.search(items, "")).isEmpty()
    }

    // ---- Grille d'affiches ----

    @Test
    fun `justified grid fills width and keeps last row sane`() {
        val tiles = (1..10).map { PosterTile(it.toString(), 0.67f) }
        val layout = JustifiedGrid.layout(tiles, containerWidth = 1000f, targetRowHeight = 300f)
        assertThat(layout.tiles).hasSize(10)
        val firstRow = layout.tiles.filter { it.rowIndex == 0 }
        val rowWidth = firstRow.sumOf { it.width.toDouble() } +
            4.0 * (firstRow.size - 1)
        assertThat(rowWidth).isWithin(2.0).of(1000.0)
        assertThat(layout.totalHeight).isGreaterThan(0f)
    }

    @Test
    fun `pinch density and scrubber segments`() {
        val pinch = PinchDensity(initialColumns = 4)
        assertThat(pinch.onPinch(1.2f)).isNull()
        assertThat(pinch.onPinch(1.2f)).isEqualTo(3)
        val segments = TimelineScrubber.segments(listOf("2026", "2026", "2025", "2024"))
        assertThat(segments.map { it.label }).containsExactly("2026", "2025", "2024").inOrder()
        assertThat(TimelineScrubber.segmentAt(segments, 0.9f)?.label).isEqualTo("2024")
    }

    @Test
    fun `drag selection selects and undoes range`() {
        val drag = DragSelection(listOf("a", "b", "c", "d"))
        assertThat(drag.start("b", emptySet())).containsExactly("b")
        assertThat(drag.dragTo("d")).containsExactly("b", "c", "d")
        assertThat(drag.dragTo("c")).containsExactly("b", "c")
    }
}
