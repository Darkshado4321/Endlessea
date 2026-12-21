package dev.endlesssea.app.tracking

/**
 * Garde-fou sur les URL de pagination renvoyées par un service de suivi.
 *
 * Plusieurs API paginent en renvoyant l'URL complète de la page suivante,
 * que le client rappelle **avec le jeton d'authentification**. Cette URL
 * est donc une donnée venue de l'extérieur qui décide à qui l'on envoie un
 * secret.
 *
 * Le contrôle qui existait — « la chaîne commence par https:// » — ne
 * protège de rien : `https://attaquant.example/vol` le satisfait. Une API
 * compromise, un proxy hostile ou un réseau non fiable suffisait alors à
 * récupérer le jeton de l'utilisateur.
 */

/**
 * Vrai si [candidate] vise exactement l'hôte de [reference], en HTTPS.
 *
 * @param candidate URL reçue du serveur.
 * @param reference URL de base de l'API, codée dans l'application.
 */
fun sameTrackerHost(candidate: String?, reference: String): Boolean {
    val url = candidate?.trim().orEmpty()
    if (url.isEmpty()) return false
    val expected = hostOf(reference) ?: return false
    val actual = hostOf(url) ?: return false
    // Le schéma est verrouillé : une redirection vers http:// exposerait le
    // jeton en clair sur le réseau, ce qui est le même problème sous une
    // autre forme.
    if (!url.startsWith("https://", ignoreCase = true)) return false
    // Égalité stricte, pas un suffixe. Accepter les sous-domaines laisserait
    // passer « api.myanimelist.net.attaquant.example », qui se termine bien
    // par le domaine attendu dans une comparaison naïve.
    return actual.equals(expected, ignoreCase = true)
}

/** Hôte d'une URL, sans le port ni les identifiants. */
private fun hostOf(url: String): String? {
    val afterScheme = url.substringAfter("://", "")
    if (afterScheme.isEmpty()) return null
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    // Une URL peut porter « user:mot@hote » : seule la partie après l'arobase
    // est l'hôte réel. Sans ce retrait, « https://api.myanimelist.net@evil.example/ »
    // passerait pour l'API officielle alors qu'il vise evil.example.
    val hostPort = authority.substringAfterLast('@')
    val host = hostPort.substringBefore(':')
    return host.takeIf { it.isNotBlank() }
}
