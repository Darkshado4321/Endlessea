package dev.endlesssea.app.ui.extensions

import java.text.Normalizer

/**
 * Logique pure de la liste des extensions (chantier I) : filtres, tris,
 * santé, priorité et raisons d'état vide.
 *
 * Avant, tout vivait en `remember` dans l'écran, entremêlé au rendu :
 * impossible à tester, et les règles (ex. « erreurs d'abord ») n'existaient
 * qu'en un exemplaire implicite. Ici, l'écran projette ses données en
 * « faits » plats, cette logique décide de l'ordre et de la visibilité, et
 * l'écran ne fait que dessiner. Aucune donnée n'est lue ni écrite ici, le
 * contrat d'extension est inchangé, aucun format nouveau n'apparaît :
 * seuls les formats déjà existants (.js/.esx/.json) sont filtrés.
 */

/** Les trois vues de l'écran, dans l'ordre d'usage. */
internal enum class ExtensionsTab(val label: String) {
    INSTALLED("Installées"),
    CATALOG("Catalogue"),
    REPOS("Dépôts"),
}

internal enum class InstalledFilter(val label: String) {
    ALL("Toutes"),
    ACTIVE("Actives"),
    DISABLED("Désactivées"),
    UPDATES("Mises à jour"),
    ERRORS("En erreur"),
}

internal enum class RepoCatalogFilter(val label: String) {
    ALL("Toutes"),
    AVAILABLE("Disponibles"),
    UPDATES("Mises à jour"),
    INSTALLED("Installées"),
}

internal enum class ExtensionSort(val label: String) {
    PRIORITY("Priorité"),
    NAME("Nom"),
    ACTIVE_FIRST("Actives d'abord"),
    UPDATES_FIRST("Mises à jour"),
    ERRORS_FIRST("Erreurs d'abord"),
    HEALTH("Santé"),
}

internal enum class PackageFormatFilter(val label: String) {
    ALL("Tous formats"),
    JS(".js"),
    ESX(".esx"),
    JSON(".json"),
}

/** Santé d'une source, du meilleur au pire pour le tri. */
internal enum class ExtensionHealth(val rank: Int, val label: String) {
    HEALTHY(0, "En forme"),
    CHECKING(1, "Test en cours"),
    UNKNOWN(2, "Non testée"),
    DEGRADED(3, "Lente"),
    DOWN(4, "En panne"),
}

/** Faits plats d'une extension installée, tels que l'écran les connaît. */
internal data class InstalledExtensionFacts(
    val pkg: String,
    val name: String,
    val description: String = "",
    val enabled: Boolean,
    val hasUpdate: Boolean = false,
    val hasError: Boolean = false,
    val health: ExtensionHealth = ExtensionHealth.UNKNOWN,
    /** Rang dans l'ordre de priorité des sources ; null = pas classée. */
    val priorityIndex: Int? = null,
    val format: String = "",
    val languages: List<String> = emptyList(),
)

/** Faits plats d'une entrée de catalogue (un dépôt, une extension). */
internal data class CatalogExtensionFacts(
    val id: String,
    val repoUrl: String,
    val name: String,
    val description: String = "",
    val installed: Boolean = false,
    val installedEnabled: Boolean = false,
    val hasUpdate: Boolean = false,
    val hasError: Boolean = false,
    val health: ExtensionHealth = ExtensionHealth.UNKNOWN,
    val priorityIndex: Int? = null,
    val format: String = "",
    val languages: List<String> = emptyList(),
)

/** Pourquoi une liste est vide : chaque raison a son explication et son action. */
internal enum class ExtensionsEmptyReason {
    /** Aucune extension installée du tout. */
    NOTHING_INSTALLED,
    /** Aucun dépôt configuré : le catalogue ne peut rien montrer. */
    NO_REPO,
    /** Des dépôts existent mais leur catalogue est vide (pas encore synchronisé ?). */
    EMPTY_CATALOG,
    /** Le dépôt choisi est en erreur de synchronisation. */
    REPO_ERROR,
    /** Il y a des éléments, mais les filtres/recherche les masquent tous. */
    FILTERED_OUT,
}

internal object ExtensionsListLogic {

    fun normalize(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()

    /** Recherche sans accents, tous les mots requis (nom, description, id). */
    fun matchesQuery(query: String, vararg fields: String): Boolean {
        val tokens = normalize(query).trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val haystack = normalize(fields.joinToString(" "))
        return tokens.all { it in haystack }
    }

    private fun formatMatches(filter: PackageFormatFilter, format: String): Boolean =
        when (filter) {
            PackageFormatFilter.ALL -> true
            PackageFormatFilter.JS -> format == ".js"
            PackageFormatFilter.ESX -> format == ".esx"
            PackageFormatFilter.JSON -> format == ".json"
        }

    private fun languageMatches(languages: List<String>, picked: String?): Boolean =
        picked == null || languages.any { it.equals(picked, ignoreCase = true) }

    /** Rang de priorité triable : les non-classées passent après, par nom. */
    private fun priorityRank(index: Int?): Int = index ?: Int.MAX_VALUE

    fun filterAndSortInstalled(
        items: List<InstalledExtensionFacts>,
        filter: InstalledFilter,
        format: PackageFormatFilter,
        language: String?,
        query: String,
        sort: ExtensionSort,
        savedLanguages: Set<String> = emptySet(),
    ): List<InstalledExtensionFacts> {
        val filtered = items.filter { item ->
            val byFilter = when (filter) {
                InstalledFilter.ALL -> true
                InstalledFilter.ACTIVE -> item.enabled
                InstalledFilter.DISABLED -> !item.enabled
                InstalledFilter.UPDATES -> item.hasUpdate
                InstalledFilter.ERRORS -> item.hasError || item.health == ExtensionHealth.DOWN
            }
            val bySavedLanguages = savedLanguages.isEmpty() ||
                item.languages.isEmpty() ||
                item.languages.any { it.lowercase() in savedLanguages }
            byFilter &&
                formatMatches(format, item.format) &&
                languageMatches(item.languages, language) &&
                bySavedLanguages &&
                matchesQuery(query, item.name, item.description, item.pkg)
        }
        val byName = compareBy<InstalledExtensionFacts> { normalize(it.name) }
        return when (sort) {
            ExtensionSort.PRIORITY -> filtered.sortedWith(
                compareBy<InstalledExtensionFacts> { priorityRank(it.priorityIndex) }.then(byName),
            )
            ExtensionSort.NAME -> filtered.sortedWith(byName)
            ExtensionSort.ACTIVE_FIRST -> filtered.sortedWith(
                compareByDescending<InstalledExtensionFacts> { it.enabled }.then(byName),
            )
            ExtensionSort.UPDATES_FIRST -> filtered.sortedWith(
                compareByDescending<InstalledExtensionFacts> { it.hasUpdate }.then(byName),
            )
            ExtensionSort.ERRORS_FIRST -> filtered.sortedWith(
                compareByDescending<InstalledExtensionFacts> {
                    it.hasError || it.health == ExtensionHealth.DOWN
                }.then(byName),
            )
            ExtensionSort.HEALTH -> filtered.sortedWith(
                compareBy<InstalledExtensionFacts> { it.health.rank }.then(byName),
            )
        }
    }

    fun filterAndSortCatalog(
        items: List<CatalogExtensionFacts>,
        filter: RepoCatalogFilter,
        format: PackageFormatFilter,
        language: String?,
        savedLanguages: Set<String>,
        query: String,
        sort: ExtensionSort,
    ): List<CatalogExtensionFacts> {
        val filtered = items.filter { item ->
            val byFilter = when (filter) {
                RepoCatalogFilter.ALL -> true
                RepoCatalogFilter.AVAILABLE -> !item.installed
                RepoCatalogFilter.UPDATES -> item.hasUpdate
                RepoCatalogFilter.INSTALLED -> item.installed
            }
            // Langues sauvegardées : une entrée sans langue déclarée passe
            // toujours (on ne masque pas sur une donnée absente).
            val bySavedLanguages = savedLanguages.isEmpty() ||
                item.languages.isEmpty() ||
                item.languages.any { it.lowercase() in savedLanguages }
            byFilter &&
                formatMatches(format, item.format) &&
                languageMatches(item.languages, language) &&
                bySavedLanguages &&
                matchesQuery(query, item.name, item.description, item.id)
        }
        val byName = compareBy<CatalogExtensionFacts> { normalize(it.name) }
        return when (sort) {
            ExtensionSort.PRIORITY -> filtered.sortedWith(
                compareBy<CatalogExtensionFacts> { priorityRank(it.priorityIndex) }.then(byName),
            )
            ExtensionSort.NAME -> filtered.sortedWith(byName)
            ExtensionSort.ACTIVE_FIRST -> filtered.sortedWith(
                compareByDescending<CatalogExtensionFacts> { it.installedEnabled }
                    .thenByDescending { it.installed }
                    .then(byName),
            )
            ExtensionSort.UPDATES_FIRST -> filtered.sortedWith(
                compareByDescending<CatalogExtensionFacts> { it.hasUpdate }.then(byName),
            )
            ExtensionSort.ERRORS_FIRST -> filtered.sortedWith(
                compareByDescending<CatalogExtensionFacts> {
                    it.hasError || it.health == ExtensionHealth.DOWN
                }.then(byName),
            )
            ExtensionSort.HEALTH -> filtered.sortedWith(
                compareBy<CatalogExtensionFacts> { it.health.rank }.then(byName),
            )
        }
    }

    /**
     * Raison d'une liste installées vide, ou null si elle n'est pas vide.
     * [totalInstalled] compte avant filtres (mais après masquage 18+).
     */
    fun installedEmptyReason(totalInstalled: Int, shown: Int): ExtensionsEmptyReason? =
        when {
            shown > 0 -> null
            totalInstalled == 0 -> ExtensionsEmptyReason.NOTHING_INSTALLED
            else -> ExtensionsEmptyReason.FILTERED_OUT
        }

    /**
     * Raison d'un catalogue vide, ou null s'il ne l'est pas.
     * [repoCount] dépôts configurés, [catalogTotal] entrées avant filtres
     * pour le périmètre choisi, [selectedRepoHasError] erreur du dépôt choisi.
     */
    fun catalogEmptyReason(
        repoCount: Int,
        catalogTotal: Int,
        shown: Int,
        selectedRepoHasError: Boolean,
    ): ExtensionsEmptyReason? = when {
        shown > 0 -> null
        repoCount == 0 -> ExtensionsEmptyReason.NO_REPO
        selectedRepoHasError && catalogTotal == 0 -> ExtensionsEmptyReason.REPO_ERROR
        catalogTotal == 0 -> ExtensionsEmptyReason.EMPTY_CATALOG
        else -> ExtensionsEmptyReason.FILTERED_OUT
    }

    /** Libellé de priorité affichable : « Priorité 3 » ou « Non classée ». */
    fun priorityLabel(priorityIndex: Int?): String =
        priorityIndex?.let { "Priorité ${it + 1}" } ?: "Non classée"

    /** Résumé d'en-tête : « 3/5 actives · 1 mise à jour · 1 en erreur ». */
    fun summaryLabel(active: Int, total: Int, updates: Int, errors: Int): String =
        buildList {
            add("$active/$total actives")
            if (updates > 0) add("$updates mise(s) à jour")
            if (errors > 0) add("$errors en erreur")
        }.joinToString(" · ")
}
