package dev.endlesssea.app.crossapp

/**
 * §chantier K — notes privées par titre/épisode, façon applications
 * de notes. Vérifié dans la référence (notes, étiquettes, recherche plein
 * texte, corbeille) et la référence (notes épinglées, verrouillage,
 * organisation) — sans aucun service : tout reste local, exportable
 * en texte/Markdown par l'utilisateur.
 *
 * Transposé : « où je m'étais arrêté dans l'histoire », théories,
 * recommandations à un proche, repères de scène avec horodatage
 * cliquable. Complète « Où j'en étais » du chantier J (faits locaux)
 * avec la parole de l'utilisateur. Logique pure, non branchée.
 */

data class TitleNote(
    val id: String,
    val titleId: String,
    val episodeId: String? = null,
    val text: String,
    /** Horodatage dans l'épisode, si la note vise un moment. */
    val atPositionMs: Long? = null,
    val tags: Set<String> = emptySet(),
    val pinned: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    /** Corbeille façon référence : supprimée mais restaurable un temps. */
    val trashedAtMs: Long? = null,
)

object TitleNotes {

    // §optimisation-vitesse : Regex pré-compilés une fois.
    private val reWhitespace = Regex("""\s+""")

    fun active(notes: List<TitleNote>): List<TitleNote> =
        notes.filter { it.trashedAtMs == null }
            .sortedWith(
                compareByDescending<TitleNote> { it.pinned }
                    .thenByDescending { it.updatedAtMs },
            )

    fun forTitle(notes: List<TitleNote>, titleId: String): List<TitleNote> =
        active(notes).filter { it.titleId == titleId }

    fun search(notes: List<TitleNote>, query: String): List<TitleNote> {
        val q = TimedTextIndex.fold(query.trim())
        if (q.isEmpty()) return active(notes)
        return active(notes).filter { note ->
            TimedTextIndex.fold(note.text).contains(q) ||
                note.tags.any { TimedTextIndex.fold(it).contains(q) }
        }
    }

    fun allTags(notes: List<TitleNote>): List<Pair<String, Int>> =
        active(notes).flatMap { it.tags }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }

    /** Notes horodatées triées pour servir de chapitres personnels. */
    fun momentNotes(notes: List<TitleNote>, episodeId: String): List<TitleNote> =
        active(notes)
            .filter { it.episodeId == episodeId && it.atPositionMs != null }
            .sortedBy { it.atPositionMs }

    fun trash(note: TitleNote, nowMs: Long): TitleNote = note.copy(trashedAtMs = nowMs)
    fun restore(note: TitleNote): TitleNote = note.copy(trashedAtMs = null)

    /** Purge des notes en corbeille depuis plus de [retentionDays] jours. */
    fun purgeExpired(
        notes: List<TitleNote>,
        nowMs: Long,
        retentionDays: Int = 30,
    ): Pair<List<TitleNote>, List<TitleNote>> {
        val cutoff = nowMs - retentionDays * 86_400_000L
        val expired = notes.filter { (it.trashedAtMs ?: Long.MAX_VALUE) < cutoff }
        return (notes - expired.toSet()) to expired
    }

    /**
     * Export Markdown lisible, propre à EndlessSea (pas un format
     * d'application étrangère) : l'utilisateur garde ses notes.
     */
    fun exportMarkdown(
        notes: List<TitleNote>,
        titleName: (String) -> String,
        formatPosition: (Long) -> String,
    ): String {
        val sb = StringBuilder("# Notes EndlessSea\n")
        for ((titleId, group) in active(notes).groupBy { it.titleId }) {
            sb.append("\n## ").append(titleName(titleId)).append('\n')
            for (note in group) {
                sb.append("\n- ")
                note.atPositionMs?.let { sb.append('[').append(formatPosition(it)).append("] ") }
                if (note.pinned) sb.append("[épinglée] ")
                sb.append(note.text.trim())
                if (note.tags.isNotEmpty()) {
                    sb.append("  \n  ").append(note.tags.joinToString(" ") { "#$it" })
                }
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    /** Compteur de mots/caractères pour l'éditeur, sans télémétrie. */
    fun wordCount(text: String): Int =
        text.trim().split(reWhitespace).count { it.isNotEmpty() }
}
