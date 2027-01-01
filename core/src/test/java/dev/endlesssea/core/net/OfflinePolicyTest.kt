package dev.endlesssea.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** §chantier-M : politique sans streaming/réseau (logique pure). */
class OfflinePolicyTest {

    @Test
    fun `decide couvre les trois etats`() {
        assertEquals(
            NetworkAvailability.ONLINE,
            OfflinePolicy.decide(strictOffline = false, hasNetwork = true),
        )
        assertEquals(
            NetworkAvailability.NO_NETWORK,
            OfflinePolicy.decide(strictOffline = false, hasNetwork = false),
        )
        // Le strict prime, réseau présent ou non.
        assertEquals(
            NetworkAvailability.STRICT_OFFLINE,
            OfflinePolicy.decide(strictOffline = true, hasNetwork = true),
        )
        assertEquals(
            NetworkAvailability.STRICT_OFFLINE,
            OfflinePolicy.decide(strictOffline = true, hasNetwork = false),
        )
    }

    @Test
    fun `appels automatiques publics seulement en ligne`() {
        assertTrue(NetworkAvailability.ONLINE.allowsAutomaticPublicCall)
        assertFalse(NetworkAvailability.NO_NETWORK.allowsAutomaticPublicCall)
        assertFalse(NetworkAvailability.STRICT_OFFLINE.allowsAutomaticPublicCall)
    }

    @Test
    fun `catalogue impossible sans reseau, possible en strict pour le LAN`() {
        assertTrue(NetworkAvailability.ONLINE.allowsCatalogCall)
        assertFalse(NetworkAvailability.NO_NETWORK.allowsCatalogCall)
        assertTrue(NetworkAvailability.STRICT_OFFLINE.allowsCatalogCall)
    }

    @Test
    fun `blocksUrl refuse le public en strict, laisse le local et les fichiers`() {
        assertTrue(OfflinePolicy.blocksUrl(true, "https://example.com/index.json"))
        assertFalse(OfflinePolicy.blocksUrl(true, "http://192.168.1.10:8096/Items"))
        assertFalse(OfflinePolicy.blocksUrl(true, "http://nas.local/playlist.m3u"))
        assertFalse(OfflinePolicy.blocksUrl(true, "content://media/external/video/1"))
        assertFalse(OfflinePolicy.blocksUrl(true, "file:///storage/emulated/0/a.mkv"))
        assertFalse(OfflinePolicy.blocksUrl(true, "magnet:?xt=urn:btih:abc"))
        assertFalse(OfflinePolicy.blocksUrl(false, "https://example.com/"))
        assertFalse(OfflinePolicy.blocksUrl(true, null))
        assertFalse(OfflinePolicy.blocksUrl(true, "  "))
    }

    @Test
    fun `lien lisible selon l etat reseau`() {
        val local = "content://media/external/video/1"
        val lan = "http://192.168.1.10/video.mkv"
        val remote = "https://cdn.example.com/video.m3u8"
        assertTrue(OfflinePolicy.isPlayableUrl(NetworkAvailability.ONLINE, remote))
        assertTrue(OfflinePolicy.isPlayableUrl(NetworkAvailability.STRICT_OFFLINE, local))
        assertTrue(OfflinePolicy.isPlayableUrl(NetworkAvailability.STRICT_OFFLINE, lan))
        assertFalse(OfflinePolicy.isPlayableUrl(NetworkAvailability.STRICT_OFFLINE, remote))
        assertTrue(OfflinePolicy.isPlayableUrl(NetworkAvailability.NO_NETWORK, local))
        assertTrue(OfflinePolicy.isPlayableUrl(NetworkAvailability.NO_NETWORK, "file:///a.mkv"))
        // Sans réseau, même le LAN est injoignable.
        assertFalse(OfflinePolicy.isPlayableUrl(NetworkAvailability.NO_NETWORK, lan))
        assertFalse(OfflinePolicy.isPlayableUrl(NetworkAvailability.NO_NETWORK, remote))
        assertFalse(OfflinePolicy.isPlayableUrl(NetworkAvailability.ONLINE, ""))
        assertFalse(OfflinePolicy.isPlayableUrl(NetworkAvailability.ONLINE, null))
    }

    @Test
    fun `messages humains sans technique ni URL`() {
        val messages = listOf(
            OfflinePolicy.humanMessage(UnknownHostException("Unable to resolve host \"x\"")),
            OfflinePolicy.humanMessage(SocketTimeoutException("timeout")),
            OfflinePolicy.humanMessage(IOException("Mode hors-ligne strict : requête bloquée vers x")),
            OfflinePolicy.humanMessage(IOException("failed to connect to /1.2.3.4")),
            OfflinePolicy.humanMessage("Unable to resolve host \"api.example.com\""),
            OfflinePolicy.humanMessage("java.net.SocketTimeoutException: timeout"),
            OfflinePolicy.humanMessage(null as Throwable?),
            OfflinePolicy.humanMessage(null as String?),
        )
        messages.forEach { message ->
            assertTrue(message, message.isNotBlank())
            assertFalse(message, message.contains("Exception"))
            assertFalse(message, message.contains("http"))
            assertFalse(message, message.contains("example.com"))
        }
        // Un message déjà rédigé pour l'utilisateur est conservé.
        assertEquals(
            "Catalogue vide pour cette source.",
            OfflinePolicy.humanMessage("Catalogue vide pour cette source."),
        )
    }

    @Test
    fun `message de blocage sans URL complete`() {
        val message = OfflinePolicy.blockedMessage("https://example.com/a?token=secret")
        assertTrue(message.contains("example.com"))
        assertFalse(message.contains("secret"))
        assertFalse(message.contains("https://"))
    }
}
