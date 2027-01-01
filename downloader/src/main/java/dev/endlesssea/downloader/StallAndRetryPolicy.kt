package dev.endlesssea.downloader

/**
 * §max13d + §tranche15 — classification pure des échecs de téléchargement,
 * désormais **consommée par le moteur** (segments directs, HLS, DASH et
 * boucle de reprise de tâche), pas seulement par le bouton « relancer les
 * échecs » : un échec permanent (404, format refusé) n'est plus retenté
 * pendant des minutes en gardant un créneau, un lien expiré part en
 * régénération, un transitoire (réseau, 429, 5xx) retente avec un backoff
 * borné qui honore `Retry-After` sans jamais le laisser imposer une
 * attente démesurée. Aucun code copié des références ; règles originales.
 */
enum class RetryVerdict { RETRY, REFRESH_LINK, PERMANENT, UNKNOWN }

object StallAndRetryPolicy {

    /** Plafond dur d'attente entre deux tentatives, `Retry-After` compris. */
    const val MAX_BACKOFF_MS = 15L * 60L * 1_000L

    fun classify(error: String?): RetryVerdict {
        val msg = error?.lowercase().orEmpty()
        if (msg.isBlank()) return RetryVerdict.UNKNOWN
        val http = Regex("""\b(4\d\d|5\d\d)\b""").find(msg)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            http in setOf(401, 403, 410) -> RetryVerdict.REFRESH_LINK
            msg.contains("expir") || msg.contains("lien invalide") ||
                msg.contains("signature") -> RetryVerdict.REFRESH_LINK
            http in setOf(400, 404, 405, 406, 411, 414, 415, 416, 451) ->
                RetryVerdict.PERMANENT
            msg.contains("format") && msg.contains("refus") -> RetryVerdict.PERMANENT
            msg.contains("espace") || msg.contains("stockage plein") ||
                msg.contains("no space") || msg.contains("quota") ->
                RetryVerdict.PERMANENT
            msg.contains("drm") || msg.contains("sample-aes") ||
                msg.contains("non supporté") || msg.contains("non pris en charge") ->
                RetryVerdict.PERMANENT
            http == 408 || http == 425 || http == 429 ||
                (http != null && http >= 500) -> RetryVerdict.RETRY
            msg.contains("timeout") || msg.contains("timed out") ||
                msg.contains("connexion") || msg.contains("network") ||
                msg.contains("réseau") || msg.contains("reset") ||
                msg.contains("eof") || msg.contains("interrompu") ||
                msg.contains("rate limited") || msg.contains("indisponible") ->
                RetryVerdict.RETRY
            else -> RetryVerdict.UNKNOWN
        }
    }

    /** Verdict direct depuis un code HTTP, sans passer par un message. */
    fun classifyHttp(code: Int): RetryVerdict = when {
        code in setOf(401, 403, 410) -> RetryVerdict.REFRESH_LINK
        code == 408 || code == 425 || code == 429 || code >= 500 -> RetryVerdict.RETRY
        code in 400..499 -> RetryVerdict.PERMANENT
        else -> RetryVerdict.UNKNOWN
    }

    /**
     * Backoff exponentiel borné, déterministe (pas d'aléa : testable et
     * prévisible). attempt commence à 0. Plafond 15 minutes.
     */
    fun backoffSeconds(attempt: Int, baseSeconds: Long = 15L): Long {
        val shift = attempt.coerceIn(0, 10)
        val raw = baseSeconds.coerceAtLeast(1L) shl shift
        return raw.coerceAtMost(MAX_BACKOFF_MS / 1_000L)
    }

    /**
     * Attente avant la prochaine tentative d'un segment/flux : backoff
     * court (1 s, 2 s, 4 s… plafond 60 s) pour un transitoire, ou
     * `Retry-After` du serveur s'il demande plus — borné à
     * [MAX_BACKOFF_MS] pour qu'un en-tête hostile ou erroné (ex. un an)
     * ne bloque pas un créneau indéfiniment.
     */
    fun segmentBackoffMs(attempt: Int, retryAfterMs: Long? = null): Long {
        val shift = attempt.coerceIn(0, 6)
        val base = (1_000L shl shift).coerceAtMost(60_000L)
        val wanted = maxOf(base, retryAfterMs ?: 0L)
        return wanted.coerceIn(0L, MAX_BACKOFF_MS)
    }

    /**
     * Parse `Retry-After` : secondes entières ou date HTTP (IMF-fixdate).
     * Renvoie l'attente en ms (>= 0), ou null si illisible. Le plafond
     * est appliqué par l'appelant ([segmentBackoffMs]).
     */
    fun parseRetryAfterMs(header: String?, nowEpochMs: Long): Long? {
        val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        raw.toLongOrNull()?.let { seconds ->
            return if (seconds < 0L) null else seconds * 1_000L
        }
        val instant = runCatching {
            java.time.ZonedDateTime.parse(
                raw,
                java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME,
            ).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
        return (instant - nowEpochMs).coerceAtLeast(0L)
    }

    /** Nombre maximal de tentatives d'une tâche selon le verdict. */
    fun maxTaskAttempts(verdict: RetryVerdict): Int = when (verdict) {
        RetryVerdict.RETRY -> 6
        RetryVerdict.UNKNOWN -> 3
        RetryVerdict.REFRESH_LINK, RetryVerdict.PERMANENT -> 0
    }

    /**
     * Détection de blocage : actif mais aucun octet depuis [stallMs].
     * lastProgressMs <= 0 = inconnu, jamais déclaré bloqué. Branchée sur
     * l'état de file dérivé ([deriveQueue]) et affichée dans l'écran
     * Téléchargements ; le moteur ne tue pas la tâche sur ce seul signal
     * (un segment HLS lent mais vivant ne publie qu'à sa fin).
     */
    fun isStalled(
        status: String,
        lastProgressMs: Long,
        nowMs: Long,
        stallMs: Long = 120_000L,
    ): Boolean {
        if (status != "DOWNLOADING" && status != "PROBING") return false
        if (lastProgressMs <= 0 || nowMs <= lastProgressMs) return false
        return nowMs - lastProgressMs >= stallMs.coerceAtLeast(1L)
    }
}
