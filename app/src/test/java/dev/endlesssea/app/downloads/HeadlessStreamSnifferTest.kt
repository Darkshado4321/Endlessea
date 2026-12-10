package dev.endlesssea.app.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HeadlessStreamSnifferTest {

    @Test
    fun detectStreamKind_identifiesRealStreamsAndRejectsAdsBumpersAndSegments() {
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/video/master.m3u8?token=abc"))
            .isEqualTo("HLS")
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/manifest.mpd"))
            .isEqualTo("DASH")
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/file.mp4"))
            .isEqualTo("DIRECT_FILE")
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/play?mime=application/vnd.apple.mpegurl"))
            .isEqualTo("HLS")

        // Segments, assets, and ad/bumper decoys must be ignored
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/seg_001.ts")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/init.m4s")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/sub.vtt")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/ads/preroll.mp4")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/bumper_intro.mp4")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/vast_tag.m3u8")).isNull()
        assertThat(HeadlessStreamSniffer.detectStreamKind("https://cdn.example/preview.mp4")).isNull()
    }

    @Test
    fun adHostAndPopupRedirectShield_blocksTrackersAndCrossDomainPopups() {
        assertThat(HeadlessStreamSniffer.isBlockedAdHost("https://stats.g.doubleclick.net/track")).isTrue()
        assertThat(HeadlessStreamSniffer.isBlockedAdHost("https://cdn.adsterra.com/pop.js")).isTrue()
        assertThat(HeadlessStreamSniffer.isBlockedAdHost("https://edge.uqload.net/embed-123.html")).isFalse()

        assertThat(
            HeadlessStreamSniffer.isLikelySameHostOrRedirect(
                "https://embed.uqload.net/e/123",
                "https://cdn2.uqload.net/hls/123.m3u8",
            ),
        ).isTrue()
        assertThat(
            HeadlessStreamSniffer.isLikelySameHostOrRedirect(
                "https://embed.uqload.net/e/123",
                "https://spam-casino-popup.biz/offer",
            ),
        ).isFalse()
    }

    @Test
    fun chooseBestStream_prefersHlsMasterOverDashAndDirectFile() {
        val mp4 = HeadlessStreamSniffer.SniffedStream("https://cdn.example/720.mp4", "DIRECT_FILE", emptyMap())
        val dash = HeadlessStreamSniffer.SniffedStream("https://cdn.example/manifest.mpd", "DASH", emptyMap())
        val hls = HeadlessStreamSniffer.SniffedStream("https://cdn.example/index.m3u8", "HLS", emptyMap())
        val master = HeadlessStreamSniffer.SniffedStream("https://cdn.example/master.m3u8", "HLS", emptyMap())

        assertThat(HeadlessStreamSniffer.chooseBestStream(listOf(mp4, dash, hls))).isEqualTo(hls)
        assertThat(HeadlessStreamSniffer.chooseBestStream(listOf(mp4, hls, master))).isEqualTo(master)
        assertThat(HeadlessStreamSniffer.chooseBestStream(listOf(mp4, dash))).isEqualTo(dash)
        assertThat(HeadlessStreamSniffer.chooseBestStream(emptyList())).isNull()
    }

    @Test
    fun parseProbeResult_handlesQuotedJsonWithStreamsAndIframe() {
        val raw = """"{\"streams\":[\"https://cdn.example/1.m3u8\",\"https://cdn.example/1.m3u8\"],\"iframe\":\"https://player.example/e/42\"}""""
        val parsed = HeadlessStreamSniffer.parseProbeResult(raw)
        assertThat(parsed.streams).containsExactly("https://cdn.example/1.m3u8")
        assertThat(parsed.iframeUrl).isEqualTo("https://player.example/e/42")
    }

    @Test
    fun buildResultHeaders_preservesInitialRefererOriginAndCookies() {
        val headers = HeadlessStreamSniffer.buildResultHeaders(
            pageUrl = "https://embed.example/v/1",
            initialHeaders = mapOf("X-Custom" to "1"),
            effectiveUserAgent = "EndlessSea/Test",
            cookies = "cf_clearance=abc",
        )
        assertThat(headers["User-Agent"]).isEqualTo("EndlessSea/Test")
        assertThat(headers["Referer"]).isEqualTo("https://embed.example/v/1")
        assertThat(headers["Origin"]).isEqualTo("https://embed.example")
        assertThat(headers["Cookie"]).isEqualTo("cf_clearance=abc")
        assertThat(headers["X-Custom"]).isEqualTo("1")
    }
}
