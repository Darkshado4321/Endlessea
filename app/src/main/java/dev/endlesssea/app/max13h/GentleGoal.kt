package dev.endlesssea.app.max13h

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * §chantier H (inédit transverse) — Objectif doux adaptatif.
 *
 * Inspiré, au niveau de l'idée seulement, des objectifs d'écoute/lecture des
 * apps fermées et des scores de constance des apps d'habitudes open source,
 * mais conçu pour EndlessSea : aucun streak punitif, aucune culpabilisation,
 * aucun envoi. L'objectif proposé dérive de la semaine passée réelle de
 * l'utilisateur (données locales fournies par l'appelant) et l'utilisateur
 * choisit toujours « plus doux / pareil / un peu plus ». Opt-in : rien ne
 * s'affiche sans activation explicite dans l'écran Statistiques.
 */
enum class GentleGoalChoice(val labelFr: String, val factor: Double) {
    SOFTER("Plus doux", 0.7),
    SAME("Pareil", 1.0),
    MORE("Un peu plus", 1.25),
}

data class GentleGoalPlan(
    /** Épisodes visés cette semaine (≥ 1 si un objectif a du sens). */
    val targetEpisodes: Int,
    /** Épisodes déjà terminés cette semaine, fournis par l'appelant. */
    val doneThisWeek: Int,
    /** Part accomplie 0..100, plafonnée (dépasser n'est pas une faute). */
    val percent: Int,
    val messageFr: String,
    /** Vrai si l'historique est trop maigre pour proposer un objectif. */
    val insufficientData: Boolean,
)

object GentleGoal {

    /**
     * [finishedLastWeek] et [finishedThisWeek] viennent de l'historique
     * local du profil actif. Sans historique, on ne fabrique pas d'objectif :
     * on le dit. L'objectif n'est jamais inférieur à 1 ni supérieur à
     * [maxTarget] pour rester doux même après une très grosse semaine.
     */
    fun plan(
        finishedLastWeek: Int,
        finishedThisWeek: Int,
        choice: GentleGoalChoice = GentleGoalChoice.SAME,
        maxTarget: Int = 30,
    ): GentleGoalPlan {
        val done = max(0, finishedThisWeek)
        if (finishedLastWeek <= 0) {
            return GentleGoalPlan(
                targetEpisodes = 0,
                doneThisWeek = done,
                percent = 0,
                messageFr = "Pas encore assez d'historique pour proposer un objectif doux.",
                insufficientData = true,
            )
        }
        val target = (finishedLastWeek * choice.factor).roundToInt()
            .coerceIn(1, max(1, maxTarget))
        val percent = if (target == 0) 0 else (done * 100 / target).coerceIn(0, 100)
        val message = when {
            done >= target -> "Objectif atteint — la suite est du bonus, sans obligation."
            done == 0 -> "Objectif doux : $target épisode(s) cette semaine, à votre rythme."
            else -> "Plus que ${target - done} épisode(s) pour votre objectif doux."
        }
        return GentleGoalPlan(target, done, percent, message, insufficientData = false)
    }

    /**
     * Score de constance 0..100 par lissage exponentiel (idée transposée des
     * apps d'habitudes : un jour manqué fait baisser doucement, il ne remet
     * jamais à zéro). [activeByWeek] = jours actifs par semaine, de la plus
     * ancienne à la plus récente ; une semaine « pleine » vaut 4 jours actifs.
     */
    fun constancyScore(activeByWeek: List<Int>, fullWeekDays: Int = 4): Int {
        if (activeByWeek.isEmpty()) return 0
        val full = max(1, fullWeekDays).toDouble()
        var score = 0.0
        var weight = 0.0
        var decay = 1.0
        // Plus récent = poids le plus fort.
        for (days in activeByWeek.asReversed()) {
            val ratio = (max(0, days) / full).coerceIn(0.0, 1.0)
            score += ratio * decay
            weight += decay
            decay *= 0.82
        }
        if (weight == 0.0) return 0
        return (score / weight * 100.0).roundToInt().coerceIn(0, 100)
    }

    fun constancyLabelFr(score: Int): String = when {
        score >= 75 -> "Rythme très régulier"
        score >= 50 -> "Rythme régulier"
        score >= 25 -> "Rythme en dents de scie, c'est normal"
        score > 0 -> "Rythme occasionnel"
        else -> "Pas encore de rythme mesurable"
    }
}
