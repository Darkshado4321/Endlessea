package dev.endlesssea.app.crossapp

/**
 * §chantier K — recherche locale instantanée façon notes/flux.
 * Vérifié dans la référence (`packages/lib/services/search/`: filtres
 * `type:`, `any:`, recherche floue/regex, FTS) et références
 * (recherche dans les articles déjà téléchargés, hors-ligne).
 *
 * Transposé : chercher d'un coup dans bibliothèque, historique,
 * téléchargements, collections et fichiers locaux — sans réseau, sans
 * source, résultats au fil de la frappe avec surlignage, opérateurs
 * simples en français, tolérance aux fautes, recherches récentes.
 * Complète la recherche distante existante, ne la remplace pas.
 * Logique pure, non branchée.
 */

enum class LocalHitKind(val labelFr: String) {
    LIBRARY("Bibliothèque"), HISTORY("Historique"), DOWNLOAD("Téléchargement"),
    COLLECTION("Collection"), LOCAL_FILE("Fichier local"), QUEUE("File d'attente"),
}

data class LocalSearchItem(
    val id: String,
    val kind: LocalHitKind,
    val title: String,
    val subtitle: String? = null,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val downloaded: Boolean = false,
    val watched: Boolean = false,
    val favorite: Boolean = false,
    val lastTouchedMs: Long = 0L,
)

data class LocalSearchHit(
    val item: LocalSearchItem,
    val score: Int,
    /** Plages à surligner dans le titre (indices dans le titre original). */
    val titleSpans: List<IntRange>,
    val matchedOn: String,
)

data class ParsedLocalQuery(
    val terms: List<String>,
    val kind: LocalHitKind? = null,
    val year: Int? = null,
    val yearMin: Int? = null,
    val yearMax: Int? = null,
    val genre: String? = null,
    val onlyDownloaded: Boolean = false,
    val onlyUnwatched: Boolean = false,
    val onlyFavorites: Boolean = false,
    /** `ou:` / `any:1` façon référence : un seul terme suffit. */
    val anyTerm: Boolean = false,
    val raw: String = "",
)

object InstantLocalSearch {

    // §optimisation-vitesse : Regex pré-compilés une fois. Avant, ces motifs
    // étaient reconstruits à chaque appel — et [score] est appelé pour
    // chaque résultat à chaque frappe de recherche.
    private val reWhitespace = Regex("\\s+")
    private val reTokens = Regex("[^a-z0-9]+")
    /**
     * Opérateurs : `type:film|série|historique|téléchargement|collection|fichier`,
     * `année:2020`, `année:2010-2020`, `genre:drame`, `is:téléchargé|non-vu|favori`
     * (et équivalents anglais), `ou:1`. Tout le reste = termes libres.
     */
    fun parse(raw: String): ParsedLocalQuery {
        var kind: LocalHitKind? = null
        var year: Int? = null
        var yearMin: Int? = null
        var yearMax: Int? = null
        var genre: String? = null
        var downloaded = false
        var unwatched = false
        var favorites = false
        var any = false
        val terms = mutableListOf<String>()
        for (token in raw.trim().split(reWhitespace).filter { it.isNotEmpty() }) {
            val folded = TimedTextIndex.fold(token)
            val (key, value) = if (':' in folded) {
                folded.substringBefore(':') to folded.substringAfter(':')
            } else null to folded
            when (key) {
                "type", "dans" -> kind = when (value) {
                    "historique", "history" -> LocalHitKind.HISTORY
                    "telechargement", "telechargements", "download" -> LocalHitKind.DOWNLOAD
                    "collection", "collections" -> LocalHitKind.COLLECTION
                    "fichier", "fichiers", "local" -> LocalHitKind.LOCAL_FILE
                    "file", "queue" -> LocalHitKind.QUEUE
                    else -> LocalHitKind.LIBRARY
                }
                "annee", "year" -> {
                    val range = value.split('-')
                    if (range.size == 2) {
                        yearMin = range[0].toIntOrNull()
                        yearMax = range[1].toIntOrNull()
                    } else year = value.toIntOrNull()
                }
                "genre" -> genre = value
                "is", "est" -> when (value) {
                    "telecharge", "downloaded" -> downloaded = true
                    "non-vu", "unwatched", "a-voir" -> unwatched = true
                    "favori", "favorite" -> favorites = true
                }
                "ou", "any" -> any = value != "0"
                else -> terms += folded
            }
        }
        return ParsedLocalQuery(
            terms, kind, year, yearMin, yearMax, genre,
            downloaded, unwatched, favorites, any, raw,
        )
    }

    fun search(
        items: List<LocalSearchItem>,
        rawQuery: String,
        limit: Int = 50,
    ): List<LocalSearchHit> {
        val query = parse(rawQuery)
        if (query.terms.isEmpty() && query.kind == null && query.year == null &&
            query.genre == null && !query.onlyDownloaded && !query.onlyUnwatched &&
            !query.onlyFavorites && query.yearMin == null
        ) return emptyList()
        return items.mapNotNull { item -> score(item, query) }
            .sortedWith(
                compareByDescending<LocalSearchHit> { it.score }
                    .thenByDescending { it.item.lastTouchedMs }
                    .thenBy { it.item.title.lowercase() },
            )
            .take(limit.coerceAtLeast(0))
    }

    private fun score(item: LocalSearchItem, query: ParsedLocalQuery): LocalSearchHit? {
        if (query.kind != null && item.kind != query.kind) return null
        if (query.year != null && item.year != query.year) return null
        if (query.yearMin != null && (item.year == null || item.year < query.yearMin)) return null
        if (query.yearMax != null && (item.year == null || item.year > query.yearMax)) return null
        if (query.onlyDownloaded && !item.downloaded) return null
        if (query.onlyUnwatched && item.watched) return null
        if (query.onlyFavorites && !item.favorite) return null
        if (query.genre != null &&
            item.genres.none { TimedTextIndex.fold(it) == query.genre }
        ) return null

        val foldedTitle = TimedTextIndex.fold(item.title)
        val foldedSub = TimedTextIndex.fold(item.subtitle ?: "")
        val titleWords = foldedTitle.split(reTokens).filter { it.isNotEmpty() }
        var total = 0
        var matchedTerms = 0
        val spans = mutableListOf<IntRange>()
        var matchedOn = "filtre"
        for (term in query.terms) {
            val termScore = when {
                foldedTitle == term -> 100
                foldedTitle.startsWith(term) -> 80
                titleWords.any { it.startsWith(term) } -> 65
                foldedTitle.contains(term) -> 50
                foldedSub.contains(term) -> 30
                term.length >= 4 && titleWords.any { editDistance(it, term) <= 1 } -> 25
                term.length >= 7 && titleWords.any { editDistance(it, term) <= 2 } -> 15
                else -> 0
            }
            if (termScore > 0) {
                matchedTerms++
                total += termScore
                matchedOn = if (termScore >= 50) "titre" else if (termScore == 30) "détail" else "approchant"
                val idx = foldedTitle.indexOf(term)
                if (idx >= 0) spans += idx until (idx + term.length)
            }
        }
        if (query.terms.isNotEmpty()) {
            val ok = if (query.anyTerm) matchedTerms >= 1 else matchedTerms == query.terms.size
            if (!ok) return null
        } else {
            total = 10
        }
        if (item.downloaded) total += 3
        if (item.favorite) total += 2
        return LocalSearchHit(item, total, spans, matchedOn)
    }

    /** Distance d'édition bornée (fautes de frappe), implémentation originale. */
    fun editDistance(a: String, b: String, max: Int = 2): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                rowMin = minOf(rowMin, cur[j])
            }
            if (rowMin > max) return max + 1
            prev = cur
        }
        return prev[b.length]
    }

    /** Suggestions d'opérateurs quand la requête commence un mot-clé. */
    fun operatorSuggestions(raw: String): List<String> {
        val last = raw.trimEnd().substringAfterLast(' ')
        if (last.isEmpty() || ':' in last) return emptyList()
        val all = listOf(
            "type:", "année:", "genre:", "is:téléchargé", "is:non-vu", "is:favori", "ou:1",
        )
        return all.filter { TimedTextIndex.fold(it).startsWith(TimedTextIndex.fold(last)) }
    }
}

/** Recherches récentes locales (effaçables, jamais envoyées nulle part). */
class RecentLocalSearches(private val max: Int = 12) {
    private val entries = mutableListOf<String>()
    fun all(): List<String> = entries.toList()
    fun record(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        entries.removeAll { it.equals(q, ignoreCase = true) }
        entries.add(0, q)
        while (entries.size > max) entries.removeAt(entries.lastIndex)
    }
    fun remove(query: String) = entries.removeAll { it == query }
    fun clear() = entries.clear()
    fun encode(): String = entries.joinToString("\n")
    fun decode(text: String) {
        entries.clear()
        entries += text.lines().filter { it.isNotBlank() }.take(max)
    }
}
