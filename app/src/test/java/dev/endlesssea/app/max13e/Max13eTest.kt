package dev.endlesssea.app.max13e

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Chantier 13-E : logique pure (matériaux, aide paramètres, bilan). */
class Max13eTest {

    @Test
    fun materialsAreDistinctAndBounded() {
        assertEquals(Materials.all.size, Materials.all.map { it.id }.distinct().size)
        Materials.all.forEach { preset ->
            assertEquals(preset.snapshot.coerced(), preset.snapshot)
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.description.length <= 110)
        }
    }

    @Test
    fun ecoAndAmoledAreCheaperAndMoreReadableThanNeon() {
        val neon = MaterialCosting.of(Materials.byId("neon")!!.snapshot)
        val eco = MaterialCosting.of(Materials.byId("eco")!!.snapshot)
        val lisible = MaterialCosting.of(Materials.byId("lisible")!!.snapshot)
        assertTrue(eco.gpu < neon.gpu)
        assertTrue(lisible.readability > neon.readability)
    }

    @Test
    fun fallbacksReallyReduceCostAndRaiseReadability() {
        val neon = Materials.byId("neon")!!.snapshot
        val light = MaterialGuard.fallback(neon, MaterialFallback.PERFORMANCE)
        assertTrue(MaterialCosting.of(light).gpu < MaterialCosting.of(neon).gpu)
        assertTrue(!light.bloom && !light.translucentNav)
        val readable = MaterialGuard.fallback(neon, MaterialFallback.CONTRAST)
        assertTrue(MaterialCosting.of(readable).readability > MaterialCosting.of(neon).readability)
        assertEquals(0, readable.liquid)
        assertTrue(readable.glassScrim >= 70)
        val calm = MaterialGuard.fallback(neon, MaterialFallback.REDUCED_MOTION)
        assertTrue(!calm.animations)
        assertEquals(neon.liquid, calm.liquid)
    }

    @Test
    fun diffIsEmptyForSameAndNamesChanges() {
        val a = Materials.byId("depoli")!!.snapshot
        assertTrue(MaterialDiff.between(a, a).isEmpty())
        val diff = MaterialDiff.between(a, Materials.byId("neon")!!.snapshot)
        assertTrue(diff.any { it.label == "Reflet liquide" })
        assertTrue(diff.all { it.before != it.after })
    }

    @Test
    fun matchingDetectsExactMaterialOnly() {
        val eco = Materials.byId("eco")!!.snapshot
        assertEquals("eco", Materials.matching(eco)?.id)
        assertNull(Materials.matching(eco.copy(liquid = 33)))
    }

    @Test
    fun contrastMathMatchesWcagAnchors() {
        assertTrue(ContrastMath.ratio(0xFFFFFFFFL, 0xFF000000L) > 20.0)
        assertEquals(1.0, ContrastMath.ratio(0xFF808080L, 0xFF808080L), 0.001)
        // Texte blanc sur affiche claire : le scrim fort sauve la lisibilité.
        val weak = ContrastMath.whiteTextRatioOnGlass(0xFFF2F2F2L, glassOverlay = 16, glassScrim = 10)
        val strong = ContrastMath.whiteTextRatioOnGlass(0xFFF2F2F2L, glassOverlay = 4, glassScrim = 72)
        assertTrue(weak < 4.5)
        assertTrue(strong >= 4.5)
    }

    @Test
    fun synonymsExpandSimpleWords() {
        assertTrue(SettingsSynonyms.expand("nuit").contains("amoled"))
        assertTrue(SettingsSynonyms.expand("son").contains("audio"))
        assertTrue(SettingsSynonyms.expand("verre").contains("glass"))
        assertEquals(listOf("wifi"), SettingsSynonyms.expand("wifi"))
    }

    @Test
    fun fuzzySuggestsCloseWordOnly() {
        val vocab = listOf("sous-titres", "sauvegarde", "theme", "extensions")
        assertEquals("sauvegarde", SettingsFuzzy.suggest("sauvegard", vocab))
        assertNull(SettingsFuzzy.suggest("zzzzzz", vocab))
        assertNull(SettingsFuzzy.suggest("abc", vocab))
    }

    @Test
    fun recentsAreBoundedAndDeduplicated() {
        var raw: String? = null
        listOf("look", "playback", "look", "data", "sources", "library").forEach {
            raw = RecentSettings.push(raw, it)
        }
        assertEquals(listOf("library", "sources", "data", "look"), RecentSettings.decode(raw))
        assertEquals(emptyList<String>(), RecentSettings.decode(null))
    }

    @Test
    fun bilanCountsAndProblems() {
        val bilan = ExtensionsInsight.bilan(
            installed = listOf(
                InstalledFact("a", "Alpha", enabled = true, hasUpdate = true, hasError = false, originKnown = true),
                InstalledFact("b", "Beta", enabled = false, hasUpdate = false, hasError = true, originKnown = false),
            ),
            catalog = listOf(
                CatalogFact("a", "Alpha", "Depot Un", version = 2, sha256 = "x"),
                CatalogFact("a", "Alpha", "Depot Deux", version = 3, sha256 = "y"),
                CatalogFact("c", "Gamma", "Depot Un", version = 1, sha256 = "z"),
            ),
            repoCount = 2,
            priorityOrder = listOf("a", "absente"),
        )
        assertEquals(2, bilan.installed)
        assertEquals(1, bilan.active)
        assertEquals(1, bilan.updates)
        assertEquals(1, bilan.errors)
        assertEquals(1, bilan.orphaned)
        assertEquals(1, bilan.stalePriority)
        assertEquals(1, bilan.conflicts.size)
        assertTrue(bilan.summary().contains("mise"))
        assertTrue(bilan.problems().any { it.contains("plusieurs dépôts") })
    }

    @Test
    fun extensionOriginDistinguishesLocalInstallFromRemovedRepository() {
        val configured = setOf("https://example.org/repo/")

        assertTrue(ExtensionsInsight.originKnown(null, configured, listedNow = false))
        assertTrue(
            ExtensionsInsight.originKnown(
                "https://example.org/repo?token=old",
                configured,
                listedNow = false,
            ),
        )
        assertTrue(
            ExtensionsInsight.originKnown(
                "https://removed.example/repo",
                emptySet(),
                listedNow = true,
            ),
        )
        assertFalse(
            ExtensionsInsight.originKnown(
                "https://removed.example/repo",
                configured,
                listedNow = false,
            ),
        )
    }

    @Test
    fun exportStripsSecretsFromRepoUrls() {
        val text = ExtensionsInsight.exportList(
            installed = listOf(Triple("Alpha", "1.2", true)),
            repoUrls = listOf("https://user:pass@example.org/repo.json?token=secret#x"),
        )
        assertTrue(text.contains("https://example.org/repo.json"))
        assertTrue(!text.contains("secret"))
        assertTrue(!text.contains("user:pass"))
    }

    @Test
    fun permissionsInSimpleWords() {
        assertEquals("Accès à Internet", ExtensionsInsight.permissionLabel("INTERNET"))
        assertEquals("CUSTOM_X", ExtensionsInsight.permissionLabel("CUSTOM_X"))
        assertTrue(ExtensionsInsight.permissionsSummary(emptyList()).contains("aucune"))
        assertNotNull(ExtensionsInsight.permissionsSummary(listOf("INTERNET", "INTERNET")))
    }
}
