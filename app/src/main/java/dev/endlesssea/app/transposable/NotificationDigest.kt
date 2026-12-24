package dev.endlesssea.app.transposable

/**
 * §chantier-G — notifications de nouveaux épisodes en résumé (logique pure,
 * non branchée).
 *
 * Idées transposées : notification de mise à jour avec couverture et
 * regroupement, notifications du tracker regroupées,
 * catégories incluses/exclues pour les mises à jour. Ici : un
 * résumé unique plutôt qu'une notification par épisode, heures calmes,
 * déduplication de ce qui a déjà été signalé, priorité aux favoris.
 * Zéro télémétrie : tout est local, aucun service push.
 *
 * Hook parent : après une vérification de bibliothèque, passer les
 * nouveautés à [NotificationDigest.build]; si `shouldNotify`, publier
 * une notification groupée (couverture du premier titre) et mémoriser
 * `notifiedKeys` pour ne pas répéter.
 */

data class NewEpisodeNotice(
    val mediaId: String,
    val title: String,
    val episodeLabel: String,
    val categories: Set<String> = emptySet(),
    val favorite: Boolean = false,
    val coverUrl: String? = null,
    val discoveredAtMs: Long = 0L,
) {
    /** Clé de déduplication stable entre deux vérifications. */
    val key: String get() = "$mediaId|$episodeLabel"
}

data class NotificationPrefs(
    val enabled: Boolean = true,
    val includedCategories: Set<String> = emptySet(),   // vide = toutes
    val excludedCategories: Set<String> = emptySet(),
    val favoritesOnly: Boolean = false,
    /** Heures calmes locales [startHour, endHour), peut traverser minuit. */
    val quietStartHour: Int? = 23,
    val quietEndHour: Int? = 8,
    /** Au-delà, une seule notification résumé sans détail par titre. */
    val collapseThreshold: Int = 5,
    val maxTitlesListed: Int = 4,
)

data class NotificationDigestResult(
    val shouldNotify: Boolean,
    val deferredForQuietHours: Boolean,
    val title: String,
    val body: String,
    val coverUrl: String?,
    val titles: List<String>,
    val episodeCount: Int,
    val notifiedKeys: Set<String>,
)

object NotificationDigest {

    fun build(
        notices: List<NewEpisodeNotice>,
        prefs: NotificationPrefs = NotificationPrefs(),
        alreadyNotifiedKeys: Set<String> = emptySet(),
        localHour: Int,
    ): NotificationDigestResult {
        val empty = NotificationDigestResult(
            shouldNotify = false, deferredForQuietHours = false,
            title = "", body = "", coverUrl = null,
            titles = emptyList(), episodeCount = 0, notifiedKeys = emptySet(),
        )
        if (!prefs.enabled) return empty

        val fresh = notices
            .filter { it.key !in alreadyNotifiedKeys }
            .filter { !prefs.favoritesOnly || it.favorite }
            .filter {
                prefs.includedCategories.isEmpty() ||
                    it.categories.intersect(prefs.includedCategories).isNotEmpty()
            }
            .filter { it.categories.intersect(prefs.excludedCategories).isEmpty() }
            .distinctBy { it.key }
        if (fresh.isEmpty()) return empty

        if (inQuietHours(localHour, prefs.quietStartHour, prefs.quietEndHour)) {
            // Différé, pas perdu : les clés ne sont pas marquées notifiées.
            return empty.copy(deferredForQuietHours = true, episodeCount = fresh.size)
        }

        // Favoris d'abord, puis découverte la plus récente.
        val ordered = fresh.sortedWith(
            compareByDescending<NewEpisodeNotice> { it.favorite }
                .thenByDescending { it.discoveredAtMs },
        )
        val byTitle = ordered.groupBy { it.mediaId }
        val titles = byTitle.values
            .map { group -> group.first().title }
            .take(prefs.maxTitlesListed.coerceAtLeast(1))
        val episodeCount = ordered.size
        val titleCount = byTitle.size

        val title = when {
            episodeCount == 1 -> "Nouvel épisode"
            titleCount == 1 -> "$episodeCount nouveaux épisodes"
            else -> "Nouveaux épisodes pour $titleCount titres"
        }
        val body = if (episodeCount > prefs.collapseThreshold && titleCount > titles.size) {
            titles.joinToString(", ") + " et ${titleCount - titles.size} autres"
        } else {
            byTitle.values.joinToString("\n") { group ->
                val first = group.first()
                if (group.size == 1) "${first.title} — ${first.episodeLabel}"
                else "${first.title} — ${group.size} épisodes"
            }
        }
        return NotificationDigestResult(
            shouldNotify = true,
            deferredForQuietHours = false,
            title = title,
            body = body,
            coverUrl = ordered.firstNotNullOfOrNull { it.coverUrl },
            titles = titles,
            episodeCount = episodeCount,
            notifiedKeys = ordered.map { it.key }.toSet(),
        )
    }

    fun inQuietHours(hour: Int, startHour: Int?, endHour: Int?): Boolean {
        if (startHour == null || endHour == null || startHour == endHour) return false
        val h = ((hour % 24) + 24) % 24
        val start = ((startHour % 24) + 24) % 24
        val end = ((endHour % 24) + 24) % 24
        return if (start < end) h in start until end
        else h >= start || h < end
    }

    /** Purge les clés notifiées trop vieilles (borne mémoire/prefs). */
    fun pruneNotifiedKeys(keys: Map<String, Long>, nowMs: Long, maxAgeDays: Int = 60): Set<String> {
        val cutoff = nowMs - maxAgeDays.coerceAtLeast(1) * 86_400_000L
        return keys.filterValues { it >= cutoff }.keys
    }
}
