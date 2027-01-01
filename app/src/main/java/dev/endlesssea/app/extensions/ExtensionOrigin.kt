package dev.endlesssea.app.extensions

/** Origine affichée d'une extension : dépôt, GitHub, ou fichier local en bac à sable. */
object ExtensionOrigin {
    fun githubPage(url: String?): String? {
        val value = url?.trim().orEmpty()
        if (value.isEmpty()) return null
        val raw = Regex("""https://raw\.githubusercontent\.com/([^/]+)/([^/]+)""").find(value)
        if (raw != null) return "https://github.com/${raw.groupValues[1]}/${raw.groupValues[2]}"
        return Regex("""https://github\.com/[^/\s]+/[^/\s]+""").find(value)?.value?.removeSuffix(".git")
    }

    fun label(repoUrl: String?, author: String): String {
        val who = author.trim().ifBlank { "auteur inconnu" }
        val page = githubPage(repoUrl)
        return when {
            page != null -> "Dépôt GitHub · $who · $page"
            // Sans query/fragment : un jeton dans l'URL du dépôt ne doit
            // pas finir dans un libellé affichable/exportable.
            !repoUrl.isNullOrBlank() ->
                "Dépôt · $who · ${repoUrl.substringBefore('?').substringBefore('#')}"
            else -> "Fichier local · bac à sable · $who"
        }
    }
}
