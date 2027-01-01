package dev.endlesssea.app.ui.library

import dev.endlesssea.data.db.EpisodeEntity
import dev.endlesssea.data.db.LibraryEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import dev.endlesssea.data.db.WatchHistoryEntity

/**
 * §p6-bibliotheque (ES-133/203) — migration de source choisie par
 * l'utilisateur : le même titre existe sur une autre source déjà présente
 * (aucune nouvelle source), on y déplace l'entrée de bibliothèque.
 *
 * Règles, jamais d'écrasement silencieux :
 *  - progression : les lignes d'historique sont copiées vers les épisodes
 *    de la cible appariés par (saison, numéro) ; les épisodes sans
 *    correspondance restent sur l'ancienne fiche et sont **signalés**,
 *    jamais supprimés ;
 *  - catégories : l'entrée de bibliothèque suit (favori, statut, date
 *    d'ajout conservés ; fusion OU/plus riche si la cible y est déjà) et
 *    les catégories personnalisées remplacent l'ancien id par le nouveau ;
 *  - téléchargements : les fichiers ne bougent pas et restent rattachés à
 *    l'ancienne fiche ; leur nombre est signalé dans l'aperçu ;
 *  - suivi : le lien tracker ne suit que si la cible n'en a pas ; sinon le
 *    conflit est signalé et le lien de la cible est conservé.
 *
 * Logique pure : [plan] décide, le ViewModel exécute.
 */
object SourceMigration {

    data class Plan(
        val fromMediaId: String,
        val toMediaId: String,
        /** Historique copié vers la cible (épisodes appariés). */
        val historyToCopy: List<WatchHistoryEntity>,
        /** Épisodes vus sans correspondance sur la cible : conservés, signalés. */
        val unmatchedHistoryCount: Int,
        /** Entrée de bibliothèque résultante pour la cible (null si absente à l'origine). */
        val libraryEntry: LibraryEntity?,
        val targetAlreadyInLibrary: Boolean,
        /** Lien tracker à déplacer, ou null (absent ou conflit signalé). */
        val trackerLinkToMove: TrackerLinkEntity?,
        val trackerConflict: Boolean,
        /** Téléchargements rattachés à l'ancienne fiche : signalés, non déplacés. */
        val downloadsSignaled: Int,
    ) {
        fun summary(): String = buildString {
            append("${historyToCopy.size} progression(s) déplacée(s)")
            if (unmatchedHistoryCount > 0) {
                append(" · $unmatchedHistoryCount sans correspondance (conservée(s) sur l'ancienne fiche)")
            }
            if (targetAlreadyInLibrary) append(" · cible déjà en bibliothèque (fusion)")
            if (trackerConflict) append(" · suivi déjà présent sur la cible (conservé)")
            else if (trackerLinkToMove != null) append(" · suivi déplacé")
            if (downloadsSignaled > 0) {
                append(" · $downloadsSignaled téléchargement(s) restent sur l'ancienne fiche")
            }
        }
    }

    fun plan(
        fromMediaId: String,
        toMediaId: String,
        profileId: String,
        fromEpisodes: List<EpisodeEntity>,
        toEpisodes: List<EpisodeEntity>,
        history: List<WatchHistoryEntity>,
        fromLibrary: LibraryEntity?,
        toLibrary: LibraryEntity?,
        fromTrackerLink: TrackerLinkEntity?,
        toTrackerLink: TrackerLinkEntity?,
        downloadsCount: Int,
    ): Plan {
        require(fromMediaId != toMediaId) { "Source identique : rien à migrer" }
        val fromById = fromEpisodes.associateBy { it.id }
        val toBySeasonNumber = toEpisodes.associateBy { it.season to it.number }
        val copied = mutableListOf<WatchHistoryEntity>()
        var unmatched = 0
        history.filter { it.mediaId == fromMediaId && it.profileId == profileId }
            .forEach { row ->
                val episode = fromById[row.episodeId]
                val target = episode?.let { toBySeasonNumber[it.season to it.number] }
                if (target == null) {
                    unmatched++
                } else {
                    copied += row.copy(episodeId = target.id, mediaId = toMediaId)
                }
            }

        val libraryEntry = when {
            fromLibrary == null -> toLibrary
            toLibrary == null -> fromLibrary.copy(mediaId = toMediaId)
            else -> toLibrary.copy(
                favorite = toLibrary.favorite || fromLibrary.favorite,
                addedAt = minOf(toLibrary.addedAt, fromLibrary.addedAt),
                status = richerStatus(toLibrary.status, fromLibrary.status),
                customGenresJson = toLibrary.customGenresJson ?: fromLibrary.customGenresJson,
            )
        }

        val trackerConflict = fromTrackerLink != null && toTrackerLink != null &&
            fromTrackerLink.service != toTrackerLink.service
        val trackerToMove = when {
            fromTrackerLink == null -> null
            toTrackerLink == null -> fromTrackerLink.copy(mediaId = toMediaId)
            // Même service : on garde le lien cible, progression max relevée
            // par l'exécutant si besoin ; pas un conflit.
            else -> null
        }

        return Plan(
            fromMediaId = fromMediaId,
            toMediaId = toMediaId,
            historyToCopy = copied,
            unmatchedHistoryCount = unmatched,
            libraryEntry = libraryEntry,
            targetAlreadyInLibrary = toLibrary != null,
            trackerLinkToMove = trackerToMove,
            trackerConflict = trackerConflict,
            downloadsSignaled = downloadsCount.coerceAtLeast(0),
        )
    }

    fun richerStatus(a: String, b: String): String {
        fun rank(status: String): Int = when (status.uppercase()) {
            "COMPLETED" -> 5
            "WATCHING" -> 4
            "PAUSED" -> 3
            "PLANNING" -> 2
            "DROPPED" -> 1
            else -> 0
        }
        return if (rank(b) > rank(a)) b else a
    }

    /** Remplace l'id dans les membres d'une catégorie personnalisée. */
    fun remapCategoryMembers(
        members: List<String>,
        fromMediaId: String,
        toMediaId: String,
    ): List<String> =
        members.map { if (it == fromMediaId) toMediaId else it }.distinct()
}
