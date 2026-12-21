package dev.endlesssea.app.tracking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §11 musique : la source de repli des génériques.
 *
 * Jikan rend une phrase, pas une structure. Toute la fragilité du repli
 * tient dans l'analyse de cette ligne, d'où le nombre de cas.
 */
class JikanThemesTest {

    @Test
    fun `the usual form is parsed`() {
        val song = parseJikanThemeLine("1: \"Guren no Yumiya\" by Linked Horizon (eps 1-13)", "OP")
        assertThat(song).isNotNull()
        assertThat(song!!.kind).isEqualTo("OP")
        assertThat(song.sequence).isEqualTo(1)
        assertThat(song.title).isEqualTo("Guren no Yumiya")
        assertThat(song.artist).isEqualTo("Linked Horizon")
        // Le repli n'a pas de fichier : l'interface affichera
        // « Metadonnees seulement », ce qu'elle sait deja faire.
        assertThat(song.videoUrl).isNull()
    }

    @Test
    fun `the episode range is not kept in the artist`() {
        val song = parseJikanThemeLine("2: \"Shinzou wo Sasageyo\" by Linked Horizon (eps 14-25)", "OP")
        assertThat(song!!.artist).isEqualTo("Linked Horizon")
    }

    @Test
    fun `a missing number is tolerated`() {
        val song = parseJikanThemeLine("\"Utsukushisa\" by Yuki Kajiura", "ED")
        assertThat(song!!.sequence).isNull()
        assertThat(song.title).isEqualTo("Utsukushisa")
        assertThat(song.artist).isEqualTo("Yuki Kajiura")
    }

    @Test
    fun `typographic quotes are accepted`() {
        // Certaines fiches utilisent des guillemets courbes. Une chaine brute
        // Kotlin n'interprete pas \uXXXX : le defaut se voit ici.
        val song = parseJikanThemeLine("1: \u201CBlue Bird\u201D by Ikimono-gakari", "OP")
        assertThat(song!!.title).isEqualTo("Blue Bird")
        assertThat(song.artist).isEqualTo("Ikimono-gakari")
    }

    @Test
    fun `a line without quotes still splits on by`() {
        val song = parseJikanThemeLine("3: Cha-La Head-Cha-La by Hironobu Kageyama", "OP")
        assertThat(song!!.title).isEqualTo("Cha-La Head-Cha-La")
        assertThat(song.artist).isEqualTo("Hironobu Kageyama")
    }

    @Test
    fun `a line without an artist yields no artist`() {
        val song = parseJikanThemeLine("1: \"Mysterious Song\"", "ED")
        assertThat(song!!.title).isEqualTo("Mysterious Song")
        assertThat(song.artist).isNull()
    }

    @Test
    fun `a title containing the word by is not cut`() {
        // « by » entre guillemets appartient au titre : le decoupage sur
        // « by » ne doit pas s'appliquer quand les guillemets tranchent.
        val song = parseJikanThemeLine("1: \"Stand by Me\" by Ben E. King", "ED")
        assertThat(song!!.title).isEqualTo("Stand by Me")
        assertThat(song.artist).isEqualTo("Ben E. King")
    }

    @Test
    fun `blank and null lines are dropped`() {
        assertThat(parseJikanThemeLine(null, "OP")).isNull()
        assertThat(parseJikanThemeLine("   ", "OP")).isNull()
        assertThat(parseJikanThemeLine("null", "OP")).isNull()
    }

    @Test
    fun `a two digit sequence is read`() {
        val song = parseJikanThemeLine("12: \"Sign\" by Flow", "OP")
        assertThat(song!!.sequence).isEqualTo(12)
    }

    @Test
    fun `a full payload yields openings and endings`() {
        val body = """
            {"data":{
              "openings":["1: \"A\" by X (eps 1-12)","2: \"B\" by Y"],
              "endings":["1: \"C\" by Z"]
            }}
        """.trimIndent()
        val songs = parseJikanThemes(body)
        assertThat(songs).hasSize(3)
        assertThat(songs.filter { it.kind == "OP" }).hasSize(2)
        assertThat(songs.filter { it.kind == "ED" }).hasSize(1)
        assertThat(songs.first().title).isEqualTo("A")
    }

    @Test
    fun `duplicates within a kind are collapsed`() {
        val body = """
            {"data":{"openings":["1: \"A\" by X","1: \"A\" by X"],"endings":[]}}
        """.trimIndent()
        assertThat(parseJikanThemes(body)).hasSize(1)
    }

    @Test
    fun `an opening and an ending may share a number`() {
        // La deduplication ne doit pas confondre deux genres differents.
        val body = """
            {"data":{"openings":["1: \"A\" by X"],"endings":["1: \"A\" by X"]}}
        """.trimIndent()
        assertThat(parseJikanThemes(body)).hasSize(2)
    }

    @Test
    fun `malformed payloads never throw`() {
        assertThat(parseJikanThemes("")).isEmpty()
        assertThat(parseJikanThemes("not json")).isEmpty()
        assertThat(parseJikanThemes("""{"data":null}""")).isEmpty()
        assertThat(parseJikanThemes("""{"data":{}}""")).isEmpty()
        assertThat(parseJikanThemes("""{"data":{"openings":[]}}""")).isEmpty()
    }
}
