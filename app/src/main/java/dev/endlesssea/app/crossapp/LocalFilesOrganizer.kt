package dev.endlesssea.app.crossapp

/**
 * §chantier K — organisation des fichiers locaux façon gestionnaire.
 * Vérifié dans la référence (`FileSortOptions.kt`: tri nom/type/
 * taille/date, dossiers d'abord, préfixes sans importance ;
 * `BreadcrumbData` fil d'Ariane ; recherche de fichiers) et la référence
 * (corbeille, tri, analyse de stockage).
 *
 * Transposé aux vidéos locales d'EndlessSea : tri stable et naturel
 * (E2 avant E10), fil d'Ariane des dossiers, détection de doublons,
 * répartition du stockage, renommage groupé avec aperçu avant/après
 * et détection de collisions — rien n'est renommé sans aperçu validé.
 * Logique pure, non branchée.
 */

data class LocalFileEntry(
    val id: String,
    val name: String,
    val folderPath: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val isDirectory: Boolean = false,
    /** Empreinte de contenu si calculée par l'appelant (jamais obligatoire). */
    val contentHash: String? = null,
    val durationMs: Long? = null,
) {
    val extension: String get() = name.substringAfterLast('.', "").lowercase()
}

enum class LocalSortBy { NAME, SIZE, MODIFIED, DURATION, TYPE }

data class LocalSortOptions(
    val by: LocalSortBy = LocalSortBy.NAME,
    val ascending: Boolean = true,
    val directoriesFirst: Boolean = true,
)

object LocalFilesOrganizer {

    // §optimisation-vitesse : Regex pré-compilés une fois (sont appelés à
    // chaque sanitize de nom lors du scan/organisation de fichiers).
    private val reInvalidChars = Regex("""[\\/:*?"<>|]""")
    private val reWhitespace = Regex("""\s+""")
    /**
     * Tri naturel : les nombres dans les noms sont comparés en valeur
     * (« épisode 2 » < « épisode 10 »), accents/casse ignorés, préfixes
     * «. » et « # » relégués en fin (idée de référence/Nautilus).
     */
    fun sort(entries: List<LocalFileEntry>, options: LocalSortOptions): List<LocalFileEntry> {
        val base = Comparator<LocalFileEntry> { a, b ->
            when (options.by) {
                LocalSortBy.NAME -> naturalCompare(a.name, b.name)
                LocalSortBy.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                LocalSortBy.MODIFIED -> a.modifiedMs.compareTo(b.modifiedMs)
                LocalSortBy.DURATION ->
                    (a.durationMs ?: -1L).compareTo(b.durationMs ?: -1L)
                LocalSortBy.TYPE -> {
                    val byExt = a.extension.compareTo(b.extension)
                    if (byExt != 0) byExt else naturalCompare(a.name, b.name)
                }
            }.let { if (it != 0) it else naturalCompare(a.name, b.name) }
        }
        val directed = if (options.ascending) base else base.reversed()
        val sorted = entries.sortedWith(directed)
        if (!options.directoriesFirst) return sorted
        return sorted.filter { it.isDirectory } + sorted.filter { !it.isDirectory }
    }

    fun naturalCompare(a: String, b: String): Int {
        val fa = TimedTextIndex.fold(a)
        val fb = TimedTextIndex.fold(b)
        val aUnimportant = fa.startsWith(".") || fa.startsWith("#")
        val bUnimportant = fb.startsWith(".") || fb.startsWith("#")
        if (aUnimportant != bUnimportant) return if (aUnimportant) 1 else -1
        var i = 0
        var j = 0
        while (i < fa.length && j < fb.length) {
            val ca = fa[i]
            val cb = fb[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < fa.length && fa[endA].isDigit()) endA++
                var endB = j
                while (endB < fb.length && fb[endB].isDigit()) endB++
                val numA = fa.substring(i, endA).trimStart('0')
                val numB = fb.substring(j, endB).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                i = endA
                j = endB
            } else {
                if (ca != cb) return ca.compareTo(cb)
                i++
                j++
            }
        }
        return (fa.length - i) - (fb.length - j)
    }

    /** Fil d'Ariane : segments cliquables du chemin de dossier. */
    fun breadcrumb(folderPath: String): List<Pair<String, String>> {
        val parts = folderPath.split('/').filter { it.isNotEmpty() }
        val out = mutableListOf<Pair<String, String>>()
        var current = ""
        for (part in parts) {
            current += "/$part"
            out += part to current
        }
        return out
    }

    data class DuplicateGroup(
        val key: String,
        val entries: List<LocalFileEntry>,
        /** Octets récupérables si on ne garde qu'un exemplaire. */
        val reclaimableBytes: Long,
        /** Vrai seulement si l'empreinte confirme, pas juste la taille. */
        val confirmedByHash: Boolean,
    )

    /**
     * Doublons : confirmés par empreinte quand elle existe, sinon
     * « probables » (même taille + même durée) présentés comme tels —
     * jamais supprimés automatiquement.
     */
    fun findDuplicates(entries: List<LocalFileEntry>): List<DuplicateGroup> {
        val files = entries.filter { !it.isDirectory && it.sizeBytes > 0 }
        val groups = mutableListOf<DuplicateGroup>()
        val hashed = files.filter { it.contentHash != null }
            .groupBy { it.contentHash!! }
            .filterValues { it.size > 1 }
        val hashedIds = hashed.values.flatten().map { it.id }.toSet()
        for ((hash, group) in hashed) {
            groups += DuplicateGroup(
                key = hash,
                entries = group.sortedBy { it.modifiedMs },
                reclaimableBytes = group.sumOf { it.sizeBytes } -
                    (group.maxOfOrNull { it.sizeBytes } ?: 0L),
                confirmedByHash = true,
            )
        }
        val probable = files.filter { it.id !in hashedIds && it.durationMs != null }
            .groupBy { "${it.sizeBytes}:${it.durationMs}" }
            .filterValues { it.size > 1 }
        for ((key, group) in probable) {
            groups += DuplicateGroup(
                key = key,
                entries = group.sortedBy { it.modifiedMs },
                reclaimableBytes = group.sumOf { it.sizeBytes } -
                    (group.maxOfOrNull { it.sizeBytes } ?: 0L),
                confirmedByHash = false,
            )
        }
        return groups.sortedByDescending { it.reclaimableBytes }
    }

    data class StorageSlice(val label: String, val bytes: Long, val fraction: Float)

    /** Répartition du stockage par dossier (ou par extension). */
    fun storageBreakdown(
        entries: List<LocalFileEntry>,
        byExtension: Boolean = false,
        topN: Int = 6,
    ): List<StorageSlice> {
        val files = entries.filter { !it.isDirectory }
        val total = files.sumOf { it.sizeBytes }
        if (total <= 0L) return emptyList()
        val grouped = files.groupBy {
            if (byExtension) it.extension.ifEmpty { "sans extension" }
            else it.folderPath.ifEmpty { "/" }
        }.mapValues { (_, v) -> v.sumOf { it.sizeBytes } }
            .entries.sortedByDescending { it.value }
        val head = grouped.take(topN)
        val rest = grouped.drop(topN).sumOf { it.value }
        val slices = head.map {
            StorageSlice(it.key, it.value, it.value.toFloat() / total)
        }.toMutableList()
        if (rest > 0) slices += StorageSlice("Autres", rest, rest.toFloat() / total)
        return slices
    }

    data class RenamePreview(
        val entry: LocalFileEntry,
        val newName: String,
        val collision: Boolean,
        val unchanged: Boolean,
    )

    /**
     * Renommage groupé par motif : `{titre}`, `{saison}`, `{episode}`,
     * `{n}` (compteur), `{ext}`. Aperçu complet avec collisions
     * signalées ; l'appelant n'applique que les lignes valides.
     */
    fun renamePreview(
        entries: List<LocalFileEntry>,
        pattern: String,
        values: Map<String, Map<String, String>> = emptyMap(),
        existingNames: Set<String> = entries.map { it.name }.toSet(),
    ): List<RenamePreview> {
        val planned = mutableMapOf<String, Int>()
        val previews = entries.mapIndexed { index, entry ->
            val vars = values[entry.id] ?: emptyMap()
            var name = pattern
                .replace("{n}", (index + 1).toString().padStart(2, '0'))
                .replace("{ext}", entry.extension)
            for ((k, v) in vars) name = name.replace("{$k}", v)
            name = sanitizeFileName(name)
            if (!name.contains('.') && entry.extension.isNotEmpty()) {
                name = "$name.${entry.extension}"
            }
            planned[name.lowercase()] = (planned[name.lowercase()] ?: 0) + 1
            RenamePreview(entry, name, collision = false, unchanged = name == entry.name)
        }
        return previews.map { preview ->
            val collidesWithPlan = (planned[preview.newName.lowercase()] ?: 0) > 1
            val collidesWithExisting = !preview.unchanged &&
                existingNames.any {
                    it.equals(preview.newName, ignoreCase = true) &&
                        !it.equals(preview.entry.name, ignoreCase = true)
                }
            preview.copy(collision = collidesWithPlan || collidesWithExisting)
        }
    }

    fun sanitizeFileName(name: String): String =
        name.replace(reInvalidChars, " ")
            .replace(reWhitespace, " ")
            .trim()
            .trim('.')
            .ifEmpty { "sans-nom" }
}
