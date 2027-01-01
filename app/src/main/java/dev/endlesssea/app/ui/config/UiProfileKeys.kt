package dev.endlesssea.app.ui.config

import java.security.MessageDigest

/**
 * §es-020 tranche 2 — derivation **pure** des cles DataStore du document
 * d'interface par profil.
 *
 * Regles de migration :
 *  - aucun profil (`null`) ou profil par defaut (`"default"`, valeur
 *    d'`AppPrefs.activeProfileId`) -> cle historique globale
 *    [GLOBAL_DOCUMENT_KEY]: le document global existant devient celui du
 *    profil par defaut, aucun deplacement, comportement actuel inchange ;
 *  - tout autre profil -> cle derivee stable et sans collision
 *    (identifiant assaini + empreinte courte de l'identifiant brut, donc
 *    deux identifiants qui s'assainissent pareil restent distincts).
 */
object UiProfileKeys {

    const val GLOBAL_DOCUMENT_KEY = "ui_profile_document_json"
    const val GLOBAL_SCHEMA_KEY = "ui_schema_version"
    const val DEFAULT_PROFILE_ID = "default"

    /** `null` = document global / profil par defaut. */
    fun normalizeProfileId(profileId: String?): String? {
        val id = profileId?.trim().orEmpty()
        return if (id.isEmpty() || id == DEFAULT_PROFILE_ID) null else id
    }

    fun documentKey(profileId: String?): String {
        val id = normalizeProfileId(profileId) ?: return GLOBAL_DOCUMENT_KEY
        return "$GLOBAL_DOCUMENT_KEY:p:${sanitize(id)}:${fingerprint(id)}"
    }

    fun schemaKey(profileId: String?): String {
        val id = normalizeProfileId(profileId) ?: return GLOBAL_SCHEMA_KEY
        return "$GLOBAL_SCHEMA_KEY:p:${sanitize(id)}:${fingerprint(id)}"
    }

    private fun sanitize(id: String): String =
        id.map { c -> if (c.isLetterOrDigit() || c == '.' || c == '_' || c == '-') c else '_' }
            .joinToString("")
            .take(32)
            .ifBlank { "profile" }

    private fun fingerprint(id: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(id.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
}
