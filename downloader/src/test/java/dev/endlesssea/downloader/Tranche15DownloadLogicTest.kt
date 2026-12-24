package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.downloader.dash.dashPlan
import dev.endlesssea.downloader.dash.isoDurationSeconds
import dev.endlesssea.downloader.hls.HlsEngine
import okhttp3.OkHttpClient
import org.junit.Test

/** Logique pure tranche 15 : retry, admission, file, HLS, DASH. Non lancés ici. */
class Tranche15DownloadLogicTest {

    @Test
    fun `retry-after seconds and http date are bounded`() {
        assertThat(StallAndRetryPolicy.parseRetryAfterMs("30", 0L)).isEqualTo(30_000L)
        assertThat(StallAndRetryPolicy.parseRetryAfterMs("-5", 0L)).isNull()
        assertThat(StallAndRetryPolicy.segmentBackoffMs(0, 999_999_999L))
            .isAtMost(StallAndRetryPolicy.MAX_BACKOFF_MS)
        assertThat(StallAndRetryPolicy.segmentBackoffMs(0)).isEqualTo(1_000L)
        assertThat(StallAndRetryPolicy.segmentBackoffMs(3)).isEqualTo(8_000L)
    }

    @Test
    fun `permanent http codes are not retried`() {
        assertThat(StallAndRetryPolicy.classify("HTTP 403")).isEqualTo(RetryVerdict.REFRESH_LINK)
        assertThat(StallAndRetryPolicy.classifyHttp(400)).isEqualTo(RetryVerdict.PERMANENT)
        assertThat(StallAndRetryPolicy.classifyHttp(429)).isEqualTo(RetryVerdict.RETRY)
        assertThat(StallAndRetryPolicy.maxTaskAttempts(RetryVerdict.PERMANENT)).isEqualTo(0)
    }

    @Test
    fun `quota admission blocks before exceeding`() {
        val config = SmartDownloadConfig(wifiOnly = false, quotaBytes = 1_000L)
        val verdict = SmartDownloadPolicy.checkAdmission(
            config, isOnWifi = true, availableBytes = 10_000L,
            estimatedSizeBytes = 200L, currentHourOfDay = 12, usedQuotaBytes = 900L,
        )
        assertThat(verdict).isInstanceOf(DownloadAdmission.QuotaReached::class.java)
        assertThat(verdict.pauseReason).isEqualTo("quota_wait")
    }

    @Test
    fun `queue ageing dedupe and monotonic order`() {
        val old = QueueTask("old", "QUEUED", 0, 0L)
        assertThat(agedPriority(old, 1_800_000L)).isEqualTo(1)
        assertThat(agedPriority(old, 100L * 1_800_000L)).isEqualTo(9)
        assertThat(downloadDedupeKey("p", "ep1", "A.mkv", "https://x/1"))
            .isEqualTo(downloadDedupeKey("p", "ep1", "a.mkv", "https://y/2"))
        assertThat(monotonicCreatedAt(100L, 100L)).isEqualTo(101L)
        assertThat(monotonicCreatedAt(200L, 100L)).isEqualTo(200L)
    }

    @Test
    fun `hls key rotation byterange and none`() {
        val engine = HlsEngine(OkHttpClient())
        val plan = engine.parseMediaPlaylist(
            "https://cdn.test/v/media.m3u8",
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:7
            #EXT-X-KEY:METHOD=AES-128,URI="key1.bin"
            #EXTINF:6,
            seg1.ts
            #EXT-X-KEY:METHOD=AES-128,URI="key2.bin",IV=0x0000000000000000000000000000000a
            #EXT-X-BYTERANGE:1000@2000
            #EXTINF:6,
            seg2.ts
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:6,
            seg3.ts
            #EXT-X-ENDLIST
            """.trimIndent(),
        )
        assertThat(plan.endList).isTrue()
        assertThat(plan.segments[0].keyUri).contains("key1.bin")
        assertThat(plan.segments[1].keyUri).contains("key2.bin")
        assertThat(plan.segments[1].byteRangeOffset).isEqualTo(2000L)
        assertThat(plan.segments[1].byteRangeLength).isEqualTo(1000L)
        assertThat(plan.segments[2].keyUri).isNull()
    }

    @Test
    fun `dash multi period segmentbase timeline and duration`() {
        assertThat(isoDurationSeconds("P1DT2H")).isEqualTo(93_600.0)
        val mpd = """
            <MPD type="static" mediaPresentationDuration="PT24S">
              <Period duration="PT12S">
                <AdaptationSet mimeType="video/mp4">
                  <SegmentTemplate timescale="1" duration="6" media="v${'$'}Number${'$'}.m4s" initialization="init.mp4"/>
                  <Representation id="v1" bandwidth="1000" height="720"/>
                </AdaptationSet>
              </Period>
              <Period duration="PT12S">
                <AdaptationSet mimeType="video/mp4">
                  <SegmentTemplate timescale="1" media="w${'$'}Time${'$'}.m4s" initialization="init2.mp4">
                    <SegmentTimeline><S t="0" d="6" r="-1"/></SegmentTimeline>
                  </SegmentTemplate>
                  <Representation id="v2" bandwidth="1000" height="720"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val plan = dashPlan(mpd, "https://cdn.test/manifest.mpd", 720)
        assertThat(plan.video.segments).hasSize(4)
        assertThat(plan.video.segments[2].initUrl).contains("init2.mp4")

        val base = """
            <MPD type="static" mediaPresentationDuration="PT60S">
              <Period><AdaptationSet mimeType="video/mp4">
                <Representation id="v" bandwidth="1000" height="480">
                  <BaseURL>movie.mp4</BaseURL>
                  <SegmentBase indexRange="100-200"/>
                </Representation>
              </AdaptationSet></Period>
            </MPD>
        """.trimIndent()
        val basePlan = dashPlan(base, "https://cdn.test/manifest.mpd", 0)
        assertThat(basePlan.video.segments).hasSize(1)
        assertThat(basePlan.video.segments[0].url).contains("movie.mp4")
    }
}
