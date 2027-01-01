package dev.endlesssea.app.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier C — lecture hors-ligne : jamais un fichier partiel. */
class ReliabilityCOfflineTest {

    private data class Copy(val episodeId: String?, val uri: String)

    @Test
    fun partialCopyIsSkippedForTheCompleteOne() {
        val copies = listOf(
            Copy("e1", "file:///downloads/episode.mkv.part"),
            Copy("e1", "file:///downloads/episode.mkv"),
        )
        val chosen = readableDownload(copies, "e1", { it.episodeId }, { it.uri }) { true }
        assertEquals("file:///downloads/episode.mkv", chosen?.uri)
    }

    @Test
    fun onlyPartialOrBlankCopiesMeanNoOfflinePlayback() {
        val copies = listOf(
            Copy("e1", "content://downloads/episode.mkv.part?x=1"),
            Copy("e1", ""),
        )
        assertNull(readableDownload(copies, "e1", { it.episodeId }, { it.uri }) { true })
        assertTrue(DownloadLocator.isPartial("file:///a/b.mkv.PART"))
    }
}
