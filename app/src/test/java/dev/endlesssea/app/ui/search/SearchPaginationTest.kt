package dev.endlesssea.app.ui.search

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-070/071/072 : pagination par source, groupes par id, suggestions locales. */
class SearchPaginationTest {

    private fun item(id: String, pkg: String, title: String = id) =
        SearchItemUi(id = id, title = title, sourcePkg = pkg, sourceName = pkg.uppercase())

    @Test
    fun `first page state exposes next page only when announced`() {
        val withNext = SearchPagination.afterFirstPage("a", "A", hasNext = true, resultCount = 20)
        assertThat(withNext.canLoadMore).isTrue()
        assertThat(withNext.nextPage).isEqualTo(2)
        val without = SearchPagination.afterFirstPage("a", "A", hasNext = false, resultCount = 3)
        assertThat(without.canLoadMore).isFalse()
        // Page vide qui annonce une suite : coupée (anti-boucle).
        val empty = SearchPagination.afterFirstPage("a", "A", hasNext = true, resultCount = 0)
        assertThat(empty.hasNext).isFalse()
    }

    @Test
    fun `begin load more is guarded against double taps`() {
        val state = SearchPagination.afterFirstPage("a", "A", hasNext = true, resultCount = 20)
        val begun = SearchPagination.beginLoadMore(state)!!
        assertThat(begun.loadingMore).isTrue()
        assertThat(SearchPagination.beginLoadMore(begun)).isNull()
        assertThat(
            SearchPagination.beginLoadMore(SearchPagination.paused("a", "A")),
        ).isNull()
    }

    @Test
    fun `apply page advances and stops on no fresh results`() {
        var state = SearchPagination.afterFirstPage("a", "A", hasNext = true, resultCount = 20)
        state = SearchPagination.applyPage(state, receivedPage = 2, hasNext = true, newResultCount = 18)
        assertThat(state.page).isEqualTo(2)
        assertThat(state.resultCount).isEqualTo(38)
        assertThat(state.canLoadMore).isTrue()
        // Page entièrement dupliquée : on coupe malgré hasNext annoncé.
        state = SearchPagination.applyPage(state, receivedPage = 3, hasNext = true, newResultCount = 0)
        assertThat(state.hasNext).isFalse()
    }

    @Test
    fun `error keeps results and allows explicit retry`() {
        var state = SearchPagination.afterFirstPage("a", "A", hasNext = true, resultCount = 20)
        state = SearchPagination.beginLoadMore(state)!!
        state = SearchPagination.applyError(state, "Connexion impossible")
        assertThat(state.page).isEqualTo(1)
        assertThat(state.resultCount).isEqualTo(20)
        assertThat(state.error).isEqualTo("Connexion impossible")
        assertThat(state.canLoadMore).isTrue()
    }

    @Test
    fun `page cap bounds source load`() {
        val state = SearchPagination.SourcePageState(
            sourcePkg = "a", sourceName = "A",
            page = SearchPagination.MAX_PAGES, hasNext = true, resultCount = 200,
        )
        assertThat(state.canLoadMore).isFalse()
    }

    @Test
    fun `merge inserts after the same source and dedups by id`() {
        val current = listOf(item("a:1", "a"), item("b:1", "b"), item("a:2", "a"))
        val merged = SearchPagination.mergePage(
            current, "a", listOf(item("a:2", "a"), item("a:3", "a")),
        )
        assertThat(merged.map { it.id }).containsExactly("a:1", "b:1", "a:2", "a:3").inOrder()
        // Source absente : ajout en fin, autres inchangés.
        val appended = SearchPagination.mergePage(current, "c", listOf(item("c:1", "c")))
        assertThat(appended.map { it.id }).containsExactly("a:1", "b:1", "a:2", "c:1").inOrder()
    }

    @Test
    fun `grouping by pkg keeps homonymous sources apart`() {
        val results = listOf(
            SearchItemUi(id = "1", title = "Un", sourcePkg = "pkg1", sourceName = "Même nom"),
            SearchItemUi(id = "2", title = "Deux", sourcePkg = "pkg2", sourceName = "Même nom"),
            SearchItemUi(id = "3", title = "Trois", sourcePkg = "pkg1", sourceName = "Même nom"),
        )
        val groups = SearchLayout.groupBySourcePkg(results, resultsOnly = false)
        assertThat(groups.map { it.sourcePkg }).containsExactly("pkg1", "pkg2").inOrder()
        assertThat(groups[0].items.map { it.id }).containsExactly("1", "3").inOrder()
        val flat = SearchLayout.groupBySourcePkg(results, resultsOnly = true)
        assertThat(flat).hasSize(1)
        assertThat(flat[0].sourceName).isEmpty()
    }

    @Test
    fun `suggestions rank prefix then history first and exclude the query`() {
        val suggestions = SearchSuggestions.suggest(
            query = "one",
            history = listOf("One Piece", "one"),
            trending = listOf("One Punch Man", "Naruto"),
            resultTitles = listOf("Someone Like You", "One Piece"),
        )
        assertThat(suggestions.map { it.text })
            .containsExactly("One Piece", "One Punch Man", "Someone Like You").inOrder()
        assertThat(suggestions[0].origin).isEqualTo(SearchSuggestions.Origin.HISTORY)
    }

    @Test
    fun `suggestions tolerate a typo but stay local and bounded`() {
        val suggestions = SearchSuggestions.suggest(
            query = "naruti",
            history = emptyList(),
            trending = listOf("Naruto", "Bleach"),
            resultTitles = emptyList(),
        )
        assertThat(suggestions.map { it.text }).containsExactly("Naruto")
        assertThat(
            SearchSuggestions.suggest("n", listOf("Naruto"), emptyList(), emptyList()),
        ).isEmpty()
        assertThat(
            SearchSuggestions.suggest("", listOf("Naruto"), emptyList(), emptyList()),
        ).isEmpty()
    }
}
