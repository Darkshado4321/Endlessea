package dev.endlesssea.app.ui.history

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HistorySearchTest {
    @Test
    fun `history search ignores accents punctuation and casing`() {
        assertThat(historyTextMatches("ete  aventure", "L'Été de l’aventure", "Épisode 03")).isTrue()
        assertThat(historyTextMatches("EPISODE-03", "L'Été de l’aventure", "Épisode 03")).isTrue()
    }

    @Test
    fun `all query terms may match different fields`() {
        assertThat(historyTextMatches("frieren 12", "Frieren", "Épisode 12")).isTrue()
        assertThat(historyTextMatches("frieren 13", "Frieren", "Épisode 12")).isFalse()
    }

    @Test
    fun `blank normalized query keeps every item`() {
        assertThat(historyTextMatches(" --- ", "Titre", "Épisode 1")).isTrue()
    }
}
