package dev.endlesssea.app.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalMediaTypeTest {
    @Test fun inferenceRecognizesFilmsAndNumberedSeries() {
        assertEquals(LocalMediaType.MOVIE, LocalMediaType.infer(listOf("My Film (2025).mp4")))
        assertEquals(LocalMediaType.SERIES, LocalMediaType.infer(listOf("S02E03 - Episode.mkv")))
        assertEquals(LocalMediaType.ANIME, LocalMediaType.infer(listOf("One Piece 03.mkv")))
    }

    @Test fun aLoneFileWithoutEpisodeMarkIsAMovieNotAOneEpisodeAnime() {
        assertEquals(LocalMediaType.MOVIE, LocalMediaType.infer(listOf("Interstellar.2014.1080p.mkv")))
        assertEquals(LocalMediaType.MOVIE, LocalMediaType.infer(listOf("Nausicaa 1984.mkv")))
        // Mais plusieurs fichiers numérotés restent une série animée.
        assertEquals(
            LocalMediaType.ANIME,
            LocalMediaType.infer(listOf("One Piece 03.mkv", "One Piece 04.mkv")),
        )
    }

    @Test fun unknownProviderTypesNormalizeToEditableOtherChoice() {
        assertEquals(LocalMediaType.OTHER, LocalMediaType.normalize("OVA"))
        assertEquals(LocalMediaType.MOVIE, LocalMediaType.normalize("movie"))
    }
}
