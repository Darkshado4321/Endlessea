package dev.endlesssea.app.extensions

/**
 * Une republication peut changer le numéro entier, le nom de version, ou seulement
 * le fichier. L'un des trois suffit pour proposer la mise à jour.
 */
object ExtensionVersions {

    /**
     * §corpus-J : compatibilité annoncée par l'index, enfin vérifiée avant
     * téléchargement (docs/en/04 §4 la promettait ; `minAppVersion` n'était
     * lu nulle part). Retourne la raison d'incompatibilité, ou null.
     */
    fun incompatibilityReason(
        entryApiVersion: Int,
        entryMinAppVersion: Int,
        appApiVersion: Int,
        appVersionCode: Long,
    ): String? = when {
        entryApiVersion != appApiVersion ->
            "apiVersion $entryApiVersion ≠ $appApiVersion (extension incompatible avec cette version de l'app)"
        entryMinAppVersion > appVersionCode ->
            "requiert une version plus récente de l'app (minAppVersion $entryMinAppVersion > $appVersionCode)"
        else -> null
    }

    fun isNewer(
        installedVersion: Int,
        installedName: String,
        remoteVersion: Int,
        remoteName: String,
        installedSha: String = "",
        remoteSha: String = "",
    ): Boolean {
        // §chantier-E : le numéro entier fait foi. Avant, un nom différent
        // à semver égal (« 1.0.0-beta » vs « 1.0.0 ») était « plus récent »
        // dans les deux sens : deux dépôts se renvoyaient la mise à jour
        // en boucle. Même version + empreinte différente = republication.
        if (remoteVersion != installedVersion) return remoteVersion > installedVersion
        val sem = compareNames(remoteName, installedName)
        if (sem != 0) return sem > 0
        return remoteSha.isNotBlank() && installedSha.isNotBlank() &&
            !remoteSha.equals(installedSha, ignoreCase = true)
    }

    private fun compareNames(remote: String, installed: String): Int {
        val a = parts(remote)
        val b = parts(installed)
        if (a == null || b == null) return 0
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val d = (a.getOrElse(i) { 0 }) - (b.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    private fun parts(raw: String): List<Int>? {
        val body = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
        if (body.isBlank() || !body.any { it.isDigit() }) return null
        return body.split('.').map { token -> token.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }
}
