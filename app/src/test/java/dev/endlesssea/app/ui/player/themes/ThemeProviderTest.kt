package dev.endlesssea.app.ui.player.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeProviderTest {
    @Test fun savedLegacyIdsMigrateToTheModernLayout() {
        listOf(null, "default", "zen", "orbit", "compactbar", "neonframe", "split", "floating", "unknown")
            .forEach { oldId ->
                assertEquals("modern", ThemeProvider.migrate(oldId))
                assertSame(ModernStreamingTheme, ThemeProvider.of(oldId))
            }
    }

    @Test fun registeredPlayerThemesResolveToTheirOwnLayout() {
        assertEquals(listOf("modern", "cinema", "epure"), ThemeProvider.all.keys.toList())
        assertSame(ModernStreamingTheme, ThemeProvider.of("modern"))
        assertSame(CinemaTheme, ThemeProvider.of("cinema"))
        assertSame(EpureTheme, ThemeProvider.of("epure"))
        assertEquals("modern", ThemeProvider.migrate("modern"))
        assertEquals("cinema", ThemeProvider.migrate("cinema"))
        assertEquals("epure", ThemeProvider.migrate("epure"))
        ThemeProvider.all.forEach { (id, theme) -> assertEquals(id, theme.id) }
    }

    @Test fun playerThemeLabelsAreDistinct() {
        val labels = ThemeProvider.all.values.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun legacyBackupIdsRemainRecognizedAndUnknownIdsDoNot() {
        listOf("default", "zen", "orbit", "compactbar", "neonframe", "split", "floating").forEach {
            assertTrue(dev.endlesssea.app.di.AppPrefs.isKnownPlayerTheme(it))
            assertEquals("modern", dev.endlesssea.app.di.AppPrefs.migratePlayerTheme(it))
        }
        assertFalse(dev.endlesssea.app.di.AppPrefs.isKnownPlayerTheme("made-up"))
        assertEquals("modern", dev.endlesssea.app.di.AppPrefs.migratePlayerTheme(null))
    }
}
