package dev.endlesssea.app.ui.search

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-062 recherche : variantes et groupement par source. */
class SearchLayoutTest {

    @Test
    fun `variant defaults to grouped current rendering`() {
        assertThat(SearchLayout.resolve(null)).isEqualTo("grouped")
        assertThat(SearchLayout.resolve("grid")).isEqualTo("grid")
        assertThat(SearchLayout.resolve("list")).isEqualTo("list")
        assertThat(SearchLayout.resolve("rows_by_source")).isEqualTo("rows_by_source")
        assertThat(SearchLayout.resolve("licorne")).isEqualTo("grouped")
    }

    @Test
    fun `grouping keeps appearance order and resultsOnly flattens`() {
        val results = listOf(
            SearchItemUi(id = "1", title = "Un", sourceName = "B"),
            SearchItemUi(id = "2", title = "Deux", sourceName = "A"),
            SearchItemUi(id = "3", title = "Trois", sourceName = "B"),
            SearchItemUi(id = "4", title = "Quatre"),
        )
        val groups = SearchLayout.groupBySource(results, resultsOnly = false)
        assertThat(groups.map { it.first }).containsExactly("B", "A", "Source").inOrder()
        assertThat(groups[0].second.map { it.id }).containsExactly("1", "3").inOrder()

        val flat = SearchLayout.groupBySource(results, resultsOnly = true)
        assertThat(flat).hasSize(1)
        assertThat(flat[0].first).isEmpty()
        assertThat(flat[0].second).hasSize(4)
    }

    @Test
    fun `density defaults to current factor`() {
        assertThat(SearchLayout.densityFactor(null)).isEqualTo(1f)
        assertThat(SearchLayout.densityFactor("compact")).isLessThan(1f)
        assertThat(SearchLayout.densityFactor("spacious")).isGreaterThan(1f)
    }
}
