package dev.endlesssea.app.crossapp

/**
 * §chantier K — corbeille + annulation généralisée.
 * Vérifié dans la référence (`Config.useRecycleBin`,
 * `tempSkipRecycleBin`, `wasRecycleBinPinned`, corbeille épinglable et
 * affichable dans les dossiers) et la référence (corbeille du gestionnaire de
 * fichiers). L'annulation par snackbar est le pendant immédiat, très
 * répandu chez les références (actions réversibles).
 *
 * Transposé : téléchargements supprimés, retraits de bibliothèque/
 * historique/collections passent par une corbeille à rétention réglable,
 * restaurables ; toute action destructive récente est annulable via un
 * journal d'inverses. Préserve les données : rien n'est effacé avant
 * expiration ou purge explicite. Logique pure, non branchée.
 */

enum class TrashKind(val labelFr: String) {
    DOWNLOAD("Téléchargement"),
    LIBRARY_ENTRY("Entrée de bibliothèque"),
    HISTORY_ENTRY("Entrée d'historique"),
    COLLECTION("Collection"),
    LOCAL_FILE("Fichier local"),
}

data class TrashEntry(
    val id: String,
    val kind: TrashKind,
    val label: String,
    val sizeBytes: Long? = null,
    val trashedAtMs: Long,
    /** Référence opaque pour restaurer (chemin, id source…) — propre à l'appelant. */
    val restoreRef: String,
    val originLabel: String? = null,
)

data class TrashPolicy(
    val enabled: Boolean = true,
    /** Jours avant purge automatique ; 0 = jamais purger automatiquement. */
    val retentionDays: Int = 30,
    /** Plafond de taille ; au-delà, les plus anciens partent d'abord. 0 = illimité. */
    val maxBytes: Long = 0L,
) {
    init {
        require(retentionDays in 0..365)
        require(maxBytes >= 0)
    }
}

object TrashBin {
    private const val DAY_MS = 86_400_000L

    /** Ajoute (ou remplace si même id) ; corbeille désactivée = suppression directe signalée. */
    fun put(entries: List<TrashEntry>, entry: TrashEntry, policy: TrashPolicy): TrashPutResult {
        if (!policy.enabled) return TrashPutResult.DeleteImmediately(entry)
        val next = entries.filter { it.id != entry.id } + entry
        return TrashPutResult.Stored(next.sortedByDescending { it.trashedAtMs })
    }

    sealed interface TrashPutResult {
        data class Stored(val entries: List<TrashEntry>) : TrashPutResult
        /** L'appelant supprime vraiment, en le disant à l'utilisateur. */
        data class DeleteImmediately(val entry: TrashEntry) : TrashPutResult
    }

    fun restore(entries: List<TrashEntry>, id: String): Pair<List<TrashEntry>, TrashEntry?> {
        val entry = entries.firstOrNull { it.id == id }
        return entries.filter { it.id != id } to entry
    }

    fun daysLeft(entry: TrashEntry, policy: TrashPolicy, nowMs: Long): Int? {
        if (policy.retentionDays == 0) return null
        val ageDays = ((nowMs - entry.trashedAtMs) / DAY_MS).toInt()
        return (policy.retentionDays - ageDays).coerceAtLeast(0)
    }

    /**
     * Plan de purge : expirés d'abord, puis dépassement de taille par
     * ancienneté. Retourne ce qui resterait et ce qui doit être effacé
     * pour de bon — l'appelant exécute et peut journaliser.
     */
    fun purgePlan(
        entries: List<TrashEntry>,
        policy: TrashPolicy,
        nowMs: Long,
    ): Pair<List<TrashEntry>, List<TrashEntry>> {
        val expired = if (policy.retentionDays == 0) emptyList()
        else entries.filter { nowMs - it.trashedAtMs >= policy.retentionDays * DAY_MS }
        var kept = entries - expired.toSet()
        val overflow = mutableListOf<TrashEntry>()
        if (policy.maxBytes > 0) {
            var total = kept.sumOf { it.sizeBytes ?: 0L }
            for (entry in kept.sortedBy { it.trashedAtMs }) {
                if (total <= policy.maxBytes) break
                overflow += entry
                total -= entry.sizeBytes ?: 0L
            }
            kept = kept - overflow.toSet()
        }
        return kept to (expired + overflow)
    }

    fun totalBytes(entries: List<TrashEntry>): Long = entries.sumOf { it.sizeBytes ?: 0L }

    fun summaryFr(entries: List<TrashEntry>): String {
        if (entries.isEmpty()) return "Corbeille vide"
        val size = totalBytes(entries)
        val sizePart = if (size > 0) " · ${formatBytesFr(size)}" else ""
        return "${entries.size} élément(s)$sizePart"
    }
}

/**
 * Journal d'annulation : chaque action réversible s'enregistre avec son
 * inverse opaque (l'appelant sait l'exécuter). Fenêtre courte pour le
 * snackbar, mais le journal survit à la navigation dans la session.
 * Les actions identiques consécutives fusionnent (« 3 épisodes marqués
 * vus » = une seule annulation).
 */
data class UndoableAction(
    val id: String,
    val labelFr: String,
    /** Clé de fusion : même clé + fenêtre = une entrée. */
    val coalesceKey: String? = null,
    val atMs: Long,
    val expiresAtMs: Long,
    /** Charge utile opaque pour l'inverse (ids concernés, ancien état…). */
    val payload: String = "",
    val mergedCount: Int = 1,
) {
    fun displayLabelFr(): String =
        if (mergedCount > 1) "$labelFr ($mergedCount)" else labelFr
}

class UndoJournal(
    private val maxEntries: Int = 30,
    private val coalesceWindowMs: Long = 4_000L,
    private val defaultTtlMs: Long = 12_000L,
) {
    private val stack = mutableListOf<UndoableAction>()

    fun record(
        id: String,
        labelFr: String,
        nowMs: Long,
        coalesceKey: String? = null,
        payload: String = "",
        ttlMs: Long = defaultTtlMs,
    ): UndoableAction {
        val last = stack.lastOrNull()
        if (coalesceKey != null && last != null &&
            last.coalesceKey == coalesceKey &&
            nowMs - last.atMs <= coalesceWindowMs
        ) {
            val merged = last.copy(
                atMs = nowMs,
                expiresAtMs = nowMs + ttlMs,
                payload = listOf(last.payload, payload).filter { it.isNotEmpty() }
                    .joinToString("\n"),
                mergedCount = last.mergedCount + 1,
            )
            stack[stack.lastIndex] = merged
            return merged
        }
        val action = UndoableAction(
            id = id, labelFr = labelFr, coalesceKey = coalesceKey,
            atMs = nowMs, expiresAtMs = nowMs + ttlMs, payload = payload,
        )
        stack += action
        while (stack.size > maxEntries) stack.removeAt(0)
        return action
    }

    /** Action annulable la plus récente encore valide, sans la retirer. */
    fun peek(nowMs: Long): UndoableAction? {
        prune(nowMs)
        return stack.lastOrNull()
    }

    /** Retire et retourne l'action à inverser, ou null si expirée. */
    fun pop(nowMs: Long): UndoableAction? {
        prune(nowMs)
        return if (stack.isEmpty()) null else stack.removeAt(stack.lastIndex)
    }

    fun clear() = stack.clear()

    val size: Int get() = stack.size

    private fun prune(nowMs: Long) {
        stack.removeAll { it.expiresAtMs < nowMs }
    }
}
