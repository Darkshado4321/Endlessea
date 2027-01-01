package dev.endlesssea.app.ui.common

import dev.endlesssea.app.ui.library.matchesEpisodeSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** §chantier-K : recherche locale tolérante (idée ShonenX, code original). */
class ShonenXKTextSearchTest {

    @Test fun foldStripsAccentsCaseAndPunctuation() {
        assertEquals("l attaque des titans", TextSearch.fold("L'Attaque des Titans"))
        assertEquals("pokemon", TextSearch.fold("Pokémon"))
        assertEquals("oeuvre", TextSearch.fold("Œuvre"))
        assertEquals("", TextSearch.fold(null))
        assertEquals("", TextSearch.fold("  —  "))
    }

    @Test fun accentsAreOptionalInQuery() {
        assertTrue(TextSearch.matches("pokemon", "Pokémon"))
        assertTrue(TextSearch.matches("attaque titans", "L'Attaque des Titans"))
    }

    @Test fun wordsMayComeInAnyOrderAndFromAnyField() {
        assertTrue(
            TextSearch.matches(
                "2023 action frieren",
                "Frieren", "Beyond Journey's End", "Action Drame", "2023",
            ),
        )
        assertFalse(TextSearch.matches("frieren comedie", "Frieren", "Drame"))
    }

    @Test fun gluedQueryMatchesSpacedTitle() {
        assertTrue(TextSearch.matches("onepiece", "One Piece"))
        assertTrue(TextSearch.matches("one piece", "OnePiece"))
    }

    @Test fun emptyQueryMatchesEverything() {
        assertTrue(TextSearch.matches("", "Frieren"))
        assertTrue(TextSearch.matches("   "))
        assertFalse(TextSearch.matches("frieren"))
    }

    @Test fun episodeSearchKeepsExactNumberAndAcceptsEpPrefix() {
        assertTrue(matchesEpisodeSearch("ep 12", 12.0, "Finale"))
        assertTrue(matchesEpisodeSearch("épisode 12,5", 12.5, "Spécial"))
        assertFalse(matchesEpisodeSearch("ep 12", 120.0, "Finale"))
        assertTrue(matchesEpisodeSearch("finale epique", 3.0, "La Finale Épique"))
    }
}
