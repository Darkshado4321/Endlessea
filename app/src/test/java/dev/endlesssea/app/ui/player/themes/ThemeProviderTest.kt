package dev.endlesssea.app.ui.player.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeProviderTest {
    @Test fun savedLegacyIdsMigrateToTheEssentialLayout() {
        listOf("default", "zen", "orbit", "compactbar", "neonframe", "split", "floating")
            .forEach { oldId ->
                assertEquals("cinema", ThemeProvider.migrate(oldId))
                assertSame(CinemaTheme, ThemeProvider.of(oldId))
            }
        listOf(null, "unknown").forEach { oldId ->
            assertEquals("epure", ThemeProvider.migrate(oldId))
            assertSame(EpureTheme, ThemeProvider.of(oldId))
        }
    }

    /**
     * Le contrat a change : le registre portait un seul habillage, il en
     * porte desormais deux. On verifie que chaque identifiant inscrit rend
     * bien SON habillage — une table ou deux cles pointeraient sur le meme
     * objet redonnerait le faux choix d'avant.
     */
    @Test fun registeredPlayerThemesResolveToTheirOwnLayout() {
        // §es-092 tranche 3 + tranche 14-J : neuf habillages maintenus.
        assertEquals(
            listOf(
                "cinema", "epure", "minimal_gestes", "pro", "liquide_verre", "tv_focus",
                "cinematique", "minimal", "gestes",
            ),
            ThemeProvider.all.keys.toList(),
        )
        assertSame(CinemaTheme, ThemeProvider.of("cinema"))
        assertSame(EpureTheme, ThemeProvider.of("epure"))
        assertSame(MinimalGestesTheme, ThemeProvider.of("minimal_gestes"))
        assertSame(ProTheme, ThemeProvider.of("pro"))
        assertSame(LiquideVerreTheme, ThemeProvider.of("liquide_verre"))
        assertSame(TvFocusTheme, ThemeProvider.of("tv_focus"))
        assertSame(CinematiqueTheme, ThemeProvider.of("cinematique"))
        assertSame(MinimalTheme, ThemeProvider.of("minimal"))
        assertSame(GestesTheme, ThemeProvider.of("gestes"))
        ThemeProvider.all.keys.forEach { id ->
            assertEquals(id, ThemeProvider.migrate(id))
        }
        ThemeProvider.all.forEach { (id, theme) -> assertEquals(id, theme.id) }
    }

    /** Deux habillages ne doivent pas porter le meme libelle affiche. */
    @Test fun playerThemeLabelsAreDistinct() {
        val labels = ThemeProvider.all.values.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun legacyBackupIdsRemainRecognizedAndUnknownIdsDoNot() {
        listOf("default", "zen", "orbit", "compactbar", "neonframe", "split", "floating").forEach {
            assertTrue(dev.endlesssea.app.di.AppPrefs.isKnownPlayerTheme(it))
            assertEquals("cinema", dev.endlesssea.app.di.AppPrefs.migratePlayerTheme(it))
        }
        assertFalse(dev.endlesssea.app.di.AppPrefs.isKnownPlayerTheme("made-up"))
        assertEquals("epure", dev.endlesssea.app.di.AppPrefs.migratePlayerTheme(null))
    }
}
