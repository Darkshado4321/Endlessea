package dev.endlesssea.extensions.api.manifest

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import org.junit.Test

/** §corpus-J — alias de flux/qualité du corpus réel, fixtures synthétiques. */
class CorpusJStreamQualityTest {

    @Test
    fun `MP4 hors contrat devient fichier direct, HLS et DASH priment`() {
        assertThat(
            StreamType.fromDeclaredOrInfer("MP4", "https://cdn.example.org/v.mp4?tok=1"),
        ).isEqualTo(StreamType.DIRECT_FILE)
        assertThat(
            StreamType.fromDeclaredOrInfer("MP4", "https://cdn.example.org/master.m3u8"),
        ).isEqualTo(StreamType.HLS)
        assertThat(
            StreamType.fromDeclaredOrInfer("MP4", "https://cdn.example.org/manifest.mpd"),
        ).isEqualTo(StreamType.DASH)
    }

    @Test
    fun `la query ne trompe pas l'inference`() {
        assertThat(
            StreamType.fromDeclaredOrInfer(null, "https://cdn.example.org/v.mp4?next=x.m3u8"),
        ).isEqualTo(StreamType.DIRECT_FILE)
        assertThat(
            StreamType.fromDeclaredOrInfer("EMBED", "https://host.example.org/embed/1"),
        ).isEqualTo(StreamType.EMBED)
        assertThat(
            StreamType.fromDeclaredOrInfer(null, "magnet:?xt=urn:btih:abc"),
        ).isEqualTo(StreamType.TORRENT)
    }

    @Test
    fun `qualites du corpus - Q720 et 720p oui, debit non`() {
        assertThat(Quality.fromLabel("Q720")).isEqualTo(Quality.Q720)
        assertThat(Quality.fromLabel("720p")).isEqualTo(Quality.Q720)
        assertThat(Quality.fromLabel("1080")).isEqualTo(Quality.Q1080)
        assertThat(Quality.fromLabel("4K")).isEqualTo(Quality.Q4K)
        // Expansion HLS du corpus : un débit n'est pas une hauteur.
        assertThat(Quality.fromLabel("2500kbps")).isEqualTo(Quality.UNKNOWN)
        assertThat(Quality.fromLabel("UNKNOWN")).isEqualTo(Quality.UNKNOWN)
        assertThat(Quality.fromLabel(null)).isEqualTo(Quality.UNKNOWN)
    }
}
