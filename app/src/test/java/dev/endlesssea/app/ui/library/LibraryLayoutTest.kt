package dev.endlesssea.app.ui.library

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** §es-060 : variantes, tris, vue par catégorie, dossiers. */
class LibraryLayoutTest {

    private fun item(
        id: String,
        title: String,
        rating: Double? = null,
        year: Int? = null,
        addedAt: Long? = null,
        progress: Float? = null,
        unseen: Int? = null,
    ) = SearchItemUi(
        id = id, title = title, rating = rating, year = year,
        addedAt = addedAt, progress = progress, unseenCount = unseen,
    )

    @Test
    fun `new variant wins, legacy skin otherwise`() {
        assertThat(LibraryLayout.resolve("folders", "shelf")).isEqualTo("folders")
        assertThat(LibraryLayout.resolve("shelf", "tabs")).isEqualTo("tabs")
        assertThat(LibraryLayout.resolve(null, null)).isEqualTo("shelf")
    }

    @Test
    fun `default sort is alphabetical current order`() {
        val items = listOf(item("1", "Zeta"), item("2", "alpha"), item("3", "Milieu"))
        val sorted = LibraryLayout.sortItems(items, LibraryLayout.Sort.TITLE)
        assertThat(sorted.map { it.id }).containsExactly("2", "3", "1").inOrder()
    }

    @Test
    fun `rating year added progress sorts put missing last`() {
        val items = listOf(
            item("a", "A", rating = 7.0, year = 2020, addedAt = 100, progress = 0.5f),
            item("b", "B", rating = null, year = null, addedAt = null, progress = null),
            item("c", "C", rating = 9.0, year = 2024, addedAt = 300, progress = 0.9f),
        )
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.RATING).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.YEAR).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.ADDED).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.PROGRESS).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
        // Sens forcé croissant : absents toujours en fin.
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.RATING, descending = false)
                .map { it.id },
        ).containsExactly("a", "c", "b").inOrder()
    }

    @Test
    fun `view by category parses and overrides global`() {
        val parsed = LibraryLayout.parseViewByCategory(
            "FAV=list;LOCAL=folders;BAD=licorne;=list;EMPTY=",
        )
        assertThat(parsed).containsExactly("FAV", "list", "LOCAL", "folders")
        assertThat(LibraryLayout.variantForCategory("shelf", "FAV", parsed))
            .isEqualTo("list")
        assertThat(LibraryLayout.variantForCategory("dense_grid", "ALL", parsed))
            .isEqualTo("dense_grid")
    }

    @Test
    fun `folders group with exact counts and multi membership`() {
        val items = listOf(
            item("m1", "Un", unseen = 2),
            item("local-folder:/sd/Serie", "Serie", unseen = 3),
            item("m2", "Deux"),
        )
        val groups = LibraryLayout.groupByFolders(
            items = items,
            categories = listOf("Préférés", "Vide"),
            membersOf = { name ->
                if (name == "Préférés") listOf("m1", "folder:/sd/Serie") else emptyList()
            },
        )
        assertThat(groups.map { it.name }).containsExactly("Préférés", "Sans dossier").inOrder()
        assertThat(groups[0].count).isEqualTo(2)
        assertThat(groups[0].unseenTotal).isEqualTo(5)
        assertThat(groups[1].items.map { it.id }).containsExactly("m2")
    }

    @Test
    fun `dense width follows density and scale bounds`() {
        assertThat(LibraryLayout.denseColumnWidthDp(null, 1f)).isEqualTo(84f)
        assertThat(LibraryLayout.denseColumnWidthDp("comfortable", 1f)).isEqualTo(96f)
        assertThat(LibraryLayout.denseColumnWidthDp("spacious", 10f))
            .isWithin(0.01f).of(112f * 1.6f)
    }
}
