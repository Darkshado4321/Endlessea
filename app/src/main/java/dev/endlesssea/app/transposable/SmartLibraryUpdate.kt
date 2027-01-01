package dev.endlesssea.app.transposable

/**
 * §chantier-G — mise à jour « intelligente » de la bibliothèque (logique
 * pure, non branchée).
 *
 * Idées transposées : restrictions de mise à jour et prédiction de la
 * prochaine sortie (la référence, reprise aussi par la référence), aperçu « qui va
 * être vérifié » avant lancement, délais entre requêtes pour
 * ménager les sources, catégories incluses/exclues.
 * Implémentation originale, pensée pour des épisodes vidéo.
 *
 * Hook parent : un futur worker lit la bibliothèque, appelle
 * [SmartLibraryUpdate.plan], puis exécute les vérifications dans l'ordre
 * et aux instants relatifs indiqués (`delayBeforeMs`), via le moteur
 * d'extensions natif existant. L'écran d'aperçu affiche `toCheck` et
 * `skipped` (avec raisons) avant confirmation.
 */

/** Un titre candidat à la vérification de nouveaux épisodes. */
data class UpdateCandidate(
    val mediaId: String,
    val title: String,
    val sourceId: String,
    val categories: Set<String> = emptySet(),
    val status: String = "NONE",            // NONE/WISHLIST/WATCHING/COMPLETED/DROPPED
    val episodeCount: Int = 0,
    val unseenCount: Int = 0,
    val started: Boolean = false,
    /** Dates de sortie connues (epoch ms), croissantes ou non. */
    val episodeAirDatesMs: List<Long> = emptyList(),
    val lastCheckedAtMs: Long? = null,
    /** Intervalle forcé par l'utilisateur, en jours ; null = automatique. */
    val forcedIntervalDays: Int? = null,
    /** Ne vérifier qu'une fois (film, one-shot…) une fois des épisodes connus. */
    val fetchOnceOnly: Boolean = false,
)

enum class UpdateSkipReason {
    CATEGORY_NOT_INCLUDED,
    CATEGORY_EXCLUDED,
    COMPLETED,
    HAS_UNSEEN,
    NOT_STARTED,
    OUTSIDE_RELEASE_WINDOW,
    FETCH_ONCE_DONE,
    SOURCE_UNAVAILABLE,
}

data class UpdateRestrictions(
    val skipCompleted: Boolean = true,
    val skipWithUnseen: Boolean = false,
    val skipNotStarted: Boolean = false,
    val onlyInReleaseWindow: Boolean = true,
    val includedCategories: Set<String> = emptySet(),   // vide = toutes
    val excludedCategories: Set<String> = emptySet(),
)

data class PlannedCheck(
    val candidate: UpdateCandidate,
    /** Délai relatif avant de lancer cette vérification (pacing par source). */
    val delayBeforeMs: Long,
    val predictedNextReleaseMs: Long?,
    val estimatedIntervalDays: Int,
)

data class UpdatePlan(
    val toCheck: List<PlannedCheck>,
    val skipped: Map<String, UpdateSkipReason>,
    /** Vrai si la file est assez longue pour prévenir l'utilisateur. */
    val queueSizeWarning: Boolean,
) {
    val total: Int get() = toCheck.size + skipped.size
}

/**
 * Prédiction du rythme de sortie à partir des dates d'épisodes connues.
 * Approche originale et prudente : médiane des écarts récents, bornée,
 * avec détection d'hiatus (écart anormalement long ignoré) et de jour de
 * semaine dominant quand le rythme est hebdomadaire.
 */
object ReleaseScheduleEstimator {

    const val MAX_INTERVAL_DAYS = 28
    const val DEFAULT_INTERVAL_DAYS = 7
    private const val DAY_MS = 86_400_000L

    data class Estimate(
        val intervalDays: Int,
        val lastReleaseMs: Long?,
        val nextReleaseMs: Long?,
        val dominantWeekday: Int?,   // 1=lundi … 7=dimanche (UTC), si rythme hebdo
        val basedOnReleases: Int,
    )

    fun estimate(airDatesMs: List<Long>, nowMs: Long): Estimate {
        val dates = airDatesMs.filter { it > 0 }.distinct().sorted()
        if (dates.isEmpty()) {
            return Estimate(DEFAULT_INTERVAL_DAYS, null, null, null, 0)
        }
        val last = dates.last()
        if (dates.size < 3) {
            val interval = if (dates.size == 2) {
                ((dates[1] - dates[0]) / DAY_MS).toInt().coerceIn(1, MAX_INTERVAL_DAYS)
            } else DEFAULT_INTERVAL_DAYS
            return Estimate(interval, last, last + interval * DAY_MS, null, dates.size)
        }
        // Écarts récents (12 derniers), en jours, hiatus écartés.
        val gaps = dates.zipWithNext { a, b -> (b - a) / DAY_MS }
            .filter { it in 1..(MAX_INTERVAL_DAYS * 2L) }
            .takeLast(12)
        if (gaps.isEmpty()) {
            return Estimate(DEFAULT_INTERVAL_DAYS, last, last + DEFAULT_INTERVAL_DAYS * DAY_MS, null, dates.size)
        }
        val median = gaps.sorted()[gaps.size / 2]
        // Écarte les écarts > 2,5× la médiane (hiatus) puis recalcule.
        val trimmed = gaps.filter { it <= (median * 5 / 2).coerceAtLeast(2) }
        val interval = (trimmed.ifEmpty { gaps }.sorted().let { it[it.size / 2] })
            .toInt().coerceIn(1, MAX_INTERVAL_DAYS)

        val weekday = if (interval in 6..8) dominantWeekday(dates.takeLast(10)) else null
        var next = last + interval * DAY_MS
        if (weekday != null) {
            // Aligne sur le jour de semaine dominant, sans reculer.
            while (weekdayOf(next) != weekday) next += DAY_MS
        }
        // Si la prédiction est très dépassée, on ne prétend pas savoir :
        // prochaine vérification = maintenant (fenêtre ouverte).
        if (next < nowMs - interval * DAY_MS) next = nowMs
        return Estimate(interval, last, next, weekday, dates.size)
    }

    private fun weekdayOf(ms: Long): Int {
        // 1970-01-01 = jeudi. Jour epoch 0 → jeudi (4 en ISO).
        val day = Math.floorDiv(ms, DAY_MS)
        return ((day + 3) % 7).toInt().let { if (it < 0) it + 7 else it } + 1
    }

    private fun dominantWeekday(dates: List<Long>): Int? {
        val counts = dates.groupingBy { weekdayOf(it) }.eachCount()
        val (day, count) = counts.maxByOrNull { it.value } ?: return null
        return if (count * 5 >= dates.size * 3) day else null   // ≥ 60 %
    }
}

object SmartLibraryUpdate {

    const val QUEUE_WARNING_THRESHOLD = 100
    private const val DAY_MS = 86_400_000L

    /**
     * Construit le plan de vérification.
     *
     * @param unavailableSources sources désactivées/absentes/en pause santé :
     *        leurs titres sont écartés proprement, pas en erreur.
     * @param perSourceDelayMs délai minimal entre deux requêtes à la même
     *        source (ménager les sources, idée de référence).
     * @param graceDays tolérance autour de la date prédite (fenêtre).
     */
    fun plan(
        candidates: List<UpdateCandidate>,
        restrictions: UpdateRestrictions = UpdateRestrictions(),
        nowMs: Long,
        unavailableSources: Set<String> = emptySet(),
        perSourceDelayMs: Long = 1_500L,
        graceDays: Int = 1,
    ): UpdatePlan {
        val skipped = linkedMapOf<String, UpdateSkipReason>()
        val accepted = mutableListOf<Triple<UpdateCandidate, Long?, Int>>()

        for (c in candidates) {
            val estimate = ReleaseScheduleEstimator.estimate(c.episodeAirDatesMs, nowMs)
            val interval = (c.forcedIntervalDays ?: estimate.intervalDays)
                .coerceIn(1, ReleaseScheduleEstimator.MAX_INTERVAL_DAYS)
            val predicted = estimate.nextReleaseMs
                ?: c.lastCheckedAtMs?.plus(interval * DAY_MS)

            val reason = when {
                c.sourceId in unavailableSources -> UpdateSkipReason.SOURCE_UNAVAILABLE
                restrictions.includedCategories.isNotEmpty() &&
                    c.categories.intersect(restrictions.includedCategories).isEmpty() ->
                    UpdateSkipReason.CATEGORY_NOT_INCLUDED
                c.categories.intersect(restrictions.excludedCategories).isNotEmpty() ->
                    UpdateSkipReason.CATEGORY_EXCLUDED
                c.fetchOnceOnly && c.episodeCount > 0 -> UpdateSkipReason.FETCH_ONCE_DONE
                restrictions.skipCompleted && c.status == "COMPLETED" ->
                    UpdateSkipReason.COMPLETED
                restrictions.skipWithUnseen && c.unseenCount > 0 ->
                    UpdateSkipReason.HAS_UNSEEN
                restrictions.skipNotStarted && !c.started && c.episodeCount > 0 ->
                    UpdateSkipReason.NOT_STARTED
                restrictions.onlyInReleaseWindow && predicted != null &&
                    predicted > nowMs + graceDays * DAY_MS &&
                    c.lastCheckedAtMs != null &&
                    nowMs - c.lastCheckedAtMs < interval * DAY_MS ->
                    UpdateSkipReason.OUTSIDE_RELEASE_WINDOW
                else -> null
            }
            if (reason != null) skipped[c.mediaId] = reason
            else accepted += Triple(c, predicted, interval)
        }

        // Ordre : sorties prédites les plus anciennes d'abord, puis titre.
        val ordered = accepted.sortedWith(
            compareBy({ it.second ?: Long.MAX_VALUE }, { it.first.title.lowercase() }),
        )
        // Pacing : chaque source a sa propre horloge virtuelle.
        val sourceClock = mutableMapOf<String, Long>()
        val toCheck = ordered.map { (candidate, predicted, interval) ->
            val at = sourceClock[candidate.sourceId] ?: 0L
            sourceClock[candidate.sourceId] = at + perSourceDelayMs.coerceAtLeast(0L)
            PlannedCheck(candidate, at, predicted, interval)
        }
        return UpdatePlan(
            toCheck = toCheck,
            skipped = skipped,
            queueSizeWarning = toCheck.size > QUEUE_WARNING_THRESHOLD,
        )
    }

    /** Libellé français court d'une raison d'écart (aperçu la référence-like). */
    fun skipReasonLabel(reason: UpdateSkipReason): String = when (reason) {
        UpdateSkipReason.CATEGORY_NOT_INCLUDED -> "Catégorie non incluse"
        UpdateSkipReason.CATEGORY_EXCLUDED -> "Catégorie exclue"
        UpdateSkipReason.COMPLETED -> "Terminé"
        UpdateSkipReason.HAS_UNSEEN -> "Épisodes non vus en attente"
        UpdateSkipReason.NOT_STARTED -> "Pas encore commencé"
        UpdateSkipReason.OUTSIDE_RELEASE_WINDOW -> "Hors fenêtre de sortie prévue"
        UpdateSkipReason.FETCH_ONCE_DONE -> "Vérification unique déjà faite"
        UpdateSkipReason.SOURCE_UNAVAILABLE -> "Source indisponible"
    }
}
