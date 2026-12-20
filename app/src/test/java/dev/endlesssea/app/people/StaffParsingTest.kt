package dev.endlesssea.app.people

import com.google.common.truth.Truth.assertThat
import okhttp3.OkHttpClient
import org.junit.Test

/**
 * §personnes : fiche d'un doubleur / interprète (modèle Zangetsu).
 */
class StaffParsingTest {

    private val lookup = CharacterLookup(OkHttpClient())

    private fun body(inner: String) = """{"data":{"Page":{"staff":[$inner]}}}"""

    @Test
    fun `a staff profile is read with its works`() {
        val json = body(
            """
            {
              "name": {"full": "Mamoru Miyano", "native": "宮野 真守"},
              "image": {"large": "https://exemple.test/p.jpg"},
              "description": "Doubleur japonais.",
              "favourites": 1234,
              "primaryOccupations": ["Voice Actor"],
              "characterMedia": {"nodes": [
                {"title": {"romaji": "Oeuvre A", "english": "Work A"}, "coverImage": {"large": "a.jpg"}, "seasonYear": 2016, "format": "TV"},
                {"title": {"romaji": "Oeuvre B", "english": ""}, "seasonYear": 0, "format": "MOVIE"}
              ]}
            }
            """.trimIndent(),
        )
        val p = lookup.parseStaff(json, "Mamoru Miyano")
        assertThat(p.isPerson).isTrue()
        assertThat(p.name).isEqualTo("Mamoru Miyano")
        assertThat(p.nativeName).isEqualTo("宮野 真守")
        assertThat(p.favourites).isEqualTo(1234)
        assertThat(p.appearances.map { it.title }).containsExactly("Work A", "Oeuvre B").inOrder()
        assertThat(p.appearances[0].year).isEqualTo(2016)
        // seasonYear 0 veut dire « inconnu », pas « an 0 ».
        assertThat(p.appearances[1].year).isNull()
    }

    @Test
    fun `the occupation is read from the array and not dumped raw`() {
        // primaryOccupations est un TABLEAU : un optString direct afficherait
        // « ["Voice Actor"] » a l'utilisateur.
        val p = lookup.parseStaff(
            body("""{"name":{"full":"X"},"primaryOccupations":["Voice Actor","Singer"]}"""),
            "X",
        )
        assertThat(p.occupation).isEqualTo("Voice Actor")
        assertThat(p.occupation).doesNotContain("[")
    }

    @Test
    fun `a missing occupation stays null`() {
        val p = lookup.parseStaff(body("""{"name":{"full":"X"}}"""), "X")
        assertThat(p.occupation).isNull()
        assertThat(p.isPerson).isTrue()
    }

    @Test
    fun `an empty answer gives a readable error`() {
        val p = lookup.parseStaff("""{"data":{"Page":{"staff":[]}}}""", "Inconnu")
        assertThat(p.error).isNotEmpty()
        assertThat(p.name).isEqualTo("Inconnu")
        assertThat(p.isPerson).isTrue()
    }

    @Test
    fun `an unexpected answer does not crash`() {
        for (bad in listOf("""{}""", """{"data":{}}""", """{"data":{"Page":{}}}""")) {
            val p = lookup.parseStaff(bad, "Inconnu")
            assertThat(p.error).isNotEmpty()
            assertThat(p.name).isEqualTo("Inconnu")
        }
    }

    @Test
    fun `the literal string null is never shown`() {
        // org.json rend la chaine « null » pour un champ JSON null.
        val p = lookup.parseStaff(
            body("""{"name":{"full":"X","native":null},"image":{"large":null},"characterMedia":{"nodes":[]}}"""),
            "X",
        )
        assertThat(p.nativeName).isNull()
        assertThat(p.imageUrl).isNull()
    }

    @Test
    fun `duplicate works are merged`() {
        val p = lookup.parseStaff(
            body(
                """
                {"name":{"full":"X"},"characterMedia":{"nodes":[
                  {"title":{"english":"Meme"}},
                  {"title":{"english":"Meme"}},
                  {"title":{"english":"Autre"}}
                ]}}
                """.trimIndent(),
            ),
            "X",
        )
        assertThat(p.appearances.map { it.title }).containsExactly("Meme", "Autre").inOrder()
    }

    @Test
    fun `works without a usable title are skipped rather than shown empty`() {
        val p = lookup.parseStaff(
            body("""{"name":{"full":"X"},"characterMedia":{"nodes":[{"title":{"native":"日本語"}},{"title":{"english":"Bon"}}]}}"""),
            "X",
        )
        assertThat(p.appearances.map { it.title }).containsExactly("Bon")
    }
}
