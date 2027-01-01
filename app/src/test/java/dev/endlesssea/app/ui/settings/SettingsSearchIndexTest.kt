package dev.endlesssea.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {

    @Test
    fun individualQueriesResolveExactDoorAndSubTab() {
        val a4k = SettingsSearchIndex.search("anime4k")
        assertTrue(a4k.isNotEmpty())
        assertEquals("playback", a4k.first().doorId)
        assertEquals("extra", a4k.first().subPart)

        val dovi = SettingsSearchIndex.search("dolby vision")
        assertTrue(dovi.isNotEmpty())
        assertEquals("playback", dovi.first().doorId)
        assertEquals("decodeur", dovi.first().subPart)

        val hdrToys = SettingsSearchIndex.search("astra")
        assertTrue(hdrToys.isNotEmpty())
        assertEquals("playback", hdrToys.first().doorId)
        assertEquals("hdr", hdrToys.first().subPart)

        val wifi = SettingsSearchIndex.search("wifi")
        assertTrue(wifi.isNotEmpty())
        assertEquals("downloads", wifi.first().doorId)

        val trackers = SettingsSearchIndex.search("locallist")
        assertTrue(trackers.isNotEmpty())
        assertEquals("trackers", trackers.first().doorId)

        val subs = SettingsSearchIndex.search("opensubtitles")
        assertTrue(subs.isNotEmpty())
        assertEquals("playback", subs.first().doorId)
        assertEquals("extra", subs.first().subPart)
    }

    @Test
    fun normalizedAccentInsensitiveSearchMatchesMultiTokenQueries() {
        val decoded = SettingsSearchIndex.search("décodeur")
        assertTrue(decoded.any { it.subPart == "decodeur" })

        val blueTheme = SettingsSearchIndex.search("theme bleu")
        assertTrue(blueTheme.any { it.doorId == "look" && it.subPart == "look" })

        assertTrue(SettingsSearchIndex.search("   ").isEmpty())
    }

    @Test
    fun preciseTitleMatchesRankAheadOfIncidentalKeywords() {
        val results = SettingsSearchIndex.search("image arrière-plan")
        assertTrue(results.isNotEmpty())
        assertEquals("bg_image", results.first().id)
    }
}
