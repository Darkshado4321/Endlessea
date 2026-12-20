package dev.endlesssea.app.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §bibliotheque-locale — le défaut signalé : un film isolé prenait le nom de son
 * dossier parent. Ces cas verrouillent le comportement attendu.
 */
class LocalTitleGuessTest {

    @Test
    fun aLoneMovieTakesItsFileNameNotTheFolderName() {
        assertEquals(
            "Interstellar (2014)",
            LocalTitleGuess.forFolder("Téléchargements", listOf("Interstellar.2014.1080p.BluRay.x264-GROUPE.mkv")),
        )
        assertEquals(
            "Le Fabuleux Destin d'Amélie Poulain (2001)",
            LocalTitleGuess.forFolder(
                "Films",
                listOf("Le Fabuleux Destin d'Amélie Poulain (2001) MULTI 1080p WEB-DL x265.mp4"),
            ),
        )
    }

    @Test
    fun aLoneMovieWinsEvenWhenTheFolderLooksLikeATitle() {
        // Un seul fichier = un film : son nom décrit l'œuvre mieux que le dossier.
        assertEquals(
            "Nausicaa (1984)",
            LocalTitleGuess.forFolder("Ghibli", listOf("Nausicaa.1984.720p.mkv")),
        )
    }

    @Test
    fun aSeriesFolderKeepsTheFolderName() {
        assertEquals(
            "One Piece",
            LocalTitleGuess.forFolder(
                "One Piece",
                listOf("One Piece - 1001.mkv", "One Piece - 1002.mkv", "One Piece - 1003.mkv"),
            ),
        )
    }

    @Test
    fun aGenericFolderWithSeveralEpisodesFallsBackOnTheCommonPart() {
        assertEquals(
            "Frieren",
            LocalTitleGuess.forFolder(
                "Downloads",
                listOf("Frieren S01E01 1080p.mkv", "Frieren S01E02 1080p.mkv", "Frieren S01E03 1080p.mkv"),
            ),
        )
    }

    @Test
    fun releaseTagsAreRemovedButTheYearIsKept() {
        assertEquals("Dune Part Two (2024)", LocalTitleGuess.clean("Dune.Part.Two.2024.2160p.UHD.HDR.x265.DDP5.1"))
        assertEquals("Oppenheimer (2023)", LocalTitleGuess.clean("[Team] Oppenheimer 2023 VOSTFR WEB-DL 1080p x264"))
    }

    @Test
    fun dotsInsideRealTitlesAreNotDestroyed() {
        // « Dr. Stone » contient déjà des espaces : les points ne sont pas des séparateurs.
        assertEquals("Dr. Stone", LocalTitleGuess.clean("Dr. Stone 1080p"))
    }

    @Test
    fun genericFoldersAreRecognised() {
        assertTrue(LocalTitleGuess.isGenericFolder("Downloads"))
        assertTrue(LocalTitleGuess.isGenericFolder("telechargements"))
        assertTrue(LocalTitleGuess.isGenericFolder("New folder"))
        assertFalse(LocalTitleGuess.isGenericFolder("One Piece"))
        assertFalse(LocalTitleGuess.isGenericFolder("Breaking Bad"))
    }

    @Test
    fun anEmptyOrUnknownInputNeverProducesABlankTitle() {
        assertTrue(LocalTitleGuess.forFolder("", emptyList()).isNotBlank())
        assertEquals("film sans extension", LocalTitleGuess.forFolder("Videos", listOf("film sans extension")))
    }
}
