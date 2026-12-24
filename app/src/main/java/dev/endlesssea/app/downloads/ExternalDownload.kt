package dev.endlesssea.app.downloads

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Environment

/**
 * §tranche14-H — téléchargement extérieur, branchement Android.
 *
 * Deux méthodes, décidées par [ExternalDownloadSpec] (pure, testée) :
 *  - [system]: gestionnaire Android, destination **publique annoncée**
 *    `Downloads/EndlessSea/<nom>`, en-têtes assainis transmis, réseau et
 *    charge selon les réglages existants, identifiant conservé pour le
 *    suivi ([systemStatus]) ;
 *  - [otherApp]: sélecteur Android (`createChooser`), EndlessSea exclue
 *    de ses propres candidates, absence d'application compatible gérée
 *    par un message clair plutôt qu'un sélecteur vide.
 *
 * Honnêteté : Android n'a pas d'intent standard « télécharge cette URL ».
 * Certaines applications téléchargeront, d'autres liront ou ouvriront la
 * page — la feuille de choix le dit avant l'envoi, et les cookies de
 * session / le proxy d'EndlessSea ne suivent jamais.
 */
object ExternalDownload {

    /** Résultat d'un envoi extérieur : succès ou raison affichable. */
    data class SendResult(
        val success: Boolean,
        val message: String,
        /** Identifiant du gestionnaire Android, si envoi système. */
        val systemId: Long? = null,
    )

    /** État suivi d'un téléchargement système déjà enfilé. */
    data class SystemStatus(
        /** DownloadManager.STATUS_* ou -1 si introuvable. */
        val status: Int,
        val label: String,
        val finished: Boolean,
        val failed: Boolean,
    )

    /**
     * Compatibilité historique : vrai si au moins une méthode extérieure
     * est éligible pour ce lien (le type de flux est enfin regardé).
     */
    fun canHandle(url: String): Boolean {
        val kind = ExternalDownloadSpec.classify(url, null)
        return kind != ExternalStreamKind.UNSUPPORTED &&
            kind != ExternalStreamKind.LOCAL
    }

    /**
     * Envoi au gestionnaire Android. Refuse tout flux non direct avec la
     * raison de la spécification — plus jamais de playlist `.m3u8`
     * téléchargée sous un nom de vidéo.
     */
    fun system(
        context: Context,
        url: String,
        spec: ExternalDownloadSpec.Spec,
        title: String,
        description: String = "",
        wifiOnly: Boolean = false,
        requireCharging: Boolean = false,
    ): SendResult {
        val eligibility = spec.eligibility(ExternalDownloadMethod.SYSTEM)
        if (!eligibility.eligible) {
            return SendResult(
                success = false,
                message = eligibility.reason
                    ?: "Ce lien ne peut pas passer par le gestionnaire Android.",
            )
        }
        return runCatching {
            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE)
                as? DownloadManager
                ?: return SendResult(
                    success = false,
                    message = "Gestionnaire Android indisponible sur cet appareil.",
                )
            val request = DownloadManager.Request(Uri.parse(url.trim()))
                .setTitle(title.ifBlank { spec.fileName })
                .setDescription(
                    description.ifBlank {
                        "Téléchargement · ${ExternalDownloadSpec.SYSTEM_DESTINATION_LABEL}"
                    },
                )
                .setMimeType(spec.mimeType)
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
                )
                // Destination publique et annoncée, plus le dossier privé
                // de l'application supprimé à la désinstallation.
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "EndlessSea/${spec.fileName}",
                )
                .setAllowedNetworkTypes(
                    if (wifiOnly) {
                        DownloadManager.Request.NETWORK_WIFI
                    } else {
                        DownloadManager.Request.NETWORK_WIFI or
                            DownloadManager.Request.NETWORK_MOBILE
                    },
                )
                .setRequiresCharging(requireCharging)
            // En-têtes du lien, assainis par la spécification : Referer,
            // User-Agent, Cookie… Les cookies de session et le proxy
            // d'EndlessSea ne suivent pas (dit dans la feuille).
            spec.headers.forEach { (name, value) ->
                request.addRequestHeader(name, value)
            }
            val id = manager.enqueue(request)
            SendResult(
                success = true,
                message = "Envoyé au gestionnaire Android · " +
                    "${ExternalDownloadSpec.SYSTEM_DESTINATION_LABEL}/${spec.fileName}",
                systemId = id,
            )
        }.getOrElse { error ->
            SendResult(success = false, message = systemErrorMessage(error))
        }
    }

    /** Ancienne signature conservée, désormais éligibilité + en-têtes réels. */
    fun system(
        context: Context,
        url: String,
        name: String,
        headers: Map<String, String> = emptyMap(),
    ): Boolean {
        val spec = ExternalDownloadSpec.spec(
            url = url,
            streamType = null,
            headers = headers,
            fileName = name,
        )
        return system(context, url, spec, title = name).success
    }

    /**
     * Sélecteur « autre application ». Pré-vérifie les candidates en
     * excluant EndlessSea elle-même (elle répond à l’intent VIEW vidéo générique :
     * sans exclusion, le sélecteur la proposerait en boucle).
     */
    fun otherApp(
        context: Context,
        url: String,
        spec: ExternalDownloadSpec.Spec,
        title: String,
    ): SendResult {
        val eligibility = spec.eligibility(ExternalDownloadMethod.OTHER_APP)
        if (!eligibility.eligible) {
            return SendResult(
                success = false,
                message = eligibility.reason
                    ?: "Ce lien ne peut pas être ouvert par une autre application.",
            )
        }
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull()
            ?: return SendResult(success = false, message = "Lien invalide.")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, spec.mimeType)
            clipData = ClipData.newRawUri(title.ifBlank { spec.fileName }, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_TITLE, title.ifBlank { spec.fileName })
            if (spec.headers.isNotEmpty()) {
                // Mêmes formes d'extras que le lecteur externe : tableau
                // de paires + chaîne « Nom : valeur ». Chaque application
                // décide de les honorer — averti dans la feuille.
                putExtra(
                    "headers",
                    spec.headers.flatMap { (name, value) -> listOf(name, value) }
                        .toTypedArray(),
                )
                putExtra(
                    "http-header-fields",
                    spec.headers.joinToString(",") { (name, value) -> "$name: $value" },
                )
            }
        }
        val candidates = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY,
            )
        }.getOrDefault(emptyList())
            .filter { it.activityInfo?.packageName != context.packageName }
        if (candidates.isEmpty()) {
            return SendResult(
                success = false,
                message = "Aucune application de téléchargement compatible " +
                    "trouvée sur cet appareil.",
            )
        }
        val chooserTitle = when (spec.kind) {
            ExternalStreamKind.EMBED -> "Ouvrir la page avec…"
            ExternalStreamKind.MAGNET, ExternalStreamKind.TORRENT_FILE ->
                "Ouvrir avec…"
            ExternalStreamKind.LOCAL -> "Ouvrir avec…"
            else -> "Télécharger avec…"
        }
        return runCatching {
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                // Exclure notre propre activité du sélecteur (API 24+).
                putExtra(
                    Intent.EXTRA_EXCLUDE_COMPONENTS,
                    arrayOf(
                        ComponentName(
                            context.packageName,
                            "dev.endlesssea.app.MainActivity",
                        ),
                    ),
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            SendResult(
                success = true,
                message = "Choisissez l'application dans le sélecteur Android.",
            )
        }.getOrElse { error ->
            SendResult(
                success = false,
                message = if (error is ActivityNotFoundException) {
                    "Aucune application de téléchargement compatible " +
                        "trouvée sur cet appareil."
                } else {
                    "Impossible d'ouvrir le sélecteur Android."
                },
            )
        }
    }

    /**
     * Ancien point d'entrée « autre application », désormais branché sur
     * le vrai sélecteur (avant : `ACTION_VIEW` brut, aucun appelant).
     */
    fun openElsewhere(context: Context, url: String): Boolean {
        val spec = ExternalDownloadSpec.spec(
            url = url,
            streamType = null,
            headers = emptyMap(),
            fileName = "video",
        )
        return otherApp(context, url, spec, title = "").success
    }

    /** Suivi d'un envoi système : état + raison traduite si échec. */
    fun systemStatus(context: Context, systemId: Long): SystemStatus? {
        if (systemId <= 0L) return null
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE)
            as? DownloadManager ?: return null
        var cursor: Cursor? = null
        return runCatching {
            cursor = manager.query(
                DownloadManager.Query().setFilterById(systemId),
            )
            val c = cursor ?: return null
            if (!c.moveToFirst()) return null
            val status = c.getInt(
                c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS),
            )
            val reason = c.getInt(
                c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON),
            )
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> SystemStatus(
                    status = status,
                    label = "Terminé dans ${ExternalDownloadSpec.SYSTEM_DESTINATION_LABEL}",
                    finished = true,
                    failed = false,
                )
                DownloadManager.STATUS_FAILED -> SystemStatus(
                    status = status,
                    label = "Échec du gestionnaire Android : ${systemReasonLabel(reason)}",
                    finished = true,
                    failed = true,
                )
                DownloadManager.STATUS_PAUSED -> SystemStatus(
                    status = status,
                    label = "En pause dans le gestionnaire Android",
                    finished = false,
                    failed = false,
                )
                DownloadManager.STATUS_PENDING -> SystemStatus(
                    status = status,
                    label = "En attente dans le gestionnaire Android",
                    finished = false,
                    failed = false,
                )
                else -> SystemStatus(
                    status = status,
                    label = "En cours dans le gestionnaire Android",
                    finished = false,
                    failed = false,
                )
            }
        }.getOrNull().also { cursor?.close() }
    }

    private fun systemReasonLabel(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "espace insuffisant"
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "fichier déjà existant"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "trop de redirections"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE ->
            "le serveur a refusé (lien expiré ou en-têtes requis)"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "erreur de transfert HTTP"
        DownloadManager.ERROR_CANNOT_RESUME -> "reprise impossible"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "stockage introuvable"
        DownloadManager.ERROR_FILE_ERROR -> "erreur d'écriture du fichier"
        in 400..599 -> "le serveur a répondu $reason"
        else -> "raison inconnue ($reason)"
    }

    private fun systemErrorMessage(error: Throwable): String = when (error) {
        is SecurityException ->
            "Le gestionnaire Android a refusé l'accès au dossier Downloads."
        is IllegalArgumentException ->
            "Lien refusé par le gestionnaire Android (adresse invalide)."
        else -> "Impossible d'envoyer au gestionnaire Android."
    }
}

/**
 * Registre local des envois extérieurs + méthode par défaut.
 *
 * Fichier de préférences dédié (même patron que les autres stores
 * opt-in) : aucune clé existante n'est touchée, aucune donnée ni réglage
 * n'est perdu. Le registre ne stocke que la clé anti-doublon (empreinte),
 * l'horodatage et l'identifiant système — jamais d'URL en clair, jamais
 * de valeur d'en-tête, zéro télémétrie.
 */
object ExternalDownloadStore {

    private const val PREFS = "endless_sea_external_downloads"
    private const val KEY_METHOD = "download_method_preference"
    private const val PREFIX_SENT = "sent:"
    private const val PREFIX_SYSTEM_ID = "system_id:"
    private const val MAX_ENTRIES = 200

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun methodPreference(context: Context): DownloadMethodPreference =
        DownloadMethodPreference.decode(prefs(context).getString(KEY_METHOD, null))

    fun setMethodPreference(context: Context, preference: DownloadMethodPreference) {
        prefs(context).edit().putString(KEY_METHOD, preference.id).apply()
    }

    /** Horodatage du dernier envoi pour cette clé, ou null. */
    fun lastSentAtMs(context: Context, dedupeKey: String): Long? =
        prefs(context).getLong(PREFIX_SENT + dedupeKey, 0L).takeIf { it > 0L }

    fun systemId(context: Context, dedupeKey: String): Long? =
        prefs(context).getLong(PREFIX_SYSTEM_ID + dedupeKey, 0L).takeIf { it > 0L }

    /** §tranche15-B : envois récents (horodatage + id système, jamais d'URL). */
    data class RecentSend(val atMs: Long, val systemId: Long?)

    fun recentSends(context: Context, limit: Int = 20): List<RecentSend> {
        val all = prefs(context).all
        return all.entries
            .filter { it.key.startsWith(PREFIX_SENT) }
            .mapNotNull { entry ->
                val at = (entry.value as? Long)?.takeIf { it > 0L } ?: return@mapNotNull null
                val key = entry.key.removePrefix(PREFIX_SENT)
                RecentSend(at, (all[PREFIX_SYSTEM_ID + key] as? Long)?.takeIf { it > 0L })
            }
            .sortedByDescending { it.atMs }
            .take(limit.coerceIn(1, 200))
    }

    fun recordSent(
        context: Context,
        dedupeKey: String,
        systemId: Long? = null,
        atMs: Long = System.currentTimeMillis(),
    ) {
        val p = prefs(context)
        val edit = p.edit().putLong(PREFIX_SENT + dedupeKey, atMs)
        if (systemId != null && systemId > 0L) {
            edit.putLong(PREFIX_SYSTEM_ID + dedupeKey, systemId)
        }
        edit.apply()
        prune(context)
    }

    /** Borne le registre : les envois les plus anciens partent d'abord. */
    private fun prune(context: Context) {
        val p = prefs(context)
        val sent = p.all.entries
            .filter { it.key.startsWith(PREFIX_SENT) }
            .mapNotNull { entry ->
                (entry.value as? Long)?.let { entry.key to it }
            }
        if (sent.size <= MAX_ENTRIES) return
        val edit = p.edit()
        sent.sortedBy { it.second }
            .take(sent.size - MAX_ENTRIES)
            .forEach { (key, _) ->
                edit.remove(key)
                edit.remove(PREFIX_SYSTEM_ID + key.removePrefix(PREFIX_SENT))
            }
        edit.apply()
    }
}
