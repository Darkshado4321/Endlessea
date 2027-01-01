package dev.endlesssea.app.max13a

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §max13-A — tests purs écrits, **non lancés** (sans compilation,
 * consigne Lea) ; à exécuter par le parent.
 */
class Max13aLogicTest {

    // ---- Déduplication inter-rangées ----

    @Test
    fun `dedup keeps first occurrence and drops later duplicates`() {
        val rows = listOf(
            listOf("a", "b", "c", "d"),
            listOf("a", "e", "f", "g"),
            listOf("b", "e"),
        )
        val out = DiscoveryLogic.dedupRows(rows, { DiscoveryLogic.RowItem(it, it) })
        assertThat(out[0]).containsExactly("a", "b", "c", "d").inOrder()
        assertThat(out[1]).containsExactly("e", "f", "g").inOrder()
        // Rangée entièrement doublonnée mais gardée au minimum lisible.
        assertThat(out[2]).hasSize(2)
    }

    @Test
    fun `dedup matches normalized title and year across sources`() {
        val rows = listOf(
            listOf(DiscoveryLogic.RowItem("src1:1", "L'Attaque des Titans", 2013)),
            listOf(
                DiscoveryLogic.RowItem("src2:9", "l attaque des titans", 2013),
                DiscoveryLogic.RowItem("src2:10", "Autre", 2020),
                DiscoveryLogic.RowItem("src2:11", "Encore", 2021),
                DiscoveryLogic.RowItem("src2:12", "Dernier", 2022),
            ),
        )
        val out = DiscoveryLogic.dedupRows(rows, { it })
        assertThat(out[1].map { it.id })
            .containsExactly("src2:10", "src2:11", "src2:12").inOrder()
    }

    @Test
    fun `dedup exempt ids are never removed`() {
        val rows = listOf(listOf("a", "b", "c"), listOf("a", "d", "e", "f"))
        val out = DiscoveryLogic.dedupRows(
            rows, { DiscoveryLogic.RowItem(it, it) }, exemptIds = setOf("a"),
        )
        assertThat(out[1]).contains("a")
    }

    // ---- Masqués / report ----

    @Test
    fun `id set and snooze serialization round trip and expiry`() {
        val ids = DiscoveryLogic.decodeIdSet(
            DiscoveryLogic.encodeIdSet(listOf("a", "b", "a", " ", "c")),
        )
        assertThat(ids).containsExactly("a", "b", "c")
        val now = 1_000_000L
        val encoded = DiscoveryLogic.encodeSnoozes(
            mapOf("x" to now + 1000, "y" to now - 5),
        )
        assertThat(DiscoveryLogic.decodeSnoozes(encoded, now).keys)
            .containsExactly("x")
        assertThat(DiscoveryLogic.snoozeUntil(now, 7) - now)
            .isEqualTo(7 * 86_400_000L)
        assertThat(DiscoveryLogic.snoozeUntil(now, 999) - now)
            .isEqualTo(90 * 86_400_000L)
    }

    // ---- Surprends-moi ----

    private fun candidates() = listOf(
        DiscoveryLogic.Candidate("1", "Action A", listOf("Action"), 8.5, 2024),
        DiscoveryLogic.Candidate("2", "Drame B", listOf("Drame"), 6.0, 1998),
        DiscoveryLogic.Candidate("3", "Action C", listOf("Action"), 7.0, 2025),
        DiscoveryLogic.Candidate("4", "Comédie D", listOf("Comédie"), 9.0, 2023),
    )

    @Test
    fun `surprise excludes seen and hidden and explains itself`() {
        val pick = DiscoveryLogic.surprise(
            candidates(), mapOf("action" to 3.0),
            excludeIds = setOf("1", "3", "4"), seed = 42,
        )
        assertThat(pick).isNotNull()
        assertThat(pick!!.candidate.id).isEqualTo("2")
        assertThat(pick.reasonFr).isNotEmpty()
    }

    @Test
    fun `surprise mood filters and falls back when empty`() {
        val classic = DiscoveryLogic.surprise(
            candidates(), emptyMap(), mood = DiscoveryLogic.Mood.CLASSIC,
            seed = 1, currentYear = 2026,
        )
        assertThat(classic!!.candidate.id).isEqualTo("2")
        val fallback = DiscoveryLogic.surprise(
            candidates().filter { it.id == "1" }, emptyMap(),
            mood = DiscoveryLogic.Mood.CLASSIC, seed = 1, currentYear = 2026,
        )
        assertThat(fallback!!.candidate.id).isEqualTo("1")
        assertThat(
            DiscoveryLogic.surprise(emptyList(), emptyMap()),
        ).isNull()
    }

    @Test
    fun `surprise is deterministic per seed`() {
        val a = DiscoveryLogic.surprise(candidates(), emptyMap(), seed = 7)
        val b = DiscoveryLogic.surprise(candidates(), emptyMap(), seed = 7)
        assertThat(a!!.candidate.id).isEqualTo(b!!.candidate.id)
    }

    @Test
    fun `hero rotation changes head and diversifies genres`() {
        val items = listOf(
            DiscoveryLogic.Candidate("1", "A", listOf("Action")),
            DiscoveryLogic.Candidate("2", "B", listOf("Action")),
            DiscoveryLogic.Candidate("3", "C", listOf("Drame")),
            DiscoveryLogic.Candidate("4", "D", listOf("Comédie")),
        )
        val day0 = DiscoveryLogic.rotateHero(items, 0)
        val day1 = DiscoveryLogic.rotateHero(items, 1)
        assertThat(day0.map { it.id }).containsExactlyElementsIn(listOf("1", "2", "3", "4"))
        assertThat(day1.first().id).isNotEqualTo(day0.first().id)
        val headGenres = day0.take(3).map { it.genres.first() }
        assertThat(headGenres.distinct()).hasSize(headGenres.size)
    }

    // ---- Fiche ----

    @Test
    fun `details summary is honest without durations`() {
        val s = DetailsProgressLogic.summarize(
            listOf("e1", "e2", "e3", "e4"), setOf("e1", "e2"),
        )!!
        assertThat(s.watched).isEqualTo(2)
        assertThat(s.percent).isEqualTo(50)
        assertThat(s.nextUnwatchedIndex).isEqualTo(2)
        assertThat(s.remainingMinutes).isNull()
        assertThat(DetailsProgressLogic.remainingLabelFr(null))
            .contains("inconnue")
    }

    @Test
    fun `details summary estimates from known durations only`() {
        val s = DetailsProgressLogic.summarize(
            (1..10).map { "e$it" }, setOf("e1"),
            knownDurationsMinutes = listOf(24, 26, 0, 9999),
        )!!
        assertThat(s.remainingMinutes).isEqualTo(225L)
        assertThat(s.sessions).isEqualTo(4)
        assertThat(DetailsProgressLogic.summarize(emptyList(), emptySet()))
            .isNull()
        val done = DetailsProgressLogic.summarize(listOf("e1"), setOf("e1"))!!
        assertThat(done.remaining).isEqualTo(0)
        assertThat(done.nextUnwatchedIndex).isNull()
    }

    // ---- Historique ----

    private fun entry(
        id: String, title: String, pos: Long, dur: Long,
        watched: Boolean, at: Long,
    ) = HistoryLogic.Entry(id, "m-$id", title, pos, dur, watched, at)

    @Test
    fun `history sort and focus`() {
        val entries = listOf(
            entry("1", "Zeta", 90, 100, false, 300),
            entry("2", "Alpha", 10, 100, false, 200),
            entry("3", "Milieu", 100, 100, true, 100),
        )
        assertThat(HistoryLogic.sort(entries, HistoryLogic.Sort.TITLE)
            .map { it.episodeId }).containsExactly("2", "3", "1").inOrder()
        assertThat(HistoryLogic.sort(entries, HistoryLogic.Sort.REMAINING)
            .first().episodeId).isEqualTo("1")
        assertThat(HistoryLogic.focus(entries, HistoryLogic.Focus.ALMOST_DONE)
            .map { it.episodeId }).containsExactly("1")
        assertThat(HistoryLogic.focus(entries, HistoryLogic.Focus.UNFINISHED)
            .map { it.episodeId }).containsExactly("1", "2")
    }

    @Test
    fun `history stats cap positions and count days`() {
        val day = 86_400_000L
        val entries = listOf(
            entry("1", "A", 3_600_000, 1_800_000, true, day),
            entry("2", "A", 1_800_000, 1_800_000, false, 2 * day),
            entry("3", "B", 0, 0, false, 2 * day),
        )
        val stats = HistoryLogic.stats(entries)
        assertThat(stats.watchedMinutes).isEqualTo(60L)
        assertThat(stats.activeDays).isEqualTo(2)
        assertThat(stats.topTitle).isEqualTo("A")
        assertThat(stats.unfinished).isEqualTo(1)
        assertThat(HistoryLogic.stats(emptyList()).entries).isEqualTo(0)
    }

    @Test
    fun `selection toggle and undo window`() {
        var sel = HistoryLogic.toggleSelection(emptySet(), "a")
        sel = HistoryLogic.toggleSelection(sel, "a")
        assertThat(sel).isEmpty()
        assertThat(HistoryLogic.toggleSelection(sel, " ")).isEmpty()
        assertThat(HistoryLogic.undoStillValid(1000, 2000)).isTrue()
        assertThat(HistoryLogic.undoStillValid(1000, 1000 + 31_000)).isFalse()
    }

    // ---- Matériaux ----

    @Test
    fun `material intensity really changes veil specular and halo`() {
        val low = MaterialLogic.resolve(
            MaterialLogic.Variant.LIQUID_GLASS, 10, dark = true,
        )
        val high = MaterialLogic.resolve(
            MaterialLogic.Variant.LIQUID_GLASS, 100, dark = true,
        )
        assertThat(high.scrimAlpha).isLessThan(low.scrimAlpha)
        assertThat(high.specularAlpha).isGreaterThan(low.specularAlpha)
        assertThat(high.haloAlpha).isGreaterThan(low.haloAlpha)
        val off = MaterialLogic.resolve(
            MaterialLogic.Variant.LIQUID_GLASS, 0, dark = true,
        )
        assertThat(off.intensity).isEqualTo(0f)
        assertThat(off.specularAlpha).isEqualTo(0f)
    }

    @Test
    fun `material contrast fallback over hostile backdrop`() {
        val hostile = MaterialLogic.resolve(
            MaterialLogic.Variant.LIQUID_GLASS, 100, dark = true,
            backdropLuminance = 0.95f,
        )
        assertThat(hostile.fallbackApplied).isTrue()
        assertThat(hostile.scrimAlpha).isAtLeast(0.86f)
        assertThat(MaterialLogic.worstCaseTextContrast(hostile, dark = true))
            .isAtLeast(4.5f)
    }

    @Test
    fun `material perf fallback disables blur and animation`() {
        val eco = MaterialLogic.resolve(
            MaterialLogic.Variant.AURORA, 100, dark = true, powerSave = true,
        )
        assertThat(eco.blurDp).isEqualTo(0f)
        assertThat(eco.animate).isFalse()
        assertThat(eco.intensity).isAtMost(0.45f)
        val old = MaterialLogic.resolve(
            MaterialLogic.Variant.FROSTED, 80, dark = true, sdkInt = 29,
        )
        assertThat(old.blurDp).isEqualTo(0f)
        val reduced = MaterialLogic.resolve(
            MaterialLogic.Variant.MESH, 80, dark = true, reducedMotion = true,
        )
        assertThat(reduced.animate).isFalse()
    }

    @Test
    fun `material variants differ and amoled stays black`() {
        val neon = MaterialLogic.resolve(MaterialLogic.Variant.NEON, 80, dark = true)
        val frosted = MaterialLogic.resolve(MaterialLogic.Variant.FROSTED, 80, dark = true)
        val amoled = MaterialLogic.resolve(MaterialLogic.Variant.AMOLED, 80, dark = true)
        assertThat(neon.borderAlpha).isGreaterThan(frosted.borderAlpha)
        assertThat(frosted.scrimAlpha).isGreaterThan(neon.scrimAlpha - 0.35f)
        assertThat(amoled.scrimAlpha).isAtLeast(0.96f)
        assertThat(amoled.haloAlpha).isEqualTo(0f)
        assertThat(MaterialLogic.Variant.fromId("inconnu"))
            .isEqualTo(MaterialLogic.Variant.INHERIT)
    }

    @Test
    fun `wcag luminance and contrast helpers`() {
        assertThat(MaterialLogic.relativeLuminance(0xFFFFFFFFL))
            .isWithin(0.01f).of(1f)
        assertThat(MaterialLogic.relativeLuminance(0xFF000000L))
            .isWithin(0.01f).of(0f)
        assertThat(MaterialLogic.contrastRatio(1f, 0f)).isWithin(0.1f).of(21f)
    }
}
