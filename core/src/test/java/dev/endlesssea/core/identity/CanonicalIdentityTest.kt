package dev.endlesssea.core.identity

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** §es-075/231 : identité canonique locale, ambiguïté jamais silencieuse. */
class CanonicalIdentityTest {

    private fun fp(
        title: String,
        year: Int? = null,
        type: String? = null,
        ids: Map<String, String> = emptyMap(),
        alt: List<String> = emptyList(),
    ) = CanonicalIdentity.Fingerprint(title, alt, year, type, ids)

    @Test
    fun `external ids are validated and normalized`() {
        val ids = CanonicalIdentity.normalizedExternalIds(
            mapOf(
                "imdb_id" to "TT0388629",
                "tmdb" to "037840",
                "anilist" to "21",
                "mal_id" to "0",
                "inconnu" to "x",
            ),
        )
        assertThat(ids).containsExactly("imdb", "tt0388629", "tmdb", "37840", "anilist", "21")
        assertThat(
            CanonicalIdentity.normalizedExternalIds(mapOf("imdb" to "pas-un-id")),
        ).isEmpty()
    }

    @Test
    fun `canonical key prefers external id then normalized title`() {
        assertThat(
            CanonicalIdentity.canonicalKey(fp("One Piece", 1999, "ANIME", mapOf("anilist" to "21"))),
        ).isEqualTo("anilist:21")
        assertThat(
            CanonicalIdentity.canonicalKey(fp("L'Attaque des Titans", 2013, "ANIME")),
        ).isEqualTo("title:attaque des titans|2013|anime")
    }

    @Test
    fun `title normalization strips accents articles and season suffixes`() {
        assertThat(CanonicalIdentity.normalizeTitle("The Promised Neverland Saison 2"))
            .isEqualTo("promised neverland")
        assertThat(CanonicalIdentity.normalizeTitle("Frieren: Beyond Journey's End"))
            .isEqualTo("frieren beyond journey s end")
        assertThat(CanonicalIdentity.normalizeTitle("Re:Zero 2nd Season"))
            .isEqualTo("re zero")
        assertThat(CanonicalIdentity.normalizeTitle("Frieren Saison 1 VOSTFR 1080p"))
            .isEqualTo("frieren")
    }

    @Test
    fun `shared external id is exact even with different titles`() {
        val verdict = CanonicalIdentity.match(
            fp("Shingeki no Kyojin", ids = mapOf("anilist" to "16498")),
            fp("Attack on Titan", ids = mapOf("anilist_id" to "16498")),
        )
        assertThat(verdict).isInstanceOf(CanonicalIdentity.Verdict.ExactExternal::class.java)
    }

    @Test
    fun `conflicting external ids are ambiguous never strong`() {
        val verdict = CanonicalIdentity.match(
            fp("Dune", 2021, "MOVIE", mapOf("tmdb" to "438631")),
            fp("Dune", 2021, "MOVIE", mapOf("tmdb" to "841")),
        )
        assertThat(verdict).isInstanceOf(CanonicalIdentity.Verdict.Ambiguous::class.java)
    }

    @Test
    fun `same title compatible year and type is strong`() {
        val verdict = CanonicalIdentity.match(
            fp("One Piece", 1999, "ANIME"),
            fp("ONE PIECE", 2000, "OVA"),
        )
        assertThat(verdict).isInstanceOf(CanonicalIdentity.Verdict.StrongTitle::class.java)
    }

    @Test
    fun `same title different era or kind is ambiguous`() {
        assertThat(
            CanonicalIdentity.match(fp("Dune", 1984, "MOVIE"), fp("Dune", 2021, "MOVIE")),
        ).isInstanceOf(CanonicalIdentity.Verdict.Ambiguous::class.java)
        assertThat(
            CanonicalIdentity.match(fp("Fargo", 1996, "MOVIE"), fp("Fargo", 1996, "SERIES")),
        ).isInstanceOf(CanonicalIdentity.Verdict.Ambiguous::class.java)
    }

    @Test
    fun `unrelated titles do not match and short titles need equality`() {
        assertThat(
            CanonicalIdentity.match(fp("Naruto"), fp("Bleach")),
        ).isEqualTo(CanonicalIdentity.Verdict.None)
        assertThat(CanonicalIdentity.titleSimilarity("Air", "Akira")).isEqualTo(0.0)
        assertThat(CanonicalIdentity.titleSimilarity("Air", "Air")).isEqualTo(1.0)
    }

    @Test
    fun `alt titles can carry the match`() {
        val verdict = CanonicalIdentity.match(
            fp("Shingeki no Kyojin", 2013, "ANIME", alt = listOf("Attack on Titan")),
            fp("Attack on Titan", 2013, "ANIME"),
        )
        assertThat(verdict).isInstanceOf(CanonicalIdentity.Verdict.StrongTitle::class.java)
    }

    @Test
    fun `resolve picks a unique strong candidate`() {
        val resolution = CanonicalIdentity.resolve(
            fp("One Piece", 1999, "ANIME"),
            listOf(fp("One Piece", 1999, "ANIME"), fp("Naruto", 2002, "ANIME")),
        ) { it }
        assertThat(resolution).isInstanceOf(CanonicalIdentity.Resolution.Unique::class.java)
    }

    @Test
    fun `resolve refuses to choose between rival strong candidates`() {
        val resolution = CanonicalIdentity.resolve(
            fp("Dune", null, "MOVIE"),
            listOf(fp("Dune", 1984, "MOVIE"), fp("Dune", 2021, "MOVIE")),
        ) { it }
        // Année cible inconnue : les deux sont forts et à égalité.
        assertThat(resolution).isInstanceOf(CanonicalIdentity.Resolution.Ambiguous::class.java)
        val ambiguous = resolution as CanonicalIdentity.Resolution.Ambiguous
        assertThat(ambiguous.candidates).hasSize(2)
    }

    @Test
    fun `resolve with no candidate is none`() {
        val resolution = CanonicalIdentity.resolve(
            fp("One Piece"), listOf(fp("Naruto")),
        ) { it }
        assertThat(resolution).isEqualTo(CanonicalIdentity.Resolution.None)
    }
}
