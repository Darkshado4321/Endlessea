package dev.endlesssea.app.iptv

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Logique pure IPTV/EPG (chantier C) : aucun réseau, aucun XmlPullParser. */
class EpgIptvLogicTest {

    private fun prog(title: String, start: Long, stop: Long) =
        EpgProgram(channelId = "tf1", title = title, startMs = start, stopMs = stop)

    private val channel = IptvChannel(name = "TF1", url = "http://x/live", tvgId = "tf1.fr")

    @Test
    fun `now next avec chevauchement prend le plus recent et le prochain debut`() {
        val epg = mapOf(
            XmltvParser.normalizeKey("tf1") to listOf(
                prog("Long film", 0, 10_000),
                prog("Journal", 4_000, 6_000),
                prog("Météo", 6_000, 7_000),
            ),
        )
        val nowNext = XmltvParser.currentAndNext(epg, channel, nowMs = 5_000)
        assertThat(nowNext.current?.title).isEqualTo("Journal")
        // Météo commence avant la fin du Long film : l'ancien code la sautait.
        assertThat(nowNext.next?.title).isEqualTo("Météo")
    }

    @Test
    fun `now next dans un trou donne seulement le prochain`() {
        val epg = mapOf(
            XmltvParser.normalizeKey("tf1") to listOf(
                prog("Passé", 0, 1_000),
                prog("Futur", 9_000, 10_000),
            ),
        )
        val nowNext = XmltvParser.currentAndNext(epg, channel, nowMs = 5_000)
        assertThat(nowNext.current).isNull()
        assertThat(nowNext.next?.title).isEqualTo("Futur")
        assertThat(XmltvParser.upcoming(epg, channel, nowMs = 5_000).map { it.title })
            .containsExactly("Futur")
    }

    @Test
    fun `appariement EPG insensible casse accents qualite et suffixe pays`() {
        assertThat(XmltvParser.normalizeKey("TF1 HD")).isEqualTo(XmltvParser.normalizeKey("tf1.fr"))
        assertThat(XmltvParser.normalizeKey("L'Équipe")).isEqualTo("lequipe")
        assertThat(XmltvParser.normalizeKey("France 24")).isEqualTo("france24")
        // Deux chaînes distinctes ne fusionnent pas.
        assertThat(XmltvParser.normalizeKey("TF1")).isNotEqualTo(XmltvParser.normalizeKey("TFX"))
    }

    @Test
    fun `horodatage XMLTV strict fuseaux et formes reelles`() {
        val utc = XmltvParser.parseXmltvTime("20261223200000")
        assertThat(utc).isGreaterThan(0L)
        assertThat(XmltvParser.parseXmltvTime("20261223200000 +0100")).isEqualTo(utc - 3_600_000L)
        assertThat(XmltvParser.parseXmltvTime("20261223200000+01:00")).isEqualTo(utc - 3_600_000L)
        assertThat(XmltvParser.parseXmltvTime("20261223200000Z")).isEqualTo(utc)
        assertThat(XmltvParser.parseXmltvTime("202612232000")).isEqualTo(utc) // sans secondes
        assertThat(XmltvParser.parseXmltvTime("20261223200000.500 +0000")).isEqualTo(utc)
        // Dates invalides rejetées, pas « reportées » par un parseur indulgent.
        assertThat(XmltvParser.parseXmltvTime("20261323200000")).isEqualTo(0L)
        assertThat(XmltvParser.parseXmltvTime("20261240200000")).isEqualTo(0L)
        assertThat(XmltvParser.parseXmltvTime("20261223200000 +2460")).isEqualTo(0L)
        assertThat(XmltvParser.parseXmltvTime("n'importe quoi")).isEqualTo(0L)
    }

    @Test
    fun `progression du programme en cours bornee`() {
        val p = prog("Film", 1_000, 3_000)
        assertThat(p.progressAt(500)).isEqualTo(0f)
        assertThat(p.progressAt(2_000)).isEqualTo(0.5f)
        assertThat(p.progressAt(9_000)).isEqualTo(1f)
    }

    @Test
    fun `M3U doublons exacts retires et attributs guillemets simples`() {
        val text = """
            #EXTM3U url-tvg="http://epg.example/a.xml, http://epg.example/b.xml"
            #EXTINF:-1 tvg-id='tf1' tvg-name='TF1 nom' group-title='Généralistes',TF1
            http://flux.example/tf1.m3u8
            #EXTINF:-1 tvg-id='tf1',TF1
            http://flux.example/tf1.m3u8
            #EXTINF:-1 tvg-logo="file:///etc/passwd",
            http://flux.example/autre.m3u8
        """.trimIndent()
        val channels = IptvPlaylist.parse(text)
        assertThat(channels).hasSize(2)
        assertThat(channels[0].tvgId).isEqualTo("tf1")
        assertThat(channels[0].group).isEqualTo("Généralistes")
        // Logo non http(s) écarté.
        assertThat(channels[1].logoUrl).isEmpty()
        assertThat(IptvPlaylist.extractEpgUrl(text)).isEqualTo("http://epg.example/a.xml")
    }

    @Test
    fun `M3U tvg-name en repli quand le nom est absent`() {
        val text = "#EXTINF:-1 tvg-name=\"Arte HD\",\nhttp://flux.example/arte.m3u8"
        assertThat(IptvPlaylist.parse(text).single().name).isEqualTo("Arte HD")
    }
}
