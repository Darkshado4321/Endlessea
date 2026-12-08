package dev.endlesssea.downloader

/**
 * En-têtes par défaut d'une requête de téléchargement.
 *
 * Sans ça, OkHttp s'annonce « okhttp/4.x » et sans Referer : une bonne partie
 * des CDN de streaming répondent alors 403 ou renvoient une page HTML à la
 * place du fichier. C'est la différence de comportement avec un gestionnaire
 * de téléchargement externe comme 1DM+, qui reprend toujours l'agent et le
 * référent du navigateur. Les en-têtes fournis par l'extension gagnent
 * toujours : on ne fait que combler les trous.
 */
object DownloadHeaders {
    const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    /** Complète [headers] avec User-Agent et Referer déduits de [url]. */
    fun withBrowserDefaults(url: String, headers: Map<String, String>): Map<String, String> {
        val hasUa = headers.keys.any { it.equals("User-Agent", true) }
        val hasReferer = headers.keys.any { it.equals("Referer", true) }
        if (hasUa && hasReferer) return headers
        val out = LinkedHashMap(headers)
        if (!hasUa) out["User-Agent"] = BROWSER_UA
        if (!hasReferer) {
            val origin = originOf(url)
            if (origin != null) out["Referer"] = "$origin/"
        }
        return out
    }

    /** « https://hôte » ou null si l'URL est illisible. */
    fun originOf(url: String): String? {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        return "$scheme://$host"
    }
}
