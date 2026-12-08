package dev.endlesssea.app.extensions

import dev.endlesssea.app.ui.extensions.formatByteSize
import dev.endlesssea.app.ui.extensions.packageFormatLabel
import dev.endlesssea.app.ui.settings.SettingsSearchIndex
import dev.endlesssea.extensions.api.manifest.RepoExtensionEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionCatalogHelpersTest {

    @Test
    fun `packageFormatLabel distinguishes esx and json packages`() {
        val esx = RepoExtensionEntry(
            id = "ext.one",
            name = "One",
            version = 1,
            versionName = "1.0",
            apiVersion = 1,
            apkUrl = "https://cdn.example/plugins/one.esx?v=1",
            sha256 = "",
        )
        val jsonUrl = RepoExtensionEntry(
            id = "ext.two",
            name = "Two",
            version = 1,
            versionName = "1.0",
            apiVersion = 1,
            apkUrl = "https://cdn.example/plugins/two.json",
            sha256 = "",
        )
        val declarativeKind = RepoExtensionEntry(
            id = "ext.three",
            name = "Three",
            version = 1,
            versionName = "1.0",
            apiVersion = 1,
            apkUrl = "https://cdn.example/plugins/three",
            sha256 = "",
            kind = "DECLARATIVE",
        )

        assertEquals(".esx", packageFormatLabel(esx))
        assertEquals(".json", packageFormatLabel(jsonUrl))
        assertEquals(".json", packageFormatLabel(declarativeKind))
    }

    @Test
    fun `formatByteSize formats kilobytes and megabytes cleanly`() {
        assertNull(formatByteSize(0L))
        assertEquals("512 Ko", formatByteSize(512L * 1024L))
        assertEquals("2.5 Mo", formatByteSize((2.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `ExtensionVersions detects newer semver integer or sha updates`() {
        assertTrue(ExtensionVersions.isNewer(1, "1.0.0", 2, "1.1.0"))
        assertTrue(ExtensionVersions.isNewer(1, "1.0.0", 1, "1.0.0", "abc", "def"))
        assertFalse(ExtensionVersions.isNewer(2, "1.2.0", 2, "1.2.0", "abc", "abc"))
    }

    @Test
    fun `ExtensionAddress identifies direct esx URLs and derives GitHub index candidates`() {
        assertTrue(ExtensionAddress.isDirectPackage("https://example.org/release/stream.esx?download=1"))
        assertFalse(ExtensionAddress.isDirectPackage("https://github.com/org/extensions"))

        val candidates = ExtensionAddress.indexCandidates("https://github.com/org/extensions")
        assertTrue(candidates.any { it.endsWith("/main/index.json") })
        assertTrue(candidates.any { it.endsWith("/releases/latest/download/index.json") })
    }

    @Test
    fun `SettingsSearchIndex finds repository and storage reset settings`() {
        val repoHits = SettingsSearchIndex.search(".esx")
        assertTrue(repoHits.any { it.doorId == "sources" })

        val storageHits = SettingsSearchIndex.search("reinitialiser dossier")
        assertTrue(storageHits.any { it.doorId == "downloads" })
    }
}
