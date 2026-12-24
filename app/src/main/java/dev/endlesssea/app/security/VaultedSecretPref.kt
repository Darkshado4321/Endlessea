package dev.endlesssea.app.security

import android.content.SharedPreferences

/**
 * Tranche 15 F : secret de préférence chiffré au repos sous sa clé
 * historique (la valeur devient `esenc2:…`, la clé ne change pas).
 *
 * - Lecture : déchiffre ; une ancienne valeur en clair est migrée
 *   (réécrite chiffrée) dès la première lecture, sans perte.
 * - Écriture : toujours chiffrée ; vide = clé effacée.
 * - Sans coffre (tests, construction partielle) : comportement
 *   historique en clair, jamais de perte silencieuse.
 *
 * Sauvegarde : `exportPortablePrefs(includeSecrets = true)` déchiffre
 * avant export pour que la sauvegarde chiffrée par mot de passe reste
 * portable sur un autre appareil ; en clair, ces clés restent exclues
 * par BackupSecretPolicy.
 */
internal object VaultedSecretPref {

    fun read(p: SharedPreferences, key: String, vault: SecureTokenVault?): String {
        val stored = p.getString(key, "") ?: ""
        if (stored.isEmpty() || vault == null) return stored
        if (vault.isEncrypted(stored)) return vault.decrypt(stored) ?: ""
        // Migration clair → coffre, valeur conservée.
        vault.encrypt(stored)?.let { encrypted ->
            p.edit().putString(key, encrypted).apply()
        }
        return stored
    }

    fun write(
        p: SharedPreferences,
        key: String,
        value: String,
        vault: SecureTokenVault?,
    ) {
        val clean = value.trim()
        if (clean.isEmpty()) {
            p.edit().remove(key).apply()
            return
        }
        val stored = vault?.encrypt(clean) ?: clean
        p.edit().putString(key, stored).apply()
    }
}
