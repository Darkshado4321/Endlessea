package dev.endlesssea.app.extensions

/**
 * Turns a pasted address into an index or a package, including repositories
 * that are not published as a GitHub release.
 */
object ExtensionAddress {
    private val githubRepo = Regex(
        """^https?://(?:www\.)?github\.com/([^/\s]+)/([^/\s?#]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val githubBlob = Regex(
        """^https?://(?:www\.)?github\.com/([^/\s]+)/([^/\s]+)/blob/([^/\s]+)/(.+)$""",
        RegexOption.IGNORE_CASE,
    )

    fun isDirectPackage(raw: String): Boolean {
        val path = raw.trim().substringBefore('?').substringBefore('#')
        val fileName = path.substringAfterLast('/')
        if (fileName.equals("index.json", ignoreCase = true)) return false
        return path.endsWith(".js", ignoreCase = true) ||
            path.endsWith(".esx", ignoreCase = true) ||
            path.endsWith(".json", ignoreCase = true)
    }

    /** Candidate index.json addresses, best first. Empty when [raw] is a package. */
    fun indexCandidates(raw: String): List<String> {
        // §chantier-E : espaces et identifiants dans l'URL refusés (ils
        // finiraient dans les journaux et le cache de dépôts).
        val trimmed = raw.trim()
        // Adresse collée sans schéma (« github.com/… ») : HTTPS implicite.
        val url = if ("://" !in trimmed && trimmed.contains('.')) {
            "https://$trimmed"
        } else {
            trimmed
        }
        if (url.isBlank() || url.any { it.isWhitespace() } || isDirectPackage(url)) {
            return emptyList()
        }
        val authority = url.substringAfter("://", "").substringBefore('/')
        if ('@' in authority) return emptyList()
        val blob = githubBlob.find(url)
        if (blob != null) {
            val (user, repo, branch, path) = blob.destructured
            return listOf("https://raw.githubusercontent.com/$user/${repo.removeSuffix(".git")}/$branch/$path")
        }
        // HTTPS seulement (localhost excepté) : RepoManager refuserait
        // de toute façon, autant ne pas proposer de candidats morts.
        val lower = url.lowercase()
        val isHttps = lower.startsWith("https://") ||
            lower.startsWith("http://localhost") || lower.startsWith("http://127.0.0.1")
        if (!isHttps) return emptyList()
        if (url.substringBefore('?').endsWith("index.json", ignoreCase = true)) return listOf(url)
        val repo = githubRepo.find(url) ?: return listOf(url, url.trimEnd('/') + "/index.json").distinct()
        val user = repo.groupValues[1]
        val name = repo.groupValues[2].removeSuffix(".git")
        if (user.equals("releases", true) || name.isBlank()) return listOf(url)
        val branch = Regex("""/(?:tree|blob)/([^/\s]+)""").find(url)?.groupValues?.getOrNull(1)
        val rawBranch = branch?.let { "https://raw.githubusercontent.com/$user/$name/$it/index.json" }
        return listOfNotNull(
            rawBranch,
            "https://github.com/$user/$name/releases/latest/download/index.json",
            "https://raw.githubusercontent.com/$user/$name/main/index.json",
            "https://raw.githubusercontent.com/$user/$name/master/index.json",
        ).distinct()
    }
}
