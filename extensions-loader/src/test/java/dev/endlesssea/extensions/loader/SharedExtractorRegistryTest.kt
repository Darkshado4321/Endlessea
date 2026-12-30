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
import dev.endlesssea.extensions.api.model.MissingResourceRequest
import dev.endlesssea.extensions.api.model.MissingResourceResult
import dev.endlesssea.extensions.api.model.PagedResult
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.ResourceKind
import dev.endlesssea.extensions.api.model.SearchItem
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleFormat
import dev.endlesssea.extensions.api.model.SubtitleTrack
import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SharedExtractorRegistryTest {

    private fun stubExtension(
        id: String,
        extractors: List<ExtractorApi> = emptyList(),
        missingResult: MissingResourceResult? = null,
        nsfw: Boolean = false,
    ): EsExtension = object : EsExtension {
        override val info = ExtensionInfo(
            id = id,
            name = id.uppercase(),
            version = 1,
            apiVersion = 1,
            languages = listOf("fr"),
            types = setOf(MediaType.ANIME),
            permissions = emptySet(),
            nsfw = nsfw,
        )
        override suspend fun search(query: String, page: Int, filters: FilterSet) = PagedResult<SearchItem>(emptyList(), page, false)
        override suspend fun load(url: String) = MediaDetails(id = url, url = url, title = "Stub", type = MediaType.ANIME)
        override suspend fun loadLinks(data: LinkRequest) = emptyList<VideoLink>()
        override fun extractors() = extractors
        override suspend fun resolveMissingResources(request: MissingResourceRequest) = missingResult
    }

    @Test
    fun higherPriorityExtractorRunsFirstAcrossExtensionsAndCoalescesConcurrentCalls(): Unit = runBlocking {
        val calls = AtomicInteger()
        val lowPriority = object : ExtractorApi() {
            override val name = "LowHost"
            override val mainUrl = "https://embed.host.example"
            override val priority = 1
            override val requiresReferer = true
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit): List<VideoLink> {
                calls.incrementAndGet()
                return listOf(VideoLink("https://cdn.example/low.mp4", StreamType.DIRECT_FILE, Quality.Q480, "LowHost"))
            }
        }
        val highPriority = object : ExtractorApi() {
            override val name = "HighHost"
            override val mainUrl = "https://host.example"
            override val hosts = listOf("embed.host.example", "mirror.host.example")
            override val priority = 10
            override val requiresReferer = true
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit): List<VideoLink> {
                calls.incrementAndGet()
                delay(40)
                val sub = SubtitleTrack("https://cdn.example/fr.vtt", "fr", "Français", SubtitleFormat.VTT)
                subtitleCallback(sub)
                return listOf(VideoLink("https://cdn.example/1080.m3u8", StreamType.HLS, Quality.Q1080, "HighHost"))
            }
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = {
                listOf(
                    "ExtA" to stubExtension("ext.a", extractors = listOf(lowPriority)),
                    "ExtB" to stubExtension("ext.b", extractors = listOf(highPriority)),
                )
            },
        )

        val (first, second) = listOf(
            async { registry.resolveEmbed("https://www.embed.host.example/e/123", referer = "https://site.example") },
            async { registry.resolveEmbed("https://www.embed.host.example/e/123", referer = "https://site.example") },
        ).let { it[0].await() to it[1].await() }

        assertThat(calls.get()).isEqualTo(1)
        assertThat(first.single().url).isEqualTo("https://cdn.example/1080.m3u8")
        assertThat(first.single().subtitles.single().lang).isEqualTo("fr")
        assertThat(second).isEqualTo(first)
    }

    @Test
    fun expandFlowEmitsDirectImmediatelyAndExpandsEmbedViaSharedExtractor(): Unit = runBlocking {
        val extractor = object : ExtractorApi() {
            override val name = "StreamBox"
            override val mainUrl = "https://streambox.test"
            override val requiresReferer = false
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit) =
                listOf(VideoLink("https://cdn.streambox.test/master.m3u8", StreamType.HLS, Quality.Q720, "StreamBox"))
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("Helper" to stubExtension("helper", extractors = listOf(extractor))) },
        )

        val direct = VideoLink("https://direct.test/v.mp4", StreamType.DIRECT_FILE, Quality.Q1080, "Direct")
        val embed = VideoLink("https://streambox.test/e/99", StreamType.EMBED, Quality.UNKNOWN, "Embed")

        val expanded = registry.expandFlow(flowOf(direct, embed)).toList()
        assertThat(expanded.map { it.url }).containsExactly(
            "https://direct.test/v.mp4",
            "https://streambox.test/e/99",
            "https://cdn.streambox.test/master.m3u8",
        )
    }

    @Test
    fun missingResourcesExcludesSourceAndAggregatesSubtitlesTrailerAndMetadata(): Unit = runBlocking {
        val source = stubExtension("primary")
        val contributorA = stubExtension(
            "contrib.a",
            missingResult = MissingResourceResult(
                subtitles = listOf(SubtitleTrack("https://subs.a/fr.srt", "fr", format = SubtitleFormat.SRT)),
                trailerUrl = "https://youtu.be/abc123",
            ),
        )
        val contributorB = stubExtension(
            "contrib.b",
            missingResult = MissingResourceResult(
                synopsis = "Un synopsis complet",
                genres = listOf("Action", "Drame"),
            ),
        )
        val registry = SharedExtractorRegistry(
            extensionsProvider = {
                listOf("Primary" to source, "A" to contributorA, "B" to contributorB)
            },
        )

        val result = registry.resolveMissingResources(
            sourceExtId = "primary",
            request = MissingResourceRequest(
                title = "Anime Test",
                needed = setOf(ResourceKind.SUBTITLE, ResourceKind.TRAILER, ResourceKind.METADATA),
            ),
        )

        assertThat(result).isNotNull()
        assertThat(result!!.trailerUrl).isEqualTo("https://youtu.be/abc123")
        assertThat(result.synopsis).isEqualTo("Un synopsis complet")
        assertThat(result.subtitles.map { it.url }).containsExactly("https://subs.a/fr.srt")
        assertThat(result.genres).containsExactly("Action", "Drame")
    }

    @Test
    fun declarativeJsonExtensionRegistersSharedExtractors(): Unit = runBlocking {
        val fakeHttp = object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse = EsResponse(
                code = 200,
                body = """<html><video src="https://media.jsonhost.test/720p.mp4"></video></html>""",
                headers = emptyMap(),
                finalUrl = request.url,
            )
            override fun dumpCookies(host: String): Map<String, String> = emptyMap()
            override val userAgent: String = "EndlessSeaTest"
        }
        val json = """
            {
              "manifest": { "id": "json.pack", "name": "JsonPack", "version": 1, "types": ["ANIME"] },
              "extractors": [
                { "name": "JsonHost", "host": "https://jsonhost.test", "direct": "video", "priority": 5 }
              ]
            }
        """.trimIndent()
        val ext = JsonProviderEngine(fakeHttp).fromJson(json)
        val registry = SharedExtractorRegistry(extensionsProvider = { listOf("JsonPack" to ext) })

        val resolved = registry.resolveEmbed("https://jsonhost.test/embed/42")
        assertThat(resolved).hasSize(1)
        assertThat(resolved.single().url).isEqualTo("https://media.jsonhost.test/720p.mp4")
    }

    @Test
    fun nsfwExtensionNeverContributesServersOrExtractorsToNonNsfwSource(): Unit = runBlocking {
        val sfwSource = stubExtension("sfw.source", nsfw = false)
        val nsfwExtractor = object : ExtractorApi() {
            override val name = "NsfwHost"
            override val mainUrl = "https://sharedhost.test"
            override val priority = 99
            override val requiresReferer = false
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit) =
                listOf(VideoLink("https://nsfw.cdn.test/video.mp4", StreamType.DIRECT_FILE, Quality.Q1080, "NsfwServer"))
        }
        val nsfwContrib = stubExtension(
            id = "nsfw.source",
            nsfw = true,
            extractors = listOf(nsfwExtractor),
            missingResult = MissingResourceResult(
                links = listOf(VideoLink("https://nsfw.cdn.test/fallback.mp4", StreamType.DIRECT_FILE, Quality.Q1080, "NsfwSourceServer")),
                subtitles = listOf(SubtitleTrack("https://nsfw.cdn.test/sub.vtt", "fr", format = SubtitleFormat.VTT)),
            ),
        )
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("SFW" to sfwSource, "NSFW" to nsfwContrib) },
        )

        val missing = registry.resolveMissingResources(
            sourceExtId = "sfw.source",
            request = MissingResourceRequest(
                title = "Anime Famille",
                needed = setOf(ResourceKind.STREAM, ResourceKind.SUBTITLE),
            ),
            allowNsfw = true,
        )
        assertThat(missing).isNull()

        val sfwResolved = registry.resolveEmbed("https://sharedhost.test/e/1", allowNsfw = false)
        assertThat(sfwResolved).isEmpty()

        val nsfwResolved = registry.resolveEmbed("https://sharedhost.test/e/1", allowNsfw = true)
        assertThat(nsfwResolved.single().server).isEqualTo("NsfwServer")
    }

    // --- Filet universel : lecture d'un hebergeur inconnu -------------------

    @Test
    fun unknownHostFallsBackToLastResortResolver(): Unit = runBlocking {
        val sniffed = AtomicInteger()
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a")) },
        )
        registry.lastResortResolver = { url, referer ->
            sniffed.incrementAndGet()
            assertThat(url).isEqualTo("https://hebergeur-jamais-vu.example/e/42")
            assertThat(referer).isEqualTo("https://source.example")
            listOf(VideoLink("https://cdn.example/master.m3u8", StreamType.HLS, Quality.Q1080, "Détection automatique"))
        }

        val links = registry.resolveEmbed(
            "https://hebergeur-jamais-vu.example/e/42",
            referer = "https://source.example",
        )

        assertThat(sniffed.get()).isEqualTo(1)
        assertThat(links.single().url).isEqualTo("https://cdn.example/master.m3u8")
        assertThat(links.single().streamType).isEqualTo(StreamType.HLS)
    }

    @Test
    fun lastResortAlsoRunsWhenMatchingExtractorReturnsNothing(): Unit = runBlocking {
        val silentExtractor = object : ExtractorApi() {
            override val name = "CasseHost"
            override val mainUrl = "https://casse.example"
            override val requiresReferer = false
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit) =
                emptyList<VideoLink>()
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a", extractors = listOf(silentExtractor))) },
        )
        registry.lastResortResolver = { _, _ ->
            listOf(VideoLink("https://cdn.example/rattrape.mp4", StreamType.DIRECT_FILE, Quality.Q720, "Détection automatique"))
        }

        val links = registry.resolveEmbed("https://casse.example/e/7")

        assertThat(links.single().url).isEqualTo("https://cdn.example/rattrape.mp4")
    }

    @Test
    fun namedExtractorWinsAndLastResortIsNotCalled(): Unit = runBlocking {
        val lastResortCalls = AtomicInteger()
        val good = object : ExtractorApi() {
            override val name = "BonHost"
            override val mainUrl = "https://bon.example"
            override val requiresReferer = false
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit) =
                listOf(VideoLink("https://cdn.example/direct.m3u8", StreamType.HLS, Quality.Q1080, "BonHost"))
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a", extractors = listOf(good))) },
        )
        registry.lastResortResolver = { _, _ ->
            lastResortCalls.incrementAndGet()
            emptyList()
        }

        val links = registry.resolveEmbed("https://bon.example/e/1")

        assertThat(links.single().url).isEqualTo("https://cdn.example/direct.m3u8")
        assertThat(lastResortCalls.get()).isEqualTo(0)
    }

    @Test
    fun lastResortFailureDegradesToEmptyInsteadOfCrashing(): Unit = runBlocking {
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a")) },
        )
        registry.lastResortResolver = { _, _ -> error("WebView indisponible") }

        val links = registry.resolveEmbed("https://inconnu.example/e/9")

        assertThat(links).isEmpty()
    }

    @Test
    fun unknownHostUsageCountsPerHostAndRanksMostFrequentFirst(): Unit = runBlocking {
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a")) },
        )
        registry.lastResortResolver = { url, _ ->
            if (url.contains("muet")) emptyList()
            else listOf(VideoLink("https://cdn.example/x.m3u8", StreamType.HLS, Quality.Q1080, "Détection automatique"))
        }

        registry.resolveEmbed("https://www.frequent.example/e/1")
        registry.resolveEmbed("https://frequent.example/e/2")
        registry.resolveEmbed("https://rare.example/e/3")
        registry.resolveEmbed("https://muet.example/e/4")

        val usage = registry.unknownHostUsage.value
        assertThat(usage.first().host).isEqualTo("frequent.example")
        assertThat(usage.first().attempts).isEqualTo(2L)
        assertThat(usage.first().successes).isEqualTo(2L)

        val muet = usage.single { it.host == "muet.example" }
        assertThat(muet.attempts).isEqualTo(1L)
        assertThat(muet.successes).isEqualTo(0L)
    }

    @Test
    fun unknownHostUsageStaysEmptyWhenNamedExtractorHandlesTheUrl(): Unit = runBlocking {
        val good = object : ExtractorApi() {
            override val name = "BonHost"
            override val mainUrl = "https://connu.example"
            override val requiresReferer = false
            override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleTrack) -> Unit, callback: (VideoLink) -> Unit) =
                listOf(VideoLink("https://cdn.example/ok.m3u8", StreamType.HLS, Quality.Q1080, "BonHost"))
        }
        val registry = SharedExtractorRegistry(
            extensionsProvider = { listOf("ExtA" to stubExtension("ext.a", extractors = listOf(good))) },
        )
        registry.lastResortResolver = { _, _ -> emptyList() }

        registry.resolveEmbed("https://connu.example/e/1")

        assertThat(registry.unknownHostUsage.value).isEmpty()
    }
}
