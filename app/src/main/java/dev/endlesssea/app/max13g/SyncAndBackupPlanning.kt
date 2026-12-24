package dev.endlesssea.app.max13g

import java.security.MessageDigest

/**
 * §max13g — conflits de synchronisation présentés élément par élément, et
 * planification de sauvegarde sélective/expurgée.
 *
 * L'existant décide déjà au niveau fichier (empreinte + conflit présenté,
 * `SyncLogic`) et fusionne sans perte au niveau données. Manquait le niveau
 * intermédiaire que la référence rend visible (copie de conflit conservée, jamais
 * d'écrasement silencieux) et que la référence/Ente règlent par élément :
 * ici chaque élément divergent est classé, compté et proposé au choix —
 * garder local, garder distant, fusionner quand c'est sûr, ou conserver
 * les deux copies. Aucune résolution automatique destructive.
 */

data class SyncItem(
    val id: String,
    val kind: String, // library / history / profile / settings…
    val label: String,
    /** Empreinte du contenu ; null = absent de ce côté. */
    val fingerprint: String?,
    val updatedAtMs: Long = 0L,
)

enum class ConflictKind {
    IDENTICAL, LOCAL_ONLY_NEW, REMOTE_ONLY_NEW, LOCAL_CHANGED,
    REMOTE_CHANGED, BOTH_CHANGED, LOCAL_DELETED, REMOTE_DELETED,
    DELETE_VS_EDIT,
}

enum class ResolutionChoice { KEEP_LOCAL, KEEP_REMOTE, MERGE, KEEP_BOTH }

data class ItemConflict(
    val id: String,
    val kind: String,
    val label: String,
    val conflict: ConflictKind,
    /** Choix sûrs proposables ; MERGE seulement si fusion sans perte connue. */
    val choices: List<ResolutionChoice>,
    /** Proposition par défaut, jamais appliquée sans confirmation globale. */
    val suggested: ResolutionChoice,
)

object SyncConflictPlanner {

    private val mergeableKinds = setOf("library", "history", "tracker", "skip")

    /**
     * Classification trois voies. [base] = état à la dernière synchronisation
     * réussie (peut être vide à la première : tout divergent = BOTH_CHANGED,
     * présenté, jamais tranché en silence).
     */
    fun plan(
        base: List<SyncItem>,
        local: List<SyncItem>,
        remote: List<SyncItem>,
    ): List<ItemConflict> {
        val baseById = base.associateBy { it.id }
        val localById = local.associateBy { it.id }
        val remoteById = remote.associateBy { it.id }
        val ids = (baseById.keys + localById.keys + remoteById.keys).sorted()
        return ids.mapNotNull { id ->
            val b = baseById[id]?.fingerprint
            val l = localById[id]
            val r = remoteById[id]
            val lf = l?.fingerprint
            val rf = r?.fingerprint
            if (lf == rf) return@mapNotNull null // identique ou absent des deux côtés
            val kind = when {
                b == null && lf != null && rf == null -> ConflictKind.LOCAL_ONLY_NEW
                b == null && lf == null && rf != null -> ConflictKind.REMOTE_ONLY_NEW
                b != null && lf == null && rf == b -> ConflictKind.LOCAL_DELETED
                b != null && rf == null && lf == b -> ConflictKind.REMOTE_DELETED
                b != null && (lf == null) != (rf == null) -> ConflictKind.DELETE_VS_EDIT
                lf != b && rf == b -> ConflictKind.LOCAL_CHANGED
                rf != b && lf == b -> ConflictKind.REMOTE_CHANGED
                else -> ConflictKind.BOTH_CHANGED
            }
            val itemKind = (l ?: r ?: baseById[id])?.kind ?: "item"
            val label = (l ?: r ?: baseById[id])?.label ?: id
            val mergeable = itemKind in mergeableKinds
            val choices = when (kind) {
                ConflictKind.BOTH_CHANGED, ConflictKind.DELETE_VS_EDIT -> buildList {
                    if (mergeable && kind == ConflictKind.BOTH_CHANGED) {
                        add(ResolutionChoice.MERGE)
                    }
                    add(ResolutionChoice.KEEP_BOTH)
                    add(ResolutionChoice.KEEP_LOCAL)
                    add(ResolutionChoice.KEEP_REMOTE)
                }
                else -> listOf(ResolutionChoice.KEEP_LOCAL, ResolutionChoice.KEEP_REMOTE)
            }
            val suggested = when (kind) {
                ConflictKind.LOCAL_ONLY_NEW, ConflictKind.LOCAL_CHANGED,
                ConflictKind.LOCAL_DELETED -> ResolutionChoice.KEEP_LOCAL
                ConflictKind.REMOTE_ONLY_NEW, ConflictKind.REMOTE_CHANGED,
                ConflictKind.REMOTE_DELETED -> ResolutionChoice.KEEP_REMOTE
                ConflictKind.BOTH_CHANGED ->
                    if (mergeable) ResolutionChoice.MERGE else ResolutionChoice.KEEP_BOTH
                // Suppression contre modification : conserver la modification
                // par défaut (une suppression se refait, une donnée perdue non).
                ConflictKind.DELETE_VS_EDIT -> ResolutionChoice.KEEP_BOTH
                ConflictKind.IDENTICAL -> ResolutionChoice.KEEP_LOCAL
            }
            ItemConflict(id, itemKind, label, kind, choices, suggested)
        }
    }

    /** Résumé affichable avant tout choix : compte par type de conflit. */
    fun summarize(conflicts: List<ItemConflict>): Map<ConflictKind, Int> =
        conflicts.groupingBy { it.conflict }.eachCount()

    /** Vrai seulement si aucun conflit n'exige un choix humain. */
    fun isSafeToAutoApply(conflicts: List<ItemConflict>): Boolean =
        conflicts.none {
            it.conflict == ConflictKind.BOTH_CHANGED ||
                it.conflict == ConflictKind.DELETE_VS_EDIT
        }
}

/**
 * Sauvegarde sélective et expurgation par défaut.
 *
 * Défaut mesuré de l'existant : l'auto-sauvegarde part en clair, y compris
 * vers Documents publics (MediaStore), avec bibliothèque et historique
 * lisibles par toute application ayant accès au stockage partagé. Ici :
 * classification deny-by-default des clés (toute clé inconnue contenant un
 * marqueur de secret est exclue d'un export en clair), sections choisies
 * par l'utilisateur, et politique explicite pour le stockage externe.
 */
enum class BackupSection {
    LIBRARY, HISTORY, SEARCH_HISTORY, PROFILES, SETTINGS, THEME,
    EXTENSIONS_LIST, TRACKER_LINKS, SECRETS,
}

data class BackupSelection(
    val sections: Set<BackupSection> = setOf(
        BackupSection.LIBRARY, BackupSection.HISTORY, BackupSection.PROFILES,
        BackupSection.SETTINGS, BackupSection.THEME,
        BackupSection.EXTENSIONS_LIST, BackupSection.TRACKER_LINKS,
    ),
    /** Les secrets n'entrent que dans une enveloppe chiffrée, sur opt-in. */
    val includeSecrets: Boolean = false,
    val encrypted: Boolean = false,
) {
    /** Sélection effective : secrets retirés si non chiffré, quoi qu'on demande. */
    fun effectiveSections(): Set<BackupSection> =
        if (includeSecrets && encrypted) {
            sections + BackupSection.SECRETS
        } else {
            sections - BackupSection.SECRETS
        }

    fun secretsRefusedReasonFr(): String? =
        if (includeSecrets && !encrypted) {
            "Les secrets ne partent jamais dans une sauvegarde en clair."
        } else null
}

object SecretKeyClassifier {
    private val markers = listOf(
        "token", "secret", "password", "passwd", "api_key", "apikey",
        "credential", "cookie", "session", "private", "vault", "_hash",
        "pin", "auth", "bearer", "refresh", "client_id",
    )
    private val knownSafe = setOf(
        "author", "authority", "authenticity_checked", "pinch_zoom",
        "pinned", "spinner", "shipping",
    )

    /** Deny-by-default : inconnu + marqueur de secret = secret. */
    fun isSecretKey(key: String): Boolean {
        val k = key.lowercase()
        if (k in knownSafe) return false
        return markers.any { marker ->
            k == marker || k.endsWith("_$marker") || k.startsWith("${marker}_") ||
                k.contains("_${marker}_") || k.endsWith(marker) && marker.length >= 6
        }
    }

    /** Clés à exclure d'un export en clair (noms seuls, jamais les valeurs). */
    fun excludedFromPlaintext(keys: Collection<String>): List<String> =
        keys.filter { isSecretKey(it) }.sorted()
}

enum class BackupDestination { INTERNAL, USER_CHOSEN_FOLDER, PUBLIC_DOCUMENTS, SYNC_REMOTE }

object BackupDestinationPolicy {
    /**
     * Le clair n'a sa place que dans le stockage interne de l'application.
     * Dossier choisi par l'utilisateur, Documents publics et distant :
     * chiffrement exigé (ou avertissement bloquant explicite).
     */
    fun plaintextAllowed(destination: BackupDestination): Boolean =
        destination == BackupDestination.INTERNAL

    fun warningFr(destination: BackupDestination, encrypted: Boolean): String? = when {
        encrypted -> null
        destination == BackupDestination.PUBLIC_DOCUMENTS ->
            "Sauvegarde en clair dans Documents publics : bibliothèque et " +
                "historique lisibles hors de l'application. Chiffrez-la."
        destination == BackupDestination.SYNC_REMOTE ->
            "Le distant ne doit recevoir que du chiffré."
        destination == BackupDestination.USER_CHOSEN_FOLDER ->
            "Dossier partagé : une sauvegarde chiffrée est recommandée."
        else -> null
    }
}

/** Aperçu avant restauration : ce qui changerait, compté, sans rien écrire. */
data class RestorePreview(
    val added: Int,
    val changed: Int,
    val removedOnReplace: Int,
    val identical: Int,
    val sectionsPresent: Set<BackupSection>,
    val checksumOk: Boolean,
)

object RestorePlanner {
    fun preview(
        current: List<SyncItem>,
        incoming: List<SyncItem>,
        sectionsPresent: Set<BackupSection>,
        checksumOk: Boolean,
    ): RestorePreview {
        val cur = current.associateBy { it.id }
        val inc = incoming.associateBy { it.id }
        var added = 0
        var changed = 0
        var identical = 0
        for ((id, item) in inc) {
            val existing = cur[id]
            when {
                existing == null -> added++
                existing.fingerprint != item.fingerprint -> changed++
                else -> identical++
            }
        }
        val removed = cur.keys.count { it !in inc }
        return RestorePreview(added, changed, removed, identical, sectionsPresent, checksumOk)
    }

    /** Somme de contrôle d'intégrité du contenu clair (avant chiffrement). */
    fun checksum(plain: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(plain.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun verifyChecksum(plain: String, expected: String): Boolean =
        MessageDigest.isEqual(
            checksum(plain).toByteArray(Charsets.UTF_8),
            expected.lowercase().toByteArray(Charsets.UTF_8),
        )
}
