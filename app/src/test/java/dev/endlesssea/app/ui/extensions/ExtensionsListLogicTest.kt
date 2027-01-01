package dev.endlesssea.app.ui.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logique pure de la liste des extensions (chantier I). */
class ExtensionsListLogicTest {

    private fun installed(
        pkg: String,
        name: String,
        enabled: Boolean = true,
        update: Boolean = false,
        error: Boolean = false,
        health: ExtensionHealth = ExtensionHealth.UNKNOWN,
        priority: Int? = null,
        format: String = ".js",
        langs: List<String> = listOf("fr"),
    ) = InstalledExtensionFacts(
        pkg = pkg, name = name, enabled = enabled, hasUpdate = update,
        hasError = error, health = health, priorityIndex = priority,
        format = format, languages = langs,
    )

    private val sample = listOf(
        installed("b", "Bêta", priority = 1, health = ExtensionHealth.DEGRADED),
        installed("a", "Alpha", priority = 0, health = ExtensionHealth.HEALTHY, update = true),
        installed("c", "Charlie", enabled = false, error = true, health = ExtensionHealth.DOWN),
        installed("d", "Delta", format = ".esx", langs = listOf("en")),
    )

    private fun pkgs(items: List<InstalledExtensionFacts>) = items.map { it.pkg }

    @Test
    fun prioritySortPutsRankedFirstThenName() {
        val out = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.PRIORITY,
        )
        assertEquals(listOf("a", "b", "c", "d"), pkgs(out))
    }

    @Test
    fun nameSortIsAccentInsensitive() {
        val out = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.NAME,
        )
        assertEquals(listOf("a", "b", "c", "d"), pkgs(out))
        assertTrue(ExtensionsListLogic.matchesQuery("beta", "Bêta"))
    }

    @Test
    fun filtersCombine() {
        val disabled = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.DISABLED, PackageFormatFilter.ALL, null, "",
            ExtensionSort.NAME,
        )
        assertEquals(listOf("c"), pkgs(disabled))

        val errors = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ERRORS, PackageFormatFilter.ALL, null, "",
            ExtensionSort.NAME,
        )
        assertEquals(listOf("c"), pkgs(errors))

        val esxEn = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ESX, "en", "",
            ExtensionSort.NAME,
        )
        assertEquals(listOf("d"), pkgs(esxEn))

        val query = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "alp",
            ExtensionSort.NAME,
        )
        assertEquals(listOf("a"), pkgs(query))
    }

    @Test
    fun savedLanguagesAlsoFilterInstalledSources() {
        val englishOnly = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.NAME, savedLanguages = setOf("en"),
        )
        assertEquals(listOf("d"), pkgs(englishOnly))

        val undeclaredLanguage = installed("u", "Unknown", langs = emptyList())
        val withUnknown = ExtensionsListLogic.filterAndSortInstalled(
            sample + undeclaredLanguage, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.NAME, savedLanguages = setOf("en"),
        )
        assertEquals(listOf("d", "u"), pkgs(withUnknown))
    }

    @Test
    fun healthAndUpdatesSorts() {
        val byHealth = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.HEALTH,
        )
        assertEquals("a", byHealth.first().pkg)
        assertEquals("c", byHealth.last().pkg)

        val byUpdates = ExtensionsListLogic.filterAndSortInstalled(
            sample, InstalledFilter.ALL, PackageFormatFilter.ALL, null, "",
            ExtensionSort.UPDATES_FIRST,
        )
        assertEquals("a", byUpdates.first().pkg)
    }

    @Test
    fun catalogFiltersAndSavedLanguages() {
        val catalog = listOf(
            CatalogExtensionFacts("x", "repo1", "Xray", installed = true, installedEnabled = true),
            CatalogExtensionFacts("y", "repo1", "Yankee", hasUpdate = true, installed = true),
            CatalogExtensionFacts("z", "repo2", "Zoulou", languages = listOf("en")),
            CatalogExtensionFacts("w", "repo2", "Whisky", languages = emptyList()),
        )
        val available = ExtensionsListLogic.filterAndSortCatalog(
            catalog, RepoCatalogFilter.AVAILABLE, PackageFormatFilter.ALL,
            null, emptySet(), "", ExtensionSort.NAME,
        )
        assertEquals(listOf("w", "z"), available.map { it.id })

        // Langues sauvegardées {fr} : l'entrée sans langue passe, l'anglaise non.
        val frOnly = ExtensionsListLogic.filterAndSortCatalog(
            catalog, RepoCatalogFilter.ALL, PackageFormatFilter.ALL,
            null, setOf("fr"), "", ExtensionSort.NAME,
        )
        assertEquals(listOf("w", "x", "y"), frOnly.map { it.id })
    }

    @Test
    fun emptyReasons() {
        assertEquals(
            ExtensionsEmptyReason.NOTHING_INSTALLED,
            ExtensionsListLogic.installedEmptyReason(totalInstalled = 0, shown = 0),
        )
        assertEquals(
            ExtensionsEmptyReason.FILTERED_OUT,
            ExtensionsListLogic.installedEmptyReason(totalInstalled = 3, shown = 0),
        )
        assertNull(ExtensionsListLogic.installedEmptyReason(totalInstalled = 3, shown = 1))

        assertEquals(
            ExtensionsEmptyReason.NO_REPO,
            ExtensionsListLogic.catalogEmptyReason(0, 0, 0, selectedRepoHasError = false),
        )
        assertEquals(
            ExtensionsEmptyReason.REPO_ERROR,
            ExtensionsListLogic.catalogEmptyReason(1, 0, 0, selectedRepoHasError = true),
        )
        assertEquals(
            ExtensionsEmptyReason.EMPTY_CATALOG,
            ExtensionsListLogic.catalogEmptyReason(1, 0, 0, selectedRepoHasError = false),
        )
        assertEquals(
            ExtensionsEmptyReason.FILTERED_OUT,
            ExtensionsListLogic.catalogEmptyReason(1, 5, 0, selectedRepoHasError = false),
        )
        assertNull(
            ExtensionsListLogic.catalogEmptyReason(1, 5, 2, selectedRepoHasError = false),
        )
    }

    @Test
    fun labels() {
        assertEquals("Priorité 1", ExtensionsListLogic.priorityLabel(0))
        assertEquals("Non classée", ExtensionsListLogic.priorityLabel(null))
        assertEquals(
            "3/5 actives · 1 mise(s) à jour · 2 en erreur",
            ExtensionsListLogic.summaryLabel(active = 3, total = 5, updates = 1, errors = 2),
        )
        assertEquals("0/0 actives", ExtensionsListLogic.summaryLabel(0, 0, 0, 0))
    }
}
