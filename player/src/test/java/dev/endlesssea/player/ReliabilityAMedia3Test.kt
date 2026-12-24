package dev.endlesssea.player

import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.StreamType
import org.junit.Test

/** §fiabilite-A : logique pure du coeur Media3, sans appareil. */
class ReliabilityAMedia3Test {

    @Test fun headersInvalidesFiltresEtDedoublonnes() {
        val out = sanitizeStreamHeaders(
            mapOf(
                "Referer" to " https://example.test/ ",
                "referer" to "https://example.test/autre",
                "Cookie" to "a=1\r\nInjected: x",
                "Bad Name" to "x",
                "" to "x",
                "X-Empty" to "  ",
                "User-Agent" to "EndlessSea",
            ),
        )
        assertThat(out).containsExactly(
            "referer", "https://example.test/autre",
            "User-Agent", "EndlessSea",
        )
    }

    @Test fun mimeDeduitDuCheminMalgreTypeMalEtiquete() {
        assertThat(inferStreamMimeType("https://h/v.m3u8?tok=1", StreamType.DIRECT_FILE))
            .isEqualTo(MimeTypes.APPLICATION_M3U8)
        assertThat(inferStreamMimeType("https://h/v.mpd", StreamType.EMBED))
            .isEqualTo(MimeTypes.APPLICATION_MPD)
        assertThat(inferStreamMimeType("https://h/v.mkv", StreamType.DIRECT_FILE))
            .isEqualTo(MimeTypes.VIDEO_MATROSKA)
        assertThat(inferStreamMimeType("https://h/v.ts", StreamType.DIRECT_FILE))
            .isEqualTo(MimeTypes.VIDEO_MP2T)
        assertThat(inferStreamMimeType("https://h/stream?id=3", StreamType.HLS))
            .isEqualTo(MimeTypes.APPLICATION_M3U8)
        // Inconnu : rien de declare, Media3 renifle (pas de faux video/mp4).
        assertThat(inferStreamMimeType("https://h/stream?id=3", StreamType.DIRECT_FILE)).isNull()
    }

    @Test fun seekBorneAvantLaFin() {
        assertThat(clampSeekTargetMs(90_000L, 60_000L)).isEqualTo(59_750L)
        assertThat(clampSeekTargetMs(60_000L, 60_000L)).isEqualTo(59_750L)
        assertThat(clampSeekTargetMs(-5L, 60_000L)).isEqualTo(0L)
        assertThat(clampSeekTargetMs(90_000L, 0L)).isEqualTo(90_000L) // live/inconnu
        assertThat(clampSeekTargetMs(30_000L, 60_000L)).isEqualTo(30_000L)
    }

    @Test fun retryChargementBorneAvecBackoff() {
        assertThat(loadRetryDelayMs(1, null, false)).isEqualTo(600L)
        assertThat(loadRetryDelayMs(2, 503, false)).isEqualTo(1_500L)
        assertThat(loadRetryDelayMs(3, 429, false)).isEqualTo(3_500L)
        assertThat(loadRetryDelayMs(4, null, false)).isNull() // plafond
        assertThat(loadRetryDelayMs(1, 403, false)).isNull() // definitif : repli immediat
        assertThat(loadRetryDelayMs(1, 404, false)).isNull()
        assertThat(loadRetryDelayMs(1, null, true)).isNull() // parsing
    }

    @Test fun retryLecteurBorneEtSelectif() {
        val net = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        assertThat(playerRetryDelayMs(0, net, null)).isEqualTo(1_000L)
        assertThat(playerRetryDelayMs(1, net, null)).isEqualTo(3_000L)
        assertThat(playerRetryDelayMs(2, net, null)).isNull()
        assertThat(playerRetryDelayMs(0, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403)).isNull()
        assertThat(playerRetryDelayMs(0, PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED, null)).isNull()
        // Decodeur : un seul reessai (repli codec), puis erreur visible/repli.
        assertThat(playerRetryDelayMs(0, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, null))
            .isEqualTo(800L)
        assertThat(playerRetryDelayMs(1, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, null)).isNull()
        assertThat(playerRetryDelayMs(0, PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, null)).isNull()
    }

    @Test fun tamponBloqueDetecte() {
        assertThat(isBufferingStall(30_000L, 0L)).isTrue()
        assertThat(isBufferingStall(30_000L, 5_000L)).isFalse()
        assertThat(isBufferingStall(10_000L, 0L)).isFalse()
    }

    @Test fun cleCacheSepareLesEnTetesSansLesExposer() {
        val uri = "https://h/v.m3u8"
        val a = EsMediaCache.mediaCacheKey(uri, mapOf("Cookie" to "session=secret-a"))
        val b = EsMediaCache.mediaCacheKey(uri, mapOf("Cookie" to "session=secret-b"))
        assertThat(a).isNotEqualTo(b)
        assertThat(a).doesNotContain("secret")
        assertThat(EsMediaCache.mediaCacheKey(uri, emptyMap())).isEqualTo(uri)
        // Ordre/casse des noms indifferents.
        assertThat(
            EsMediaCache.mediaCacheKey(uri, mapOf("referer" to "x", "Cookie" to "y")),
        ).isEqualTo(
            EsMediaCache.mediaCacheKey(uri, mapOf("Cookie" to "y", "Referer" to "x")),
        )
    }

    @Test fun optionsMpvBornesEtLocale() {
        val config = PlayerRenderConfig(
            debandMode = DebandMode.GPU,
            debandIterations = 99,
            debandThreshold = -5,
            mpvSharpen = 0.5f,
            targetPeak = 999_999,
        )
        val backend = PlayerRenderPolicy.resolve(config, vulkanSupported = false)
        val options = HdrToysConfigGenerator.buildMpvOptions(config, backend).toMap()
        assertThat(options["deband-iterations"]).isEqualTo("8")
        assertThat(options["deband-threshold"]).isEqualTo("0")
        assertThat(options["sharpen"]).isEqualTo("0.50") // point, pas virgule locale
        assertThat(options["target-peak"]).isEqualTo("10000")
    }
}
