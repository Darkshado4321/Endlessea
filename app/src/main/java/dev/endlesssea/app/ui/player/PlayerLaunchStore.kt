package dev.endlesssea.app.ui.player

import dev.endlesssea.extensions.api.model.VideoLink
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Canal mémoire Détails → PlayerActivity : évite de sérialiser les liens vidéo
 * dans les extras d'Intent (headers, sous-titres…). Processus unique : suffisant.
 */
object PlayerLaunchStore {

    data class Launch(
        val title: String = "",
        val mediaId: String? = null,
        val episodeId: String? = null,
        val links: List<VideoLink> = emptyList(),
        val startIndex: Int = 0,
        /** Lecture privée capturée au lancement (voir [privateWatch]). */
        val privateWatch: Boolean = false,
        /**
         * Tranche 14-J : affiche / fond du titre, pour la couleur
         * dynamique du lecteur. Optionnels : sans eux, le lecteur hérite
         * de la palette déjà déclarée par la fiche. À renseigner par les
         * écrans de lancement (coordinateur) ; aucun contenu par défaut.
         */
        val posterUrl: String? = null,
        val backdropUrl: String? = null,
        /** §tranche15-E : reprise imposée par la source (serveur personnel). */
        val startPositionMs: Long = 0L,
    )

    /** §marqueurs intro/outro (§bibliothèque-locale) : plages à sauter, en secondes. */
    data class SkipMarkers(
        val introStartSec: Int? = null,
        val introEndSec: Int? = null,
        val outroStartSec: Int? = null,
    ) {
        val hasAny: Boolean get() = introStartSec != null || outroStartSec != null
    }

    /**
     * §épisode-suivant : élément de la file de lecture. Les liens peuvent être
     * vides pour un épisode pas encore résolu — le lecteur appelle alors
     * [resolver] au moment de passer dessus.
     */
    data class QueueItem(
        val title: String,
        val episodeId: String?,
        val links: List<VideoLink> = emptyList(),
        val thumbnailUrl: String? = null,
        val season: Int? = null,
        val episodeNumber: Float? = null,
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val watched: Boolean = false,
        val downloaded: Boolean = false,
        val mediaId: String? = null,
        val markers: SkipMarkers = SkipMarkers(),
    )

    @Volatile var queue: List<QueueItem> = emptyList()
        private set

    @Volatile var queueIndex: Int = -1

    /** Résolveur de liens à la demande (posé par l'écran Détails, même processus). */
    @Volatile var resolver: (suspend (String) -> List<VideoLink>)? = null

    @Synchronized
    fun setQueue(items: List<QueueItem>, index: Int) {
        queue = items
        queueIndex = index.takeIf { it in items.indices } ?: -1
    }

    @Volatile var pending: Launch = Launch()
        private set

    data class CandidateUpdate(
        val mediaId: String?,
        val episodeId: String?,
        val links: List<VideoLink>,
    )
    private val _candidateUpdates = MutableSharedFlow<CandidateUpdate>(extraBufferCapacity = 8)
    val candidateUpdates = _candidateUpdates.asSharedFlow()

    /** Ajoute les flux vérifiés arrivés après le démarrage du premier candidat. */
    @Synchronized
    fun offerCandidates(mediaId: String?, episodeId: String?, links: List<VideoLink>) {
        if (links.isEmpty()) return
        fun merged(before: List<VideoLink>) = (before + links).distinctBy { Triple(it.url, it.audioLang, it.quality) }
        if (pending.mediaId == mediaId && pending.episodeId == episodeId) {
            pending = pending.copy(links = merged(pending.links))
        }
        val index = queue.indexOfFirst { it.mediaId == mediaId && it.episodeId == episodeId }
        if (index >= 0) {
            queue = queue.toMutableList().also { items ->
                items[index] = items[index].copy(links = merged(items[index].links))
            }
        }
        _candidateUpdates.tryEmit(CandidateUpdate(mediaId, episodeId, links))
    }
    /**
     * Lecture qui ne doit ni remplir l'historique ni pousser un tracker.
     *
     * Le drapeau est **collant**: une fois posé à `true`, une affectation
     * ultérieure à `false` ne l'efface pas. Raison : le chemin « lecture
     * privée » de la fiche pose `true` puis délègue au chemin normal, qui
     * réaffecte la préférence globale (souvent `false`) avant le lancement —
     * la lecture privée était donc enregistrée dans l'historique. Mieux
     * vaut une session non enregistrée à tort qu'une session privée
     * enregistrée. Le drapeau est capturé dans [Launch.privateWatch] par
     * [set] puis effacé ; [consumePrivate] reste pour les anciens appelants.
     */
    @Volatile private var privateWatchBacking: Boolean = false
    var privateWatch: Boolean
        get() = privateWatchBacking
        set(value) {
            if (value) privateWatchBacking = true
        }

    @Synchronized
    fun consumePrivate(): Boolean = privateWatchBacking.also { privateWatchBacking = false }
    @Volatile private var hasPendingLaunch: Boolean = false

    @Synchronized
    fun set(
        title: String, mediaId: String?, episodeId: String?,
        links: List<VideoLink>, startIndex: Int,
        markers: SkipMarkers = SkipMarkers(),
        posterUrl: String? = null,
        backdropUrl: String? = null,
        startPositionMs: Long = 0L,
    ) {
        // Never reuse an unrelated playlist from an earlier playback session.
        val matchingIndex = queue.indexOfFirst { episodeId != null && it.episodeId == episodeId && it.mediaId == mediaId }
        if (matchingIndex >= 0) {
            queueIndex = matchingIndex
            // L'élément de file doit porter les liens/marqueurs frais du
            // lancement : sinon revenir sur cet épisode (précédent/suivant)
            // retombait sur des liens vides ou périmés quand aucun
            // résolveur n'est posé (téléchargés, bibliothèque locale).
            if (links.isNotEmpty() || markers.hasAny) {
                queue = queue.toMutableList().also { items ->
                    val item = items[matchingIndex]
                    items[matchingIndex] = item.copy(
                        title = title.ifBlank { item.title },
                        links = if (links.isNotEmpty()) links else item.links,
                        markers = if (markers.hasAny) markers else item.markers,
                    )
                }
            }
        } else {
            setQueue(listOf(QueueItem(title, episodeId, links, mediaId = mediaId, markers = markers)), 0)
            resolver = null
        }
        pending = Launch(
            title, mediaId, episodeId, links, startIndex,
            privateWatch = consumePrivate(),
            posterUrl = posterUrl, backdropUrl = backdropUrl,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
        )
        hasPendingLaunch = true
        lastMarkers = markers
    }

    /** Derniers marqueurs fournis (lue par PlayerScreen ; non effacés par consume). */
    @Volatile var lastMarkers: SkipMarkers = SkipMarkers()
        private set

    fun updateMarkers(markers: SkipMarkers) { lastMarkers = markers }

    /** Null means no launch was issued ; a blank Launch is not confused with an absent request. */
    @Synchronized
    fun consumePending(): Launch? {
        if (!hasPendingLaunch) return null
        hasPendingLaunch = false
        return pending.also { pending = Launch() }
    }

    /** Compatibility accessor for tests/callers that want an empty sentinel. */
    fun consume(): Launch = consumePending() ?: Launch()

    @Synchronized
    fun hasPendingLaunch(): Boolean = hasPendingLaunch

    /**
     * Fin de session lecteur : libère la file et surtout le résolveur, qui
     * capture l'écran Détails (ViewModel + épisodes) pour toute la vie du
     * processus sinon. Un lancement déjà en attente (double lancement
     * pendant la fermeture) est préservé : c'est la prochaine session.
     */
    @Synchronized
    fun clearSession() {
        if (hasPendingLaunch) return
        queue = emptyList()
        queueIndex = -1
        resolver = null
        lastMarkers = SkipMarkers()
    }
}
