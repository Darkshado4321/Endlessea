package dev.endlesssea.app.crossapp

import dev.endlesssea.core.util.Formats

/**
 * §chantier K — sélection multiple façon galerie/gestionnaire de fichiers.
 * Vérifié dans la référence (`FileListViewModel.selectedFiles`,
 * `SelectionLiveData`) et la référence (sélection d'albums/médias,
 * actions groupées) ; références font de même (voir rapport).
 *
 * Transposé : bibliothèque, téléchargements, historique, fichiers locaux.
 * Appui long pour entrer en sélection, tap pour cocher, sélection par
 * plage (ancre → cible), inverser, tout sélectionner (filtré), résumé
 * (nombre + taille), plan d'action groupée avec éligibilité par élément
 * et rapport d'échecs partiels — jamais un échec silencieux global.
 * Logique pure, non branchée.
 */

data class SelectableItem(
    val id: String,
    val sizeBytes: Long? = null,
    val downloaded: Boolean = false,
    val watched: Boolean = false,
)

data class SelectionState(
    val selectedIds: Set<String> = emptySet(),
    /** Ancre pour la sélection par plage (dernier tap simple). */
    val anchorId: String? = null,
    val active: Boolean = false,
) {
    val count: Int get() = selectedIds.size
    fun isSelected(id: String): Boolean = id in selectedIds

    /** Appui long : entre en sélection avec cet élément coché. */
    fun startWith(id: String): SelectionState =
        SelectionState(selectedIds = setOf(id), anchorId = id, active = true)

    fun toggle(id: String): SelectionState {
        if (!active) return startWith(id)
        val next = if (id in selectedIds) selectedIds - id else selectedIds + id
        return copy(selectedIds = next, anchorId = id, active = next.isNotEmpty())
    }

    /**
     * Sélection par plage dans l'ordre affiché [orderedIds]: de l'ancre
     * à [targetId] inclus. Sans ancre valide, équivaut à cocher la cible.
     */
    fun selectRange(orderedIds: List<String>, targetId: String): SelectionState {
        val anchor = anchorId
        val a = if (anchor == null) -1 else orderedIds.indexOf(anchor)
        val b = orderedIds.indexOf(targetId)
        if (a < 0 || b < 0) return toggle(targetId)
        val range = orderedIds.subList(minOf(a, b), maxOf(a, b) + 1).toSet()
        return copy(selectedIds = selectedIds + range, active = true)
    }

    fun selectAll(orderedIds: List<String>): SelectionState =
        copy(selectedIds = orderedIds.toSet(), active = orderedIds.isNotEmpty())

    fun invert(orderedIds: List<String>): SelectionState {
        val next = orderedIds.filter { it !in selectedIds }.toSet()
        return copy(selectedIds = next, active = next.isNotEmpty())
    }

    fun clear(): SelectionState = SelectionState()

    /** Après un changement de filtre, on ne garde que le visible coché. */
    fun pruneToVisible(visibleIds: Collection<String>): SelectionState {
        val next = selectedIds.intersect(visibleIds.toSet())
        return copy(selectedIds = next, active = active && next.isNotEmpty())
    }

    fun summary(items: List<SelectableItem>): SelectionSummary {
        val chosen = items.filter { it.id in selectedIds }
        val knownSizes = chosen.mapNotNull { it.sizeBytes }
        return SelectionSummary(
            count = chosen.size,
            totalBytes = if (knownSizes.size == chosen.size) knownSizes.sum() else null,
            knownBytes = knownSizes.sum(),
            downloadedCount = chosen.count { it.downloaded },
            watchedCount = chosen.count { it.watched },
        )
    }
}

data class SelectionSummary(
    val count: Int,
    /** Null si une taille est inconnue : on dit « au moins X » plutôt qu'un faux total. */
    val totalBytes: Long?,
    val knownBytes: Long,
    val downloadedCount: Int,
    val watchedCount: Int,
) {
    fun labelFr(): String {
        if (count == 0) return "Aucun élément sélectionné"
        val size = when {
            totalBytes != null && totalBytes > 0 -> " · ${formatBytesFr(totalBytes)}"
            knownBytes > 0 -> " · au moins ${formatBytesFr(knownBytes)}"
            else -> ""
        }
        return "$count sélectionné${if (count > 1) "s" else ""}$size"
    }
}

fun formatBytesFr(bytes: Long): String {
    if (bytes < 1024) return "$bytes o"
    val units = listOf("Kio", "Mio", "Gio", "Tio")
    var value = bytes.toDouble()
    var unit = "o"
    for (u in units) {
        value /= 1024.0
        unit = u
        if (value < 1024.0) break
    }
    return if (value >= 100) "${value.toInt()} $unit"
    else Formats.decimal1(value, " " + unit)
}

/** Actions groupées proposées selon le contexte (barre de sélection). */
enum class BulkAction(val labelFr: String, val destructive: Boolean = false) {
    ADD_TO_QUEUE("Ajouter à la file"),
    DOWNLOAD("Télécharger"),
    MARK_WATCHED("Marquer vu"),
    MARK_UNWATCHED("Marquer non vu"),
    ADD_TO_COLLECTION("Ajouter à une collection"),
    DELETE_DOWNLOADS("Supprimer les téléchargements", destructive = true),
    REMOVE_FROM_LIBRARY("Retirer de la bibliothèque", destructive = true),
}

data class BulkPlan(
    val action: BulkAction,
    val eligibleIds: List<String>,
    /** Éléments écartés avec raison lisible, affichés avant confirmation. */
    val skipped: List<Pair<String, String>>,
) {
    val needsConfirmation: Boolean get() = action.destructive && eligibleIds.isNotEmpty()
    fun confirmLabelFr(): String =
        "${action.labelFr} (${eligibleIds.size})" +
            if (skipped.isNotEmpty()) " — ${skipped.size} ignoré(s)" else ""
}

object BulkPlanner {
    fun plan(
        action: BulkAction,
        items: List<SelectableItem>,
        selectedIds: Set<String>,
    ): BulkPlan {
        val chosen = items.filter { it.id in selectedIds }
        val eligible = mutableListOf<String>()
        val skipped = mutableListOf<Pair<String, String>>()
        for (item in chosen) {
            val reason: String? = when (action) {
                BulkAction.DOWNLOAD -> if (item.downloaded) "déjà téléchargé" else null
                BulkAction.DELETE_DOWNLOADS -> if (!item.downloaded) "pas téléchargé" else null
                BulkAction.MARK_WATCHED -> if (item.watched) "déjà vu" else null
                BulkAction.MARK_UNWATCHED -> if (!item.watched) "pas encore vu" else null
                else -> null
            }
            if (reason == null) eligible += item.id else skipped += item.id to reason
        }
        return BulkPlan(action, eligible, skipped)
    }

    /** Rapport après exécution : réussites et échecs nommés, pas un toast vague. */
    fun reportFr(action: BulkAction, succeeded: Int, failures: List<Pair<String, String>>): String {
        val base = "${action.labelFr} : $succeeded réussi(s)"
        if (failures.isEmpty()) return base
        val detail = failures.take(3).joinToString(", ") { "${it.first} (${it.second})" }
        val more = if (failures.size > 3) "…" else ""
        return "$base, ${failures.size} échec(s) : $detail$more"
    }
}
