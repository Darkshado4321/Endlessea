package dev.endlesssea.app.max13b

import dev.endlesssea.app.ui.search.SearchItemUi

/**
 * §max13b — bibliothèque : audit local expliqué, index A-Z, doublons.
 *
 * Idées transposées (code officiel lu, rien copié) : tris/vues par
 * catégorie des références (déjà présents, non refaits),
 * index alphabétique de référence (interface publique), dossiers
 * et compteurs des références, migration de source de
 * la référence (déjà présente). Nouveautés ici : un audit « en forme »
 * 100 % local et expliqué (inédit), un filtre par lettre, et la
 * détection de doublons inter-sources reliée à la migration existante.
 * Aucune suppression automatique : l'audit propose, l'utilisateur agit.
 */
object LibraryBrain {

    // --- Index alphabétique ------------------------------------------------

    /** Lettre d'index : initiale repliée, articles ignorés, sinon '#'. */
    fun letterOf(title: String): Char {
        val folded = SearchBrain.fold(title)
        val stripped = folded.removePrefix("the ").removePrefix("le ")
            .removePrefix("la ").removePrefix("les ").removePrefix("l ")
        val first = stripped.firstOrNull() ?: return '#'
        return if (first in 'a'..'z') first.uppercaseChar() else '#'
    }

    data class LetterBucket(val letter: Char, val count: Int, val firstIndex: Int)

    /** Lettres présentes seulement, dans l'ordre, avec compteurs exacts. */
    fun letterIndex(items: List<SearchItemUi>): List<LetterBucket> {
        val counts = linkedMapOf<Char, Int>()
        val firsts = mutableMapOf<Char, Int>()
        items.forEachIndexed { index, item ->
            val letter = letterOf(item.title)
            counts[letter] = (counts[letter] ?: 0) + 1
            if (letter !in firsts) firsts[letter] = index
        }
        return counts.entries
            .sortedWith(compareBy { if (it.key == '#') '{' else it.key })
            .map { LetterBucket(it.key, it.value, firsts[it.key] ?: 0) }
    }

    fun filterByLetter(items: List<SearchItemUi>, letter: Char?): List<SearchItemUi> =
        if (letter == null) items else items.filter { letterOf(it.title) == letter }

    // --- Doublons inter-sources ---------------------------------------------

    data class DuplicateGroup(
        val title: String,
        val items: List<SearchItemUi>,
    ) {
        val sourceNames: List<String> =
            items.map { it.sourceName }.filter { it.isNotBlank() }.distinct()
    }

    /** Même titre (année compatible) présent via plusieurs fiches. */
    fun duplicates(items: List<SearchItemUi>): List<DuplicateGroup> =
        ResultRefine.cluster(items)
            .filter { it.isDuplicate }
            .map { DuplicateGroup(it.representative.title, it.members) }
            .sortedBy { SearchBrain.fold(it.title) }

    // --- Audit « bibliothèque en forme » (inédit) ---------------------------

    enum class IssueKind {
        DUPLICATE, NO_POSTER, NO_YEAR, NO_RATING, STALLED, LONG_UNSEEN, NO_GENRE,
    }

    data class Issue(
        val kind: IssueKind,
        val count: Int,
        val labelFr: String,
        val hintFr: String,
        /** Exemples bornés, pour agir sans fouiller. */
        val exampleIds: List<String>,
    )

    data class HealthReport(
        val total: Int,
        /** 0..100, expliqué par [issues]; jamais une note opaque seule. */
        val score: Int,
        val issues: List<Issue>,
    ) {
        val isHealthy: Boolean get() = issues.isEmpty()
        val summaryFr: String get() = when {
            total == 0 -> "Bibliothèque vide"
            isHealthy -> "Rien à signaler sur $total titres"
            else -> "$score/100 · ${issues.sumOf { it.count }} point(s) d'attention"
        }
    }

    private const val DAY_MS = 24L * 3600 * 1000

    /**
     * Audit local sur les seules métadonnées déjà portées par les cartes.
     * [lastWatchedById] et [nowMs] sont fournis par l'appelant : aucun
     * accès réseau, aucune écriture, aucun titre supprimé.
     */
    fun health(
        items: List<SearchItemUi>,
        lastWatchedById: Map<String, Long> = emptyMap(),
        nowMs: Long,
    ): HealthReport {
        if (items.isEmpty()) return HealthReport(0, 100, emptyList())
        val issues = mutableListOf<Issue>()
        fun add(kind: IssueKind, matched: List<SearchItemUi>, label: String, hint: String) {
            if (matched.isNotEmpty()) {
                issues += Issue(kind, matched.size, label, hint, matched.take(5).map { it.id })
            }
        }
        val dupItems = duplicates(items).flatMap { it.items }
        add(
            IssueKind.DUPLICATE, dupItems,
            "Doublons entre sources",
            "Appui long sur une fiche : « Changer de source » fusionne sans perdre la progression.",
        )
        add(
            IssueKind.NO_POSTER, items.filter { it.posterUrl.isNullOrBlank() },
            "Sans affiche",
            "La fiche s'ouvrira quand même ; l'affiche se remplit souvent après une visite.",
        )
        add(IssueKind.NO_YEAR, items.filter { it.year == null }, "Sans année", "Tri par année et regroupement moins précis.")
        add(IssueKind.NO_RATING, items.filter { it.rating == null }, "Sans note", "Le tri par note les place en fin, jamais en tête.")
        add(IssueKind.NO_GENRE, items.filter { it.genres.isEmpty() }, "Sans genre", "Suggestions et catégories dynamiques moins riches.")
        val stalled = items.filter { item ->
            val progress = item.progress ?: 0f
            val last = lastWatchedById[item.id]
            progress in 0.02f..0.9f && last != null && nowMs - last > 90 * DAY_MS
        }
        add(
            IssueKind.STALLED, stalled,
            "Commencés puis délaissés (> 90 jours)",
            "Reprendre, ou retirer de la bibliothèque : rien n'est fait automatiquement.",
        )
        val longUnseen = items.filter { item ->
            val added = item.addedAt
            val unseen = item.unseenCount ?: item.remainingCount ?: 0
            added != null && nowMs - added > 180 * DAY_MS &&
                unseen > 0 && (item.progress ?: 0f) == 0f &&
                item.id !in lastWatchedById
        }
        add(
            IssueKind.LONG_UNSEEN, longUnseen,
            "Ajoutés il y a plus de 6 mois, jamais commencés",
            "Candidats au ménage ou au prochain visionnage.",
        )
        // Score : pénalité proportionnelle, plafonnée par nature.
        var penalty = 0.0
        issues.forEach { issue ->
            val weight = when (issue.kind) {
                IssueKind.DUPLICATE -> 18.0
                IssueKind.NO_POSTER -> 10.0
                IssueKind.STALLED -> 8.0
                IssueKind.LONG_UNSEEN -> 6.0
                else -> 4.0
            }
            penalty += weight * (issue.count.toDouble() / items.size).coerceAtMost(1.0)
        }
        val score = (100.0 - penalty).toInt().coerceIn(0, 100)
        return HealthReport(items.size, score, issues.sortedByDescending { it.count })
    }

    // --- Équilibre de collection (inédit, descriptif) -----------------------

    data class CollectionBalance(
        val byType: Map<String, Int>,
        val byDecade: Map<String, Int>,
        val topGenres: List<Pair<String, Int>>,
        val unseenTotal: Int,
        val startedCount: Int,
        val finishedCount: Int,
    ) {
        val summaryFr: String get() = buildList {
            byType.entries.sortedByDescending { it.value }.take(3)
                .forEach { add("${it.value} ${it.key.lowercase()}") }
            if (unseenTotal > 0) add("$unseenTotal épisodes non vus")
            if (startedCount > 0) add("$startedCount en cours")
        }.joinToString(" · ")
    }

    fun balance(items: List<SearchItemUi>): CollectionBalance {
        val byType = items.groupingBy { it.type?.name ?: "OTHER" }.eachCount()
        val byDecade = items.mapNotNull { it.year }
            .groupingBy { "${it / 10 * 10}s" }.eachCount()
            .toSortedMap()
        val topGenres = items.flatMap { it.genres }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(5).map { it.key to it.value }
        return CollectionBalance(
            byType = byType,
            byDecade = byDecade,
            topGenres = topGenres,
            unseenTotal = items.sumOf { it.unseenCount ?: it.remainingCount ?: 0 },
            startedCount = items.count { (it.progress ?: 0f) in 0.02f..0.9f },
            finishedCount = items.count { (it.progress ?: 0f) >= 0.9f },
        )
    }
}
