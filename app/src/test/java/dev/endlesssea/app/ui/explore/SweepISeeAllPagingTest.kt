package dev.endlesssea.app.ui.explore

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** §balayage-I : pagination « Tout voir » (dédup + réessai après échec). */
class SweepISeeAllPagingTest {

    private fun item(id: String) = SearchItemUi(id = id, title = id)

    @Test
    fun `merge drops duplicates across pages and within a page`() {
        val merged = SeeAllPaging.merge(
            existing = listOf(item("a"), item("b")),
            incoming = listOf(item("b"), item("c"), item("c"), item("d")),
        )
        assertThat(merged.map { it.id }).containsExactly("a", "b", "c", "d").inOrder()
    }

    @Test
    fun `merge ignores blank ids and keeps existing instance`() {
        val merged = SeeAllPaging.merge(listOf(item("a")), listOf(item(""), item("  ")))
        assertThat(merged.map { it.id }).containsExactly("a")
    }

    @Test
    fun `retry is allowed after an error even without next page`() {
        assertThat(
            SeeAllPaging.canLoad(
                loading = false, loadingMore = false,
                hasNextPage = false, error = "boom",
            ),
        ).isTrue()
    }

    @Test
    fun `no load while loading more, nor at end without error`() {
        assertThat(
            SeeAllPaging.canLoad(true, loadingMore = true, hasNextPage = true, error = null),
        ).isFalse()
        assertThat(
            SeeAllPaging.canLoad(false, loadingMore = false, hasNextPage = false, error = null),
        ).isFalse()
        assertThat(
            SeeAllPaging.canLoad(false, loadingMore = false, hasNextPage = true, error = null),
        ).isTrue()
    }
}
