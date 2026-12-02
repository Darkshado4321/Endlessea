package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageMatchTest {
    private fun link(server: String) = VideoLink(
        url = "https://example.test",
        streamType = StreamType.HLS,
        server = server,
        audioLang = AudioLang.OTHER,
    )

    @Test fun englishPreferenceMatchesANonFrenchServer() {
        assertTrue(LanguageMatch.matches("en", link("English server")))
        assertFalse(LanguageMatch.matches("en", link("VF HD")))
        assertEquals(0, LanguageMatch.rank("ja", link("Japanese raw")))
    }

    @Test fun synopsisIsNotTurnedIntoABadge() {
        assertEquals("2024", LanguageMatch.shortBadge("2024"))
        assertEquals(null, LanguageMatch.shortBadge("Un long synopsis qui ne doit pas devenir une pastille."))
    }
}
