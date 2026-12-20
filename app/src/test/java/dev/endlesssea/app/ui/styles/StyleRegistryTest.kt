package dev.endlesssea.app.ui.styles

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.di.AppPrefPalettes
import org.junit.Test

class StyleRegistryTest {

    @Test
    fun `the card family matches the values already persisted`() {
        // Si ces deux listes divergent, un utilisateur voit son style de carte
        // se reinitialiser a la mise a jour. Le test verrouille l'egalite.
        assertThat(StyleFamilies.CARDS.ids).containsExactlyElementsIn(AppPrefPalettes.CARD_STYLES).inOrder()
    }

    @Test
    fun `the registry agrees with the old card migration on every input`() {
        val inputs = AppPrefPalettes.CARD_STYLES +
            listOf("detail", "saikou", "poster", "minimal", "inconnu", "", "  ")
        for (v in inputs) {
            assertThat(StyleFamilies.CARDS.normalize(v)).isEqualTo(AppPrefPalettes.migrateCardStyle(v))
        }
        assertThat(StyleFamilies.CARDS.normalize(null)).isEqualTo(AppPrefPalettes.migrateCardStyle(null))
    }

    @Test
    fun `the carousel family uses the persisted identifiers`() {
        // La preference enregistre « classic », pas « classique ».
        assertThat(StyleFamilies.CAROUSEL.ids).containsExactly("classic", "portrait", "affiches").inOrder()
        assertThat(StyleFamilies.CAROUSEL.normalize(null)).isEqualTo("classic")
    }

    @Test
    fun `normalize never returns an unknown identifier`() {
        for (family in StyleFamilies.all) {
            for (v in listOf(null, "", "   ", "n'existe pas", "PORTRAIT")) {
                assertThat(family.ids).contains(family.normalize(v))
            }
        }
    }

    @Test
    fun `normalize trims whitespace`() {
        assertThat(StyleFamilies.CARDS.normalize("  list  ")).isEqualTo("list")
    }

    @Test
    fun `definition is always resolvable and labelled`() {
        for (family in StyleFamilies.all) {
            for (id in family.ids) {
                val d = family.definition(id)
                assertThat(d.id).isEqualTo(id)
                assertThat(d.label).isNotEmpty()
                assertThat(d.description).isNotEmpty()
            }
            assertThat(family.definition("inconnu").id).isEqualTo(family.defaultId)
        }
    }

    @Test
    fun `next cycles through every style and comes back`() {
        val family = StyleFamilies.CARDS
        var id = family.defaultId
        val seen = mutableListOf(id)
        repeat(family.ids.size - 1) {
            id = family.next(id)
            seen += id
        }
        assertThat(seen).containsExactlyElementsIn(family.ids)
        assertThat(family.next(id)).isEqualTo(family.defaultId)
    }

    @Test
    fun `families have distinct keys`() {
        val keys = StyleFamilies.all.map { it.prefKey() }
        assertThat(keys).containsNoDuplicates()
        assertThat(StyleFamilies.byId("card")).isNotNull()
        assertThat(StyleFamilies.byId("inconnue")).isNull()
    }
}
