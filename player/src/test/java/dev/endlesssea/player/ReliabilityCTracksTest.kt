package dev.endlesssea.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.google.common.truth.Truth.assertThat
import java.nio.ByteBuffer
import org.junit.Test

/** Chantier C — pistes/sources : logique pure, aucun Android requis. */
class ReliabilityCTracksTest {

    @Test
    fun `cues without blank line separator are not swallowed`() {
        val cues = SubtitleCueParser.parse(
            """
            1
            00:00:01,000 --> 00:00:02,000
            Première
            2
            00:00:03,000 --> 00:00:04,000
            Deuxième
            """.trimIndent(),
        )
        assertThat(cues.map { it.text }).containsExactly("Première", "Deuxième").inOrder()
        assertThat(cues[1].startMs).isEqualTo(3_000L)
    }

    @Test
    fun `vtt note block and invalid cues are ignored, short fraction is scaled`() {
        val cues = SubtitleCueParser.parse(
            """
            WEBVTT

            NOTE commentaire
            00:00:09.000 --> 00:00:10.000 pas une réplique

            00:01.5 --> 00:03.25
            Bonjour

            00:05.000 --> 00:04.000
            Durée négative
            """.trimIndent(),
        )
        assertThat(cues).hasSize(1)
        assertThat(cues[0].startMs).isEqualTo(1_500L)
        assertThat(cues[0].endMs).isEqualTo(3_250L)
    }

    @Test
    fun `autosync bins ignore corrupt cues instead of piling them at the end`() {
        val bins = SubtitleAutoSync.activityBins(
            listOf(
                SubtitleCue(0L, 1_000L, "a"),
                SubtitleCue(999_999_999L, 1_000_000_000L, "corrompu"),
                SubtitleCue(5_000L, 4_000L, "inversé"),
            ),
        )
        assertThat(bins.size).isEqualTo(10)
        assertThat(bins.count { it }).isEqualTo(10)
    }

    @Test
    fun `text anchors must be unique on both sides`() {
        fun cue(start: Long, text: String) = SubtitleCue(start, start + 1_000L, text)
        val reference = listOf(
            cue(10_000L, "Alpha unique"), cue(20_000L, "Bravo unique"),
            cue(30_000L, "Charlie unique"), cue(40_000L, "Répété partout"),
        )
        val target = listOf(
            cue(12_000L, "Alpha unique"), cue(22_000L, "Bravo unique"),
            cue(32_000L, "Charlie unique"),
            cue(42_000L, "Répété partout"), cue(90_000L, "Répété partout"),
        )
        val anchors = SubtitleAutoSync.textAnchorShift(reference, target)
        assertThat(anchors).isNotNull()
        assertThat(anchors!!.first).isEqualTo(2_000L)
        assertThat(anchors.second).isEqualTo(3)
    }

    @Test
    fun `sidecar roles accept language-first audio and reject partial files`() {
        assertThat(sidecarRole("Film.mp4", "Film.fr.audio.m4a")).isEqualTo("audio")
        assertThat(sidecarRole("Film.mp4", "Film.audio.fr.m4a")).isEqualTo("audio")
        assertThat(sidecarRole("Film.mp4", "Film.srt")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.fr.srt.part")).isNull()
        assertThat(sidecarRole("Film.mp4", "Film2.fr.srt")).isNull()
    }

    @Test
    fun `legacy sidecars are recognised beside the video`() {
        // Tranche 15-D : les formats hérités sont des sidecars valides,
        // convertis en SRT à la lecture (LegacySubtitleFormats).
        assertThat(sidecarRole("Film.mp4", "Film.fr.sbv")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.fr.smi")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.sub")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.fr.mpl")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.fr.lrc")).isEqualTo("subtitle")
        assertThat(sidecarRole("Film.mp4", "Film.fr.txt")).isNull()
    }

    @Test
    fun `ass shift follows the declared format column order`() {
        val ass = """
            [Events]
            Format: Layer, Style, Start, End, Name, MarginL, MarginR, MarginV, Effect, Text, Extra
            Dialogue: 0,Default,0:00:01.00,0:00:02.00,,0,0,0,,Bonjour, avec virgule,x
        """.trimIndent()
        val shifted = SubtitleShift.shift(ass, 1_000L, SubtitleShiftFormat.ASS)
        assertThat(shifted).contains("0:00:02.00,0:00:03.00")
        assertThat(shifted).contains("Bonjour, avec virgule,x")
    }

    @Test
    fun `audio delay pending silence follows a format change`() {
        val processor = AudioDelayProcessor()
        processor.configure(AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.setDelayMs(100L) // 200 octets à 1 kHz mono 16 bits
        // Nouvelle piste à 2 kHz : les 100 ms restantes valent 400 octets.
        processor.configure(AudioProcessor.AudioFormat(2000, 1, C.ENCODING_PCM_16BIT))
        val input = ByteBuffer.allocate(64)
        processor.queueInput(input)
        assertThat(processor.output.remaining()).isEqualTo(400)
    }

    @Test
    fun `autoeq single filter does not boost every band and preamp is clamped`() {
        val profile = AutoEqProfile.parse(
            "Preamp: -40 dB\nFilter 1: ON PK Fc 1000 Hz Gain 6 dB Q 1.0",
        )
        assertThat(profile).isNotNull()
        assertThat(profile!!.preampDb).isEqualTo(-15f)
        assertThat(profile.bandsDb[0]).isEqualTo(0f) // 31 Hz intact
        assertThat(profile.bandsDb[5]).isEqualTo(6f) // 1 kHz
    }
}
