package dev.endlesssea.core.net

/**
 * §es-117 — mode hors-ligne strict : toute requête HTTP non locale échoue
 * immédiatement, avant DNS/connexion. « Local » = boucle locale, réseau
 * privé (LAN de l'utilisateur : serveur média domestique) et noms mDNS
 * `.local`. Tout le reste — y compris un nom public qui résoudrait vers
 * une adresse privée — est refusé : la décision se prend sur l'hôte
 * demandé, jamais sur une résolution (qui serait déjà du réseau).
 */
object StrictOffline {

    fun isLocalHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase()?.removeSuffix(".").orEmpty()
        if (h.isEmpty()) return false
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) return true
        if (h == "::1" || h == "[::1]") return true
        // IPv6 lien-local / unique-local (fe80::/10, fc00::/7), sans crochets.
        val v6 = h.removeSurrounding("[", "]")
        if (':' in v6) {
            val first = v6.substringBefore(':')
            val value = first.toIntOrNull(16) ?: return false
            return (value and 0xFFC0) == 0xFE80 || (value and 0xFE00) == 0xFC00
        }
        val parts = h.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        return a == 127 || a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254)
    }

    /** Vrai si la requête doit être refusée tout de suite. */
    fun blocks(strictOffline: Boolean, host: String?): Boolean =
        strictOffline && !isLocalHost(host)
}
