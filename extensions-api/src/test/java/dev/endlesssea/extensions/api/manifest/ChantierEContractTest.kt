package dev.endlesssea.extensions.api.manifest

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.captcha.CaptchaChallenge
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.error.countsAsSourceFailure
import dev.endlesssea.extensions.api.error.isRetryable
import dev.endlesssea.extensions.api.error.sourceErrorKind
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.api.model.derive
import org.junit.Test

/** §chantier-E — contrat d'extensions natives, fixtures synthétiques. */
class ChantierEContractTest {

    @Test
    fun `qualites reelles - alias, fps, dimensions, debit refuse`() {
        assertThat(Quality.fromLabel("HD")).isEqualTo(Quality.Q720)
        assertThat(Quality.fromLabel("FHD")).isEqualTo(Quality.Q1080)
        assertThat(Quality.fromLabel("720p60")).isEqualTo(Quality.Q720)
        assertThat(Quality.fromLabel("1280x720")).isEqualTo(Quality.Q720)
        assertThat(Quality.fromLabel("1920x1080")).isEqualTo(Quality.Q1080)
        assertThat(Quality.fromLabel("2500kbps")).isEqualTo(Quality.UNKNOWN)
        assertThat(Quality.fromLabel("AUTO")).isEqualTo(Quality.UNKNOWN)
    }

    @Test
    fun `types de flux - MIME declares et alias`() {
        assertThat(
            StreamType.fromDeclaredOrInfer(
                "application/x-mpegURL", "https://cdn.example.org/play?id=1",
            ),
        ).isEqualTo(StreamType.HLS)
        assertThat(
            StreamType.fromDeclaredOrInfer(
                "video/mp4", "https://cdn.example.org/master.m3u8",
            ),
        ).isEqualTo(StreamType.HLS)
        assertThat(
            StreamType.fromDeclaredOrInfer(
                "application/dash+xml", "https://cdn.example.org/play",
            ),
        ).isEqualTo(StreamType.DASH)
    }

    @Test
    fun `derive preserve les metadonnees de flux`() {
        val link = VideoLink(
            "https://cdn.example.org/master.m3u8", StreamType.HLS,
            Quality.Q1080, "Serveur",
        ).also {
            it.mimeType = "application/x-mpegURL"
            it.bitrateKbps = 4500
            it.width = 1920
            it.height = 1080
            it.codec = "h264"
            it.expiresAtMs = 123_000L
        }
        val derived = link.derive(server = "Autre")
        assertThat(derived.server).isEqualTo("Autre")
        assertThat(derived.bitrateKbps).isEqualTo(4500)
        assertThat(derived.height).isEqualTo(1080)
        assertThat(derived.codec).isEqualTo("h264")
        assertThat(derived.expiresAtMs).isEqualTo(123_000L)
        assertThat(derived.effectiveMimeType()).isEqualTo("application/x-mpegURL")
    }

    @Test
    fun `classification des erreurs - captcha et 429 ne sont pas des pannes`() {
        val captcha = SourceException.CaptchaRequired("https://source.example.org/check")
        assertThat(captcha.message).doesNotContain("source.example.org")
        assertThat(captcha.sourceErrorKind().countsAsSourceFailure()).isFalse()
        assertThat(SourceException.RateLimited(60).sourceErrorKind().countsAsSourceFailure())
            .isFalse()
        assertThat(SourceException.NoResults.sourceErrorKind().countsAsSourceFailure()).isFalse()
        assertThat(
            SourceException.ParseError("x").sourceErrorKind().countsAsSourceFailure(),
        ).isTrue()
        assertThat(
            SourceException.NetworkError(java.io.IOException("dns"))
                .sourceErrorKind().isRetryable(),
        ).isTrue()
    }

    @Test
    fun `specificite extracteur - exact, sous-domaine, generique`() {
        fun extractor(hosts: List<String>) = object : ExtractorApi() {
            override val name = "X"
            override val mainUrl = "https://host.example"
            override val hosts = hosts
            override val requiresReferer = false
            override suspend fun getUrl(
                url: String,
                referer: String?,
                subtitleCallback: (SubtitleTrack) -> Unit,
                callback: (VideoLink) -> Unit,
            ): List<VideoLink> = emptyList()
        }
        assertThat(extractor(listOf("embed.host.example"))
            .matchSpecificity("https://www.embed.host.example/e/1")).isEqualTo(3)
        assertThat(extractor(listOf("host.example"))
            .matchSpecificity("https://embed.host.example/e/1")).isEqualTo(2)
        assertThat(extractor(listOf("*.host.example"))
            .matchSpecificity("https://embed.host.example/e/1")).isEqualTo(2)
        assertThat(extractor(listOf("*"))
            .matchSpecificity("https://ailleurs.example/e/1")).isEqualTo(1)
        assertThat(extractor(listOf("host.example"))
            .matchSpecificity("https://monhost.example/e/1")).isEqualTo(0)
    }

    @Test
    fun `defi captcha assaini`() {
        val challenge = CaptchaChallenge.sanitized(
            "https://www.source.example.org/check",
            mapOf(
                "Referer" to "https://source.example.org/",
                "Host" to "evil.example",
                "X-Test" to "a\r\nInjected: 1",
            ),
        )
        assertThat(challenge.host).isEqualTo("source.example.org")
        assertThat(challenge.headers.keys).containsExactly("Referer")
    }

    @Test
    fun `index - enveloppe defensive et champs nettoyes`() {
        val raw = """
            {
              "name": "Depot", "description": {"pas": "une chaine"},
              "url": "https://repo.example.org/index.json", "version": 3,
              "extensions": [{
                "id": "org.example.un", "name": "Exemple", "version": 1,
                "versionName": "0.1.0", "apiVersion": 1, "kind": "js",
                "apkUrl": "https://repo.example.org/un.js",
                "sha256": "${"A".repeat(64)}", "size": 70000,
                "languages": ["FR", "pas une langue"],
                "types": ["ANIME"],
                "permissions": ["INTERNET", "TELEMETRIE"],
                "iconUrl": "http://insecure.example/icon.png",
                "sourceUrl": "javascript:alert(1)",
                "nsfw": false
              }]
            }
        """.trimIndent()
        val result = ManifestParser.parseRepoIndexTolerant(raw)
        val entry = result.index.extensions.single()
        assertThat(entry.kind).isEqualTo("JS")
        assertThat(entry.sha256).isEqualTo("a".repeat(64))
        assertThat(entry.languages).containsExactly("fr")
        assertThat(entry.permissions).containsExactly("INTERNET")
        assertThat(entry.iconUrl).isNull()
        assertThat(entry.sourceUrl).isNull()
        assertThat(result.index.description).isEmpty()
    }

    @Test
    fun `index sans liste lisible est refuse visiblement`() {
        val raw = """{"name":"Depot","url":"https://repo.example.org/index.json","extensions":{}}"""
        val error = runCatching { ManifestParser.parseRepoIndexTolerant(raw) }
            .exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `manifeste - manga et permission inconnue refuses`() {
        val base = ExtensionManifest(
            id = "org.example.un", name = "Exemple", version = 1,
            versionName = "0.1.0", apiVersion = 1,
            types = listOf("ANIME"), permissions = listOf("INTERNET"),
        )
        assertThat(ManifestParser.validateManifest(base)).isNull()
        assertThat(
            ManifestParser.validateManifest(base.copy(types = listOf("MANGA"))),
        ).isNotNull()
        assertThat(
            ManifestParser.validateManifest(base.copy(permissions = listOf("ROOT"))),
        ).isNotNull()
        assertThat(
            ManifestParser.validateManifest(base.copy(version = 0)),
        ).isNotNull()
        // Pack d'extracteurs : types vides legitimes.
        assertThat(
            ManifestParser.validateManifest(base.copy(types = emptyList())),
        ).isNull()
    }
}
