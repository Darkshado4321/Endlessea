package dev.endlesssea.app.branding

import org.junit.Assert.*
import org.junit.Test

class AppLogosTest {
    @Test fun defaultAndInvalidPreferencesResolveToThePrincipalLogo() {
        assertEquals("wave", AppLogos.resolve(null).id)
        assertEquals("wave", AppLogos.resolve("removed-choice").id)
        assertEquals("wave", AppLogos.resolve("blue_white").id)
    }
    @Test fun allChoicesHaveUniqueStableIdsAndAliases() {
        assertEquals(7, AppLogos.all.size)
        assertEquals(7, AppLogos.all.map { it.id }.distinct().size)
        assertEquals(7, AppLogos.all.map { it.aliasClass }.distinct().size)
        AppLogos.all.forEach { assertEquals(it, AppLogos.resolve(it.id)) }
    }
}
