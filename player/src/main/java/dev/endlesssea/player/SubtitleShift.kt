package dev.endlesssea.player

import dev.endlesssea.core.util.Formats

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * §sous-titres (conversation 1) — **décalage temporel** des pistes externes.
 *
 * Media3 1.5 ne sait pas décaler les cues d'une piste (aucun champ de temps
 * modifiable dans [androidx.media3.common.text.Cue]) : on réécrit donc le
 * fichier SRT/VTT avec des horodatages décalés, dans le cache, puis on
 * rattache ce fichier au lecteur. Fonctionne dans les deux sens (avancer ou
 * retarder les sous-titres) et se limite aux fichiers locaux (content://,
 * file://) — les pistes embarquées dans la vidéo restent intactes.
 */
internal enum class SubtitleShiftFormat(val extension: String) {
    SRT("srt"),
    VTT("vtt"),
    ASS("ass"),
    SSA("ssa"),
    LRC("lrc"),
    TTML("ttml"),
}

/**
 * §sous-titres (conversation 1) — **décalage temporel** des pistes externes.
 *
 * Media3 ne sait pas décaler les cues d'une piste à la volée pour tous les
 * formats externes : on réécrit donc le fichier (SRT, WebVTT, ASS/SSA, LRC ou
 * TTML) avec des horodatages décalés dans le cache, puis on rattache ce
 * fichier au lecteur. Fonctionne dans les deux sens et se limite aux fichiers
 * locaux (`content://`, `file://`).
 */
internal object SubtitleShift {

    /** Détecte le format à partir de l'URI et/ou d'un aperçu du contenu. */
    fun detectFormat(uri: String = "", content: String = ""): SubtitleShiftFormat {
        val cleanUri = uri.substringBefore('?').substringBefore('#').lowercase()
        when {
            cleanUri.endsWith(".vtt") -> return SubtitleShiftFormat.VTT
            cleanUri.endsWith(".ass") -> return SubtitleShiftFormat.ASS
            cleanUri.endsWith(".ssa") -> return SubtitleShiftFormat.SSA
            cleanUri.endsWith(".lrc") -> return SubtitleShiftFormat.LRC
            cleanUri.endsWith(".ttml") || cleanUri.endsWith(".dfxp") || cleanUri.endsWith(".xml") ->
                return SubtitleShiftFormat.TTML
            cleanUri.endsWith(".srt") -> return SubtitleShiftFormat.SRT
        }
        val probe = content.removePrefix("\uFEFF").trimStart()
        return when {
            probe.startsWith("WEBVTT", ignoreCase = true) -> SubtitleShiftFormat.VTT
            probe.contains("<tt", ignoreCase = true) -> SubtitleShiftFormat.TTML
            probe.contains("[Script Info]", ignoreCase = true) ||
                probe.contains("Dialogue:", ignoreCase = true) ->
                if (probe.contains("V4+ Styles", ignoreCase = true)) SubtitleShiftFormat.ASS
                else SubtitleShiftFormat.SSA
            LRC_LINE_PROBE.containsMatchIn(probe) -> SubtitleShiftFormat.LRC
            else -> SubtitleShiftFormat.SRT
        }
    }

    /** Un fichier de sous-titres légitime ne dépasse pas cette taille. */
    const val MAX_SUBTITLE_BYTES = 16 * 1024 * 1024

    private fun readBounded(input: java.io.InputStream): ByteArray? {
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

    /**
     * Lit un fichier local (content:// ou file://). Encodage choisi par
     * l'utilisatrice (tranche 14-N) ou détection automatique.
     */
    fun readText(
        context: Context,
        uri: String,
        encoding: SubtitleEncodingChoice = SubtitleEncodingChoice.AUTO,
    ): String? = runCatching {
        val u = Uri.parse(uri)
        // Lecture bornée : un fichier choisi par erreur (vidéo, archive)
        // ne doit pas être chargé entier en mémoire pour un décalage.
        val bytes = when (u.scheme) {
            "content" -> context.contentResolver.openInputStream(u)?.use { readBounded(it) }
            "file", null -> File(u.path ?: uri)
                .takeIf { it.isFile && it.length() in 1..MAX_SUBTITLE_BYTES.toLong() }
                ?.inputStream()?.use { readBounded(it) }
            else -> null
        } ?: return@runCatching null
        if (bytes.isEmpty()) return@runCatching null
        decodeSubtitleBytes(bytes, encoding).text
    }.getOrNull()

    /**
     * Écrit une copie décalée de [offsetMs] millisecondes dans le cache et
     * renvoie son URI (`file://…`) ; `null` si le fichier est illisible
     * (URL distante, format inconnu…).
     *
     * La clé de cache contient l'empreinte du CONTENU : avant, elle ne
     * tenait qu'à l'URI (et, pour content://, à rien d'autre), donc un
     * sidecar remplacé/corrigé à la même adresse resservait l'ancien texte
     * décalé. L'écriture est atomique (fichier temporaire + renommage) :
     * une écriture interrompue ne laisse plus un fichier tronqué mais non
     * vide, réutilisé tel quel à chaque lecture suivante.
     */
    fun shiftToCache(
        context: Context,
        uri: String,
        offsetMs: Long,
        speed: Float = 1f,
        encoding: SubtitleEncodingChoice = SubtitleEncodingChoice.AUTO,
    ): String? {
        val rawText = readText(context, uri, encoding) ?: return null
        // Tranche 15-D : SBV/SAMI/MicroDVD/MPL2/SubViewer/LRC sont
        // convertis en SRT (réparé) avant décalage ; avant, un .lrc
        // repartait tel quel avec un MIME SubRip, donc illisible.
        val legacy = LegacySubtitleFormats.convert(uri, rawText)
        val text = legacy?.srt ?: rawText
        val format = if (legacy != null) SubtitleShiftFormat.SRT else detectFormat(uri, text)
        val shifted = shift(text, offsetMs, format, speed)
        val dir = File(context.cacheDir, "subs").apply { mkdirs() }
        val digest = Formats.toHexLower(
            java.security.MessageDigest.getInstance("SHA-256")
                .digest((text + "|15d").toByteArray(Charsets.UTF_8)),
        ).take(16)
        val speedTag = (sanitizeSubtitleSpeed(speed) * 1000f).toInt()
        val out = File(dir, "shift_${offsetMs}_${speedTag}_$digest.${format.extension}")
        return runCatching {
            if (!out.isFile || out.length() == 0L) {
                val tmp = File(dir, out.name + ".tmp-" + System.nanoTime())
                try {
                    tmp.writeText(shifted)
                    if (!tmp.renameTo(out)) {
                        // Renommage refusé (cible créée entre-temps) : la
                        // copie en place reste préférable à un échec.
                        if (!out.isFile || out.length() == 0L) out.writeText(shifted)
                        tmp.delete()
                    }
                } catch (t: Throwable) {
                    tmp.delete()
                    throw t
                }
            }
            Uri.fromFile(out).toString()
        }.getOrNull()
    }

    /** Compatibilité directe SRT/WebVTT existante. */
    fun shift(text: String, offsetMs: Long, vtt: Boolean): String =
        shift(text, offsetMs, if (vtt) SubtitleShiftFormat.VTT else SubtitleShiftFormat.SRT)

    /**
     * Décale (et, tranche 14-N, met à la vitesse propre) tous les
     * horodatages d'un fichier SRT, WebVTT, ASS/SSA, LRC ou TTML.
     */
    fun shift(
        text: String,
        offsetMs: Long,
        format: SubtitleShiftFormat,
        speed: Float = 1f,
    ): String {
        val safeSpeed = sanitizeSubtitleSpeed(speed)
        if (offsetMs == 0L && safeSpeed == 1f) return text
        val map: (Long) -> Long = { transformSubtitleTimeMs(it, offsetMs, safeSpeed) }
        val normalized = text.removePrefix("\uFEFF").replace("\r\n", "\n")
        return when (format) {
            SubtitleShiftFormat.SRT, SubtitleShiftFormat.VTT -> shiftCueText(normalized, map)
            SubtitleShiftFormat.ASS, SubtitleShiftFormat.SSA -> shiftAss(normalized, map)
            SubtitleShiftFormat.LRC -> shiftLrc(normalized, map)
            SubtitleShiftFormat.TTML -> shiftTtml(normalized, map)
        }
    }

    private fun shiftCueText(text: String, map: (Long) -> Long): String =
        text.lineSequence().joinToString("\n") { line ->
            if (TIME_LINE.containsMatchIn(line)) shiftCueLine(line, map) else line
        }

    private val TIME_LINE = Regex(
        """(\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{3}\s*-->\s*(\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{3}""",
    )
    private val STAMP = Regex("""(\d{1,2}:)?\d{1,2}:\d{2}[.,]\d{3}""")

    private fun shiftCueLine(line: String, map: (Long) -> Long): String =
        STAMP.replace(line) { match ->
            val raw = match.value
            val ms = parse(raw) ?: return@replace raw
            format(map(ms), raw.contains(','), raw.split(":").size >= 3)
        }

    private fun parse(stamp: String): Long? = runCatching {
        val normalized = stamp.replace(',', '.')
        val parts = normalized.split(":").map { it.trim() }
        val secStr = parts.last()
        val (secWhole, milliStr) = secStr.split('.').let {
            it[0].toLong() to it.getOrElse(1) { "0" }.padEnd(3, '0').take(3).toLong()
        }
        val minutes = parts.getOrNull(parts.size - 2)?.toLong() ?: 0L
        val hours = parts.getOrNull(parts.size - 3)?.toLong() ?: 0L
        ((hours * 3600L + minutes * 60L + secWhole) * 1000L) + milliStr
    }.getOrNull()

    private fun format(ms: Long, comma: Boolean, withHours: Boolean): String {
        val clamped = ms.coerceAtLeast(0L)
        val h = clamped / 3_600_000L
        val m = (clamped % 3_600_000L) / 60_000L
        val s = (clamped % 60_000L) / 1000L
        val milli = clamped % 1000L
        val sep = if (comma) "," else "."
        return if (withHours || h > 0L) {
            "%02d:%02d:%02d%s%03d".format(h, m, s, sep, milli)
        } else {
            "%02d:%02d%s%03d".format(m, s, sep, milli)
        }
    }

    // ------------------------------------------------------------ ASS / SSA

    private val ASS_STAMP = Regex("""^\s*(\d{1,2}):(\d{2}):(\d{2})[.,](\d{2})\s*$""")

    private fun shiftAss(text: String, map: (Long) -> Long): String {
        var inEvents = false
        var startIdx = 1
        var endIdx = 2
        // Nombre de colonnes du Format déclaré : le texte (dernière
        // colonne) peut contenir des virgules, un découpage figé à 10
        // décalait les champs des formats à plus de 10 colonnes.
        var fieldCount = 10
        return text.lineSequence().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("[", ignoreCase = true) -> {
                    inEvents = trimmed.equals("[Events]", ignoreCase = true)
                    line
                }
                inEvents && trimmed.startsWith("Format:", ignoreCase = true) -> {
                    val cols = trimmed.substringAfter(':').split(',').map { it.trim().lowercase() }
                    cols.indexOf("start").takeIf { it >= 0 }?.let { startIdx = it }
                    cols.indexOf("end").takeIf { it >= 0 }?.let { endIdx = it }
                    if (cols.size >= 3) fieldCount = cols.size
                    line
                }
                trimmed.startsWith("Dialogue:", ignoreCase = true) ||
                    trimmed.startsWith("Comment:", ignoreCase = true) -> {
                    val colonPos = line.indexOf(':')
                    val prefix = line.substring(0, colonPos + 1)
                    val afterColon = line.substring(colonPos + 1)
                    val leadingSpace = afterColon.takeWhile { it == ' ' }
                    val fields = afterColon.trimStart().split(',', limit = fieldCount).toMutableList()
                    var changed = false
                    for (idx in listOf(startIdx, endIdx)) {
                        if (idx in fields.indices) {
                            val shifted = shiftAssStamp(fields[idx], map)
                            if (shifted != null) {
                                fields[idx] = shifted
                                changed = true
                            }
                        }
                    }
                    if (changed) prefix + leadingSpace + fields.joinToString(",") else line
                }
                else -> line
            }
        }
    }

    private fun shiftAssStamp(raw: String, map: (Long) -> Long): String? {
        val m = ASS_STAMP.matchEntire(raw) ?: return null
        val h = m.groupValues[1].toLongOrNull() ?: return null
        val min = m.groupValues[2].toLongOrNull() ?: return null
        val s = m.groupValues[3].toLongOrNull() ?: return null
        val cs = m.groupValues[4].toLongOrNull() ?: return null
        val totalMs = ((h * 3600L + min * 60L + s) * 1000L) + cs * 10L
        val clamped = map(totalMs)
        val outH = clamped / 3_600_000L
        val outM = (clamped % 3_600_000L) / 60_000L
        val outS = (clamped % 60_000L) / 1000L
        val outCs = (clamped % 1000L) / 10L
        return "%d:%02d:%02d.%02d".format(outH, outM, outS, outCs)
    }

    // ------------------------------------------------------------ LRC

    private val LRC_LINE_PROBE = Regex("""(?m)^\s*\[\d{1,3}:\d{2}(?:[.,:]\d{1,3})?]""")
    private val LRC_TAG = Regex("""\[(\d{1,3}):(\d{2})(?:([.,:])(\d{1,3}))?]""")

    private fun shiftLrc(text: String, map: (Long) -> Long): String =
        LRC_TAG.replace(text) { m ->
            val min = m.groupValues[1].toLongOrNull() ?: return@replace m.value
            val sec = m.groupValues[2].toLongOrNull() ?: return@replace m.value
            val sep = m.groupValues[3]
            val fracRaw = m.groupValues[4]
            val fracMs = when (fracRaw.length) {
                0 -> 0L
                1 -> fracRaw.toLong() * 100L
                2 -> fracRaw.toLong() * 10L
                else -> fracRaw.take(3).toLong()
            }
            val totalMs = (min * 60L + sec) * 1000L + fracMs
            val clamped = map(totalMs)
            val outMin = clamped / 60_000L
            val outSec = (clamped % 60_000L) / 1000L
            val outMilli = clamped % 1000L
            when (fracRaw.length) {
                0 -> "[%02d:%02d]".format(outMin, outSec)
                3 -> "[%02d:%02d%s%03d]".format(outMin, outSec, sep, outMilli)
                else -> "[%02d:%02d%s%02d]".format(outMin, outSec, sep, outMilli / 10L)
            }
        }

    // ------------------------------------------------------------ TTML

    private val TTML_ATTR = Regex("""\b(begin|end)\s*=\s*(["'])([^"']+)\2""")
    private val TTML_CLOCK = Regex("""^(\d{1,3}):(\d{2}):(\d{2})(?:[.,:](\d{1,3}))?$""")
    private val TTML_OFFSET = Regex("""^(\d+(?:\.\d+)?)\s*(ms|s|m|h)$""")

    private fun shiftTtml(text: String, map: (Long) -> Long): String =
        TTML_ATTR.replace(text) { m ->
            val attr = m.groupValues[1]
            val quote = m.groupValues[2]
            val rawVal = m.groupValues[3].trim()
            val shiftedVal = shiftTtmlTime(rawVal, map) ?: rawVal
            "$attr=$quote$shiftedVal$quote"
        }

    private fun shiftTtmlTime(raw: String, map: (Long) -> Long): String? {
        TTML_CLOCK.matchEntire(raw)?.let { m ->
            val h = m.groupValues[1].toLongOrNull() ?: return null
            val min = m.groupValues[2].toLongOrNull() ?: return null
            val sec = m.groupValues[3].toLongOrNull() ?: return null
            val fracStr = m.groupValues[4]
            val fracMs = if (fracStr.isEmpty()) 0L else fracStr.padEnd(3, '0').take(3).toLong()
            val totalMs = ((h * 3600L + min * 60L + sec) * 1000L) + fracMs
            val clamped = map(totalMs)
            val outH = clamped / 3_600_000L
            val outM = (clamped % 3_600_000L) / 60_000L
            val outS = (clamped % 60_000L) / 1000L
            val outMs = clamped % 1000L
            return "%02d:%02d:%02d.%03d".format(outH, outM, outS, outMs)
        }
        TTML_OFFSET.matchEntire(raw)?.let { m ->
            val value = m.groupValues[1].toDoubleOrNull() ?: return null
            val unit = m.groupValues[2]
            val multiplier = when (unit) {
                "ms" -> 1.0
                "s" -> 1_000.0
                "m" -> 60_000.0
                "h" -> 3_600_000.0
                else -> return null
            }
            val totalMs = kotlin.math.round(value * multiplier).toLong()
            val clamped = map(totalMs)
            return when (unit) {
                "ms" -> "${clamped}ms"
                "s" -> formatTtmlSeconds(clamped)
                else -> "%02d:%02d:%02d.%03d".format(
                    clamped / 3_600_000L,
                    (clamped % 3_600_000L) / 60_000L,
                    (clamped % 60_000L) / 1000L,
                    clamped % 1000L,
                )
            }
        }
        return null
    }

    private fun formatTtmlSeconds(ms: Long): String {
        val whole = ms / 1000L
        val rem = ms % 1000L
        return if (rem == 0L) "${whole}s" else "%d.%03ds".format(whole, rem).replace(Regex("""0+s$"""), "s")
    }
}
