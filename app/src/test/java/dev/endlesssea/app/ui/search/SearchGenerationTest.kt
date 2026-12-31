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
}
