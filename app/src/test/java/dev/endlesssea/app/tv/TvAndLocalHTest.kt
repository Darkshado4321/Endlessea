package dev.endlesssea.app.tv

import dev.endlesssea.app.local.LocalLibraryOrganizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier H — tests purs (écrits, non lancés dans ce chantier). */
class TvAndLocalHTest {

    @Test
    fun `grid movement respects edges and incomplete last row`() {
        // Grille 4 colonnes, 10 éléments : dernière rangée = 8, 9.
        assertEquals(1, TvNavigationLogic.moveInGrid(0, TvNavigationLogic.Direction.RIGHT, 4, 10))
        assertEquals(0, TvNavigationLogic.moveInGrid(0, TvNavigationLogic.Direction.LEFT, 4, 10))
        assertEquals(4, TvNavigationLogic.moveInGrid(0, TvNavigationLogic.Direction.DOWN, 4, 10))
        // Depuis 6, descendre vise 10 (inexistant) : retombe sur 9.
        assertEquals(9, TvNavigationLogic.moveInGrid(6, TvNavigationLogic.Direction.DOWN, 4, 10))
        assertEquals(9, TvNavigationLogic.moveInGrid(9, TvNavigationLogic.Direction.DOWN, 4, 10))
    }

    @Test
    fun `row focus memory restores bounded index`() {
        val memory = TvNavigationLogic.RowFocusMemory()
        memory.remember("continuer", 7)
        assertEquals(7, memory.restore("continuer", 20))
        assertEquals(4, memory.restore("continuer", 5))
        assertEquals(0, memory.restore("inconnue", 5))
    }

    @Test
    fun `overscan only on television`() {
        assertEquals(
            TvNavigationLogic.OverscanMargins(0, 0),
            TvNavigationLogic.overscanMargins(1920, 1080, isTelevision = false),
        )
        val tv = TvNavigationLogic.overscanMargins(1920, 1080, isTelevision = true)
        assertTrue(tv.horizontalPx in 60..70)
        assertTrue(tv.verticalPx in 35..40)
    }

    @Test
    fun `tv seek accelerates while held and resets on release`() {
        val accelerator = TvNavigationLogic.TvSeekAccelerator()
        assertEquals(10_000L, accelerator.stepMs(nowMs = 0L, dir = 1))
        assertEquals(30_000L, accelerator.stepMs(nowMs = 1_000L, dir = 1))
        assertEquals(300_000L, accelerator.stepMs(nowMs = 5_000L, dir = 1))
        accelerator.release()
        assertEquals(-10_000L, accelerator.stepMs(nowMs = 6_000L, dir = -1))
        assertEquals(0L, TvNavigationLogic.seekTargetMs(5_000L, -10_000L, 3_600_000L))
    }

    private fun item(
        name: String,
        folder: String = "Anime",
        size: Long = 1_000L,
        added: Long = 0L,
        position: Long = 0L,
        duration: Long = 1_440_000L,
        lastPlayed: Long = 0L,
        watched: Boolean = false,
    ) = LocalLibraryOrganizer.LocalItem(
        uri = "file:///$folder/$name",
        name = name,
        folder = folder,
        sizeBytes = size,
        durationMs = duration,
        addedAtMs = added,
        positionMs = position,
        lastPlayedAtMs = lastPlayed,
        watched = watched,
    )

    @Test
    fun `natural sort puts episode 2 before episode 10`() {
        val sorted = LocalLibraryOrganizer.sorted(
            listOf(item("Ep 10.mkv"), item("Ep 2.mkv"), item("Ep 1.mkv")),
            LocalLibraryOrganizer.SortMode.NAME_NATURAL,
        )
        assertEquals(listOf("Ep 1.mkv", "Ep 2.mkv", "Ep 10.mkv"), sorted.map { it.name })
    }

    @Test
    fun `folder groups carry totals and unwatched count`() {
        val groups = LocalLibraryOrganizer.groupByFolder(
            listOf(
                item("a.mkv", folder = "Films", size = 500L, watched = true),
                item("b.mkv", folder = "Films", size = 700L),
                item("c.mkv", folder = "Anime", size = 300L),
            ),
        )
        assertEquals(listOf("Anime", "Films"), groups.map { it.folder })
        val films = groups.first { it.folder == "Films" }
        assertEquals(1_200L, films.totalSizeBytes)
        assertEquals(1, films.unwatchedCount)
    }

    @Test
    fun `probable duplicates need same name and size`() {
        val duplicates = LocalLibraryOrganizer.probableDuplicates(
            listOf(
                item("Film.2024.mkv", folder = "A", size = 2_000L),
                item("Film 2024.mp4", folder = "B", size = 2_000L),
                item("Film 2024.mkv", folder = "C", size = 9_999L),
            ),
        )
        assertEquals(1, duplicates.size)
        assertEquals(2, duplicates.first().size)
    }

    @Test
    fun `resume candidates and storage breakdown`() {
        val items = listOf(
            item("en-cours.mkv", position = 600_000L, lastPlayed = 200L, size = 400L),
            item("fini.mkv", position = 1_430_000L, lastPlayed = 300L, size = 600L, watched = true),
            item("pas-commence.mkv", position = 0L, size = 100L),
        )
        assertEquals(
            listOf("en-cours.mkv"),
            LocalLibraryOrganizer.resumeCandidates(items).map { it.name },
        )
        val storage = LocalLibraryOrganizer.storageBreakdown(items)
        assertEquals(1_100L, storage.totalBytes)
        assertEquals(600L, storage.watchedBytes)
        assertEquals(
            LocalLibraryOrganizer.AddedBucket.TODAY,
            LocalLibraryOrganizer.addedBucket(addedAtMs = 1_000L, nowMs = 2_000L),
        )
    }
}
