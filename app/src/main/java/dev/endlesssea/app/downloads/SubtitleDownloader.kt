package dev.endlesssea.app.downloads

import android.content.Context
import android.net.Uri
import dev.endlesssea.app.local.DownloadStorage
import dev.endlesssea.app.ui.player.OnlineSubtitle
import dev.endlesssea.core.subtitle.SubtitleEncodingDetector
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.util.Locale
import java.util.zip.GZIPInputStream

data class SavedSubtitleResult(
    val publicUri: String,
    val cacheUri: String,
    val fileName: String,
)

/**
 * Téléchargeur direct de sous-titres (en ligne ou embarqués par une extension) :
 * gère GZIP, détecte/convertit l'encodage en UTF-8 propre, rejette les pages HTML,
 * garde une copie cache prête pour ExoPlayer et publie le fichier dans le dossier public
 * `EndlessSea/downloads/Sous-titres/<Titre>/`.
 */
object SubtitleDownloader {

    suspend fun downloadOnlineSubtitle(
        context: Context,
        http: OkHttpClient,
        storageRoot: String?,
        seriesTitle: String,
        sub: OnlineSubtitle,
    ): Result<SavedSubtitleResult> = downloadRawSubtitle(
        context = context,
        http = http,
        storageRoot = storageRoot,
        seriesTitle = seriesTitle,
        url = sub.downloadUrl,
        baseName = sub.name,
        lang = sub.lang,
        formatHint = sub.format,
        headers = mapOf("User-Agent" to "TemporaryUserAgent"),
    )

    suspend fun downloadSubtitleTrack(
        context: Context,
        http: OkHttpClient,
        storageRoot: String?,
        seriesTitle: String,
        episodeTitle: String,
        track: SubtitleTrack,
        headers: Map<String, String> = emptyMap(),
    ): Result<SavedSubtitleResult> {
        val extHint = when (track.format) {
            SubtitleFormat.SRT -> "srt"
            SubtitleFormat.VTT -> "vtt"
            SubtitleFormat.ASS -> "ass"
            SubtitleFormat.SSA -> "ssa"
            SubtitleFormat.UNKNOWN -> ""
        }
        val base = buildString {
            append(episodeTitle.ifBlank { "Episode" })
            val label = track.label.ifBlank { track.lang }
            if (label.isNotBlank()) append("_$label")
        }
        return downloadRawSubtitle(
            context = context,
            http = http,
            storageRoot = storageRoot,
            seriesTitle = seriesTitle,
            url = track.url,
            baseName = base,
            lang = track.lang,
            formatHint = extHint,
            headers = headers,
        )
    }

    internal suspend fun downloadRawSubtitle(
        context: Context,
        http: OkHttpClient,
        storageRoot: String?,
        seriesTitle: String,
        url: String,
        baseName: String,
        lang: String,
        formatHint: String,
        headers: Map<String, String> = emptyMap(),
    ): Result<SavedSubtitleResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(
                cleanUrl.startsWith("http://", true) ||
                    cleanUrl.startsWith("https://", true) ||
                    cleanUrl.startsWith("file://", true) ||
                    cleanUrl.startsWith("content://", true),
            ) { "URL de sous-titre invalide" }

            val rawBytes = readBytes(context, http, cleanUrl, headers)
            require(rawBytes.isNotEmpty() && rawBytes.size <= 16 * 1024 * 1024) {
                "Fichier de sous-titre vide ou trop volumineux"
            }

            val decodedText = decodeAndValidateSubtitleText(rawBytes)
            val ext = resolveExtension(formatHint, cleanUrl, decodedText)
            val safeSeries = DownloadStorage.sanitize(seriesTitle.ifBlank { "Sous-titres" })
            val fileName = buildFileName(baseName, lang, ext)

            val cacheDir = File(context.cacheDir, "subs").apply { mkdirs() }
            val cacheFile = File(cacheDir, "dl_${System.currentTimeMillis()}_${DownloadStorage.sanitize(fileName)}")
            cacheFile.writeText(decodedText, Charsets.UTF_8)

            val stageFile = File(cacheDir, "pub_${System.currentTimeMillis()}_${DownloadStorage.sanitize(fileName)}")
            stageFile.writeText(decodedText, Charsets.UTF_8)

            val publicUri = DownloadStorage.publishSidecar(
                context = context,
                rootUri = storageRoot,
                relativeDirs = listOf(DownloadStorage.DOWNLOADS_DIR, "Sous-titres", safeSeries),
                fileName = fileName,
                source = stageFile,
            ) ?: Uri.fromFile(cacheFile).toString()

            SavedSubtitleResult(
                publicUri = publicUri,
                cacheUri = Uri.fromFile(cacheFile).toString(),
                fileName = fileName,
            )
        }
    }

    internal fun decodeAndValidateSubtitleText(rawBytes: ByteArray): String {
        val buffered = BufferedInputStream(rawBytes.inputStream(), 8192)
        buffered.mark(4)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val isGzip = (b0 == 0x1F && b1 == 0x8B)
        val unzipped = if (isGzip) {
            GZIPInputStream(buffered).use { it.readBytes() }
        } else {
            buffered.readBytes()
        }
        val text = SubtitleEncodingDetector.decode(unzipped).text
        val probe = text.trimStart().take(96).lowercase(Locale.ROOT)
        require(!probe.startsWith("<!doctype html") && !probe.startsWith("<html")) {
            "Le serveur a renvoyé une page HTML au lieu d'un sous-titre"
        }
        require(text.isNotBlank()) { "Sous-titre vide après décodage" }
        return text
    }

    internal fun resolveExtension(formatHint: String, url: String, decodedText: String): String {
        val known = setOf("srt", "vtt", "ass", "ssa", "ttml")
        val hint = formatHint.trim().lowercase(Locale.ROOT).removePrefix(".")
        if (hint in known) return hint
        val fromUrl = runCatching {
            URIPathExtension(url)
        }.getOrNull()
        if (fromUrl != null && fromUrl in known) return fromUrl
        val head = decodedText.trimStart().take(32)
        return when {
            head.startsWith("WEBVTT", ignoreCase = true) -> "vtt"
            head.contains("[Script Info]", ignoreCase = true) -> "ass"
            head.startsWith("<tt", ignoreCase = true) -> "ttml"
            else -> "srt"
        }
    }

    internal fun buildFileName(baseName: String, lang: String, ext: String): String {
        val cleanBase = DownloadStorage.sanitize(
            baseName.substringBeforeLast('.').ifBlank { "sous_titre" },
        ).take(80)
        val cleanLang = DownloadStorage.sanitize(lang).lowercase(Locale.ROOT).take(12)
        val suffix = if (cleanLang.isNotBlank() && !cleanBase.lowercase(Locale.ROOT).contains(cleanLang)) {
            ".$cleanLang"
        } else ""
        return "$cleanBase$suffix.$ext"
    }

    private fun URIPathExtension(url: String): String? = runCatching {
        java.net.URI(url).path?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
    }.getOrNull()

    private fun readBytes(
        context: Context,
        http: OkHttpClient,
        url: String,
        headers: Map<String, String>,
    ): ByteArray {
        return when {
            url.startsWith("file://", true) -> {
                File(Uri.parse(url).path ?: url.removePrefix("file://")).readBytes()
            }
            url.startsWith("content://", true) -> {
                context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                    ?: error("Sous-titre local illisible")
            }
            else -> {
                val reqBuilder = Request.Builder().url(url).header("Accept", "*/*")
                var hasUa = false
                headers.forEach { (k, v) ->
                    if (k.equals("User-Agent", true)) hasUa = true
                    reqBuilder.header(k, v)
                }
                if (!hasUa) reqBuilder.header("User-Agent", "EndlessSea/2.0")
                http.newCall(reqBuilder.build()).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    res.body?.bytes() ?: ByteArray(0)
                }
            }
        }
    }
}
