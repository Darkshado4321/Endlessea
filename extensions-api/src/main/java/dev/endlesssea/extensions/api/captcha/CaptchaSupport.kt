package dev.endlesssea.extensions.api.captcha

/**
 * CAPTCHA / anti-bot contract holder (spec §3, docs/en/05 §4).
 *
 * Flow : extension throws SourceException.CaptchaRequired → the host opens
 * CaptchaActivity (system WebView) → the user verifies MANUALLY → cookies persist
 * into the extension's cookie jar → the original call is retried automatically.
 */
data class CaptchaChallenge(
    val pageUrl: String,
    val headers: Map<String, String> = emptyMap(),
) {
    /** Hôte du défi, normalisé (sans www/port), ou null si l'URL est illisible. */
    val host: String?
        get() = runCatching { java.net.URI(pageUrl).host }.getOrNull()
            ?.lowercase()?.removePrefix("www.")?.trimEnd('.')
            ?.takeIf { it.isNotBlank() }

    companion object {
        /**
         * §chantier-E : un défi ne doit porter que des en-têtes présentables
         * à une WebView — pas de CRLF, pas d'en-têtes de transport, nombre
         * et taille bornés. Les en-têtes venaient tels quels du script.
         */
        fun sanitized(pageUrl: String, headers: Map<String, String>): CaptchaChallenge {
            val clean = headers.entries
                .filter { (k, v) ->
                    k.isNotBlank() && k.length <= 64 &&
                        k.none { it == ':' || it == '\r' || it == '\n' } &&
                        k.lowercase() !in FORBIDDEN &&
                        v.length <= 2048 && '\r' !in v && '\n' !in v
                }
                .take(24)
                .associate { it.key to it.value }
            return CaptchaChallenge(pageUrl.trim().take(4096), clean)
        }

        private val FORBIDDEN = setOf("host", "content-length", "transfer-encoding", "connection")
    }
}

/** Result code contract for the host's verification activity. */
object CaptchaContract {
    const val EXTRA_PAGE_URL = "dev.endlesssea.extra.PAGE_URL"
    const val EXTRA_HEADERS_JSON = "dev.endlesssea.extra.HEADERS_JSON"
    const val RESULT_SOLVED = 1
    const val RESULT_CANCELLED = 0
}
