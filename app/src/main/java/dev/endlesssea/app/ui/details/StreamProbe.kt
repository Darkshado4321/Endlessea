package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request

/** État distinct de l'extraction : un lien trouvé n'est pas encore un flux joignable. */
enum class StreamVerification { EXTRACTED, VERIFYING, VERIFIED, REJECTED }

data class StreamProbeResult(
    val verified: Boolean,
    val httpCode: Int? = null,
    val reason: String,
)

/**
 * Sonde bornée d'un candidat avec exactement les en-têtes de lecture fournis par
 * l'extension. Le corps n'est jamais conservé et l'URL n'entre pas dans le
 * diagnostic : les signatures, cookies et jetons restent confidentiels.
 */
class StreamProbe(private val http: OkHttpClient) {
    suspend fun verify(link: VideoLink): StreamProbeResult = withContext(Dispatchers.IO) {
        if (!link.url.startsWith("https://", ignoreCase = true) &&
            !link.url.startsWith("http://", ignoreCase = true)
        ) return@withContext StreamProbeResult(false, reason = "schéma non HTTP")

        val request = Request.Builder().url(link.url).get().apply {
            link.headers.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) header(name, value)
            }
            if (link.headers.keys.none { it.equals("Range", ignoreCase = true) }) {
                header("Range", "bytes=0-2047")
            }
            header("Accept-Encoding", "identity")
        }.build()

        try {
            withTimeout(8_000L) {
                http.newCall(request).execute().use { response ->
                    ensureActive()
                    val code = response.code
                    if (code !in 200..299) {
                        return@withTimeout StreamProbeResult(false, code, "HTTP $code")
                    }
                    val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    val prefix = response.body?.source()?.let { source ->
                        source.request(2_048)
                        source.buffer.clone().readByteArray(minOf(source.buffer.size, 2_048L))
                    } ?: byteArrayOf()
                    val text = prefix.toString(Charsets.UTF_8).trimStart()
                    val html = contentType.contains("text/html") ||
                        text.startsWith("<!doctype html", ignoreCase = true) ||
                        text.startsWith("<html", ignoreCase = true)
                    val valid = when (link.streamType) {
                        StreamType.HLS -> !html && (text.startsWith("#EXTM3U") || contentType.contains("mpegurl"))
                        StreamType.DASH -> !html && (text.contains("<MPD", ignoreCase = true) || contentType.contains("dash+xml"))
                        StreamType.DIRECT_FILE -> !html && prefix.isNotEmpty()
                        else -> false
                    }
                    StreamProbeResult(
                        verified = valid,
                        httpCode = code,
                        reason = if (valid) "flux joignable" else if (html) "page HTML reçue" else "contenu inattendu",
                    )
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            StreamProbeResult(false, reason = error.javaClass.simpleName)
        } catch (error: Exception) {
            StreamProbeResult(false, reason = error.javaClass.simpleName)
        }
    }
}

internal fun isProbeableStream(link: VideoLink): Boolean = when (link.streamType) {
    StreamType.HLS, StreamType.DASH, StreamType.DIRECT_FILE -> true
    else -> false
}

/** Diagnostic volontairement réduit au serveur déclaré, jamais à l'URL. */
internal fun safeStreamDiagnostic(link: VideoLink, result: StreamProbeResult): String =
    "${link.server.ifBlank { "serveur inconnu" }} · ${result.reason}"
