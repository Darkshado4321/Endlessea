package dev.endlesssea.app

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.filler.parseFillerHtml
import dev.endlesssea.app.scene.parseSceneSearch
import dev.endlesssea.app.scene.titlesClose
import dev.endlesssea.app.extensions.ExtensionOrigin
import dev.endlesssea.app.iptv.IptvPlaylist
import dev.endlesssea.app.torrent.ExtensionTorrent
import dev.endlesssea.app.torrent.bdecode
import dev.endlesssea.app.torrent.bencode
import dev.endlesssea.app.torrent.decodeInfoHash
import dev.endlesssea.app.torrent.parseMagnet
import dev.endlesssea.app.torrent.parseTorrent
import dev.endlesssea.app.tracking.anilistScoreRaw
import dev.endlesssea.app.tracking.bestPublicMatch
import dev.endlesssea.app.tracking.parsePublicAniList
import dev.endlesssea.app.torrent.BValue
import org.junit.Test

class AddedFeaturesTest {
    @Test
    fun bencodeRoundTripAndInfoSlice() {
        val raw = "d4:infod4:name4:demo6:lengthi4e12:piece lengthi2e6:pieces20:aaaaaaaaaaaaaaaaaaaaeee".toByteArray()
        val (root, info) = bdecode(raw, "info")
        assertThat((root as BValue.Dict).get("info")).isInstanceOf(BValue.Dict::class.java)
        assertThat(info).isNotNull()
        assertThat(String(info!!)).startsWith("d4:name")
        assertThat(bencode(BValue.Int(42)).decodeToString()).isEqualTo("i42e")
    }

    @Test
    fun torrentInfoHashUsesRawInfoBytes() {
        // Piece length must stay in the accepted range (16 KiB and above).
        val info = "d6:lengthi16384e4:name4:demo12:piece lengthi16384e6:pieces20:aaaaaaaaaaaaaaaaaaaae".toByteArray()
        val file = "d8:announce12:http://t/ann4:info".toByteArray() + info + "e".toByteArray()
        val meta = parseTorrent(file)
        assertThat(meta.totalLength).isEqualTo(16384)
        assertThat(meta.trackers).contains("http://t/ann")
        assertThat(meta.files).hasSize(1)
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(info)
        assertThat(meta.infoHash.contentEquals(digest)).isTrue()
    }

    @Test
    fun magnetHashAndFillerAndScene() {
        val magnet = parseMagnet("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Demo&tr=udp://tracker.example/announce")
        assertThat(magnet.infoHash).hasLength(20)
        assertThat(decodeInfoHash("0123456789abcdef0123456789abcdef01234567")).hasLength(20)
        val filler = parseFillerHtml("""<tr class="filler"><td class="Number">2-3</td><td class="Type">Filler</td></tr><tr class="canon"><td class="Number">1</td><td class="Type">Manga</td></tr>""")
        assertThat(filler[2]).isEqualTo("filler")
        assertThat(filler[1]).isEqualTo("canon")
        val scene = parseSceneSearch("""{"result":[{"anilist":{"id":9,"title":{"romaji":"Demo"}},"episode":4,"from":65.2,"similarity":0.91}]}""")
        assertThat(scene.single().title).isEqualTo("Demo")
        assertThat(scene.single().episode).isEqualTo(4)
        assertThat(titlesClose("Demo", "demo!")).isTrue()
        val hits = parsePublicAniList("""{"data":{"Page":{"media":[{"id":9,"title":{"romaji":"Demo"},"episodes":12}]}}}""")
        assertThat(bestPublicMatch("Demo", hits)?.anilistId).isEqualTo(9)
        assertThat(anilistScoreRaw(8)).isEqualTo(80)
    }

    @Test
    fun iptvSupportsHttpUdpRtpRtspAndMetadata() {
        val raw = """
            #EXTM3U url-tvg="https://example.com/epg.xml"
            #EXTINF:-1 group-title="News" tvg-id="ch1.fr" tvg-logo="https://example.com/ch1.png",Une
            https://example.com/une.m3u8
            #EXTINF:-1,Deux
            udp://239.0.0.1:1234
            #EXTINF:-1,IgnoreFtp
            ftp://example.com/skip.ts
            #EXTINF:-1,Trois
            rtsp://example.com/live
        """.trimIndent()
        val parsed = IptvPlaylist.parse(raw)
        assertThat(parsed.map { it.name }).containsExactly("Une", "Deux", "Trois").inOrder()
        assertThat(parsed[0].group).isEqualTo("News")
        assertThat(parsed[0].tvgId).isEqualTo("ch1.fr")
        assertThat(parsed[0].logoUrl).isEqualTo("https://example.com/ch1.png")
        assertThat(IptvPlaylist.extractEpgUrl(raw)).isEqualTo("https://example.com/epg.xml")
        assertThat(IptvPlaylist.playable("rtp://239.0.0.2:5000")).isTrue()
        assertThat(IptvPlaylist.playable("ftp://example.com/skip.ts")).isFalse()
    }

    @Test
    fun extensionTorrentAndGithubOrigin() {
        assertThat(ExtensionTorrent.isTorrent("magnet:?xt=urn:btih:abc")).isTrue()
        assertThat(ExtensionTorrent.isTorrent("https://example.com/video.m3u8")).isFalse()
        assertThat(ExtensionOrigin.githubPage("https://raw.githubusercontent.com/acme/ext/main/index.json"))
            .isEqualTo("https://github.com/acme/ext")
        assertThat(ExtensionOrigin.label(null, "Ada")).contains("bac à sable")
    }
}
