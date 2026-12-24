package dev.endlesssea.app.ui.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Chantier D : clés Lazy uniques, cache image dimensionné, libellé carte, indicateurs. */
class EsSurfaceLogicTest {

    @Test
    fun `stable keys keep first occurrence and suffix duplicates`() {
        assertThat(EsSurfaceLogic.stableLazyKeys(listOf("a", "b", "a", "a")))
            .containsExactly("a", "b", "a#2", "a#3").inOrder()
    }

    @Test
    fun `stable keys avoid collision with a raw suffixed key`() {
        val keys = EsSurfaceLogic.stableLazyKeys(listOf("a", "a#2", "a"))
        assertThat(keys.toSet()).hasSize(3)
        assertThat(keys[0]).isEqualTo("a")
        assertThat(keys[1]).isEqualTo("a#2")
    }

    @Test
    fun `stable keys fall back positionally for blank ids and honour prefix`() {
        assertThat(EsSurfaceLogic.stableLazyKeys(listOf("", " ", "x"), prefix = "row"))
            .containsExactly("row:blank:0", "row:blank:1", "row:x").inOrder()
        assertThat(EsSurfaceLogic.stableLazyKeys(emptyList())).isEmpty()
    }

    @Test
    fun `image cache key separates sizes and rejects blank urls`() {
        assertThat(EsSurfaceLogic.imageMemoryCacheKey("https://cdn/x.jpg", 104, 156))
            .isEqualTo("https://cdn/x.jpg@104x156")
        assertThat(EsSurfaceLogic.imageMemoryCacheKey("https://cdn/x.jpg", 900, 500))
            .isNotEqualTo(EsSurfaceLogic.imageMemoryCacheKey("https://cdn/x.jpg", 104, 156))
        assertThat(EsSurfaceLogic.imageMemoryCacheKey(null, 10, 10)).isNull()
        assertThat(EsSurfaceLogic.imageMemoryCacheKey("  ", 10, 10)).isNull()
        assertThat(EsSurfaceLogic.imageMemoryCacheKey("u", 0, 99999)).isEqualTo("u@1x4096")
    }

    @Test
    fun `card label never leaks title or subtitle under spoiler`() {
        val label = EsSurfaceLogic.cardAccessibilityLabel(
            title = "Titre secret",
            spoiler = true,
            subtitle = "Titre secret — Saison 2",
            year = 2024,
            progress = 0.5f,
            offline = true,
        )
        assertThat(label).doesNotContain("Titre secret")
        assertThat(label).contains("Spoiler")
        assertThat(label).contains("2024")
        assertThat(label).contains("Hors ligne")
    }

    @Test
    fun `card label formats rating and progress and drops duplicates`() {
        val label = EsSurfaceLogic.cardAccessibilityLabel(
            title = "Frieren",
            spoiler = false,
            subtitle = "2023",
            year = 2023,
            rating = 8.54,
            progress = 0.999f,
        )
        assertThat(label).isEqualTo("Frieren, 2023, 8.5/10, Progression 99 %")
        assertThat(
            EsSurfaceLogic.cardAccessibilityLabel(
                title = "X", spoiler = false, rating = Double.NaN, progress = Float.NaN,
            ),
        ).isEqualTo("X")
    }

    @Test
    fun `carousel indicator window always contains the current page`() {
        assertThat(EsSurfaceLogic.carouselIndicatorWindow(5, 2))
            .containsExactly(0, 1, 2, 3, 4).inOrder()
        val window = EsSurfaceLogic.carouselIndicatorWindow(20, 15)
        assertThat(window).hasSize(8)
        assertThat(window).contains(15)
        assertThat(EsSurfaceLogic.carouselIndicatorWindow(20, 19).last()).isEqualTo(19)
        assertThat(EsSurfaceLogic.carouselIndicatorWindow(0, 0)).isEmpty()
        assertThat(EsSurfaceLogic.carouselIndicatorWindow(20, -3).first()).isEqualTo(0)
    }
}
