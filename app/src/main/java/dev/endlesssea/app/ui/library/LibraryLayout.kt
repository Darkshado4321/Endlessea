package dev.endlesssea.app.ui.library

import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §es-060 (tranche 2) — dispositions de bibliothèque, tris et dossiers,
 * en logique pure testable.
 *
 * Variantes : `shelf` et `tabs` sont les skins legacy ; `dense_grid`,
 * `list` et `folders` sont nouvelles (document UI uniquement, sinon le
 * skin legacy fait foi exactement comme avant).
 *
 * Params de la famille `library` (document UI, persistés sans migration
 * Room) :
 *  - `sort`: `title` (défaut = alphabétique actuel) | `rating` |
 *    `year` | `added` | `progress` | `unseen` (non-vus) |
 *    `last_watched` (dernier vu) | `random` (aléatoire déterministe,
 *    graine persistée : même graine = même ordre, « Mélanger » change
 *    la graine). Les tris n'utilisent que les
 *    données locales déjà portées par les items ; une donnée absente
 *    place l'item en fin, jamais en tête par accident.
 *  - `sort_desc`: inverse le sens naturel du tri.
 *  - `view_by_category`: vue par catégorie/onglet, encodée
 *    `cle=variante;cle2=variante2` (clés : identifiant de catégorie,
 *    `FAV`, `ALL`, `LOCAL`…). Une variante inconnue est ignorée.
 *  - `density`: `compact|comfortable|spacious` pour dense_grid.
 */
object LibraryLayout {
    val LEGACY: Set<String> = setOf("shelf", "tabs")
    val NEW: Set<String> = setOf("dense_grid", "list", "folders")
    val ALL: Set<String> = LEGACY + NEW

    fun resolve(configChoice: String?, legacySkin: String?): String = when {
        configChoice in NEW -> configChoice!!
        legacySkin in ALL -> legacySkin!!
        configChoice in ALL -> configChoice!!
        else -> "shelf"
    }

    /** Vue par catégorie parsée ; entrées invalides ignorées. */
    fun parseViewByCategory(raw: String?): Map<String, String> =
        raw?.split(';')
            ?.mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val key = parts[0].trim()
                val variant = parts[1].trim().lowercase()
                if (key.isEmpty() || variant !in ALL) null else key to variant
            }
            ?.toMap()
            ?: emptyMap()

    /**
     * Variante effective pour la catégorie/onglet courant : la vue
     * persistée par catégorie gagne sur la variante globale.
     */
    fun variantForCategory(
        globalVariant: String,
        categoryKey: String,
        viewByCategory: Map<String, String>,
    ): String = viewByCategory[categoryKey] ?: globalVariant

    /** Sérialise une vue par catégorie (inverse de [parseViewByCategory]). */
    fun encodeViewByCategory(map: Map<String, String>): String =
        map.entries.filter { it.key.isNotBlank() && it.value in ALL }
            .sortedBy { it.key }
            .joinToString(";") { "${it.key}=${it.value}" }

    /** Tri par catégorie : même encodage `cle=tri;…`, tris inconnus ignorés. */
    fun parseSortByCategory(raw: String?): Map<String, Sort> =
        raw?.split(';')
            ?.mapNotNull { entry ->
                val parts = entry.split('=', limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val key = parts[0].trim()
                val sort = parseSort(parts[1])
                // parseSort retombe sur TITLE : distinguer « title » explicite
                // d'une valeur inconnue, qui doit être ignorée.
                val known = parts[1].trim().lowercase() in SORT_IDS
                if (key.isEmpty() || !known) null else key to sort
            }
            ?.toMap()
            ?: emptyMap()

    fun encodeSortByCategory(map: Map<String, Sort>): String =
        map.entries.filter { it.key.isNotBlank() }
            .sortedBy { it.key }
            .joinToString(";") { "${it.key}=${sortId(it.value)}" }

    fun sortId(sort: Sort): String = when (sort) {
        Sort.TITLE -> "title"
        Sort.RATING -> "rating"
        Sort.YEAR -> "year"
        Sort.ADDED -> "added"
        Sort.PROGRESS -> "progress"
        Sort.UNSEEN -> "unseen"
        Sort.LAST_WATCHED -> "last_watched"
        Sort.RANDOM -> "random"
    }

    private val SORT_IDS = setOf(
        "title", "titre", "rating", "note", "year", "date", "added", "ajout",
        "progress", "progression", "unseen", "non_vus", "non-vus",
        "last_watched", "dernier_vu", "random", "aleatoire", "aléatoire",
    )

    enum class Sort { TITLE, RATING, YEAR, ADDED, PROGRESS, UNSEEN, LAST_WATCHED, RANDOM }

    fun parseSort(raw: String?): Sort = when (raw?.trim()?.lowercase()) {
        "rating", "note" -> Sort.RATING
        "year", "date" -> Sort.YEAR
        "added", "ajout" -> Sort.ADDED
        "progress", "progression" -> Sort.PROGRESS
        "unseen", "non_vus", "non-vus" -> Sort.UNSEEN
        "last_watched", "dernier_vu" -> Sort.LAST_WATCHED
        "random", "aleatoire", "aléatoire" -> Sort.RANDOM
        else -> Sort.TITLE
    }

    /**
     * Tri stable. Sens naturel : titre croissant, note/année/ajout/
     * progression décroissants (le plus pertinent d'abord). À valeur
     * égale ou absente, repli alphabétique pour un ordre déterministe.
     * [descending] non nul force le sens (param `sort_desc`).
     */
    fun sortItems(
        items: List<SearchItemUi>,
        sort: Sort,
        descending: Boolean? = null,
        /** Dernier visionnage (epoch ms) par id média, pour [Sort.LAST_WATCHED]. */
        lastWatchedById: Map<String, Long> = emptyMap(),
        /** Graine du tri aléatoire déterministe ; même graine, même ordre. */
        randomSeed: Long = 0L,
    ): List<SearchItemUi> {
        if (sort == Sort.RANDOM) {
            // Hachage stable (FNV-1a 64) de graine+id : déterministe entre
            // recompositions et redémarrages, sans état. Le sens inverse
            // inverse simplement l'ordre obtenu.
            val shuffled = items.sortedWith(
                compareBy<SearchItemUi> { deterministicHash(randomSeed, it.id) }
                    .thenBy { it.title.lowercase() },
            )
            return if (descending == true) shuffled.reversed() else shuffled
        }
        if (sort == Sort.TITLE && descending == null) {
            // Chemin actuel exact de l'écran calme.
            return items.sortedBy { it.title.lowercase() }
        }
        val naturalDesc = sort != Sort.TITLE
        val desc = descending ?: naturalDesc
        val byTitle = compareBy<SearchItemUi> { it.title.lowercase() }
        val primary: Comparator<SearchItemUi> = when (sort) {
            Sort.TITLE -> byTitle
            Sort.RATING -> compareBy(nullsLast<Double>()) { it.rating }
            Sort.YEAR -> compareBy(nullsLast<Int>()) { it.year }
            Sort.ADDED -> compareBy(nullsLast<Long>()) { it.addedAt }
            Sort.PROGRESS -> compareBy(nullsLast<Float>()) { it.progress }
            Sort.UNSEEN -> compareBy(nullsLast<Int>()) { it.unseenCount }
            Sort.LAST_WATCHED -> compareBy(nullsLast<Long>()) { lastWatchedById[it.id] }
            Sort.RANDOM -> byTitle // traité plus haut, jamais atteint
        }
        val directed = if (desc) primary.reversed() else primary
        // Les absents restent en fin même en décroissant : reversed
        // les mettrait en tête, on les repousse explicitement.
        return items.sortedWith(
            compareBy<SearchItemUi> { item ->
                when (sort) {
                    Sort.RATING -> item.rating == null
                    Sort.YEAR -> item.year == null
                    Sort.ADDED -> item.addedAt == null
                    Sort.PROGRESS -> item.progress == null
                    Sort.UNSEEN -> item.unseenCount == null
                    Sort.LAST_WATCHED -> lastWatchedById[item.id] == null
                    Sort.TITLE, Sort.RANDOM -> false
                }
            }.then(directed).then(byTitle),
        )
    }

    /** Un dossier de la vue `folders`: nom, items, compteur exact. */
    data class FolderGroup(
        val name: String,
        val items: List<SearchItemUi>,
    ) {
        val count: Int get() = items.size
        val unseenTotal: Int get() = items.sumOf { it.unseenCount ?: 0 }
    }

    /**
     * Regroupe les cartes par catégorie personnalisée. [membersOf]
     * rend les identifiants membres d'une catégorie tels que stockés
     * (id média, ou `folder:<uri>` pour un dossier local). Un item peut
     * appartenir à plusieurs dossiers (multi-appartenance existante) ;
     * les items sans dossier vont dans [ungroupedLabel]. Les dossiers
     * vides sont omis, l'ordre des catégories est conservé.
     */
    fun groupByFolders(
        items: List<SearchItemUi>,
        categories: List<String>,
        membersOf: (String) -> Collection<String>,
        ungroupedLabel: String = "Sans dossier",
    ): List<FolderGroup> {
        val grouped = mutableListOf<FolderGroup>()
        val claimed = mutableSetOf<String>()
        for (category in categories) {
            val members = membersOf(category).toSet()
            if (members.isEmpty()) continue
            val inFolder = items.filter { item ->
                item.id in members ||
                    (item.id.startsWith("local-folder:") &&
                        "folder:${item.id.removePrefix("local-folder:")}" in members) ||
                    (item.id.startsWith("local:") &&
                        "folder:${item.id.removePrefix("local:")}" in members)
            }
            if (inFolder.isNotEmpty()) {
                grouped += FolderGroup(category, inFolder)
                claimed += inFolder.map { it.id }
            }
        }
        val rest = items.filter { it.id !in claimed }
        if (rest.isNotEmpty() || grouped.isEmpty()) {
            grouped += FolderGroup(ungroupedLabel, rest)
        }
        return grouped
    }

    /**
     * Fusionne les doublons créés par un renommage ou une autre source.
     * Année différente = œuvre distincte ; à identité égale, la fiche la plus
     * riche gagne afin de ne perdre ni affiche, ni progression, ni métadonnées.
     */
    fun deduplicate(items: List<SearchItemUi>): List<SearchItemUi> {
        fun key(item: SearchItemUi): String {
            val normalized = item.title.lowercase()
                .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
            return "$normalized|${item.year ?: 0}"
        }
        fun richness(item: SearchItemUi): Int =
            (if (!item.posterUrl.isNullOrBlank()) 4 else 0) +
                (if (!item.subtitle.isNullOrBlank()) 2 else 0) +
                item.genres.size.coerceAtMost(4) +
                (if (item.progress != null) 3 else 0) +
                (if (item.unseenCount != null) 1 else 0)
        return items.groupBy(::key).values.map { group ->
            group.maxWithOrNull(compareBy<SearchItemUi>(::richness).thenBy { it.id })!!
        }
    }

    /** FNV-1a 64 bits sur graine + id : stable, sans dépendance. */
    fun deterministicHash(seed: Long, id: String): Long {
        var hash = -3750763034362895579L // offset basis FNV-1a 64
        fun mix(byte: Int) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= 1099511628211L // prime FNV
        }
        var s = seed
        repeat(8) { mix((s and 0xFF).toInt()); s = s ushr 8 }
        id.forEach { c -> mix(c.code); mix(c.code ushr 8) }
        return hash
    }

    /** Regroupement de la vue dossiers. */
    enum class Grouping { CATEGORIES, SOURCE, SMART }

    fun parseGrouping(raw: String?): Grouping = when (raw?.trim()?.lowercase()) {
        "source" -> Grouping.SOURCE
        "smart", "dynamique" -> Grouping.SMART
        else -> Grouping.CATEGORIES
    }

    /**
     * Dossiers par source d'origine (ES-218) : le préfixe d'extension de
     * l'id média (`<extension>:<clé>`), « Local » pour les dossiers/fichiers
     * locaux, « Téléchargements » pour les groupes téléchargés. Aucun item
     * n'est perdu ni dupliqué ; groupes triés par nom, « Sans source » en fin.
     */
    fun groupBySource(items: List<SearchItemUi>): List<FolderGroup> {
        fun sourceOf(item: SearchItemUi): String = when {
            item.id.startsWith("local-folder:") || item.id.startsWith("local:") -> "Local"
            item.id.startsWith("downloaded:") -> "Téléchargements"
            item.sourceName.isNotBlank() -> item.sourceName
            item.sourcePkg.isNotBlank() -> item.sourcePkg
            ':' in item.id -> item.id.substringBefore(':').ifBlank { "Sans source" }
            else -> "Sans source"
        }
        return items.groupBy(::sourceOf).entries
            .sortedWith(compareBy({ it.key == "Sans source" }, { it.key.lowercase() }))
            .map { (name, group) -> FolderGroup(name, group) }
    }

    /**
     * Catégories dynamiques (ES-060) calculées des seules données locales :
     * à reprendre (progression entamée), non terminés (non-vus connus > 0),
     * jamais commencés (aucune progression ni dernier visionnage connu),
     * terminés (statut local). Un item peut être dans plusieurs groupes ;
     * les groupes vides sont omis. [lastWatchedById] vide = inconnu, on ne
     * devine pas « jamais commencé » depuis la seule absence d'historique
     * si une progression existe.
     */
    fun smartGroups(
        items: List<SearchItemUi>,
        lastWatchedById: Map<String, Long> = emptyMap(),
    ): List<FolderGroup> {
        val resume = items.filter { (it.progress ?: 0f) > 0f && (it.progress ?: 0f) < 0.95f }
        val unfinished = items.filter { (it.unseenCount ?: 0) > 0 }
        val neverStarted = items.filter {
            (it.progress ?: 0f) <= 0f && lastWatchedById[it.id] == null &&
                it.statusLabel != "Terminé"
        }
        val finished = items.filter { it.statusLabel == "Terminé" }
        return listOf(
            FolderGroup("À reprendre", resume),
            FolderGroup("Non terminés", unfinished),
            FolderGroup("Jamais commencés", neverStarted),
            FolderGroup("Terminés", finished),
        ).filter { it.items.isNotEmpty() }
            .ifEmpty { listOf(FolderGroup("Sans dossier", items)) }
    }

    /** Largeur de colonne dense_grid selon la densité demandée. */
    fun denseColumnWidthDp(density: String?, cardScale: Float): Float {
        val base = when (density?.trim()?.lowercase()) {
            "spacious", "large" -> 112f
            "comfortable" -> 96f
            else -> 84f // compact, défaut de la variante dense
        }
        return base * cardScale.coerceIn(0.75f, 1.6f)
    }
}
