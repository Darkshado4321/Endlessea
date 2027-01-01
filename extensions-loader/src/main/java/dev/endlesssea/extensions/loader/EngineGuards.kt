package dev.endlesssea.extensions.loader

import dev.endlesssea.extensions.api.model.VideoLink
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * §chantier-E — gardes pures du moteur d'extensions, partagées par le
 * chargeur, le registre d'extracteurs et le pont JS. Logique sans Android,
 * testable en unitaire.
 */
internal object EngineGuards {

    private val FORBIDDEN_HEADERS = setOf(
        "host", "content-length", "transfer-encoding", "connection",
    )

    /**
     * En-têtes présentables à OkHttp/au lecteur : nom valide, pas de CRLF,
     * pas d'en-têtes de transport, bornes nombre/taille, doublons de casse
     * fusionnés (le premier gagne). Avant, un en-tête de script avec `:` ou
     * un saut de ligne faisait échouer toute la requête en erreur générique.
     */
    fun sanitizeHeaders(
        headers: Map<String, String>,
        maxHeaders: Int = 32,
        maxValueLength: Int = 4096,
    ): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val seenLower = HashSet<String>()
        for ((rawName, rawValue) in headers) {
            if (out.size >= maxHeaders) break
            val name = rawName.trim()
            val value = rawValue.trim()
            if (name.isEmpty() || name.length > 64) continue
            if (name.any { it == ':' || it.isWhitespace() || it.isISOControl() }) continue
            val lower = name.lowercase()
            if (lower in FORBIDDEN_HEADERS) continue
            if (value.isEmpty() || value.length > maxValueLength) continue
            if (value.any { it == '\r' || it == '\n' || it.isISOControl() }) continue
            if (!seenLower.add(lower)) continue
            out[name] = value
        }
        return out
    }

    /** URL http(s) présentable à un client réseau (pas de schéma exotique, pas d'espace). */
    fun isHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.length !in 8..8192) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val host = runCatching { java.net.URI(trimmed).host }.getOrNull()
        return !host.isNullOrBlank()
    }

    /** Hôte normalisé d'une URL ou d'un hôte nu, null si illisible. */
    fun normalizedHost(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val candidate = if ("://" in value) value else "https://$value"
        val host = runCatching { java.net.URI(candidate).host }.getOrNull() ?: return null
        return host.lowercase().removePrefix("www.").trimEnd('.')
            .takeIf { it.isNotBlank() && it.none { c -> c.isWhitespace() } }
    }

    /** [host] est-il [domain] ou un de ses sous-domaines (frontière de point) ? */
    fun hostWithinDomain(host: String?, domain: String?): Boolean {
        val h = normalizedHost(host) ?: return false
        val d = normalizedHost(domain) ?: return false
        return h == d || h.endsWith(".$d")
    }

    /**
     * `Retry-After` en millisecondes bornées : forme secondes ou date HTTP.
     * Avant, seule la forme secondes était lue ; une date donnait un retry
     * immédiat sur un serveur déjà en limite.
     */
    fun retryAfterMs(header: String?, nowMs: Long): Long? {
        val value = header?.trim().orEmpty()
        if (value.isEmpty()) return null
        value.toLongOrNull()?.let { seconds ->
            return (seconds * 1000L).coerceIn(300L, 30_000L)
        }
        val parsed = runCatching {
            ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        return (parsed - nowMs).coerceIn(300L, 30_000L)
    }

    /**
     * Clé de dédoublonnage d'un flux : même URL mais en-têtes, langue audio
     * ou serveur différents = variantes distinctes (VF/VOSTFR sur la même
     * URL signée différemment étaient fusionnées, une langue disparaissait).
     */
    fun linkDedupKey(link: VideoLink): String {
        val headerFingerprint = link.headers.entries
            .sortedBy { it.key.lowercase() }
            .joinToString(";") { "${it.key.lowercase()}=${it.value}" }
            .hashCode()
        return "${link.url}|${link.quality.name}|${link.streamType.name}|" +
            "${link.audioLang.name}|${link.server}|$headerFingerprint"
    }

    /** Expurge les URL d'un texte destiné aux journaux/diagnostics. */
    fun redactUrls(text: String, maxLength: Int = 300): String =
        text.replace(URL_PATTERN, "…").replace(CONTROL_CHARS, " ").take(maxLength)

    private val URL_PATTERN = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val CONTROL_CHARS = Regex("""[\p{Cc}\p{Cf}]""")
}

/**
 * §chantier-E — disjoncteur à demi-ouverture, logique pure et sûre en
 * concurrence (remplace les compteurs non atomiques du registre).
 *
 * - [threshold] échecs consécutifs ouvrent le circuit pour [baseCooldownMs],
 *   doublé à chaque échec suivant, plafonné à [maxCooldownMs].
 * - À l'échéance, **une seule** sonde est admise (demi-ouverture) : avant,
 *   toutes les recherches retombaient en même temps sur la source revenue,
 *   et un échec de sonde repartait de zéro au lieu de rouvrir aussitôt.
 * - Un succès referme immédiatement.
 *
 * Idée de la sonde unique : pratique circuit-breaker classique, cohérente
 * avec le cooldown par hôte de la référence (`WebViewExecutor`, mutex +
 * `recentFailureUntil`) lu dans le code de référence.
 */
class CircuitBreaker(
    private val threshold: Int = 3,
    private val baseCooldownMs: Long = 120_000L,
    private val maxCooldownMs: Long = 30L * 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    enum class State { CLOSED, OPEN, HALF_OPEN }

    data class Snapshot(
        val state: State,
        val consecutiveFailures: Int,
        val openUntilMs: Long,
    ) {
        fun remainingMs(nowMs: Long): Long = (openUntilMs - nowMs).coerceAtLeast(0L)
    }

    private class Entry {
        var failures: Int = 0
        var openUntilMs: Long = 0L
        var probeInFlight: Boolean = false
    }

    private val lock = Any()
    private val entries = HashMap<String, Entry>()

    /**
     * Faut-il écarter [key] maintenant ? En demi-ouverture, le premier
     * appelant devient la sonde (retourne false) et les suivants restent
     * écartés jusqu'au verdict de la sonde.
     */
    fun isOpen(key: String): Boolean = synchronized(lock) {
        val entry = entries[key] ?: return false
        if (entry.failures < threshold) return false
        val now = clockMs()
        if (now < entry.openUntilMs) return true
        // Échéance passée : demi-ouverture, une seule sonde.
        if (entry.probeInFlight) return true
        entry.probeInFlight = true
        false
    }

    /** État visible sans consommer la sonde de demi-ouverture. */
    fun snapshot(key: String): Snapshot = synchronized(lock) {
        val entry = entries[key]
            ?: return Snapshot(State.CLOSED, 0, 0L)
        val now = clockMs()
        val state = when {
            entry.failures < threshold -> State.CLOSED
            now < entry.openUntilMs -> State.OPEN
            else -> State.HALF_OPEN
        }
        Snapshot(state, entry.failures, entry.openUntilMs)
    }

    /** Enregistre l'issue d'un appel. Retourne vrai si le circuit vient de s'ouvrir. */
    fun record(key: String, success: Boolean): Boolean = synchronized(lock) {
        if (success) {
            entries.remove(key)
            return false
        }
        val entry = entries.getOrPut(key) { Entry() }
        val wasProbe = entry.probeInFlight
        entry.probeInFlight = false
        entry.failures += 1
        if (entry.failures < threshold && !wasProbe) return false
        val overshoot = (entry.failures - threshold).coerceIn(0, 10)
        val cooldown = minOf(maxCooldownMs, baseCooldownMs shl overshoot)
        entry.openUntilMs = clockMs() + cooldown
        true
    }

    fun reset(key: String) {
        synchronized(lock) { entries.remove(key) }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
