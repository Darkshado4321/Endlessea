package dev.endlesssea.app.search

import dev.endlesssea.core.identity.CanonicalIdentity

/**
 * §es-133/203 (tranche 3) — alternatives entre sources **existantes** et
 * plan d'AutoFix d'un titre cassé, au niveau logique (pur, testé).
 *
 * Idées reprises (code original) : recherche d'alternatives bornée et
 * parallélisme plafonné, AutoFix qui ne migre que vers un candidat sain et
 * certain (la référence `alternatives/`). Aucune nouvelle source : seuls
 * les candidats rendus par les extensions déjà installées sont classés,
 * via l'identité canonique locale ([CanonicalIdentity]). Une ambiguïté
 * n'est jamais tranchée en silence : le plan la remonte à l'utilisateur.
 *
 * La migration effective (progression, catégories, téléchargements) relève
 * de la bibliothèque : ce fichier produit le **plan** vérifiable, pas
 * l'écriture.
 */
object SourceAlternatives {

    /** Bornes d'une recherche d'alternatives (charge sources plafonnée). */
    const val MAX_SOURCES: Int = 6
    const val MAX_CANDIDATES: Int = 12
    const val PER_SOURCE_TIMEOUT_MS: Long = 8_000L

    /** Un candidat rendu par une autre source existante. */
    data class Candidate(
        val sourcePkg: String,
        val sourceName: String,
        val itemId: String,
        val fingerprint: CanonicalIdentity.Fingerprint,
        /** Source réputée saine au moment du classement (pas en pause/morte). */
        val sourceHealthy: Boolean = true,
    )

    /** Candidat classé, avec le verdict d'identité qui le justifie. */
    data class Ranked(
        val candidate: Candidate,
        val verdict: CanonicalIdentity.Verdict,
    ) {
        val score: Double get() = CanonicalIdentity.scoreOf(verdict)
    }

    /**
     * Classe les alternatives d'un titre : exclut la source d'origine,
     * écarte les non-correspondances, trie certain > fort > ambigu, puis
     * score, puis source saine d'abord. Borné à [MAX_CANDIDATES].
     */
    fun rank(
        target: CanonicalIdentity.Fingerprint,
        originSourcePkg: String,
        candidates: List<Candidate>,
    ): List<Ranked> = candidates
        .filter { it.sourcePkg != originSourcePkg }
        .map { Ranked(it, CanonicalIdentity.match(target, it.fingerprint)) }
        .filter { it.verdict !is CanonicalIdentity.Verdict.None }
        .sortedWith(
            compareBy<Ranked> { verdictTier(it.verdict) }
                .thenByDescending { it.score }
                .thenByDescending { it.candidate.sourceHealthy },
        )
        .take(MAX_CANDIDATES)

    private fun verdictTier(verdict: CanonicalIdentity.Verdict): Int = when (verdict) {
        is CanonicalIdentity.Verdict.ExactExternal -> 0
        is CanonicalIdentity.Verdict.StrongTitle -> 1
        is CanonicalIdentity.Verdict.Ambiguous -> 2
        CanonicalIdentity.Verdict.None -> 3
    }

    /** Plan d'AutoFix pour un titre dont la source d'origine est cassée. */
    sealed interface AutoFixPlan {
        /** Le titre d'origine répond encore : rien à réparer. */
        data object NotBroken : AutoFixPlan

        /** Un remplaçant certain/fort et sain : migration proposable. */
        data class Ready(val replacement: Ranked) : AutoFixPlan

        /** Plusieurs remplaçants plausibles : l'utilisateur choisit. */
        data class NeedsChoice(val options: List<Ranked>) : AutoFixPlan

        /** Aucun remplaçant sur les autres sources existantes. */
        data object NoAlternative : AutoFixPlan
    }

    /**
     * Planifie l'AutoFix, borné : ne propose une migration automatique que
     * si la résolution canonique est unique **et** la source de remplacement
     * saine. Sinon choix utilisateur ou abandon explicite — jamais de
     * bascule silencieuse vers un homonyme.
     */
    fun planAutoFix(
        target: CanonicalIdentity.Fingerprint,
        originSourcePkg: String,
        originHealthy: Boolean,
        candidates: List<Candidate>,
    ): AutoFixPlan {
        if (originHealthy) return AutoFixPlan.NotBroken
        val ranked = rank(target, originSourcePkg, candidates)
        if (ranked.isEmpty()) return AutoFixPlan.NoAlternative
        val resolution = CanonicalIdentity.resolve(target, ranked) { it.candidate.fingerprint }
        return when (resolution) {
            is CanonicalIdentity.Resolution.Unique -> {
                val best = resolution.candidate
                if (best.candidate.sourceHealthy) {
                    AutoFixPlan.Ready(best)
                } else {
                    // Certain mais source en panne aussi : pas d'auto-migration.
                    AutoFixPlan.NeedsChoice(ranked)
                }
            }
            is CanonicalIdentity.Resolution.Ambiguous ->
                AutoFixPlan.NeedsChoice(resolution.candidates.map { it.first })
            CanonicalIdentity.Resolution.None -> AutoFixPlan.NoAlternative
        }
    }

    /**
     * Ce qu'une migration doit transporter ou signaler. Le plan est
     * explicite pour que l'écran bibliothèque ne perde rien en silence :
     * progression et catégories suivent, les téléchargements de l'ancienne
     * source sont signalés (ils ne sont pas transférables tels quels).
     */
    data class MigrationPlan(
        val fromSourcePkg: String,
        val toSourcePkg: String,
        val toItemId: String,
        val carryProgress: Boolean = true,
        val carryCategories: Boolean = true,
        val carryTracking: Boolean = true,
        /** Téléchargements existants à signaler avant bascule. */
        val downloadsToFlag: Int = 0,
    ) {
        val requiresWarning: Boolean get() = downloadsToFlag > 0
    }

    fun migrationPlan(
        originSourcePkg: String,
        replacement: Ranked,
        existingDownloads: Int,
    ): MigrationPlan = MigrationPlan(
        fromSourcePkg = originSourcePkg,
        toSourcePkg = replacement.candidate.sourcePkg,
        toItemId = replacement.candidate.itemId,
        downloadsToFlag = existingDownloads.coerceAtLeast(0),
    )
}
