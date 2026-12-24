package dev.endlesssea.core.subtitle

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Chantier C — sidecars téléchargés et encodages. */
class ReliabilityCSubtitleCoreTest {

    @Test
    fun `sidecar json round trip keeps braces quotes and backslashes`() {
        val tracks = listOf(
            SidecarTrack(
                url = "content://video/1",
                lang = "fr",
                label = "Français {forcé} \"VF\" \\ chemin",
                format = "VTT",
            ),
        )
        assertThat(decodeSidecars(encodeSidecars(tracks))).containsExactlyElementsIn(tracks)
    }

    @Test
    fun `sidecar file name truncation keeps role and extension`() {
        val name = sidecarFileName("Film " + "x".repeat(200) + ".mp4", "fr", "vtt")
        assertThat(name.length).isAtMost(140)
        assertThat(name).endsWith(".fr.vtt")
    }

    @Test
    fun `utf16 without bom is detected instead of nul filled utf8`() {
        val text = "1\n00:00:01,000 --> 00:00:02,000\nBonjour le monde, ceci est un test\n"
        val decoded = SubtitleEncodingDetector.decode(text.toByteArray(Charsets.UTF_16LE))
        assertThat(decoded.charsetName).isEqualTo("UTF-16LE")
        assertThat(decoded.text).contains("Bonjour le monde")
        assertThat(decoded.text).doesNotContain("\u0000")
    }
}
