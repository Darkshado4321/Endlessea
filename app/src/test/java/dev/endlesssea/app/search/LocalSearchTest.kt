package dev.endlesssea.app.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** §chantier-M : recherche locale bibliothèque/historique/téléchargements/fichiers. */
class LocalSearchTest {

    private fun candidate(
        id: String,
        kind: LocalHitKind,
        title: String,
        subtitle: String? = null,
        touchedAtMs: Long = 0L,
    ) = LocalCandidate(id, kind, title, subtitle, touchedAtMs = touchedAtMs)

    @Test
    fun `accents et casse ignores, mots dans le desordre`() {
        val hits = LocalSearch.search(
            listOf(candidate("a", LocalHitKind.LIBRARY, "L'Attaque des Titans")),
            "titans attaque",
        )
        assertEquals(listOf("a"), hits.map { it.candidate.mediaId })
    }

    @Test
    fun `tous les mots requis`() {
        val hits = LocalSearch.search(
            listOf(
                candidate("a", LocalHitKind.LIBRARY, "One Piece"),
                candidate("b", LocalHitKind.LIBRARY, "One Punch Man"),
            ),
            "one piece",
        )
        assertEquals(listOf("a"), hits.map { it.candidate.mediaId })
    }

    @Test
    fun `telecharge prefere a score egal et dedup par fiche`() {
        val hits = LocalSearch.search(
            listOf(
                candidate("a", LocalHitKind.HISTORY, "Frieren", touchedAtMs = 99),
                candidate("a", LocalHitKind.DOWNLOAD, "Frieren", touchedAtMs = 1),
                candidate("b", LocalHitKind.LIBRARY, "Frieren"),
            ),
            "frieren",
        )
        assertEquals(2, hits.size)
        assertEquals("a", hits[0].candidate.mediaId)
        assertEquals(LocalHitKind.DOWNLOAD, hits[0].candidate.kind)
    }

    @Test
    fun `fichier local cherche par nom et sous titre`() {
        val hits = LocalSearch.search(
            listOf(
                candidate(
                    "local:/dossier", LocalHitKind.LOCAL_FILE,
                    "S01E03.mkv", subtitle = "Mon Anime S01E03.mkv",
                ),
            ),
            "mon anime",
        )
        assertEquals(1, hits.size)
        assertEquals(LocalHitKind.LOCAL_FILE, hits[0].candidate.kind)
    }

    @Test
    fun `requete vide ou sans correspondance`() {
        val candidates = listOf(candidate("a", LocalHitKind.LIBRARY, "Naruto"))
        assertTrue(LocalSearch.search(candidates, "").isEmpty())
        assertTrue(LocalSearch.search(candidates, "  ").isEmpty())
        assertTrue(LocalSearch.search(candidates, "bleach").isEmpty())
        assertTrue(LocalSearch.search(emptyList(), "naruto").isEmpty())
    }

    @Test
    fun `plafond respecte`() {
        val candidates = (1..30).map {
            candidate("id$it", LocalHitKind.LIBRARY, "Anime $it")
        }
        assertEquals(5, LocalSearch.search(candidates, "anime", limit = 5).size)
        assertEquals(
            LocalSearch.MAX_HITS,
            LocalSearch.search(candidates, "anime").size,
        )
    }
}
