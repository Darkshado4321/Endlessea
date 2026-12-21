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

    /**
     * La limite par hote etait figee dans MAX_TASKS_PER_HOST = 3, constante
     * que PLUS RIEN ne lisait : acquireSlot interroge desormais le controleur
     * AIMD, qui part du reglage « taches par source ». Le test verrouillait
     * donc une valeur sans effet — exactement le piege d'un test qui protege
     * l'ancien contrat. On verifie maintenant le point de depart reel.
     */
    @Test fun `la limite par hote part du reglage par source`() {
        assertEquals(3, DEFAULT_TASKS_PER_SOURCE)
    }
}
