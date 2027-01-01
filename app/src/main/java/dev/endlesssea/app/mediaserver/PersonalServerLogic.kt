package dev.endlesssea.app.mediaserver

import dev.endlesssea.core.util.Formats

/**
 * Chantier H — logique pure « serveur personnel » (type Jellyfin/Emby),
 * reconstruite à partir du protocole du serveur personnel connecté
 * par l'utilisateur. Aucun code copié.
 *
 * Contexte EndlessSea : NetworkDownloadPrefs stocke déjà jellyfin_url /
 * jellyfin_key (clés 2.0.29 conservées) mais aucun client ne les lit et
 * l'UI a été retirée (§fantômes). Ce fichier fournit le noyau testable
 * d'un futur client, SANS réseau, SANS serveur par défaut, SANS contenu :
 * rien ne se passe tant que l'utilisateur n'a pas saisi son propre
 * serveur. Zéro télémétrie : les rapports de lecture ne partent que
 * vers le serveur de l'utilisateur, et seulement s'il l'active.
 *
 * Hooks d'intégration (à brancher par le chantier propriétaire des
 * écrans concernés, aucun fichier existant modifié ici) :
 *  1. Réglages réseau : champ URL -> [normalizeServerUrl] +
 *     [serverUrlWarning]; bouton « Tester » -> GET [Endpoints.publicInfo]
 *     avec l'en-tête [authorizationHeader] (clé jamais journalisée,
 *     afficher [redacted] dans les diagnostics).
 *  2. Bibliothèque : GET [Endpoints.resumeItems] / [Endpoints.latestItems],
 *     fusionner avec l'historique local via [mergeContinueWatching].
 *  3. Lecteur : avant lecture [decidePlaybackMode]; pendant,
 *     [PlaybackReportThrottle] décide des POST [Endpoints.playingProgress];
 *     à la fin POST [Endpoints.playingStopped] avec [msToTicks].
 *  4. Reprise : [sanitizeResumeMs] avant tout seek de reprise.
 */
object PersonalServerLogic {

    /** 1 tick Jellyfin = 100 ns, soit 10 000 ticks par milliseconde. */
    const val TICKS_PER_MS: Long = 10_000L

    fun msToTicks(ms: Long): Long = if (ms <= 0L) 0L else ms * TICKS_PER_MS

    fun ticksToMs(ticks: Long): Long = if (ticks <= 0L) 0L else ticks / TICKS_PER_MS

    data class NormalizedUrl(val baseUrl: String, val isHttps: Boolean, val isPrivateHost: Boolean)

    /**
     * Normalise une URL de serveur saisie à la main : ajoute http:// si le
     * schéma manque (cas LAN typique « 192.168.1.10:8096 »), retire le
     * slash final et tout chemin de page web connu (…/web/index.html).
     * Retourne null si l'entrée est vide ou illisible. Ne devine aucun
     * serveur : sans saisie utilisateur, il n'y a pas d'URL.
     */
    fun normalizeServerUrl(raw: String): NormalizedUrl? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (!s.contains("://")) s = "http://$s"
        val schemeEnd = s.indexOf("://")
        val scheme = s.substring(0, schemeEnd).lowercase()
        if (scheme != "http" && scheme != "https") return null
        var rest = s.substring(schemeEnd + 3)
        // Retire fragment et query : une URL de serveur n'en a pas besoin.
        rest = rest.substringBefore('#').substringBefore('?')
        // Retire les chemins d'interface web collés par copier-coller.
        val lower = rest.lowercase()
        for (suffix in listOf("/web/index.html", "/web", "/index.html")) {
            if (lower.endsWith(suffix)) {
                rest = rest.dropLast(suffix.length)
                break
            }
        }
        rest = rest.trimEnd('/')
        val hostPort = rest.substringBefore('/')
        val host = hostPort.substringBefore(':').trim()
        if (host.isEmpty() || host.contains(' ') || host.contains('@')) return null
        val portPart = hostPort.substringAfter(':', "")
        if (portPart.isNotEmpty()) {
            val port = portPart.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
        }
        return NormalizedUrl(
            baseUrl = "$scheme://$rest",
            isHttps = scheme == "https",
            isPrivateHost = isPrivateHost(host),
        )
    }

    /** Hôte local/privé : le http y est toléré sans alarme forte. */
    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase().trim('[', ']')
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home")) return true
        if (h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true
        val parts = h.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return nums[0] == 10 ||
            nums[0] == 127 ||
            (nums[0] == 172 && nums[1] in 16..31) ||
            (nums[0] == 192 && nums[1] == 168) ||
            (nums[0] == 169 && nums[1] == 254)
    }

    enum class UrlWarning { NONE, HTTP_ON_PRIVATE_NETWORK, HTTP_ON_PUBLIC_NETWORK }

    /** Avertissement à afficher avant d'envoyer une clé en clair. */
    fun serverUrlWarning(url: NormalizedUrl): UrlWarning = when {
        url.isHttps -> UrlWarning.NONE
        url.isPrivateHost -> UrlWarning.HTTP_ON_PRIVATE_NETWORK
        else -> UrlWarning.HTTP_ON_PUBLIC_NETWORK
    }

    /**
     * Valeur de l'en-tête Authorization au format MediaBrowser. La clé
     * n'est incluse que si elle est non vide ; ne jamais journaliser le
     * résultat (utiliser [redacted] pour les écrans de diagnostic).
     */
    fun authorizationHeader(
        clientName: String,
        deviceName: String,
        deviceId: String,
        appVersion: String,
        token: String,
    ): String {
        fun clean(v: String): String = v.replace('"', '\'').trim().ifEmpty { "EndlessSea" }
        val base = "MediaBrowser Client=\"${clean(clientName)}\", Device=\"${clean(deviceName)}\", " +
            "DeviceId=\"${clean(deviceId)}\", Version=\"${clean(appVersion)}\""
        return if (token.isBlank()) base else "$base, Token=\"${token.trim()}\""
    }

    /** Masque tout secret pour affichage/journal : ne garde que la longueur. */
    fun redacted(secret: String): String =
        if (secret.isEmpty()) "(vide)" else "•••(${secret.length} caractères)"

    /** Chemins d'API relatifs à la base normalisée (sans slash final). */
    object Endpoints {
        fun publicInfo(base: String): String = "$base/System/Info/Public"
        fun authenticateByName(base: String): String = "$base/Users/AuthenticateByName"
        fun quickConnectInitiate(base: String): String = "$base/QuickConnect/Initiate"
        fun quickConnectState(base: String, secret: String): String =
            "$base/QuickConnect/Connect?Secret=${urlEncode(secret)}"
        fun userViews(base: String, userId: String): String =
            "$base/Users/${urlEncode(userId)}/Views"
        fun resumeItems(base: String, userId: String, limit: Int = 24): String =
            "$base/Users/${urlEncode(userId)}/Items/Resume?Limit=${limit.coerceIn(1, 100)}" +
                "&MediaTypes=Video&Fields=PrimaryImageAspectRatio,UserData"
        fun latestItems(base: String, userId: String, limit: Int = 24): String =
            "$base/Users/${urlEncode(userId)}/Items/Latest?Limit=${limit.coerceIn(1, 100)}" +
                "&Fields=PrimaryImageAspectRatio,UserData"
        fun playbackInfo(base: String, itemId: String, userId: String): String =
            "$base/Items/${urlEncode(itemId)}/PlaybackInfo?UserId=${urlEncode(userId)}"
        fun videoStream(base: String, itemId: String, mediaSourceId: String): String =
            "$base/Videos/${urlEncode(itemId)}/stream?MediaSourceId=${urlEncode(mediaSourceId)}&Static=true"
        fun primaryImage(base: String, itemId: String, maxWidth: Int = 600): String =
            "$base/Items/${urlEncode(itemId)}/Images/Primary?maxWidth=${maxWidth.coerceIn(64, 1920)}"
        fun trickplayTile(base: String, itemId: String, width: Int, tileIndex: Int): String =
            "$base/Videos/${urlEncode(itemId)}/Trickplay/${width.coerceAtLeast(1)}/${tileIndex.coerceAtLeast(0)}.jpg"
        fun playingStart(base: String): String = "$base/Sessions/Playing"
        fun playingProgress(base: String): String = "$base/Sessions/Playing/Progress"
        fun playingStopped(base: String): String = "$base/Sessions/Playing/Stopped"
        fun markPlayed(base: String, userId: String, itemId: String): String =
            "$base/Users/${urlEncode(userId)}/PlayedItems/${urlEncode(itemId)}"
    }

    /** Encodage minimal d'un segment d'URL (pas d'android.net.Uri : logique pure). */
    fun urlEncode(value: String): String {
        val sb = StringBuilder()
        for (c in value) {
            when {
                c.isLetterOrDigit() || c == '-' || c == '_' || c == '.' || c == '~' -> sb.append(c)
                else -> for (b in c.toString().toByteArray(Charsets.UTF_8)) {
                    sb.append('%').append(Formats.hexByte(b.toInt() and 0xFF))
                }
            }
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------
    // Lecture directe vs transcodage (idée DeviceProfile de Jellyfin)
    // ------------------------------------------------------------------

    data class DeviceCaps(
        val containers: Set<String>,
        val videoCodecs: Set<String>,
        val audioCodecs: Set<String>,
        val maxBitrateBps: Long = Long.MAX_VALUE,
        val maxWidth: Int = Int.MAX_VALUE,
        val maxHeight: Int = Int.MAX_VALUE,
        /** Réseau mesuré (données mobiles) : plafond plus strict si défini. */
        val meteredMaxBitrateBps: Long = Long.MAX_VALUE,
    )

    data class MediaStreamInfo(
        val container: String?,
        val videoCodec: String?,
        val audioCodec: String?,
        val bitrateBps: Long = 0L,
        val width: Int = 0,
        val height: Int = 0,
    )

    enum class PlaybackMode { DIRECT_PLAY, DIRECT_STREAM, TRANSCODE }

    data class PlaybackDecision(val mode: PlaybackMode, val reasons: List<String>)

    /**
     * Décide lecture directe / remux / transcodage à partir des capacités
     * déclarées de l'appareil. Toujours expliquer (reasons) pour que l'UI
     * puisse dire honnêtement pourquoi le serveur transcode.
     */
    fun decidePlaybackMode(
        media: MediaStreamInfo,
        caps: DeviceCaps,
        onMeteredNetwork: Boolean,
    ): PlaybackDecision {
        fun norm(v: String?): String = v?.trim()?.lowercase().orEmpty()
        val reasons = mutableListOf<String>()
        val containerOk = norm(media.container) in caps.containers.map { norm(it) }.toSet()
        val videoOk = media.videoCodec == null ||
            norm(media.videoCodec) in caps.videoCodecs.map { norm(it) }.toSet()
        val audioOk = media.audioCodec == null ||
            norm(media.audioCodec) in caps.audioCodecs.map { norm(it) }.toSet()
        if (!containerOk) reasons += "conteneur ${media.container ?: "?"} non lu directement"
        if (!videoOk) reasons += "codec vidéo ${media.videoCodec} non décodé par l'appareil"
        if (!audioOk) reasons += "codec audio ${media.audioCodec} non décodé par l'appareil"
        val bitrateCap = if (onMeteredNetwork) {
            minOf(caps.maxBitrateBps, caps.meteredMaxBitrateBps)
        } else {
            caps.maxBitrateBps
        }
        val bitrateOk = media.bitrateBps <= 0L || media.bitrateBps <= bitrateCap
        if (!bitrateOk) reasons += "débit supérieur au plafond choisi"
        val sizeOk = (media.width <= 0 || media.width <= caps.maxWidth) &&
            (media.height <= 0 || media.height <= caps.maxHeight)
        if (!sizeOk) reasons += "résolution supérieure à l'écran"
        val mode = when {
            containerOk && videoOk && audioOk && bitrateOk && sizeOk -> PlaybackMode.DIRECT_PLAY
            videoOk && audioOk && bitrateOk && sizeOk -> PlaybackMode.DIRECT_STREAM
            else -> PlaybackMode.TRANSCODE
        }
        if (mode == PlaybackMode.DIRECT_PLAY) reasons += "lecture directe possible"
        return PlaybackDecision(mode, reasons)
    }

    // ------------------------------------------------------------------
    // Rapports de lecture + reprise (idée reportPlayback* de Jellyfin)
    // ------------------------------------------------------------------

    /**
     * Limite les rapports de progression : au plus un toutes les
     * [minIntervalMs], sauf événement forcé (pause, seek, fin). Évite de
     * marteler le serveur personnel à chaque tick du lecteur.
     */
    class PlaybackReportThrottle(private val minIntervalMs: Long = 10_000L) {
        private var lastReportAtMs: Long = Long.MIN_VALUE
        private var lastPositionMs: Long = -1L

        fun shouldReport(nowMs: Long, positionMs: Long, force: Boolean): Boolean {
            if (force) {
                lastReportAtMs = nowMs
                lastPositionMs = positionMs
                return true
            }
            val due = lastReportAtMs == Long.MIN_VALUE ||
                nowMs - lastReportAtMs >= minIntervalMs
            val moved = positionMs != lastPositionMs
            if (due && moved) {
                lastReportAtMs = nowMs
                lastPositionMs = positionMs
                return true
            }
            return false
        }

        fun reset() {
            lastReportAtMs = Long.MIN_VALUE
            lastPositionMs = -1L
        }
    }

    /**
     * Position de reprise saine : 0 si trop près du début (< 10 s) ou de
     * la fin (générique / déjà vu), sinon la position bornée. Évite de
     * « reprendre » à 3 secondes du générique de fin.
     */
    fun sanitizeResumeMs(
        positionMs: Long,
        durationMs: Long,
        minResumeMs: Long = 10_000L,
        endGuardMs: Long = 60_000L,
    ): Long {
        if (positionMs < minResumeMs) return 0L
        if (durationMs > 0L && positionMs >= durationMs - endGuardMs) return 0L
        return if (durationMs > 0L) positionMs.coerceAtMost(durationMs) else positionMs
    }

    /** Progression 0..1 bornée, 0 si durée inconnue. */
    fun progressFraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L || positionMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------------
    // « Continuer à regarder » fusionné local + serveur
    // ------------------------------------------------------------------

    data class ContinueItem(
        /** Clé stable de déduplication (id serveur, uri locale, ou id catalogue). */
        val key: String,
        val title: String,
        val positionMs: Long,
        val durationMs: Long,
        val lastPlayedAtMs: Long,
        val fromServer: Boolean,
    )

    /**
     * Fusionne reprise locale et reprise serveur : en cas de doublon on
     * garde l'entrée la plus récente, on écarte les titres quasi terminés
     * ou à peine commencés, tri du plus récent au plus ancien.
     */
    fun mergeContinueWatching(
        local: List<ContinueItem>,
        server: List<ContinueItem>,
        limit: Int = 24,
    ): List<ContinueItem> {
        val byKey = LinkedHashMap<String, ContinueItem>()
        for (item in local + server) {
            if (item.key.isBlank()) continue
            val frac = progressFraction(item.positionMs, item.durationMs)
            if (item.durationMs > 0L && (frac < 0.01f || frac > 0.95f)) continue
            if (item.positionMs < 10_000L) continue
            val existing = byKey[item.key]
            if (existing == null || item.lastPlayedAtMs > existing.lastPlayedAtMs) {
                byKey[item.key] = item
            }
        }
        return byKey.values
            .sortedByDescending { it.lastPlayedAtMs }
            .take(limit.coerceAtLeast(0))
    }

    /**
     * Réponse de découverte locale (UDP 7359 côté Jellyfin) déjà parsée
     * par l'appelant : on ne garde que des adresses valides, dédupliquées,
     * en préférant https puis les adresses privées. La découverte ne doit
     * démarrer que sur action explicite de l'utilisateur.
     */
    data class DiscoveredServer(val name: String, val address: String, val id: String)

    fun cleanDiscoveredServers(found: List<DiscoveredServer>): List<DiscoveredServer> {
        val seen = HashSet<String>()
        val cleaned = mutableListOf<DiscoveredServer>()
        for (server in found) {
            val normalized = normalizeServerUrl(server.address) ?: continue
            val dedupeKey = server.id.ifBlank { normalized.baseUrl }
            if (!seen.add(dedupeKey)) continue
            cleaned += server.copy(
                name = server.name.trim().ifEmpty { normalized.baseUrl },
                address = normalized.baseUrl,
            )
        }
        return cleaned.sortedWith(
            compareByDescending<DiscoveredServer> { it.address.startsWith("https://") }
                .thenBy { it.name.lowercase() },
        )
    }
}
