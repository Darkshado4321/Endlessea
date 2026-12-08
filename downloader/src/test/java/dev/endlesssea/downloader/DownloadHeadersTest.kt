package dev.endlesssea.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadHeadersTest {
    @Test fun `ajoute agent et referent quand ils manquent`() {
        val out = DownloadHeaders.withBrowserDefaults("https://cdn.example.com/a/b.mp4", emptyMap())
        assertEquals(DownloadHeaders.BROWSER_UA, out["User-Agent"])
        assertEquals("https://cdn.example.com/", out["Referer"])
    }

    @Test fun `ne remplace jamais les en-tetes de l extension`() {
        val given = mapOf("User-Agent" to "ExtUA", "Referer" to "https://site.tld/page")
        val out = DownloadHeaders.withBrowserDefaults("https://cdn.example.com/a.mp4", given)
        assertEquals("ExtUA", out["User-Agent"])
        assertEquals("https://site.tld/page", out["Referer"])
    }

    @Test fun `la casse des en-tetes fournis est respectee`() {
        val out = DownloadHeaders.withBrowserDefaults("https://cdn.example.com/a.mp4", mapOf("user-agent" to "x"))
        assertEquals("x", out["user-agent"])
        assertTrue(out.keys.none { it == "User-Agent" })
    }

    @Test fun `une url illisible ne provoque pas de referent`() {
        val out = DownloadHeaders.withBrowserDefaults("pas une url", emptyMap())
        assertTrue(out["Referer"] == null)
        assertEquals(DownloadHeaders.BROWSER_UA, out["User-Agent"])
    }
}
