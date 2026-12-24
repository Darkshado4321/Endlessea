package dev.endlesssea.app.downloads

/**
 * §es-113/114 (tranche 4) — règles pures de l'automatique.
 *
 * Les réglages « pré-télécharger les N suivants » et « supprimer après
 * visionnage » étaient des fantômes depuis l'origine (stockés, jamais
 * lus, UI retirée en tranche 1). Ils sont branchés ici, avec des
 * garde-fous explicites :
 *
 * - **opt-in** par série ou par catégorie de bibliothèque, exclusions
 *   prioritaires, rien n'est actif par défaut ;
 * - **Wi-Fi par défaut**: hors Wi-Fi non mesuré, aucune mise en file ;
 * - **plafond explicite** par passe, jamais dépassé, download-ahead N
 *   borne la fenêtre devant le premier épisode non vu ;
 * - suppression seulement après **seuil vu + délai**, puis fenêtre
 *   d'annulation persistée avant l'effacement réel.
 *
 * Aucune source nouvelle : les candidats sont des épisodes déjà connus
 * (table Room alimentée par les fiches/bibliothèque) et la résolution
 * de lien réutilise exactement le chemin du téléchargement manuel.
 */

data class AutoCandidate(
    val episodeId: String,
    val mediaId: String,
    /** Catégorie de bibliothèque du titre (profil courant), si en bibliothèque. */
    val category: String? = null,
    val season: Int? = null,
    val number: Float = 0f,
    val alreadyDownloaded: Boolean = false,
    val alreadyQueued: Boolean = false,
    val watched: Boolean = false,
)

data class AutoDownloadRules(
    val optInSeries: Set<String> = emptySet(),
    val optInCategories: Set<String> = emptySet(),
    val excludedSeries: Set<String> = emptySet(),
    val wifiOnly: Boolean = true,
    val onUnmeteredWifi: Boolean = false,
    /** Plafond explicite d'épisodes mis en file par passe. */
    val cap: Int = 3,
    /** Download-ahead : fenêtre devant le premier non-vu (0 = seulement le plafond). */
    val aheadCount: Int = 0,
)

enum class AutoSkipReason {
    NOT_OPTED_IN, EXCLUDED, ALREADY_DOWNLOADED, ALREADY_QUEUED,
    WATCHED, WIFI_REQUIRED, BEYOND_AHEAD_WINDOW, CAP_REACHED,
}

data class AutoPlan(
    val toEnqueue: List<AutoCandidate> = emptyList(),
    val skipped: Map<String, AutoSkipReason> = emptyMap(),
)

object AutoDownloadPlanner {

    /**
     * Choisit les épisodes à mettre en file, série par série dans
     * l'ordre saison/numéro. La fenêtre download-ahead s'applique par
     * série : à partir du premier épisode non vu et non téléchargé,
     * au plus [AutoDownloadRules.aheadCount] épisodes (si > 0) ; le
     * plafond global borne ensuite le total de la passe.
     */
    fun plan(candidates: List<AutoCandidate>, rules: AutoDownloadRules): AutoPlan {
        val skipped = LinkedHashMap<String, AutoSkipReason>()
        if (rules.wifiOnly && !rules.onUnmeteredWifi) {
            candidates.forEach { skipped[it.episodeId] = AutoSkipReason.WIFI_REQUIRED }
            return AutoPlan(emptyList(), skipped)
        }
        val cap = rules.cap.coerceAtLeast(0)
        val bySeries = candidates.groupBy { it.mediaId }
        // Éligibles par série (fenêtre download-ahead appliquée), puis
        // entrelacement round-robin : avant, la première série pouvait
        // consommer tout le plafond à chaque passe et affamer les autres.
        val eligibleBySeries = mutableListOf<ArrayDeque<AutoCandidate>>()
        for ((_, seriesCandidates) in bySeries) {
            val ordered = seriesCandidates.sortedWith(
                compareBy({ it.season ?: 0 }, { it.number }, { it.episodeId }),
            )
            var aheadLeft = if (rules.aheadCount > 0) rules.aheadCount else Int.MAX_VALUE
            val eligible = ArrayDeque<AutoCandidate>()
            for (candidate in ordered) {
                val reason = when {
                    candidate.mediaId in rules.excludedSeries -> AutoSkipReason.EXCLUDED
                    candidate.mediaId !in rules.optInSeries &&
                        (candidate.category == null ||
                            candidate.category !in rules.optInCategories) ->
                        AutoSkipReason.NOT_OPTED_IN
                    candidate.alreadyDownloaded -> AutoSkipReason.ALREADY_DOWNLOADED
                    candidate.alreadyQueued -> AutoSkipReason.ALREADY_QUEUED
                    candidate.watched -> AutoSkipReason.WATCHED
                    aheadLeft <= 0 -> AutoSkipReason.BEYOND_AHEAD_WINDOW
                    else -> null
                }
                if (reason != null) {
                    skipped[candidate.episodeId] = reason
                } else {
                    eligible += candidate
                    aheadLeft--
                }
            }
            if (eligible.isNotEmpty()) eligibleBySeries += eligible
        }
        val picked = ArrayList<AutoCandidate>()
        var progressed = true
        while (picked.size < cap && progressed) {
            progressed = false
            for (queue in eligibleBySeries) {
                if (picked.size >= cap) break
                val next = queue.removeFirstOrNull() ?: continue
                picked += next
                progressed = true
            }
        }
        eligibleBySeries.forEach { queue ->
            queue.forEach { skipped[it.episodeId] = AutoSkipReason.CAP_REACHED }
        }
        return AutoPlan(picked, skipped)
    }
}

/** Un fichier terminé candidat à la suppression automatique. */
data class WatchedDownload(
    val taskId: String,
    val episodeId: String?,
    /** Fraction vue 0..1 (position/durée), ou 1 si marqué vu. */
    val watchedFraction: Float,
    /** Dernière mise à jour de l'historique de visionnage (epoch ms). */
    val watchedAtEpochMs: Long,
    val completed: Boolean = true,
    /** Épinglé par l'utilisateur : jamais supprimé automatiquement. */
    val pinned: Boolean = false,
)

data class AutoDeleteRules(
    val enabled: Boolean = false,
    val thresholdPct: Int = 90,
    val delayHours: Int = 24,
    /** Fenêtre d'annulation après programmation (heures). */
    val graceHours: Int = 1,
    val cancelledTaskIds: Set<String> = emptySet(),
)

data class AutoDeletePlan(
    /** À programmer : taskId -> échéance d'effacement (epoch ms). */
    val schedule: Map<String, Long> = emptyMap(),
    /** Échéance passée et non annulées : à effacer maintenant. */
    val deleteNow: List<String> = emptyList(),
    /** Programmations à oublier (annulées ou devenues inéligibles). */
    val forget: List<String> = emptyList(),
)

object AutoDeletePlanner {

    /**
     * Deux phases, jamais d'effacement surprise : un épisode vu au-delà
     * du seuil et dont le délai est écoulé est d'abord **programmé**
     * (échéance = maintenant + fenêtre d'annulation, persistée par
     * l'appelant) ; il n'est effacé qu'à une passe ultérieure, échéance
     * passée, sauf annulation explicite de l'utilisateur.
     */
    fun plan(
        downloads: List<WatchedDownload>,
        rules: AutoDeleteRules,
        scheduled: Map<String, Long>,
        nowEpochMs: Long,
    ): AutoDeletePlan {
        if (!rules.enabled) {
            // Désactiver la fonction oublie les programmations en cours.
            return AutoDeletePlan(forget = scheduled.keys.toList())
        }
        val threshold = rules.thresholdPct.coerceIn(1, 100) / 100f
        val delayMs = rules.delayHours.coerceAtLeast(0) * 3_600_000L
        val graceMs = rules.graceHours.coerceAtLeast(0) * 3_600_000L
        val eligible = downloads.filter { download ->
            download.completed && !download.pinned &&
                download.taskId !in rules.cancelledTaskIds &&
                download.watchedFraction >= threshold &&
                nowEpochMs >= download.watchedAtEpochMs + delayMs
        }.map { it.taskId }.toSet()

        val deleteNow = scheduled.entries
            .filter { (taskId, deadline) -> taskId in eligible && nowEpochMs >= deadline }
            .map { it.key }
        val forget = scheduled.keys.filter { it !in eligible }
        val schedule = eligible
            .filter { it !in scheduled }
            .associateWith { nowEpochMs + graceMs }
        return AutoDeletePlan(schedule = schedule, deleteNow = deleteNow, forget = forget)
    }

    /** Fraction vue depuis l'historique : marqué vu = 1, sinon position/durée bornée. */
    fun watchedFraction(watched: Boolean, positionMs: Long, durationMs: Long): Float = when {
        watched -> 1f
        durationMs > 0L -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
}
