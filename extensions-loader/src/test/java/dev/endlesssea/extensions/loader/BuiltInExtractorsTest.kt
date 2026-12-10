package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.EsExtension
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.ExtractorApi
import dev.endlesssea.extensions.api.model.ExtensionInfo
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MediaDetails
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.runBlocking
import org.junit.Test

class BuiltInExtractorsTest {

    private fun fakeHttp(responder: (EsRequest) -> EsResponse): ExtensionHttpClient =
        object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse = responder(request)
            override fun dumpCookies(host: String): Map<String, String> = emptyMap()
            override val userAgent: String = "EndlessSeaUnitTest"
        }

    @Test
    fun jsPacker_unpacksObfuscatedScriptAndExtractsM3u8() {
        val packed = """
            eval(function(p,a,c,k,e,d){while(c--)if(k[c])p=p.replace(new RegExp('\\b'+c.toString(a)+'\\b','g'),k[c]);return p}('0({1:[{2:"3://4.5/6.7"}]});',8,8,'jwplayer|sources|file|https|cdn|example|master|m3u8'.split('|'),0,{}))
        """.trimIndent()
        val unpacked = BuiltInExtractors.JsPacker.unpackAll(packed)
        assertThat(unpacked).contains("""https://cdn.example/master.m3u8""")
    }

    @Test
    fun uqloadAndSibnetAndStreamtapeAndDo7go_resolveWithoutCompiledEsx(): Unit = runBlocking {
        val http = fakeHttp { req ->
            when {
                "uqload.net" in req.url -> EsResponse(
                    code = 200,
                    body = """<script>var player = new Clappr.Player({sources: ["https://s1.uqload.net/hls/abc.mp4"]});</script>""",
                    headers = emptyMap(),
                    finalUrl = req.url,
                )
                "do7go.com/e/" in req.url -> EsResponse(
                    code = 200,
                    body = """<script>${'$'}.get('/pass_md5/123-abc/tok99', function(data){ var s = data + makePlay() + "?token=tok99&expiry=1"; });</script>""",
                    headers = emptyMap(),
                    finalUrl = req.url,
                )
                "do7go.com/pass_md5/" in req.url -> EsResponse(
                    code = 200,
                    body = "https://cdn-dood.example/media/",
                    headers = emptyMap(),
                    finalUrl = req.url,
                )
                "sibnet.ru" in req.url -> EsResponse(
                    code = 200,
                    body = """<script>player.src([{src: "/v/deadbeef/12345.mp4", type: "video/mp4"}]);</script>""",
                    headers = emptyMap(),
                    finalUrl = req.url,
                )
                "streamtape.com" in req.url -> EsResponse(
                    code = 200,
                    body = """<script>document.getElementById('norobotlink').innerHTML = '//streamtape.com/get_' + ('xyzvideo?id=42').substring(3);</script>""",
                    headers = emptyMap(),
                    finalUrl = req.url,
                )
                else -> EsResponse(404, "", emptyMap(), req.url)
            }
        }

        val registry = SharedExtractorRegistry(
            extensionsProvider = { emptyList() },
            fallbackExtractorsProvider = {
                BuiltInExtractors.all(http).map { BuiltInExtractors.FALLBACK_OWNER_NAME to it }
            },
        )

        val uq = registry.resolveEmbed("https://uqload.net/embed-k3n4k32t3t9f.html", referer = "https://cpasmieux.is/")
        assertThat(uq.single().url).isEqualTo("https://s1.uqload.net/hls/abc.mp4")

        val dood = registry.resolveEmbed("https://do7go.com/e/31dgsjg84ty2", referer = "https://cpasmieux.is/")
        assertThat(dood.single().url).startsWith("https://cdn-dood.example/media/")
        assertThat(dood.single().url).contains("?token=tok99&expiry=")

        val sib = registry.resolveEmbed("https://video.sibnet.ru/shell.php?videoid=55555")
        assertThat(sib.single().url).isEqualTo("https://video.sibnet.ru/v/deadbeef/12345.mp4")

        val tape = registry.resolveEmbed("https://streamtape.com/e/abcd")
        assertThat(tape.single().url).isEqualTo("https://streamtape.com/get_video?id=42&stream=1")
    }

    @Test
    fun extensionExtractorOverridesBuiltInFallbackOnSameHost(): Unit = runBlocking {
        val http = fakeHttp { req ->
            EsResponse(
                200,
                """<video src="https://fallback.cdn.example/default.mp4"></video>""",
                emptyMap(),
                req.url,
            )
        }
        val customExtractor = object : ExtractorApi() {
            override val name = "CustomUqloadJs"
            override val mainUrl = "https://uqload.net"
            override val priority = 0
            override val requiresReferer = true
            override suspend fun getUrl(
                url: String,
                referer: String?,
                subtitleCallback: (SubtitleTrack) -> Unit,
                callback: (VideoLink) -> Unit,
            ) = listOf(VideoLink("https://override.cdn.example/1080.m3u8", StreamType.HLS, Quality.Q1080, "JsOverride"))
        }
        val fakeJsExt = object : EsExtension {
            override val info = ExtensionInfo(
                id = "js.extractors.patch",
                name = "JS Patch",
                version = 1,
                apiVersion = 1,
                languages = listOf("fr"),
                types = setOf(MediaType.ANIME),
                permissions = emptySet(),
            )
            override suspend fun search(query: String, page: Int, filters: FilterSet) = PagedResult<SearchItem>(emptyList(), page, false)
            override suspend fun load(url: String) = MediaDetails(url, url, "Patch", type = MediaType.ANIME)
            override suspend fun loadLinks(data: LinkRequest) = emptyList<VideoLink>()
            override fun extractors() = listOf(customExtractor)
        }

        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("JS Patch" to fakeJsExt) },
            fallbackExtractorsProvider = {
                BuiltInExtractors.all(http).map { BuiltInExtractors.FALLBACK_OWNER_NAME to it }
            },
        )

        val links = registry.resolveEmbed("https://uqload.net/embed-123.html")
        assertThat(links).hasSize(1)
        assertThat(links.single().url).isEqualTo("https://override.cdn.example/1080.m3u8")
        assertThat(links.single().server).isEqualTo("JsOverride")
    }
}
