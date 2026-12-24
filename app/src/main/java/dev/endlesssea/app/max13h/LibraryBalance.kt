package dev.endlesssea.app.max13h

/**
 * §chantier H (inédit transverse) — Équilibre de bibliothèque.
 *
 * Les apps fermées poussent à « continuer » sans jamais proposer de
 * laisser tomber proprement. Ici, à partir des seuls compteurs locaux
 * (commencés / terminés), on décrit l'équilibre et on propose trois
 * gestes également respectables : finir, mettre en pause, archiver.
 * Aucune suppression n'est effectuée par cette logique : elle conseille,
 * l'utilisateur décide ailleurs.
 */
enum class BalanceBand(val labelFr: String) {
    EMPTY("Bibliothèque encore vide"),
    FINISHER("Vous terminez presque tout ce que vous commencez"),
    BALANCED("Équilibre sain entre découvertes et fins"),
    EXPLORER("Mode explorateur : beaucoup de débuts, peu de fins"),
    OVERLOADED("Beaucoup de séries en cours à la fois"),
}

data class LibraryBalance(
    val started: Int,
    val finished: Int,
    /** Commencés non terminés (jamais négatif). */
    val inProgress: Int,
    val completionPercent: Int,
    val band: BalanceBand,
    val adviceFr: String,
)

object LibraryBalanceEngine {

    fun analyse(startedCount: Int, finishedCount: Int): LibraryBalance {
        val started = startedCount.coerceAtLeast(0)
        val finished = finishedCount.coerceIn(0, maxOf(started, finishedCount.coerceAtLeast(0)))
        val inProgress = (started - finished).coerceAtLeast(0)
        val percent = if (started == 0) 0 else (finished * 100 / started).coerceIn(0, 100)
        val band = when {
            started == 0 -> BalanceBand.EMPTY
            inProgress >= 25 -> BalanceBand.OVERLOADED
            percent >= 80 -> BalanceBand.FINISHER
            percent >= 45 -> BalanceBand.BALANCED
            else -> BalanceBand.EXPLORER
        }
        val advice = when (band) {
            BalanceBand.EMPTY ->
                "Commencez un titre : l'équilibre se mesurera ensuite, en local."
            BalanceBand.FINISHER ->
                "Peu de séries en souffrance. Vous pouvez explorer sans crainte d'encombrement."
            BalanceBand.BALANCED ->
                "$inProgress en cours, $finished terminé(s) : rien à corriger."
            BalanceBand.EXPLORER ->
                "$inProgress débuts en attente. En finir un, ou en archiver un sans culpabilité, " +
                    "rendra la reprise plus lisible."
            BalanceBand.OVERLOADED ->
                "$inProgress séries en cours : pensez à mettre en pause celles que vous ne " +
                    "reprendrez pas ce mois-ci plutôt qu'à les laisser peser sur « Reprendre »."
        }
        return LibraryBalance(started, finished, inProgress, percent, band, advice)
    }
}
