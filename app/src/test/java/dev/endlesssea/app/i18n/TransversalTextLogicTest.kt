package dev.endlesssea.app.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tranche 15 F : pluriels « (s) », gabarits interpolés, compteurs. */
class TransversalTextLogicTest {

    @Test
    fun `pluriel francais selon le nombre dans la phrase`() {
        assertEquals(
            "1 épisode hors-ligne",
            TransversalTextLogic.resolvePlurals("1 épisode(s) hors-ligne", false),
        )
        assertEquals(
            "3 épisodes hors-ligne",
            TransversalTextLogic.resolvePlurals("3 épisode(s) hors-ligne", false),
        )
        assertEquals(
            "0 résultat masqué par vos mots bloqués",
            TransversalTextLogic.resolvePlurals(
                "0 résultat(s) masqué(s) par vos mots bloqués", false,
            ),
        )
        assertEquals(
            "2 résultats masqués par vos mots bloqués",
            TransversalTextLogic.resolvePlurals(
                "2 résultat(s) masqué(s) par vos mots bloqués", false,
            ),
        )
    }

    @Test
    fun `pluriel anglais et cas particuliers`() {
        assertEquals(
            "1 episode to watch",
            TransversalTextLogic.resolvePlurals("1 episode(s) to watch", true),
        )
        assertEquals(
            "0 episodes to watch",
            TransversalTextLogic.resolvePlurals("0 episode(s) to watch", true),
        )
        assertEquals(
            "3 entries",
            TransversalTextLogic.resolvePlurals("3 entry(s)", true),
        )
    }

    @Test
    fun `sans nombre et http inchanges`() {
        assertEquals(
            "résultat(s)",
            TransversalTextLogic.resolvePlurals("résultat(s)", false),
        )
        assertEquals(
            "Adresse http(s) requise",
            TransversalTextLogic.resolvePlurals("Adresse http(s) requise", false),
        )
        assertEquals(
            "2 adresses http(s)",
            TransversalTextLogic.resolvePlurals("2 adresses http(s)", false),
        )
    }

    @Test
    fun `chaque marqueur suit son propre nombre`() {
        assertEquals(
            "Appliqué : 1 tâche × 4 segments = 4 connexions",
            TransversalTextLogic.resolvePlurals(
                "Appliqué : 1 tâche(s) × 4 segment(s) = 4 connexions", false,
            ),
        )
    }

    @Test
    fun `gabarit interpole`() {
        val templates = listOf(
            "Tout reprendre (§)" to "Resume all (§)",
            "Aucun réglage ne correspond à « § »." to "No setting matches “§”.",
        )
        assertEquals(
            "Resume all (3)",
            TransversalTextLogic.applyTemplate("Tout reprendre (3)", templates),
        )
        assertEquals(
            "No setting matches “wifi”.",
            TransversalTextLogic.applyTemplate(
                "Aucun réglage ne correspond à « wifi ».", templates,
            ),
        )
        assertNull(TransversalTextLogic.applyTemplate("Autre phrase", templates))
    }

    @Test
    fun `compteurs prefixe et suffixe`() {
        assertEquals(
            3 to "résultat(s) masqué(s)",
            TransversalTextLogic.splitLeadingCount("3 résultat(s) masqué(s)"),
        )
        assertEquals(
            "Tout reprendre" to 3,
            TransversalTextLogic.splitTrailingCount("Tout reprendre (3)"),
        )
        assertNull(TransversalTextLogic.splitLeadingCount("Résultats"))
    }

    @Test
    fun `traduction bout en bout via AppText`() {
        AppText.setLanguage("en")
        try {
            assertEquals("Resume all (3)", AppText.tr("Tout reprendre (3)"))
            assertEquals("3 episodes offline", AppText.tr("3 épisode(s) hors-ligne"))
            assertEquals("1 episode offline", AppText.tr("1 épisode(s) hors-ligne"))
            assertEquals("Queue", AppText.tr("File"))
        } finally {
            AppText.setLanguage("fr")
        }
        assertEquals("3 épisodes hors-ligne", AppText.tr("3 épisode(s) hors-ligne"))
        assertEquals("3 résultats", tn(3, "résultat", "résultats"))
        assertEquals("1 résultat", tn(1, "résultat", "résultats"))
    }
}
