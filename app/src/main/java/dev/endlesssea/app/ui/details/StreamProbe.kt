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
    /** Faux quand le réseau n'a pas répondu assez vite : le lecteur peut encore tenter le flux. */
    val conclusive: Boolean = true,
)

/**
 * Sonde bornée d'un candidat avec exactement les en-têtes de lecture fournis par
 * l'extension. Le corps n'est jamais conservé et l'URL n'entre pas dans le
 * diagnostic : les signatures, cookies et jetons restent confidentiels.
 */
class StreamProbe(private val http: OkHttpClient) {
    private companion object {
        const val PROBE_TIMEOUT_MS = 5_000L
    }

    suspend fun verify(link: VideoLink): StreamProbeResult = withContext(Dispatchers.IO) {
        // §abyss : le lien n'est pas une URL mais une charge à déchiffrer. La
        // seule vérification honnête est donc de lire vraiment les premiers
        // octets : si la tête se déchiffre en `ftyp`, le fichier est jouable.
        if (dev.endlesssea.core.abyss.EsAbyss.estLien(link.url)) return@withContext verifierAbyss(link)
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
            withTimeout(PROBE_TIMEOUT_MS + 500L) {
                val call = http.newCall(request)
                // `execute()` est bloquant : un timeout coroutine seul ne peut
                // pas interrompre une résolution DNS ou une socket lente.
                call.timeout().timeout(PROBE_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                call.execute().use { response ->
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
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            StreamProbeResult(false, reason = "délai dépassé", conclusive = false)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            StreamProbeResult(false, reason = error.javaClass.simpleName, conclusive = false)
        } catch (error: Exception) {
            StreamProbeResult(false, reason = error.javaClass.simpleName, conclusive = false)
        }
    }

    /** Abyss : ouvre le flux, déchiffre la tête et regarde la boîte MP4. */
    private suspend fun verifierAbyss(link: VideoLink): StreamProbeResult = runCatching {
        withTimeout(12_000L) {
            dev.endlesssea.core.abyss.EsAbyss.ouvrir(
                lien = link.url,
                position = 0L,
                entetes = link.headers,
                client = http,
            ).use { flux ->
                val tete = ByteArray(16)
                var lus = 0
                while (lus < tete.size) {
                    val n = flux.entree.read(tete, lus, tete.size - lus)
                    if (n <= 0) break
                    lus += n
                }
                val boite = if (lus >= 8) String(tete, 4, 4, Charsets.ISO_8859_1) else ""
                val ok = boite == "ftyp" || boite == "moov" || boite == "styp"
                StreamProbeResult(
                    verified = ok,
                    httpCode = 200,
                    reason = if (ok) "flux déchiffré" else "tête illisible",
                )
            }
        }
    }.getOrElse { StreamProbeResult(false, reason = it.javaClass.simpleName) }
}

internal fun verificationStateAfterProbe(result: StreamProbeResult): StreamVerification = when {
    result.verified -> StreamVerification.VERIFIED
    result.conclusive -> StreamVerification.REJECTED
    else -> StreamVerification.EXTRACTED
}

internal fun canAttemptPlayback(result: StreamProbeResult): Boolean = result.verified || !result.conclusive

internal fun isProbeableStream(link: VideoLink): Boolean = when (link.streamType) {
    StreamType.HLS, StreamType.DASH, StreamType.DIRECT_FILE -> true
    else -> false
}

/** Diagnostic volontairement réduit au serveur déclaré, jamais à l'URL. */
internal fun safeStreamDiagnostic(link: VideoLink, result: StreamProbeResult): String =
    "${link.server.ifBlank { "serveur inconnu" }} · ${result.reason}"
