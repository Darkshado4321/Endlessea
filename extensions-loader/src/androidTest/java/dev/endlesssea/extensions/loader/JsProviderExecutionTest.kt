package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.model.FilterSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JsProviderExecutionTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun asyncSearch_awaitsHttpGetAndPersistsJsState() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"results":[{"title":"Frieren","url":"https://example.test/frieren"}]}"""),
        )
        val endpoint = server.url("/api/search").toString()
        val okHttp = OkHttpClient()
        val httpFacade = object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse {
                val built = Request.Builder().url(request.url).build()
                okHttp.newCall(built).execute().use { res ->
                    return EsResponse(
                        code = res.code,
                        body = res.body?.string().orEmpty(),
                        headers = res.headers.toMultimap().mapValues { it.value.joinToString(", ") },
                        finalUrl = res.request.url.toString(),
                    )
                }
            }

            override fun dumpCookies(host: String): Map<String, String> = emptyMap()

            override val userAgent: String = "test-agent"
        }
        val script = """
            // @manifest {"id":"test.js","name":"Test JS","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr"],"types":["ANIME"]}
            let callCount = 0;
            async function search(query, page) {
                callCount += 1;
                if (callCount === 1) {
                    const raw = await http.get("$endpoint?q=" + encodeURIComponent(query));
                    const parsed = JSON.parse(raw);
                    return { items: parsed.results, hasNextPage: false };
                }
                return { items: [{ title: "Cached #" + callCount, url: "https://example.test/cached" }], hasNextPage: false };
            }
        """.trimIndent()
        val manifest = requireNotNull(JsProviderEngine.parseManifest(script))
        val engine = JsProviderEngine(script, manifest, httpFacade)
        try {
            withContext(Dispatchers.Default.limitedParallelism(1)) {
                withTimeout(30_000L) {
                    val first = engine.search("frieren", 1, FilterSet())
                    assertThat(first.items).hasSize(1)
                    assertThat(first.items[0].title).isEqualTo("Frieren")

                    val second = engine.search("frieren", 2, FilterSet())
                    assertThat(second.items[0].title).isEqualTo("Cached #2")
                }
            }
        } finally {
            engine.close()
        }
    }
}
