package dev.endlesssea.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hiérarchie unique des catégories de réglages (chantier I). */
class SettingsCatalogTest {

    private fun ids(groups: List<Pair<String, List<SettingsCategoryMeta>>>) =
        groups.flatMap { (_, cats) -> cats.map { it.id } }

    @Test
    fun completeModeShowsEveryCategoryOnce() {
        val groups = SettingsCatalog.groupedVisible(essentialOnly = false, query = "")
        assertEquals(SettingsCatalog.categories.map { it.id }.toSet(), ids(groups).toSet())
        assertEquals(ids(groups).size, ids(groups).distinct().size)
        assertEquals(SettingsCatalog.groupOrder, groups.map { it.first })
    }

    @Test
    fun simpleModeOnlyFiltersTheSameList() {
        val groups = SettingsCatalog.groupedVisible(essentialOnly = true, query = "")
        assertEquals(
            setOf("playback", "downloads", "look", "interface", "sources", "data"),
            ids(groups).toSet(),
        )
        // Aucune catégorie fusionnée/renommée : mêmes ids, mêmes titres.
        groups.flatMap { it.second }.forEach { cat ->
            assertEquals(SettingsCatalog.category(cat.id), cat)
        }
    }

    @Test
    fun searchSeesHiddenCategoriesEvenInSimpleMode() {
        val groups = SettingsCatalog.groupedVisible(essentialOnly = true, query = "bibliothèque")
        assertEquals(listOf("library"), ids(groups))

        val restore = SettingsCatalog.groupedVisible(essentialOnly = true, query = "restaurer preset")
        assertEquals(listOf("interface"), ids(restore))
    }

    @Test
    fun breadcrumbNamesGroupAndCategory() {
        assertEquals("Au quotidien · Lecteur vidéo", SettingsCatalog.breadcrumb("playback"))
        assertEquals("inconnu", SettingsCatalog.breadcrumb("inconnu"))
    }

    @Test
    fun everyCategoryHasShortDescriptionAndDefaultSubPart() {
        SettingsCatalog.categories.forEach { cat ->
            assertTrue(cat.description.isNotBlank())
            assertTrue(cat.description.length <= 80)
            assertTrue(cat.defaultSubPart.isNotBlank())
            assertTrue(cat.group in SettingsCatalog.groupOrder)
        }
    }
}
