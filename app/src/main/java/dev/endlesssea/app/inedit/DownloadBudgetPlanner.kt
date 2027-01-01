package dev.endlesssea.app.inedit

/**
 * §chantier J (inédit EndlessSea) — Planificateur de téléchargements par
 * **budget** (stockage + réseau).
 *
 * L'existant (`downloads/AutoDownloadPlanner.kt`) décide *quoi* mettre en
 * file selon l'opt-in, le Wi-Fi et un plafond en nombre d'épisodes. Ici on
 * répond à « j'ai 2 Go libres et 500 Mo de forfait : qu'est-ce qui tient ? »
 * en sélectionnant sous deux budgets en octets, avec réserve d'espace libre
 * jamais entamée et raisons de report explicites. Une taille inconnue n'est
 * jamais devinée : elle est reportée ou estimée seulement si l'appelant
 * fournit une estimation marquée comme telle. Aucun téléchargement n'est
 * lancé par ce code : il produit un plan, l'appelant décide.
 */
data class BudgetDownloadCandidate(
    val id: String,
    val title: String,
    /** Taille connue en octets, ≤ 0 si inconnue. */
    val sizeBytes: Long,
    /** Estimation fournie par l'appelant (jamais inventée ici), null sinon. */
    val estimatedBytes: Long? = null,
    /** Priorité utilisateur (plus haut = préféré). */
    val priority: Int = 0,
    /** Déjà téléchargé : exclu du plan, sans consommer de budget. */
    val alreadyDownloaded: Boolean = false,
)

enum class BudgetDeferReason(val labelFr: String) {
    ALREADY_DOWNLOADED("Déjà téléchargé"),
    UNKNOWN_SIZE("Taille inconnue, non planifié"),
    STORAGE_BUDGET("Ne tient pas dans le budget de stockage"),
    NETWORK_BUDGET("Ne tient pas dans le budget réseau"),
    RESERVE_PROTECTED("Reporté pour garder votre réserve d'espace libre"),
}

data class BudgetDownloadPlan(
    val selected: List<BudgetDownloadCandidate>,
    val deferred: Map<String, BudgetDeferReason>,
    val plannedBytes: Long,
    /** Part du plan reposant sur des estimations (à afficher comme telle). */
    val estimatedBytes: Long,
    val storageBudgetBytes: Long,
    val networkBudgetBytes: Long?,
)

object DownloadBudgetPlanner {

    /**
     * @param freeBytes espace libre réel mesuré par l'appelant.
     * @param reserveBytes réserve à ne jamais entamer (défaut prudent 0 ici,
     *   l'appelant choisit ; l'UI proposera une valeur).
     * @param networkBudgetBytes plafond réseau de la session, null = illimité
     *   (ex. Wi-Fi non mesuré décidé par l'utilisateur).
     * @param allowEstimates autoriser les tailles estimées (marquées).
     */
    fun plan(
        candidates: List<BudgetDownloadCandidate>,
        freeBytes: Long,
        reserveBytes: Long = 0L,
        networkBudgetBytes: Long? = null,
        allowEstimates: Boolean = false,
    ): BudgetDownloadPlan {
        val storageBudget = (freeBytes - reserveBytes.coerceAtLeast(0L)).coerceAtLeast(0L)
        val deferred = LinkedHashMap<String, BudgetDeferReason>()
        val usable = ArrayList<Pair<BudgetDownloadCandidate, Long>>() // candidat -> taille retenue
        for (candidate in candidates) {
            when {
                candidate.alreadyDownloaded ->
                    deferred[candidate.id] = BudgetDeferReason.ALREADY_DOWNLOADED
                candidate.sizeBytes > 0L -> usable += candidate to candidate.sizeBytes
                allowEstimates && (candidate.estimatedBytes ?: 0L) > 0L ->
                    usable += candidate to candidate.estimatedBytes!!
                else -> deferred[candidate.id] = BudgetDeferReason.UNKNOWN_SIZE
            }
        }
        // Priorité d'abord, puis densité (petit d'abord) à priorité égale :
        // on remplit le budget sans affamer les choix explicites.
        val ordered = usable.sortedWith(
            compareByDescending<Pair<BudgetDownloadCandidate, Long>> { it.first.priority }
                .thenBy { it.second }
                .thenBy { it.first.id },
        )
        val selected = ArrayList<BudgetDownloadCandidate>()
        var planned = 0L
        var estimated = 0L
        for ((candidate, size) in ordered) {
            val overStorage = planned + size > storageBudget
            val overNetwork = networkBudgetBytes != null && planned + size > networkBudgetBytes
            when {
                overStorage && reserveBytes > 0L && planned + size <= freeBytes ->
                    deferred[candidate.id] = BudgetDeferReason.RESERVE_PROTECTED
                overStorage -> deferred[candidate.id] = BudgetDeferReason.STORAGE_BUDGET
                overNetwork -> deferred[candidate.id] = BudgetDeferReason.NETWORK_BUDGET
                else -> {
                    selected += candidate
                    planned += size
                    if (candidate.sizeBytes <= 0L) estimated += size
                }
            }
        }
        return BudgetDownloadPlan(
            selected = selected,
            deferred = deferred,
            plannedBytes = planned,
            estimatedBytes = estimated,
            storageBudgetBytes = storageBudget,
            networkBudgetBytes = networkBudgetBytes,
        )
    }
}
