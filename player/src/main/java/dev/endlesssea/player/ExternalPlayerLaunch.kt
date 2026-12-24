package dev.endlesssea.player

import dev.endlesssea.extensions.api.model.StreamType
import dev.endlesssea.extensions.api.model.SubtitleTrack

/**
 * Spécification pure du lancement vers un lecteur externe (MX Player,
 * VLC, mpv-android…), à traduire en `Intent` par l'activité.
 *
 * Pourquoi ce fichier : l'intent historique ne transmettait **pas** les
 * en-têtes HTTP du lien (`Referer`, `User-Agent`, cookies…). Beaucoup de
 * sources répondent alors 403 dans le lecteur externe alors que la même
 * vidéo passe dans Media3 — échec incompréhensible pour l'utilisateur.
 * Il ne transmettait pas non plus d'avertissement. Ici :
 *  - les en-têtes sont préparés sous les deux formes comprises par les
 *    lecteurs courants (tableau de paires `headers`, et chaîne
 *    `http-header-fields`), assainis et bornés ;
 *  - ce qui ne peut pas être transmis fidèlement (sous-titres non-URL,
 *    schéma non pris en charge, en-têtes que tous les lecteurs
 *    n'honorent pas) est **annoncé** dans [Spec.warnings], à afficher
 *    avant ou après le lancement — jamais tu.
 *
 * Aucune valeur d'en-tête n'apparaît dans les avertissements.
 * Logique pure : aucun `Uri`, aucun `Intent`, testable sans appareil.
 */
object ExternalPlayerLaunch {

    const val MAX_HEADERS = 16
    const val MAX_HEADER_VALUE_CHARS = 2_048
    const val MAX_SUBTITLES = 8

    /** En-têtes qui ne doivent pas être rejoués par un autre client. */
    private val FORBIDDEN_HEADERS = setOf(
        "host", "content-length", "connection", "transfer-encoding",
        "accept-encoding",
    )

    data class Spec(
        /** Type MIME à poser sur l'intent, déduit du type de flux d'abord. */
        val mimeType: String,
        /**
         * Paires nom/valeur aplaties pour l'extra `headers`
         * (forme MX Player), `User-Agent` en premier quand il existe.
         */
        val headersArray: List<String>,
        /** Forme `Nom : valeur` jointe par des virgules (`http-header-fields`). */
        val httpHeaderFields: String?,
        /** Sous-titres transmissibles (URL http/https), noms alignés. */
        val subtitleUrls: List<String>,
        val subtitleNames: List<String>,
        /** Limites à annoncer à l'utilisateur, en français, sans secret. */
        val warnings: List<String>,
        /** Faux si le schéma ne peut pas être ouvert par un lecteur externe. */
        val launchable: Boolean,
    )

    fun spec(
        url: String,
        streamType: StreamType,
        headers: Map<String, String>,
        subtitles: List<SubtitleTrack>,
    ): Spec {
        val warnings = mutableListOf<String>()
        val scheme = url.substringBefore(':', "").lowercase()
        val launchable = scheme in setOf("http", "https", "file", "content")
        if (!launchable) {
            warnings += "Ce lien (${scheme.ifBlank { "schéma inconnu" }}) ne peut pas " +
                "être ouvert par un lecteur externe."
        }

        val cleanHeaders = sanitizeHeaders(headers)
        if (cleanHeaders.isNotEmpty()) {
            // Honnêteté : l'extra est transmis, mais chaque lecteur externe
            // décide de l'honorer. Sans en-têtes, certaines sources refusent.
            warnings += "Ce flux exige des en-têtes HTTP : ils sont transmis, " +
                "mais tous les lecteurs externes ne les appliquent pas. " +
                "En cas d'erreur 403, réessayez dans le lecteur intégré."
        }
        if (headers.size > cleanHeaders.size) {
            warnings += "Certains en-têtes n'ont pas pu être transmis " +
                "(format invalide ou limite atteinte)."
        }

        // URLs et noms filtrés ensemble : l'ancien code prenait les noms
        // des N premiers sous-titres alors que les URLs étaient filtrées
        // avant, donc un sous-titre local en tête décalait tous les noms.
        val transmissible = subtitles.filter {
            it.url.startsWith("http://") || it.url.startsWith("https://")
        }
        val kept = transmissible.take(MAX_SUBTITLES)
        val dropped = subtitles.size - kept.size
        if (dropped > 0) {
            warnings += "$dropped sous-titre(s) ne seront pas transmis au " +
                "lecteur externe (seules les URL http/https le sont, " +
                "$MAX_SUBTITLES au maximum)."
        }

        return Spec(
            mimeType = mimeType(url, streamType),
            headersArray = cleanHeaders.flatMap { (k, v) -> listOf(k, v) },
            httpHeaderFields = cleanHeaders
                .takeIf { it.isNotEmpty() }
                ?.joinToString(",") { (k, v) -> "$k: $v" },
            subtitleUrls = kept.map { it.url },
            subtitleNames = kept.map { it.label.ifBlank { it.lang } },
            warnings = warnings,
            launchable = launchable,
        )
    }

    /**
     * MIME : le type de flux connu prime sur l'extension, car les URL
     * signées (`…/video.m3u8?token=…`) ou sans extension faisaient
     * retomber l'ancien code sur un type vidéo générique, que plusieurs lecteurs
     * refusent pour du HLS/DASH.
     */
    fun mimeType(url: String, streamType: StreamType): String = when (streamType) {
        StreamType.HLS -> "application/vnd.apple.mpegurl"
        StreamType.DASH -> "application/dash+xml"
        else -> {
            val path = url.substringBefore('?').substringBefore('#')
            when (path.substringAfterLast('.', "").lowercase()) {
                "m3u8" -> "application/vnd.apple.mpegurl"
                "mpd" -> "application/dash+xml"
                "mp4", "m4v" -> "video/mp4"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "avi" -> "video/x-msvideo"
                "mov" -> "video/quicktime"
                "ts" -> "video/mp2t"
                else -> "video/*"
            }
        }
    }

    /**
     * En-têtes assainis : noms valides, valeurs sans retour à la ligne
     * (injection d'en-tête), bornés en nombre et en taille, doublons
     * fusionnés (dernier gagnant, casse ignorée), `User-Agent` d'abord
     * car certains lecteurs ne lisent que la première paire.
     */
    fun sanitizeHeaders(headers: Map<String, String>): List<Pair<String, String>> {
        val byLowerName = LinkedHashMap<String, Pair<String, String>>()
        for ((rawName, rawValue) in headers) {
            val name = rawName.trim()
            val value = rawValue.trim()
            if (name.isEmpty() || value.isEmpty()) continue
            if (!name.all { it.isLetterOrDigit() || it == '-' || it == '_' }) continue
            if (name.lowercase() in FORBIDDEN_HEADERS) continue
            if (value.length > MAX_HEADER_VALUE_CHARS) continue
            if (value.any { it.isISOControl() }) continue
            byLowerName[name.lowercase()] = name to value
        }
        val all = byLowerName.values.toList()
        val userAgent = all.firstOrNull { it.first.equals("User-Agent", ignoreCase = true) }
        val ordered = if (userAgent == null) all else listOf(userAgent) + (all - userAgent)
        return ordered.take(MAX_HEADERS)
    }
}
