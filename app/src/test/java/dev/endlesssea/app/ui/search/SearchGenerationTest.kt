package dev.endlesssea.app.ui.search

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SearchGenerationTest {
    @Test
    fun `a result is current only for the same generation and source`() {
        assertThat(isCurrentSearch(4, 4, "ALL", "ALL")).isTrue()
        assertThat(isCurrentSearch(3, 4, "ALL", "ALL")).isFalse()
        assertThat(isCurrentSearch(4, 4, "ALL", "anime-source")).isFalse()
    }

    @Test
    fun `global exclusions do not block an explicitly opened source`() {
        val excluded = setOf("source-a")
        assertThat(shouldSearchSource("source-a", "ALL", excluded)).isFalse()
        assertThat(shouldSearchSource("source-a", "source-a", excluded)).isTrue()
        assertThat(shouldSearchSource("source-b", "source-a", excluded)).isFalse()
    }

    @Test
    fun `submitted history query is trimmed and whitespace is collapsed`() {
        assertThat(normalizedSubmittedQuery("  One   Piece\nFilm  ")).isEqualTo("One Piece Film")
    }
}
