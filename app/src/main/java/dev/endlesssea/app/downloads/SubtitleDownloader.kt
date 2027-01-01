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
import java.util.zip.ZipInputStream

data class DecodedSubtitle(val text: String, val extension: String)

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

    // §optimisation-vitesse : Regex pré-compilés une fois (objet singleton).
    // Auparavant, ces motifs étaient reconstruits à chaque appel — et
    // surtout dans la boucle d'analyse d'archives (pickZipSubtitleEntry),
    // un coût CPU répété par entrée de zip.
    private val reTimecode = Regex("""\[\d{1,3}:\d{2}""")
    private val reSeasonEpisode = Regex("""s\d{1,2}[ ._-]*e\d{1,3}""")
    private val reLatinTokens = Regex("""[^a-z]+""")
    private val reLatinTokensNum = Regex("""[^a-z0-9]+""")

    suspend fun downloadOnlineSubtitle(
        context: Context,
        http: OkHttpClient,
        storageRoot: String?,
        seriesTitle: String,
        sub: OnlineSubtitle,
        openSubtitlesApiKey: String = "",
    ): Result<SavedSubtitleResult> {
        // OpenSubtitles v1 : le lien n'est demandé qu'ici (quota protégé).
        val url = if (sub.fileId != null || sub.downloadUrl.startsWith("osv1://")) {
            runCatching {
                dev.endlesssea.app.ui.player.OnlineSubtitles
                    .resolveDownloadUrl(sub, openSubtitlesApiKey)
            }.getOrElse { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                return Result.failure(e)
            }
        } else {
            sub.downloadUrl
        }
        return downloadRawSubtitle(
            context = context,
            http = http,
            storageRoot = storageRoot,
            seriesTitle = seriesTitle,
            url = url,
            baseName = sub.name,
            lang = sub.lang,
            formatHint = sub.format,
            headers = mapOf("User-Agent" to "EndlessSea/2.0"),
            season = sub.season,
            episode = sub.episode,
            langCode = sub.langCode,
        )
    }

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
        season: Int? = null,
        episode: Int? = null,
        langCode: String = "",
    ): Result<SavedSubtitleResult> = withContext(Dispatchers.IO) {
        val result = runCatching {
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

            val decoded = decodeSubtitleBytes(
                rawBytes = rawBytes,
                season = season,
                episode = episode,
                langCode = langCode,
                formatHint = formatHint,
                url = cleanUrl,
            )
            val decodedText = decoded.text
            val ext = decoded.extension
            val safeSeries = DownloadStorage.sanitize(seriesTitle.ifBlank { "Sous-titres" })
            val fileName = buildFileName(baseName, lang, ext)

            val cacheDir = File(context.cacheDir, "subs").apply { mkdirs() }
            val cacheFile = File(cacheDir, "dl_${System.nanoTime()}_${DownloadStorage.sanitize(fileName)}")
            writeAtomically(cacheFile, decodedText)

            val stageFile = File(cacheDir, "pub_${System.nanoTime()}_${DownloadStorage.sanitize(fileName)}")
            writeAtomically(stageFile, decodedText)

            val publicUri = DownloadStorage.publishSidecar(
                context = context,
                rootUri = storageRoot,
                relativeDirs = listOf(DownloadStorage.DOWNLOADS_DIR, "Sous-titres", safeSeries),
                fileName = fileName,
                source = stageFile,
            ) ?: Uri.fromFile(cacheFile).toString()
            stageFile.delete()

            SavedSubtitleResult(
                publicUri = publicUri,
                cacheUri = Uri.fromFile(cacheFile).toString(),
                fileName = fileName,
            )
        }
        // runCatching avale aussi l'annulation : la relancer, sinon un
        // téléchargement annulé affiche « impossible » et continue d'écrire.
        (result.exceptionOrNull() as? kotlinx.coroutines.CancellationException)?.let { throw it }
        result
    }

    internal fun decodeAndValidateSubtitleText(rawBytes: ByteArray): String =
        decodeSubtitleBytes(rawBytes).text

    /**
     * Décode un sous-titre téléchargé : ZIP (SubDL/SubSource/BetaSeries
     * servent des archives — avant, l'archive était enregistrée telle
     * quelle en.srt et le lecteur n'affichait rien), GZIP, encodage
     * non-UTF8. Bornes partout : taille totale, nombre d'entrées,
     * taille par entrée ; aucune extraction sur disque par nom d'entrée
     * (pas de traversée de chemin possible), le meilleur fichier de
     * l'archive est choisi en mémoire (épisode exact > langue > taille).
     */
    internal fun decodeSubtitleBytes(
        rawBytes: ByteArray,
        season: Int? = null,
        episode: Int? = null,
        langCode: String = "",
        formatHint: String = "",
        url: String = "",
        depth: Int = 0,
    ): DecodedSubtitle {
        require(rawBytes.isNotEmpty() && rawBytes.size <= MAX_SUBTITLE_BYTES) {
            "Fichier de sous-titre vide ou trop volumineux"
        }
        if (isRar(rawBytes)) {
            throw IllegalArgumentException(
                "Archive RAR non prise en charge : choisissez un autre résultat " +
                    "(SRT/ASS/ZIP).",
            )
        }
        if (isZip(rawBytes)) {
            require(depth < 2) { "Archive de sous-titres imbriquée trop profondément." }
            val entry = pickZipSubtitleEntry(rawBytes, season, episode, langCode)
                ?: throw IllegalArgumentException(
                    "Archive sans sous-titre reconnaissable (.srt/.ass/.vtt).",
                )
            val inner = decodeSubtitleBytes(
                rawBytes = entry.second,
                season = season,
                episode = episode,
                langCode = langCode,
                formatHint = entry.first.substringAfterLast('.', ""),
                url = entry.first,
                depth = depth + 1,
            )
            return inner
        }
        val buffered = BufferedInputStream(rawBytes.inputStream(), 8192)
        buffered.mark(4)
        val b0 = buffered.read()
        val b1 = buffered.read()
        buffered.reset()
        val isGzip = (b0 == 0x1F && b1 == 0x8B)
        val unzipped = if (isGzip) {
            GZIPInputStream(buffered).use { readBounded(it) }
                ?: throw IllegalArgumentException("Fichier de sous-titre trop volumineux")
        } else {
            // §max13d audit : même borne que le chemin gzip.
            readBounded(buffered)
                ?: throw IllegalArgumentException("Fichier de sous-titre trop volumineux")
        }
        val text = SubtitleEncodingDetector.decode(unzipped).text
        val probe = text.trimStart().take(96).lowercase(Locale.ROOT)
        require(!probe.startsWith("<!doctype html") && !probe.startsWith("<html")) {
            "Le serveur a renvoyé une page HTML au lieu d'un sous-titre"
        }
        require(text.isNotBlank()) { "Sous-titre vide après décodage" }
        val looksLikeSubtitle = text.contains("-->") ||
            text.contains("Dialogue:", ignoreCase = true) ||
            probe.startsWith("webvtt") ||
            probe.contains("[script info]") ||
            probe.startsWith("<tt") ||
            reTimecode.containsMatchIn(text.take(4096))
        require(looksLikeSubtitle) {
            "Le serveur n'a pas renvoyé un sous-titre reconnaissable"
        }
        return DecodedSubtitle(text, resolveExtension(formatHint, url, text))
    }

    internal fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

    internal fun isRar(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x52.toByte() && bytes[1] == 0x61.toByte() &&
            bytes[2] == 0x72.toByte() && bytes[3] == 0x21.toByte()

    /** Meilleure entrée sous-titre d'une archive, ou null. Borné. */
    internal fun pickZipSubtitleEntry(
        zipBytes: ByteArray,
        season: Int?,
        episode: Int?,
        langCode: String,
    ): Pair<String, ByteArray>? {
        val known = setOf("srt", "vtt", "ass", "ssa", "ttml")
        var best: Triple<String, ByteArray, Int>? = null
        var entriesSeen = 0
        var totalRead = 0L
        ZipInputStream(zipBytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entriesSeen++
                if (entriesSeen > 200) {
                    throw IllegalArgumentException("Archive trop complexe (plus de 200 fichiers).")
                }
                val name = entry.name.replace('\\', '/')
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (entry.isDirectory || ext !in known ||
                    name.contains("__MACOSX") || name.substringAfterLast('/').startsWith(".")
                ) {
                    continue
                }
                if (entry.size > MAX_SUBTITLE_BYTES) continue
                val bytes = readBounded(zip)
                    ?: throw IllegalArgumentException(
                        "Archive de sous-titres trop volumineuse.",
                    )
                totalRead += bytes.size
                if (totalRead > MAX_SUBTITLE_BYTES) {
                    throw IllegalArgumentException("Archive de sous-titres trop volumineuse.")
                }
                if (bytes.isEmpty()) continue
                var score = 0
                val lower = name.lowercase(Locale.ROOT)
                if (season != null && episode != null) {
                    val tag = "s%02de%02d".format(Locale.ROOT, season, episode)
                    val tagAlt = "s${season}e${episode}"
                    if (lower.contains(tag) || lower.contains(tagAlt)) score += 100
                    else if (reSeasonEpisode.containsMatchIn(lower)) score -= 100
                } else if (episode != null) {
                    if (Regex("""(?i)\bep?0*$episode\b""").containsMatchIn(name)) score += 100
                }
                if (langCode.isNotBlank()) {
                    val tokens = lower.split(reLatinTokens).toSet()
                    if (langCode in tokens || legacyLangToken(langCode) in tokens) score += 30
                }
                if (lower.contains("forced")) score -= 10
                // Taille plausible préférée (ni tronqué, ni énorme).
                if (bytes.size in 2_000..2_000_000) score += 5
                val currentBest = best
                if (currentBest == null || score > currentBest.third) {
                    best = Triple(name, bytes, score)
                }
            }
        }
        return best?.let { it.first to it.second }
    }

    private fun legacyLangToken(langCode: String): String = when (langCode) {
        "fr" -> "fre"
        "en" -> "eng"
        "ja" -> "jpn"
        "es" -> "spa"
        "de" -> "ger"
        "it" -> "ita"
        "pt" -> "por"
        else -> langCode
    }

    private fun writeAtomically(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    internal fun resolveExtension(formatHint: String, url: String, decodedText: String): String {
        val known = setOf("srt", "vtt", "ass", "ssa", "ttml")
        // Le contenu tranche d'abord : un indice « srt » sur un fichier
        // WebVTT donnait une extension fausse et un mime faux au lecteur.
        val head = decodedText.trimStart().take(512)
        when {
            head.startsWith("WEBVTT", ignoreCase = true) -> return "vtt"
            head.contains("[Script Info]", ignoreCase = true) -> return "ass"
            head.startsWith("<tt", ignoreCase = true) -> return "ttml"
        }
        val hint = formatHint.trim().lowercase(Locale.ROOT).removePrefix(".")
        if (hint in known) return hint
        val fromUrl = runCatching {
            URIPathExtension(url)
        }.getOrNull()
        if (fromUrl != null && fromUrl in known) return fromUrl
        return "srt"
    }

    internal fun buildFileName(baseName: String, lang: String, ext: String): String {
        // Ne retirer qu'une vraie extension : « Episode.01 » gardait
        // seulement « Episode », tous les épisodes se marchaient dessus.
        val knownExt = setOf("srt", "vtt", "ass", "ssa", "ttml", "mkv", "mp4", "webm", "avi", "mov", "ts")
        val withoutExt = if (baseName.substringAfterLast('.', "").lowercase(Locale.ROOT) in knownExt) {
            baseName.substringBeforeLast('.')
        } else {
            baseName
        }
        val cleanBase = DownloadStorage.sanitize(withoutExt.ifBlank { "sous_titre" }).take(80)
        val cleanLang = DownloadStorage.sanitize(lang).lowercase(Locale.ROOT).take(12)
        val langTokens = cleanBase.lowercase(Locale.ROOT).split(reLatinTokensNum)
        val suffix = if (cleanLang.isNotBlank() && cleanLang !in langTokens) {
            ".$cleanLang"
        } else ""
        return "$cleanBase$suffix.$ext"
    }

    internal const val MAX_SUBTITLE_BYTES = 16 * 1024 * 1024

    internal fun readBounded(input: java.io.InputStream): ByteArray? {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            if (buffer.size() + read > MAX_SUBTITLE_BYTES) return null
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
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
                val file = File(Uri.parse(url).path ?: url.removePrefix("file://"))
                if (!file.isFile || file.length() > MAX_SUBTITLE_BYTES) {
                    error("Sous-titre local illisible ou trop volumineux")
                }
                file.inputStream().use { readBounded(it) }
                    ?: error("Sous-titre local trop volumineux")
            }
            url.startsWith("content://", true) -> {
                context.contentResolver.openInputStream(Uri.parse(url))?.use { readBounded(it) }
                    ?: error("Sous-titre local illisible ou trop volumineux")
            }
            else -> {
                val reqBuilder = Request.Builder().url(url).header("Accept", "*/*")
                var hasUa = false
                headers.forEach { (k, v) ->
                    // Un en-tête invalide d'extension ne doit pas faire
                    // échouer tout le téléchargement du sous-titre.
                    val applied = runCatching { reqBuilder.header(k.trim(), v.trim()) }.isSuccess
                    if (applied && k.equals("User-Agent", true)) hasUa = true
                }
                if (!hasUa) reqBuilder.header("User-Agent", "EndlessSea/2.0")
                http.newCall(reqBuilder.build()).execute().use { res ->
                    if (!res.isSuccessful) {
                        error(
                            when (res.code) {
                                401, 403 -> "Accès refusé par le fournisseur (HTTP ${res.code}) : " +
                                    "clé API ou lien expiré."
                                404 -> "Sous-titre introuvable chez le fournisseur (HTTP 404)."
                                406, 429 -> "Quota du fournisseur atteint (HTTP ${res.code}) : " +
                                    "réessayez plus tard."
                                in 500..599 -> "Fournisseur en panne (HTTP ${res.code}) : " +
                                    "réessayez plus tard."
                                else -> "Téléchargement refusé (HTTP ${res.code})."
                            },
                        )
                    }
                    val body = res.body ?: return@use ByteArray(0)
                    if (body.contentLength() > MAX_SUBTITLE_BYTES) {
                        error("Fichier de sous-titre trop volumineux")
                    }
                    body.byteStream().use { readBounded(it) }
                        ?: error("Fichier de sous-titre trop volumineux")
                }
            }
        }
    }
}
