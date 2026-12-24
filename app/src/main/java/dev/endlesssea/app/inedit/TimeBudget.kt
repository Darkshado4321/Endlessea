package dev.endlesssea.app.inedit

import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * §chantier J (inédit EndlessSea) — Budget temps de visionnage.
 *
 * « J'ai 40 minutes » : compose une séance qui tient **vraiment** dans le
 * créneau, à partir des durées restantes connues localement, en tenant
 * compte de la vitesse de lecture et des génériques que l'utilisateur saute
 * déjà (réglages existants, lus par l'appelant). Sélection exacte par
 * programmation dynamique bornée (minutes entières, candidats plafonnés),
 * jamais un dépassement silencieux : le reste et le premier élément qui ne
 * tient pas sont explicités. Aucun réseau, aucun contenu par défaut.
 */
data class TimeBudgetItem(
    val id: String,
    val title: String,
    /** Temps restant à regarder (ms) ; ≤ 0 = inconnu, écarté du plan. */
    val remainingMs: Long,
    /** Générique/récap sautables dans ce reste (ms), si l'appelant les connaît. */
    val skippableMs: Long = 0L,
    /** Priorité utilisateur (plus haut = préféré à durée égale). */
    val priority: Int = 0,
)

data class TimeBudgetPlan(
    val items: List<TimeBudgetItem>,
    /** Durée réelle estimée de la séance (ms), vitesse et sauts appliqués. */
    val plannedMs: Long,
    val budgetMs: Long,
    /** Temps libre restant dans le créneau (ms, ≥ 0). */
    val leftoverMs: Long,
    /** Premier candidat écarté faute de place, pour l'afficher honnêtement. */
    val firstOverflow: TimeBudgetItem?,
    /** Candidats écartés car durée inconnue (jamais devinée). */
    val unknownDuration: List<TimeBudgetItem>,
)

object TimeBudgetPlanner {

    private const val MAX_CANDIDATES = 60
    private const val MAX_BUDGET_MINUTES = 12 * 60

    /** Durée réelle d'un élément à la vitesse [speed] (1.0 = normale). */
    fun effectiveMs(item: TimeBudgetItem, speed: Float, skipEnabled: Boolean): Long {
        val base = item.remainingMs - if (skipEnabled) item.skippableMs.coerceIn(0L, item.remainingMs) else 0L
        val safeSpeed = speed.coerceIn(0.5f, 3f)
        return (base / safeSpeed).roundToLong().coerceAtLeast(0L)
    }

    /**
     * Plan optimal (valeur = priorité, puis nombre d'éléments, puis remplissage)
     * sous [budgetMinutes], avec [bufferMinutes] de marge gardée libre
     * (pause, imprévu). Les durées sont arrondies **au supérieur** à la
     * minute pour ne jamais promettre un créneau dépassé.
     */
    fun plan(
        candidates: List<TimeBudgetItem>,
        budgetMinutes: Int,
        speed: Float = 1f,
        skipEnabled: Boolean = false,
        bufferMinutes: Int = 0,
    ): TimeBudgetPlan {
        val budget = budgetMinutes.coerceIn(0, MAX_BUDGET_MINUTES)
        val usable = (budget - bufferMinutes.coerceAtLeast(0)).coerceAtLeast(0)
        val unknown = candidates.filter { it.remainingMs <= 0L }
        val known = candidates.filter { it.remainingMs > 0L }.take(MAX_CANDIDATES)
        if (usable == 0 || known.isEmpty()) {
            return TimeBudgetPlan(emptyList(), 0L, budget * 60_000L, budget * 60_000L, known.firstOrNull(), unknown)
        }
        val costs = known.map { ceil(effectiveMs(it, speed, skipEnabled) / 60_000.0).toInt().coerceAtLeast(1) }
        // DP : valeur = priorité*1000 + 10 par élément ; on garde le choix.
        val n = known.size
        val dp = Array(n + 1) { IntArray(usable + 1) }
        for (i in 1..n) {
            val value = known[i - 1].priority.coerceIn(-100, 100) * 1000 + 10
            for (cap in 0..usable) {
                dp[i][cap] = dp[i - 1][cap]
                val cost = costs[i - 1]
                if (cost <= cap) {
                    val with = dp[i - 1][cap - cost] + value
                    if (with > dp[i][cap]) dp[i][cap] = with
                }
            }
        }
        // Reconstruction : à valeur égale on préfère le remplissage maximal.
        var bestCap = 0
        for (cap in 0..usable) if (dp[n][cap] >= dp[n][bestCap]) bestCap = cap
        val chosen = ArrayList<TimeBudgetItem>()
        var cap = bestCap
        for (i in n downTo 1) {
            if (dp[i][cap] != dp[i - 1][cap]) {
                chosen += known[i - 1]
                cap -= costs[i - 1]
            }
        }
        chosen.reverse()
        val planned = chosen.sumOf { effectiveMs(it, speed, skipEnabled) }
        val chosenIds = chosen.mapTo(HashSet()) { it.id }
        return TimeBudgetPlan(
            items = chosen,
            plannedMs = planned,
            budgetMs = budget * 60_000L,
            leftoverMs = (budget * 60_000L - planned).coerceAtLeast(0L),
            firstOverflow = known.firstOrNull { it.id !in chosenIds },
            unknownDuration = unknown,
        )
    }
}
