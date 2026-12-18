package dev.endlesssea.app.branding

import org.junit.Assert.*
import org.junit.Test

/**
 * §logos : le test datait du jeu de logos precedent — il attendait encore
 * « wave » par defaut et sept entrees. Le logo principal est desormais la
 * pellicule et la liste en compte huit. Les deux controles qui comptent
 * restent les memes : une preference inconnue retombe sur le logo principal,
 * et aucun identifiant ni alias n'est duplique.
 */
class AppLogosTest {
    @Test fun defaultAndInvalidPreferencesResolveToThePrincipalLogo() {
        assertEquals(AppLogos.DEFAULT_ID, AppLogos.resolve(null).id)
        assertEquals(AppLogos.DEFAULT_ID, AppLogos.resolve("removed-choice").id)
        // Ancien identifiant d'un logo retire : il ne doit pas laisser
        // l'application sans icone.
        assertEquals(AppLogos.DEFAULT_ID, AppLogos.resolve("blue_white").id)
    }

    @Test fun principalLogoIsPartOfTheList() {
        assertTrue(AppLogos.all.any { it.id == AppLogos.DEFAULT_ID })
    }

    @Test fun allChoicesHaveUniqueStableIdsAndAliases() {
        val count = AppLogos.all.size
        assertEquals(8, count)
        assertEquals(count, AppLogos.all.map { it.id }.distinct().size)
        assertEquals(count, AppLogos.all.map { it.aliasClass }.distinct().size)
        AppLogos.all.forEach { assertEquals(it, AppLogos.resolve(it.id)) }
    }

    @Test fun retiredAliasesAreNotReusedByCurrentChoices() {
        val active = AppLogos.all.map { it.aliasClass }.toSet()
        AppLogos.retiredAliases.forEach { assertFalse(it in active) }
    }
}
