package dev.endlesssea.app.ui.extensions

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.extensions.SourceHealthStatus
import org.junit.Test

class ExtensionCatalogSearchTest {
    @Test
    fun `search ignores accents punctuation and word order`() {
        val score = extensionSearchScore(
            name = "Cinéma Français",
            description = "Films et séries en haute qualité",
            id = "fr.cinema",
            languages = listOf("fr", "vostfr"),
            query = "series francais",
        )
        assertThat(score).isNotNull()
    }

    @Test
    fun `search covers identifiers descriptions and languages`() {
        assertThat(extensionSearchScore("Source", "Catalogue principal", "org.demo.alpha", listOf("fr"), "alpha")).isNotNull()
        assertThat(extensionSearchScore("Source", "Catalogue principal", "org.demo.alpha", listOf("fr"), "principal fr")).isNotNull()
        assertThat(extensionSearchScore("Source", "Catalogue principal", "org.demo.alpha", listOf("fr"), "japonais")).isNull()
    }

    @Test
    fun `search preserves non latin names`() {
        assertThat(
            extensionSearchScore("アニメ世界", "日本語カタログ", "jp.demo", listOf("ja"), "アニメ"),
        ).isNotNull()
        assertThat(normalizeCatalogText("東京 リベンジャーズ")).isEqualTo("東京 リベンジャーズ")
    }

    @Test
    fun `exact and prefix names rank ahead of incidental descriptions`() {
        val exact = extensionSearchScore("Anime", "Catalogue", "a", emptyList(), "anime")!!
        val prefix = extensionSearchScore("Anime Monde", "Catalogue", "b", emptyList(), "anime")!!
        val description = extensionSearchScore("Monde", "Liste anime", "c", emptyList(), "anime")!!
        assertThat(exact).isGreaterThan(prefix)
        assertThat(prefix).isGreaterThan(description)
    }

    @Test
    fun `health sorting surfaces broken sources first`() {
        val ordered = listOf(
            SourceHealthStatus.HEALTHY,
            SourceHealthStatus.UNKNOWN,
            SourceHealthStatus.DOWN,
            SourceHealthStatus.DEGRADED,
        ).sortedBy(::healthRank)
        assertThat(ordered).containsExactly(
            SourceHealthStatus.DOWN,
            SourceHealthStatus.DEGRADED,
            SourceHealthStatus.UNKNOWN,
            SourceHealthStatus.HEALTHY,
        ).inOrder()
    }
}
