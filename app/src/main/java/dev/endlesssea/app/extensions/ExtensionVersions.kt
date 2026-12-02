package dev.endlesssea.app.extensions

/**
 * Une republication peut changer le numéro entier, le nom de version, ou seulement
 * le fichier. L'un des trois suffit pour proposer la mise à jour.
 */
object ExtensionVersions {
    fun isNewer(
        installedVersion: Int,
        installedName: String,
        remoteVersion: Int,
        remoteName: String,
        installedSha: String = "",
        remoteSha: String = "",
    ): Boolean {
        val sem = compareNames(remoteName, installedName)
        if (sem > 0) return true
        if (sem < 0 && remoteVersion <= installedVersion) return false
        if (remoteName.isNotBlank() && installedName.isNotBlank() && remoteName != installedName && sem >= 0) return true
        if (remoteVersion > installedVersion) return true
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
        val body = raw.trim().substringBefore('-').substringBefore('+')
        if (body.isBlank() || !body.any { it.isDigit() }) return null
        return body.split('.').map { token -> token.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }
}
