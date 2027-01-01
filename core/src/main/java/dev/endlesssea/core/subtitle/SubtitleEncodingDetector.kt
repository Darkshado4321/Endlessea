package dev.endlesssea.core.subtitle

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

data class DetectedSubtitleText(
    val text: String,
    val charsetName: String,
)

/**
 * Multi-encoding subtitle reader : detects BOMs, strict UTF-8, and falls back across
 * Shift_JIS (Japanese fansubs), GBK/Big5 (Chinese), Windows-1252, and ISO-8859-1
 * so non-UTF-8 external subtitles render without mojibake.
 */
object SubtitleEncodingDetector {

    private val CANDIDATES: List<String> = listOf(
        "UTF-8",
        "Shift_JIS",
        "GBK",
        "Big5",
        "windows-1252",
        "ISO-8859-1",
    )

    fun decode(bytes: ByteArray): DetectedSubtitleText {
        if (bytes.isEmpty()) return DetectedSubtitleText("", "UTF-8")

        // 1. BOM checks
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return DetectedSubtitleText(String(bytes, 3, bytes.size - 3, Charsets.UTF_8), "UTF-8-BOM")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return DetectedSubtitleText(String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE), "UTF-16LE")
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return DetectedSubtitleText(String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE), "UTF-16BE")
        }

        // 1bis. UTF-16 sans BOM (exports Windows fréquents) : les octets
        // nuls alternés sont un décodage UTF-8 « valide » plein de NUL,
        // donc aucun parseur ne reconnaissait ensuite les répliques.
        detectUtf16WithoutBom(bytes)?.let { return it }

        // 2. Strict decoding passes
        for (name in CANDIDATES) {
            val charset = runCatching { Charset.forName(name) }.getOrNull() ?: continue
            val decoded = tryStrictDecode(bytes, charset)
            if (decoded != null && !hasControlGarbage(decoded)) {
                return DetectedSubtitleText(decoded.trimStart('\uFEFF'), name)
            }
        }

        // 3. Heuristic fallback scoring readable characters (ASCII + French accents + CJK + punctuation)
        val best = CANDIDATES.mapNotNull { name ->
            val cs = runCatching { Charset.forName(name) }.getOrNull() ?: return@mapNotNull null
            val text = String(bytes, cs).trimStart('\uFEFF')
            Triple(name, text, readabilityScore(text))
        }.maxByOrNull { it.third }

        return if (best != null) {
            DetectedSubtitleText(best.second, best.first)
        } else {
            DetectedSubtitleText(String(bytes, Charsets.UTF_8).trimStart('\uFEFF'), "UTF-8")
        }
    }

    private fun detectUtf16WithoutBom(bytes: ByteArray): DetectedSubtitleText? {
        if (bytes.size < 8) return null
        val pairs = minOf(bytes.size / 2, 512)
        var leNulls = 0
        var beNulls = 0
        for (i in 0 until pairs) {
            if (bytes[i * 2] == 0.toByte() && bytes[i * 2 + 1] != 0.toByte()) beNulls++
            if (bytes[i * 2 + 1] == 0.toByte() && bytes[i * 2] != 0.toByte()) leNulls++
        }
        // Majoritairement ASCII (horodatages) : un côté est presque
        // toujours nul, l'autre presque jamais.
        return when {
            leNulls > pairs * 3 / 4 && beNulls == 0 ->
                DetectedSubtitleText(String(bytes, Charsets.UTF_16LE).trimStart('\uFEFF'), "UTF-16LE")
            beNulls > pairs * 3 / 4 && leNulls == 0 ->
                DetectedSubtitleText(String(bytes, Charsets.UTF_16BE).trimStart('\uFEFF'), "UTF-16BE")
            else -> null
        }
    }

    /** Un décodage strict mais plein de caractères de contrôle n'est pas le bon. */
    private fun hasControlGarbage(text: String): Boolean {
        val probe = text.take(4096)
        if (probe.isEmpty()) return false
        val controls = probe.count { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }
        return controls > probe.length / 20
    }

    private fun tryStrictDecode(bytes: ByteArray, charset: Charset): String? {
        return try {
            val decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    private fun readabilityScore(text: String): Int {
        var score = 0
        for (ch in text.take(4096)) {
            when {
                ch == '\uFFFD' -> score -= 25
                ch in ' '..'~' || ch == '\n' || ch == '\r' || ch == '\t' -> score += 2
                ch in '\u00C0'..'\u017F' -> score += 2 // Latin-1 / French / Spanish accents
                ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FFF' -> score += 2 // CJK
                ch.isISOControl() -> score -= 10
            }
        }
        return score
    }
}
