package dev.endlesssea.app.max13g

/**
 * §max13g — expurgation avant tout partage manuel (diagnostic, journal,
 * rapport). Zéro télémétrie : rien ne part tout seul ; mais quand
 * l'utilisateur exporte un texte, il ne doit contenir ni jeton, ni cookie,
 * ni URL signée, ni chemin personnel, ni adresse. Deny-by-default : on
 * masque les formes connues de secrets même sans connaître leur nom.
 *
 * Complète `DiagnosticRedactor` (core, hors périmètre) sans le remplacer :
 * l'intégration consiste à passer tout export par [redact] en plus.
 */
object Redactor {

    private val patterns: List<Pair<Regex, String>> = listOf(
        // En-têtes d'authentification et cookies.
        Regex("""(?i)\b(authorization|cookie|set-cookie|x-api-key|api[-_ ]?key)\s*[:=]\s*[^\r\n]+""")
            to "$1=[expurgé]",
        Regex("""(?i)\bbearer\s+[A-Za-z0-9._\-+/=]{8,}""") to "Bearer [expurgé]",
        // JWT (trois segments base64url).
        Regex("""\beyJ[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\.[A-Za-z0-9_\-]+\b""")
            to "[jeton expurgé]",
        // Paramètres d'URL sensibles (URLs signées des sources).
        Regex("""(?i)([?&](?:token|key|signature|sig|expires|auth|password|passwd|secret|session|access_token|refresh_token)=)[^&\s"']+""")
            to "$1[expurgé]",
        // Identifiants dans une URL : scheme://user:pass@host
        Regex("""(?i)([a-z][a-z0-9+.-]*://)[^/@\s"']+@""") to "$1[expurgé]@",
        // Clés nommées en JSON / clé=valeur.
        Regex("""(?i)("(?:password|passwd|secret|token|api_?key|access_?token|refresh_?token|pin|hash|salt)"\s*:\s*")[^"]*(")""")
            to "$1[expurgé]$2",
        Regex("""(?i)\b(password|passwd|secret|token|api_?key|access_?token|refresh_?token)\s*=\s*\S+""")
            to "$1=[expurgé]",
        // Adresses e-mail.
        Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
            to "[adresse expurgée]",
        // Chemins personnels Android / Unix.
        Regex("""(?:/storage/emulated/\d+|/sdcard|/home/[^/\s"']+|/data/data/[^/\s"']+|/data/user/\d+/[^/\s"']+)[^\s"']*""")
            to "[chemin expurgé]",
        // Longs secrets hexadécimaux / base64 isolés (empreintes, clés).
        Regex("""\b[0-9a-fA-F]{40,}\b""") to "[empreinte expurgée]",
        Regex("""\b[A-Za-z0-9+/]{48,}={0,2}\b""") to "[secret expurgé]",
        // IPv4 (LAN domestique compris : l'adresse du NAS n'a rien à faire dehors).
        Regex("""\b(?:\d{1,3}\.){3}\d{1,3}(?::\d+)?\b""") to "[adresse IP expurgée]",
    )

    fun redact(text: String): String {
        var out = text
        for ((regex, replacement) in patterns) {
            out = regex.replace(out, replacement)
        }
        return out
    }

    /** Vrai si le texte contient encore une forme de secret connue. */
    fun containsLikelySecret(text: String): Boolean =
        patterns.any { (regex, _) -> regex.containsMatchIn(text) }
}
