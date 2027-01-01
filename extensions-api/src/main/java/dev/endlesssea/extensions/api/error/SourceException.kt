package dev.endlesssea.extensions.api.error

/**
 * Every failure an extension can produce, mapped to a user-comprehensible UI message (spec §22).
 */
sealed class SourceException(message: String, cause: Throwable? = null) : Exception(message, cause) {

    /** "Connexion impossible" — network layer failure (DNS, timeout, TLS…). */
    class NetworkError(cause: Throwable) : SourceException(cause.message ?: "network error", cause)

    /** "Source indisponible" — the site/API is down or refuses us. */
    class SourceUnavailable(val httpCode: Int? = null) : SourceException("source unavailable ($httpCode)")

    /** "Aucun résultat". */
    object NoResults : SourceException("no results")

    /**
     * A human verification is required. The app opens a WebView on [pageUrl],
     * the user verifies manually, cookies are persisted and the call is retried (spec §3).
     *
     * §chantier-E : le message ne contient plus l'URL. Il finit dans les
     * journaux et diagnostics exportables, où une adresse signée ou adulte
     * n'a rien à faire. L'URL reste dans [pageUrl] pour le flux captcha ;
     * le pont JS la transmet par un marqueur interne, pas par ce message.
     */
    class CaptchaRequired(
        val pageUrl: String,
        val headers: Map<String, String> = emptyMap(),
    ) : SourceException("verification required")

    /** "Vidéo non disponible". */
    class VideoUnavailable(val reason: String? = null) : SourceException(reason ?: "video unavailable")

    /** "Sous-titre introuvable". */
    object SubtitleNotFound : SourceException("subtitle not found")

    /** Legitimate sign-in required (official APIs only, spec §2). */
    class AuthRequired(val loginUrl: String? = null) : SourceException("authentication required")

    class RateLimited(val retryAfterSec: Int? = null) : SourceException("rate limited")

    /** Extension bug / site layout change ; reported to the extension's error journal. */
    class ParseError(val what: String, cause: Throwable? = null) : SourceException("parse error: $what", cause)
}

/**
 * §chantier-E — classification unique des échecs de source.
 *
 * Avant, chaque écran/sonde réinterprétait les exceptions à sa façon :
 * un captcha comptait comme panne dans le disjoncteur, un 429 comme une
 * source morte, « aucun résultat » comme un échec de santé. Ici une seule
 * table décide : message visible, réessai sensé, et si l'échec doit peser
 * sur la santé/priorité de la source.
 */
enum class SourceErrorKind {
    NETWORK,
    SOURCE_DOWN,
    NO_RESULTS,
    CAPTCHA,
    VIDEO_UNAVAILABLE,
    SUBTITLE_NOT_FOUND,
    AUTH_REQUIRED,
    RATE_LIMITED,
    PARSE,
    UNKNOWN,
}

fun Throwable.sourceErrorKind(): SourceErrorKind = when (this) {
    is SourceException.NetworkError -> SourceErrorKind.NETWORK
    is SourceException.SourceUnavailable -> SourceErrorKind.SOURCE_DOWN
    is SourceException.NoResults -> SourceErrorKind.NO_RESULTS
    is SourceException.CaptchaRequired -> SourceErrorKind.CAPTCHA
    is SourceException.VideoUnavailable -> SourceErrorKind.VIDEO_UNAVAILABLE
    is SourceException.SubtitleNotFound -> SourceErrorKind.SUBTITLE_NOT_FOUND
    is SourceException.AuthRequired -> SourceErrorKind.AUTH_REQUIRED
    is SourceException.RateLimited -> SourceErrorKind.RATE_LIMITED
    is SourceException.ParseError -> SourceErrorKind.PARSE
    is java.io.IOException -> SourceErrorKind.NETWORK
    else -> SourceErrorKind.UNKNOWN
}

/** Message affichable, sans URL ni détail technique brut. */
fun SourceErrorKind.userMessageFr(): String = when (this) {
    SourceErrorKind.NETWORK -> "Connexion impossible à la source"
    SourceErrorKind.SOURCE_DOWN -> "Source indisponible pour le moment"
    SourceErrorKind.NO_RESULTS -> "Aucun résultat sur cette source"
    SourceErrorKind.CAPTCHA -> "Vérification humaine requise sur cette source"
    SourceErrorKind.VIDEO_UNAVAILABLE -> "Vidéo non disponible sur cette source"
    SourceErrorKind.SUBTITLE_NOT_FOUND -> "Sous-titre introuvable"
    SourceErrorKind.AUTH_REQUIRED -> "Connexion au compte requise sur cette source"
    SourceErrorKind.RATE_LIMITED -> "Source temporairement limitée, réessayez plus tard"
    SourceErrorKind.PARSE -> "La source a changé de format, extension à mettre à jour"
    SourceErrorKind.UNKNOWN -> "Erreur inattendue de la source"
}

/** Un réessai immédiat a-t-il une chance d'aboutir ? */
fun SourceErrorKind.isRetryable(): Boolean = when (this) {
    SourceErrorKind.NETWORK, SourceErrorKind.SOURCE_DOWN -> true
    else -> false
}

/**
 * L'échec doit-il compter contre la santé de la source (circuit-breaker,
 * score de priorité) ? Captcha, limite de débit, connexion requise et
 * « aucun résultat » prouvent que la source répond : les compter comme
 * pannes masquait des sources saines.
 */
fun SourceErrorKind.countsAsSourceFailure(): Boolean = when (this) {
    SourceErrorKind.NETWORK,
    SourceErrorKind.SOURCE_DOWN,
    SourceErrorKind.PARSE,
    SourceErrorKind.UNKNOWN,
    -> true
    SourceErrorKind.NO_RESULTS,
    SourceErrorKind.CAPTCHA,
    SourceErrorKind.VIDEO_UNAVAILABLE,
    SourceErrorKind.SUBTITLE_NOT_FOUND,
    SourceErrorKind.AUTH_REQUIRED,
    SourceErrorKind.RATE_LIMITED,
    -> false
}
