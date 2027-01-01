package dev.endlesssea.app.transposable

/**
 * §chantier-G — migration de source en masse (logique pure, non branchée).
 *
 * Idées transposées : migration de tous les titres d'une source vers une
 * autre (SY/J2K), sélection par plage et fusion de plusieurs entrées
 *, options de copie de la migration unitaire (la référence : catégories,
 * progression, suivi…). Ici le plan est calculé d'avance, avec score de
 * correspondance, seuil d'acceptation automatique et file de revue pour
 * les cas ambigus — jamais de bascule silencieuse douteuse.
 *
 * Hook parent : pour chaque titre à migrer, chercher les candidats via la
 * recherche globale existante (`SourceAlternatives`), passer les résultats
 * à [MassMigrationPlanner.plan], afficher la revue, puis appliquer les
 * migrations acceptées via `SourceMigration.plan` existant (unitaire).
 * Extensions natives EndlessSea uniquement.
 */

/** Titre à migrer, avec ce qu'il faut préserver. */
data class MigrationSourceEntry(
    val mediaId: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val type: String = "",
    val year: Int? = null,
    val episodeCount: Int = 0,
    val categories: Set<String> = emptySet(),
    val status: String = "NONE",
    val favorite: Boolean = false,
    val watchedEpisodeNumbers: Set<Float> = emptySet(),
)

/** Candidat trouvé sur une autre source. */
data class MigrationCandidate(
    val mediaId: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val sourceId: String,
    val type: String = "",
    val year: Int? = null,
    val episodeCount: Int = 0,
    /** Fiabilité 0..1 de la source (voir SourceReliability), départage. */
    val sourceReliability: Double = 0.5,
)

enum class MigrationVerdict { AUTO_ACCEPT, NEEDS_REVIEW, NO_MATCH }

data class MigrationProposal(
    val entry: MigrationSourceEntry,
    val best: MigrationCandidate?,
    val score: Double,
    val runnerUpScore: Double,
    val verdict: MigrationVerdict,
    val reasons: List<String>,
)

data class MassMigrationPlan(
    val proposals: List<MigrationProposal>,
) {
    val autoAccepted: List<MigrationProposal>
        get() = proposals.filter { it.verdict == MigrationVerdict.AUTO_ACCEPT }
    val needsReview: List<MigrationProposal>
        get() = proposals.filter { it.verdict == MigrationVerdict.NEEDS_REVIEW }
    val noMatch: List<MigrationProposal>
        get() = proposals.filter { it.verdict == MigrationVerdict.NO_MATCH }
}

/** Ce que la migration copie de l'ancienne entrée vers la nouvelle. */
data class MigrationCopyOptions(
    val categories: Boolean = true,
    val status: Boolean = true,
    val favorite: Boolean = true,
    val progress: Boolean = true,
    val removeOldEntry: Boolean = false,
)

object MassMigrationPlanner {

    const val AUTO_ACCEPT_SCORE = 0.86
    const val REVIEW_SCORE = 0.55
    /** Écart minimal avec le second candidat pour accepter sans revue. */
    const val MIN_MARGIN = 0.08

    fun plan(
        entries: List<MigrationSourceEntry>,
        candidatesByEntry: Map<String, List<MigrationCandidate>>,
        preferredSourceId: String? = null,
    ): MassMigrationPlan {
        val proposals = entries.map { entry ->
            val scored = candidatesByEntry[entry.mediaId].orEmpty()
                .map { cand -> cand to score(entry, cand, preferredSourceId) }
                .sortedByDescending { it.second }
            val best = scored.firstOrNull()
            val runnerUp = scored.getOrNull(1)?.second ?: 0.0
            when {
                best == null || best.second < REVIEW_SCORE -> MigrationProposal(
                    entry, best?.first, best?.second ?: 0.0, runnerUp,
                    MigrationVerdict.NO_MATCH,
                    listOf("Aucun candidat assez proche"),
                )
                best.second >= AUTO_ACCEPT_SCORE && best.second - runnerUp >= MIN_MARGIN ->
                    MigrationProposal(
                        entry, best.first, best.second, runnerUp,
                        MigrationVerdict.AUTO_ACCEPT,
                        explain(entry, best.first),
                    )
                else -> MigrationProposal(
                    entry, best.first, best.second, runnerUp,
                    MigrationVerdict.NEEDS_REVIEW,
                    explain(entry, best.first) +
                        if (best.second - runnerUp < MIN_MARGIN) "Plusieurs candidats proches"
                        else "Correspondance incertaine",
                )
            }
        }
        return MassMigrationPlan(proposals)
    }

    /**
     * Score 0..1 : titre (principal + alternatifs), année, type, nombre
     * d'épisodes, fiabilité de la source, source préférée.
     */
    fun score(
        entry: MigrationSourceEntry,
        candidate: MigrationCandidate,
        preferredSourceId: String? = null,
    ): Double {
        val titleScore = titleSimilarity(
            listOf(entry.title) + entry.altTitles,
            listOf(candidate.title) + candidate.altTitles,
        )
        var score = titleScore * 0.62
        score += when {
            entry.year == null || candidate.year == null -> 0.05
            entry.year == candidate.year -> 0.12
            kotlin.math.abs(entry.year - candidate.year) == 1 -> 0.05
            else -> -0.10
        }
        score += when {
            entry.type.isBlank() || candidate.type.isBlank() -> 0.03
            entry.type.equals(candidate.type, ignoreCase = true) -> 0.08
            else -> -0.08
        }
        score += when {
            entry.episodeCount == 0 || candidate.episodeCount == 0 -> 0.02
            candidate.episodeCount >= entry.episodeCount -> 0.08
            candidate.episodeCount >= entry.episodeCount * 3 / 4 -> 0.03
            else -> -0.05
        }
        score += candidate.sourceReliability.coerceIn(0.0, 1.0) * 0.06
        if (preferredSourceId != null && candidate.sourceId == preferredSourceId) score += 0.04
        return score.coerceIn(0.0, 1.0)
    }

    private fun explain(entry: MigrationSourceEntry, candidate: MigrationCandidate): List<String> {
        val out = mutableListOf<String>()
        if (normalizeTitle(entry.title) == normalizeTitle(candidate.title)) out += "Titre identique"
        if (entry.year != null && entry.year == candidate.year) out += "Même année (${entry.year})"
        if (candidate.episodeCount >= entry.episodeCount && entry.episodeCount > 0) {
            out += "Au moins autant d'épisodes (${candidate.episodeCount})"
        }
        return out.ifEmpty { listOf("Titre proche") }
    }

    /** Similarité de titres : égalité normalisée, inclusion, jetons, Levenshtein borné. */
    fun titleSimilarity(aTitles: List<String>, bTitles: List<String>): Double {
        var best = 0.0
        for (a in aTitles) for (b in bTitles) {
            val na = normalizeTitle(a)
            val nb = normalizeTitle(b)
            if (na.isEmpty() || nb.isEmpty()) continue
            val s = when {
                na == nb -> 1.0
                na.contains(nb) || nb.contains(na) -> 0.88
                else -> maxOf(tokenJaccard(na, nb), levenshteinRatio(na, nb))
            }
            if (s > best) best = s
        }
        return best
    }

    fun normalizeTitle(raw: String): String {
        val folded = java.text.Normalizer.normalize(raw.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return folded
            .replace(Regex("\\b(season|saison|part|cour)\\s*\\d+\\b"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private fun tokenJaccard(a: String, b: String): Double {
        val ta = a.split(' ').filter { it.length > 1 }.toSet()
        val tb = b.split(' ').filter { it.length > 1 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        return ta.intersect(tb).size.toDouble() / ta.union(tb).size.toDouble()
    }

    private fun levenshteinRatio(a: String, b: String): Double {
        if (a.length > 80 || b.length > 80) return 0.0
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, curr.size)
        }
        val dist = prev[b.length]
        return 1.0 - dist.toDouble() / maxOf(a.length, b.length).toDouble()
    }

    /**
     * Fusion de doublons (idée de référence/SY « merge ») : plusieurs entrées du
     * même titre sur des sources différentes deviennent une entrée logique
     * qui garde le meilleur de chacune. Retourne l'entrée fusionnée et les
     * ids absorbés (à masquer, pas à supprimer sans confirmation).
     */
    fun mergeDuplicates(entries: List<MigrationSourceEntry>): Pair<MigrationSourceEntry, List<String>>? {
        if (entries.size < 2) return null
        val primary = entries.maxWithOrNull(
            compareBy({ it.episodeCount }, { it.watchedEpisodeNumbers.size }, { it.title.length }),
        )!!
        val merged = primary.copy(
            altTitles = (entries.flatMap { listOf(it.title) + it.altTitles })
                .distinct().filter { it != primary.title },
            episodeCount = entries.maxOf { it.episodeCount },
            categories = entries.flatMap { it.categories }.toSet(),
            favorite = entries.any { it.favorite },
            status = entries.map { it.status }.maxByOrNull { statusRank(it) } ?: primary.status,
            watchedEpisodeNumbers = entries.flatMap { it.watchedEpisodeNumbers }.toSet(),
        )
        return merged to entries.filter { it.mediaId != primary.mediaId }.map { it.mediaId }
    }

    private fun statusRank(status: String): Int = when (status.uppercase()) {
        "COMPLETED" -> 4
        "WATCHING" -> 3
        "WISHLIST" -> 2
        "DROPPED" -> 1
        else -> 0
    }
}
