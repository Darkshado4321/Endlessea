package dev.endlesssea.app.ui.home

import dev.endlesssea.data.db.WatchHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinueWatchingTest {
    private fun entry(media: String, episode: String, at: Long) = WatchHistoryEntity(
        mediaId = media, episodeId = episode, positionMs = 1000, durationMs = 10000, updatedAt = at)
    @Test fun repeatedTitleAtEndHasOnlyOneLazyKey() {
        val result = latestContinueEntries(listOf(entry("a","1",30), entry("b","2",20), entry("a","3",10)))
        assertEquals(listOf("a","b"), result.map { it.mediaId })
        assertEquals("1", result.first().episodeId)
    }
    @Test fun newestEpisodeWinsEvenForUnsortedInput() {
        assertEquals("new", latestContinueEntries(listOf(entry("a","old",1), entry("a","new",2))).single().episodeId)
    }
    @Test fun emptyHistoryIsSupported() { assertEquals(emptyList<WatchHistoryEntity>(), latestContinueEntries(emptyList())) }

    /**
     * Retour utilisateur : « quand j'efface l'historique de l'accueil, ca
     * s'efface petit a petit ».
     *
     * Cause : la rangee replie les entrees par serie et n'affiche QUE la plus
     * recente, mais la suppression ne retirait que cet episode-la. La serie
     * revenait donc aussitot avec l'episode precedent, et il fallait
     * confirmer autant de fois qu'il y avait d'episodes vus.
     *
     * Ce test reproduit la situation : une serie de trois episodes en cours
     * n'occupe qu'UNE carte. Retirer la carte doit donc retirer les trois
     * entrees, ce que seule une suppression par mediaId permet.
     */
    @Test fun oneCardCanHideSeveralHistoryEntriesOfTheSameSeries() {
        val history = listOf(entry("serie", "ep3", 30), entry("serie", "ep2", 20), entry("serie", "ep1", 10))
        val cards = latestContinueEntries(history)
        assertEquals(1, cards.size)
        assertEquals("ep3", cards.single().episodeId)
        // Supprimer le seul episodeId affiche laisserait deux entrees, donc
        // la carte reviendrait. C'est exactement le defaut signale.
        val afterEpisodeDelete = latestContinueEntries(history.filterNot { it.episodeId == "ep3" })
        assertEquals(1, afterEpisodeDelete.size)
        assertEquals("ep2", afterEpisodeDelete.single().episodeId)
        // Supprimer par serie vide la rangee d'un coup.
        val afterSeriesDelete = latestContinueEntries(history.filterNot { it.mediaId == "serie" })
        assertEquals(emptyList<WatchHistoryEntity>(), afterSeriesDelete)
    }

    /** Un fichier local isole n'a pas de serie : il reste supprimable par episode. */
    @Test fun aStandaloneLocalFileHasNoSeriesToDelete() {
        val local = WatchHistoryEntity(
            mediaId = "", episodeId = "content://media/film.mp4",
            positionMs = 1000, durationMs = 10000, updatedAt = 5,
        )
        val cards = latestContinueEntries(listOf(local))
        assertEquals(1, cards.size)
        assertEquals("", cards.single().mediaId)
    }

    @Test fun localContinueTargetUsesEpisodeUriInsteadOfItsSeriesFolder() {
        assertEquals(
            "local:content://media/episode.mp4",
            continueClickTarget("local:content://media/season-1", "content://media/episode.mp4"),
        )
    }

    @Test fun remoteContinueTargetStaysOnItsMediaDetails() {
        assertEquals(
            "provider:series-42",
            continueClickTarget("provider:series-42", "provider:series-42:S01:E02"),
        )
    }

    @Test fun standaloneLocalFilesDoNotCollapseUnderBlankMediaId() {
        val result = latestContinueEntries(listOf(entry("", "content://file-a", 2), entry("", "content://file-b", 1)))
        assertEquals(listOf("content://file-a", "content://file-b"), result.map { it.episodeId })
    }

    @Test fun corruptOrCompletedRowsAreSkippedAndResultStaysBounded() {
        val many = (1..20).map { entry("media-$it", "episode-$it", it.toLong()) }
        val invalid = listOf(
            entry("done", "episode-done", 100).copy(watched = true),
            entry("empty", "", 101),
        )
        val result = latestContinueEntries(many + invalid)
        assertEquals(12, result.size)
        assertEquals("media-20", result.first().mediaId)
    }
}
