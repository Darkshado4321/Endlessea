package dev.endlesssea.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.Base64

/**
 * §p6-sync (ES-144) — synchronisation par fichier de l'utilisateur (SAF) et
 * WebDAV de l'utilisateur. Aucun serveur EndlessSea, aucune télémétrie.
 *
 * Garanties :
 *  - le contenu synchronisé est **toujours chiffré avant envoi** par le mot
 *    de passe de synchronisation choisi par l'utilisateur (enveloppe
 *    portable existante, PBKDF2 + AES-256-GCM) : le fichier SAF ou le
 *    serveur WebDAV ne voient que du chiffré ;
 *  - les identifiants WebDAV sont stockés chiffrés au coffre
 *    (`SecureTokenVault`, AndroidKeyStore), jamais en clair, jamais dans
 *    la sauvegarde ;
 *  - un conflit (les deux côtés ont changé depuis la dernière
 *    synchronisation) est **présenté**: fusion sans perte proposée,
 *    écrasement seulement sur choix explicite.
 *
 * L'empreinte de contenu est calculée sur le JSON clair canonique, champs
 * volatils retirés (dates d'export) : deux exports du même état ont la
 * même empreinte malgré l'aléa du chiffrement.
 */
object SyncLogic {

    enum class Decision {
        /** Rien n'a changé des deux côtés. */
        UP_TO_DATE,

        /** Seul le local a changé : envoi sûr. */
        PUSH,

        /** Seul le distant a changé : récupération sûre. */
        PULL,

        /** Les deux ont changé : conflit à présenter. */
        CONFLICT,

        /** Première synchronisation, distant absent : envoi initial. */
        FIRST_PUSH,

        /** Première synchronisation, distant présent : choix à présenter. */
        FIRST_PULL_CHOICE,
    }

    fun decide(
        localFingerprint: String?,
        remoteFingerprint: String?,
        lastSyncedFingerprint: String?,
    ): Decision = when {
        remoteFingerprint == null ->
            if (lastSyncedFingerprint == null) Decision.FIRST_PUSH else Decision.PUSH
        lastSyncedFingerprint == null -> Decision.FIRST_PULL_CHOICE
        localFingerprint == lastSyncedFingerprint &&
            remoteFingerprint == lastSyncedFingerprint -> Decision.UP_TO_DATE
        localFingerprint != lastSyncedFingerprint &&
            remoteFingerprint == lastSyncedFingerprint -> Decision.PUSH
        localFingerprint == lastSyncedFingerprint &&
            remoteFingerprint != lastSyncedFingerprint -> Decision.PULL
        localFingerprint == remoteFingerprint -> Decision.UP_TO_DATE
        else -> Decision.CONFLICT
    }

    private val volatileKeys = setOf("exportedAtMs", "exported_at", "cachedAt", "lastSyncAt")

    /** JSON canonique : clés triées, champs volatils retirés, récursif. */
    fun canonicalJson(rawJson: String): String {
        val root = JSONObject(rawJson)
        return canonicalValue(root)
    }

    private fun canonicalValue(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> {
            val keys = mutableListOf<String>()
            val iterator = value.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                if (key !in volatileKeys) keys += key
            }
            keys.sorted().joinToString(",", "{", "}") { key ->
                JSONObject.quote(key) + ":" + canonicalValue(value.opt(key))
            }
        }
        is JSONArray -> (0 until value.length())
            .joinToString(",", "[", "]") { canonicalValue(value.opt(it)) }
        is String -> JSONObject.quote(value)
        is Boolean, is Number -> value.toString()
        else -> JSONObject.quote(value.toString())
    }

    /** Empreinte SHA-256 hexadécimale du contenu clair canonique. */
    fun fingerprint(plainJson: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalJson(plainJson).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Valide une URL WebDAV : HTTPS obligatoire (les identifiants et le
     * fichier chiffré ne voyagent jamais en clair), pas d'identifiants
     * dans l'URL, hôte présent. HTTP n'est toléré que pour localhost
     * (test local explicite de l'utilisateur sur son propre appareil).
     */
    fun validateWebDavUrl(raw: String): Result<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("URL WebDAV vide"))
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("URL WebDAV illisible"))
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("URL WebDAV sans hôte"))
        }
        if (uri.userInfo != null) {
            return Result.failure(
                IllegalArgumentException(
                    "Retirez les identifiants de l'URL : ils sont saisis à part et coffrés",
                ),
            )
        }
        val localHost = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (scheme != "https" && !(scheme == "http" && localHost)) {
            return Result.failure(
                IllegalArgumentException(
                    "HTTPS obligatoire pour WebDAV (http toléré seulement en localhost)",
                ),
            )
        }
        return Result.success(trimmed)
    }

    /** En-tête d'authentification Basic (jamais journalisé). */
    fun basicAuthHeader(username: String, password: String): String =
        "Basic " + Base64.getEncoder()
            .encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
}
