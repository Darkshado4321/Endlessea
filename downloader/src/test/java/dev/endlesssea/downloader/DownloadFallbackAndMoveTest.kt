package dev.endlesssea.downloader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.downloader.segment.SegmentEngine
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DownloadFallbackAndMoveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val engine by lazy { SegmentEngine(OkHttpClient()) }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `moveOrCopyFile moves temporary part file cleanly and cleans source`() {
        val src = File(tempFolder.root, "episode.mp4.part").apply { writeBytes(ByteArray(2048) { 0x42 }) }
        val dst = File(tempFolder.newFolder("out"), "episode.mp4")

        DownloadManager.moveOrCopyFile(src, dst)

        assertThat(dst.isFile).isTrue()
        assertThat(dst.length()).isEqualTo(2048L)
        assertThat(src.exists()).isFalse()
    }

    @Test
    fun `inspectSuspiciousDownloadedFile rejects HTML or empty files and accepts valid MP4 header`() {
        val empty = File(tempFolder.root, "empty.mp4").apply { writeBytes(ByteArray(0)) }
        assertThat(DownloadManager.inspectSuspiciousDownloadedFile(empty, "empty.mp4")).isNotNull()

        val html = File(tempFolder.root, "fake.mp4").apply { writeText("<!DOCTYPE html><html>Blocked</html>") }
        assertThat(DownloadManager.inspectSuspiciousDownloadedFile(html, "fake.mp4")).contains("HTML")

        val tinyMp4 = File(tempFolder.root, "ok.mp4").apply {
            val bytes = ByteArray(1024)
            bytes[4] = 'f'.code.toByte()
            bytes[5] = 't'.code.toByte()
            bytes[6] = 'y'.code.toByte()
            bytes[7] = 'p'.code.toByte()
            writeBytes(bytes)
        }
        assertThat(DownloadManager.inspectSuspiciousDownloadedFile(tinyMp4, "ok.mp4")).isNull()
    }

    @Test
    fun `range rejection detector and browser header augmentation work properly`() {
        assertThat(DownloadManager.isRangeRejectionError(IOException("Ranges denied by CDN"))).isTrue()
        assertThat(DownloadManager.isRangeRejectionError(IOException("HTTP 416 Range Not Satisfiable"))).isTrue()
        assertThat(DownloadManager.isAntiBotOrForbidden(IOException("HTTP 403 Forbidden"))).isTrue()

        val augmented = DownloadManager.augmentBrowserHeaders("https://cdn.example.org/video/1.mp4", emptyMap())
        assertThat(augmented["User-Agent"]).contains("Mozilla/5.0")
        assertThat(augmented["Referer"]).isEqualTo("https://cdn.example.org/")
        assertThat(augmented["Origin"]).isEqualTo("https://cdn.example.org")
    }

    @Test
    fun `probe identifies extensionless EXTM3U response as HLS manifest`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(405))
        server.enqueue(
            MockResponse().setResponseCode(200)
                .addHeader("Content-Type: application/octet-stream")
                .setBody("#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10.0,\nseg0.ts\n#EXT-X-ENDLIST\n"),
        )
        val probe = engine.probe(server.url("/stream?token=xyz").toString())
        assertThat(probe.detectedStreamType).isEqualTo("HLS")
    }
}
