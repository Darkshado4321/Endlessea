package dev.endlesssea.app.ui.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** §chantier-K : modes d'affichage des épisodes (idée ShonenX, code original). */
class ShonenXKEpisodeViewModeTest {

    @Test fun unknownModeFallsBackToHistoricalList() {
        assertEquals(
            DetailsVariant.EpisodeViewMode.LIST,
            DetailsVariant.episodeViewMode(null),
        )
        assertEquals(
            DetailsVariant.EpisodeViewMode.LIST,
            DetailsVariant.episodeViewMode("nimporte-quoi"),
        )
        assertEquals(
            DetailsVariant.EpisodeViewMode.GRID,
            DetailsVariant.episodeViewMode(" Grille "),
        )
        assertEquals(
            DetailsVariant.EpisodeViewMode.BOX,
            DetailsVariant.episodeViewMode("cases"),
        )
    }

    @Test fun tileModesAreGridBoxCoverOnly() {
        assertFalse(DetailsVariant.EpisodeViewMode.LIST.isTile)
        assertFalse(DetailsVariant.EpisodeViewMode.COMPACT.isTile)
        assertTrue(DetailsVariant.EpisodeViewMode.GRID.isTile)
        assertTrue(DetailsVariant.EpisodeViewMode.BOX.isTile)
        assertTrue(DetailsVariant.EpisodeViewMode.COVER.isTile)
    }

    @Test fun columnsGrowWithWidthAndStayBounded() {
        val grid = DetailsVariant.EpisodeViewMode.GRID
        assertEquals(2, DetailsVariant.episodeColumns(grid, 360f))
        assertEquals(3, DetailsVariant.episodeColumns(grid, 600f))
        assertEquals(4, DetailsVariant.episodeColumns(grid, 900f))
        assertEquals(5, DetailsVariant.episodeColumns(grid, 1400f))

        val box = DetailsVariant.EpisodeViewMode.BOX
        assertTrue(DetailsVariant.episodeColumns(box, 360f) in 4..14)
        assertEquals(14, DetailsVariant.episodeColumns(box, 4000f))
        assertEquals(4, DetailsVariant.episodeColumns(box, 120f))

        val cover = DetailsVariant.EpisodeViewMode.COVER
        assertEquals(1, DetailsVariant.episodeColumns(cover, 360f))
        assertEquals(2, DetailsVariant.episodeColumns(cover, 800f))
        assertEquals(3, DetailsVariant.episodeColumns(cover, 1200f))

        assertEquals(
            1,
            DetailsVariant.episodeColumns(DetailsVariant.EpisodeViewMode.LIST, 1400f),
        )
        // Largeur inconnue/invalide : repli téléphone, jamais zéro colonne.
        assertEquals(2, DetailsVariant.episodeColumns(grid, Float.NaN))
    }

    @Test fun rowsChunkWithoutLosingOrReorderingEpisodes() {
        val episodes = (1..7).toList()
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7)),
            DetailsVariant.episodeRows(episodes, 3),
        )
        assertEquals(
            episodes.map { listOf(it) },
            DetailsVariant.episodeRows(episodes, 1),
        )
        assertEquals(
            emptyList<List<Int>>(),
            DetailsVariant.episodeRows(emptyList<Int>(), 4),
        )
    }
}
