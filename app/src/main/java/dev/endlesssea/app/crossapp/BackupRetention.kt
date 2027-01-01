package dev.endlesssea.app.crossapp

/**
 * §chantier K — sauvegardes vérifiables et rotation.
 * Vérifié dans la référence (`backup/`: export JSON, agent de sauvegarde)
 * et la référence (synchronisation/sauvegarde, historique de versions) ;
 * la référence/Ente rappellent la même leçon : une sauvegarde non vérifiée
 * n'existe pas.
 *
 * Transposé : manifeste avec empreintes par section, vérification
 * avant restauration (diff sec : ce qui changerait, sans rien écrire),
 * rotation grand-père/père/fils (quotidiennes/hebdomadaires/
 * mensuelles) pour ne pas remplir le stockage. Complète le
 * `BackupMergePlanner` du chantier G (fusion), sans le refaire.
 * Logique pure, non branchée ; aucun service imposé, fichier local
 * ou destination choisie par l'utilisateur.
 */

data class BackupSnapshot(
    val id: String,
    val createdAtMs: Long,
    val sizeBytes: Long,
    /** Section → empreinte (hex) du contenu sauvegardé. */
    val sectionHashes: Map<String, String>,
    val appVersion: String? = null,
    val label: String? = null,
)

data class RetentionPolicy(
    val keepDaily: Int = 7,
    val keepWeekly: Int = 4,
    val keepMonthly: Int = 6,
    /** Toujours garder la plus récente, quoi qu'il arrive. */
    val alwaysKeepLatest: Boolean = true,
) {
    init {
        require(keepDaily in 0..90 && keepWeekly in 0..52 && keepMonthly in 0..60)
    }
}

object BackupRetention {
    private const val DAY_MS = 86_400_000L

    /**
     * Rotation GFS : on garde la sauvegarde la plus récente de chaque
     * jour (N jours), de chaque semaine (N semaines), de chaque mois
     * (N mois). [dayKey]/[weekKey]/[monthKey] fournis par l'appelant
     * (fuseau local) pour rester pur.
     */
    fun plan(
        snapshots: List<BackupSnapshot>,
        policy: RetentionPolicy,
        dayKey: (Long) -> String,
        weekKey: (Long) -> String,
        monthKey: (Long) -> String,
    ): Pair<List<BackupSnapshot>, List<BackupSnapshot>> {
        if (snapshots.isEmpty()) return emptyList<BackupSnapshot>() to emptyList()
        val sorted = snapshots.sortedByDescending { it.createdAtMs }
        val keep = mutableSetOf<String>()
        if (policy.alwaysKeepLatest) keep += sorted.first().id
        fun keepFirstOfEach(key: (Long) -> String, limit: Int) {
            if (limit <= 0) return
            val seen = mutableSetOf<String>()
            for (snapshot in sorted) {
                val k = key(snapshot.createdAtMs)
                if (seen.add(k)) {
                    keep += snapshot.id
                    if (seen.size >= limit) break
                }
            }
        }
        keepFirstOfEach(dayKey, policy.keepDaily)
        keepFirstOfEach(weekKey, policy.keepWeekly)
        keepFirstOfEach(monthKey, policy.keepMonthly)
        val kept = sorted.filter { it.id in keep }
        val dropped = sorted.filter { it.id !in keep }
        return kept to dropped
    }

    /** Âge lisible et fraîcheur pour l'écran Sauvegardes. */
    fun ageLabelFr(snapshot: BackupSnapshot, nowMs: Long): String {
        val ageMs = (nowMs - snapshot.createdAtMs).coerceAtLeast(0L)
        return when {
            ageMs < 3_600_000L -> "il y a moins d'une heure"
            ageMs < DAY_MS -> "aujourd'hui"
            ageMs < 2 * DAY_MS -> "hier"
            else -> "il y a ${ageMs / DAY_MS} jours"
        }
    }

    fun isStale(snapshots: List<BackupSnapshot>, nowMs: Long, maxAgeDays: Int = 14): Boolean {
        val latest = snapshots.maxOfOrNull { it.createdAtMs } ?: return true
        return nowMs - latest > maxAgeDays * DAY_MS
    }
}

enum class SectionVerifyState { OK, MISSING, CORRUPTED, NEWER_THAN_APP }

data class BackupVerifyReport(
    val states: Map<String, SectionVerifyState>,
    val restorable: Boolean,
) {
    fun summaryFr(): String {
        val bad = states.filterValues { it != SectionVerifyState.OK }
        if (bad.isEmpty()) return "Sauvegarde intacte (${states.size} sections)"
        val detail = bad.entries.joinToString(", ") { (section, state) ->
            "$section : " + when (state) {
                SectionVerifyState.MISSING -> "absente"
                SectionVerifyState.CORRUPTED -> "empreinte différente"
                SectionVerifyState.NEWER_THAN_APP -> "version plus récente"
                SectionVerifyState.OK -> "ok"
            }
        }
        return "Problèmes détectés — $detail"
    }
}

object BackupVerifier {
    /**
     * Compare le manifeste aux empreintes recalculées par l'appelant.
     * Une section corrompue n'empêche pas de restaurer les autres :
     * [BackupVerifyReport.restorable] reste vrai s'il reste du sain,
     * et l'écran doit proposer la restauration partielle explicite.
     */
    fun verify(
        snapshot: BackupSnapshot,
        actualHashes: Map<String, String>,
        currentAppVersionCode: Int? = null,
        snapshotVersionCode: Int? = null,
    ): BackupVerifyReport {
        val states = snapshot.sectionHashes.mapValues { (section, expected) ->
            val actual = actualHashes[section]
            when {
                actual == null -> SectionVerifyState.MISSING
                !actual.equals(expected, ignoreCase = true) -> SectionVerifyState.CORRUPTED
                else -> SectionVerifyState.OK
            }
        }.toMutableMap()
        if (currentAppVersionCode != null && snapshotVersionCode != null &&
            snapshotVersionCode > currentAppVersionCode
        ) {
            states["version"] = SectionVerifyState.NEWER_THAN_APP
        }
        val restorable = states.values.any { it == SectionVerifyState.OK }
        return BackupVerifyReport(states, restorable)
    }

    data class RestoreDiff(
        val added: List<String>,
        val changed: List<String>,
        val unchanged: List<String>,
        /** Présentes localement, absentes de la sauvegarde : conservées. */
        val keptLocalOnly: List<String>,
    ) {
        fun summaryFr(): String =
            "${added.size} ajout(s), ${changed.size} modification(s), " +
                "${unchanged.size} inchangée(s), ${keptLocalOnly.size} conservée(s) en local"
    }

    /** Aperçu sec de restauration : rien n'est écrit, on montre d'abord. */
    fun restoreDiff(
        snapshot: BackupSnapshot,
        currentHashes: Map<String, String>,
    ): RestoreDiff {
        val added = mutableListOf<String>()
        val changed = mutableListOf<String>()
        val unchanged = mutableListOf<String>()
        for ((section, hash) in snapshot.sectionHashes) {
            val current = currentHashes[section]
            when {
                current == null -> added += section
                current.equals(hash, ignoreCase = true) -> unchanged += section
                else -> changed += section
            }
        }
        val kept = currentHashes.keys.filter { it !in snapshot.sectionHashes }
        return RestoreDiff(added.sorted(), changed.sorted(), unchanged.sorted(), kept.sorted())
    }
}
