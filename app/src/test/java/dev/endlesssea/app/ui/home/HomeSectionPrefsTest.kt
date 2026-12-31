package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * §accueil (cahier des charges, section 1) : choix, ordre, ajout, suppression
 * et masquage des sections.
 */
class HomeSectionPrefsTest {

    private fun row(pkg: String, category: String, title: String = "$pkg/$category") =
        HomeRowUi(title = title, items = emptyList(), sourcePkg = pkg, category = category)

    private val rows = listOf(
        row("ext.a", "main", "Tendances"),
        row("ext.b", "main", "Nouveautés"),
        row("ext.c", "films", "Films"),
    )

    @Test
    fun `without any preference the rows are untouched`() {
        assertThat(HomeSectionPrefs.apply(rows, emptyMap())).isEqualTo(rows)
    }

    @Test
    fun `a disabled row disappears from home`() {
        val prefs = mapOf("ext.b:main" to HomeSectionPref(key = "ext.b:main", enabled = false))
        val result = HomeSectionPrefs.apply(rows, prefs)
        assertThat(result.map { it.sourcePkg }).containsExactly("ext.a", "ext.c").inOrder()
    }

    @Test
    fun `a custom title replaces the original one`() {
        val prefs = mapOf("ext.a:main" to HomeSectionPref(key = "ext.a:main", customTitle = "Mes tendances"))
        assertThat(HomeSectionPrefs.apply(rows, prefs).first().title).isEqualTo("Mes tendances")
        // Un titre vide ne doit pas effacer le titre d'origine.
        val blank = mapOf("ext.a:main" to HomeSectionPref(key = "ext.a:main", customTitle = "   "))
        assertThat(HomeSectionPrefs.apply(rows, blank).first().title).isEqualTo("Tendances")
    }

    @Test
    fun `rows follow the chosen order and unranked rows go last`() {
        val prefs = mapOf(
            "ext.c:films" to HomeSectionPref(key = "ext.c:films", order = 0),
            "ext.a:main" to HomeSectionPref(key = "ext.a:main", order = 1),
            // ext.b n'a pas de preference : il passe apres.
        )
        assertThat(HomeSectionPrefs.apply(rows, prefs).map { it.sourcePkg })
            .containsExactly("ext.c", "ext.a", "ext.b").inOrder()
    }

    @Test
    fun `equal ranks keep their arrival order so home does not jitter`() {
        val prefs = rows.associate { HomeSectionPrefs.keyOf(it) to HomeSectionPref(HomeSectionPrefs.keyOf(it), order = 5) }
        assertThat(HomeSectionPrefs.apply(rows, prefs).map { it.sourcePkg })
            .containsExactly("ext.a", "ext.b", "ext.c").inOrder()
    }

    @Test
    fun `reorder renumbers every visible row`() {
        val keys = rows.map { HomeSectionPrefs.keyOf(it) }
        val updated = HomeSectionPrefs.reorder(keys, emptyMap(), key = "ext.c:films", targetIndex = 0)
        assertThat(updated["ext.c:films"]?.order).isEqualTo(0)
        assertThat(updated["ext.a:main"]?.order).isEqualTo(1)
        assertThat(updated["ext.b:main"]?.order).isEqualTo(2)
        assertThat(HomeSectionPrefs.apply(rows, updated).map { it.sourcePkg })
            .containsExactly("ext.c", "ext.a", "ext.b").inOrder()
    }

    @Test
    fun `reorder ignores an unknown key instead of corrupting the order`() {
        val keys = rows.map { HomeSectionPrefs.keyOf(it) }
        assertThat(HomeSectionPrefs.reorder(keys, emptyMap(), key = "inconnu:main", targetIndex = 0)).isEmpty()
    }

    @Test
    fun `hero sources can be restricted row by row`() {
        val prefs = mapOf("ext.a:main" to HomeSectionPref(key = "ext.a:main", heroSource = false))
        assertThat(HomeSectionPrefs.heroSources(rows, prefs).map { it.sourcePkg })
            .containsExactly("ext.b", "ext.c").inOrder()
    }

    @Test
    fun `preferences survive a serialisation round trip`() {
        val prefs = mapOf(
            "ext.a:main" to HomeSectionPref("ext.a:main", customTitle = "Mes tendances", enabled = false, heroSource = false, order = 2),
            "ext.b:main" to HomeSectionPref("ext.b:main", order = 0),
        )
        assertThat(HomeSectionPrefs.fromJson(HomeSectionPrefs.toJson(prefs))).isEqualTo(prefs)
    }

    @Test
    fun `a corrupted setting never empties home`() {
        assertThat(HomeSectionPrefs.fromJson(null)).isEmpty()
        assertThat(HomeSectionPrefs.fromJson("")).isEmpty()
        assertThat(HomeSectionPrefs.fromJson("pas du json")).isEmpty()
        // Une entree sans cle est ignoree, les autres sont conservees.
        val partial = HomeSectionPrefs.fromJson("""[{"customTitle":"orpheline"},{"key":"ext.a:main","order":3}]""")
        assertThat(partial.keys).containsExactly("ext.a:main")
        assertThat(partial["ext.a:main"]?.order).isEqualTo(3)
    }

    @Test
    fun `a preference whose row vanished stays harmless and comes back later`() {
        val prefs = mapOf(
            "ext.disparue:main" to HomeSectionPref("ext.disparue:main", enabled = false),
            "ext.a:main" to HomeSectionPref("ext.a:main", order = 0),
        )
        // L'extension desinstallee n'empeche pas le reste de fonctionner...
        assertThat(HomeSectionPrefs.apply(rows, prefs).map { it.sourcePkg })
            .containsExactly("ext.a", "ext.b", "ext.c").inOrder()
        // ...et sa preference reprend effet si elle revient.
        val back = rows + row("ext.disparue", "main")
        assertThat(HomeSectionPrefs.apply(back, prefs).map { it.sourcePkg })
            .doesNotContain("ext.disparue")
    }
}
