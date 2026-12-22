package dev.endlesssea.app.ui.details

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DetailsEpisodeCatalogEnricherTest {

    @Test
    fun `accepte les identifiants externes attendus`() {
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId(" 12345 ")).isEqualTo("12345")
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId("anime:foo_bar-7"))
            .isEqualTo("anime:foo_bar-7")
    }

    @Test
    fun `rejette un identifiant injectant une URL`() {
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId("12/season/1?api_key=secret")).isNull()
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId("https://example.org/1")).isNull()
    }

    @Test
    fun `rejette les identifiants vides ou trop longs`() {
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId(null)).isNull()
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId("   ")).isNull()
        assertThat(DetailsEpisodeCatalogEnricher.safeExternalId("a".repeat(41))).isNull()
    }
}
