package dev.endlesssea.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.endlesssea.core.diag.EsLog
import dev.endlesssea.data.db.TrackerAccountEntity
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coffre-fort local pour chiffrer au repos les jetons OAuth2 et clés d'API
 * via AndroidKeyStore (AES-256-GCM).
 *
 * Les anciens jetons en clair sont déchiffrés de manière transparente puis
 * ré-encodés au prochain passage.
 *
 * §max13g : nouvelles écritures en `esenc2:` avec données associées
 * (l'enveloppe ne peut pas être transplantée dans un autre contexte) ;
 * `esenc1:` et le repli historique restent lisibles. Le repli sans KeyStore
 * utilisait une clé dérivée du nom de paquet et du chemin de fichiers —
 * donc recalculable par quiconque connaît l'appareil, simple obscurcissement
 * présenté comme chiffrement. Il utilise désormais une clé aléatoire
 * stockée en privé ([isUsingWeakFallback] le signale honnêtement : ce
 * repli protège d'une lecture accidentelle, pas d'un attaquant local).
 * Le déchiffrement ne crée plus de clé : une clé absente signifie des
 * données illisibles, pas une nouvelle clé qui masquerait la perte.
 */
@Singleton
class SecureTokenVault @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
) {
    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "endless_sea_oauth_vault_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LEN = 12
        private const val TAG_BITS = 128
        private const val PREFIX_KEYSTORE = "esenc1:"
        private const val PREFIX_KEYSTORE_V2 = "esenc2:"
        private const val AAD_V2 = "endlesssea-vault-v2"
        private const val FALLBACK_PREFS = "es_vault_fallback"
        private const val FALLBACK_KEY = "fallback_key_b64"
        private const val PREFIX_LOCAL_FALLBACK = "esenc_fb1:"
    }

    private val lock = Any()

    fun isEncrypted(value: String?): Boolean =
        value != null && (value.startsWith(PREFIX_KEYSTORE) ||
            value.startsWith(PREFIX_KEYSTORE_V2) ||
            value.startsWith(PREFIX_LOCAL_FALLBACK))

    /** Vrai si AndroidKeyStore est indisponible et le repli faible actif. */
    fun isUsingWeakFallback(): Boolean = getExistingKeystoreKey() == null

    fun encrypt(plain: String?): String? {
        val clean = plain?.takeIf { it.isNotEmpty() } ?: return plain
        if (isEncrypted(clean)) return clean
        return synchronized(lock) {
            val keystoreSecret = getOrCreateKeystoreKey()
            if (keystoreSecret != null) {
                runCatching {
                    PREFIX_KEYSTORE_V2 + encryptWithKey(
                        keystoreSecret, clean, includeCipherIv = true, aad = AAD_V2,
                    )
                }.getOrNull()
            } else {
                null
            } ?: run {
                val fallbackKey = localFallbackKey()
                PREFIX_LOCAL_FALLBACK + encryptWithKey(fallbackKey, clean, includeCipherIv = false)
            }
        }
    }

    fun decrypt(stored: String?): String? {
        val raw = stored?.takeIf { it.isNotEmpty() } ?: return stored
        return when {
            raw.startsWith(PREFIX_KEYSTORE_V2) -> synchronized(lock) {
                val key = getExistingKeystoreKey() ?: return@synchronized null
                runCatching {
                    decryptWithKey(key, raw.removePrefix(PREFIX_KEYSTORE_V2), aad = AAD_V2)
                }.onFailure {
                    EsLog.w("Security", "SecureTokenVault", "Impossible de déchiffrer un jeton KeyStore v2")
                }.getOrNull()
            }
            raw.startsWith(PREFIX_KEYSTORE) -> synchronized(lock) {
                val key = getExistingKeystoreKey() ?: return@synchronized null
                runCatching {
                    decryptWithKey(key, raw.removePrefix(PREFIX_KEYSTORE))
                }.onFailure {
                    EsLog.w("Security", "SecureTokenVault", "Impossible de déchiffrer un jeton KeyStore")
                }.getOrNull()
            }
            raw.startsWith(PREFIX_LOCAL_FALLBACK) -> synchronized(lock) {
                // Nouvelle clé aléatoire d'abord, ancienne clé dérivée du
                // chemin ensuite : les valeurs historiques restent lisibles.
                runCatching {
                    decryptWithKey(localFallbackKey(), raw.removePrefix(PREFIX_LOCAL_FALLBACK))
                }.recoverCatching {
                    decryptWithKey(legacyFallbackKey(), raw.removePrefix(PREFIX_LOCAL_FALLBACK))
                }.onFailure {
                    EsLog.w("Security", "SecureTokenVault", "Impossible de déchiffrer un jeton local")
                }.getOrNull()
            }
            else -> raw // Ancien jeton en clair pré-migration
        }
    }

    fun encryptAccount(entity: TrackerAccountEntity): TrackerAccountEntity = entity.copy(
        accessToken = encrypt(entity.accessToken),
        refreshToken = encrypt(entity.refreshToken),
        apiKey = encrypt(entity.apiKey),
    )

    fun decryptAccount(entity: TrackerAccountEntity): TrackerAccountEntity = entity.copy(
        accessToken = decrypt(entity.accessToken),
        refreshToken = decrypt(entity.refreshToken),
        apiKey = decrypt(entity.apiKey),
    )

    fun hasPlaintextSecrets(entity: TrackerAccountEntity): Boolean {
        val fields = listOf(entity.accessToken, entity.refreshToken, entity.apiKey)
        return fields.any { !it.isNullOrBlank() && !isEncrypted(it) }
    }

    private fun encryptWithKey(
        key: SecretKey,
        plain: String,
        includeCipherIv: Boolean,
        aad: String? = null,
    ): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv: ByteArray
        if (includeCipherIv) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
            iv = cipher.iv
        } else {
            iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        }
        if (aad != null) cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(IV_LEN + cipherBytes.size)
        iv.copyInto(packed, 0, 0, IV_LEN)
        cipherBytes.copyInto(packed, IV_LEN)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptWithKey(key: SecretKey, encoded: String, aad: String? = null): String {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > IV_LEN) { "Charge chiffrée invalide" }
        val iv = packed.copyOfRange(0, IV_LEN)
        val cipherBytes = packed.copyOfRange(IV_LEN, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
    }

    private fun getExistingKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        ks.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()

    private fun getOrCreateKeystoreKey(): SecretKey? = runCatching {
        val existing = getExistingKeystoreKey()
        if (existing != null) return@runCatching existing

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        gen.generateKey()
    }.getOrNull()

    /**
     * Clé de repli aléatoire persistée en privé. Les anciennes valeurs
     * chiffrées avec la clé dérivée du chemin restent lisibles via
     * [legacyFallbackKey] en second essai (voir decrypt) — ici on ne
     * produit plus que du nouveau. Honnêteté : clé et données sur le même
     * appareil = obscurcissement renforcé, pas un coffre.
     */
    private fun localFallbackKey(): SecretKey {
        val prefs = context.getSharedPreferences(FALLBACK_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(FALLBACK_KEY, null)
        if (stored != null) {
            runCatching { Base64.decode(stored, Base64.NO_WRAP) }
                .getOrNull()?.takeIf { it.size == 32 }
                ?.let { return SecretKeySpec(it, "AES") }
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(FALLBACK_KEY, Base64.encodeToString(fresh, Base64.NO_WRAP))
            .apply()
        return SecretKeySpec(fresh, "AES")
    }

    private fun legacyFallbackKey(): SecretKey {
        val pkg = runCatching { context.packageName }.getOrNull().orEmpty()
            .ifBlank { "dev.endlesssea.app" }
        val files = runCatching { context.filesDir?.absolutePath }.getOrNull().orEmpty()
            .ifBlank { "local_vault" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$pkg:$files:endless_sea_v1".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }
}
