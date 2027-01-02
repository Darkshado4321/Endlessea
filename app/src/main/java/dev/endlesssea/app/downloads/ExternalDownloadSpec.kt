package dev.endlesssea.app.downloads

import java.security.MessageDigest
import java.util.Locale

/**
 * §tranche14-H — spécification pure du téléchargement extérieur.
 *
 * Aucun Android ici (ni Uri, ni Intent, ni DownloadManager) : l'éligibilité
 * par type de flux, le nom de fichier, l'assainissement des en-têtes, les
 * avertissements honnêtes et la clé anti-doublon sont décidés ici et
 * testés sans appareil. [ExternalDownload] ne fait que traduire en
 * intents / requêtes système.
 *
 * Règles (rapport F §9.1) :
 *  - fichier direct http(s) : interne, gestionnaire Android et autre
 *    application sont éligibles ;
 *  - HLS / DASH : le gestionnaire Android ne récupérerait que la
 *    playlist / le manifeste → refusé avec raison ; autre application
 *    possible mais avertie ;
 *  - page / embed : jamais présenté comme un téléchargement ;
 *  - magnet / torrent : pas de gestionnaire Android, sélecteur seulement ;
 *  - local (file:/content:) : ouverture seulement.
 *
 * Aucune valeur d'en-tête n'apparaît dans les raisons/avertissements ni
 * dans la clé anti-doublon.
 */

/** Méthode choisie pour un téléchargement. */
enum class ExternalDownloadMethod(val id: String) {
    INTERNAL("internal"),
    SYSTEM("system"),
    OTHER_APP("other_app"),
}

/** Préférence durable : toujours demander, ou une méthode par défaut. */
enum class DownloadMethodPreference(val id: String) {
    ASK("ask"),
    INTERNAL("internal"),
    SYSTEM("system"),
    OTHER_APP("other_app"),
    ;

    val methodOrNull: ExternalDownloadMethod?
        get() = when (this) {
            ASK -> null
            INTERNAL -> ExternalDownloadMethod.INTERNAL
            SYSTEM -> ExternalDownloadMethod.SYSTEM
            OTHER_APP -> ExternalDownloadMethod.OTHER_APP
        }

    companion object {
        fun decode(raw: String?): DownloadMethodPreference =
            entries.firstOrNull { it.id == raw?.trim()?.lowercase(Locale.ROOT) } ?: ASK

        fun of(method: ExternalDownloadMethod): DownloadMethodPreference = when (method) {
            ExternalDownloadMethod.INTERNAL -> INTERNAL
            ExternalDownloadMethod.SYSTEM -> SYSTEM
            ExternalDownloadMethod.OTHER_APP -> OTHER_APP
        }
    }
}

/** Nature réelle du lien, indépendante du libellé affiché. */
enum class ExternalStreamKind {
    DIRECT, HLS, DASH, EMBED, MAGNET, TORRENT_FILE, LOCAL, UNSUPPORTED
}

/** Éligibilité d'une méthode, avec raison affichable quand elle est refusée. */
data class ExternalMethodEligibility(
    val method: ExternalDownloadMethod,
    val eligible: Boolean,
    /** Raison du refus, affichée telle quelle sous la ligne désactivée. */
    val reason: String? = null,
    /** Avertissement propre à cette méthode (éligible mais risquée). */
    val warning: String? = null,
)

object ExternalDownloadSpec {

    // §optimisation-vitesse : Regex pré-compilés une fois (sanitize de
    // nom de fichier lors de la création de tâche).
    private val reWhitespace = Regex("""\s+""")

    const val MAX_HEADERS = 16
    const val MAX_HEADER_VALUE_CHARS = 2_048
    const val MAX_FILE_NAME_CHARS = 120

    /** Destination publique annoncée du gestionnaire Android. */
    const val SYSTEM_DESTINATION_LABEL = "Downloads/EndlessSea"

    private val FORBIDDEN_HEADERS = setOf(
        "host", "content-length", "connection", "proxy-connection",
        "transfer-encoding", "accept-encoding",
    )

    private val DIRECT_EXTS = setOf(
        "mp4", "mkv", "webm", "m4v", "mov", "avi", "ts", "flv", "wmv", "mpg", "mpeg",
    )

    /** Extensions préservées telles quelles dans le nom final. */
    private val PRESERVED_EXTS = DIRECT_EXTS + setOf(
        "mp3", "m4a", "aac", "ogg", "opus", "flac", "zip", "srt", "vtt", "ass",
    )

    data class Spec(
        val kind: ExternalStreamKind,
        val mimeType: String,
        /** Nom final assaini, accents et extension préservés. */
        val fileName: String,
        /** En-têtes assainis, prêts à transmettre (jamais affichés). */
        val headers: List<Pair<String, String>>,
        /** Vrai si le lien exige des en-têtes d'accès (Referer, cookies…). */
        val requiresHeaders: Boolean,
        /** Vrai si un en-tête a été écarté (format invalide ou limite). */
        val headersDropped: Boolean,
        val methods: List<ExternalMethodEligibility>,
        /** Avertissements communs, à montrer avant l'envoi. */
        val warnings: List<String>,
    ) {
        fun eligibility(method: ExternalDownloadMethod): ExternalMethodEligibility =
            methods.first { it.method == method }

        fun isEligible(method: ExternalDownloadMethod): Boolean =
            eligibility(method).eligible
    }

    /**
     * Classification prudente : le type déclaré explicite fait foi, sauf
     * quand le chemin contredit un « fichier direct » (`.m3u8`/`.mpd`
     * signés), et un embed déclaré n'est jamais promu en fichier direct
     * sous prétexte que son URL se termine par `.mp4`.
     */
    fun classify(url: String, streamType: String?): ExternalStreamKind {
        val clean = url.trim()
        if (clean.isEmpty()) return ExternalStreamKind.UNSUPPORTED
        val lower = clean.lowercase(Locale.ROOT)
        val declared = streamType?.trim()?.uppercase(Locale.ROOT).orEmpty()
        val path = lower.substringBefore('#').substringBefore('?')
        return when {
            lower.startsWith("magnet:") ||
                (declared == "TORRENT" && !path.endsWith(".torrent")) ->
                ExternalStreamKind.MAGNET
            path.endsWith(".torrent") -> ExternalStreamKind.TORRENT_FILE
            lower.startsWith("file:") || lower.startsWith("content:") ->
                ExternalStreamKind.LOCAL
            declared == "EMBED" -> ExternalStreamKind.EMBED
            declared == "DASH" || path.endsWith(".mpd") -> ExternalStreamKind.DASH
            declared == "HLS" || path.endsWith(".m3u8") -> ExternalStreamKind.HLS
            declared == "DIRECT_FILE" && (lower.startsWith("http://") ||
                lower.startsWith("https://")) -> ExternalStreamKind.DIRECT
            (lower.startsWith("http://") || lower.startsWith("https://")) &&
                path.substringAfterLast('.', "") in DIRECT_EXTS ->
                ExternalStreamKind.DIRECT
            lower.startsWith("http://") || lower.startsWith("https://") ->
                ExternalStreamKind.EMBED
            else -> ExternalStreamKind.UNSUPPORTED
        }
    }

    fun mimeType(url: String, kind: ExternalStreamKind): String = when (kind) {
        ExternalStreamKind.HLS -> "application/vnd.apple.mpegurl"
        ExternalStreamKind.DASH -> "application/dash+xml"
        ExternalStreamKind.MAGNET -> "application/x-bittorrent"
        ExternalStreamKind.TORRENT_FILE -> "application/x-bittorrent"
        ExternalStreamKind.EMBED -> "text/html"
        else -> {
            val path = url.substringBefore('?').substringBefore('#')
            when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "avi" -> "video/x-msvideo"
                "mov" -> "video/quicktime"
                "ts" -> "video/mp2t"
                "flv" -> "video/x-flv"
                "mp3" -> "audio/mpeg"
                "zip" -> "application/zip"
                else -> "video/*"
            }
        }
    }

    /**
     * Nom de fichier final : accents, apostrophes et crochets préservés,
     * seuls les caractères interdits par les systèmes de fichiers et les
     * caractères de contrôle sont remplacés. La troncature coupe le tronc,
     * jamais l'extension ; un point dans le titre (« Épisode 12.5 ») ne
     * prive plus le fichier de son extension.
     */
    fun safeFileName(
        name: String,
        kind: ExternalStreamKind = ExternalStreamKind.DIRECT,
        url: String = "",
    ): String {
        val cleaned = name
            .map { ch ->
                when {
                    ch.isISOControl() -> ' '
                    ch in charArrayOf('<', '>', ':', '"', '/', '\\', '|', '?', '*') -> '_'
                    else -> ch
                }
            }
            .joinToString("")
            .replace(reWhitespace, " ")
            .trim()
            .trim('.')
            .trim()

        val urlExt = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "").lowercase(Locale.ROOT)
            .takeIf { it in PRESERVED_EXTS }
        val fallbackExt = urlExt ?: when (kind) {
            ExternalStreamKind.HLS -> "ts"
            ExternalStreamKind.TORRENT_FILE -> "torrent"
            ExternalStreamKind.MAGNET -> null
            else -> "mp4"
        }

        if (cleaned.isBlank()) {
            return if (fallbackExt == null) "video" else "video.$fallbackExt"
        }

        val dot = cleaned.lastIndexOf('.')
        val nameExt = if (dot > 0) {
            cleaned.substring(dot + 1).lowercase(Locale.ROOT)
                .takeIf { it in PRESERVED_EXTS || it == "torrent" }
        } else {
            null
        }
        // Une extension de playlist/manifeste/page n'est pas l'extension
        // de la vidéo : on la remplace par celle du contenu réel.
        val stem: String
        val ext: String?
        when {
            nameExt != null -> {
                stem = cleaned.substring(0, dot).trim().trim('.').trim()
                ext = nameExt
            }
            dot > 0 && cleaned.substring(dot + 1).lowercase(Locale.ROOT) in
                setOf("m3u8", "mpd", "html", "htm", "php") -> {
                stem = cleaned.substring(0, dot).trim().trim('.').trim()
                ext = fallbackExt
            }
            else -> {
                stem = cleaned
                ext = fallbackExt
            }
        }
        val safeStem = stem.ifBlank { "video" }
        val suffix = ext?.let { ".$it" }.orEmpty()
        val maxStem = (MAX_FILE_NAME_CHARS - suffix.length).coerceAtLeast(1)
        val truncated = safeStem.take(maxStem).trim().trim('.').trim()
            .ifBlank { "video" }
        return truncated + suffix
    }

    /**
     * En-têtes assainis : noms valides, valeurs sans caractère de
     * contrôle (injection), bornés, doublons fusionnés (dernier gagnant,
     * casse ignorée), `User-Agent` d'abord. Même logique que le lanceur
     * de lecteur externe, réécrite ici pour le téléchargement.
     */
    fun sanitizeHeaders(headers: Map<String, String>): List<Pair<String, String>> {
        val byLowerName = LinkedHashMap<String, Pair<String, String>>()
        for ((rawName, rawValue) in headers) {
            val name = rawName.trim()
            val value = rawValue.trim()
            if (name.isEmpty() || value.isEmpty()) continue
            if (!name.all { it.isLetterOrDigit() || it == '-' || it == '_' }) continue
            if (name.lowercase(Locale.ROOT) in FORBIDDEN_HEADERS) continue
            if (value.length > MAX_HEADER_VALUE_CHARS) continue
            if (value.any { it.isISOControl() }) continue
            byLowerName[name.lowercase(Locale.ROOT)] = name to value
        }
        val all = byLowerName.values.toList()
        val userAgent = all.firstOrNull { it.first.equals("User-Agent", ignoreCase = true) }
        val ordered = if (userAgent == null) all else listOf(userAgent) + (all - userAgent)
        return ordered.take(MAX_HEADERS)
    }

    fun spec(
        url: String,
        streamType: String?,
        headers: Map<String, String>,
        fileName: String,
        subtitleCount: Int = 0,
        hasCustomFolder: Boolean = false,
    ): Spec {
        val kind = classify(url, streamType)
        val cleanHeaders = sanitizeHeaders(headers)
        val requiresHeaders = cleanHeaders.isNotEmpty()
        val dropped = headers.size > cleanHeaders.size

        val internal = when (kind) {
            ExternalStreamKind.LOCAL -> ExternalMethodEligibility(
                ExternalDownloadMethod.INTERNAL, eligible = false,
                reason = "Déjà sur l'appareil : rien à télécharger.",
            )
            ExternalStreamKind.UNSUPPORTED -> ExternalMethodEligibility(
                ExternalDownloadMethod.INTERNAL, eligible = false,
                reason = "Lien non pris en charge.",
            )
            else -> ExternalMethodEligibility(
                ExternalDownloadMethod.INTERNAL, eligible = true,
            )
        }
        val system = when (kind) {
            ExternalStreamKind.DIRECT -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = true,
            )
            ExternalStreamKind.HLS -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = false,
                reason = "Flux HLS : le gestionnaire Android ne récupérerait " +
                    "que la playlist, pas la vidéo.",
            )
            ExternalStreamKind.DASH -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = false,
                reason = "Flux DASH : le gestionnaire Android ne récupérerait " +
                    "que le manifeste, pas la vidéo.",
            )
            ExternalStreamKind.EMBED -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = false,
                reason = "Page de lecture : le gestionnaire Android " +
                    "téléchargerait la page, pas la vidéo.",
            )
            ExternalStreamKind.MAGNET, ExternalStreamKind.TORRENT_FILE ->
                ExternalMethodEligibility(
                    ExternalDownloadMethod.SYSTEM, eligible = false,
                    reason = "Lien torrent : le gestionnaire Android ne sait pas le traiter.",
                )
            ExternalStreamKind.LOCAL -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = false,
                reason = "Déjà sur l'appareil : rien à télécharger.",
            )
            ExternalStreamKind.UNSUPPORTED -> ExternalMethodEligibility(
                ExternalDownloadMethod.SYSTEM, eligible = false,
                reason = "Lien non pris en charge.",
            )
        }
        val other = when (kind) {
            ExternalStreamKind.UNSUPPORTED -> ExternalMethodEligibility(
                ExternalDownloadMethod.OTHER_APP, eligible = false,
                reason = "Lien non pris en charge.",
            )
            ExternalStreamKind.HLS, ExternalStreamKind.DASH ->
                ExternalMethodEligibility(
                    ExternalDownloadMethod.OTHER_APP, eligible = true,
                    warning = "Certaines applications savent télécharger ce flux, " +
                        "d'autres ouvriront seulement la lecture.",
                )
            ExternalStreamKind.EMBED -> ExternalMethodEligibility(
                ExternalDownloadMethod.OTHER_APP, eligible = true,
                warning = "C'est une page de lecture : elle sera ouverte, " +
                    "pas téléchargée comme une vidéo.",
            )
            else -> ExternalMethodEligibility(
                ExternalDownloadMethod.OTHER_APP, eligible = true,
                warning = "Android ne garantit pas le téléchargement : " +
                    "l'application choisie peut aussi simplement lire le lien.",
            )
        }

        val warnings = buildList {
            if (requiresHeaders) {
                add(
                    "Ce lien exige des en-têtes d'accès (Referer, cookies…). " +
                        "EndlessSea les transmet au gestionnaire Android, mais pas " +
                        "les cookies de session ni le proxy. Une autre application " +
                        "peut les ignorer : erreur 403 possible. Le téléchargement " +
                        "dans EndlessSea reste le plus fiable.",
                )
                add(
                    "Ces en-têtes d'accès seront partagés avec l'application " +
                        "que vous choisirez.",
                )
            }
            if (dropped) {
                add(
                    "Certains en-têtes n'ont pas pu être transmis " +
                        "(format invalide ou limite atteinte).",
                )
            }
            if (hasCustomFolder) {
                add(
                    "Le gestionnaire Android ne peut pas écrire dans votre " +
                        "dossier choisi (carte SD) : le fichier ira dans " +
                        "$SYSTEM_DESTINATION_LABEL.",
                )
            }
            if (subtitleCount > 0) {
                add(
                    "$subtitleCount sous-titre(s) associé(s) : ils ne sont " +
                        "téléchargés qu'avec la méthode EndlessSea.",
                )
            }
        }

        return Spec(
            kind = kind,
            mimeType = mimeType(url, kind),
            fileName = safeFileName(fileName, kind, url),
            headers = cleanHeaders,
            requiresHeaders = requiresHeaders,
            headersDropped = dropped,
            methods = listOf(internal, system, other),
            warnings = warnings,
        )
    }

    /**
     * Clé anti-doublon stable : média + épisode + qualité + langue +
     * méthode + empreinte de l'URL. Ni l'URL en clair ni aucun en-tête
     * ne sont stockés dans le registre.
     */
    fun dedupeKey(
        mediaId: String?,
        episodeId: String?,
        quality: String?,
        language: String?,
        method: ExternalDownloadMethod,
        url: String,
        fallbackTitle: String = "",
    ): String {
        val identity = listOf(
            mediaId.orEmpty().trim(),
            episodeId.orEmpty().trim(),
            quality.orEmpty().trim().uppercase(Locale.ROOT),
            language.orEmpty().trim().uppercase(Locale.ROOT),
            fallbackTitle.trim().lowercase(Locale.ROOT),
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$identity|${method.id}|${url.trim()}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "${method.id}:$digest"
    }

    /** État interne croisé avec un envoi extérieur déjà enregistré. */
    enum class DuplicateDecision {
        /** Aucun doublon connu : envoyer directement. */
        NONE,
        /** Déjà envoyé dehors : demander confirmation. */
        ALREADY_SENT,
        /** Téléchargement interne actif : demander + proposer la pause. */
        INTERNAL_ACTIVE,
        /** Déjà terminé dans EndlessSea : demander confirmation. */
        INTERNAL_DONE,
    }

    fun duplicateDecision(
        internalStatus: String?,
        alreadySentAtMs: Long?,
    ): DuplicateDecision = when {
        alreadySentAtMs != null && alreadySentAtMs > 0L ->
            DuplicateDecision.ALREADY_SENT
        internalStatus in ACTIVE_INTERNAL_STATUSES ->
            DuplicateDecision.INTERNAL_ACTIVE
        internalStatus == "COMPLETED" -> DuplicateDecision.INTERNAL_DONE
        else -> DuplicateDecision.NONE
    }

    private val ACTIVE_INTERNAL_STATUSES = setOf(
        "QUEUED", "PROBING", "DOWNLOADING", "PAUSED", "VERIFYING", "MERGING",
    )

    fun isInternalActive(status: String?): Boolean = status in ACTIVE_INTERNAL_STATUSES

    /**
     * Lot par le gestionnaire Android : seuls les épisodes ayant au moins
     * un lien direct connu sont éligibles ; les autres sont comptés comme
     * ignorés, jamais envoyés en playlist/page.
     */
    data class BatchCounts(val eligible: Int, val ignored: Int)

    fun batchCounts(
        selectedEpisodeIds: Collection<String>,
        kindsByEpisode: Map<String, List<ExternalStreamKind>>,
    ): BatchCounts {
        var eligible = 0
        var ignored = 0
        for (id in selectedEpisodeIds) {
            val kinds = kindsByEpisode[id].orEmpty()
            if (kinds.any { it == ExternalStreamKind.DIRECT }) eligible++ else ignored++
        }
        return BatchCounts(eligible = eligible, ignored = ignored)
    }
}
