package dev.endlesssea.app.ui.home

import com.google.common.truth.Truth.assertThat
import dev.endlesssea.app.ui.search.SearchItemUi
import org.junit.Test

/** ES-031 : renommage et `heroSource` branchés, limite ≤ 2 sources. */
class HomeHeroSourcesTest {

    private fun row(pkg: String, category: String = "main") = HomeRowUi(
        title = "$pkg/$category",
        items = listOf(SearchItemUi(id = "$pkg:$category:1", title = "Titre $pkg")),
        sourcePkg = pkg,
        category = category,
    )

    private val rows = listOf(row("ext.a"), row("ext.b"), row("ext.c"))

    @Test
    fun `hero is capped at two distinct sources by default`() {
        val hero = HomeSectionPrefs.heroRows(rows, emptyMap())
        assertThat(hero.map { it.sourcePkg }).containsExactly("ext.a", "ext.b").inOrder()
    }

    @Test
    fun `disabling a hero source promotes the next one`() {
        val prefs = HomeSectionPrefs.withHeroSource(emptyMap(), "ext.a:main", enabled = false)
        val hero = HomeSectionPrefs.heroRows(rows, prefs)
        assertThat(hero.map { it.sourcePkg }).containsExactly("ext.b", "ext.c").inOrder()
    }

    @Test
    fun `several categories of one source count once`() {
        val many = listOf(row("ext.a", "films"), row("ext.a", "series"), row("ext.b"), row("ext.c"))
        val hero = HomeSectionPrefs.heroRows(many, emptyMap())
        assertThat(hero.map { it.sourcePkg })
            .containsExactly("ext.a", "ext.a", "ext.b").inOrder()
    }

    @Test
    fun `hidden rows never feed the hero`() {
        val prefs = mapOf("ext.a:main" to HomeSectionPref(key = "ext.a:main", enabled = false))
        val hero = HomeSectionPrefs.heroRows(rows, prefs)
        assertThat(hero.map { it.sourcePkg }).containsExactly("ext.b", "ext.c").inOrder()
    }

    @Test
    fun `hero follows the user row order`() {
        val prefs = mapOf(
            "ext.c:main" to HomeSectionPref(key = "ext.c:main", order = 0),
            "ext.a:main" to HomeSectionPref(key = "ext.a:main", order = 1),
        )
        val hero = HomeSectionPrefs.heroRows(rows, prefs)
        assertThat(hero.map { it.sourcePkg }).containsExactly("ext.c", "ext.a").inOrder()
    }

    @Test
    fun `all hero sources off means an empty hero, not a silent fallback`() {
        var prefs = emptyMap<String, HomeSectionPref>()
        for (r in rows) {
            prefs = HomeSectionPrefs.withHeroSource(prefs, HomeSectionPrefs.keyOf(r), false)
        }
        assertThat(HomeSectionPrefs.heroRows(rows, prefs)).isEmpty()
    }

    @Test
    fun `toggling hero preserves rename order and visibility`() {
        val before = mapOf(
            "ext.a:main" to HomeSectionPref(
                key = "ext.a:main", customTitle = "Mes films", enabled = true, order = 3,
            ),
        )
        val after = HomeSectionPrefs.withHeroSource(before, "ext.a:main", enabled = false)
        val pref = after.getValue("ext.a:main")
        assertThat(pref.heroSource).isFalse()
        assertThat(pref.customTitle).isEqualTo("Mes films")
        assertThat(pref.order).isEqualTo(3)
        // Et le tout survit à la sérialisation existante.
        assertThat(HomeSectionPrefs.fromJson(HomeSectionPrefs.toJson(after))).isEqualTo(after)
    }

    @Test
    fun `featured uses hero rows and respects an all-off choice`() {
        val state = HomeUiState(remoteRows = rows, loading = false)
        assertThat(state.featured.map { it.id })
            .containsExactly("ext.a:main:1", "ext.b:main:1").inOrder()

        var prefs = emptyMap<String, HomeSectionPref>()
        for (r in rows) {
            prefs = HomeSectionPrefs.withHeroSource(prefs, HomeSectionPrefs.keyOf(r), false)
        }
        assertThat(state.copy(sectionPrefs = prefs).featured).isEmpty()
    }

    @Test
    fun `rename is trimmed and bounded, blank restores the original`() {
        assertThat(HomeSectionPrefs.sanitizeTitle("  Mes films  ")).isEqualTo("Mes films")
        assertThat(HomeSectionPrefs.sanitizeTitle("   ")).isEmpty()
        assertThat(HomeSectionPrefs.sanitizeTitle("x".repeat(200)).length)
            .isEqualTo(HomeSectionPrefs.MAX_CUSTOM_TITLE)
    }
}
