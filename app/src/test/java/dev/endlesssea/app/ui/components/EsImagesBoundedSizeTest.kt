package dev.endlesssea.app

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** ES-166 : tailles d'image demandées bornées. */
class EsImagesBoundedSizeTest {

    @Test
    fun `request follows display size times density`() {
        assertThat(EsImages.boundedRequestSize(120f, 180f, density = 3f))
            .isEqualTo(360 to 540)
        assertThat(EsImages.boundedRequestSize(120f, 180f, density = 1f))
            .isEqualTo(120 to 180)
    }

    @Test
    fun `huge display never requests full resolution`() {
        val (w, h) = EsImages.boundedRequestSize(4000f, 4000f, density = 4f)
        assertThat(w).isAtMost(EsImages.MAX_REQUEST_PX)
        assertThat(h).isAtMost(EsImages.MAX_REQUEST_PX)
    }

    @Test
    fun `invalid inputs fall back to safe bounds`() {
        val (w, h) = EsImages.boundedRequestSize(Float.NaN, -10f, density = Float.NaN)
        assertThat(w).isAtLeast(EsImages.MIN_REQUEST_PX)
        assertThat(h).isAtLeast(EsImages.MIN_REQUEST_PX)
        val (w2, h2) = EsImages.boundedRequestSize(0f, 0f, density = 100f)
        assertThat(w2).isAtLeast(EsImages.MIN_REQUEST_PX)
        assertThat(h2).isAtMost(EsImages.MAX_REQUEST_PX)
    }

    @Test
    fun `protocol relative and spaced poster urls are normalised`() {
        assertThat(EsImages.safeImageUrl("//cdn.example/poster.jpg"))
            .isEqualTo("https://cdn.example/poster.jpg")
        assertThat(EsImages.safeImageUrl("https://cdn.example/my poster.jpg"))
            .isEqualTo("https://cdn.example/my%20poster.jpg")
        assertThat(EsImages.safeImageUrl("  https://cdn.example/a.jpg  "))
            .isEqualTo("https://cdn.example/a.jpg")
    }

    @Test
    fun `dangerous or malformed image urls are rejected`() {
        assertThat(EsImages.safeImageUrl("javascript:alert(1)")).isNull()
        assertThat(EsImages.safeImageUrl("data:image/png;base64,AAAA")).isNull()
        assertThat(EsImages.safeImageUrl("https://cdn.example/a\u0001b.jpg")).isNull()
        assertThat(EsImages.safeImageUrl(null)).isNull()
        assertThat(EsImages.safeImageUrl("content://media/external/images/1")).isNotNull()
    }
}
