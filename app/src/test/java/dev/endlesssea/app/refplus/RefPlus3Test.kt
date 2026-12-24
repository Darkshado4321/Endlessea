package dev.endlesssea.app.refplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §chantier F — tests de logique pure, troisième lot (VyseTV transposé).
 * Écrits, non lancés dans ce chantier (consigne : sans compilation).
 */
class RefPlus3Test {

    @Test
    fun maintenantEnsuiteEtAvancement() {
        val guide = listOf(
            IptvGuide.Programme("Journal", 0, 3_600_000),
            IptvGuide.Programme("Film", 3_600_000, 7_200_000),
            IptvGuide.Programme("Météo", 7_200_000, 7_500_000),
        )
        val me = IptvGuide.maintenantEnsuite(guide, 5_400_000)
        assertEquals("Film", me.maintenant?.titre)
        assertEquals("Météo", me.ensuite?.titre)
        assertEquals(0.5, me.avancement(5_400_000), 0.001)
        assertFalse(me.epuise(5_400_000))
        assertTrue(IptvGuide.maintenantEnsuite(guide, 9_000_000).epuise(9_000_000))
        assertNull(IptvGuide.maintenantEnsuite(emptyList(), 0).maintenant)
    }

    @Test
    fun chargementGuideLignesVisibles() {
        val visibles = mapOf(
            "a" to 0L,          // visible depuis longtemps
            "b" to 900L,        // vient d'apparaître : séjour trop court
            "c" to 100L,        // déjà en session
            "d" to 200L,
            "e" to 300L,
            "f" to 400L,
        )
        val aCharger = IptvGuide.aCharger(
            visiblesDepuisMs = visibles,
            dejaEnSession = setOf("c"),
            enCours = 1,
            maintenantMs = 1_000,
        )
        // 2 places (3-1), plus récentes d'abord parmi les éligibles.
        assertEquals(listOf("f", "e"), aCharger)
        assertTrue(
            IptvGuide.aCharger(visibles, emptySet(), enCours = 3, maintenantMs = 1_000).isEmpty(),
        )
    }

    @Test
    fun chainesIntelligentes() {
        val regle = IptvGuide.RegleChaine("sport-fr", "Sport FR", listOf("sport", "fr"))
        val chaines = listOf(
            IptvGuide.Chaine("Sport FR 1", "http://a/1", groupe = "Sport"),
            IptvGuide.Chaine("Sport EN", "http://a/2", groupe = "Sport"),
            IptvGuide.Chaine("Chaîne Sport FR", "http://a/1", groupe = "Sport"), // doublon URL
            IptvGuide.Chaine("Cinéma FR", "http://a/3", groupe = "Films"),
            IptvGuide.Chaine("FR Sport Favori", "http://a/4", favorite = true),
        )
        val resultat = IptvGuide.chainesCorrespondantes(regle, chaines)
        assertEquals(listOf("http://a/4", "http://a/1"), resultat.map { it.url })
        assertEquals("sport-fr", IptvGuide.idRegle("Sport FR !"))
    }

    @Test
    fun memoireFocusEtModeEntree() {
        var memoire = IptvGuide.MemoireFocus()
        memoire = memoire.noter("accueil", "carte-3")
        assertEquals("carte-3", memoire.aRestaurer("accueil", setOf("carte-3", "carte-4"), "carte-4"))
        assertEquals("carte-4", memoire.aRestaurer("accueil", setOf("carte-4"), "carte-4"))
        memoire = memoire.elaguer("accueil", setOf("carte-4"))
        assertNull(memoire.aRestaurer("accueil", setOf("carte-4"), null))
        assertTrue(IptvGuide.montrerFocus(IptvGuide.ModeEntree.CLAVIER, focalise = true))
        assertFalse(IptvGuide.montrerFocus(IptvGuide.ModeEntree.POINTEUR, focalise = true))
    }
}
