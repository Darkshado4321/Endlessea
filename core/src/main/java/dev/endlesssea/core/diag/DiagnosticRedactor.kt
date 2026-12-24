package dev.endlesssea.core.diag

/**
 * Expurgation des journaux, rapports de plantage et messages de surface
 * avant affichage/export (ES-169/ES-191 : « journal expurgé », zéro
 * télémétrie — rien ne sort de l'appareil sans action explicite de
 * l'utilisateur, et ce qui sort ne doit contenir aucun secret).
 *
 * **Moteur unique** (intégration tranches 5-6) : ce fichier remplace
 * l'ancien `app/local/DiagRedact.kt` du chantier C, qui dupliquait cette
 * logique pour les surfaces IPTV/torrent/sniffing. Deux entrées, un seul
 * pipeline :
 * - [redact]: texte complet (journal, export, rapport de plantage),
 *   expurgation stricte, aucune troncature ;
 * - [redactMessage]: message court affiché à l'utilisateur (statut
 *   IPTV, erreur torrent/magnet, journal du renifleur) : même pipeline,
 *   plus jetons longs masqués, espaces normalisés et longueur bornée ;
 *   un magnet y garde un préfixe d'empreinte (8 caractères) pour que
 *   l'utilisateur reconnaisse le torrent en échec — jamais dans [redact].
 *
 * Logique pure, sans dépendance Android : testée unitairement.
 *
 * Ce qui est retiré :
 * - en-têtes `Authorization` / `Cookie` / `Set-Cookie` (valeur entière) ;
 * - paires clé=valeur et `"clé": "valeur"` pour les clés sensibles
 *   (mot de passe, token, clé API, secret, session, cookie…) ;
 * - URL : seul `schéma://hôte` subsiste (chemin, requête et identifiants
 *   intégrés peuvent contenir jetons et titres de contenus de l'utilisateur) ;
 * - liens `magnet:` et URI `content://` / `file://` (contenu utilisateur) ;
 * - JWT et préfixes de clés connus, adresses e-mail, noms d'utilisateur
 *   dans les chemins personnels.
 *
 * Ce qui est conservé : noms de classes/méthodes, messages d'erreur,
 * catégories, empreintes publiques — de quoi diagnostiquer sans exposer.
 */
object DiagnosticRedactor {

    const val MARKER = "[expurgé]"

    private val SENSITIVE_KEYS =
        "password|passwd|pwd|pass|passphrase|passkey|username|user[_-]?name|" +
            "token|access[_-]?token|refresh[_-]?token|" +
            "id[_-]?token|api[_-]?key|apikey|secret|client[_-]?secret|cookie|session|" +
            "sessionid|auth|authorization|credential|credentials|private[_-]?key|" +
            "otp|pin[_-]?code|seed|mnemonic"

    // Authorization : Bearer xxx / Cookie : a=b ; c=d  (jusqu'à fin de ligne)
    private val HEADER = Regex(
        """(?im)^([ \t]*(?:authorization|cookie|set-cookie|x-api-key)\s*:\s*).+$""",
    )

    // "token": "valeur"  /  'password': 'valeur'
    private val JSON_PAIR = Regex(
        """(?i)(["'](?:$SENSITIVE_KEYS)["']\s*:\s*["'])[^"']*(["'])""",
    )

    // token=valeur / password : valeur / api_key="valeur"
    private val KEY_VALUE = Regex(
        """(?i)\b((?:$SENSITIVE_KEYS)\s*[:=]\s*)("[^"]*"|'[^']*'|[^\s,;&\]]+)""",
    )

    // schéma://[user:pass@]hôte[/chemin][?requête]  →  schéma://hôte/…
    // Schémas des surfaces existantes : http(s), ftp, et les flux/tracker
    // udp/rtp/rtsp (IPTV, torrent) dont l'URL peut porter une passkey.
    private val URL = Regex(
        """(?i)\b(https?|ftp|udp|rtp|rtsp)://(?:[^\s/@:]+(?::[^\s/@]*)?@)?(\[[0-9A-Fa-f:]+\](?::\d+)?|[A-Za-z0-9.\-]+(?::\d+)?)(?:[/?#][^\s"'<>\])]*)?""",
    )

    private val BEARER = Regex("""(?i)\bBearer\s+[A-Za-z0-9._~+/=\-]+""")
    private val MAGNET = Regex("""(?i)\bmagnet:\?[^\s"'<>\]]+""")
    private val MAGNET_HASH = Regex("""(?i)xt=urn:btih:([A-Za-z0-9]+)""")
    private val CONTENT_URI = Regex("""(?i)\b(?:content|file)://[^\s"'<>\]]+""")
    private val JWT = Regex("""\beyJ[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\b""")
    private val KNOWN_KEY_PREFIX = Regex(
        """\b(?:sk-[A-Za-z0-9_\-]{8,}|gh[pousr]_[A-Za-z0-9]{8,}|AKIA[A-Z0-9]{12,}|xox[baprs]-[A-Za-z0-9\-]{8,})\b""",
    )
    private val EMAIL = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val HOME_PATH = Regex("""(?i)(/(?:home|Users)/)[^/\s]+""")

    // Jeton opaque long sans clé nommée (message d'exception réseau) :
    // seulement pour les messages de surface, où aucune empreinte
    // publique longue n'a à survivre.
    private val LONG_TOKEN = Regex("""\b[A-Za-z0-9+/=_-]{40,}\b""")
    private val WHITESPACE = Regex("""\s+""")

    /** Expurgation stricte d'un texte complet (journal, export, crash). */
    fun redact(text: String): String = redactInternal(text, surfaceMessage = false)

    /**
     * Rend un message court (erreur, statut) sûr à afficher : même
     * pipeline que [redact], plus jetons longs masqués, espaces
     * normalisés et troncature à [maxLength]. Null/blanc → "".
     */
    fun redactMessage(raw: String?, maxLength: Int = 300): String {
        if (raw.isNullOrBlank()) return ""
        val bound = maxLength.coerceAtLeast(16)
        val out = WHITESPACE.replace(redactInternal(raw, surfaceMessage = true), " ").trim()
        return if (out.length <= bound) out else out.take(bound - 1).trimEnd() + "…"
    }

    /** URL → `schéma://hôte[:port]/…`: ni userinfo, ni chemin, ni requête. */
    fun redactUrl(raw: String): String {
        val value = raw.trim()
        val schemeEnd = value.indexOf("://")
        if (schemeEnd <= 0) return redactMessage(value)
        val scheme = value.substring(0, schemeEnd).lowercase()
        val rest = value.substring(schemeEnd + 3)
        val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        // userinfo éventuel (user:pass@hôte) : jamais conservé.
        val hostPort = authority.substringAfterLast('@')
        if (hostPort.isBlank()) return "$scheme://…"
        return "$scheme://$hostPort/…"
    }

    private val SECRET_QUERY_KEYS = setOf(
        "password", "passwd", "pwd", "pass", "passkey", "username", "user",
        "token", "access_token", "refresh_token", "api_key", "apikey",
        "api-key", "auth", "authorization", "cookie", "secret", "session", "key",
    )

    /** Vrai si l'URL porte un secret (userinfo ou paramètre sensible). */
    fun DiagnosticRedactor.urlCarriesSecret(raw: String): Boolean {
        val value = raw.trim()
        val authority = value.substringAfter("://", "")
            .substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in authority) return true
        val query = value.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return false
        return query.split('&').any { part ->
            val key = part.substringBefore('=').trim().lowercase()
            key in SECRET_QUERY_KEYS ||
                SECRET_QUERY_KEYS.any { key.endsWith("_$it") || key.endsWith("-$it") }
        }
    }

    private fun redactInternal(text: String, surfaceMessage: Boolean): String {
        if (text.isEmpty()) return text
        var out = text
        out = HEADER.replace(out) { "${it.groupValues[1]}$MARKER" }
        out = JSON_PAIR.replace(out) { "${it.groupValues[1]}$MARKER${it.groupValues[2]}" }
        // URL avant clé=valeur : sinon « ?token=… » expurgé d'abord laisserait
        // un résidu de requête derrière l'URL tronquée.
        out = MAGNET.replace(out) { match ->
            val hash = if (surfaceMessage) {
                MAGNET_HASH.find(match.value)?.groupValues?.getOrNull(1)
            } else {
                null
            }
            if (hash.isNullOrBlank()) "magnet:$MARKER"
            else "magnet:?xt=urn:btih:${hash.take(8)}…"
        }
        out = CONTENT_URI.replace(out) { it.value.substringBefore("://") + "://$MARKER" }
        out = URL.replace(out) { "${it.groupValues[1]}://${it.groupValues[2]}/…" }
        out = KEY_VALUE.replace(out) { "${it.groupValues[1]}$MARKER" }
        out = BEARER.replace(out, "Bearer $MARKER")
        out = JWT.replace(out, MARKER)
        out = KNOWN_KEY_PREFIX.replace(out, MARKER)
        out = EMAIL.replace(out, MARKER)
        out = HOME_PATH.replace(out) { "${it.groupValues[1]}$MARKER" }
        if (surfaceMessage) out = LONG_TOKEN.replace(out, MARKER)
        return out
    }
}
