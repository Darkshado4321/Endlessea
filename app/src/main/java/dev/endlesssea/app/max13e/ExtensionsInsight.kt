package dev.endlesssea.app.max13e

/**
 * Chantier 13-E — bilan honnête des extensions natives, en mots simples.
 *
 * Tout est dérivé de l'état réel affiché (installées, catalogue, dépôts,
 * priorité) : aucun compteur inventé. Les conflits (même extension
 * proposée par plusieurs dépôts avec des versions différentes) et les
 * restes (priorité pointant sur une extension absente) sont dits en une
 * phrase courte, avec l'action qui débloque — jamais de jargon.
 *
 * Aucun format d'extension étranger, aucune source par défaut, aucun
 * secret dans l'export (les adresses sont nettoyées de leurs paramètres).
 */
data class InstalledFact(
    val pkg: String,
    val name: String,
    val enabled: Boolean,
    val hasUpdate: Boolean,
    val hasError: Boolean,
    val originKnown: Boolean,
)

data class CatalogFact(
    val id: String,
    val name: String,
    val repoName: String,
    val version: Int,
    val sha256: String,
)

data class ExtensionsBilan(
    val installed: Int,
    val active: Int,
    val updates: Int,
    val errors: Int,
    val repos: Int,
    /** Extensions installées dont le dépôt d'origine n'est plus là. */
    val orphaned: Int,
    /** Entrées de priorité qui ne correspondent plus à rien d'installé. */
    val stalePriority: Int,
    /** Conflits dépôt contre dépôt, phrases prêtes à afficher. */
    val conflicts: List<String>,
) {
    /** Phrase de résumé, courte (tient en TV et à 115 % d'échelle). */
    fun summary(): String = when {
        installed == 0 && repos == 0 ->
            "Aucune extension. Ajoutez un dépôt pour commencer."
        installed == 0 ->
            "Aucune extension installée. Ouvrez le catalogue."
        else -> buildList {
            add("$active active(s) sur $installed")
            if (updates > 0) add("$updates mise(s) à jour")
            if (errors > 0) add("$errors en erreur")
            if (orphaned > 0) add("$orphaned sans dépôt d'origine")
        }.joinToString(" · ")
    }

    /** Problèmes à signaler, du plus bloquant au moins bloquant. */
    fun problems(): List<String> = buildList {
        if (errors > 0) add("$errors extension(s) en erreur : touchez « En erreur » pour les voir.")
        addAll(conflicts)
        if (orphaned > 0) {
            add("$orphaned extension(s) restent installées mais leur dépôt a été retiré : elles ne recevront plus de mise à jour.")
        }
        if (stalePriority > 0) {
            add("La priorité des sources cite $stalePriority extension(s) absente(s) : sans effet, vous pouvez l'ignorer ou la refaire.")
        }
    }
}

object ExtensionsInsight {
    /**
     * Une installation locale n'est pas « orpheline » : elle n'a jamais
     * promis de suivre un dépôt. Une extension issue d'un dépôt ne devient
     * orpheline que si son origine a disparu ET qu'aucun catalogue chargé ne
     * la publie encore. Cette distinction évite de signaler à tort les
     * paquets installés manuellement.
     */
    fun originKnown(
        originRepoUrl: String?,
        configuredRepoUrls: Set<String>,
        listedNow: Boolean,
    ): Boolean {
        if (listedNow) return true
        val origin = normalizeRepoUrl(originRepoUrl) ?: return true
        return configuredRepoUrls.any { normalizeRepoUrl(it) == origin }
    }

    private fun normalizeRepoUrl(raw: String?): String? = raw
        ?.substringBefore('?')
        ?.substringBefore('#')
        ?.trim()
        ?.trimEnd('/')
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }

    fun bilan(
        installed: List<InstalledFact>,
        catalog: List<CatalogFact>,
        repoCount: Int,
        priorityOrder: List<String>,
    ): ExtensionsBilan {
        val installedIds = installed.mapTo(HashSet()) { it.pkg }
        return ExtensionsBilan(
            installed = installed.size,
            active = installed.count { it.enabled },
            updates = installed.count { it.hasUpdate },
            errors = installed.count { it.hasError },
            repos = repoCount,
            orphaned = installed.count { !it.originKnown },
            stalePriority = priorityOrder.count { it !in installedIds },
            conflicts = conflicts(catalog),
        )
    }

    /**
     * Même identifiant proposé par plusieurs dépôts avec un contenu
     * différent (version ou empreinte) : l'utilisateur doit savoir que
     * « mettre à jour » dépend du dépôt choisi, pas d'une vérité unique.
     */
    fun conflicts(catalog: List<CatalogFact>): List<String> =
        catalog.groupBy { it.id }
            .filterValues { rows ->
                rows.map { it.repoName }.distinct().size > 1 &&
                    rows.map { it.version to it.sha256 }.distinct().size > 1
            }
            .entries
            .sortedBy { it.value.first().name.lowercase() }
            .take(3)
            .map { (_, rows) ->
                val name = rows.first().name
                val repos = rows.map { it.repoName }.distinct().joinToString(", ")
                "« $name » est proposée par plusieurs dépôts ($repos) avec des versions différentes."
            }

    /**
     * Permissions en mots simples. Un nom inconnu est montré tel quel
     * (honnête) plutôt que masqué ou traduit de travers.
     */
    fun permissionLabel(raw: String): String = when (raw.trim().uppercase()) {
        "INTERNET", "NETWORK" -> "Accès à Internet"
        "COOKIES" -> "Cookies du site source"
        "STORAGE", "FILES" -> "Fichiers de l'application"
        "WEBVIEW", "CAPTCHA" -> "Page Web (parfois pour un captcha)"
        "EXTRACTORS" -> "Extracteurs de liens vidéo"
        "SETTINGS" -> "Ses propres réglages"
        else -> raw.trim()
    }

    fun permissionsSummary(raw: List<String>): String {
        val labels = raw.map { permissionLabel(it) }.filter { it.isNotBlank() }.distinct()
        return if (labels.isEmpty()) {
            "Permissions : aucune déclarée."
        } else {
            "Permissions : " + labels.joinToString(", ") + "."
        }
    }

    /** Adresse sans paramètres ni identifiants : rien de secret ne sort. */
    fun cleanUrl(url: String): String {
        val noQuery = url.substringBefore('?').substringBefore('#')
        val schemeEnd = noQuery.indexOf("://")
        if (schemeEnd < 0) return noQuery.trim()
        val rest = noQuery.substring(schemeEnd + 3)
        val hostAndPath = rest.substringAfter('@', rest)
        return noQuery.substring(0, schemeEnd + 3) + hostAndPath
    }

    /**
     * Liste à partager/copier pour réinstaller ailleurs : noms, versions,
     * dépôts nettoyés. Aucun réglage d'extension, aucun mot de passe,
     * aucun contenu. Texte simple, relisible par un humain.
     */
    fun exportList(
        installed: List<Triple<String, String, Boolean>>,
        repoUrls: List<String>,
    ): String = buildString {
        appendLine("Mes extensions Endless Sea")
        appendLine()
        if (installed.isEmpty()) {
            appendLine("Aucune extension installée.")
        } else {
            installed.sortedBy { it.first.lowercase() }.forEach { (name, version, enabled) ->
                appendLine("- $name (v$version)" + if (enabled) "" else " — désactivée")
            }
        }
        if (repoUrls.isNotEmpty()) {
            appendLine()
            appendLine("Dépôts :")
            repoUrls.map { cleanUrl(it) }.distinct().sorted().forEach { appendLine("- $it") }
        }
        appendLine()
        append("Liste sans réglages ni mots de passe.")
    }
}
