package dev.endlesssea.app.ui.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonDisplayTest {
    @Test fun genericSeasonNamesStayAsSeasonLabels() {
        assertEquals("Saison 2", seasonDisplayTitle(2, "Saison 2", null))
        assertEquals("Saison 4", seasonDisplayTitle(4, "Saison 4 VF", null))
        assertEquals("Spéciaux", seasonDisplayTitle(0, "Specials", null))
    }

    @Test fun arcNameWinsOverSeasonNumber() {
        assertEquals("Marineford", seasonDisplayTitle(8, "Saison 8", "Marineford"))
        assertEquals("Arc de l'île", seasonDisplayTitle(3, "Arc de l'île", null))
        assertFalse(isGenericSeasonName("Arc de l'île"))
        assertTrue(isGenericSeasonName("Season 1"))
    }

    @Test fun missingSeasonArtFallsBackToTheTitlePoster() {
        assertEquals("https://poster", seasonPoster(null, null, "https://poster"))
        assertEquals("https://still", seasonPoster(null, "https://still", "https://poster"))
        assertEquals("https://season", seasonPoster("https://season", "https://still", "https://poster"))
    }
}
