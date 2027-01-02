package dev.endlesssea.app.local

/**
 * Chantier H — organisation pure de la bibliothèque locale, inspirée
 * des sélecteurs de vidéos de référence (dossiers, tris, historique)
 * et des médiathèques locales de référence (partages réseau, reprise),
 * sans copier leur code.
 *
 * Complète l'existant (LocalVideos, LocalPlaybackQueue, BoundedTreeScan)
 * avec ce qui manquait : tri naturel (ép. 2 avant ép. 10), regroupement
 * par dossier avec totaux, détection de doublons probables, paniers
 * « récemment ajoutés », répartition du stockage, et sélection
 * « reprendre » locale. Aucune suppression automatique : les doublons
 * sont signalés, jamais effacés.
 *
 * Hook : l'écran bibliothèque locale mappe ses fichiers vers
 * [LocalItem] et utilise ces tris/groupes pour ses vues ; les réglages
 * de tri existants peuvent exposer [SortMode].
 */
object LocalLibraryOrganizer {

    // §optimisation-vitesse : Regex pré-compilés une fois. Le normalisé
    // de nom est calculé pour chaque fichier lors de la détection de doublons.
    private val reNonAlphaNum = Regex("""[^a-z0-9]+""")

    data class LocalItem(
        val uri: String,
        val name: String,
        val folder: String,
        val sizeBytes: Long = 0L,
        val durationMs: Long = 0L,
        val addedAtMs: Long = 0L,
        val modifiedAtMs: Long = 0L,
        val positionMs: Long = 0L,
        val lastPlayedAtMs: Long = 0L,
        val watched: Boolean = false,
    )

    enum class SortMode { NAME_NATURAL, DATE_ADDED_DESC, DATE_MODIFIED_DESC, SIZE_DESC, DURATION_DESC }

    /**
     * Comparaison « naturelle » : les suites de chiffres sont comparées
     * numériquement (« ep2 » < « ep10 »), le reste sans casse.
     */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < a.length && a[endA].isDigit()) endA++
                var endB = j
                while (endB < b.length && b[endB].isDigit()) endB++
                val numA = a.substring(i, endA).trimStart('0')
                val numB = b.substring(j, endB).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                i = endA
                j = endB
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    fun sorted(items: List<LocalItem>, mode: SortMode): List<LocalItem> = when (mode) {
        SortMode.NAME_NATURAL ->
            items.sortedWith { x, y -> naturalCompare(x.name, y.name) }
        SortMode.DATE_ADDED_DESC -> items.sortedByDescending { it.addedAtMs }
        SortMode.DATE_MODIFIED_DESC -> items.sortedByDescending { it.modifiedAtMs }
        SortMode.SIZE_DESC -> items.sortedByDescending { it.sizeBytes }
        SortMode.DURATION_DESC -> items.sortedByDescending { it.durationMs }
    }

    data class FolderGroup(
        val folder: String,
        val items: List<LocalItem>,
        val totalSizeBytes: Long,
        val totalDurationMs: Long,
        val unwatchedCount: Int,
    )

    /** Regroupe par dossier, dossiers triés naturellement, items triés dedans. */
    fun groupByFolder(items: List<LocalItem>, mode: SortMode = SortMode.NAME_NATURAL): List<FolderGroup> =
        items.groupBy { it.folder }
            .map { (folder, folderItems) ->
                FolderGroup(
                    folder = folder,
                    items = sorted(folderItems, mode),
                    totalSizeBytes = folderItems.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                    totalDurationMs = folderItems.sumOf { it.durationMs.coerceAtLeast(0L) },
                    unwatchedCount = folderItems.count { !it.watched },
                )
            }
            .sortedWith { x, y -> naturalCompare(x.folder, y.folder) }

    /**
     * Doublons probables : même nom normalisé + même taille (ou même
     * durée à 1 s près si la taille est inconnue). Signalement seul.
     */
    fun probableDuplicates(items: List<LocalItem>): List<List<LocalItem>> {
        fun normalizedName(name: String): String =
            name.substringBeforeLast('.').lowercase()
                .replace(reNonAlphaNum, " ").trim()
        val groups = items.groupBy { item ->
            val sizeKey = if (item.sizeBytes > 0L) {
                "s${item.sizeBytes}"
            } else {
                "d${item.durationMs / 1_000L}"
            }
            "${normalizedName(item.name)}|$sizeKey"
        }
        return groups.values.filter { it.size > 1 }
    }

    enum class AddedBucket { TODAY, THIS_WEEK, THIS_MONTH, OLDER }

    fun addedBucket(addedAtMs: Long, nowMs: Long): AddedBucket {
        val ageMs = (nowMs - addedAtMs).coerceAtLeast(0L)
        val dayMs = 24L * 60L * 60L * 1_000L
        return when {
            ageMs < dayMs -> AddedBucket.TODAY
            ageMs < 7L * dayMs -> AddedBucket.THIS_WEEK
            ageMs < 30L * dayMs -> AddedBucket.THIS_MONTH
            else -> AddedBucket.OLDER
        }
    }

    /** Récemment ajoutés, du plus récent au plus ancien, bornés. */
    fun recentlyAdded(items: List<LocalItem>, limit: Int = 30): List<LocalItem> =
        items.filter { it.addedAtMs > 0L }
            .sortedByDescending { it.addedAtMs }
            .take(limit.coerceAtLeast(0))

    /**
     * À reprendre en local : commencé, pas terminé (1 %..95 %), trié
     * par dernière lecture. Même règle que la fusion serveur pour une
     * rangée « Continuer » cohérente.
     */
    fun resumeCandidates(items: List<LocalItem>, limit: Int = 24): List<LocalItem> =
        items.filter { item ->
            item.positionMs >= 10_000L && !item.watched &&
                (item.durationMs <= 0L ||
                    (item.positionMs.toFloat() / item.durationMs.toFloat()) in 0.01f..0.95f)
        }
            .sortedByDescending { it.lastPlayedAtMs }
            .take(limit.coerceAtLeast(0))

    data class StorageBreakdown(
        val totalBytes: Long,
        val watchedBytes: Long,
        val unwatchedBytes: Long,
        val largestFolder: String?,
        val largestFolderBytes: Long,
    )

    /** Répartition du stockage pour un écran « gérer l'espace » honnête. */
    fun storageBreakdown(items: List<LocalItem>): StorageBreakdown {
        val total = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val watched = items.filter { it.watched }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val byFolder = items.groupBy { it.folder }
            .mapValues { (_, v) -> v.sumOf { it.sizeBytes.coerceAtLeast(0L) } }
        val largest = byFolder.maxByOrNull { it.value }
        return StorageBreakdown(
            totalBytes = total,
            watchedBytes = watched,
            unwatchedBytes = total - watched,
            largestFolder = largest?.key,
            largestFolderBytes = largest?.value ?: 0L,
        )
    }
}
