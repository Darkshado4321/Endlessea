package dev.endlesssea.app.ui.search

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §recherche : tourniquet entre sources (modèle Cloudstream).
 */
class SearchOrderingTest {

    private data class Hit(val source: String, val title: String)

    private val ranks = mapOf("a" to 0, "b" to 1, "c" to 2)
    private fun rank(s: String) = ranks[s] ?: 99

    @Test
    fun `round robin takes one result per source in turn`() {
        val items = listOf(
            Hit("a", "a1"), Hit("a", "a2"), Hit("a", "a3"),
            Hit("b", "b1"), Hit("b", "b2"),
            Hit("c", "c1"),
        )
        val out = SearchOrdering.interleaved(items, { it.source }, ::rank)
        assertThat(out.map { it.title })
            .containsExactly("a1", "b1", "c1", "a2", "b2", "a3").inOrder()
    }

    @Test
    fun `an exhausted source leaves no gap`() {
        val items = listOf(
            Hit("a", "a1"), Hit("a", "a2"), Hit("a", "a3"), Hit("a", "a4"),
            Hit("b", "b1"),
        )
        val out = SearchOrdering.interleaved(items, { it.source }, ::rank)
        assertThat(out.map { it.title }).containsExactly("a1", "b1", "a2", "a3", "a4").inOrder()
    }

    @Test
    fun `no result is ever lost or duplicated`() {
        val items = (1..37).map { Hit(listOf("a", "b", "c", "z")[it % 4], "t$it") }
        for (mode in SearchOrdering.Mode.entries) {
            val out = SearchOrdering.apply(mode, items, { it.source }, ::rank)
            assertThat(out).hasSize(items.size)
            assertThat(out.toSet()).isEqualTo(items.toSet())
        }
    }

    @Test
    fun `source rank is respected within each turn`() {
        // « c » est mieux classee que « z », inconnue au classement.
        val items = listOf(Hit("z", "z1"), Hit("c", "c1"), Hit("a", "a1"))
        val out = SearchOrdering.interleaved(items, { it.source }, ::rank)
        assertThat(out.map { it.title }).containsExactly("a1", "c1", "z1").inOrder()
    }

    @Test
    fun `equal ranks keep arrival order`() {
        // Deux sources inconnues : celle qui a repondu la premiere passe
        // devant, sinon l'affichage sautillerait a chaque reponse.
        val items = listOf(Hit("y", "y1"), Hit("x", "x1"), Hit("y", "y2"), Hit("x", "x2"))
        val out = SearchOrdering.interleaved(items, { it.source }, ::rank)
        assertThat(out.map { it.title }).containsExactly("y1", "x1", "y2", "x2").inOrder()
    }

    @Test
    fun `grouping keeps each source in one block`() {
        val items = listOf(Hit("b", "b1"), Hit("a", "a1"), Hit("b", "b2"), Hit("a", "a2"))
        val out = SearchOrdering.grouped(items, { it.source }, ::rank)
        assertThat(out.map { it.title }).containsExactly("a1", "a2", "b1", "b2").inOrder()
    }

    @Test
    fun `a single source is left untouched`() {
        val items = listOf(Hit("a", "a1"), Hit("a", "a2"), Hit("a", "a3"))
        assertThat(SearchOrdering.interleaved(items, { it.source }, ::rank)).isEqualTo(items)
    }

    @Test
    fun `empty and single lists are handled`() {
        val empty = emptyList<Hit>()
        assertThat(SearchOrdering.interleaved(empty, { it.source }, ::rank)).isEmpty()
        val one = listOf(Hit("a", "a1"))
        assertThat(SearchOrdering.interleaved(one, { it.source }, ::rank)).isEqualTo(one)
    }

    @Test
    fun `mode parsing is tolerant and defaults to round robin`() {
        assertThat(SearchOrdering.Mode.of("grouped")).isEqualTo(SearchOrdering.Mode.GROUPED)
        assertThat(SearchOrdering.Mode.of("INTERLEAVED")).isEqualTo(SearchOrdering.Mode.INTERLEAVED)
        for (bad in listOf(null, "", "   ", "licorne")) {
            assertThat(SearchOrdering.Mode.of(bad)).isEqualTo(SearchOrdering.Mode.INTERLEAVED)
        }
    }
}
