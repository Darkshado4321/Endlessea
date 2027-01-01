package dev.endlesssea.app.max13b

import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §max13b — raffinement des résultats déjà reçus, sans relancer les sources.
 *
 * Idées transposées (code officiel lu, rien copié) : facettes
 * type/année/genre de référence (interface publique), filtres
 * trois-états des références (étude manga autorisée, aucun manga
 * repris), regroupement catalogue des références, lignes par source
 * des références. EndlessSea regroupait par source mais ne
 * permettait ni de filtrer après coup ni de fusionner le même titre
 * venu de plusieurs extensions : c'est ce trou qui est comblé, en
 * opt-in, sur les seules données déjà affichées.
 */
object ResultRefine {

    // §optimisation-vitesse : Regex pré-compilés une fois.
    private val reSpaces = Regex(""" +""")

    enum class FacetKind { TYPE, DECADE, LANG, RATING, GENRE, SOURCE }

    data class Facet(val kind: FacetKind, val value: String, val labelFr: String, val count: Int) {
        val key: String get() = "${kind.name}:$value"
    }

    data class Selection(val keys: Set<String> = emptySet()) {
        fun toggle(facet: Facet): Selection =
            if (facet.key in keys) copy(keys = keys - facet.key) else copy(keys = keys + facet.key)
        val isEmpty: Boolean get() = keys.isEmpty()
    }

    private fun typeLabel(item: SearchItemUi): String = when (item.type?.name) {
        "ANIME" -> "Anime"; "MOVIE" -> "Film"; "SERIES" -> "Série"
        "OVA" -> "OVA"; "ONA" -> "ONA"; "SPECIAL" -> "Spécial"
        else -> "Autre"
    }

    private fun decadeOf(year: Int?): String? =
        year?.takeIf { it in 1930..2039 }?.let { "${it / 10 * 10}s" }

    private fun ratingBucket(rating: Double?): String? = when {
        rating == null -> null
        rating >= 8.0 -> "8+"
        rating >= 7.0 -> "7+"
        rating >= 6.0 -> "6+"
        else -> "<6"
    }

    /** Valeurs de facette portées par un item, par nature. */
    fun valuesOf(item: SearchItemUi): Map<FacetKind, Set<String>> = buildMap {
        put(FacetKind.TYPE, setOf(typeLabel(item)))
        decadeOf(item.year)?.let { put(FacetKind.DECADE, setOf(it)) }
        if (item.audioLangs.isNotEmpty()) {
            put(FacetKind.LANG, item.audioLangs.map { it.uppercase() }.toSet())
        }
        ratingBucket(item.rating)?.let { put(FacetKind.RATING, setOf(it)) }
        if (item.genres.isNotEmpty()) put(FacetKind.GENRE, item.genres.toSet())
        if (item.sourceName.isNotBlank()) put(FacetKind.SOURCE, setOf(item.sourceName))
    }

    /**
     * Facettes avec compteurs exacts sur l'ensemble reçu. Une facette
     * qui ne discrimine rien (un seul choix couvrant tout) est omise,
     * sauf SOURCE (savoir d'où vient quoi reste utile).
     */
    fun facets(items: List<SearchItemUi>, maxPerKind: Int = 8): List<Facet> {
        if (items.size < 4) return emptyList()
        val out = mutableListOf<Facet>()
        for (kind in FacetKind.entries) {
            val counts = mutableMapOf<String, Int>()
            items.forEach { item ->
                valuesOf(item)[kind]?.forEach { counts[it] = (counts[it] ?: 0) + 1 }
            }
            val useful = counts.entries
                .filter { kind == FacetKind.SOURCE || it.value < items.size }
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(maxPerKind)
            if (useful.size >= 2 || kind == FacetKind.SOURCE && useful.isNotEmpty()) {
                useful.forEach { (value, count) ->
                    out += Facet(kind, value, labelFor(kind, value), count)
                }
            }
        }
        return out
    }

    private fun labelFor(kind: FacetKind, value: String): String = when (kind) {
        FacetKind.RATING -> "Note $value"
        FacetKind.DECADE -> "Années $value"
        else -> value
    }

    /** OU dans une nature, ET entre natures. Aucune sélection = tout. */
    fun apply(items: List<SearchItemUi>, selection: Selection): List<SearchItemUi> {
        if (selection.isEmpty) return items
        val byKind = selection.keys.mapNotNull { key ->
            val kind = FacetKind.entries.firstOrNull { key.startsWith(it.name + ":") }
                ?: return@mapNotNull null
            kind to key.removePrefix(kind.name + ":")
        }.groupBy({ it.first }, { it.second })
        return items.filter { item ->
            val values = valuesOf(item)
            byKind.all { (kind, wanted) ->
                values[kind]?.any { it in wanted } == true
            }
        }
    }

    // --- Regroupement du même titre entre sources -------------------------

    data class TitleCluster(
        /** Représentant affiché (fiche la plus complète). */
        val representative: SearchItemUi,
        val members: List<SearchItemUi>,
    ) {
        val sourceNames: List<String> =
            members.map { it.sourceName }.filter { it.isNotBlank() }.distinct()
        val isDuplicate: Boolean get() = members.size > 1
        /** Sous-titre honnête : jamais de fusion silencieuse. */
        val summaryFr: String get() = if (!isDuplicate) {
            representative.subtitle.orEmpty()
        } else {
            "${members.size} sources" +
                if (sourceNames.isNotEmpty()) " · " + sourceNames.joinToString(", ") else ""
        }
        /** Carte affichée : représentant enrichi des métadonnées des autres. */
        fun displayItem(): SearchItemUi {
            if (!isDuplicate) return representative
            return representative.copy(
                posterUrl = representative.posterUrl
                    ?: members.firstNotNullOfOrNull { it.posterUrl },
                bannerUrl = representative.bannerUrl
                    ?: members.firstNotNullOfOrNull { it.bannerUrl },
                rating = members.mapNotNull { it.rating }.maxOrNull() ?: representative.rating,
                year = representative.year ?: members.firstNotNullOfOrNull { it.year },
                genres = members.flatMap { it.genres }.distinct(),
                audioLangs = members.flatMap { it.audioLangs }.distinct(),
                subtitle = summaryFr,
            )
        }
    }

    private val SEASON_SUFFIX = Regex(
        "\\b(saison|season|partie|part|cour)\\s*\\d+\\b|\\bs\\d{1,2}\\b",
    )

    private fun completeness(item: SearchItemUi): Int =
        (if (item.posterUrl != null) 4 else 0) +
            (if (item.bannerUrl != null) 2 else 0) +
            (if (item.rating != null) 2 else 0) +
            (if (item.year != null) 1 else 0) +
            item.genres.size.coerceAtMost(3) +
            item.audioLangs.size.coerceAtMost(2)

    /**
     * Fusionne les fiches de même titre/année. Deux années connues
     * différentes ne fusionnent jamais (remakes) ; une année inconnue
     * rejoint le groupe du même titre s'il est unique.
     */
    fun cluster(items: List<SearchItemUi>): List<TitleCluster> {
        val byTitle = items.groupBy {
            SearchBrain.fold(it.title).replace(SEASON_SUFFIX, " ")
                .trim().replace(reSpaces, " ")
        }
        val clusters = mutableListOf<TitleCluster>()
        for ((_, sameTitle) in byTitle) {
            val knownYears = sameTitle.mapNotNull { it.year }.distinct()
            val groups: List<List<SearchItemUi>> = when {
                knownYears.size <= 1 -> listOf(sameTitle)
                else -> knownYears.map { year ->
                    sameTitle.filter { it.year == year }
                } + listOfNotNull(sameTitle.filter { it.year == null }.takeIf { it.isNotEmpty() })
            }
            groups.forEach { group ->
                val representative = group.maxWithOrNull(
                    compareBy<SearchItemUi> { completeness(it) }
                        .thenBy { it.rating ?: -1.0 },
                ) ?: return@forEach
                clusters += TitleCluster(representative, group)
            }
        }
        // Ordre d'apparition du premier membre conservé.
        val firstIndex = items.withIndex().associate { it.value.id to it.index }
        return clusters.sortedBy { cluster ->
            cluster.members.minOf { firstIndex[it.id] ?: Int.MAX_VALUE }
        }
    }

    /** Vue regroupée prête pour la grille existante. */
    fun clusteredItems(items: List<SearchItemUi>): List<SearchItemUi> =
        cluster(items).map { it.displayItem() }

    /** Nombre de fiches que le regroupement masquerait (dit à l'utilisateur). */
    fun hiddenByClustering(items: List<SearchItemUi>): Int =
        items.size - cluster(items).size
}
