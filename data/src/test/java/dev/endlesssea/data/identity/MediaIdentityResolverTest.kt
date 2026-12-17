package dev.endlesssea.data.identity

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaIdentityResolverTest {

    private val resolver = MediaIdentityResolver()

    @Test
    fun deduplicate_groupsSameAnimeAcrossMultipleExtensions() {
        val items = listOf(
            SourceMediaRef("ext_a", "1", "Frieren: Beyond Journey's End VOSTFR", "ANIME", 2023),
            SourceMediaRef("ext_b", "9", "Frieren Beyond Journey's End Saison 1", "ANIME", 2023),
            SourceMediaRef("ext_c", "42", "Frieren: Beyond Journey's End", "ANIME", 2023),
            SourceMediaRef("ext_a", "2", "Solo Leveling", "ANIME", 2024),
        )

        val groups = resolver.deduplicate(items)
        assertEquals(2, groups.size)
        assertEquals(3, groups[0].sources.size)
        assertEquals(1, groups[1].sources.size)
    }

    @Test
    fun deduplicate_matchesByExternalIdEvenWhenTitlesDiffer() {
        val items = listOf(
            SourceMediaRef("ext_a", "1", "Shingeki no Kyojin", "ANIME", 2013, externalId = "anilist:16498"),
            SourceMediaRef("ext_b", "2", "Attack on Titan", "ANIME", 2013, externalId = "anilist:16498"),
        )

        val groups = resolver.deduplicate(items)
        assertEquals(1, groups.size)
        assertEquals("anilist:16498", groups[0].canonicalKey)
    }
}
