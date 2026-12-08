package dev.endlesssea.downloader.dash

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/** Downloads a static DASH manifest into one video file, plus optional audio and text sidecars. */
class DashEngine(private val client: OkHttpClient) {

    suspend fun resolve(url: String, headers: Map<String, String> = emptyMap(), requestedHeight: Int = 0): DashPlan =
        withContext(Dispatchers.IO) {
            get(url, headers).use { response ->
                val body = response.body?.byteStream()?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > 4 * 1024 * 1024) throw DashError("Manifeste DASH trop volumineux")
                        output.write(buffer, 0, count)
                    }
                    output.toString("UTF-8")
                } ?: throw DashError("Manifeste DASH vide")
                dashPlan(body, response.request.url.toString(), requestedHeight)
            }
        }

    /**
     * Appends [track] to [target], starting at segment [fromIdx].
     * Bytes are streamed to disk so a long episode does not sit in RAM.
     */
    suspend fun download(
        track: DashTrack,
        headers: Map<String, String>,
        target: File,
        fromIdx: Int,
        onSegment: suspend (Int) -> Unit,
    ): Long = coroutineScope {
        target.parentFile?.mkdirs()
        if (fromIdx == 0 && target.exists()) target.delete()
        val pending = track.segments.filter { it.idx >= fromIdx }
        withContext(Dispatchers.IO) {
            FileOutputStream(target, true).use { fos ->
                if (fromIdx == 0 && track.initUrl != null) {
                    val initBytes = fetchSegmentBytes(track.initUrl, headers)
                    fos.write(initBytes)
                    fos.flush()
                }
                if (pending.size >= 8) {
                    for (batch in pending.chunked(3)) {
                        coroutineContext.ensureActive()
                        val fetched = batch.map { segment ->
                            async { segment to fetchSegmentBytes(segment.url, headers) }
                        }.awaitAll()
                        for ((segment, bytes) in fetched) {
                            withContext(NonCancellable) {
                                fos.write(bytes)
                                fos.flush()
                                onSegment(segment.idx)
                            }
                        }
                    }
                } else {
                    val copyBuf = ByteArray(64 * 1024)
                    for (segment in pending) {
                        coroutineContext.ensureActive()
                        streamUrlTo(segment.url, headers, fos, copyBuf)
                        withContext(NonCancellable) {
                            fos.flush()
                            onSegment(segment.idx)
                        }
                    }
                }
            }
        }
        withContext(Dispatchers.IO) { target.length() }
    }

    private suspend fun fetchSegmentBytes(url: String, headers: Map<String, String>): ByteArray {
        var last: Exception? = null
        for (attempt in 0..2) {
            try {
                currentCoroutineContext().ensureActive()
                get(url, headers).use { response ->
                    val body = response.body ?: throw DashError("Segment vide")
                    return body.bytes()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: DashError) {
                last = e
            } catch (e: Exception) {
                last = e
            }
            if (attempt < 2) delay((attempt + 1) * 700L)
        }
        throw DashError("Segment indisponible : ${last?.message ?: "réseau"}")
    }

    private suspend fun streamUrlTo(
        url: String,
        headers: Map<String, String>,
        out: FileOutputStream,
        buffer: ByteArray,
    ) {
        var last: Exception? = null
        for (attempt in 0..2) {
            try {
                currentCoroutineContext().ensureActive()
                get(url, headers).use { response ->
                    val body = response.body ?: throw DashError("Segment vide")
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                }
                return
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: DashError) {
                last = e
            } catch (e: Exception) {
                last = e
            }
            if (attempt < 2) delay((attempt + 1) * 700L)
        }
        throw DashError("Segment indisponible : ${last?.message ?: "réseau"}")
    }

    private fun get(url: String, headers: Map<String, String>): okhttp3.Response {
        val full = dev.endlesssea.downloader.DownloadHeaders.withBrowserDefaults(url, headers)
        val request = Request.Builder().url(url).apply {
            if (full.keys.none { it.equals("Accept", true) }) header("Accept", "*/*")
            if (full.keys.none { it.equals("Accept-Language", true) }) {
                header("Accept-Language", "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            full.forEach { (name, value) -> header(name, value) }
        }.build()
        val response = client.newCall(request).execute()
        if (response.code !in 200..299) {
            response.close()
            throw DashError("HTTP ${response.code}")
        }
        return response
    }
}
