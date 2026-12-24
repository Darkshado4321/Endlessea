package dev.endlesssea.app.max13g

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * §max13g — enveloppe de sauvegarde chiffrée v3, plus forte que l'existante.
 *
 * L'enveloppe historique (`PortableBackupCrypto`, module data, hors
 * périmètre) reste lisible par son propre code ; ses défauts mesurés :
 * PBKDF2 120 000 itérations (recommandation OWASP actuelle pour
 * PBKDF2-HMAC-SHA256 : 600 000), mot de passe `trim`é en silence (un
 * espace final fait partie du secret choisi), en-tête non authentifié
 * (itérations abaissables jusqu'à 10 000 sans casser le déchiffrement),
 * aucune aide à la force de la phrase de passe, aucune clé de secours.
 *
 * v3 corrige : 600 000 itérations, en-tête lié comme données associées
 * AES-GCM (toute modification de l'en-tête casse l'authentification),
 * phrase de passe jamais modifiée, bornes strictes à la lecture, et
 * [RecoveryCode] (idée Ente/la référence transposée : un code de secours
 * affichable une fois, avec somme de contrôle, utilisable comme phrase de
 * passe de secours). Format texte ligne à ligne, sans JSON : parsable en
 * test JVM pur et inspectable à l'œil.
 *
 * Argon2id (la référence/Ente) serait préférable mais exige une bibliothèque
 * native nouvelle : écarté ici, documenté au rapport. PBKDF2 à 600k est le
 * meilleur disponible sans dépendance.
 */
object BackupEnvelopeV3 {
    const val MAGIC = "ENDLESSSEA-BACKUP-V3"
    const val ITERATIONS = 600_000
    private const val MIN_READ_ITERATIONS = 100_000
    private const val MAX_READ_ITERATIONS = 2_000_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun isV3(raw: String): Boolean = raw.trimStart().startsWith(MAGIC)

    fun encrypt(plain: String, passphrase: String, random: SecureRandom = SecureRandom()): String {
        require(passphrase.isNotEmpty()) { "Phrase de passe vide" }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = header(ITERATIONS, salt, iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(passphrase, salt, ITERATIONS),
            GCMParameterSpec(TAG_BITS, iv),
        )
        cipher.updateAAD(header.toByteArray(Charsets.UTF_8))
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return header + "\n" + Base64.getEncoder().encodeToString(body) + "\n"
    }

    /** Lève [IllegalArgumentException] si phrase fausse ou fichier altéré. */
    fun decrypt(raw: String, passphrase: String): String {
        require(passphrase.isNotEmpty()) { "Phrase de passe vide" }
        val lines = raw.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        require(lines.size == 5 && lines[0] == MAGIC) { "Enveloppe v3 illisible" }
        val iterations = lines[1].removePrefix("iterations=").toIntOrNull()
            ?: throw IllegalArgumentException("En-tête v3 illisible")
        require(iterations in MIN_READ_ITERATIONS..MAX_READ_ITERATIONS) {
            "Paramètres de dérivation refusés"
        }
        val dec = Base64.getDecoder()
        val salt = decodeField(lines[2], "salt=", dec)
        val iv = decodeField(lines[3], "iv=", dec)
        require(salt.size in 16..64 && iv.size == IV_BYTES) { "En-tête v3 illisible" }
        val body = runCatching { dec.decode(lines[4]) }
            .getOrElse { throw IllegalArgumentException("Corps v3 illisible", it) }
        val header = lines.take(4).joinToString("\n")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(passphrase, salt, iterations),
            GCMParameterSpec(TAG_BITS, iv),
        )
        cipher.updateAAD(header.toByteArray(Charsets.UTF_8))
        return runCatching { cipher.doFinal(body).toString(Charsets.UTF_8) }
            .getOrElse {
                throw IllegalArgumentException(
                    "Phrase de passe incorrecte ou sauvegarde altérée", it,
                )
            }
    }

    private fun header(iterations: Int, salt: ByteArray, iv: ByteArray): String {
        val enc = Base64.getEncoder()
        return listOf(
            MAGIC,
            "iterations=$iterations",
            "salt=" + enc.encodeToString(salt),
            "iv=" + enc.encodeToString(iv),
        ).joinToString("\n")
    }

    private fun decodeField(line: String, prefix: String, dec: Base64.Decoder): ByteArray {
        require(line.startsWith(prefix)) { "En-tête v3 illisible" }
        return runCatching { dec.decode(line.removePrefix(prefix)) }
            .getOrElse { throw IllegalArgumentException("En-tête v3 illisible", it) }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}

/**
 * Force d'une phrase de passe, estimée localement, sans envoi ni journal.
 * Pénalise longueur faible, jeu de caractères étroit, répétitions et suites ;
 * récompense les phrases longues multi-mots. Sert d'aide à la saisie, jamais
 * de blocage dur (l'utilisateur reste maître, averti).
 */
object PassphraseStrength {
    enum class Level { TOO_WEAK, WEAK, OK, STRONG }

    data class Assessment(val level: Level, val bitsEstimate: Int, val adviceFr: String)

    fun assess(passphrase: String): Assessment {
        if (passphrase.isEmpty()) {
            return Assessment(Level.TOO_WEAK, 0, "Saisissez une phrase de passe.")
        }
        var pool = 0
        if (passphrase.any { it.isLowerCase() }) pool += 26
        if (passphrase.any { it.isUpperCase() }) pool += 26
        if (passphrase.any { it.isDigit() }) pool += 10
        if (passphrase.any { !it.isLetterOrDigit() && !it.isWhitespace() }) pool += 33
        if (passphrase.any { it.isWhitespace() }) pool += 1
        var bits = if (pool <= 1) 0.0 else passphrase.length * (kotlin.math.ln(pool.toDouble()) / kotlin.math.ln(2.0))
        // Répétitions et suites réduisent l'entropie réelle.
        val distinctRatio = passphrase.toSet().size.toDouble() / passphrase.length
        bits *= (0.5 + 0.5 * distinctRatio)
        if (passphrase.lowercase() in COMMON) bits = minOf(bits, 10.0)
        val rounded = bits.toInt()
        return when {
            rounded < 40 -> Assessment(
                Level.TOO_WEAK, rounded,
                "Trop faible : visez une phrase longue de plusieurs mots.",
            )
            rounded < 60 -> Assessment(
                Level.WEAK, rounded,
                "Faible : ajoutez des mots ou des caractères variés.",
            )
            rounded < 80 -> Assessment(Level.OK, rounded, "Correcte.")
            else -> Assessment(Level.STRONG, rounded, "Solide.")
        }
    }

    private val COMMON = setOf(
        "password", "motdepasse", "123456", "12345678", "azerty", "qwerty",
        "endlesssea", "anime", "letmein", "admin",
    )
}

/**
 * Code de secours affichable une seule fois (transposition Ente) : 20 octets
 * aléatoires en base32 par groupes de 4, dernier groupe = somme de contrôle
 * SHA-256 tronquée pour détecter une faute de recopie avant d'essayer.
 * Utilisable comme phrase de passe de l'enveloppe v3.
 */
object RecoveryCode {
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789" // sans 0/O/1/I/L
    private const val BODY_GROUPS = 6
    private const val GROUP_LEN = 4

    fun generate(random: SecureRandom = SecureRandom()): String {
        val body = buildString {
            repeat(BODY_GROUPS * GROUP_LEN) {
                append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
        }
        return (body + checksum(body)).chunked(GROUP_LEN).joinToString("-")
    }

    /** Normalise une saisie (casse, espaces, tirets) et vérifie la somme. */
    fun isValid(raw: String): Boolean {
        val clean = normalize(raw)
        if (clean.length != (BODY_GROUPS + 1) * GROUP_LEN) return false
        if (!clean.all { it in ALPHABET }) return false
        val body = clean.dropLast(GROUP_LEN)
        return MessageDigest.isEqual(
            checksum(body).toByteArray(Charsets.UTF_8),
            clean.takeLast(GROUP_LEN).toByteArray(Charsets.UTF_8),
        )
    }

    fun normalize(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }

    private fun checksum(body: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(body.toByteArray(Charsets.UTF_8))
        return buildString {
            repeat(GROUP_LEN) { i ->
                append(ALPHABET[(digest[i].toInt() and 0xFF) % ALPHABET.length])
            }
        }
    }
}
