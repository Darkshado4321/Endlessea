package dev.endlesssea.downloader

import org.junit.Assert.assertEquals
import org.junit.Test

class HostThrottleTest {
    @Test fun `hostOf normalise les urls`() {
        assertEquals("vudeo.net", DownloadManager.hostOf("https://www.vudeo.net/a/b.mp4?x=1"))
        assertEquals("s12.bigcdn.cc", DownloadManager.hostOf("http://s12.BigCDN.cc/file.mp4"))
        assertEquals("", DownloadManager.hostOf(null))
        assertEquals("", DownloadManager.hostOf("pas une url"))
        assertEquals("", DownloadManager.hostOf(""))
    }

    @Test fun `la limite par hote reste raisonnable`() {
        assertEquals(3, DownloadManager.MAX_TASKS_PER_HOST)
    }
}
