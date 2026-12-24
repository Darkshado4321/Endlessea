package dev.endlesssea.app.ui.downloads

/**
 * §balayage-I : borne le recalcul du résumé de stockage.
 *
 * Avant, chaque tick de progression relançait une inspection complète
 * (volumes, SAF, StatFs) sur IO, sans annuler la précédente : des dizaines
 * de calculs concurrents pour un affichage qui change lentement.
 * Règle pure : recalculer si la signature utile a changé (terminés/octets)
 * ou si le dernier calcul date de plus de [MIN_INTERVAL_MS].
 */
internal object StorageSummaryThrottle {
    const val MIN_INTERVAL_MS = 5_000L

    /** Signature des entrées qui changent réellement le résumé affiché. */
    fun signature(rows: List<DownloadRowUi>): Long {
        var hash = rows.size.toLong()
        for (row in rows) {
            hash = hash * 31 + row.status.hashCode()
            hash = hash * 31 + (row.totalBytes / 1_048_576L)
        }
        return hash
    }

    fun shouldRefresh(
        lastSignature: Long?,
        lastAtMs: Long,
        signature: Long,
        nowMs: Long,
        force: Boolean = false,
    ): Boolean = force || lastSignature == null ||
        signature != lastSignature || nowMs - lastAtMs >= MIN_INTERVAL_MS
}
