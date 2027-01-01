package dev.endlesssea.app.max13d

import java.text.Normalizer

/**
 * §max13d — téléchargements / hors-ligne, logique pure (aucun Android,
 * aucun réseau, aucune télémétrie). Idées étudiées dans le code source
 * d'références (garder-N après visionnage, protection des favoris,
 * journal), la référence (file réordonnable, reprise), la référence (cache
 * d'épisodes borné, journal de téléchargements) et, en idées publiques
 * seulement, références (smart downloads, expiration,
 * téléchargement par budget). Aucun code copié : réécriture originale.
 *
 * Règle d'or : ces planificateurs ne suppriment jamais rien eux-mêmes.
 * Ils produisent des *propositions*; l'utilisateur confirme dans l'UI,
 * et les éléments épinglés (protégés) ne sont jamais proposés.
 */

/** Vue minimale d'une tâche, détachée de Room et de l'UI. */
data class DlItem(
    val id: String,
    val title: String,
    val seriesKey: String,
    val seriesTitle: String,
    val status: String,
    val totalBytes: Long,
    val fraction: Float,
    val createdAt: Long,
    val targetUri: String,
    val episodeId: String?,
    val quality: String,
    val hasLocalSubtitles: Boolean,
    val hasSha256: Boolean,
    val error: String?,
    /** Fraction vue 0..1 si connue (quota/garder-N s'en servent). */
    val watchedFraction: Float = 0f,
    /** Dernière mise à jour (achèvement), pour la péremption. */
    val updatedAt: Long = createdAt,
    /** Existence réelle du fichier si vérifiée, null = non vérifiée. */
    val fileExists: Boolean? = null,
) {
    val completed: Boolean get() = status == "COMPLETED"
    val pending: Boolean
        get() = status in setOf("QUEUED", "PROBING", "DOWNLOADING", "PAUSED", "VERIFYING", "MERGING")
    val failed: Boolean get() = status == "FAILED"

    /** Octets restants estimés ; taille inconnue -> estimation par qualité. */
    val remainingBytes: Long
        get() = when {
            completed -> 0L
            totalBytes > 0 -> {
                val safeFraction = if (fraction.isFinite()) {
                    fraction.coerceIn(0f, 1f)
                } else {
                    0f
                }
                (totalBytes * (1f - safeFraction)).toLong()
            }
            else -> estimateBytesForQuality(quality)
        }
}

/** Estimation prudente d'un épisode quand la source n'annonce pas sa taille. */
fun estimateBytesForQuality(quality: String): Long {
    val q = quality.lowercase()
    return when {
        "2160" in q || "4k" in q -> 2_500_000_000L
        "1440" in q -> 1_400_000_000L
        "1080" in q -> 900_000_000L
        "720" in q -> 500_000_000L
        "480" in q -> 280_000_000L
        "360" in q -> 180_000_000L
        else -> 600_000_000L
    }
}

enum class AuditIssue {
    MISSING_URI, PARTIAL_FILE, NO_LOCAL_SUBTITLES, NO_SHA256,
    STALE_COMPLETED, DUPLICATE, FAILED_PRESENT, PENDING_PRESENT,
    STORAGE_TIGHT, UNKNOWN_SIZE_PENDING,
}

data class OfflineAudit(
    val readyCount: Int,
    val readyBytes: Long,
    val pendingCount: Int,
    val pendingRemainingBytes: Long,
    val failedCount: Int,
    /** 0..100 : part des éléments terminés réellement lisibles hors ligne. */
    val readinessScore: Int,
    val issues: Map<AuditIssue, Int>,
    val staleIds: List<String>,
    val duplicateIds: List<String>,
) {
    val verdict: String
        get() = when {
            readyCount == 0 && pendingCount == 0 -> "empty"
            readinessScore >= 90 && failedCount == 0 -> "ready"
            readinessScore >= 60 -> "mostly"
            else -> "attention"
        }
}

object OfflineAuditEngine {

    /**
     * Audit « prêt hors-ligne ? » : un fichier terminé n'est prêt que
     * s'il a une URI locale non partielle. Sous-titres locaux et
     * empreinte SHA-256 absents sont signalés sans bloquer la lecture.
     */
    fun audit(
        items: List<DlItem>,
        nowMs: Long,
        staleAfterDays: Int,
        freeBytes: Long,
    ): OfflineAudit {
        val issues = mutableMapOf<AuditIssue, Int>()
        fun bump(issue: AuditIssue) { issues[issue] = (issues[issue] ?: 0) + 1 }

        val completed = items.filter { it.completed }
        var ready = 0
        val stale = mutableListOf<String>()
        val staleThreshold = if (staleAfterDays > 0) {
            nowMs - staleAfterDays.toLong() * 86_400_000L
        } else {
            Long.MIN_VALUE
        }
        for (item in completed) {
            val uri = item.targetUri.trim()
            val partial = uri.endsWith(".part", ignoreCase = true)
            val local = uri.startsWith("content://") || uri.startsWith("file://")
            when {
                uri.isBlank() || !local -> bump(AuditIssue.MISSING_URI)
                partial -> bump(AuditIssue.PARTIAL_FILE)
                item.fileExists == false -> bump(AuditIssue.MISSING_URI)
                else -> ready++
            }
            if (!item.hasLocalSubtitles) bump(AuditIssue.NO_LOCAL_SUBTITLES)
            if (!item.hasSha256) bump(AuditIssue.NO_SHA256)
            if (staleAfterDays > 0 && item.updatedAt in 1 until staleThreshold) {
                bump(AuditIssue.STALE_COMPLETED)
                stale += item.id
            }
        }
        val duplicates = DuplicatePlanner.propose(items, protectedIds = emptySet()).ids
        if (duplicates.isNotEmpty()) issues[AuditIssue.DUPLICATE] = duplicates.size

        // Seules les tâches en file sont réordonnables ; une pause
        // utilisateur/programmée n'est pas déplacée par le pack.
        val pending = items.filter { it.status == "QUEUED" }
        if (pending.isNotEmpty()) issues[AuditIssue.PENDING_PRESENT] = pending.size
        if (pending.any { it.totalBytes <= 0 }) {
            issues[AuditIssue.UNKNOWN_SIZE_PENDING] = pending.count { it.totalBytes <= 0 }
        }
        val failed = items.count { it.failed }
        if (failed > 0) issues[AuditIssue.FAILED_PRESENT] = failed

        val remaining = pending.sumOf { it.remainingBytes }
        if (freeBytes in 1 until remaining) bump(AuditIssue.STORAGE_TIGHT)

        val score = if (completed.isEmpty()) {
            if (pending.isEmpty() && failed == 0) 100 else 0
        } else {
            (ready * 100 / completed.size).coerceIn(0, 100)
        }
        return OfflineAudit(
            readyCount = ready,
            readyBytes = completed.filter {
                (it.targetUri.startsWith("content://") ||
                    it.targetUri.startsWith("file://")) &&
                    !it.targetUri.endsWith(".part", true) && it.fileExists != false
            }.sumOf { it.totalBytes.coerceAtLeast(0L) },
            pendingCount = pending.size,
            pendingRemainingBytes = remaining,
            failedCount = failed,
            readinessScore = score,
            issues = issues,
            staleIds = stale,
            duplicateIds = duplicates,
        )
    }
}

/** Proposition de suppression : jamais appliquée sans confirmation UI. */
data class DeletionProposal(
    val ids: List<String>,
    val releasableBytes: Long,
    val titles: List<String>,
) {
    val isEmpty: Boolean get() = ids.isEmpty()
    companion object { val EMPTY = DeletionProposal(emptyList(), 0L, emptyList()) }
}

private fun proposalOf(items: List<DlItem>): DeletionProposal =
    if (items.isEmpty()) DeletionProposal.EMPTY else DeletionProposal(
        ids = items.map { it.id },
        releasableBytes = items.sumOf { it.totalBytes.coerceAtLeast(0L) },
        titles = items.map { it.title },
    )

// §optimisation-vitesse : Regex pré-compilés une fois. [normalizeTitle] est
// appelé pour chaque titre lors de la détection de doublons.
private val reCombiningMarksOffline = Regex("""\p{Mn}+""")
private val reNonAlphaNumOffline = Regex("""[^a-z0-9]+""")

/** Normalisation titre pour doublons : accents/casse/ponctuation ignorés. */
internal fun normalizeTitle(raw: String): String {
    val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
    return decomposed.replace(reCombiningMarksOffline, "")
        .replace(reNonAlphaNumOffline, " ").trim()
}

object DuplicatePlanner {
    /**
     * Doublons terminés du même épisode (episodeId d'abord, sinon
     * série + titre normalisé). On garde le plus récent, à égalité le
     * plus gros ; les épinglés ne sont jamais proposés (et si l'épinglé
     * n'est pas celui gardé, on garde aussi l'épinglé).
     */
    fun propose(items: List<DlItem>, protectedIds: Set<String>): DeletionProposal {
        val groups = items.filter { it.completed }.groupBy { item ->
            item.episodeId?.takeIf { it.isNotBlank() }?.let { "ep:$it" }
                ?: "title:${item.seriesKey}:${normalizeTitle(item.title)}"
        }
        val doomed = mutableListOf<DlItem>()
        for ((_, group) in groups) {
            if (group.size < 2) continue
            // Le gardé est le plus sain : URI locale existante,
            // sous-titres, empreinte, taille, puis récence.
            val keeper = group.maxWithOrNull(
                compareBy<DlItem> {
                    (it.targetUri.startsWith("content://") ||
                        it.targetUri.startsWith("file://")) && it.fileExists != false
                }.thenBy { it.hasLocalSubtitles }
                    .thenBy { it.hasSha256 }
                    .thenBy { it.createdAt }
                    .thenBy { it.totalBytes },
            ) ?: continue
            doomed += group.filter { it.id != keeper.id && it.id !in protectedIds }
        }
        return proposalOf(doomed.sortedBy { it.createdAt })
    }
}

object QuotaPlanner {
    /**
     * Cache borné : si les terminés dépassent le quota
     * choisi, proposer les plus anciens d'abord jusqu'à repasser sous le
     * quota. Épinglés exclus ; quota <= 0 = désactivé.
     */
    fun propose(
        items: List<DlItem>,
        quotaBytes: Long,
        protectedIds: Set<String>,
    ): DeletionProposal {
        if (quotaBytes <= 0) return DeletionProposal.EMPTY
        val completed = items.filter { it.completed }
        var total = completed.sumOf { it.totalBytes.coerceAtLeast(0L) }
        if (total <= quotaBytes) return DeletionProposal.EMPTY
        val doomed = mutableListOf<DlItem>()
        // Vus d'abord, puis plus anciens : on ne propose pas un
        // épisode non vu récent avant un vu ancien.
        for (item in completed.sortedWith(
            compareByDescending<DlItem> { it.watchedFraction >= 0.9f }
                .thenBy { it.updatedAt },
        )) {
            if (total <= quotaBytes) break
            if (item.id in protectedIds) continue
            doomed += item
            total -= item.totalBytes.coerceAtLeast(0L)
        }
        return proposalOf(doomed)
    }
}

object KeepNextPlanner {
    /**
     * Garder-N par série (idée de référence removeAfterSeenSlots, corrigée :
     * proposition confirmée au lieu de suppression silencieuse, épinglés
     * protégés). keep <= 0 = désactivé.
     */
    fun propose(
        items: List<DlItem>,
        keepPerSeries: Int,
        protectedIds: Set<String>,
    ): DeletionProposal {
        if (keepPerSeries <= 0) return DeletionProposal.EMPTY
        val doomed = mutableListOf<DlItem>()
        items.filter { it.completed }
            .groupBy { it.seriesKey }
            .values
            .forEach { group ->
                // Garder les N prochains non vus (ordre d'arrivée),
                // proposer le reste, vus en premier.
                val unwatched = group.filter { it.watchedFraction < 0.9f }
                    .sortedBy { it.createdAt }
                val kept = unwatched.take(keepPerSeries).map { it.id }.toSet()
                doomed += group.filter {
                    it.id !in kept && it.id !in protectedIds
                }.sortedWith(
                    compareByDescending<DlItem> { it.watchedFraction >= 0.9f }
                        .thenBy { it.createdAt },
                )
            }
        return proposalOf(doomed.sortedBy { it.createdAt })
    }
}

data class TripPackPlan(
    /** Ids à mettre en tête de file, dans l'ordre proposé. */
    val orderedIds: List<String>,
    val plannedBytes: Long,
    val skippedIds: List<String>,
    val budgetBytes: Long,
)

/**
 * §inédit — « pack voyage » : sous un budget de stockage explicite (et
 * l'espace libre réel), choisir les téléchargements en attente qui
 * tiennent, plus petits restants d'abord (maximiser le nombre d'épisodes
 * prêts avant le départ), et proposer l'ordre de file correspondant.
 */
object TripPackPlanner {
    fun plan(
        items: List<DlItem>,
        budgetBytes: Long,
        freeBytes: Long,
    ): TripPackPlan {
        val cap = when {
            budgetBytes <= 0 -> 0L
            freeBytes > 0 -> minOf(budgetBytes, freeBytes)
            else -> budgetBytes
        }
        val pending = items.filter { it.pending }
            .sortedWith(compareBy<DlItem> { it.remainingBytes }.thenBy { it.createdAt })
        val chosen = mutableListOf<DlItem>()
        val skipped = mutableListOf<String>()
        var used = 0L
        for (item in pending) {
            if (cap > 0 && used + item.remainingBytes <= cap) {
                chosen += item
                used += item.remainingBytes
            } else {
                skipped += item.id
            }
        }
        return TripPackPlan(
            orderedIds = chosen.map { it.id },
            plannedBytes = used,
            skippedIds = skipped,
            budgetBytes = cap,
        )
    }
}

enum class PreflightBlocker {
    STRICT_OFFLINE, NO_NETWORK, WIFI_ONLY_BUT_MOBILE, STORAGE_TOO_LOW, NOTHING_PENDING,
}

data class Preflight(val blockers: List<PreflightBlocker>, val warnings: List<String>) {
    val canStart: Boolean get() = blockers.isEmpty()
}

/** Contrôle avant reprise en masse : expliquer, ne pas échouer en silence. */
object DownloadPreflight {
    fun check(
        pendingCount: Int,
        pendingRemainingBytes: Long,
        freeBytes: Long,
        strictOffline: Boolean,
        networkConnected: Boolean,
        unmeteredWifi: Boolean,
        wifiOnly: Boolean,
    ): Preflight {
        val blockers = mutableListOf<PreflightBlocker>()
        val warnings = mutableListOf<String>()
        if (pendingCount <= 0) blockers += PreflightBlocker.NOTHING_PENDING
        if (strictOffline) blockers += PreflightBlocker.STRICT_OFFLINE
        if (!networkConnected && !strictOffline) blockers += PreflightBlocker.NO_NETWORK
        if (wifiOnly && networkConnected && !unmeteredWifi) {
            blockers += PreflightBlocker.WIFI_ONLY_BUT_MOBILE
        }
        if (freeBytes in 1 until pendingRemainingBytes) {
            blockers += PreflightBlocker.STORAGE_TOO_LOW
        }
        if (pendingRemainingBytes > 0 && freeBytes > 0 &&
            pendingRemainingBytes > freeBytes / 2 && PreflightBlocker.STORAGE_TOO_LOW !in blockers
        ) {
            warnings += "storage_half"
        }
        return Preflight(blockers, warnings)
    }

    /** ETA totale à la vitesse courante ; -1 si inconnue. */
    fun etaSeconds(remainingBytes: Long, speedBytesPerSec: Long): Long =
        if (remainingBytes <= 0) 0L
        else if (speedBytesPerSec <= 0) -1L
        else remainingBytes / speedBytesPerSec
}

/** Journal local, codec texte tolérant, borné. */
data class JournalEntry(val atMs: Long, val action: String, val title: String)

object DownloadJournalCodec {
    const val MAX_ENTRIES = 200

    fun encode(entries: List<JournalEntry>): String =
        entries.takeLast(MAX_ENTRIES).joinToString("\n") { entry ->
            "${entry.atMs}\t${sanitize(entry.action)}\t${sanitize(entry.title)}"
        }

    fun decode(raw: String?): List<JournalEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("\t", limit = 3)
            val at = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val action = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            JournalEntry(at, action, parts.getOrNull(2).orEmpty())
        }.toList().takeLast(MAX_ENTRIES)
    }

    fun append(entries: List<JournalEntry>, entry: JournalEntry): List<JournalEntry> =
        (entries + entry).takeLast(MAX_ENTRIES)

    private fun sanitize(value: String): String =
        value.replace('\t', ' ').replace('\n', ' ').take(160)
}
