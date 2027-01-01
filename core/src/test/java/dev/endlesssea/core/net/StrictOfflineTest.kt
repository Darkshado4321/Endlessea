package dev.endlesssea.core.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** §es-117 : hors-ligne strict — seules les requêtes locales passent. */
class StrictOfflineTest {

    @Test
    fun `local hosts are allowed`() {
        listOf(
            "localhost", "app.localhost", "nas.local", "127.0.0.1",
            "10.0.0.5", "172.16.1.2", "172.31.255.1", "192.168.1.10",
            "169.254.3.4", "::1", "[::1]", "fe80::1", "fd00::2",
        ).forEach { assertTrue(it, StrictOffline.isLocalHost(it)) }
    }

    @Test
    fun `public hosts are not local`() {
        listOf(
            "example.com", "8.8.8.8", "172.32.0.1", "192.169.1.1",
            "11.0.0.1", "2001:4860:4860::8888", "", "  ", "999.1.1.1",
            "localhost.example.com", "evil-local.com",
        ).forEach { assertFalse(it, StrictOffline.isLocalHost(it)) }
        assertFalse(StrictOffline.isLocalHost(null))
    }

    @Test
    fun `blocks only when strict`() {
        assertTrue(StrictOffline.blocks(strictOffline = true, host = "example.com"))
        assertFalse(StrictOffline.blocks(strictOffline = true, host = "192.168.1.2"))
        assertFalse(StrictOffline.blocks(strictOffline = false, host = "example.com"))
    }
}
