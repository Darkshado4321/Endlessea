package dev.endlesssea.app.max13h

/**
 * §chantier H (inédit transverse) — Rythme personnel par saison.
 *
 * Le bilan annuel existant montre des barres par mois ; cette logique les
 * lit comme un rythme personnel (saisons de visionnage) et l'explique en
 * une phrase, sans jugement et sans comparaison à d'autres utilisateurs
 * (zéro télémétrie : seules les données locales fournies sont lues).
 */
data class SeasonalRhythm(
    /** Totaux par saison météorologique : hiver, printemps, été, automne. */
    val bySeason: List<Int>,
    val peakSeasonFr: String?,
    val quietSeasonFr: String?,
    val total: Int,
    val explanationFr: String,
)

object SeasonalRhythmEngine {

    private val seasonNames = listOf("Hiver", "Printemps", "Été", "Automne")

    /** [finishedByMonth]: 12 valeurs, janvier → décembre (format YearReview). */
    fun analyse(finishedByMonth: List<Int>): SeasonalRhythm {
        val months = (0 until 12).map { finishedByMonth.getOrElse(it) { 0 }.coerceAtLeast(0) }
        // Hiver = déc.+janv.+févr., printemps = mars-mai, été = juin-août,
        // automne = sept.-nov.
        val bySeason = listOf(
            months[11] + months[0] + months[1],
            months[2] + months[3] + months[4],
            months[5] + months[6] + months[7],
            months[8] + months[9] + months[10],
        )
        val total = bySeason.sum()
        if (total == 0) {
            return SeasonalRhythm(
                bySeason = bySeason,
                peakSeasonFr = null,
                quietSeasonFr = null,
                total = 0,
                explanationFr = "Aucun épisode terminé cette année : pas de rythme à décrire.",
            )
        }
        val peakIndex = bySeason.indices.maxByOrNull { bySeason[it] } ?: 0
        val quietIndex = bySeason.indices.minByOrNull { bySeason[it] } ?: 0
        val peakShare = bySeason[peakIndex] * 100 / total
        val explanation = when {
            peakShare >= 55 ->
                "Votre saison de visionnage, c'est ${seasonNames[peakIndex].lowercase()} " +
                    "($peakShare % de l'année). Le reste du temps, vous levez le pied — " +
                    "c'est un rythme, pas un retard."
            bySeason.max() - bySeason.min() <= maxOf(1, total / 10) ->
                "Rythme étonnamment égal toute l'année, sans saison dominante."
            else ->
                "Pic en ${seasonNames[peakIndex].lowercase()} ($peakShare % de l'année), " +
                    "creux en ${seasonNames[quietIndex].lowercase()}."
        }
        return SeasonalRhythm(
            bySeason = bySeason,
            peakSeasonFr = seasonNames[peakIndex],
            quietSeasonFr = seasonNames[quietIndex],
            total = total,
            explanationFr = explanation,
        )
    }
}
