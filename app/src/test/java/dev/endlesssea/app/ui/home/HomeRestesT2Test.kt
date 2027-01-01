package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** §restes-t2 : collections vivantes, drag blocs, pause carrousel. */
class HomeRestesT2Test {

    private fun candidate(
        id: String,
        category: String = "ANIME",
        status: String = "WATCHING",
        genres: List<String> = listOf("Action"),
        favorite: Boolean = false,
    ) = LivingCandidate(
        item = SearchItemUi(id = id, title = "Titre $id", genres = genres),
        category = category,
        status = status,
        favorite = favorite,
    )

    @Test
    fun `living collection filters by genre category status`() {
        val pool = listOf(
            candidate("a", genres = listOf("Action", "Drame")),
            candidate("b", category = "FILMS", status = "COMPLETED",
                genres = listOf("Comédie")),
            candidate("c", genres = listOf("action")),
        )
        fun eval(kind: String, value: String) = HomeCollections.evaluate(
            HomeCollection(
                id = "x", name = "X", items = emptyList(),
                rule = HomeCollectionRule.of(kind, value),
            ),
            pool,
        ).map { it.id }
        assertThat(eval("genre", "Action")).containsExactly("a", "c").inOrder()
        assertThat(eval("category", "films")).containsExactly("b")
        assertThat(eval("status", "COMPLETED")).containsExactly("b")
        // Règle sans résultat : vide honnête, pas de repli instantané.
        assertThat(eval("genre", "Horreur")).isEmpty()
    }

    @Test
    fun `snapshot collection unchanged and rule codec round trips`() {
        val snapshot = HomeCollection(
            id = "s", name = "Figée",
            items = listOf(SearchItemUi(id = "a", title = "A")),
        )
        assertThat(
            HomeCollections.evaluate(snapshot, listOf(candidate("b"))).map { it.id },
        ).containsExactly("a")

        val living = HomeCollection(
            id = "l", name = "Vivante", items = snapshot.items,
            rule = HomeCollectionRule.of("genre", "Action"),
        )
        val prefs = HomeCollections.putCollection(emptyMap(), living)
        val reread = HomeCollections.collections(prefs).single()
        assertThat(reread.rule).isEqualTo(living.rule)
        assertThat(reread.items.map { it.id }).containsExactly("a")
        // Règle inconnue relue = instantané, jamais de crash.
        assertThat(HomeCollectionRule.of("licorne", "x").isLiving).isFalse()
        assertThat(HomeCollectionRule.of("genre", " ").isLiving).isFalse()
    }

    @Test
    fun `available rule values come from local pool only`() {
        val values = HomeCollections.availableRuleValues(
            listOf(
                candidate("a", genres = listOf("Action", "Drame")),
                candidate("b", category = "FILMS", genres = listOf("action")),
            ),
        )
        assertThat(values["genre"]).containsExactly("Action", "Drame").inOrder()
        assertThat(values["category"]).containsExactly("ANIME", "FILMS").inOrder()
        assertThat(values["status"]).containsExactly("WATCHING")
    }

    @Test
    fun `block moveTo renumbers and bounds`() {
        val blocks = HomeBlocks.defaults()
        val moved = HomeBlocks.moveTo(blocks, HomeBlockKind.ROWS, 0)
        assertThat(moved.first().kind).isEqualTo(HomeBlockKind.ROWS)
        assertThat(moved.map { it.order })
            .containsExactlyElementsIn(blocks.indices.toList()).inOrder()
        val bounded = HomeBlocks.moveTo(blocks, HomeBlockKind.SHORTCUTS, 99)
        assertThat(bounded.last().kind).isEqualTo(HomeBlockKind.SHORTCUTS)
    }

    @Test
    fun `carousel auto scroll pauses inactive route and interaction`() {
        assertThat(carouselAutoScrollActive(true, 4, true, false)).isTrue()
        assertThat(carouselAutoScrollActive(true, 4, false, false)).isFalse()
        assertThat(carouselAutoScrollActive(true, 4, true, true)).isFalse()
        assertThat(carouselAutoScrollActive(false, 4, true, false)).isFalse()
        assertThat(carouselAutoScrollActive(true, 1, true, false)).isFalse()
    }
}
