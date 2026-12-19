package dev.endlesssea.app.profiles

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * §profils — vérification du code d'accès d'un profil.
 *
 * Ce code **ne chiffre rien** : il empêche seulement d'entrer dans un profil
 * depuis l'application. Quiconque dispose de l'appareil déverrouillé et d'un
 * explorateur de fichiers accède aux données ; l'interface doit le dire
 * franchement plutôt que de laisser croire à une protection forte.
 *
 * Le code n'est jamais stocké en clair : PBKDF2-HMAC-SHA256, sel de 16 octets
 * tiré par `SecureRandom`, 120 000 itérations. La comparaison est faite en
 * temps constant pour ne pas donner d'indice par la durée.
 */
object ProfilePin {

    const val ITERATIONS = 120_000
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

    fun hash(pin: String, salt: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), decode(salt), ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return encode(factory.generateSecret(spec).encoded)
    }

    /** Prépare un code pour le stockage (nouveau sel à chaque définition). */
    fun create(pin: String): Hashed {
        val salt = newSalt()
        return Hashed(hash(pin, salt), salt)
    }

    /**
     * Vrai si [pin] correspond. Un profil sans code (`hash`/`salt` nuls) n'est
     * jamais « déverrouillé » par cette fonction : l'appelant doit traiter
     * l'absence de code en amont, sans quoi un profil protégé dont le hachage
     * aurait été effacé s'ouvrirait avec n'importe quelle saisie.
     */
    fun verify(pin: String, hash: String?, salt: String?): Boolean {
        if (hash.isNullOrEmpty() || salt.isNullOrEmpty()) return false
        return constantTimeEquals(hash, hash(pin, salt))
    }

    /** Un code trop court ou non numérique est refusé à la saisie, pas après coup. */
    fun isAcceptable(pin: String): Boolean =
        pin.length >= MIN_LENGTH && pin.all { it.isDigit() }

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
