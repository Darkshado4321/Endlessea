package dev.endlesssea.app.ui.details

import dev.endlesssea.extensions.api.model.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeSectionsTest {
    private fun episode(id: String, season: Int?, number: Int, title: String? = null) =
        Episode(id, number.toFloat(), season, title, data = id)

    @Test fun keepsASingleLanguageAsPlainSeasons() {
        val catalog = buildEpisodeCatalog(
            listOf(episode("a", 1, 1, "Épisode 1"), episode("b", 2, 1, "Épisode 1")),
        )
        assertEquals(emptyList<DubKind>(), catalog.languages)
        assertEquals(listOf(1, 2), catalog.seasons(null))
    }

    @Test fun splitsStackedVfAndVostfrSeasonsBackToThree() {
        val names = mapOf(
            1 to "Saison 1", 2 to "Saison 2", 3 to "Saison 3",
            4 to "Saison 4 VF", 5 to "Saison 5 VF", 6 to "Saison 6 VF",
        )
        val episodes = listOf(
            episode("s1", 1, 1, "Episode 1 VOSTFR"),
            episode("s2", 2, 1, "Episode 1 VOSTFR"),
            episode("s3", 3, 1, "Episode 1 VOSTFR"),
            episode("s4", 4, 1, "Episode 1"),
            episode("s5", 5, 1, "Episode 1"),
            episode("s6", 6, 1, "Episode 1"),
        )
        val catalog = buildEpisodeCatalog(episodes, names)
        assertEquals(listOf(DubKind.VOSTFR, DubKind.VF), catalog.languages)
        assertEquals(listOf(1, 2, 3), catalog.seasons("vostfr"))
        assertEquals(listOf(4, 5, 6), catalog.seasons("vf"))
        assertEquals(listOf("s1"), catalog.filter("vostfr", 1).map { it.id })
        assertEquals(listOf("s4"), catalog.filter("vf", 4).map { it.id })
    }

    @Test fun usesTheSeasonNameNumberWhenTheLanguageIsInTheName() {
        val catalog = buildEpisodeCatalog(
            listOf(episode("vf", 4, 2, "Episode 2"), episode("sub", 1, 2, "Episode 2")),
            mapOf(4 to "Saison 1 VF", 1 to "Saison 1 VOSTFR"),
        )
        assertEquals(1, catalog.slots.first { it.episode.id == "vf" }.displaySeason)
        assertEquals(1, catalog.slots.first { it.episode.id == "sub" }.displaySeason)
        assertEquals("VF · Saison 1", catalog.labelFor("vf"))
    }

    @Test fun detectsOtherSubtitleLanguagesWithoutConfusingVo() {
        assertEquals(DubKind.VOSTEN, detectDub("Saison 2 VOSTEN"))
        assertEquals(DubKind.VOSTDE, detectDub("[VOSTDE]"))
        assertEquals(DubKind.VFQ, detectDub("VFQ"))
        assertEquals(DubKind.VO, detectDub("VO raw"))
        assertNull(detectDub("Saison 2"))
        assertEquals(DubKind.VOSTFR, detectDub("vost-fr"))
    }

    @Test fun seasonComesFirstAndLanguageOrderFollowsTheExtension() {
        val catalog = buildEpisodeCatalog(
            listOf(
                episode("sub", 1, 1, "Episode 1 VOSTFR"),
                episode("dub", 1, 1, "Episode 1 VF"),
                episode("eng", 1, 1, "Episode 1 VOSTEN"),
                episode("plain", 2, 1, "Episode 1"),
            ),
            mapOf(1 to "Saison 1", 2 to "Saison 2"),
        )
        assertEquals(listOf(1, 2), catalog.seasons(null))
        assertEquals(listOf("vostfr", "vf", "vosten"), catalog.sectionChipsFor(1).map { it.first })
        assertEquals(emptyList<String>(), catalog.sectionChipsFor(2).map { it.first })
        assertEquals(listOf("plain"), catalog.filter(null, 2).map { it.id })
        assertEquals(emptyList<String>(), catalog.filter("vf", 2).map { it.id })
        assertEquals(listOf(1), catalog.seasons("vostfr"))
    }

    @Test fun onePieceUsesNarrativeArcsInsteadOfProviderSeasons() {
        val catalog = buildEpisodeCatalog(
            episodes = listOf(
                episode("east", 1, 31),
                episode("water7", 12, 229),
                episode("egghead", 22, 1086),
            ),
            mediaTitle = "One Piece",
        )
        assertEquals(true, catalog.usesNamedGroups)
        assertEquals("Arc Arlong Park", catalog.seasonDisplayLabel(5))
        assertEquals("Arc Water Seven", catalog.seasonDisplayLabel(15))
        assertEquals("Arc Egghead", catalog.seasonDisplayLabel(32))
        assertEquals(listOf("water7"), catalog.filter(null, 15).map { it.id })
    }

    @Test fun onePieceFollowsTheNamedSagasOfTheProvider() {
        val names = mapOf(
            11 to "Saga 11 Egghead",
            12 to "Saga 12 Elbaf",
            13 to "Films",
        )
        val catalog = buildEpisodeCatalog(
            episodes = listOf(
                episode("egg", 11, 1089),
                episode("elbaf", 12, 1156),
                episode("film", 13, 1),
            ),
            seasonNames = names,
            mediaTitle = "One Piece",
        )
        assertEquals(listOf(11, 12, 13), catalog.seasons(null))
        assertEquals("Saga 12 Elbaf", catalog.seasonDisplayLabel(12))
        assertEquals(listOf("elbaf"), catalog.filter(null, 12).map { it.id })
        assertEquals(1, catalog.seasonCount(12))
        // L'arc Elbaf ne doit plus etre avale par l'arc code en dur qui le suit.
        assertEquals(emptyList<String>(), catalog.filter(null, 32).map { it.id })
    }

    @Test fun onePieceFallbackTableReachesElbaf() {
        val catalog = buildEpisodeCatalog(
            episodes = listOf(episode("elbaf", 12, 1156)),
            mediaTitle = "One Piece",
        )
        assertEquals("Arc Elbaf", catalog.seasonDisplayLabel(33))
        assertEquals(listOf("elbaf"), catalog.filter(null, 33).map { it.id })
    }

    @Test fun progressLabelStaysOnOneLine() {
        assertEquals("Ép. 23/24", trackerProgressLabel(23, 24))
        assertEquals("Ép. 23", trackerProgressLabel(23, 0))
    }
}
