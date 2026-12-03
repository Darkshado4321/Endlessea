package dev.endlesssea.core.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleEncodingDetectorTest {

    @Test
    fun decodesUtf8BomUtf16Windows1252AndShiftJisAccurately() {
        val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Épisode 1".toByteArray(Charsets.UTF_8)
        val rBom = SubtitleEncodingDetector.decode(utf8Bom)
        assertEquals("UTF-8-BOM", rBom.charsetName)
        assertEquals("Épisode 1", rBom.text)

        val cp1252 = "Café & crème — été".toByteArray(Charset.forName("windows-1252"))
        val rWin = SubtitleEncodingDetector.decode(cp1252)
        assertTrue(rWin.text.contains("Café"))
        assertTrue(rWin.text.contains("été"))

        val sjisBytes = "日本語字幕テスト".toByteArray(Charset.forName("Shift_JIS"))
        val rSjis = SubtitleEncodingDetector.decode(sjisBytes)
        assertTrue(rSjis.text.contains("日本語字幕テスト"))

        val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Anime".toByteArray(Charsets.UTF_16LE)
        val r16 = SubtitleEncodingDetector.decode(utf16Le)
        assertEquals("UTF-16LE", r16.charsetName)
        assertEquals("Anime", r16.text)
    }
}
