package dev.endlesssea.app.max13b

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.extensions.api.model.MediaType
import org.junit.Test

/** §max13b : logique pure recherche/bibliothèque, aucun réseau. */
class Max13bTest {

    private fun item(
        id: String, title: String, year: Int? = null, rating: Double? = null,
        poster: String? = "p", source: String = "A", genres: List<String> = emptyList(),
        langs: List<String> = emptyList(), type: MediaType? = MediaType.ANIME,
        progress: Float? = null, addedAt: Long? = null, unseen: Int? = null,
    ) = SearchItemUi(
        id = id, title = title, year = year, rating = rating, posterUrl = poster,
        sourcePkg = source.lowercase(), sourceName = source, genres = genres,
        audioLangs = langs, type = type, progress = progress,
        addedAt = addedAt, unseenCount = unseen,
    )

    @Test fun `understand extracts year lang type and exclusions`() {
        val u = SearchBrain.understand("Naruto film 2002 vf -filler")
        assertThat(u.cleaned).isEqualTo("Naruto")
        assertThat(u.year).isEqualTo(2002)
        assertThat(u.langs).containsExactly("vf")
        assertThat(u.types).containsExactly("MOVIE")
        assertThat(u.excludedWords).containsExactly("filler")
        assertThat(u.worthProposing).isTrue()
    }

    @Test fun `understand never empties a title made of keywords`() {
        assertThat(SearchBrain.understand("Film").worthProposing).isFalse()
        assertThat(SearchBrain.understand("2002").cleaned).isEqualTo("2002")
        assertThat(SearchBrain.understand("Naruto").worthProposing).isFalse()
    }

    @Test fun `rescue suggests close local titles and relaxations`() {
        val rescues = SearchBrain.rescue(
            "Narutoo 2002", listOf("Naruto", "Bleach", "Naruto Shippuden"),
        )
        assertThat(rescues.map { it.query }).contains("Naruto")
        assertThat(rescues.any { it.kind == SearchBrain.RescueKind.DROP_YEAR }).isTrue()
        assertThat(SearchBrain.rescue("  ", listOf("Naruto"))).isEmpty()
    }

    @Test fun `history frecency pins first and decays`() {
        val now = 100L * 24 * 3600 * 1000
        val ranked = SearchBrain.rankHistory(
            listOf(
                SearchBrain.HistoryEntry("old frequent", count = 9, lastAtMs = 0),
                SearchBrain.HistoryEntry("recent", count = 1, lastAtMs = now),
                SearchBrain.HistoryEntry("pinned", count = 1, lastAtMs = 0, pinned = true),
            ), now,
        )
        assertThat(ranked.first().query).isEqualTo("pinned")
        assertThat(ranked[1].query).isEqualTo("recent")
        val recorded = SearchBrain.recordHistory(ranked, "Recent", now)
        assertThat(recorded.count { it.query.equals("recent", true) }).isEqualTo(1)
        assertThat(recorded.first { it.query == "Recent" }.count).isEqualTo(2)
    }

    @Test fun `facets count exactly and apply AND across kinds OR within`() {
        val items = listOf(
            item("1", "A", 2001, 8.5, genres = listOf("Action"), langs = listOf("VF")),
            item("2", "B", 2005, 7.2, genres = listOf("Action"), langs = listOf("VOSTFR")),
            item("3", "C", 2015, 8.9, genres = listOf("Drame"), langs = listOf("VF"),
                type = MediaType.MOVIE),
            item("4", "D", 2018, 5.0, genres = listOf("Drame"), langs = listOf("VF"),
                type = MediaType.MOVIE),
        )
        val facets = ResultRefine.facets(items)
        assertThat(facets.first { it.key == "GENRE:Action" }.count).isEqualTo(2)
        val sel = ResultRefine.Selection(setOf("GENRE:Action", "LANG:VF"))
        assertThat(ResultRefine.apply(items, sel).map { it.id }).containsExactly("1")
        val orSel = ResultRefine.Selection(setOf("GENRE:Action", "GENRE:Drame"))
        assertThat(ResultRefine.apply(items, orSel)).hasSize(4)
        assertThat(ResultRefine.apply(items, ResultRefine.Selection())).isEqualTo(items)
    }

    @Test fun `clustering merges same title and year but not remakes`() {
        val items = listOf(
            item("1", "Naruto", 2002, 8.0, source = "A"),
            item("2", "Naruto", 2002, null, poster = null, source = "B",
                genres = listOf("Action")),
            item("3", "Naruto", 2020, 7.0, source = "A"),
            item("4", "Bleach", 2004, 8.2, source = "A"),
        )
        val clusters = ResultRefine.cluster(items)
        assertThat(clusters).hasSize(3)
        val merged = clusters.first { it.isDuplicate }
        assertThat(merged.sourceNames).containsExactly("A", "B")
        assertThat(merged.displayItem().subtitle).contains("2 sources")
        assertThat(merged.displayItem().genres).contains("Action")
        assertThat(ResultRefine.hiddenByClustering(items)).isEqualTo(1)
    }

    @Test fun `letter index ignores articles and accents`() {
        val items = listOf(
            item("1", "The Promised Neverland"), item("2", "Évangelion"),
            item("3", "86 Eighty Six"), item("4", "Bleach"),
        )
        assertThat(LibraryBrain.letterOf("The Promised Neverland")).isEqualTo('P')
        assertThat(LibraryBrain.letterOf("Évangelion")).isEqualTo('E')
        assertThat(LibraryBrain.letterOf("86")).isEqualTo('#')
        assertThat(LibraryBrain.filterByLetter(items, 'B').map { it.id })
            .containsExactly("4")
        assertThat(LibraryBrain.letterIndex(items).map { it.letter })
            .containsExactly('B', 'E', 'P', '#').inOrder()
    }

    @Test fun `health audit explains duplicates stalled and missing metadata`() {
        val now = 400L * 24 * 3600 * 1000
        val items = listOf(
            item("1", "Naruto", 2002, 8.0, source = "A", genres = listOf("Action")),
            item("2", "Naruto", 2002, null, poster = null, source = "B"),
            item("3", "Bleach", null, null, poster = null, progress = 0.5f),
            item("4", "One Piece", 1999, 9.0, genres = listOf("Action"),
                addedAt = 0L, unseen = 12),
        )
        val report = LibraryBrain.health(items, mapOf("3" to 0L), now)
        assertThat(report.total).isEqualTo(4)
        assertThat(report.score).isLessThan(100)
        val kinds = report.issues.map { it.kind }
        assertThat(kinds).containsAtLeast(
            LibraryBrain.IssueKind.DUPLICATE,
            LibraryBrain.IssueKind.NO_POSTER,
            LibraryBrain.IssueKind.STALLED,
            LibraryBrain.IssueKind.LONG_UNSEEN,
        )
        assertThat(LibraryBrain.health(emptyList(), nowMs = now).isHealthy).isTrue()
    }

    @Test fun `balance summarises collection without inventing data`() {
        val items = listOf(
            item("1", "A", 2001, genres = listOf("Action"), unseen = 3, progress = 0.5f),
            item("2", "B", 2015, genres = listOf("Action", "Drame"),
                type = MediaType.MOVIE, progress = 1f),
        )
        val balance = LibraryBrain.balance(items)
        assertThat(balance.unseenTotal).isEqualTo(3)
        assertThat(balance.startedCount).isEqualTo(1)
        assertThat(balance.finishedCount).isEqualTo(1)
        assertThat(balance.topGenres.first()).isEqualTo("Action" to 2)
        assertThat(balance.byDecade.keys).containsExactly("2000s", "2010s")
    }

    @Test fun `similarity is bounded and symmetric enough`() {
        assertThat(SearchBrain.similarity("naruto", "naruto")).isEqualTo(1.0)
        assertThat(SearchBrain.similarity("naruto", "narutoo")).isGreaterThan(0.8)
        assertThat(SearchBrain.similarity("naruto", "bleach")).isLessThan(0.55)
    }
}
