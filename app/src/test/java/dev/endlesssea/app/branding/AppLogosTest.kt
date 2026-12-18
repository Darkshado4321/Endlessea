package dev.endlesssea.app.branding

import org.junit.Assert.*
import org.junit.Test

class AppLogosTest {
    @Test fun defaultAndInvalidPreferencesResolveToThePrincipalLogo() {
        assertEquals("es_pellicule", AppLogos.resolve(null).id)
        assertEquals("es_pellicule", AppLogos.resolve("removed-choice").id)
        assertEquals("es_pellicule", AppLogos.resolve("wave").id)
        assertEquals("es_pellicule", AppLogos.resolve("blue_white").id)
    }
    @Test fun allChoicesHaveUniqueStableIdsAndAliases() {
        assertEquals(8, AppLogos.all.size)
        assertEquals(8, AppLogos.all.map { it.id }.distinct().size)
        assertEquals(8, AppLogos.all.map { it.aliasClass }.distinct().size)
        AppLogos.all.forEach { assertEquals(it, AppLogos.resolve(it.id)) }
    }
}
