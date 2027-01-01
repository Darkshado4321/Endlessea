package dev.endlesssea.app.ui.config

import dev.endlesssea.app.ui.styles.StyleFamilies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Garde le raccourci « interface calme » réellement sobre et fonctionnel. */
class UiCalmPresetTest {

    private val calm = requireNotNull(UiPresets.byId("builtin:lisible-calme"))

    @Test
    fun calmPresetCoversEveryVisibleContentSurface() {
        val expected = setOf(
            "surface", "navbar", "carousel", "card", "history", "details",
            "library", "player", "background", "home", "explore", "search",
            "downloads", "motion",
        )
        assertTrue(calm.choices.keys.containsAll(expected))
    }

    @Test
    fun calmPresetAvoidsDenseAndCinematicDefaults() {
        assertEquals("minimal", calm.choices["surface"])
        assertEquals("minimal", calm.choices["home"])
        assertEquals("minimal", calm.choices["carousel"])
        assertEquals("plain", calm.choices["background"])
        assertEquals("disabled", calm.choices["motion"])
        assertFalse(calm.choices.values.any { it == "cinematic" || it == "dense_grid" })
    }

    @Test
    fun everyCalmChoiceIsKnownByItsRegistryFamily() {
        calm.choices.forEach { (familyId, variantId) ->
            val family = StyleFamilies.byId(familyId)
            assertNotNull("Famille inconnue: $familyId", family)
            assertEquals(variantId, family!!.normalize(variantId))
        }
    }
}
