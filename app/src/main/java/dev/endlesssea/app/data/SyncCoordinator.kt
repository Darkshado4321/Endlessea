package dev.endlesssea.app.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.security.SecureTokenVault
import dev.endlesssea.data.backup.BackupPreview
import dev.endlesssea.data.backup.PortableBackupCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * §p6-sync (ES-144) — exécution de la synchronisation fichier (SAF) et
 * WebDAV, sur les règles de [SyncLogic]: chiffré avant envoi,
 * identifiants au coffre, conflit présenté, jamais d'écrasement silencieux.
 *
 * L'amorce réutilisée est l'existante : l'enveloppe chiffrée portable de la
 * sauvegarde et le miroir SAF du coordinateur de sauvegarde. Le WebDAV
 * n'avait qu'un réglage fantôme (clés conservées, aucun client) : le client
 * ci-dessous est minimal (GET/PUT + ETag/If-Match, HTTPS, Basic) et ne
 * parle qu'au serveur choisi par l'utilisateur.
 *
 * Choix assumé (audit F, documenté à l'intégration) : la configuration
 * de sync vit dans un fichier séparé (`es_sync_p6`) **non inclus** dans
 * les sauvegardes — elle contient une URI SAF propre à l'appareil et
 * un mot de passe au coffre AndroidKeyStore, non portable. Après une
 * restauration sur un autre appareil, l'utilisateur reconfigure SAF/
 * WebDAV ; aucune donnée de bibliothèque n'est perdue pour autant.
 */
@Singleton
class SyncCoordinator @Inject constructor(
    private val backupCoordinator: AppBackupCoordinator,
    @ApplicationContext private val context: Context,
) {
    enum class Target { SAF_FILE, WEBDAV }

    data class Config(
        val safUri: String? = null,
        val webDavUrl: String? = null,
        val webDavUsername: String? = null,
        val hasWebDavPassword: Boolean = false,
        val lastSyncAtMs: Long = 0L,
    )

    data class Check(
        val target: Target,
        val decision: SyncLogic.Decision,
        val remotePreview: BackupPreview? = null,
        val localFingerprint: String? = null,
        val remoteFingerprint: String? = null,
    )

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val vault = SecureTokenVault(context)

    fun config(): Config = Config(
        safUri = prefs.getString("saf_uri", null),
        webDavUrl = prefs.getString("webdav_url", null),
        webDavUsername = prefs.getString("webdav_user", null),
        hasWebDavPassword = !prefs.getString("webdav_password_vault", null).isNullOrBlank(),
        lastSyncAtMs = prefs.getLong("last_sync_at", 0L),
    )

    fun setSafUri(uri: String?) {
        prefs.edit().apply {
            if (uri.isNullOrBlank()) remove("saf_uri") else putString("saf_uri", uri)
        }.apply()
    }

    /** Enregistre la configuration WebDAV ; le mot de passe part au coffre. */
    fun setWebDav(url: String, username: String, password: String?): Result<Unit> {
        val validated = SyncLogic.validateWebDavUrl(url)
        if (validated.isFailure) return Result.failure(validated.exceptionOrNull()!!)
        val edit = prefs.edit()
            .putString("webdav_url", validated.getOrThrow())
            .putString("webdav_user", username.trim())
        if (!password.isNullOrEmpty()) {
            val encrypted = vault.encrypt(password)
                ?: return Result.failure(IllegalStateException("Coffre indisponible"))
            edit.putString("webdav_password_vault", encrypted)
        }
        edit.apply()
        return Result.success(Unit)
    }

    fun clearWebDav() {
        prefs.edit()
            .remove("webdav_url")
            .remove("webdav_user")
            .remove("webdav_password_vault")
            .remove("fp_webdav")
            .remove("etag_webdav")
            .apply()
    }

    private fun lastFingerprint(target: Target): String? =
        prefs.getString("fp_${target.name.lowercase()}", null)

    private fun rememberSync(target: Target, fingerprint: String, etag: String? = null) {
        prefs.edit()
            .putString("fp_${target.name.lowercase()}", fingerprint)
            .putLong("last_sync_at", System.currentTimeMillis())
            .apply {
                if (etag != null) putString("etag_webdav", etag)
            }
            .apply()
    }

    /**
     * Compare local et distant sans rien écrire. Le mot de passe de
     * synchronisation sert à chiffrer l'export local et à déchiffrer le
     * distant pour l'empreinte et l'aperçu ; il n'est pas stocké.
     */
    suspend fun check(target: Target, syncPassword: String): Result<Check> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(syncPassword.isNotBlank()) {
                    "Mot de passe de synchronisation requis (le contenu part toujours chiffré)"
                }
                val localPlain = localPlainJson(syncPassword)
                val localFp = SyncLogic.fingerprint(localPlain)
                val remoteEnvelope = readRemote(target)
                if (remoteEnvelope == null) {
                    return@runCatching Check(
                        target = target,
                        decision = SyncLogic.decide(localFp, null, lastFingerprint(target)),
                        localFingerprint = localFp,
                    )
                }
                val remotePlain = PortableBackupCrypto.decryptJson(remoteEnvelope, syncPassword)
                val remoteFp = SyncLogic.fingerprint(remotePlain)
                Check(
                    target = target,
                    decision = SyncLogic.decide(localFp, remoteFp, lastFingerprint(target)),
                    remotePreview = backupCoordinator.inspect(remoteEnvelope, syncPassword)
                        .getOrNull(),
                    localFingerprint = localFp,
                    remoteFingerprint = remoteFp,
                )
            }
        }

    /**
     * Envoie l'état local chiffré. Sans [force], refuse si le distant a
     * changé depuis la dernière synchronisation (conflit) : l'écrasement
     * exige le choix explicite de l'utilisateur après présentation.
     */
    suspend fun push(
        target: Target,
        syncPassword: String,
        force: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(syncPassword.isNotBlank()) { "Mot de passe de synchronisation requis" }
            if (!force) {
                val check = check(target, syncPassword).getOrThrow()
                require(
                    check.decision == SyncLogic.Decision.PUSH ||
                        check.decision == SyncLogic.Decision.FIRST_PUSH ||
                        check.decision == SyncLogic.Decision.UP_TO_DATE,
                ) {
                    "Le distant a changé depuis la dernière synchronisation : " +
                        "fusion ou choix explicite requis, rien n'a été écrasé"
                }
                if (check.decision == SyncLogic.Decision.UP_TO_DATE) {
                    return@runCatching "Déjà à jour, rien à envoyer"
                }
            }
            val envelope = backupCoordinator.exportJson(
                writeLocalSnapshot = false,
                password = syncPassword,
            ).getOrThrow()
            val plain = PortableBackupCrypto.decryptJson(envelope, syncPassword)
            val etag = writeRemote(target, envelope)
            rememberSync(target, SyncLogic.fingerprint(plain), etag)
            "État local envoyé (chiffré) vers " +
                if (target == Target.SAF_FILE) "le fichier choisi" else "votre serveur WebDAV"
        }
    }

    /**
     * Récupère le distant : fusion sans perte par défaut, remplacement
     * seulement si [replace] (choix explicite après aperçu).
     */
    suspend fun pull(
        target: Target,
        syncPassword: String,
        replace: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(syncPassword.isNotBlank()) { "Mot de passe de synchronisation requis" }
            val remoteEnvelope = readRemote(target)
                ?: error("Aucun contenu distant à récupérer")
            val remotePlain = PortableBackupCrypto.decryptJson(remoteEnvelope, syncPassword)
            val remoteFp = SyncLogic.fingerprint(remotePlain)
            backupCoordinator.restore(
                raw = remoteEnvelope,
                merge = !replace,
                password = syncPassword,
            ).getOrThrow()
            if (replace) {
                rememberSync(target, remoteFp)
            } else {
                // Après fusion, l'état local peut différer du distant : la
                // base devient le distant récupéré, le prochain envoi
                // proposera la fusion remontante sans conflit fabriqué.
                rememberSync(target, remoteFp)
            }
            if (replace) {
                "Contenu distant restauré en remplacement (choix explicite)"
            } else {
                "Contenu distant fusionné sans perte"
            }
        }
    }

    private suspend fun localPlainJson(syncPassword: String): String {
        val envelope = backupCoordinator.exportJson(
            writeLocalSnapshot = false,
            password = syncPassword,
        ).getOrThrow()
        return PortableBackupCrypto.decryptJson(envelope, syncPassword)
    }

    // ------------------------------------------------------------ transports

    private fun readRemote(target: Target): String? = when (target) {
        Target.SAF_FILE -> {
            val uri = prefs.getString("saf_uri", null)?.let(Uri::parse)
                ?: error("Aucun fichier de synchronisation choisi")
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
            raw?.takeIf { it.isNotBlank() }
        }
        Target.WEBDAV -> webDavGet()
    }

    /** Rend l'ETag éventuel du serveur. */
    private fun writeRemote(target: Target, envelope: String): String? = when (target) {
        Target.SAF_FILE -> {
            val uri = prefs.getString("saf_uri", null)?.let(Uri::parse)
                ?: error("Aucun fichier de synchronisation choisi")
            val written = context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(envelope.toByteArray(Charsets.UTF_8))
                true
            } ?: false
            require(written) { "Écriture du fichier de synchronisation impossible" }
            null
        }
        Target.WEBDAV -> webDavPut(envelope)
    }

    private fun webDavConnection(method: String): HttpURLConnection {
        val url = prefs.getString("webdav_url", null)
            ?: error("Serveur WebDAV non configuré")
        SyncLogic.validateWebDavUrl(url).getOrThrow()
        // §chantier-M : WebDAV distant bloqué en hors-ligne strict (le
        // fichier SAF local et un serveur domestique restent utilisables).
        if (dev.endlesssea.core.net.OfflinePolicy.blocksUrl(
                dev.endlesssea.app.net.MobileData.strictOffline(context), url,
            )
        ) {
            error(dev.endlesssea.core.net.OfflinePolicy.blockedMessage(url))
        }
        val username = prefs.getString("webdav_user", "").orEmpty()
        val password = vault.decrypt(prefs.getString("webdav_password_vault", null))
            ?: error("Mot de passe WebDAV absent du coffre : reconfigurer")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty(
            "Authorization",
            SyncLogic.basicAuthHeader(username, password),
        )
        connection.setRequestProperty("User-Agent", "EndlessSea")
        return connection
    }

    private fun webDavGet(): String? {
        val connection = webDavConnection("GET")
        try {
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    connection.getHeaderField("ETag")?.let { etag ->
                        prefs.edit().putString("etag_webdav", etag).apply()
                    }
                    val bytes = connection.inputStream.use { it.readBytes() }
                    require(bytes.size <= MAX_REMOTE_BYTES) {
                        "Contenu distant trop volumineux"
                    }
                    bytes.toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> error("WebDAV : réponse $code à la lecture")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun webDavPut(envelope: String): String? {
        val connection = webDavConnection("PUT")
        try {
            // If-Match : si le fichier a changé entre lecture et écriture,
            // le serveur refuse (412) au lieu d'écraser silencieusement.
            prefs.getString("etag_webdav", null)?.let { etag ->
                connection.setRequestProperty("If-Match", etag)
            }
            val bytes = envelope.toByteArray(Charsets.UTF_8)
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            return when (val code = connection.responseCode) {
                in 200..299 -> connection.getHeaderField("ETag")
                HttpURLConnection.HTTP_PRECON_FAILED -> error(
                    "Conflit WebDAV : le fichier distant a changé entre-temps, " +
                        "rien n'a été écrasé",
                )
                else -> error("WebDAV : réponse $code à l'écriture")
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val FILE = "es_sync_p6"
        const val MAX_REMOTE_BYTES = 24L * 1024L * 1024L
    }
}
