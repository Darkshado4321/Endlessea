package dev.endlesssea.player

import com.google.common.truth.Truth.assertThat
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

class HlsSignedQueryTest {
    @Test fun `inherits query under signed HLS directory`() {
        val root = "https://cdn.example/hls/id/master.m3u8?s=abc&e=123".toHttpUrl()
        val child = "https://cdn.example/hls/id/video/index.m3u8".toHttpUrl()
        assertThat(inheritHlsSignedQuery(root, child).toString())
            .isEqualTo("https://cdn.example/hls/id/video/index.m3u8?s=abc&e=123")
    }

    @Test fun `preserves child query and rejects other paths or hosts`() {
        val root = "https://cdn.example/hls/id/master.m3u8?s=abc".toHttpUrl()
        val own = "https://cdn.example/hls/id/video.m3u8?own=1".toHttpUrl()
        val sibling = "https://cdn.example/other/video.m3u8".toHttpUrl()
        val other = "https://other.example/hls/id/video.m3u8".toHttpUrl()
        assertThat(inheritHlsSignedQuery(root, own)).isEqualTo(own)
        assertThat(inheritHlsSignedQuery(root, sibling)).isEqualTo(sibling)
        assertThat(inheritHlsSignedQuery(root, other)).isEqualTo(other)
    }
}
