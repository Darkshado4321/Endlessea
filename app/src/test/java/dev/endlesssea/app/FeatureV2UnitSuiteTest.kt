package dev.endlesssea.app

import androidx.test.core.app.ApplicationProvider
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.iptv.IptvPlaylist
import dev.endlesssea.app.iptv.XmltvParser
import dev.endlesssea.app.iptv.XtreamCodesClient
import dev.endlesssea.app.iptv.XtreamCredentials
import dev.endlesssea.app.security.SecureTokenVault
import dev.endlesssea.app.torrent.BValue
import dev.endlesssea.app.torrent.MseProtocolEncryption
import dev.endlesssea.app.torrent.PexExtension
import dev.endlesssea.app.torrent.Rc4Cipher
import dev.endlesssea.app.torrent.UtpProtocol
import dev.endlesssea.app.torrent.bencode
import dev.endlesssea.app.torrent.handshake
import dev.endlesssea.data.db.TrackerAccountEntity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeatureV2UnitSuiteTest {

    @Test
    fun iptvPlaylist_parsesUdpRtpRtspLogosAndXmltvEpg() {
        val m3u = """
            #EXTM3U url-tvg="https://epg.example/guide.xml"
            #EXTINF:-1 tvg-id="fr2.hd" tvg-logo="https://cdn.example/fr2.png" group-title="France",France 2 HD
            udp://@239.0.0.1:1234
            #EXTINF:-1 tvg-id="cam1" group-title="Cam",Stream RTSP
            rtsp://live.example:554/stream
            #EXTINF:-1 group-title="News",Flux RTP
            rtp://224.0.0.5:5004
        """.trimIndent()

        assertEquals("https://epg.example/guide.xml", IptvPlaylist.extractEpgUrl(m3u))
        val channels = IptvPlaylist.parse(m3u)
        assertEquals(3, channels.size)
        assertEquals("France 2 HD", channels[0].name)
        assertEquals("https://cdn.example/fr2.png", channels[0].logoUrl)
        assertEquals("fr2.hd", channels[0].tvgId)
        assertEquals("UDP", IptvPlaylist.protocolTag(channels[0].url))
        assertEquals("RTSP", IptvPlaylist.protocolTag(channels[1].url))
        assertEquals("RTP", IptvPlaylist.protocolTag(channels[2].url))

        val xml = """
            <tv>
              <programme start="20261216120000 +0000" stop="20261216130000 +0000" channel="fr2.hd">
                <title>Journal 13h</title>
              </programme>
              <programme start="20261216130000 +0000" stop="20261216140000 +0000" channel="fr2.hd">
                <title>Documentaire Mer</title>
              </programme>
            </tv>
        """.trimIndent()
        val epg = XmltvParser.parse(xml)
        val midDayMs = XmltvParser.parseXmltvTime("20261216123000 +0000")
        val nowNext = XmltvParser.currentAndNext(epg, channels[0], nowMs = midDayMs)
        assertEquals("Journal 13h", nowNext.current?.title)
        assertEquals("Documentaire Mer", nowNext.next?.title)
    }

    @Test
    fun xtreamCodesClient_parsesLiveStreamsAndCategories() {
        val cats = XtreamCodesClient.parseCategoriesJson(
            """[{"category_id":"12","category_name":"Sport HD"}]""",
        )
        val list = XtreamCodesClient.parseLiveStreamsJson(
            serverBase = "https://xtream.example:8443",
            creds = XtreamCredentials("https://xtream.example:8443", "alice", "secret"),
            raw = """[{"stream_id":405,"name":"Match 1","category_id":"12","stream_icon":"https://cdn.example/m.png","epg_channel_id":"sport.1"}]""",
            categories = cats,
        )
        assertEquals(1, list.size)
        assertEquals("Match 1", list[0].name)
        assertEquals("Sport HD", list[0].group)
        assertEquals("https://xtream.example:8443/live/alice/secret/405.m3u8", list[0].url)
        assertEquals("https://cdn.example/m.png", list[0].logoUrl)
        assertEquals("sport.1", list[0].tvgId)
    }

    @Test
    fun torrentTransport_mseRc4UtpAndPexRoundTrip() {
        val secret = ByteArray(96) { (it + 7).toByte() }
        val infoHash = ByteArray(20) { (0xA0 + it).toByte() }
        val (outA, inA) = MseProtocolEncryption.deriveKeystreams(secret, infoHash, initiator = true)
        val (outB, inB) = MseProtocolEncryption.deriveKeystreams(secret, infoHash, initiator = false)

        val plain = "BitTorrent encrypted test payload".toByteArray()
        val encrypted = outA.process(plain)
        assertFalse(encrypted.contentEquals(plain))
        assertArrayEquals(plain, inB.process(encrypted))
        assertArrayEquals(plain, inA.process(outB.process(plain)))

        val rc4 = Rc4Cipher("key".toByteArray()).apply { skip(1024) }
        assertNotNull(rc4.process("abc".toByteArray()))

        val req1 = MseProtocolEncryption.computeReq1Hash(secret)
        val req2x3 = MseProtocolEncryption.computeReq2XorReq3(infoHash, secret)
        assertEquals(20, req1.size)
        assertEquals(20, req2x3.size)

        // uTP packet encode/decode
        val pkt = UtpProtocol.Packet(
            type = UtpProtocol.TYPE_DATA,
            connectionId = 4242,
            timestampUs = 123456,
            timestampDiffUs = 45,
            windowSize = 65536,
            seqNr = 12,
            ackNr = 11,
            payload = byteArrayOf(1, 2, 3, 4),
        )
        val decoded = UtpProtocol.decode(UtpProtocol.encode(pkt))!!
        assertEquals(UtpProtocol.TYPE_DATA, decoded.type)
        assertEquals(4242, decoded.connectionId)
        assertEquals(12, decoded.seqNr)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), decoded.payload)

        // PEX handshake + peer exchange
        val hs = handshake(infoHash, ByteArray(20) { 1 }, enablePex = true)
        assertTrue((hs[25].toInt() and 0x10) != 0)

        val extHs = PexExtension.buildExtendedHandshake(pexId = 3)
        val parsedHs = PexExtension.parseExtendedMessage(extHs)
        assertEquals(3, parsedHs.remoteUtPexId)

        val peerSample = listOf(
            InetSocketAddress("198.51.100.10", 51413),
            InetSocketAddress("203.0.113.20", 6881),
        )
        val pexPayload = PexExtension.buildPexPayload(remoteUtPexId = 3, peers = peerSample)
        val parsedPex = PexExtension.parseExtendedMessage(pexPayload)
        assertEquals(2, parsedPex.addedPeers.size)
        assertEquals("198.51.100.10", parsedPex.addedPeers[0].address.hostAddress)
        assertEquals(51413, parsedPex.addedPeers[0].port)
    }

    @Test
    fun secureTokenVaultAndPrefsEssentialMode_roundTripCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val vault = SecureTokenVault(ctx)
        val rawAcc = TrackerAccountEntity(
            service = "ANILIST",
            userName = "viewer",
            accessToken = "tok_secret_123",
            refreshToken = "ref_secret_456",
            apiKey = "tmdb_api_789",
        )
        assertTrue(vault.hasPlaintextSecrets(rawAcc))
        val encrypted = vault.encryptAccount(rawAcc)
        assertFalse(vault.hasPlaintextSecrets(encrypted))
        assertNotEquals("tok_secret_123", encrypted.accessToken)
        assertEquals("tok_secret_123", vault.decryptAccount(encrypted).accessToken)
        assertEquals("ref_secret_456", vault.decryptAccount(encrypted).refreshToken)
        assertEquals("tmdb_api_789", vault.decryptAccount(encrypted).apiKey)

        val prefs = AppPrefs(ctx)
        assertTrue(prefs.settingsEssentialMode.value)
        prefs.setSettingsEssentialMode(false)
        assertFalse(prefs.settingsEssentialMode.value)
        prefs.setJimakuKey("jimaku_test_key")
        assertEquals("jimaku_test_key", prefs.jimakuKey.value)
    }
}
