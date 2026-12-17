package dev.endlesssea.core.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfileManagerTest {

    @Test
    fun profiles_keepIndependentNsfwAndSwitchCleanly() {
        val manager = UserProfileManager("Principal")
        val adult = manager.createProfile("Adulte", allowNsfw = true)

        assertFalse(manager.activeProfile().allowNsfw)
        assertTrue(manager.switchProfile(adult.id))
        assertTrue(manager.activeProfile().allowNsfw)
        assertEquals("Adulte", manager.activeProfile().name)

        // Impossible de supprimer le profil principal
        assertFalse(manager.deleteProfile("default"))

        // La suppression du profil actif revient automatiquement sur le profil principal
        assertTrue(manager.deleteProfile(adult.id))
        assertEquals("default", manager.activeProfile().id)
    }
}
