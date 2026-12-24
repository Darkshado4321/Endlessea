package dev.endlesssea.app.transposable

/**
 * §chantier-G — catégories dynamiques définies par règles (logique pure,
 * non branchée).
 *
 * Idée transposée des lecteurs manga/romans étudiés (catégories dynamiques
 * SY/J2K, regroupement la référence, catégories masquées la référence) : au lieu de
 * ranger chaque titre à la main, l'utilisateur décrit une règle
 * (« genre Action + non terminé + épisodes non vus ») et la catégorie se
 * remplit toute seule. Aucun contenu manga/roman : seuls les champs vidéo
 * d'EndlessSea (anime/film/série) sont utilisés.
 *
 * Hook parent : alimenter [LibrarySnapshotItem] depuis `LibraryViewModel`
 * (media + library + historique déjà chargés), persister les règles via
 * [DynamicCategoryCodec] dans `LibraryPrefs` (clé par profil), afficher les
 * groupes produits par [DynamicCategories.group] comme onglets/sections de
 * bibliothèque. Aucune migration Room nécessaire.
 */

/** Vue plate et pure d'un titre de bibliothèque, suffisante pour les règles. */
data class LibrarySnapshotItem(
    val mediaId: String,
    val title: String,
    val type: String = "",                 // ANIME / FILM / SERIE / OVA / ONA…
    val sourceId: String = "",             // extension native EndlessSea
    val status: String = "NONE",           // NONE/WISHLIST/WATCHING/COMPLETED/DROPPED
    val favorite: Boolean = false,
    val genres: Set<String> = emptySet(),
    val languages: Set<String> = emptySet(),
    val studios: Set<String> = emptySet(),
    val year: Int? = null,
    val rating: Double? = null,
    val unseenCount: Int = 0,
    val downloadedCount: Int = 0,
    val started: Boolean = false,
    val tracked: Boolean = false,
    val addedAtMs: Long = 0L,
    val lastWatchedAtMs: Long? = null,
    val manualCategories: Set<String> = emptySet(),
)

enum class RuleField {
    GENRE, LANGUAGE, STUDIO, TYPE, SOURCE, STATUS, MANUAL_CATEGORY,
    FAVORITE, TRACKED, STARTED, HAS_UNSEEN, HAS_DOWNLOADS,
    YEAR_AT_LEAST, YEAR_AT_MOST, RATING_AT_LEAST,
    ADDED_WITHIN_DAYS, WATCHED_WITHIN_DAYS, NOT_WATCHED_FOR_DAYS,
}

/**
 * Une condition. [values] est comparé sans casse/accents pour les champs
 * texte ; pour les champs numériques/booléens, la première valeur porte le
 * seuil (« 2020 », « 7.5 », « 30 » jours) ou est ignorée.
 * [negated] inverse la condition (« genre ≠ Horreur »).
 */
data class CategoryRule(
    val field: RuleField,
    val values: Set<String> = emptySet(),
    val negated: Boolean = false,
) {
    fun matches(item: LibrarySnapshotItem, nowMs: Long): Boolean {
        val raw = when (field) {
            RuleField.GENRE -> intersects(item.genres)
            RuleField.LANGUAGE -> intersects(item.languages)
            RuleField.STUDIO -> intersects(item.studios)
            RuleField.MANUAL_CATEGORY -> intersects(item.manualCategories)
            RuleField.TYPE -> item.type.fold() in foldedValues()
            RuleField.SOURCE -> item.sourceId.fold() in foldedValues()
            RuleField.STATUS -> item.status.fold() in foldedValues()
            RuleField.FAVORITE -> item.favorite
            RuleField.TRACKED -> item.tracked
            RuleField.STARTED -> item.started
            RuleField.HAS_UNSEEN -> item.unseenCount > 0
            RuleField.HAS_DOWNLOADS -> item.downloadedCount > 0
            RuleField.YEAR_AT_LEAST -> item.year != null && item.year >= thresholdInt()
            RuleField.YEAR_AT_MOST -> item.year != null && item.year <= thresholdInt()
            RuleField.RATING_AT_LEAST -> item.rating != null && item.rating >= thresholdDouble()
            RuleField.ADDED_WITHIN_DAYS ->
                item.addedAtMs > 0 && nowMs - item.addedAtMs <= daysMs()
            RuleField.WATCHED_WITHIN_DAYS ->
                item.lastWatchedAtMs != null && nowMs - item.lastWatchedAtMs <= daysMs()
            RuleField.NOT_WATCHED_FOR_DAYS ->
                item.lastWatchedAtMs == null || nowMs - item.lastWatchedAtMs >= daysMs()
        }
        return if (negated) !raw else raw
    }

    private fun intersects(have: Set<String>): Boolean {
        val want = foldedValues()
        return have.any { it.fold() in want }
    }

    private fun foldedValues(): Set<String> = values.map { it.fold() }.toSet()
    private fun thresholdInt(): Int = values.firstOrNull()?.toIntOrNull() ?: Int.MIN_VALUE
    private fun thresholdDouble(): Double = values.firstOrNull()?.toDoubleOrNull() ?: 0.0
    private fun daysMs(): Long =
        (values.firstOrNull()?.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 86_400_000L

}

private fun String.fold(): String =
    java.text.Normalizer.normalize(lowercase().trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")

/** Une catégorie dynamique : toutes les règles (ET) ou une seule (OU). */
data class DynamicCategory(
    val id: String,
    val label: String,
    val rules: List<CategoryRule>,
    val matchAny: Boolean = false,
    val hidden: Boolean = false,
    val position: Int = 0,
) {
    fun matches(item: LibrarySnapshotItem, nowMs: Long): Boolean {
        if (rules.isEmpty()) return false
        return if (matchAny) rules.any { it.matches(item, nowMs) }
        else rules.all { it.matches(item, nowMs) }
    }
}

/** Comment les groupes dynamiques cohabitent avec le reste. */
enum class DynamicGroupingMode {
    /** Un seul groupe « Tout » + les catégories dynamiques en filtres. */
    GLOBAL,
    /** Catégories dynamiques + groupe « Sans catégorie » pour le reste. */
    ALL_BUT_UNGROUPED,
    /** Catégories dynamiques uniquement (un titre peut être dans plusieurs). */
    ALL,
}

data class DynamicGroup(
    val category: DynamicCategory?,
    val label: String,
    val items: List<LibrarySnapshotItem>,
) {
    val count: Int get() = items.size
}

object DynamicCategories {

    const val UNGROUPED_LABEL = "Sans catégorie"
    const val ALL_LABEL = "Tout"

    /**
     * Regroupe [items] selon [categories]. Les catégories masquées sont
     * exclues sauf si [includeHidden] (écran de gestion). Les groupes vides
     * sont omis sauf si [keepEmpty] (aperçu pendant l'édition d'une règle).
     * L'ordre des titres est conservé tel que fourni (tri amont).
     */
    fun group(
        items: List<LibrarySnapshotItem>,
        categories: List<DynamicCategory>,
        mode: DynamicGroupingMode = DynamicGroupingMode.ALL_BUT_UNGROUPED,
        nowMs: Long,
        includeHidden: Boolean = false,
        keepEmpty: Boolean = false,
    ): List<DynamicGroup> {
        val visible = categories
            .filter { includeHidden || !it.hidden }
            .sortedWith(compareBy({ it.position }, { it.label.lowercase() }))
        val groups = visible.map { cat ->
            DynamicGroup(cat, cat.label, items.filter { cat.matches(it, nowMs) })
        }.filter { keepEmpty || it.items.isNotEmpty() }

        return when (mode) {
            DynamicGroupingMode.ALL -> groups
            DynamicGroupingMode.GLOBAL ->
                listOf(DynamicGroup(null, ALL_LABEL, items)) + groups
            DynamicGroupingMode.ALL_BUT_UNGROUPED -> {
                val groupedIds = groups.flatMap { g -> g.items.map { it.mediaId } }.toSet()
                val rest = items.filter { it.mediaId !in groupedIds }
                if (rest.isEmpty()) groups
                else groups + DynamicGroup(null, UNGROUPED_LABEL, rest)
            }
        }
    }

    /** Compteurs par catégorie (badges d'onglets), masquées incluses. */
    fun counts(
        items: List<LibrarySnapshotItem>,
        categories: List<DynamicCategory>,
        nowMs: Long,
    ): Map<String, Int> =
        categories.associate { cat -> cat.id to items.count { cat.matches(it, nowMs) } }

    /** Règles prédéfinies utiles, proposées à l'utilisateur (rien par défaut). */
    fun presets(): List<DynamicCategory> = listOf(
        DynamicCategory(
            id = "preset-unseen", label = "À rattraper",
            rules = listOf(
                CategoryRule(RuleField.HAS_UNSEEN),
                CategoryRule(RuleField.STATUS, setOf("WATCHING")),
            ),
        ),
        DynamicCategory(
            id = "preset-downloaded", label = "Téléchargés",
            rules = listOf(CategoryRule(RuleField.HAS_DOWNLOADS)),
        ),
        DynamicCategory(
            id = "preset-not-started", label = "Pas encore commencés",
            rules = listOf(CategoryRule(RuleField.STARTED, negated = true)),
        ),
        DynamicCategory(
            id = "preset-recent", label = "Ajoutés récemment",
            rules = listOf(CategoryRule(RuleField.ADDED_WITHIN_DAYS, setOf("30"))),
        ),
        DynamicCategory(
            id = "preset-stalled", label = "En pause depuis longtemps",
            rules = listOf(
                CategoryRule(RuleField.STATUS, setOf("WATCHING")),
                CategoryRule(RuleField.NOT_WATCHED_FOR_DAYS, setOf("60")),
            ),
        ),
        DynamicCategory(
            id = "preset-favorites-unseen", label = "Favoris avec nouveautés",
            rules = listOf(
                CategoryRule(RuleField.FAVORITE),
                CategoryRule(RuleField.HAS_UNSEEN),
            ),
        ),
    )

    /** Validation avant sauvegarde : libellé non vide, règles exploitables. */
    fun validate(category: DynamicCategory): List<String> {
        val problems = mutableListOf<String>()
        if (category.label.isBlank()) problems += "label_blank"
        if (category.rules.isEmpty()) problems += "no_rules"
        category.rules.forEach { rule ->
            val needsValues = rule.field !in setOf(
                RuleField.FAVORITE, RuleField.TRACKED, RuleField.STARTED,
                RuleField.HAS_UNSEEN, RuleField.HAS_DOWNLOADS,
            )
            if (needsValues && rule.values.none { it.isNotBlank() }) {
                problems += "rule_without_values:${rule.field.name}"
            }
        }
        return problems
    }
}

/**
 * Codec compact et stable pour persister/sauvegarder les catégories
 * dynamiques sans nouvelle table : une ligne par catégorie, champs séparés
 * par des caractères improbables dans un libellé, valeurs échappées.
 * Format : id␟label␟position␟hidden␟matchAny␟FIELD[!]=v1,v2;FIELD=v
 */
object DynamicCategoryCodec {

    private const val FS = "\u001F"
    private const val RS = "\u001E"

    fun encode(categories: List<DynamicCategory>): String =
        categories.joinToString(RS) { cat ->
            val rules = cat.rules.joinToString(";") { rule ->
                val neg = if (rule.negated) "!" else ""
                val vals = rule.values.joinToString(",") { escape(it) }
                "${rule.field.name}$neg=$vals"
            }
            listOf(
                escape(cat.id), escape(cat.label), cat.position.toString(),
                if (cat.hidden) "1" else "0", if (cat.matchAny) "1" else "0", rules,
            ).joinToString(FS)
        }

    fun decode(raw: String?): List<DynamicCategory> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(RS).mapNotNull { line ->
            val parts = line.split(FS)
            if (parts.size < 6) return@mapNotNull null
            val rules = parts[5].split(";").filter { it.isNotBlank() }.mapNotNull { token ->
                val eq = token.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                var name = token.substring(0, eq)
                val negated = name.endsWith("!")
                if (negated) name = name.dropLast(1)
                val field = runCatching { RuleField.valueOf(name) }.getOrNull()
                    ?: return@mapNotNull null
                val values = token.substring(eq + 1)
                    .split(",").filter { it.isNotEmpty() }
                    .map { unescape(it) }.toSet()
                CategoryRule(field, values, negated)
            }
            DynamicCategory(
                id = unescape(parts[0]),
                label = unescape(parts[1]),
                position = parts[2].toIntOrNull() ?: 0,
                hidden = parts[3] == "1",
                matchAny = parts[4] == "1",
                rules = rules,
            )
        }
    }

    private fun escape(s: String): String = s
        .replace("%", "%25").replace(FS, "%1F").replace(RS, "%1E")
        .replace(";", "%3B").replace(",", "%2C").replace("=", "%3D")

    private fun unescape(s: String): String = s
        .replace("%3D", "=").replace("%2C", ",").replace("%3B", ";")
        .replace("%1E", RS).replace("%1F", FS).replace("%25", "%")
}
