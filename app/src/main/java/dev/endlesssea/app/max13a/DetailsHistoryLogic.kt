package dev.endlesssea.app.max13a

/**
 * §max13-A — fiche + historique : logiques pures originales.
 * Fiche : bilan de progression honnête (jamais de durée inventée : sans
 * durée connue, on dit « inconnu »). Historique : tris, filtres,
 * statistiques locales et annulation de suppression.
 */
object DetailsProgressLogic {

    data class Summary(
        val watched: Int,
        val total: Int,
        val remaining: Int,
        val percent: Int,
        /** Index (0-based) du prochain épisode non vu, null si terminé/inconnu. */
        val nextUnwatchedIndex: Int?,
        /** Minutes restantes estimées, null si aucune durée connue. */
        val remainingMinutes: Long?,
        /** Séances d'environ [sessionMinutes] pour terminer, null si inconnu. */
        val sessions: Int?,
        val milestoneFr: String,
    )

    fun summarize(
        episodeIds: List<String>,
        watchedIds: Set<String>,
        knownDurationsMinutes: List<Long> = emptyList(),
        sessionMinutes: Int = 60,
    ): Summary? {
        val ids = episodeIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return null
        val watched = ids.count { it in watchedIds }
        val remaining = ids.size - watched
        val percent = if (ids.isEmpty()) 0 else (watched * 100) / ids.size
        val next = ids.indexOfFirst { it !in watchedIds }.takeIf { it >= 0 }
        val usable = knownDurationsMinutes.filter { it in 1..600 }
        val remainingMinutes = if (remaining == 0) 0L
            else usable.takeIf { it.isNotEmpty() }?.let { durs ->
                val avg = durs.sum().toDouble() / durs.size
                Math.round(avg * remaining)
            }
        val sessions = remainingMinutes?.let { mins ->
            if (mins <= 0L) 0 else ((mins + sessionMinutes - 1) / sessionMinutes).toInt()
        }
        val milestone = when {
            remaining == 0 -> "Terminé"
            watched == 0 -> "Pas encore commencé"
            percent >= 75 -> "Plus que la dernière ligne droite"
            percent >= 50 -> "À mi-chemin passé"
            percent >= 25 -> "Bien lancé"
            else -> "Début de série"
        }
        return Summary(watched, ids.size, remaining, percent, next,
            remainingMinutes, sessions, milestone)
    }

    /** Libellé durée lisible, honnête sur l'inconnu. */
    fun remainingLabelFr(minutes: Long?): String = when {
        minutes == null -> "Durée restante inconnue"
        minutes <= 0L -> "Rien à rattraper"
        minutes < 60L -> "Environ $minutes min restantes"
        else -> {
            val h = minutes / 60; val m = minutes % 60
            if (m == 0L) "Environ $h h restantes"
            else "Environ $h h ${"%02d".format(m)} restantes"
        }
    }
}

object HistoryLogic {

    data class Entry(
        val episodeId: String,
        val mediaId: String,
        val title: String,
        val positionMs: Long,
        val durationMs: Long,
        val watched: Boolean,
        val updatedAtMs: Long,
    ) {
        val progress: Float
            get() = if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else 0f
        val remainingMs: Long
            get() = if (durationMs > positionMs) durationMs - positionMs else 0L
        val unfinished: Boolean get() = !watched && positionMs > 0L
    }

    enum class Sort(val labelFr: String) {
        RECENT("Récents"),
        OLDEST("Anciens"),
        TITLE("Titre A–Z"),
        PROGRESS("Progression"),
        REMAINING("Temps restant"),
    }

    fun sort(entries: List<Entry>, sort: Sort): List<Entry> = when (sort) {
        Sort.RECENT -> entries.sortedByDescending { it.updatedAtMs }
        Sort.OLDEST -> entries.sortedBy { it.updatedAtMs }
        Sort.TITLE -> entries.sortedWith(
            compareBy<Entry> { it.title.lowercase() }
                .thenByDescending { it.updatedAtMs },
        )
        Sort.PROGRESS -> entries.sortedByDescending { it.progress }
        Sort.REMAINING -> entries.sortedBy {
            if (it.remainingMs > 0L) it.remainingMs else Long.MAX_VALUE
        }
    }

    /**
     * Filtres type « trois états » transposés (étude des références,
     * aucun code repris) : inachevés seulement, terminés seulement,
     * presque finis (≥ 90 % mais pas vus — à finir ou à nettoyer).
     */
    enum class Focus(val labelFr: String) {
        ALL("Tout"),
        UNFINISHED("Inachevés"),
        ALMOST_DONE("Presque finis"),
        COMPLETED("Terminés"),
    }

    fun focus(entries: List<Entry>, focus: Focus): List<Entry> = when (focus) {
        Focus.ALL -> entries
        Focus.UNFINISHED -> entries.filter { it.unfinished }
        Focus.ALMOST_DONE -> entries.filter { !it.watched && it.progress >= 0.90f }
        Focus.COMPLETED -> entries.filter { it.watched || it.progress >= 0.95f }
    }

    data class Stats(
        val entries: Int,
        val series: Int,
        val completed: Int,
        val unfinished: Int,
        /** Temps réellement positionné (plafonné à la durée), en minutes. */
        val watchedMinutes: Long,
        val activeDays: Int,
        val completionPercent: Int,
        val topTitle: String?,
        val topTitleCount: Int,
    )

    fun stats(entries: List<Entry>, zoneOffsetMs: Long = 0L): Stats {
        if (entries.isEmpty()) {
            return Stats(0, 0, 0, 0, 0L, 0, 0, null, 0)
        }
        val watchedMs = entries.sumOf { e ->
            val cap = if (e.durationMs > 0L) e.durationMs else e.positionMs
            e.positionMs.coerceIn(0L, cap)
        }
        val days = entries.asSequence()
            .filter { it.updatedAtMs > 0L }
            .map { (it.updatedAtMs + zoneOffsetMs) / 86_400_000L }
            .distinct().count()
        val byTitle = entries.groupingBy { it.title.ifBlank { it.mediaId } }
            .eachCount()
        val top = byTitle.maxByOrNull { it.value }
        val completed = entries.count { it.watched || it.progress >= 0.95f }
        return Stats(
            entries = entries.size,
            series = entries.map { it.mediaId.ifBlank { it.episodeId } }
                .distinct().size,
            completed = completed,
            unfinished = entries.count { it.unfinished },
            watchedMinutes = watchedMs / 60_000L,
            activeDays = days,
            completionPercent = (completed * 100) / entries.size,
            topTitle = top?.key,
            topTitleCount = top?.value ?: 0,
        )
    }

    /** Sélection multiple : bascule bornée, jamais d'id vide. */
    fun toggleSelection(selected: Set<String>, id: String): Set<String> = when {
        id.isBlank() -> selected
        id in selected -> selected - id
        else -> selected + id
    }

    fun selectAllVisible(selected: Set<String>, visibleIds: List<String>): Set<String> =
        selected + visibleIds.filter { it.isNotBlank() }

    /**
     * Fenêtre d'annulation : une suppression reste annulable [windowMs],
     * ensuite l'instantané doit être jeté (pas de restauration fantôme).
     */
    fun undoStillValid(deletedAtMs: Long, nowMs: Long, windowMs: Long = 30_000L): Boolean =
        nowMs >= deletedAtMs && nowMs - deletedAtMs <= windowMs
}
