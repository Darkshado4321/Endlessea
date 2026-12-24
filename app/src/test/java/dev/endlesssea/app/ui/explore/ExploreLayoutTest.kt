package dev.endlesssea.app.ui.explore

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** §es-062 explore : variantes, densité, rangées par source. */
class ExploreLayoutTest {

    @Test
    fun `variant defaults to grid`() {
        assertThat(ExploreLayout.resolve(null)).isEqualTo("grid")
        assertThat(ExploreLayout.resolve("rows_by_source")).isEqualTo("rows_by_source")
        assertThat(ExploreLayout.resolve("licorne")).isEqualTo("grid")
    }

    @Test
    fun `density factors and gaps`() {
        assertThat(ExploreLayout.densityFactor(null)).isEqualTo(1f)
        assertThat(ExploreLayout.densityFactor("compact")).isLessThan(1f)
        assertThat(ExploreLayout.densityFactor("spacious")).isGreaterThan(1f)
        assertThat(ExploreLayout.gapDp(null, "grid")).isEqualTo(8f)
        assertThat(ExploreLayout.gapDp(null, "dense_grid")).isEqualTo(6f)
    }

    @Test
    fun `rows by source merge dedupe and keep order`() {
        fun item(id: String) = SearchItemUi(id = id, title = id)
        val rows = listOf(
            ExploreRowUi("Ext A — Populaires", listOf(item("a1"), item("a2")), "pkg.a"),
            ExploreRowUi("Ext B — Films", listOf(item("b1")), "pkg.b"),
            ExploreRowUi("Ext A — Nouveautés", listOf(item("a2"), item("a3")), "pkg.a"),
        )
        val grouped = ExploreLayout.rowsBySource(rows, mapOf("pkg.b" to "Source B"))
        assertThat(grouped.map { it.sourceKey }).containsExactly("pkg.a", "pkg.b").inOrder()
        assertThat(grouped[0].title).isEqualTo("Ext A")
        assertThat(grouped[0].items.map { it.id })
            .containsExactly("a1", "a2", "a3").inOrder()
        assertThat(grouped[1].title).isEqualTo("Source B")
    }
}
