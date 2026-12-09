package dev.endlesssea.extensions.loader

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class JsProviderManifestTest {

    @Test
    fun parseManifest_extractsValidMetadataHeader() {
        val src = """
            // @manifest {"id":"demo.js","name":"Demo JS","version":1,"versionName":"1.0.0","apiVersion":1,"languages":["fr"],"types":["ANIME"]}
            function search(q, p) { return { items: [], hasNextPage: false }; }
        """.trimIndent()
        val manifest = JsProviderEngine.parseManifest(src)
        assertThat(manifest).isNotNull()
        assertThat(manifest!!.id).isEqualTo("demo.js")
        assertThat(manifest.name).isEqualTo("Demo JS")
    }
}
