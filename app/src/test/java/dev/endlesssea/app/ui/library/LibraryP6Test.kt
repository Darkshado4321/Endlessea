package dev.endlesssea.app.ui.library

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity
import org.junit.Test

/** §p6 : tris non-vus/dernier vu/aléatoire, dossiers, verrous, migration. */
class LibraryP6Test {

    private fun item(
        id: String,
        title: String,
        unseen: Int? = null,
        progress: Float? = null,
        status: String? = null,
        sourcePkg: String = "",
    ) = SearchItemUi(
        id = id, title = title, unseenCount = unseen,
        progress = progress, statusLabel = status, sourcePkg = sourcePkg,
    )

    @Test
    fun `unseen and last watched sorts put missing last`() {
        val items = listOf(
            item("a", "A", unseen = 2),
            item("b", "B", unseen = null),
            item("c", "C", unseen = 9),
        )
        assertThat(
            LibraryLayout.sortItems(items, LibraryLayout.Sort.UNSEEN).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
        assertThat(
            LibraryLayout.sortItems(
                items,
                LibraryLayout.Sort.LAST_WATCHED,
                lastWatchedById = mapOf("a" to 100L, "c" to 300L),
            ).map { it.id },
        ).containsExactly("c", "a", "b").inOrder()
    }

    @Test
    fun `random sort is deterministic per seed and reshuffles`() {
        val items = (1..12).map { item("id$it", "Titre $it") }
        val first = LibraryLayout.sortItems(
            items, LibraryLayout.Sort.RANDOM, randomSeed = 42L,
        ).map { it.id }
        val again = LibraryLayout.sortItems(
            items.reversed(), LibraryLayout.Sort.RANDOM, randomSeed = 42L,
        ).map { it.id }
        assertThat(again).containsExactlyElementsIn(first).inOrder()
        assertThat(first).containsExactlyElementsIn(items.map { it.id })
        val otherSeed = LibraryLayout.sortItems(
            items, LibraryLayout.Sort.RANDOM, randomSeed = 42L * 31 + 17,
        ).map { it.id }
        assertThat(otherSeed).isNotEqualTo(first)
    }

    @Test
    fun `sort and view by category round trip`() {
        val sorts = mapOf(
            "FAV" to LibraryLayout.Sort.UNSEEN,
            "ALL" to LibraryLayout.Sort.RANDOM,
        )
        assertThat(
            LibraryLayout.parseSortByCategory(
                LibraryLayout.encodeSortByCategory(sorts) + ";BAD=licorne",
            ),
        ).containsExactlyEntriesIn(sorts)
        val views = mapOf("FAV" to "list", "LOCAL" to "folders")
        assertThat(
            LibraryLayout.parseViewByCategory(
                LibraryLayout.encodeViewByCategory(views),
            ),
        ).containsExactlyEntriesIn(views)
    }

    @Test
    fun `group by source and smart groups lose nothing`() {
        val items = listOf(
            item("ext1:a", "A", unseen = 3, progress = 0.5f),
            item("ext2:b", "B"),
            item("local-folder:/sd/C", "C", status = "Terminé"),
            item("downloaded:d", "D"),
        )
        val bySource = LibraryLayout.groupBySource(items)
        assertThat(bySource.flatMap { it.items }).containsExactlyElementsIn(items)
        assertThat(bySource.map { it.name })
            .containsExactly("ext1", "ext2", "Local", "Téléchargements").inOrder()

        val smart = LibraryLayout.smartGroups(items, mapOf("ext1:a" to 10L))
        assertThat(smart.first { it.name == "À reprendre" }.items.map { it.id })
            .containsExactly("ext1:a")
        assertThat(smart.first { it.name == "Non terminés" }.items.map { it.id })
            .containsExactly("ext1:a")
        assertThat(smart.first { it.name == "Terminés" }.items.map { it.id })
            .containsExactly("local-folder:/sd/C")
    }

    @Test
    fun `category lock windows including midnight`() {
        assertThat(CategoryLock.isLockActive(0, 0, 12)).isTrue() // toujours
        assertThat(CategoryLock.isLockActive(22, 7, 23)).isTrue()
        assertThat(CategoryLock.isLockActive(22, 7, 3)).isTrue()
        assertThat(CategoryLock.isLockActive(22, 7, 12)).isFalse()
        assertThat(CategoryLock.isLockActive(9, 17, 9)).isTrue()
        assertThat(CategoryLock.isLockActive(9, 17, 17)).isFalse()
        val locks = listOf(CategoryLock("Adultes", 22, 7))
        assertThat(CategoryLock.decode(CategoryLock.encode(locks)))
            .containsExactlyElementsIn(locks)
        assertThat(CategoryLock.decode("pas du json")).isEmpty()
    }

    @Test
    fun `source migration plan copies matched progress and signals the rest`() {
        val fromEpisodes = listOf(
            EpisodeEntity("src1:S1:E1", "src1:m", 1, 1f, null, data = ""),
            EpisodeEntity("src1:S1:E2", "src1:m", 1, 2f, null, data = ""),
            EpisodeEntity("src1:S1:E3", "src1:m", 1, 3f, null, data = ""),
        )
        val toEpisodes = listOf(
            EpisodeEntity("src2:S1:E1", "src2:m", 1, 1f, null, data = ""),
            EpisodeEntity("src2:S1:E2", "src2:m", 1, 2f, null, data = ""),
        )
        val history = listOf(
            WatchHistoryEntity("src1:S1:E1", "src1:m", 100, 100, true, 10, "default"),
            WatchHistoryEntity("src1:S1:E3", "src1:m", 50, 100, false, 20, "default"),
            // Autre profil : ne doit pas suivre.
            WatchHistoryEntity("src1:S1:E2", "src1:m", 100, 100, true, 30, "enfant"),
        )
        val plan = SourceMigration.plan(
            fromMediaId = "src1:m",
            toMediaId = "src2:m",
            profileId = "default",
            fromEpisodes = fromEpisodes,
            toEpisodes = toEpisodes,
            history = history,
            fromLibrary = LibraryEntity(
                mediaId = "src1:m", category = "ANIME", favorite = true,
                addedAt = 5, status = "WATCHING", profileId = "default",
            ),
            toLibrary = null,
            fromTrackerLink = TrackerLinkEntity(
                mediaId = "src1:m", service = "ANILIST", remoteId = "42",
            ),
            toTrackerLink = TrackerLinkEntity(
                mediaId = "src2:m", service = "MAL", remoteId = "7",
            ),
            downloadsCount = 2,
        )
        assertThat(plan.historyToCopy.map { it.episodeId })
            .containsExactly("src2:S1:E1")
        assertThat(plan.unmatchedHistoryCount).isEqualTo(1)
        assertThat(plan.libraryEntry?.mediaId).isEqualTo("src2:m")
        assertThat(plan.libraryEntry?.favorite).isTrue()
        assertThat(plan.trackerConflict).isTrue()
        assertThat(plan.trackerLinkToMove).isNull()
        assertThat(plan.downloadsSignaled).isEqualTo(2)
        assertThat(
            SourceMigration.remapCategoryMembers(
                listOf("src1:m", "autre", "src2:m"), "src1:m", "src2:m",
            ),
        ).containsExactly("src2:m", "autre").inOrder()
    }
}
