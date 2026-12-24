package dev.endlesssea.app.di

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * §chantier-L — normalisations des préférences additives branchées.
 * Écrit, non lancé (sans compilation, consigne du chantier).
 */
class ChantierLIntegrationTest {

    @Test
    fun `spoiler level inconnu retombe sur OFF`() {
        assertEquals("OFF", normalizeSpoilerLevel(null))
        assertEquals("OFF", normalizeSpoilerLevel("nimporte"))
        assertEquals("STRICT", normalizeSpoilerLevel("strict"))
        assertEquals("FORTRESS", normalizeSpoilerLevel("FORTRESS"))
    }

    @Test
    fun `for you place historique ramene a library`() {
        assertEquals("library", normalizeForYouPlace("home"))
        assertEquals("library", normalizeForYouPlace("both"))
        assertEquals("library", normalizeForYouPlace(null))
        assertEquals("off", normalizeForYouPlace("off"))
    }
}
