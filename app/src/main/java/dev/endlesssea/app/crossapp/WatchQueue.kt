package dev.endlesssea.app.crossapp

import kotlin.random.Random

/**
 * §chantier K (apps hors streaming) — file d'attente de visionnage
 * transposée des lecteurs de musique/podcasts, vérifiée dans le code
 * officiel d'la référence (`playback/QueueBoard.kt`, `playback/queues/`,
 * shuffle/repeat persistés dans `MusicService`) et d'la référence
 * (`ui/screen/queue/`, actions « ajouter à la file »).
 *
 * EndlessSea n'a aujourd'hui qu'une playlist d'épisodes d'une même série
 * (`ui/player/PlaylistSheet.kt`) : pas de « lire ensuite », pas de file
 * multi-titres, pas de réordonnancement, pas d'aléatoire/répétition.
 * Cette logique pure comble ce manque. Aucun code copié, idées seulement.
 *
 * Non branché : le parent branche [WatchQueue] sur `PlayerLaunchStore`
 * (voir rapport 12-K, hooks). Tout est local, aucun contenu par défaut.
 */

/** Un élément de file : un épisode/film précis, pas seulement un titre. */
data class QueueEntry(
    val id: String,
    val titleId: String,
    val title: String,
    val episodeLabel: String? = null,
    val durationMs: Long? = null,
    val addedAtMs: Long = 0L,
    /** Origine : série en cours, nouveautés, bibliothèque, manuel… libre. */
    val origin: String = "manual",
)

enum class QueueRepeat { OFF, ALL, ONE }

enum class QueueInsert { PLAY_NEXT, ADD_TO_END, PLAY_NOW }

/**
 * File immuable : chaque opération retourne une nouvelle file, ce qui rend
 * l'annulation triviale (garder l'ancienne valeur) et les tests purs.
 *
 * [currentIndex] = -1 quand rien n'est en cours. [originalOrder] conserve
 * l'ordre d'avant mélange pour pouvoir « dé-mélanger » (la référence garde
 * l'ordre de shuffle séparément ; ici on garde les ids d'origine).
 */
data class WatchQueue(
    val entries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val repeat: QueueRepeat = QueueRepeat.OFF,
    val shuffled: Boolean = false,
    val originalOrder: List<String> = emptyList(),
) {
    val current: QueueEntry? get() = entries.getOrNull(currentIndex)
    val upNext: List<QueueEntry>
        get() = if (currentIndex < 0) entries else entries.drop(currentIndex + 1)
    val totalRemainingMs: Long?
        get() {
            val rest = upNext
            if (rest.any { it.durationMs == null }) return null
            return rest.sumOf { it.durationMs ?: 0L }
        }

    /**
     * Insère [entry]. Doublons : un même épisode déjà dans la file n'est
     * pas dupliqué ; PLAY_NEXT le déplace juste après le courant,
     * ADD_TO_END le laisse en place (retourne la file inchangée).
     */
    fun insert(entry: QueueEntry, where: QueueInsert): WatchQueue {
        val existing = entries.indexOfFirst { it.id == entry.id }
        return when (where) {
            QueueInsert.ADD_TO_END ->
                if (existing >= 0) this else copy(entries = entries + entry)
            QueueInsert.PLAY_NEXT -> {
                val without = if (existing >= 0) removeAt(existing) else this
                val at = (without.currentIndex + 1).coerceIn(0, without.entries.size)
                without.copy(
                    entries = without.entries.toMutableList().apply { add(at, entry) },
                )
            }
            QueueInsert.PLAY_NOW -> {
                val without = if (existing >= 0) removeAt(existing) else this
                val at = (without.currentIndex + 1).coerceIn(0, without.entries.size)
                without.copy(
                    entries = without.entries.toMutableList().apply { add(at, entry) },
                    currentIndex = at,
                )
            }
        }
    }

    fun insertAll(newEntries: List<QueueEntry>, where: QueueInsert): WatchQueue {
        var q = this
        // PLAY_NEXT en bloc : on insère à rebours pour garder l'ordre donné.
        val ordered = if (where == QueueInsert.PLAY_NEXT) newEntries.reversed() else newEntries
        for (e in ordered) q = q.insert(e, where)
        return q
    }

    fun removeAt(index: Int): WatchQueue {
        if (index !in entries.indices) return this
        val newEntries = entries.toMutableList().apply { removeAt(index) }
        val newCurrent = when {
            newEntries.isEmpty() -> -1
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> currentIndex.coerceAtMost(newEntries.lastIndex)
            else -> currentIndex
        }
        return copy(entries = newEntries, currentIndex = newCurrent)
    }

    fun remove(id: String): WatchQueue {
        val i = entries.indexOfFirst { it.id == id }
        return if (i < 0) this else removeAt(i)
    }

    /** Réordonnancement par glisser ; le courant suit. */
    fun move(from: Int, to: Int): WatchQueue {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val list = entries.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        val newCurrent = when {
            currentIndex == from -> to
            from < currentIndex && to >= currentIndex -> currentIndex - 1
            from > currentIndex && to <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return copy(entries = list, currentIndex = newCurrent)
    }

    fun moveToTop(id: String): WatchQueue {
        val i = entries.indexOfFirst { it.id == id }
        if (i < 0) return this
        val target = (currentIndex + 1).coerceAtMost(entries.lastIndex)
        return if (i == target) this else move(i, target)
    }

    fun moveToBottom(id: String): WatchQueue {
        val i = entries.indexOfFirst { it.id == id }
        return if (i < 0) this else move(i, entries.lastIndex)
    }

    /** Vide la suite sans toucher à ce qui joue ni à l'historique de file. */
    fun clearUpNext(): WatchQueue =
        if (currentIndex < 0) copy(entries = emptyList(), currentIndex = -1)
        else copy(entries = entries.take(currentIndex + 1))

    fun clearAll(): WatchQueue = WatchQueue(repeat = repeat)

    /**
     * Mélange déterministe (graine fournie par l'appelant) en gardant
     * l'élément courant en place ; dé-mélange restaure l'ordre d'origine
     * pour les éléments encore présents, les ajouts récents à la fin.
     */
    fun setShuffled(enabled: Boolean, seed: Long = 0L): WatchQueue {
        if (enabled == shuffled) return this
        if (!enabled) {
            val byId = entries.associateBy { it.id }
            val restored = originalOrder.mapNotNull { byId[it] } +
                entries.filter { it.id !in originalOrder }
            val curId = current?.id
            return copy(
                entries = restored,
                currentIndex = restored.indexOfFirst { it.id == curId },
                shuffled = false,
                originalOrder = emptyList(),
            )
        }
        val head = entries.take(currentIndex + 1)
        val tail = entries.drop(currentIndex + 1).shuffled(Random(seed))
        return copy(
            entries = head + tail,
            shuffled = true,
            originalOrder = entries.map { it.id },
        )
    }

    fun withRepeat(mode: QueueRepeat): WatchQueue = copy(repeat = mode)

    /** Cycle OFF → ALL → ONE → OFF, comme le bouton repeat des lecteurs audio. */
    fun cycleRepeat(): WatchQueue = copy(
        repeat = when (repeat) {
            QueueRepeat.OFF -> QueueRepeat.ALL
            QueueRepeat.ALL -> QueueRepeat.ONE
            QueueRepeat.ONE -> QueueRepeat.OFF
        },
    )

    sealed interface Advance {
        data class Play(val queue: WatchQueue) : Advance
        /** Fin de file sans répétition : l'appelant arrête proprement. */
        data object Finished : Advance
    }

    /** Élément suivant selon [repeat]; ne modifie rien d'autre. */
    fun advance(): Advance {
        if (entries.isEmpty()) return Advance.Finished
        if (repeat == QueueRepeat.ONE && currentIndex >= 0) return Advance.Play(this)
        val next = currentIndex + 1
        if (next <= entries.lastIndex) return Advance.Play(copy(currentIndex = next))
        return if (repeat == QueueRepeat.ALL) Advance.Play(copy(currentIndex = 0))
        else Advance.Finished
    }

    fun previous(): WatchQueue =
        if (currentIndex > 0) copy(currentIndex = currentIndex - 1) else this

    fun jumpTo(index: Int): WatchQueue =
        if (index in entries.indices) copy(currentIndex = index) else this

    /**
     * Élagage « nettoyage de file » (idée de référence `APQueueCleanupAlgorithm`) :
     * retire les éléments déjà vus avant le courant, jamais le courant,
     * jamais la suite non vue. Retourne aussi les ids retirés pour l'undo.
     */
    fun pruneWatchedBeforeCurrent(watchedIds: Set<String>): Pair<WatchQueue, List<String>> {
        if (currentIndex <= 0) return this to emptyList()
        val removed = entries.take(currentIndex).filter { it.id in watchedIds }.map { it.id }
        if (removed.isEmpty()) return this to emptyList()
        val kept = entries.filterIndexed { i, e -> i >= currentIndex || e.id !in watchedIds }
        val curId = current?.id
        return copy(
            entries = kept,
            currentIndex = kept.indexOfFirst { it.id == curId },
        ) to removed
    }
}

/**
 * Codec texte stable pour persister la file (préférences/fichier local).
 * Format propre à EndlessSea, versionné, champs échappés — aucun format
 * étranger. Les titres sont conservés pour un affichage hors-ligne.
 */
object WatchQueueCodec {
    private const val HEADER = "ESQUEUE1"

    fun encode(queue: WatchQueue): String {
        val sb = StringBuilder(HEADER)
        sb.append('\n').append(queue.currentIndex)
            .append('|').append(queue.repeat.name)
            .append('|').append(if (queue.shuffled) "1" else "0")
        sb.append('\n').append(queue.originalOrder.joinToString(",") { esc(it) })
        for (e in queue.entries) {
            sb.append('\n')
                .append(esc(e.id)).append('|')
                .append(esc(e.titleId)).append('|')
                .append(esc(e.title)).append('|')
                .append(esc(e.episodeLabel ?: "")).append('|')
                .append(e.durationMs?.toString() ?: "").append('|')
                .append(e.addedAtMs).append('|')
                .append(esc(e.origin))
        }
        return sb.toString()
    }

    fun decode(text: String): WatchQueue? {
        val lines = text.lines()
        if (lines.firstOrNull() != HEADER || lines.size < 3) return null
        val meta = lines[1].split('|')
        if (meta.size != 3) return null
        val entries = lines.drop(3).filter { it.isNotEmpty() }.mapNotNull { line ->
            val f = splitEscaped(line)
            if (f.size != 7) return@mapNotNull null
            QueueEntry(
                id = f[0], titleId = f[1], title = f[2],
                episodeLabel = f[3].ifEmpty { null },
                durationMs = f[4].toLongOrNull(),
                addedAtMs = f[5].toLongOrNull() ?: 0L,
                origin = f[6].ifEmpty { "manual" },
            )
        }
        val current = meta[0].toIntOrNull() ?: -1
        return WatchQueue(
            entries = entries,
            currentIndex = if (entries.isEmpty()) -1 else current.coerceIn(-1, entries.lastIndex),
            repeat = QueueRepeat.entries.firstOrNull { it.name == meta[1] } ?: QueueRepeat.OFF,
            shuffled = meta[2] == "1",
            originalOrder = if (lines[2].isEmpty()) emptyList()
            else lines[2].split(',').map { unesc(it) },
        )
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n").replace(",", "\\c")

    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    'p' -> sb.append('|'); 'n' -> sb.append('\n')
                    'c' -> sb.append(','); '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(s[i]); i++
            }
        }
        return sb.toString()
    }

    private fun splitEscaped(line: String): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < line.length) {
            when {
                line[i] == '\\' && i + 1 < line.length -> {
                    cur.append(line[i]); cur.append(line[i + 1]); i += 2
                }
                line[i] == '|' -> { parts += unesc(cur.toString()); cur.clear(); i++ }
                else -> { cur.append(line[i]); i++ }
            }
        }
        parts += unesc(cur.toString())
        return parts
    }
}
