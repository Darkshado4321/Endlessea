package dev.endlesssea.core.search

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.max
import kotlin.math.min

data class UnifiedSearchFilter(
    val selectedExtensionIds: Set<String> = emptySet(),
    val year: Int? = null,
    val genres: Set<String> = emptySet(),
    val mediaType: String? = null,
)

data class UnifiedSearchResultItem(
    val extensionId: String,
    val sourceName: String,
    val mediaId: String,
    val title: String,
    val year: Int? = null,
    val genres: Set<String> = emptySet(),
    val mediaType: String? = null,
)

data class UnifiedSearchGroup(
    val extensionId: String,
    val sourceName: String,
    val items: List<UnifiedSearchResultItem>,
)

/**
 * Moteur de recherche unifiée multi-extensions :
 * - Interrogation parallèle des sources sélectionnées
 * - Regroupement des résultats par source
 * - Filtres combinés (année, genres, type)
 * - Historique et suggestions tolérantes aux fautes de frappe
 */
class UnifiedSearchEngine(
    private val maxHistorySize: Int = 30,
) {
    private val history = ArrayDeque<String>()

    @Synchronized
    fun recordQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        history.remove(clean)
        history.addFirst(clean)
        while (history.size > maxHistorySize) history.removeLast()
    }

    @Synchronized
    fun recentQueries(): List<String> = history.toList()

    @Synchronized
    fun suggest(prefix: String, limit: Int = 6): List<String> {
        val q = prefix.trim().lowercase()
        if (q.isEmpty()) return history.take(limit)
        return history
            .filter { it.lowercase().contains(q) || fuzzyDistance(it.lowercase(), q) <= 2 }
            .take(limit)
    }

    suspend fun searchGrouped(
        query: String,
        filter: UnifiedSearchFilter,
        sources: Map<String, suspend (String) -> List<UnifiedSearchResultItem>>,
    ): List<UnifiedSearchGroup> = coroutineScope {
        val cleanQuery = query.trim()
        recordQuery(cleanQuery)

        val targetEntries = if (filter.selectedExtensionIds.isEmpty()) {
            sources.entries.toList()
        } else {
            sources.entries.filter { it.key in filter.selectedExtensionIds }
        }

        targetEntries.map { (extId, runner) ->
            async {
                val raw = runCatching { runner(cleanQuery) }.getOrDefault(emptyList())
                val filtered = raw.filter { item ->
                    val okYear = filter.year == null || item.year == filter.year
                    val okType = filter.mediaType == null || item.mediaType.equals(filter.mediaType, ignoreCase = true)
                    val okGenres = filter.genres.isEmpty() || filter.genres.all { g ->
                        item.genres.any { it.equals(g, ignoreCase = true) }
                    }
                    okYear && okType && okGenres
                }
                if (filtered.isEmpty()) null
                else UnifiedSearchGroup(
                    extensionId = extId,
                    sourceName = filtered.first().sourceName,
                    items = filtered,
                )
            }
        }.awaitAll().filterNotNull()
    }

    private fun fuzzyDistance(a: String, b: String): Int {
        val lenA = a.length
        val lenB = b.length
        if (max(lenA, lenB) == 0) return 0
        val prev = IntArray(lenB + 1) { it }
        val curr = IntArray(lenB + 1)
        for (i in 1..lenA) {
            curr[0] = i
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[lenB]
    }
}
