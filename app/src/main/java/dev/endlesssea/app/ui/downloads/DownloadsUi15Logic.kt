package dev.endlesssea.app.ui.downloads

import java.text.Normalizer

/**
 * §tranche15-B — logique pure de l'interface téléchargements et sorties.
 * Chaque fonction ici a un appelant d'interface réel (écran, cartes,
 * sélection, détails, torrent/IPTV) : aucun squelette, aucune logique
 * orpheline. Testée par DownloadsUi15LogicTest (non exécutée ici :
 * compilation interdite dans cette tranche).
 */
object DownloadsUi15Logic {

    // ---- Recherche locale dans les téléchargements -----------------------
    // Références : recherche locale présente chez presque toutes les
    // applications comparées ; EndlessSea n'avait que des filtres.
    /** Minuscules + accents retirés : « episode » trouve « Épisode ». */
    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    fun matchesQuery(row: DownloadRowUi, query: String): Boolean {
        val q = fold(query.trim())
        if (q.isBlank()) return true
        val haystack = fold(
            listOf(row.title, row.seriesTitle, row.detail, row.server, row.quality, row.language)
                .joinToString(" "),
        )
        // Tous les mots doivent être présents (ordre libre).
        return q.split(Regex("\\s+")).all { it in haystack }
    }

    // ---- Tap sur une carte : jamais « lire » un fichier inachevé ---------
    enum class CardTap { PLAY, DETAILS, TOGGLE_SELECTION }

    fun cardTap(status: String, selecting: Boolean): CardTap = when {
        selecting -> CardTap.TOGGLE_SELECTION
        status == "COMPLETED" -> CardTap.PLAY
        else -> CardTap.DETAILS
    }

    /** Libellé honnête de la croix : supprimer un terminé, annuler sinon. */
    fun cancelLabel(status: String): String =
        if (status == "COMPLETED") "Supprimer le fichier" else "Annuler le téléchargement"

    // ---- Prêt hors-ligne, visible ----------------------------------------
    /** Un terminé est lisible sans réseau ; sous-titres locaux = bonus dit. */
    fun offlineReady(row: DownloadRowUi): Boolean = row.status == "COMPLETED"

    fun offlineBadge(row: DownloadRowUi): String? = when {
        row.status != "COMPLETED" -> null
        row.hasLocalSubtitles -> "Hors ligne · sous-titres inclus"
        else -> "Prêt hors ligne"
    }

    fun readyCount(rows: List<DownloadRowUi>): Int = rows.count { offlineReady(it) }

    // ---- Sélection multiple ----------------------------------------------
    data class SelectionSummary(
        val count: Int,
        val totalBytes: Long,
        /** Octets libérables = fichiers terminés sélectionnés seulement. */
        val releasableBytes: Long,
        val pausable: Int,
        val resumable: Int,
        val completed: Int,
        val active: Int,
    ) {
        val canPause: Boolean get() = pausable > 0
        val canResume: Boolean get() = resumable > 0
        val canDelete: Boolean get() = count > 0
    }

    fun selectionSummary(rows: List<DownloadRowUi>, selectedIds: Set<String>): SelectionSummary {
        val sel = rows.filter { it.id in selectedIds }
        return SelectionSummary(
            count = sel.size,
            totalBytes = sel.sumOf { it.totalBytes.coerceAtLeast(0L) },
            releasableBytes = sel.filter { it.status == "COMPLETED" }
                .sumOf { it.totalBytes.coerceAtLeast(0L) },
            pausable = sel.count {
                it.status in setOf("DOWNLOADING", "QUEUED", "PROBING", "VERIFYING", "MERGING")
            },
            resumable = sel.count { it.status in setOf("PAUSED", "FAILED", "CANCELLED") },
            completed = sel.count { it.status == "COMPLETED" },
            active = sel.count {
                it.status in setOf("DOWNLOADING", "QUEUED", "PROBING", "VERIFYING", "MERGING", "PAUSED")
            },
        )
    }

    /** Bascule d'identifiant, jamais de doublon. */
    fun toggle(selectedIds: Set<String>, id: String): Set<String> =
        if (id in selectedIds) selectedIds - id else selectedIds + id

    // ---- Variantes : file / hors-ligne et grille d'affiches --------------
    /** Section « File » = tout ce qui n'est pas terminé ; « Hors ligne » = terminé. */
    fun queueRows(rows: List<DownloadRowUi>): List<DownloadRowUi> =
        rows.filter { it.status != "COMPLETED" }

    fun offlineRows(rows: List<DownloadRowUi>): List<DownloadRowUi> =
        rows.filter { it.status == "COMPLETED" }

    // ---- Destination de stockage, dite clairement -------------------------
    enum class Destination { CHOSEN_FOLDER, PUBLIC_MOVIES, UNKNOWN }

    fun destination(storageRoot: String?): Destination =
        if (storageRoot.isNullOrBlank()) Destination.PUBLIC_MOVIES else Destination.CHOSEN_FOLDER

    fun destinationLabel(storageRoot: String?): String = when (destination(storageRoot)) {
        Destination.CHOSEN_FOLDER -> "Dossier choisi (carte SD possible) : " +
            runCatching {
                java.net.URLDecoder.decode(
                    storageRoot!!.substringAfterLast("/").substringAfterLast("%2F"),
                    "UTF-8",
                )
            }.getOrDefault("").ifBlank { "dossier autorisé" }
        Destination.PUBLIC_MOVIES -> "Dossier public Movies/EndlessSea (stockage interne)"
        Destination.UNKNOWN -> "Destination inconnue"
    }

    // ---- Torrent : validation visible avant envoi -------------------------
    enum class MagnetState { EMPTY, VALID, INVALID }

    fun magnetState(text: String): MagnetState {
        val t = text.trim()
        return when {
            t.isEmpty() -> MagnetState.EMPTY
            t.startsWith("magnet:?", ignoreCase = true) &&
                (t.contains("xt=urn:btih:", ignoreCase = true) ||
                    t.contains("xt=urn:btmh:", ignoreCase = true)) -> MagnetState.VALID
            else -> MagnetState.INVALID
        }
    }

    fun magnetHint(text: String): String = when (magnetState(text)) {
        MagnetState.EMPTY -> "Colle un lien magnet complet, ou importe un fichier .torrent."
        MagnetState.VALID -> "Magnet reconnu. Rien n'est recherché pour toi."
        MagnetState.INVALID ->
            "Ce texte n'est pas un magnet complet (il doit commencer par magnet:? et contenir xt=urn:btih:)."
    }

    // ---- IPTV : favoris, groupes, téléchargement honnête ------------------
    /** Clé de favori = empreinte de l'URL, jamais l'URL (identifiants possibles). */
    fun channelKey(url: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(url.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun channelGroups(groups: List<String>): List<String> =
        groups.map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()

    /**
     * Un direct (HLS/UDP/RTSP…) ne se « télécharge » pas comme un fichier :
     * seul un fichier direct http(s) (mp4/mkv…) peut partir vers la feuille
     * de choix extérieur. Le reste est refusé avec raison, jamais simulé.
     */
    fun iptvDownloadable(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return (path.startsWith("http://") || path.startsWith("https://")) &&
            listOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".m4v").any { path.endsWith(it) }
    }

    fun iptvDownloadRefusal(url: String): String? =
        if (iptvDownloadable(url)) null
        else "Direct ou flux en continu : pas de fichier à télécharger. " +
            "L'enregistrement d'un direct n'est pas proposé."

    // ---- Notifications : état visible dans l'interface --------------------
    enum class NotificationState { ALLOWED, BLOCKED, NOT_REQUIRED }

    fun notificationState(sdkInt: Int, permissionGranted: Boolean, notificationsEnabled: Boolean): NotificationState =
        when {
            sdkInt < 33 && notificationsEnabled -> NotificationState.NOT_REQUIRED
            !notificationsEnabled -> NotificationState.BLOCKED
            permissionGranted -> NotificationState.ALLOWED
            else -> NotificationState.BLOCKED
        }

    fun notificationLabel(state: NotificationState): String = when (state) {
        NotificationState.ALLOWED -> "Notifications de téléchargement activées"
        NotificationState.NOT_REQUIRED -> "Notifications de téléchargement activées"
        NotificationState.BLOCKED ->
            "Notifications bloquées : la fin et les échecs ne seront pas annoncés hors de l'app"
    }
}
