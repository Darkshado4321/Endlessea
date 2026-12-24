package dev.endlesssea.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
    fun rankingPutsTitleMatchesFirst() {
        // « wifi » est dans le titre du réglage téléchargements : il doit
        // passer avant les réglages qui ne le citent qu'en mots-clés.
        val wifi = SettingsSearchIndex.search("wifi")
        assertEquals("dl_wifi_only", wifi.first().id)

        val sauvegarde = SettingsSearchIndex.search("sauvegarde")
        assertTrue(sauvegarde.isNotEmpty())
        assertTrue(sauvegarde.first().title.contains("Sauvegarde", ignoreCase = true))
    }

    @Test
    fun sensitiveAndPreviewFlags() {
        val keys = SettingsSearchIndex.search("cle api")
        assertTrue(keys.any { it.id == "subtitle_api_keys" && it.sensitive })

        val pin = SettingsSearchIndex.search("code verrouillage")
        assertTrue(pin.any { it.sensitive })

        val atelier = SettingsSearchIndex.search("atelier apercu")
        assertTrue(atelier.any { it.hasPreview })

        // Un réglage ordinaire n'est ni secret ni visuel.
        val wifi = SettingsSearchIndex.search("wifi uniquement")
        assertTrue(wifi.isNotEmpty())
        assertFalse(wifi.first().sensitive)
    }

    @Test
    fun everyEntryTargetsAKnownCategoryAndIdsAreUnique() {
        val doors = SettingsCatalog.categories.map { it.id }.toSet() + "trackers"
        assertTrue(SettingsSearchIndex.entries.all { it.doorId in doors })
        val ids = SettingsSearchIndex.entries.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun limitIsRespected() {
        assertTrue(SettingsSearchIndex.search("a", limit = 3).size <= 3)
        assertTrue(SettingsSearchIndex.search("theme", limit = 0).isEmpty())
    }
}
