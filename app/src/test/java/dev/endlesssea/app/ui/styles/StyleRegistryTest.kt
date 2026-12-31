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
    fun `history and navbar families match their persisted identifiers`() {
        // Valeurs acceptees jusqu'ici par AppPrefs.setHistoryCardStyle.
        assertThat(StyleFamilies.HISTORY.ids).containsExactly("regular", "frosted", "bootiful", "cinematic").inOrder()
        assertThat(StyleFamilies.HISTORY.normalize(null)).isEqualTo("bootiful")
        // setNavBarStyle ne validait rien : le registre doit refuser l'inconnu.
        assertThat(StyleFamilies.NAVBAR.ids).containsExactly("classic", "dynamic", "reference").inOrder()
        assertThat(StyleFamilies.NAVBAR.normalize("n'importe quoi")).isEqualTo("classic")
    }

    @Test
    fun `labels shown to users are unchanged`() {
        // Ces textes etaient deja affiches avant le registre. Les modifier
        // changerait l'interface sous les yeux des utilisateurs et casserait
        // les traductions : le test les verrouille.
        assertThat(StyleFamilies.CARDS.definition("portrait").label).isEqualTo("Portrait net")
        assertThat(StyleFamilies.CARDS.definition("exotic").label).isEqualTo("Vitrine")
        assertThat(StyleFamilies.CARDS.definition("cover").label).isEqualTo("Affiches seules")
        assertThat(StyleFamilies.HISTORY.definition("bootiful").label).isEqualTo("Affiche immersive")
        assertThat(StyleFamilies.NAVBAR.definition("reference").label).isEqualTo("Pilule flottante")
    }

    @Test
    fun `choice options keep the registry order`() {
        with(StyleFamilies) {
            val options = StyleFamilies.CARDS.asChoiceOptions()
            assertThat(options.map { it.first }).isEqualTo(StyleFamilies.CARDS.ids)
            assertThat(options.all { it.second.isNotEmpty() && it.third.isNotEmpty() }).isTrue()
        }
    }

    @Test
    fun `the carousel family uses the persisted identifiers`() {
        // La preference enregistre « classic », pas « classique ».
        assertThat(StyleFamilies.CAROUSEL.ids).containsExactly(
            "classic", "portrait", "affiches", "cloudstream", "nuvio", "zangetsu", "glass", "showcase", "showcase_clean",
        ).inOrder()
        assertThat(StyleFamilies.CAROUSEL.normalize(null)).isEqualTo("classic")
    }

    @Test
    fun `hero and history expose glass treatments without product reference names`() {
        assertThat(StyleFamilies.CAROUSEL.ids).contains("glass")
        assertThat(StyleFamilies.HISTORY.ids).contains("frosted")
        assertThat(StyleFamilies.HISTORY.ids).contains("cinematic")
        val visibleHeroCopy = StyleFamilies.CAROUSEL.styles
            .flatMap { listOf(it.label, it.description) }
            .joinToString(" ")
            .lowercase()
        assertThat(visibleHeroCopy).doesNotContain("cloudstream")
        assertThat(visibleHeroCopy).doesNotContain("nuvio")
        assertThat(visibleHeroCopy).doesNotContain("zangetsu")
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
