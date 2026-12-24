package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import org.junit.Test

/**
 * §corpus-J — motifs de flux du corpus réel, fixtures synthétiques :
 * streamType "MP4", qualité Q720, Referer/Origin, retour en chaîne JSON,
 * pack d'extracteurs sans descripteur.
 */
class CorpusJVideoLinksTest {

    @Test
    fun `flux du corpus normalises`() {
        val raw = """
            [
              {"url":"https://cdn.example.org/v720.mp4","streamType":"MP4",
               "quality":"Q720","server":"Exemple 720p",
               "headers":{"Referer":"https://source.example.org/watch/1",
                          "Origin":"https://source.example.org"},
               "subtitles":[],"audioLang":"VO"},
              {"url":"https://cdn.example.org/master.m3u8","streamType":"MP4",
               "quality":1080,"server":"Exemple",
               "headers":{"Referer":"https://source.example.org/"},
               "subtitles":[{"url":"https://cdn.example.org/fr.srt","lang":"fr"}]}
            ]
        """.trimIndent()
        val links = JsProviderEngine.parseVideoLinksJson(raw, "Exemple")
        assertThat(links).hasSize(2)
        assertThat(links[0].streamType).isEqualTo(StreamType.DIRECT_FILE)
        assertThat(links[0].quality).isEqualTo(Quality.Q720)
        assertThat(links[0].headers["Referer"])
            .isEqualTo("https://source.example.org/watch/1")
        assertThat(links[1].streamType).isEqualTo(StreamType.HLS)
        assertThat(links[1].quality).isEqualTo(Quality.Q1080)
        // Format déduit de l'URL, pas VTT forcé.
        assertThat(links[1].subtitles.single().format).isEqualTo(SubtitleFormat.SRT)
    }

    @Test
    fun `retour en chaine JSON accepte - motif resolveExtractor du corpus`() {
        val inner = """[{"url":"https://cdn.example.org/v.mp4","streamType":"MP4","quality":"Q480"}]"""
        val raw = org.json.JSONObject.quote(inner)
        val links = JsProviderEngine.parseVideoLinksJson(raw, "Pack")
        assertThat(links).hasSize(1)
        assertThat(links.single().quality).isEqualTo(Quality.Q480)
        assertThat(links.single().server).isEqualTo("Pack")
    }

    @Test
    fun `bornes - schemes, doublons, en-tetes dangereux, plafond`() {
        val many = (1..300).joinToString(",") { i ->
            """{"url":"https://cdn.example.org/v$i.mp4","streamType":"MP4","quality":"Q360"}"""
        }
        val raw = """
            [
              {"url":"file:///etc/passwd","streamType":"MP4"},
              {"url":"javascript:alert(1)","streamType":"MP4"},
              {"url":"https://cdn.example.org/a.mp4","streamType":"MP4",
               "headers":{"Host":"evil.example.org","Referer":"https://x.example.org/\r\nInjected: 1",
                          "Cookie":"session=abc"}},
              {"url":"https://cdn.example.org/a.mp4","streamType":"MP4"},
              $many
            ]
        """.trimIndent()
        val links = JsProviderEngine.parseVideoLinksJson(raw, "Exemple")
        assertThat(links.size).isAtMost(JsProviderEngine.MAX_VIDEO_LINKS)
        assertThat(links.map { it.url }).doesNotContain("file:///etc/passwd")
        val a = links.first { it.url.endsWith("/a.mp4") }
        assertThat(a.headers).doesNotContainKey("Host")
        assertThat(a.headers).doesNotContainKey("Referer")
        // Le cookie légitime (session captcha) passe.
        assertThat(a.headers["Cookie"]).isEqualTo("session=abc")
        assertThat(links.map { it.url }.distinct()).hasSize(links.size)
    }

    @Test
    fun `pack sans descripteur devient extracteur generique basse priorite`() {
        val script = """
            // @manifest {"id":"org.example.pack","name":"Pack Exemple","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr"],"types":[],"permissions":["INTERNET","DOWNLOAD"]}
            async function resolveExtractor(url, referer) { return "[]"; }
            function settings() { return []; }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(script)!!
        val http = object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse =
                EsResponse(200, "", emptyMap(), request.url)

            override fun dumpCookies(host: String): Map<String, String> = emptyMap()
            override val userAgent: String = "test"
        }
        val engine = JsProviderEngine(script, manifest, http)
        val extractors = engine.extractors()
        assertThat(extractors).hasSize(1)
        assertThat(extractors.single().hosts).containsExactly("*")
        assertThat(extractors.single().priority).isLessThan(0)
        assertThat(extractors.single().matchesUrl("https://host.example.org/embed/1")).isTrue()
        // Cache : même instance au second appel.
        assertThat(engine.extractors().single()).isSameInstanceAs(extractors.single())
        engine.close()
    }

    @Test
    fun `source catalogue sans descripteur ne devient pas extracteur generique`() {
        val script = """
            // @manifest {"id":"org.example.source","name":"Source","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr"],"types":["ANIME"],"permissions":["INTERNET"]}
            async function resolveExtractor(url, referer) { return "[]"; }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(script)!!
        val http = object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse =
                EsResponse(200, "", emptyMap(), request.url)

            override fun dumpCookies(host: String): Map<String, String> = emptyMap()
            override val userAgent: String = "test"
        }
        val engine = JsProviderEngine(script, manifest, http)
        assertThat(engine.extractors()).isEmpty()
        engine.close()
    }
}
