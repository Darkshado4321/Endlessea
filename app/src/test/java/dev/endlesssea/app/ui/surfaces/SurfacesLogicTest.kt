package dev.endlesssea.app.ui.surfaces

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/**
 * Tranche 15, chantier C — logique pure des surfaces.
 * Tests écrits, non lancés dans cette tranche (vérification statique).
 */
class SurfacesLogicTest {

    private fun candidate(
        id: String = "a",
        watched: Int = 3,
        total: Int? = 12,
        unfinished: Boolean = false,
        status: String = "WATCHING",
        last: Long = 1_000L,
    ) = SurfacesLogic.NextUpCandidate(
        mediaId = id,
        title = "Titre $id",
        posterUrl = null,
        bannerUrl = null,
        watchedCount = watched,
        episodeCount = total,
        hasUnfinished = unfinished,
        status = status,
        favorite = false,
        lastWatchedAtMs = last,
    )

    private fun item(
        id: String,
        title: String = "Titre $id",
        year: Int? = null,
        rating: Double? = null,
        genres: List<String> = emptyList(),
        poster: String? = null,
        progress: Float? = null,
        unseen: Int? = null,
    ) = SearchItemUi(
        id = id,
        title = title,
        posterUrl = poster,
        rating = rating,
        genres = genres,
        year = year,
        progress = progress,
        unseenCount = unseen,
    )

    @Test
    fun `next up excludes unfinished finished dropped and unknown total`() {
        val result = SurfacesLogic.nextUp(
            listOf(
                candidate("ok"),
                candidate("unfinished", unfinished = true),
                candidate("done", watched = 12, total = 12),
                candidate("completed", status = "COMPLETED"),
                candidate("dropped", status = "DROPPED"),
                candidate("unknown", total = null),
                candidate("never", watched = 0),
            ),
        )
        assertThat(result.map { it.candidate.mediaId }).containsExactly("ok")
        assertThat(result.single().unseenCount).isEqualTo(9)
        assertThat(result.single().reasonFr).contains("9")
    }

    @Test
    fun `next up sorts recent first and deduplicates`() {
        val result = SurfacesLogic.nextUp(
            listOf(
                candidate("old", last = 100L),
                candidate("recent", last = 900L),
                candidate("recent", last = 950L),
            ),
        )
        assertThat(result.map { it.candidate.mediaId })
            .containsExactly("recent", "old").inOrder()
    }

    @Test
    fun `exact unseen is null when total unknown`() {
        assertThat(SurfacesLogic.exactUnseen(null, 3)).isNull()
        assertThat(SurfacesLogic.exactUnseen(0, 3)).isNull()
        assertThat(SurfacesLogic.exactUnseen(12, 3)).isEqualTo(9)
        assertThat(SurfacesLogic.exactUnseen(12, 99)).isEqualTo(0)
    }

    @Test
    fun `freshness labels and staleness`() {
        val now = 10L * 86_400_000L
        assertThat(SurfacesLogic.freshnessLabel(0L, now)).isEqualTo("Jamais actualisé")
        assertThat(SurfacesLogic.freshnessLabel(now - 30_000L, now))
            .isEqualTo("Actualisé à l'instant")
        assertThat(SurfacesLogic.freshnessLabel(now - 2L * 3_600_000L, now))
            .isEqualTo("Actualisé il y a 2 h")
        assertThat(SurfacesLogic.isStale(0L, now)).isTrue()
        assertThat(SurfacesLogic.isStale(now - 1_000L, now)).isFalse()
    }

    @Test
    fun `decades counted exactly`() {
        val items = listOf(
            item("1", year = 1994),
            item("2", year = 1999),
            item("3", year = 2024),
            item("4", year = null),
        )
        assertThat(SurfacesLogic.decades(items))
            .containsExactly(2020 to 1, 1990 to 2).inOrder()
        assertThat(SurfacesLogic.inDecade(items[0], 1990)).isTrue()
        assertThat(SurfacesLogic.inDecade(items[0], 2020)).isFalse()
        assertThat(SurfacesLogic.inDecade(items[3], null)).isTrue()
    }

    @Test
    fun `hide in library keeps remake with different year`() {
        val items = listOf(
            item("x1", title = "Film", year = 1980),
            item("x2", title = "Film", year = 2020),
            item("lib", title = "Autre", year = 2001),
        )
        val kept = SurfacesLogic.hideInLibrary(
            items,
            libraryIds = setOf("lib"),
            libraryTitleYears = setOf("film" to 1980),
            normalize = { it.lowercase() },
        )
        assertThat(kept.map { it.id }).containsExactly("x2")
    }

    @Test
    fun `mosaic stats duplicate name and export`() {
        val items = listOf(
            item("1", year = 2001, rating = 8.0, genres = listOf("Action"), poster = "p1", unseen = 2),
            item("2", year = 2005, rating = 6.0, genres = listOf("Action", "Drame"), poster = "p1"),
            item("2", year = 2005),
            item("3", poster = "p3"),
        )
        assertThat(SurfacesLogic.mosaicPosters(items)).containsExactly("p1", "p3").inOrder()
        val stats = SurfacesLogic.collectionStats(items)
        assertThat(stats.total).isEqualTo(3)
        assertThat(stats.unseenKnown).isEqualTo(2)
        assertThat(stats.topGenres.first()).isEqualTo("Action" to 2)
        assertThat(SurfacesLogic.duplicateName("Ma liste", listOf("Ma liste")))
            .isEqualTo("Ma liste (copie)")
        assertThat(
            SurfacesLogic.duplicateName(
                "Ma liste",
                listOf("ma liste (copie)"),
            ),
        ).isEqualTo("Ma liste (copie 2)")
        val text = SurfacesLogic.exportCollectionText("Ma liste", items)
        assertThat(text).contains("Ma liste")
        assertThat(text).contains("1. Titre 1 (2001)")
    }

    @Test
    fun `living reason explains membership or stays silent`() {
        val it = item("1", genres = listOf("Action"))
        assertThat(SurfacesLogic.livingReason("genre", "action", it, "NONE", false))
            .isEqualTo("Genre : Action")
        assertThat(SurfacesLogic.livingReason("genre", "Drame", it, "NONE", false)).isNull()
        assertThat(SurfacesLogic.livingReason("favorite", "", it, "NONE", true))
            .isEqualTo("Dans vos favoris")
        assertThat(SurfacesLogic.livingReason("status", "WATCHING", it, "WATCHING", false))
            .isEqualTo("Statut : En cours")
    }

    @Test
    fun `favorite pick is deterministic and excludes finished`() {
        val favorites = listOf(
            item("a", rating = 9.0, unseen = 3),
            item("b", rating = 7.0),
            item("done", rating = 10.0, progress = 1f),
        )
        val first = SurfacesLogic.favoritePick(favorites, epochDay = 20_000L)
        val second = SurfacesLogic.favoritePick(favorites, epochDay = 20_000L)
        assertThat(first).isNotNull()
        assertThat(first!!.item.id).isEqualTo(second!!.item.id)
        assertThat(first.item.id).isNotEqualTo("done")
        assertThat(
            SurfacesLogic.favoritePick(
                favorites,
                epochDay = 20_000L,
                excludeIds = setOf("a", "b", "done"),
            ),
        ).isNull()
    }

    @Test
    fun `history import parses plans and never overwrites duplicates`() {
        val json = """
            {"format":"endlesssea_history_export","entries":[
              {"mediaId":"m1","episodeId":"e1","positionMs":5000,"durationMs":1000,"watched":false,"updatedAtMs":42,"title":"A"},
              {"mediaId":"m1","episodeId":"e2","positionMs":0,"durationMs":1000,"watched":true,"updatedAtMs":43,"title":"A"},
              {"mediaId":"","episodeId":"e3","positionMs":0,"durationMs":0,"watched":false,"updatedAtMs":0,"title":""},
              17
            ]}
        """.trimIndent()
        val parsed = SurfacesLogic.parseHistoryExport(json)
        assertThat(parsed).isNotNull()
        val plan = SurfacesLogic.planHistoryImport(parsed!!, existingEpisodeIds = setOf("e2"))
        assertThat(plan.toInsert.map { it.episodeId }).containsExactly("e1")
        // Position bornée à la durée connue.
        assertThat(plan.toInsert.single().positionMs).isEqualTo(1000L)
        assertThat(plan.duplicates).isEqualTo(1)
        assertThat(plan.invalid).isEqualTo(2)
        assertThat(SurfacesLogic.parseHistoryExport("""{"format":"autre"}""")).isNull()
        assertThat(SurfacesLogic.parseHistoryExport("pas du json")).isNull()
    }

    @Test
    fun `title thread only states known facts`() {
        val thread = SurfacesLogic.titleThread(
            watchedCount = 3,
            episodeCount = 12,
            favorite = true,
            inLibrary = true,
            status = "WATCHING",
            noteCount = 2,
            inQueue = true,
            collectionNames = listOf("Week-end"),
        )
        assertThat(thread.hasAnything).isTrue()
        assertThat(thread.linesFr.joinToString(" ")).contains("encore 9")
        val empty = SurfacesLogic.titleThread(
            watchedCount = 0,
            episodeCount = null,
            favorite = false,
            inLibrary = false,
            status = "NONE",
            noteCount = 0,
            inQueue = false,
            collectionNames = emptyList(),
        )
        assertThat(empty.hasAnything).isFalse()
    }

    @Test
    fun `search memory label`() {
        assertThat(SurfacesLogic.searchMemoryLabel(1, pinned = false)).contains("1 fois")
        assertThat(SurfacesLogic.searchMemoryLabel(5, pinned = true)).contains("Épinglée")
        assertThat(SurfacesLogic.searchMemoryLabel(5, pinned = true)).contains("5 fois")
    }
}
