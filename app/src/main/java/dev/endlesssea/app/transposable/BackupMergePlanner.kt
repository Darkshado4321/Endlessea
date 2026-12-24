package dev.endlesssea.app.transposable

/**
 * §chantier-G — aperçu et fusion de sauvegarde/sync (logique pure,
 * non branchée).
 *
 * Idées transposées : sections de sauvegarde à cocher avec dépendances
 *, restauration en fusion plutôt qu'écrasement,
 * suppressions propagées par « tombstones » datés et fusion par champ
 * (sync la référence), aperçu avant application. Aucun format étranger :
 * ceci travaille sur des entrées génériques déjà décodées du format
 * natif EndlessSea, jamais sur un format d'une autre application.
 *
 * Garanties : rien n'est supprimé sans tombstone explicite plus récent
 * que la donnée locale ; un conflit ne perd jamais silencieusement la
 * version locale (elle est signalée dans l'aperçu) ; le plan est un
 * dry-run complet avant toute écriture.
 *
 * Hook parent : brancher sur `AppBackupCoordinator`/`SyncLogic` — décoder
 * la sauvegarde en [MergeEntry], afficher [MergePreview], puis appliquer
 * [MergeResult.merged] section par section.
 */

/** Sections restaurables/sauvegardables, avec dépendances. */
enum class BackupSectionKind(val dependsOn: BackupSectionKind? = null) {
    LIBRARY,
    CATEGORIES,
    HISTORY(dependsOn = LIBRARY),
    PROGRESS(dependsOn = LIBRARY),
    TRACKING(dependsOn = LIBRARY),
    DOWNLOADS_INDEX(dependsOn = LIBRARY),
    APP_SETTINGS,
    EXTENSION_REPOS,
    SOURCE_SETTINGS,
    SAVED_SEARCHES,
    DYNAMIC_CATEGORIES,
    WIDGETS,
}

data class BackupSectionSelection(val selected: Set<BackupSectionKind>) {

    /** Ajoute les dépendances manquantes (cocher l'historique coche la bibliothèque). */
    fun normalized(): BackupSectionSelection {
        val out = selected.toMutableSet()
        var changed = true
        while (changed) {
            changed = false
            for (s in out.toList()) {
                val dep = s.dependsOn
                if (dep != null && dep !in out) { out += dep; changed = true }
            }
        }
        return BackupSectionSelection(out)
    }

    /** Décoche aussi tout ce qui dépend de [section]. */
    fun without(section: BackupSectionKind): BackupSectionSelection =
        BackupSectionSelection(
            selected.filter { it != section && it.dependsOn != section }.toSet(),
        )

    fun canProceed(): Boolean = normalized().selected.isNotEmpty()

    companion object {
        fun all(): BackupSectionSelection =
            BackupSectionSelection(BackupSectionKind.entries.toSet())
        fun libraryOnly(): BackupSectionSelection = BackupSectionSelection(
            setOf(
                BackupSectionKind.LIBRARY, BackupSectionKind.CATEGORIES,
                BackupSectionKind.HISTORY, BackupSectionKind.PROGRESS,
            ),
        )
    }
}

/** Une entrée fusionnable, déjà décodée (titre, catégorie, réglage…). */
data class MergeEntry(
    val id: String,
    val section: BackupSectionKind,
    val updatedAtMs: Long,
    /** Empreinte du contenu, pour détecter « identique » sans comparer tout. */
    val contentHash: String,
    /** Champs fusionnables en union (catégories, favori, genres perso…). */
    val unionFields: Map<String, Set<String>> = emptyMap(),
    val label: String = id,
)

/** Suppression explicite et datée, propagée entre appareils/sauvegardes. */
data class Tombstone(
    val id: String,
    val section: BackupSectionKind,
    val deletedAtMs: Long,
)

enum class ConflictStrategy {
    /** Le plus récent gagne ; à égalité, le local (jamais de perte silencieuse). */
    NEWEST_WINS,
    KEEP_LOCAL,
    KEEP_INCOMING,
}

enum class MergeOutcomeKind { ADDED, UPDATED, KEPT_LOCAL, UNCHANGED, DELETED, CONFLICT_KEPT_LOCAL }

data class MergeDecision(
    val entryId: String,
    val section: BackupSectionKind,
    val label: String,
    val kind: MergeOutcomeKind,
)

data class MergePreview(
    val decisions: List<MergeDecision>,
) {
    fun count(kind: MergeOutcomeKind): Int = decisions.count { it.kind == kind }
    val added: Int get() = count(MergeOutcomeKind.ADDED)
    val updated: Int get() = count(MergeOutcomeKind.UPDATED)
    val deleted: Int get() = count(MergeOutcomeKind.DELETED)
    val conflicts: Int get() = count(MergeOutcomeKind.CONFLICT_KEPT_LOCAL)
    val unchanged: Int get() = count(MergeOutcomeKind.UNCHANGED)
    val keptLocal: Int get() = count(MergeOutcomeKind.KEPT_LOCAL)
    /** Vrai si l'application du plan changerait quelque chose. */
    val hasChanges: Boolean get() = added + updated + deleted > 0
}

data class MergeResult(
    val merged: List<MergeEntry>,
    val preview: MergePreview,
    /** Tombstones encore utiles à conserver/propager après fusion. */
    val retainedTombstones: List<Tombstone>,
)

object BackupMergePlanner {

    /**
     * Fusionne [incoming] dans [local]. Seules les sections sélectionnées
     * sont touchées ; les autres entrées locales sont conservées telles
     * quelles. Les champs [MergeEntry.unionFields] sont toujours fusionnés
     * en union (ajouter une catégorie sur un appareil ne l'efface pas sur
     * l'autre), même quand le reste suit la stratégie de conflit.
     */
    fun merge(
        local: List<MergeEntry>,
        incoming: List<MergeEntry>,
        tombstones: List<Tombstone> = emptyList(),
        selection: BackupSectionSelection = BackupSectionSelection.all(),
        strategy: ConflictStrategy = ConflictStrategy.NEWEST_WINS,
    ): MergeResult {
        val sections = selection.normalized().selected
        val localByKey = local.associateBy { it.section to it.id }
        val incomingByKey = incoming
            .filter { it.section in sections }
            .associateBy { it.section to it.id }
        val tombByKey = tombstones
            .filter { it.section in sections }
            .groupBy { it.section to it.id }
            .mapValues { (_, list) -> list.maxByOrNull { it.deletedAtMs }!! }

        val decisions = mutableListOf<MergeDecision>()
        val merged = linkedMapOf<Pair<BackupSectionKind, String>, MergeEntry>()
        val retained = mutableListOf<Tombstone>()

        val keys = localByKey.keys + incomingByKey.keys + tombByKey.keys
        for (key in keys) {
            val (section, id) = key
            val loc = localByKey[key]
            val inc = incomingByKey[key]
            val tomb = tombByKey[key]

            if (section !in sections) {
                if (loc != null) merged[key] = loc
                continue
            }

            // Suppression : seulement si le tombstone est plus récent que
            // toute version connue. Sinon la donnée survit (et le
            // tombstone périmé est abandonné).
            val newestData = maxOf(loc?.updatedAtMs ?: Long.MIN_VALUE, inc?.updatedAtMs ?: Long.MIN_VALUE)
            if (tomb != null && tomb.deletedAtMs > newestData) {
                if (loc != null || inc != null) {
                    decisions += MergeDecision(id, section, (loc ?: inc)!!.label, MergeOutcomeKind.DELETED)
                }
                retained += tomb
                continue
            }
            if (tomb != null && loc == null && inc == null) {
                retained += tomb   // rien à supprimer ici, mais à propager
                continue
            }

            when {
                loc == null && inc != null -> {
                    merged[key] = inc
                    decisions += MergeDecision(id, section, inc.label, MergeOutcomeKind.ADDED)
                }
                loc != null && inc == null -> {
                    merged[key] = loc
                    decisions += MergeDecision(id, section, loc.label, MergeOutcomeKind.KEPT_LOCAL)
                }
                loc != null && inc != null -> {
                    if (loc.contentHash == inc.contentHash && loc.unionFields == inc.unionFields) {
                        merged[key] = loc
                        decisions += MergeDecision(id, section, loc.label, MergeOutcomeKind.UNCHANGED)
                    } else {
                        val winner = when (strategy) {
                            ConflictStrategy.KEEP_LOCAL -> loc
                            ConflictStrategy.KEEP_INCOMING -> inc
                            ConflictStrategy.NEWEST_WINS ->
                                if (inc.updatedAtMs > loc.updatedAtMs) inc else loc
                        }
                        val unioned = unionFields(loc.unionFields, inc.unionFields)
                        merged[key] = winner.copy(
                            unionFields = unioned,
                            updatedAtMs = maxOf(loc.updatedAtMs, inc.updatedAtMs),
                        )
                        val kind = when {
                            winner === inc -> MergeOutcomeKind.UPDATED
                            strategy == ConflictStrategy.NEWEST_WINS &&
                                inc.updatedAtMs == loc.updatedAtMs ->
                                MergeOutcomeKind.CONFLICT_KEPT_LOCAL
                            else -> MergeOutcomeKind.KEPT_LOCAL
                        }
                        decisions += MergeDecision(id, section, loc.label, kind)
                    }
                }
            }
        }

        return MergeResult(
            merged = merged.values.sortedWith(compareBy({ it.section.ordinal }, { it.label.lowercase() })),
            preview = MergePreview(decisions),
            retainedTombstones = retained,
        )
    }

    private fun unionFields(
        a: Map<String, Set<String>>,
        b: Map<String, Set<String>>,
    ): Map<String, Set<String>> {
        val keys = a.keys + b.keys
        return keys.associateWith { k -> (a[k].orEmpty() + b[k].orEmpty()) }
            .filterValues { it.isNotEmpty() }
    }

    /** Purge les tombstones trop vieux pour encore servir (défaut 180 j). */
    fun pruneTombstones(
        tombstones: List<Tombstone>,
        nowMs: Long,
        maxAgeDays: Int = 180,
    ): List<Tombstone> {
        val cutoff = nowMs - maxAgeDays.coerceAtLeast(1) * 86_400_000L
        return tombstones
            .groupBy { it.section to it.id }
            .mapNotNull { (_, list) -> list.maxByOrNull { it.deletedAtMs } }
            .filter { it.deletedAtMs >= cutoff }
    }
}
