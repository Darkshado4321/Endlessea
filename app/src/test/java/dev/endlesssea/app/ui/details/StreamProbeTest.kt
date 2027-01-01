package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

class StreamProbeTest {
    private lateinit var server: MockWebServer
    private lateinit var probe: StreamProbe

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        probe = StreamProbe(OkHttpClient())
    }

    @After fun tearDown() = server.shutdown()

    @Test fun hlsIsVerifiedWithPlaybackHeadersAndBoundedRange() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Type", "application/vnd.apple.mpegurl")
                .setBody("#EXTM3U\n#EXT-X-VERSION:3\n"),
        )
        val link = link(StreamType.HLS, headers = mapOf("Referer" to "https://origin.example/watch"))

        assertThat(probe.verify(link).verified).isTrue()
        val request = server.takeRequest()
        assertThat(request.getHeader("Referer")).isEqualTo("https://origin.example/watch")
        assertThat(request.getHeader("Range")).isEqualTo("bytes=0-2047")
    }

    @Test fun htmlLoginPageIsNotMistakenForAVideo() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody("<html>login</html>"))

        val result = probe.verify(link(StreamType.DIRECT_FILE))

        assertThat(result.verified).isFalse()
        assertThat(result.reason).isEqualTo("page HTML reçue")
    }

    @Test fun inconclusiveNetworkFailureRemainsAttemptableByPlayer() {
        val result = StreamProbeResult(false, reason = "délai dépassé", conclusive = false)
        assertThat(verificationStateAfterProbe(result)).isEqualTo(StreamVerification.EXTRACTED)
        assertThat(canAttemptPlayback(result)).isTrue()
    }

    @Test fun definitiveRejectionIsNotSentToPlayer() {
        val result = StreamProbeResult(false, 403, "HTTP 403", conclusive = true)
        assertThat(verificationStateAfterProbe(result)).isEqualTo(StreamVerification.REJECTED)
        assertThat(canAttemptPlayback(result)).isFalse()
    }

    @Test fun verifiedStreamRemainsImmediatelyAttemptable() {
        val result = StreamProbeResult(true, 206, "flux joignable")
        assertThat(verificationStateAfterProbe(result)).isEqualTo(StreamVerification.VERIFIED)
        assertThat(canAttemptPlayback(result)).isTrue()
    }

    @Test fun diagnosticsNeverContainSignedUrlOrHeaders() {
        val link = VideoLink(
            url = "https://cdn.example/video.m3u8?token=very-secret",
            streamType = StreamType.HLS,
            server = "CDN A",
            headers = mapOf("Cookie" to "session=secret"),
        )

        val text = safeStreamDiagnostic(link, StreamProbeResult(false, 403, "HTTP 403"))

        assertThat(text).isEqualTo("CDN A · HTTP 403")
        assertThat(text).doesNotContain("token")
        assertThat(text).doesNotContain("secret")
    }

    private fun link(type: StreamType, headers: Map<String, String> = emptyMap()) = VideoLink(
        url = server.url("/stream").toString(),
        streamType = type,
        server = "Test",
        headers = headers,
    )
}
