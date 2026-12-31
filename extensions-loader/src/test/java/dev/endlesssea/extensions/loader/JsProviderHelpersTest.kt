package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.extensions.api.EsRequest
import dev.endlesssea.extensions.api.EsResponse
import dev.endlesssea.extensions.api.ExtensionHttpClient
import dev.endlesssea.extensions.api.model.MediaType
import dev.endlesssea.extensions.api.model.Quality
import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.VideoLink
import dev.endlesssea.extensions.api.permission.ExtensionPermission
import kotlinx.coroutines.runBlocking
import org.junit.Assume
import org.junit.Test
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class JsProviderHelpersTest {

    private val dummyHttp = object : ExtensionHttpClient {
        override suspend fun execute(request: EsRequest): EsResponse =
            EsResponse(200, "<html></html>", emptyMap(), request.url)

        override fun dumpCookies(host: String): Map<String, String> = emptyMap()
        override val userAgent: String = "EndlessSeaTest"
    }

    @Test
    fun parseManifest_supportsBlockAndLineCommentsAndRejectsMissing() {
        val blockSrc = """
            /* @manifest {
              "id": "js.block",
              "name": "Block Source",
              "version": 4,
              "versionName": "4.1.0",
              "apiVersion": 1,
              "languages": ["fr", "en"],
              "types": ["ANIME", "SERIES"],
              "permissions": ["NETWORK", "EXTRACTORS"],
              "nsfw": false
            } */
            function categories() { return []; }
        """.trimIndent()

        val manifest = JsProviderEngine.parseManifest(blockSrc)
        assertThat(manifest).isNotNull()
        assertThat(manifest!!.id).isEqualTo("js.block")
        assertThat(manifest.version).isEqualTo(4)
        assertThat(manifest.languages).containsExactly("fr", "en").inOrder()

        assertThat(JsProviderEngine.parseManifest("function search() { return {}; }")).isNull()
    }

    @Test
    fun extractorsAndInfo_exposeDescriptorsWithoutNativeExecution() {
        val script = """
            // @manifest {"id":"js.sample","name":"JS Sample","version":2,"versionName":"2.0","apiVersion":1,"languages":["fr"],"types":["MOVIE"],"permissions":["INTERNET"]}
            // @extractors [{"name":"HostOne","mainUrl":"https://host1.example","hosts":["mirror1.example","host1.example"],"priority":7,"requiresReferer":true}]
            async function categories() { return []; }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(script)!!
        val engine = JsProviderEngine(script, manifest, dummyHttp)

        assertThat(engine.info.types).containsExactly(MediaType.MOVIE)
        assertThat(engine.info.permissions).containsExactly(ExtensionPermission.INTERNET)

        val extractors = engine.extractors()
        assertThat(extractors).hasSize(1)
        val ex = extractors.single()
        assertThat(ex.name).isEqualTo("HostOne")
        assertThat(ex.mainUrl).isEqualTo("https://host1.example")
        assertThat(ex.hosts).containsExactly("mirror1.example", "host1.example").inOrder()
        assertThat(ex.priority).isEqualTo(7)
        assertThat(ex.requiresReferer).isTrue()
    }

    @Test
    fun jsonToJsConverter_generatesJsWithDomAndSharedExtractorCalls() {
        val jsonRules = """
            {
              "manifest": {
                "id": "json.migrated",
                "name": "Json Migrated",
                "version": 1,
                "baseUrl": "https://source.example",
                "languages": ["fr"],
                "types": ["ANIME"]
              },
              "categories": [
                { "key": "popular", "title": "Populaires", "url": "https://source.example/popular?p={page}" }
              ],
              "mainPage": {
                "url": "https://source.example/popular?p={page}",
                "items": "div.card",
                "title": "a.title",
                "itemUrl": "a.title@href",
                "poster": "img@src"
              },
              "extractors": [
                {
                  "name": "EmbedHost",
                  "host": "https://embedhost.example",
                  "direct": "video",
                  "priority": 3
                }
              ]
            }
        """.trimIndent()

        assertThat(JsonToJsConverter.canConvert(jsonRules)).isTrue()
        val js = JsonToJsConverter.convertRulesToJs(jsonRules)
        val parsedManifest = JsProviderEngine.parseManifest(js)
        assertThat(parsedManifest).isNotNull()
        assertThat(parsedManifest!!.id).isEqualTo("json.migrated")
        assertThat(js).contains("// @extractors")
        assertThat(js).contains("dom(")
    }

    @Test
    fun quickJsToolbox_domCryptoAndExtractorBridge_runsWhenNativeRuntimeAvailable() = runBlocking {
        val key = "0123456789abcdef"
        val iv = "fedcba9876543210"
        val plain = "https://cdn.example/stream.m3u8"

        val cbcCipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), IvParameterSpec(iv.toByteArray()))
        }
        val cbcB64 = Base64.getEncoder().encodeToString(cbcCipher.doFinal(plain.toByteArray()))

        val gcmIv = "1234567890ab"
        val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.toByteArray(), "AES"), GCMParameterSpec(128, gcmIv.toByteArray()))
        }
        val gcmB64 = Base64.getEncoder().encodeToString(gcmCipher.doFinal(plain.toByteArray()))

        val script = """
            // @manifest {"id":"js.toolbox","name":"Toolbox","version":1,"versionName":"1.0","apiVersion":1,"languages":["fr"],"types":["ANIME"]}
            async function loadLinks(reqJson) {
              const d = dom('<div class="wrap"><a class="ep" href="/v/99">Ep 99</a></div>', 'https://site.example');
              const first = d.first('a.ep');
              const cbcOut = crypto.aesCbcDecrypt('$cbcB64', '$key', '$iv');
              const gcmOut = crypto.aesGcmDecrypt('$gcmB64', '$key', '$gcmIv', 128);
              const md5Hex = crypto.md5('hello');
              const bridged = await extractors.resolve(first.href, 'https://site.example');
              return [
                { url: cbcOut, server: 'CBC', streamType: 'HLS', quality: 'Q1080' },
                { url: gcmOut, server: md5Hex, streamType: 'HLS', quality: 'Q720' },
                ...bridged
              ];
            }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(script)!!
        val engine = JsProviderEngine(
            scriptSource = script,
            manifest = manifest,
            http = dummyHttp,
            sharedExtractorResolver = { url, _ ->
                listOf(VideoLink("$url/master.m3u8", StreamType.HLS, Quality.Q1080, "SharedHost"))
            },
            sharedExtractorHosts = { listOf("site.example") },
        )

        val links = try {
            engine.loadLinks(
                dev.endlesssea.extensions.api.model.LinkRequest(
                    episode = dev.endlesssea.extensions.api.model.Episode(
                        id = "ep99",
                        number = 99f,
                        data = "ep99",
                    ),
                    mediaId = "m1",
                ),
            )
        } catch (err: LinkageError) {
            // Selon le runner, l'absence du binaire QuickJS remonte directement
            // ou après l'échec de l'initialiseur statique de la bibliothèque.
            Assume.assumeNoException("Native QuickJS runtime absent on JVM test host", err)
            emptyList()
        } finally {
            engine.close()
        }

        assertThat(links).hasSize(3)
        assertThat(links[0].url).isEqualTo(plain)
        assertThat(links[1].server).isEqualTo("5d41402abc4b2a76b9719d911017c592")
        assertThat(links[2].url).isEqualTo("https://site.example/v/99/master.m3u8")
    }

    @Test
    fun quickJsRuntime_exposesUrlUtf8TimersAndHeadWhenNativeRuntimeAvailable() = runBlocking {
        val requests = mutableListOf<EsRequest>()
        val http = object : ExtensionHttpClient {
            override suspend fun execute(request: EsRequest): EsResponse {
                requests += request
                return EsResponse(204, "", mapOf("x-runtime" to "ok"), request.url)
            }
            override fun dumpCookies(host: String): Map<String, String> = emptyMap()
            override val userAgent: String = "EndlessSeaTest"
        }
        val script = """
            // @manifest {"id":"js.runtime","name":"Runtime","version":1,"versionName":"1.0","apiVersion":1,"languages":["fr"],"types":["MOVIE"]}
            async function loadLinks() {
              const target = new URL('/watch?q=episode+1', 'https://video.example/base/');
              const bytes = new TextEncoder().encode('été');
              const roundTrip = new TextDecoder().decode(bytes);
              await new Promise((resolve) => setTimeout(resolve, 5));
              const head = JSON.parse(await http.head(target.href));
              return [{
                url: target.origin + target.pathname + '.m3u8',
                server: target.hostname + '|' + target.searchParams.get('q') + '|' + roundTrip + '|' + head.code,
                streamType: 'HLS',
                quality: 'Q720'
              }];
            }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(script)!!
        val engine = JsProviderEngine(script, manifest, http)
        val links = try {
            engine.loadLinks(
                dev.endlesssea.extensions.api.model.LinkRequest(
                    episode = dev.endlesssea.extensions.api.model.Episode(id = "ep", number = 1f, data = "ep"),
                    mediaId = "m",
                ),
            )
        } catch (err: LinkageError) {
            // Selon le runner, l'absence du binaire QuickJS remonte directement
            // ou après l'échec de l'initialiseur statique de la bibliothèque.
            Assume.assumeNoException("Native QuickJS runtime absent on JVM test host", err)
            emptyList()
        } finally {
            engine.close()
        }

        assertThat(links).hasSize(1)
        assertThat(links.single().url).isEqualTo("https://video.example/watch.m3u8")
        assertThat(links.single().server).isEqualTo("video.example|episode 1|été|204")
        assertThat(requests.single().method).isEqualTo(EsRequest.Method.HEAD)
    }

    @Test
    fun parsedHtmlCache_parsesLargePageOnlyOnceAcrossThirtyQueries() {
        val cache = ParsedHtmlCache(maxEntries = 4)
        val largeHtml = buildString {
            append("<html><body><h1>Titre Principal</h1><ul>")
            repeat(500) { idx -> append("<li data-idx=\"$idx\"><a href=\"/ep/$idx\">Episode $idx</a></li>") }
            append("</ul></body></html>")
        }

        val handle = cache.registerHandle(largeHtml, "https://source.example")
        repeat(30) { idx ->
            val doc = cache.parse(largeHtml, "https://source.example")
            assertThat(doc.select("a").size).isEqualTo(500)
            val viaBlankBase = cache.parse(largeHtml, "")
            assertThat(viaBlankBase.selectFirst("h1")?.text()).isEqualTo("Titre Principal")
            val byHandle = cache.getByHandle(handle)
            assertThat(byHandle?.select("li[data-idx=${idx * 10}]")?.isNotEmpty()).isTrue()
        }

        assertThat(cache.parseCount).isEqualTo(1L)
    }

    @Test
    fun jsCryptoBridge_supportsHexKeysAndLogsInvalidCiphertext() {
        val logged = mutableListOf<String>()
        val bridge = JsCryptoBridge("ext.crypto") { _, _, msg, _ -> logged += msg }

        val keyBytes = "0123456789abcdef".toByteArray()
        val ivBytes = "fedcba9876543210".toByteArray()
        val hexKey = "hex:" + keyBytes.joinToString("") { "%02x".format(it) }
        val hexIv = "hex:" + ivBytes.joinToString("") { "%02x".format(it) }

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        }
        val b64 = Base64.getEncoder().encodeToString(cipher.doFinal("secret-stream".toByteArray()))

        assertThat(bridge.decryptAesCbc(b64, hexKey, hexIv)).isEqualTo("secret-stream")
        assertThat(bridge.decryptAesCbc("not-valid-cipher", hexKey, hexIv)).isEmpty()
        assertThat(logged).contains("Échec déchiffrement AES-CBC")
    }

    @Test
    fun jsCryptoBridge_generatesAndUsesP256KeyPair() {
        val bridge = JsCryptoBridge("ext.crypto")
        val pair = bridge.generateP256KeyPair()
        val privateKey = Regex(""""privateKey":"([^"]+)""").find(pair)!!.groupValues[1]
        val publicKey = Regex(""""publicKey":"([^"]+)""").find(pair)!!.groupValues[1]
        val payload = "nonce-123"
        val signature = bridge.ecdsaSignP256(privateKey, payload, "der")

        val verifier = Signature.getInstance("SHA256withECDSA").apply {
            initVerify(
                KeyFactory.getInstance("EC").generatePublic(
                    X509EncodedKeySpec(Base64.getUrlDecoder().decode(publicKey)),
                ),
            )
            update(payload.toByteArray())
        }

        assertThat(verifier.verify(Base64.getUrlDecoder().decode(signature))).isTrue()
        assertThat(bridge.ecdsaPublicKeyP256(privateKey)).isEqualTo(publicKey)
    }

    @Test
    fun jsCryptoBridge_encryptsAesCbcAndEncodesBase64Url() {
        val bridge = JsCryptoBridge("ext.crypto")
        val key = "0123456789abcdef"
        val iv = "fedcba9876543210"
        val encrypted = bridge.encryptAesCbc("secret-stream", key, iv)

        assertThat(bridge.decryptAesCbc(encrypted, key, iv)).isEqualTo("secret-stream")
        assertThat(bridge.encodeBase64Url("a/b+c")).doesNotContain("=")
    }
}
