package dev.endlesssea.app.profiles

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * §profils — vérification du code d'accès d'un profil.
 *
 * Ce code **ne chiffre rien**: il empêche seulement d'entrer dans un profil
 * depuis l'application. Quiconque dispose de l'appareil déverrouillé et d'un
 * explorateur de fichiers accède aux données ; l'interface doit le dire
 * franchement plutôt que de laisser croire à une protection forte.
 *
 * Le code n'est jamais stocké en clair : PBKDF2-HMAC-SHA256, sel de 16 octets
 * tiré par `SecureRandom`. §max13g : 600 000 itérations pour les nouveaux
 * codes (recommandation OWASP), le nombre d'itérations étant encodé dans
 * l'empreinte (`v2:<itérations>:<b64>`) pour que les anciens codes à
 * 120 000 restent vérifiables sans migration ni invalidation. Les codes
 * devinables (suites, répétitions, années) sont refusés à la création, et
 * les tentatives sont limitées par `PinGuard` côté interface.
 */
object ProfilePin {

    /** Itérations des nouveaux codes. Les anciens (120 000, sans préfixe)
     *  restent vérifiés avec leur propre valeur : voir [verify]. */
    const val ITERATIONS = 600_000
    private const val LEGACY_ITERATIONS = 120_000
    private const val V2_PREFIX = "v2:"
    const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    /** Longueur minimale acceptée — en deçà, le code n'apporte rien. */
    const val MIN_LENGTH = 4

    data class Hashed(val hash: String, val salt: String)

    fun newSalt(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(SALT_BYTES)
        random.nextBytes(bytes)
        return encode(bytes)
    }

    fun hash(pin: String, salt: String): String = hash(pin, salt, ITERATIONS)

    private fun hash(pin: String, salt: String, iterations: Int): String {
        val spec = PBEKeySpec(pin.toCharArray(), decode(salt), iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return encode(factory.generateSecret(spec).encoded)
    }

    /** Prépare un code pour le stockage (nouveau sel à chaque définition). */
    fun create(pin: String): Hashed {
        val salt = newSalt()
        return Hashed(V2_PREFIX + ITERATIONS + ":" + hash(pin, salt), salt)
    }

    /** Vrai si l'empreinte stockée devrait être réécrite au prochain succès. */
    fun needsUpgrade(hash: String?): Boolean =
        !hash.isNullOrEmpty() && !hash.startsWith(V2_PREFIX)

    /**
     * Vrai si [pin] correspond. Un profil sans code (`hash`/`salt` nuls) n'est
     * jamais « déverrouillé » par cette fonction : l'appelant doit traiter
     * l'absence de code en amont, sans quoi un profil protégé dont le hachage
     * aurait été effacé s'ouvrirait avec n'importe quelle saisie.
     */
    fun verify(pin: String, hash: String?, salt: String?): Boolean {
        if (hash.isNullOrEmpty() || salt.isNullOrEmpty() || pin.isEmpty()) return false
        return if (hash.startsWith(V2_PREFIX)) {
            val parts = hash.removePrefix(V2_PREFIX).split(":", limit = 2)
            val iterations = parts.getOrNull(0)?.toIntOrNull()
                ?.coerceIn(10_000, 2_000_000) ?: return false
            val expected = parts.getOrNull(1) ?: return false
            constantTimeEquals(expected, hash(pin, salt, iterations))
        } else {
            constantTimeEquals(hash, hash(pin, salt, LEGACY_ITERATIONS))
        }
    }

    /**
     * Un code trop court, non numérique ou devinable est refusé à la saisie,
     * pas après coup (§max13g : suites, répétitions et années refusées).
     * N'affecte que la création : un code existant faible reste vérifiable.
     */
    fun isAcceptable(pin: String): Boolean =
        dev.endlesssea.app.max13g.WeakPin.rejectionReasonFr(pin) == null

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    // java.util.Base64 (API 26+, = notre minSdk) : utilisable aussi en test JVM pur,
    // contrairement à android.util.Base64 qui exigerait Robolectric.
    private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun decode(value: String): ByteArray = Base64.getDecoder().decode(value)
}
