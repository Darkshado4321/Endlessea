package dev.endlesssea.app.crossapp

/**
 * §chantier K — boîte de réception des nouveautés, triée comme un flux.
 * Vérifié dans la référence (section Inbox de l'accueil, action par flux
 * pour les nouveaux épisodes : boîte de réception / file / rien, dans
 * `FeedPreferences.NewEpisodesAction`), la référence (lu/non-lu, étoile,
 * filtres) et la référence (`markAllAsReadInFeed/Tag`, recherche + tout
 * marquer lu).
 *
 * Transposé : les nouveaux épisodes arrivent dans une boîte à trier —
 * regarder, mettre en file, télécharger, reporter, ignorer — au lieu
 * d'être noyés dans l'accueil. Tout est local et réversible.
 * Logique pure, non branchée.
 */

enum class InboxState { UNREAD, QUEUED, DOWNLOADING, SNOOZED, IGNORED, WATCHED }

data class InboxItem(
    val id: String,
    val titleId: String,
    val title: String,
    val episodeLabel: String? = null,
    val arrivedAtMs: Long,
    val state: InboxState = InboxState.UNREAD,
    val snoozedUntilMs: Long? = null,
    val pinned: Boolean = false,
)

enum class InboxGroup(val labelFr: String) {
    PINNED("Épinglés"), TODAY("Aujourd'hui"), THIS_WEEK("Cette semaine"),
    EARLIER("Plus tôt"), SNOOZED("Reportés"),
}

object InboxTriage {
    private const val DAY_MS = 86_400_000L

    /** Éléments visibles : les reportés réapparaissent à échéance. */
    fun visible(items: List<InboxItem>, nowMs: Long): List<InboxItem> =
        items.filter {
            it.state == InboxState.UNREAD || it.state == InboxState.QUEUED ||
                (it.state == InboxState.SNOOZED && (it.snoozedUntilMs ?: 0L) <= nowMs)
        }.map {
            if (it.state == InboxState.SNOOZED) {
                it.copy(state = InboxState.UNREAD, snoozedUntilMs = null)
            } else it
        }

    fun unreadCount(items: List<InboxItem>, nowMs: Long): Int =
        visible(items, nowMs).count { it.state == InboxState.UNREAD }

    /** Groupes datés, épinglés d'abord, récents d'abord dans chaque groupe. */
    fun grouped(items: List<InboxItem>, nowMs: Long): Map<InboxGroup, List<InboxItem>> {
        val vis = visible(items, nowMs)
        val out = linkedMapOf<InboxGroup, MutableList<InboxItem>>()
        for (item in vis.sortedByDescending { it.arrivedAtMs }) {
            val group = when {
                item.pinned -> InboxGroup.PINNED
                nowMs - item.arrivedAtMs < DAY_MS -> InboxGroup.TODAY
                nowMs - item.arrivedAtMs < 7 * DAY_MS -> InboxGroup.THIS_WEEK
                else -> InboxGroup.EARLIER
            }
            out.getOrPut(group) { mutableListOf() } += item
        }
        val snoozed = items.filter {
            it.state == InboxState.SNOOZED && (it.snoozedUntilMs ?: 0L) > nowMs
        }.sortedBy { it.snoozedUntilMs }
        if (snoozed.isNotEmpty()) out[InboxGroup.SNOOZED] = snoozed.toMutableList()
        return out
    }

    fun snooze(item: InboxItem, untilMs: Long): InboxItem =
        item.copy(state = InboxState.SNOOZED, snoozedUntilMs = untilMs)

    /** Durées de report proposées (demain, week-end, semaine prochaine). */
    fun snoozeOptionsFr(nowMs: Long): List<Pair<String, Long>> = listOf(
        "Demain" to nowMs + DAY_MS,
        "Dans 3 jours" to nowMs + 3 * DAY_MS,
        "La semaine prochaine" to nowMs + 7 * DAY_MS,
        "Dans un mois" to nowMs + 30 * DAY_MS,
    )

    /**
     * « Tout marquer comme vu/ignoré » borné au périmètre affiché
     * (idée de référence : par flux, par étiquette, par recherche) et
     * annulable : on retourne les ids touchés pour le journal d'undo.
     */
    fun markAll(
        items: List<InboxItem>,
        idsInScope: Set<String>,
        target: InboxState,
    ): Pair<List<InboxItem>, List<String>> {
        require(target == InboxState.IGNORED || target == InboxState.WATCHED)
        val touched = mutableListOf<String>()
        val next = items.map { item ->
            if (item.id in idsInScope && item.state == InboxState.UNREAD && !item.pinned) {
                touched += item.id
                item.copy(state = target)
            } else item
        }
        return next to touched
    }

    /** Restaure après annulation d'un markAll. */
    fun unmarkAll(items: List<InboxItem>, ids: Collection<String>): List<InboxItem> {
        val set = ids.toSet()
        return items.map {
            if (it.id in set) it.copy(state = InboxState.UNREAD) else it
        }
    }

    /** Badge d'onglet : plafonné pour rester lisible, vide si rien. */
    fun badgeLabel(count: Int): String = when {
        count <= 0 -> ""
        count > 99 -> "99+"
        else -> count.toString()
    }
}
