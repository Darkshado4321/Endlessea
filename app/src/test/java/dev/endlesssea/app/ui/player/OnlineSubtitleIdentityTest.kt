package dev.endlesssea.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Chantier 12-B — identité transmise à la recherche de sous-titres
 * en ligne (reste 11-L §6.1). Logique pure, non lancée ici.
 */
class OnlineSubtitleIdentityTest {

    @Test
    fun imdbNormalizedWithTtPrefix() {
        assertEquals("tt1234567", OnlineSubtitleIdentityResolver.normalizeImdbId("tt1234567"))
        assertEquals("tt1234567", OnlineSubtitleIdentityResolver.normalizeImdbId("1234567"))
        assertEquals("tt0123456", OnlineSubtitleIdentityResolver.normalizeImdbId("123456"))
        assertEquals(
            "tt7654321",
            OnlineSubtitleIdentityResolver.normalizeImdbId(
                "https://www.imdb.com/title/tt7654321/",
            ),
        )
        assertNull(OnlineSubtitleIdentityResolver.normalizeImdbId("0"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeImdbId("null"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeImdbId("pas-un-id"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeImdbId(null))
    }

    @Test
    fun numericIdsAcceptPrefixedFormsAndRejectSlugs() {
        assertEquals("12345", OnlineSubtitleIdentityResolver.normalizeNumericId("12345"))
        assertEquals("12345", OnlineSubtitleIdentityResolver.normalizeNumericId("tmdb:12345"))
        assertEquals("678", OnlineSubtitleIdentityResolver.normalizeNumericId("movie:00678"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeNumericId("0"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeNumericId("mon-anime"))
        assertNull(OnlineSubtitleIdentityResolver.normalizeNumericId(""))
    }

    @Test
    fun idsReadFromExternalIdsJson() {
        val (imdb, tmdb, anilist) = OnlineSubtitleIdentityResolver.idsFromExternalIdsJson(
            """{"imdb_id":"7654321","tmdb":4242,"anilist_id":"154587","local_generated":true}""",
        )
        assertEquals("tt7654321", imdb)
        assertEquals("4242", tmdb)
        assertEquals("154587", anilist)

        val empty = OnlineSubtitleIdentityResolver.idsFromExternalIdsJson("pas du json")
        assertEquals(Triple(null, null, null), empty)
        assertEquals(
            Triple(null, null, null),
            OnlineSubtitleIdentityResolver.idsFromExternalIdsJson(null),
        )
    }

    @Test
    fun altTitlesMergeRomajiEnglishAndDedupe() {
        val titles = OnlineSubtitleIdentityResolver.altTitles(
            query = "Mon Anime",
            altTitlesJson = """["Watashi no Anime","Mon Anime","My Anime"]""",
            storedTitle = "Mon Anime",
            customTitle = null,
            externalIdsJson = """{"romaji":"Watashi no Anime","english":"My Anime",""" +
                """"original_title":"私のアニメ","imdb":"tt1234567"}""",
        )
        assertEquals(listOf("Watashi no Anime", "My Anime", "私のアニメ"), titles)
    }

    @Test
    fun altTitlesRejectUrlsAndIds() {
        val titles = OnlineSubtitleIdentityResolver.altTitles(
            query = "Film",
            altTitlesJson = """["https://example.test/film","tt1234567","Le Film"]""",
            storedTitle = null,
            customTitle = null,
            externalIdsJson = null,
        )
        assertEquals(listOf("Le Film"), titles)
    }

    @Test
    fun seasonEpisodeFromQueueThenEpisodeIdThenTitle() {
        assertEquals(
            2 to 3,
            OnlineSubtitleIdentityResolver.seasonEpisode(2, 3f, null, "Série S9:E9"),
        )
        // Format d'id d'extension et titre lecteur avec deux-points,
        // que l'ancien parseur ne connaissait pas.
        assertEquals(
            1 to 3,
            OnlineSubtitleIdentityResolver.seasonEpisode(
                null, null, "ext:media:S1:E3", "Série S1:E3",
            ),
        )
        assertEquals(
            4 to 12,
            OnlineSubtitleIdentityResolver.seasonEpisode(null, null, null, "Série S04E12"),
        )
    }

    @Test
    fun absoluteEpisodeDoesNotForceSeasonOne() {
        val (season, episode) = OnlineSubtitleIdentityResolver.seasonEpisode(
            null, null, null, "Anime EP107",
        )
        assertNull(season)
        assertEquals(107, episode)
    }

    @Test
    fun releaseHintKeepsUsefulFileNamesOnly() {
        assertEquals(
            "Mon.Anime.S01E03.1080p.WEB-DL.x264.mkv",
            OnlineSubtitleIdentityResolver.releaseHint(
                "https://cdn.example.test/files/Mon.Anime.S01E03.1080p.WEB-DL.x264.mkv?token=secret",
            ),
        )
        assertNull(
            OnlineSubtitleIdentityResolver.releaseHint(
                "https://cdn.example.test/hls/index.m3u8",
            ),
        )
        assertNull(
            OnlineSubtitleIdentityResolver.releaseHint(
                "https://cdn.example.test/v/9f8e7d6c5b4a.mp4",
            ),
        )
        assertNull(OnlineSubtitleIdentityResolver.releaseHint(null))
    }

    @Test
    fun plausibleYearBounds() {
        assertEquals(2024, OnlineSubtitleIdentityResolver.plausibleYear(2024))
        assertNull(OnlineSubtitleIdentityResolver.plausibleYear(0))
        assertNull(OnlineSubtitleIdentityResolver.plausibleYear(1800))
        assertTrue(OnlineSubtitleIdentityResolver.plausibleYear(null) == null)
    }
}
