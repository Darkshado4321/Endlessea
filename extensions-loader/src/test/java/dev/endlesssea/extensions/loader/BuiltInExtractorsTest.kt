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
    fun animeSamaCurrentHostAliasesAreCovered() {
        val http = fakeHttp { req -> EsResponse(404, "", emptyMap(), req.url) }
        val all = BuiltInExtractors.all(http)
        fun extractor(name: String) = all.single { it.name == name }

        assertThat(extractor("Uqload").matchesUrl("https://uqload.vc/embed-123.html")).isTrue()
        listOf(
            "teresapoliticallearn.com", "megankiddifference.com", "derricknationtop.com",
            "jamespatterncamera.com", "shanelocaldog.com", "susanexpectcare.com",
            "claireguessthousand.com", "shannoncoldalready.com",
        ).forEach { host ->
            assertThat(extractor("Voe").matchesUrl("https://$host/e/123")).isTrue()
        }
        listOf("minochinos.com", "dingtezuni.com", "vidhigh-play.com").forEach { host ->
            assertThat(extractor("Smoothpre").matchesUrl("https://$host/e/123")).isTrue()
        }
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

    @Test
    fun allBuiltInExtractors_registerAndResolveMixdropStreamWishPixeldrain(): Unit = runBlocking {
        val http = fakeHttp { req ->
            when {
                "mixdrop.ag" in req.url -> EsResponse(
                    200,
                    """<script>MDCore.wurl="//s1.mixdrop.ag/v/movie.mp4?token=1";</script>""",
                    emptyMap(),
                    req.url,
                )
                "streamwish.to" in req.url -> EsResponse(
                    200,
                    """<script>sources:[{file:"https://cdn.wish.example/master.m3u8"}]</script>""",
                    emptyMap(),
                    req.url,
                )
                else -> EsResponse(404, "", emptyMap(), req.url)
            }
        }
        val all = BuiltInExtractors.all(http)
        assertThat(all).hasSize(41)

        val registry = SharedExtractorRegistry(
            extensionsProvider = { emptyList() },
            fallbackExtractorsProvider = {
                all.map { BuiltInExtractors.FALLBACK_OWNER_NAME to it }
            },
        )
        assertThat(registry.resolveEmbed("https://mixdrop.ag/f/xyz123").single().url)
            .isEqualTo("https://s1.mixdrop.ag/v/movie.mp4?token=1")
        assertThat(registry.resolveEmbed("https://streamwish.to/e/abc").single().url)
            .isEqualTo("https://cdn.wish.example/master.m3u8")
        assertThat(registry.resolveEmbed("https://pixeldrain.com/u/FileID99").single().url)
            .isEqualTo("https://pixeldrain.com/api/file/FileID99?download")
    }

    @Test
    fun extendedRegionalAndSocialHosts_resolveVkDailymotionRutubeMailRuMyVi(): Unit = runBlocking {
        val http = fakeHttp { req ->
            when {
                "vk.com/video_ext" in req.url -> EsResponse(
                    200,
                    """{"hls":"https:\/\/vkvd.example\/master.m3u8","url720":"https:\/\/vkvd.example\/720.mp4"}""",
                    emptyMap(),
                    req.url,
                )
                "dailymotion.com/player/metadata/video/" in req.url -> EsResponse(
                    200,
                    """{"qualities":{"auto":[{"type":"application/x-mpegURL","url":"https://dm.example/master.m3u8"}]}}""",
                    emptyMap(),
                    req.url,
                )
                "rutube.ru/api/play/options/" in req.url -> EsResponse(
                    200,
                    """{"video_balancer":{"m3u8":"https://rt.example/playlist.m3u8"}}""",
                    emptyMap(),
                    req.url,
                )
                "myvi.ru/embed" in req.url -> EsResponse(
                    200,
                    """<script>PlayerLoader.Create("?v=https%3A%2F%2Fmyvi-cdn.example%2Fvideo.mp4\u0026t=1");</script>""",
                    emptyMap(),
                    req.url,
                )
                "my.mail.ru/video" in req.url -> EsResponse(
                    200,
                    """<script>{"metadataUrl":"https:\/\/my.mail.ru\/meta\/42.json"}</script>""",
                    emptyMap(),
                    req.url,
                )
                "my.mail.ru/meta/42.json" in req.url -> EsResponse(
                    200,
                    """{"videos":[{"url":"https://mailcdn.example/720.mp4","key":"720p"}]}""",
                    emptyMap(),
                    req.url,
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

        val vkLinks = registry.resolveEmbed("https://vk.com/video_ext.php?oid=1&id=2")
        assertThat(vkLinks.map { it.url }).containsExactly(
            "https://vkvd.example/master.m3u8",
            "https://vkvd.example/720.mp4",
        )
        assertThat(registry.resolveEmbed("https://www.dailymotion.com/video/x8abcde").single().url)
            .isEqualTo("https://dm.example/master.m3u8")
        assertThat(registry.resolveEmbed("https://rutube.ru/play/embed/abc123").single().url)
            .isEqualTo("https://rt.example/playlist.m3u8")
        assertThat(registry.resolveEmbed("https://myvi.ru/embed/123").single().url)
            .isEqualTo("https://myvi-cdn.example/video.mp4")
        val mail = registry.resolveEmbed("https://my.mail.ru/video/embed/42").single()
        assertThat(mail.url).isEqualTo("https://mailcdn.example/720.mp4")
        assertThat(mail.quality).isEqualTo(Quality.Q720)
    }
    @Test
    fun newCommunityHosts_resolveVtbeStreamlareStreamhubGxplayerKrakenAndGofile(): Unit = runBlocking {
        val http = fakeHttp { req ->
            when {
                "api/video/stream/get" in req.url -> EsResponse(200, """{"result":{"original":{"file":"https://lare.cdn/master.m3u8","type":"hls"}}}""", emptyMap(), req.url)
                "vtbe.to" in req.url -> EsResponse(200, """<script>sources:[{file:"https://vtbe.cdn/video.m3u8"}]</script>""", emptyMap(), req.url)
                "streamhub.to" in req.url -> EsResponse(200, """<video src="https://hub.cdn/video.mp4"></video>""", emptyMap(), req.url)
                "streamembed.net" in req.url -> EsResponse(200, """<script>file:"https://gx.cdn/master.m3u8"</script>""", emptyMap(), req.url)
                "krakenfiles.com" in req.url -> EsResponse(200, """<source src="https://kraken.cdn/video.mp4">""", emptyMap(), req.url)
                "streamdav.com" in req.url -> EsResponse(200, """<script>file:"https://dav.cdn/master.m3u8"</script>""", emptyMap(), req.url)
                "vido.lol" in req.url -> EsResponse(200, """<video src="https://vido.cdn/video.mp4"></video>""", emptyMap(), req.url)
                "streamhide.to" in req.url -> EsResponse(200, """<script>sources:[{file:"https://hide.cdn/master.m3u8"}]</script>""", emptyMap(), req.url)
                "lpayer.embed4me.com" in req.url -> EsResponse(200, """<script>file:"https://embed4me.cdn/master.m3u8"</script>""", emptyMap(), req.url)
                req.url == "https://api.gofile.io/accounts" -> EsResponse(200, """{"data":{"token":"account-token"}}""", emptyMap(), req.url)
                "gofile.io/dist/js/config.js" in req.url -> EsResponse(200, "appdata.wt = 'web-token';", emptyMap(), req.url)
                "api.gofile.io/contents/Folder99" in req.url -> EsResponse(200, """{"data":{"children":{"a":{"type":"file","link":"https://gofile.cdn/movie.mp4"}}}}""", emptyMap(), req.url)
                else -> EsResponse(404, "", emptyMap(), req.url)
            }
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = { emptyList() },
            fallbackExtractorsProvider = { BuiltInExtractors.all(http).map { BuiltInExtractors.FALLBACK_OWNER_NAME to it } },
        )

        assertThat(registry.resolveEmbed("https://vtbe.to/e/abc").single().url).isEqualTo("https://vtbe.cdn/video.m3u8")
        assertThat(registry.resolveEmbed("https://streamlare.com/e/abc").single().url).isEqualTo("https://lare.cdn/master.m3u8")
        assertThat(registry.resolveEmbed("https://streamhub.to/e/abc").single().url).isEqualTo("https://hub.cdn/video.mp4")
        assertThat(registry.resolveEmbed("https://streamembed.net/e/abc").single().url).isEqualTo("https://gx.cdn/master.m3u8")
        assertThat(registry.resolveEmbed("https://krakenfiles.com/embed-video/abc").single().url).isEqualTo("https://kraken.cdn/video.mp4")
        assertThat(registry.resolveEmbed("https://gofile.io/d/Folder99").single().url).isEqualTo("https://gofile.cdn/movie.mp4")
        assertThat(registry.resolveEmbed("https://streamdav.com/e/abc").single().url).isEqualTo("https://dav.cdn/master.m3u8")
        assertThat(registry.resolveEmbed("https://pink.vido.lol/e/abc").single().url).isEqualTo("https://vido.cdn/video.mp4")
        assertThat(registry.resolveEmbed("https://streamhide.to/e/abc").single().url).isEqualTo("https://hide.cdn/master.m3u8")
        assertThat(registry.resolveEmbed("https://lpayer.embed4me.com/#abc").single().url).isEqualTo("https://embed4me.cdn/master.m3u8")
    }

}
