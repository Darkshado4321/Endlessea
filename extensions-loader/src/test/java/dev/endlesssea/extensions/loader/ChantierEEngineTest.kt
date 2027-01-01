package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.model.AudioLang
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import org.junit.Test

/** §chantier-E — gardes du moteur, disjoncteur, normalisation des flux JS. */
class ChantierEEngineTest {

    @Test
    fun `en-tetes assainis - CRLF, transport et doublons de casse`() {
        val clean = EngineGuards.sanitizeHeaders(
            mapOf(
                "Referer" to "https://source.example.org/",
                "referer" to "https://autre.example/",
                "Host" to "evil.example",
                "X-Bad" to "a\r\nInjected: 1",
                "Bad Name" to "x",
                "Cookie" to "session=abc",
            ),
        )
        assertThat(clean.keys).containsExactly("Referer", "Cookie")
        assertThat(clean["Referer"]).isEqualTo("https://source.example.org/")
    }

    @Test
    fun `retry-after secondes et date HTTP`() {
        assertThat(EngineGuards.retryAfterMs("2", 0L)).isEqualTo(2000L)
        val now = java.time.ZonedDateTime.parse(
            "Wed, 23 Dec 2026 12:00:00 GMT",
            java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME,
        ).toInstant().toEpochMilli()
        assertThat(
            EngineGuards.retryAfterMs("Wed, 23 Dec 2026 12:00:05 GMT", now),
        ).isEqualTo(5000L)
        assertThat(EngineGuards.retryAfterMs("nimporte", now)).isNull()
    }

    @Test
    fun `domaine et sous-domaines sur frontiere de point`() {
        assertThat(EngineGuards.hostWithinDomain("cdn.source.example", "source.example"))
            .isTrue()
        assertThat(EngineGuards.hostWithinDomain("monsource.example", "source.example"))
            .isFalse()
        assertThat(EngineGuards.isHttpUrl("javascript:alert(1)")).isFalse()
        assertThat(EngineGuards.isHttpUrl("https://cdn.example.org/v.mp4")).isTrue()
    }

    @Test
    fun `redaction des URL dans les journaux`() {
        val redacted = EngineGuards.redactUrls(
            "echec https://source.example.org/titre?token=secret puis suite",
        )
        assertThat(redacted).doesNotContain("source.example.org")
        assertThat(redacted).doesNotContain("secret")
    }

    @Test
    fun `disjoncteur - ouverture, sonde unique, reouverture`() {
        var now = 0L
        val breaker = CircuitBreaker(
            threshold = 3, baseCooldownMs = 1000L, clockMs = { now },
        )
        assertThat(breaker.record("a", false)).isFalse()
        assertThat(breaker.record("a", false)).isFalse()
        assertThat(breaker.record("a", false)).isTrue()
        assertThat(breaker.isOpen("a")).isTrue()
        now = 999L
        assertThat(breaker.isOpen("a")).isTrue()
        now = 1000L
        // Demi-ouverture : une seule sonde admise.
        assertThat(breaker.isOpen("a")).isFalse()
        assertThat(breaker.isOpen("a")).isTrue()
        // Echec de sonde : reouverture immediate, cooldown double.
        assertThat(breaker.record("a", false)).isTrue()
        assertThat(breaker.snapshot("a").openUntilMs).isEqualTo(3000L)
        now = 3000L
        assertThat(breaker.isOpen("a")).isFalse()
        assertThat(breaker.record("a", true)).isFalse()
        assertThat(breaker.snapshot("a").state)
            .isEqualTo(CircuitBreaker.State.CLOSED)
    }

    @Test
    fun `flux JS enrichis et variantes preservees`() {
        val raw = """
            [
              {"url":"https://cdn.example.org/v.mp4","server":"S1",
               "quality":"720p","streamType":"MP4","audioLang":"vf",
               "mimeType":"video/mp4","bitrateKbps":2500,"width":1280,
               "height":720,"codec":"h264","expiresAt":1893456000,
               "headers":{"Referer":"https://source.example.org/"},
               "subtitles":[{"url":"https://cdn.example.org/fr.srt",
                 "lang":"fr","format":"application/x-subrip","forced":true}]},
              {"url":"https://cdn.example.org/v.mp4","server":"S1",
               "quality":"720p","streamType":"MP4","audioLang":"vostfr",
               "headers":{"Referer":"https://autre.example/"}}
            ]
        """.trimIndent()
        val links = JsProviderEngine.parseVideoLinksJson(raw, "Fallback")
        // Meme URL, langues/en-tetes differents : deux variantes.
        assertThat(links).hasSize(2)
        val first = links.first()
        assertThat(first.audioLang).isEqualTo(AudioLang.VF)
        assertThat(first.mimeType).isEqualTo("video/mp4")
        assertThat(first.bitrateKbps).isEqualTo(2500)
        assertThat(first.height).isEqualTo(720)
        assertThat(first.expiresAtMs).isEqualTo(1893456000000L)
        assertThat(first.subtitles.single().isForced).isTrue()
        assertThat(links[1].audioLang).isEqualTo(AudioLang.VOSTFR)
    }

    @Test
    fun `cle de dedup distingue les en-tetes`() {
        val base = VideoLink(
            "https://cdn.example.org/v.mp4", StreamType.DIRECT_FILE,
            Quality.Q720, "S", headers = mapOf("Referer" to "https://a.example/"),
        )
        val other = VideoLink(
            "https://cdn.example.org/v.mp4", StreamType.DIRECT_FILE,
            Quality.Q720, "S", headers = mapOf("Referer" to "https://b.example/"),
        )
        assertThat(EngineGuards.linkDedupKey(base))
            .isNotEqualTo(EngineGuards.linkDedupKey(other))
        assertThat(EngineGuards.linkDedupKey(base))
            .isEqualTo(EngineGuards.linkDedupKey(base))
    }
}
