package dev.endlesssea.app.profiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** §profils — le code d'accès ne doit jamais être comparé en clair ni reproductible sans son sel. */
class ProfilePinTest {

    @Test
    fun correctPinVerifiesAndWrongPinDoesNot() {
        val hashed = ProfilePin.create("4821")
        assertTrue(ProfilePin.verify("4821", hashed.hash, hashed.salt))
        assertFalse(ProfilePin.verify("4822", hashed.hash, hashed.salt))
        assertFalse(ProfilePin.verify("", hashed.hash, hashed.salt))
    }

    @Test
    fun sameCodeGivesDifferentHashesBecauseOfTheSalt() {
        val a = ProfilePin.create("123456")
        val b = ProfilePin.create("123456")
        assertNotEquals(a.salt, b.salt)
        assertNotEquals(a.hash, b.hash)
        // ... mais chacun reste vérifiable avec son propre sel.
        assertTrue(ProfilePin.verify("123456", a.hash, a.salt))
        assertTrue(ProfilePin.verify("123456", b.hash, b.salt))
    }

    @Test
    fun hashIsDeterministicForAGivenSalt() {
        val salt = ProfilePin.newSalt()
        assertEquals(ProfilePin.hash("9999", salt), ProfilePin.hash("9999", salt))
        assertNotEquals(ProfilePin.hash("9999", salt), ProfilePin.hash("8888", salt))
    }

    @Test
    fun theCodeIsNeverStoredInClear() {
        val hashed = ProfilePin.create("4821")
        assertFalse(hashed.hash.contains("4821"))
        assertTrue(hashed.hash.length > 20)
    }

    @Test
    fun missingHashNeverUnlocks() {
        assertFalse(ProfilePin.verify("4821", null, null))
        assertFalse(ProfilePin.verify("4821", "", ""))
        assertFalse(ProfilePin.verify("4821", "empreinte", null))
    }

    @Test
    fun tooShortOrNonNumericCodesAreRefused() {
        assertFalse(ProfilePin.isAcceptable("12"))
        assertFalse(ProfilePin.isAcceptable("12a4"))
        assertFalse(ProfilePin.isAcceptable(""))
        // §max13g : les codes devinables sont refusés à la création.
        assertFalse(ProfilePin.isAcceptable("1234"))
        assertFalse(ProfilePin.isAcceptable("12345678"))
        assertFalse(ProfilePin.isAcceptable("1998"))
        assertTrue(ProfilePin.isAcceptable("4821"))
        assertTrue(ProfilePin.isAcceptable("739201"))
    }

    @Test
    fun legacyHashStillVerifiesAndNewHashIsVersioned() {
        // Ancien format : empreinte brute à 120 000 itérations, sans préfixe.
        // Recréé ici avec l'ancien algorithme pour prouver la compatibilité.
        val salt = ProfilePin.newSalt()
        val spec = javax.crypto.spec.PBEKeySpec(
            "4821".toCharArray(),
            java.util.Base64.getDecoder().decode(salt),
            120_000,
            256,
        )
        val legacy = java.util.Base64.getEncoder().encodeToString(
            javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded,
        )
        assertTrue(ProfilePin.verify("4821", legacy, salt))
        assertTrue(ProfilePin.needsUpgrade(legacy))
        val fresh = ProfilePin.create("4821")
        assertTrue(fresh.hash.startsWith("v2:600000:"))
        assertFalse(ProfilePin.needsUpgrade(fresh.hash))
        assertTrue(ProfilePin.verify("4821", fresh.hash, fresh.salt))
    }
}
