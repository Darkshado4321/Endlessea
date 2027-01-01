package dev.endlesssea.app.max13g

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * §max13g — durcissement des codes (profil + application).
 *
 * Constats corrigés ici (voir rapport G) : le verrou d'application historique
 * était un SHA-256 non salé à préfixe constant (cassable hors-ligne en
 * quelques secondes pour un PIN), et aucun code n'avait de limitation de
 * tentatives : un PIN à 4 chiffres se devinait en 10 000 essais dans l'UI.
 *
 * [PinGuard] est une machine à états pure (horloge injectée) : délai
 * exponentiel après échecs, jamais de verrouillage définitif (un enfant qui
 * tape au hasard ne doit pas enfermer le propriétaire dehors), remise à zéro
 * au succès. L'état se sérialise en une chaîne pour survivre au redémarrage —
 * sinon tuer l'application réinitialiserait le compteur.
 */
data class PinGuardState(
    val consecutiveFailures: Int = 0,
    val lockedUntilMs: Long = 0L,
) {
    fun serialize(): String = "$consecutiveFailures:$lockedUntilMs"

    companion object {
        fun parse(raw: String?): PinGuardState {
            val parts = raw?.split(":") ?: return PinGuardState()
            if (parts.size != 2) return PinGuardState()
            val failures = parts[0].toIntOrNull()?.coerceIn(0, 10_000) ?: return PinGuardState()
            val until = parts[1].toLongOrNull()?.coerceAtLeast(0L) ?: return PinGuardState()
            return PinGuardState(failures, until)
        }
    }
}

object PinGuard {
    /** Échecs tolérés avant le premier délai. */
    const val FREE_ATTEMPTS = 3
    const val BASE_DELAY_MS = 30_000L
    const val MAX_DELAY_MS = 15 * 60_000L

    /** Millisecondes restantes avant de pouvoir réessayer (0 = libre). */
    fun remainingLockMs(state: PinGuardState, nowMs: Long): Long =
        (state.lockedUntilMs - nowMs).coerceAtLeast(0L)

    fun canAttempt(state: PinGuardState, nowMs: Long): Boolean =
        remainingLockMs(state, nowMs) == 0L

    /** Délai imposé après [failures] échecs consécutifs (0 sous le seuil). */
    fun delayAfterFailures(failures: Int): Long {
        if (failures <= FREE_ATTEMPTS) return 0L
        val exponent = (failures - FREE_ATTEMPTS - 1).coerceAtMost(10)
        return (BASE_DELAY_MS shl exponent).coerceAtMost(MAX_DELAY_MS)
    }

    fun onFailure(state: PinGuardState, nowMs: Long): PinGuardState {
        val failures = state.consecutiveFailures + 1
        return PinGuardState(failures, nowMs + delayAfterFailures(failures))
    }

    fun onSuccess(): PinGuardState = PinGuardState()

    /** Essais encore libres avant délai, pour l'affichage honnête. */
    fun freeAttemptsLeft(state: PinGuardState): Int =
        (FREE_ATTEMPTS - state.consecutiveFailures).coerceAtLeast(0)
}

/** Refus des codes devinables : suites, répétitions, motifs clavier, dates. */
object WeakPin {
    private val common = setOf(
        "0000", "1111", "2222", "3333", "4444", "5555", "6666", "7777",
        "8888", "9999", "1234", "4321", "0123", "3210", "1212", "2121",
        "1122", "2211", "1004", "2000", "2001", "2580", "0852", "6969",
        "123456", "654321", "111111", "000000", "123123", "112233",
    )

    fun isWeak(pin: String): Boolean {
        if (pin in common) return true
        if (pin.length < 4 || !pin.all { it.isDigit() }) return true
        if (pin.all { it == pin[0] }) return true
        val digits = pin.map { it - '0' }
        val ascending = digits.zipWithNext().all { (a, b) -> b == a + 1 }
        val descending = digits.zipWithNext().all { (a, b) -> b == a - 1 }
        if (ascending || descending) return true
        // Motif répété : 1212, 123123, 121212…
        for (period in 1..pin.length / 2) {
            if (pin.length % period == 0 &&
                pin.chunked(period).all { it == pin.take(period) }
            ) return true
        }
        // Année plausible seule (1900–2099) : première chose essayée.
        if (pin.length == 4 && pin.toIntOrNull() in 1900..2099) return true
        return false
    }

    /** Raison affichable, ou null si le code est acceptable. */
    fun rejectionReasonFr(pin: String): String? = when {
        pin.length < 4 -> "4 chiffres minimum"
        pin.length > 12 -> "12 chiffres maximum"
        !pin.all { it.isDigit() } -> "Chiffres uniquement"
        isWeak(pin) -> "Code trop facile à deviner (suite, répétition ou année)"
        else -> null
    }
}

/**
 * Hachage du code d'application, versionné et migrable.
 *
 * Format v2 : `v2:<itérations>:<sel b64>:<empreinte b64>` (PBKDF2-HMAC-SHA256).
 * L'ancien format (SHA-256 hexadécimal non salé, 64 caractères) reste
 * vérifiable une fois, puis [needsUpgrade] signale à l'appelant de réécrire
 * en v2 avec le code que l'utilisateur vient de saisir — migration sans
 * perte, aucun code existant invalidé. Intégration : `AppPrefs` (hors
 * périmètre G) doit appeler ceci au lieu de son SHA-256 interne ; voir
 * rapport G §intégration.
 */
object AppLockHash {
    const val ITERATIONS = 600_000
    private const val PREFIX = "v2:"
    private val legacyShape = Regex("[0-9a-f]{64}")

    fun create(code: String, random: SecureRandom = SecureRandom()): String {
        val salt = ByteArray(16).also(random::nextBytes)
        val hash = pbkdf2(code, salt, ITERATIONS)
        val enc = Base64.getEncoder()
        return PREFIX + ITERATIONS + ":" + enc.encodeToString(salt) +
            ":" + enc.encodeToString(hash)
    }

    fun isLegacy(stored: String?): Boolean =
        stored != null && legacyShape.matches(stored)

    fun needsUpgrade(stored: String?): Boolean = isLegacy(stored)

    fun verify(code: String, stored: String?): Boolean {
        if (stored.isNullOrEmpty() || code.isEmpty()) return false
        return when {
            stored.startsWith(PREFIX) -> {
                val parts = stored.removePrefix(PREFIX).split(":")
                if (parts.size != 3) return false
                val iterations = parts[0].toIntOrNull()?.coerceIn(10_000, 2_000_000)
                    ?: return false
                val dec = Base64.getDecoder()
                val salt = runCatching { dec.decode(parts[1]) }.getOrNull() ?: return false
                val expected = runCatching { dec.decode(parts[2]) }.getOrNull() ?: return false
                MessageDigest.isEqual(expected, pbkdf2(code, salt, iterations))
            }
            isLegacy(stored) -> {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest("endless-sea-lock:$code".toByteArray(Charsets.UTF_8))
                val hex = digest.joinToString("") { "%02x".format(it) }
                MessageDigest.isEqual(
                    hex.toByteArray(Charsets.UTF_8),
                    stored.toByteArray(Charsets.UTF_8),
                )
            }
            else -> false
        }
    }

    private fun pbkdf2(code: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
    }
}
