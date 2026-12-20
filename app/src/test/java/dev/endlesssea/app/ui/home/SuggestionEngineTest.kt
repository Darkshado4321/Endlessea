package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §suggestions : l'écran « Pour vous » doit tenir sa promesse.
 */
class SuggestionEngineTest {

    private fun c(id: String, vararg genres: String, rating: Double? = null) =
        SuggestionEngine.Candidate(id, genres.toList(), rating)

    @Test
    fun `a favourite weighs more than a simple view`() {
        val profile = SuggestionEngine.buildTasteProfile(
            watchedGenres = listOf(listOf("Action")),
            favoriteGenres = listOf(listOf("Comédie")),
        )
        assertThat(profile["comédie"]!!).isGreaterThan(profile["action"]!!)
    }

    @Test
    fun `genres are normalised`() {
        val profile = SuggestionEngine.buildTasteProfile(
            listOf(listOf("Action", " action ", "ACTION")),
        )
        // Un meme genre repete dans UN titre ne compte qu'une fois.
        assertThat(profile).containsExactly("action", 1.0)
    }

    @Test
    fun `blank genres are ignored`() {
        val profile = SuggestionEngine.buildTasteProfile(listOf(listOf("", "   ", "Action")))
        assertThat(profile.keys).containsExactly("action")
    }

    @Test
    fun `an already watched title is never suggested`() {
        // Le defaut le plus visible de ce genre d'ecran.
        val profile = mapOf("action" to 3.0)
        val out = SuggestionEngine.rank(
            candidates = listOf(c("vu", "Action"), c("neuf", "Action")),
            profile = profile,
            excludeIds = setOf("vu"),
        )
        assertThat(out.map { it.id }).containsExactly("neuf")
    }

    @Test
    fun `affinity ranks above rating`() {
        // Une note elevee ne doit pas ecraser le gout, sinon on retombe sur
        // un classement par popularite.
        val profile = mapOf("horreur" to 5.0)
        val out = SuggestionEngine.rank(
            candidates = listOf(c("populaire", "Comédie", rating = 9.9), c("affinite", "Horreur", rating = 5.0)),
            profile = profile,
        )
        assertThat(out.first().id).isEqualTo("affinite")
    }

    @Test
    fun `rating only breaks ties`() {
        val profile = mapOf("action" to 2.0)
        val out = SuggestionEngine.rank(
            candidates = listOf(c("faible", "Action", rating = 4.0), c("fort", "Action", rating = 9.0)),
            profile = profile,
        )
        assertThat(out.map { it.id }).containsExactly("fort", "faible").inOrder()
    }

    @Test
    fun `one genre cannot fill the whole page`() {
        val profile = mapOf("action" to 10.0, "drame" to 1.0)
        val candidates = (1..10).map { c("a$it", "Action") } + c("d1", "Drame")
        val out = SuggestionEngine.rank(candidates, profile, limit = 6, maxPerGenre = 3)
        val actionCount = out.take(4).count { it.genres.contains("Action") }
        assertThat(actionCount).isAtMost(3)
        assertThat(out.map { it.id }).contains("d1")
    }

    @Test
    fun `titles pushed aside by the cap still fill the end of the list`() {
        // Mieux vaut une page pleine qu'une page courte.
        val profile = mapOf("action" to 10.0)
        val candidates = (1..8).map { c("a$it", "Action") }
        val out = SuggestionEngine.rank(candidates, profile, limit = 8, maxPerGenre = 2)
        assertThat(out).hasSize(8)
        assertThat(out.map { it.id }.toSet()).hasSize(8)
    }

    @Test
    fun `without any history the best rated are shown`() {
        // Ne jamais rendre une page vide faute de profil.
        val out = SuggestionEngine.rank(
            candidates = listOf(c("bas", "X", rating = 3.0), c("haut", "Y", rating = 8.0)),
            profile = emptyMap(),
        )
        assertThat(out.map { it.id }).containsExactly("haut", "bas").inOrder()
    }

    @Test
    fun `duplicates and blank identifiers are removed`() {
        val out = SuggestionEngine.rank(
            candidates = listOf(c("a", "X"), c("a", "X"), c("", "X")),
            profile = mapOf("x" to 1.0),
        )
        assertThat(out.map { it.id }).containsExactly("a")
    }

    @Test
    fun `a candidate outside the profile is still proposed at the end`() {
        val profile = mapOf("action" to 5.0)
        val out = SuggestionEngine.rank(listOf(c("inconnu", "Western"), c("connu", "Action")), profile)
        assertThat(out.map { it.id }).containsExactly("connu", "inconnu").inOrder()
    }

    @Test
    fun `edge cases do not crash`() {
        assertThat(SuggestionEngine.rank(emptyList(), mapOf("a" to 1.0))).isEmpty()
        assertThat(SuggestionEngine.rank(listOf(c("a")), mapOf("x" to 1.0), limit = 0)).isEmpty()
        assertThat(SuggestionEngine.buildTasteProfile(emptyList())).isEmpty()
    }
}
