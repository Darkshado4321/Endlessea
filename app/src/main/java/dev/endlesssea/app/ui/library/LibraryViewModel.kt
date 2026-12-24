package dev.endlesssea.app.ui.library

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.MediaDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val category: String = "FAV",
    val items: List<SearchItemUi> = emptyList(),
    /** Stable workspace navigation ; compatible with existing stored category identifiers. */
    val navigation: LibraryNavigation = LibraryNavigation.restore(),
    /** Filtre watchlist §29 : ALL ou un statut de suivi. */
    val filterStatus: String = "ALL",
    /** Vidéos locales scannées sur les dossiers SAF choisis (multi-dossiers). */
    val localFiles: List<LocalVideoUi> = emptyList(),
    val folderMetadata: Map<String, dev.endlesssea.app.local.SeriesMeta> = emptyMap(),
    val localScanning: Boolean = false,
    /** §retour-visuel : texte de progression du scan. */
    val localScanLabel: String = "",
    /** Tic de recomposition quand une métadonnée locale change. */
    val localMetaTick: Int = 0,
    // ---- §telecharges-bibliotheque (conversation 7) : même un épisode isolé
    // téléchargé apparaît, regroupé en « série » virtuelle.
    val downloadedGroups: List<DownloadedGroupUi> = emptyList(),
    val downloadedEpisodes: List<DownloadedEpisodeUi> = emptyList(),
    // ---- §bibliotheque-sections (conversation 6)
    /** « Reprendre la lecture » : épisodes commencés, non terminés. */
    val continueWatching: List<ContinueCardUi> = emptyList(),
    /** « Récemment ajoutés » : derniers titres entrés dans la bibliothèque. */
    val recentlyAdded: List<SearchItemUi> = emptyList(),
    // ---- §multi-sources (conversation 6) : d'où vient le contenu
    /** ALL · DEVICE · SD · DOWNLOADS. */
    val sourceFilter: String = "ALL",
    /** ALL · WATCHING · COMPLETED — état de visionnage (onglets de la grille). */
    val watchFilter: String = "ALL",
    /** §p6 : dernier visionnage par média (tri « dernier vu », catégories dynamiques). */
    val lastWatchedById: Map<String, Long> = emptyMap(),
) {
    val onDeviceOnly: Boolean get() = navigation.onDeviceOnly
    val localMode: Boolean get() = navigation.area == LibraryArea.FOLDERS
    val downloadsOnly: Boolean get() = navigation.area == LibraryArea.DOWNLOADS
}

/** §multi-sources (conversation 6) : origine d'un contenu de la bibliothèque. */
object LibrarySource {
    const val ALL = "ALL"
    const val DEVICE = "DEVICE"
    const val SD = "SD"
    const val DOWNLOADS = "DOWNLOADS"

    fun label(id: String): String = when (id) {
        DEVICE -> "Mémoire interne"
        SD -> "Carte SD"
        DOWNLOADS -> "Téléchargements"
        else -> "Toutes sources"
    }
}

/**
 * §bibliotheque-sections (conversation 6) — carte « Reprendre » : miniature
 * 16:9, barre de progression, temps restant, horodatage (même langage visuel
 * que l'accueil, conversation 9).
 */
data class ContinueCardUi(
    val episodeId: String,
    val mediaId: String,
    val title: String,
    val thumbUrl: String?,
    val progress: Float,
    val remainingLabel: String,
    val updatedLabel: String,
)


/** Une « série » virtuelle construite à partir des fichiers téléchargés. */
data class DownloadedGroupUi(
    val key: String,
    val title: String,
    val posterUrl: String?,
    val episodeCount: Int,
    val totalBytes: Long,
    val lastAt: Long,
    /** §multi-sources : l'emplacement réel du fichier (carte SD ou interne). */
    val storageKind: String = LibrarySource.DOWNLOADS,
    val mediaId: String? = null,
    val mediaType: String = dev.endlesssea.app.local.LocalMediaType.OTHER,
) {
    val humanSize: String get() = dev.endlesssea.app.local.LocalVideos.humanSize(totalBytes)
    /** Carte de bibliothèque correspondante (clic → fiche du groupe). */
    fun toCard() = SearchItemUi(
        id = mediaId ?: "downloaded:$key",
        title = title,
        posterUrl = posterUrl,
        // §cartes-bibliotheque (conversation 6) : nombre d'épisodes + emplacement
        subtitle = (if (episodeCount > 1) "$episodeCount épisodes" else "1 épisode") +
            " · " + LibrarySource.label(storageKind),
    )
}

/** Un épisode téléchargé (lecture hors-ligne depuis l'appareil). */
data class DownloadedEpisodeUi(
    val groupKey: String,
    val uri: String,
    val fileName: String,
    val displayName: String,
    val episodeNumber: Int?,
    val sizeBytes: Long,
    val quality: String,
    val mediaId: String?,
    val episodeId: String?,
    /** §gestion : identifiant de la tâche — permet de supprimer le fichier. */
    val taskId: String = "",
    val season: Int? = null,
    val exactEpisodeNumber: Float? = null,
    val durationMs: Long = 0L,
    val thumbnailUrl: String? = null,
) {
    val humanSize: String get() = dev.endlesssea.app.local.LocalVideos.humanSize(sizeBytes)

    /** §multi-sources : l'épisode est-il sur la carte SD ? */
    val storageKind: String get() = when {
        !uri.startsWith("content://") -> LibrarySource.DEVICE
        uri.contains("primary", ignoreCase = true) -> LibrarySource.DEVICE
        else -> LibrarySource.SD
    }
}

/** Ligne UI d'une vidéo locale scannée (avec métadonnées éditées le cas échéant). */
data class LocalVideoUi(
    val uri: String,
    val name: String,
    /** §scan-par-dossier : dossier SAF contenant le fichier (regroupement par dossier). */
    val parentUri: String = "",
    val sizeBytes: Long,
    val durationMs: Long? = null,
    val customTitle: String? = null,
    val customCoverUri: String? = null,
    val introStartSec: Int? = null,
    val introEndSec: Int? = null,
    val outroStartSec: Int? = null,
    /** Explicit per-episode values ; null means the series-level value is inherited. */
    val episodeIntroStartSec: Int? = null,
    val episodeIntroEndSec: Int? = null,
    val episodeOutroStartSec: Int? = null,
    val matchedTitle: String? = null,
    val matchedSeason: Int? = null,
    val matchedNumber: Float? = null,
) {
    val displayName: String get() = customTitle ?: matchedTitle ?: name

    /** Nom lisible du dossier parent (« Animes/One Piece » → « One Piece »). */
    val folderName: String
        get() = android.net.Uri.decode(parentUri).substringAfterLast(':')
            .trimEnd('/').substringAfterLast('/').ifBlank { "Dossier" }
    val humanSize: String get() = dev.endlesssea.app.local.LocalVideos.humanSize(sizeBytes)
    val humanDuration: String get() = dev.endlesssea.app.local.LocalVideos.humanDuration(durationMs)

    /** §episodes-json : numéro d'épisode déduit du nom de fichier. */
    val episodeNumber: Int? get() = dev.endlesssea.app.local.LocalVideos.episodeNumber(name)

    /** §multi-sources (conversation 6) : interne ou carte SD (déduit du volume SAF). */
    val storageKind: String
        get() = when {
            !uri.startsWith("content://") -> LibrarySource.DEVICE
            uri.contains("primary", ignoreCase = true) -> LibrarySource.DEVICE
            else -> LibrarySource.SD
        }

    /** Titre lisible du fichier (numéro retiré) quand aucun titre perso n'existe. */
    val prettyName: String
        get() = customTitle
            ?: dev.endlesssea.app.local.LocalVideos.episodeTitleFromFileName(name).ifBlank { name }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryDao: LibraryDao,
    private val mediaDao: MediaDao,
    private val episodeDao: dev.endlesssea.data.db.EpisodeDao,
    private val downloadsDao: dev.endlesssea.data.db.DownloadsDao,
    private val historyDao: dev.endlesssea.data.db.WatchHistoryDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val savedStateHandle: androidx.lifecycle.SavedStateHandle,
    private val trackerDao: dev.endlesssea.data.db.TrackerDao,
    private val profileRepository: dev.endlesssea.app.profiles.ProfileRepository,
) : ViewModel() {

    /** §p6 : profil actif (tris/vues/verrous cloisonnés, accent, enfant). */
    val activeProfileId: StateFlow<String> = prefs.activeProfileId
    val activeProfile = profileRepository.observeActiveProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun profileExtras(profileId: String) = profileRepository.extras(profileId)

    /** Vérification du PIN pour le verrou de catégorie (ES-221). */
    fun profileRepositoryForLock() = profileRepository

    val localHistory = prefs.activeProfileId
        .flatMapLatest { historyDao.observeAll(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** §presentations-modulaires : presentation choisie pour la bibliotheque. */
    val librarySkin: StateFlow<String> = prefs.sectionSkins
        .map { it[dev.endlesssea.app.ui.skins.SectionSkins.SECTION_LIBRARY] ?: "shelf" }
        .stateIn(
            viewModelScope,
            kotlinx.coroutines.flow.SharingStarted.Eagerly,
            prefs.sectionSkins.value[dev.endlesssea.app.ui.skins.SectionSkins.SECTION_LIBRARY] ?: "shelf",
        )

    val forYouPlace = prefs.forYouPlace
    val dynamicCategoriesEnabled = prefs.dynamicCategoriesEnabled

    fun markLocalFolderWatched(folderUri: String, files: List<LocalVideoUi>) = safeLaunch {
        historyDao.upsertAll(files.map { file ->
            val old = historyDao.byEpisode(prefs.activeProfileId.value, file.uri)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = file.uri, mediaId = dev.endlesssea.app.local.LocalMediaIds.series(folderUri),
                positionMs = old?.positionMs ?: 0L, durationMs = file.durationMs ?: old?.durationMs ?: 0L,
                watched = true, profileId = prefs.activeProfileId.value,
            )
        })
    }

    fun markDownloadedWatched(files: List<DownloadedEpisodeUi>) = safeLaunch {
        historyDao.upsertAll(files.map { file ->
            val id = file.episodeId ?: file.uri
            val old = historyDao.byEpisode(prefs.activeProfileId.value, id)
            dev.endlesssea.data.db.WatchHistoryEntity(
                episodeId = id, mediaId = file.mediaId.orEmpty(), positionMs = old?.positionMs ?: 0L,
                durationMs = file.durationMs.takeIf { it > 0L } ?: old?.durationMs ?: 0L, watched = true,
                profileId = prefs.activeProfileId.value,
            )
        })
    }

    private val restoredNavigation = LibraryNavigation.restore(
        savedStateHandle["library.destination"], savedStateHandle["library.collection"],
        savedStateHandle["library.deviceOnly"] ?: false,
    )
    private val category = MutableStateFlow(restoredNavigation.collection)
    private val _uiState = MutableStateFlow(LibraryUiState(navigation = restoredNavigation))
    val uiState: StateFlow<LibraryUiState> = _uiState

    /** Dernière liste complète (avant filtrage) pour re-filtrer sans recharger. */
    private var rawItems: List<SearchItemUi> = emptyList()

    /** mediaId → statut watchlist (pour le filtre §29). */
    private var rawStatuses: Map<String, String> = emptyMap()

    /** mediaId → épisodes terminés / entamés (§multi-sources, conversation 6). */
    private var historyRows: List<dev.endlesssea.data.db.WatchHistoryEntity> = emptyList()
    private var rawStats: Map<String, dev.endlesssea.data.db.MediaWatchStat> = emptyMap()
    private var sharedMediaByKey: Map<String, dev.endlesssea.data.db.MediaEntity> = emptyMap()

    init {
        safeLaunch {
            // §profils : la grille se recharge aussi bien au changement d'onglet
            // qu'au changement de profil.
            category.combine(prefs.activeProfileId) { cat, profileId -> cat to profileId }
                .flatMapLatest { (cat, profileId) ->
                    when (cat) {
                        "ALL" -> libraryDao.observeAll(profileId)
                        "FAV" -> libraryDao.observeFavorites(profileId)
                        else -> libraryDao.observeByCategory(profileId, cat)
                    }.combine(mediaDao.observeLibraryMedia(profileId)) { entries, media ->
                        entries to media.associateBy { it.id }
                    }
                }
                .collect { (entries, mediaById) ->
                rawStatuses = entries.associate { it.mediaId to it.status }
                val allMedia = (mediaById.values + runCatching { mediaDao.recent(200).first() }.getOrDefault(emptyList()))
                sharedMediaByKey = allMedia
                    .filter { !it.id.startsWith("local:") && (!it.posterUrl.isNullOrBlank() || !it.customCoverUri.isNullOrBlank()) }
                    .associateBy { dev.endlesssea.core.util.FileNames.normalizedKey(it.customTitle ?: it.title) }
                // §bibliotheque-sections : « Récemment ajoutés » = ordre d'ajout réel
                // (LibraryEntity.addedAt), pas l'ordre alphabétique de la grille.
                val byAddedAt = entries.sortedByDescending { it.addedAt }
                val recentUi = byAddedAt.mapNotNull { entry ->
                    mediaById[entry.mediaId]?.let { media ->
                        SearchItemUi(
                            id = media.id,
                            title = media.customTitle ?: media.title,
                            posterUrl = media.customCoverUri ?: media.posterUrl,
                            bannerUrl = media.bannerUrl,
                            subtitle = media.type,
                            rating = media.rating,
                            year = media.year,
                            statusLabel = libraryStatusLabel(entry.status),
                            addedAt = entry.addedAt,
                            // §audit-13b : genres/type/source/langues
                            // existaient en base mais n'étaient jamais
                            // portés par les cartes : recherche genre:,
                            // catégories dynamiques et tris étaient aveugles.
                            genres = jsonStrings(media.genresJson),
                            type = runCatching {
                                dev.endlesssea.extensions.api.model.MediaType.valueOf(media.type)
                            }.getOrNull(),
                            sourcePkg = media.extensionId,
                            audioLangs = jsonStrings(media.languagesJson),
                            episodeCount = media.episodeCount,
                            favorite = entry.favorite,
                        )
                    }
                }.take(12)
                _uiState.value = _uiState.value.copy(recentlyAdded = recentUi)
                rawItems = entries.mapNotNull { entry ->
                    mediaById[entry.mediaId]?.let { media ->
                        SearchItemUi(
                            id = media.id,
                            title = media.customTitle ?: media.title,
                            posterUrl = media.customCoverUri ?: media.posterUrl,
                            bannerUrl = media.bannerUrl,
                            subtitle = media.type,
                            rating = media.rating,
                            year = media.year,
                            statusLabel = libraryStatusLabel(entry.status),
                            addedAt = entry.addedAt,
                            // §audit-13b : genres/type/source/langues
                            // existaient en base mais n'étaient jamais
                            // portés par les cartes : recherche genre:,
                            // catégories dynamiques et tris étaient aveugles.
                            genres = jsonStrings(media.genresJson),
                            type = runCatching {
                                dev.endlesssea.extensions.api.model.MediaType.valueOf(media.type)
                            }.getOrNull(),
                            sourcePkg = media.extensionId,
                            audioLangs = jsonStrings(media.languagesJson),
                        )
                    }
                }
                applyFilter()
            }
        }
        // §telecharges-bibliotheque : chaque fichier terminé rejoint la
        // bibliothèque — seul (« série » d'un épisode) ou rattaché à sa fiche.
        safeLaunch {
            downloadsDao.observeCompleted().collect { tasks -> buildDownloads(tasks) }
        }
        // §multi-sources : statistiques de visionnage (une requête groupée)
        safeLaunch {
            prefs.activeProfileId.flatMapLatest { historyDao.observeAll(it) }.collect { rows ->
                historyRows = rows
                rawStats = runCatching { historyDao.statsAll(prefs.activeProfileId.value) }
                    .getOrDefault(emptyList()).associateBy { it.mediaId }
                applyFilter()
            }
        }
        // §bibliotheque-sections : « Reprendre la lecture » (progression réelle,
        // < 95 % — un épisode presque fini n'encombre pas la rangée).
        safeLaunch {
            prefs.activeProfileId
                .flatMapLatest { historyDao.observeContinueWatching(it, 12) }
                .collect { entries -> buildContinue(entries) }
        }
    }

    /** §bibliotheque-sections : rangée « Reprendre la lecture ». */
    private suspend fun buildContinue(entries: List<dev.endlesssea.data.db.WatchHistoryEntity>) {
        val cards = entries.mapNotNull { entry ->
            val fraction = if (entry.durationMs > 0) {
                entry.positionMs.toFloat() / entry.durationMs
            } else 0f
            if (fraction >= 0.95f) return@mapNotNull null   // quasi terminé
            val media = mediaDao.byId(entry.mediaId)
            val episode = episodeDao.byId(entry.episodeId)
            val episodeLabel = episode?.let { ep ->
                buildString {
                    ep.season?.let { append("S$it ") }
                    if (ep.number.isFinite() && ep.number > 0f) append("E${ep.number.toString().removeSuffix(".0")} ")
                    append(ep.title?.takeIf { it.isNotBlank() } ?: "")
                }.trim()
            }.orEmpty()
            val remainingMs = (entry.durationMs - entry.positionMs).coerceAtLeast(0)
            ContinueCardUi(
                episodeId = entry.episodeId,
                mediaId = entry.mediaId,
                title = listOfNotNull(
                    media?.customTitle ?: media?.title,
                    episodeLabel.takeIf { it.isNotBlank() },
                ).joinToString(" · ").ifBlank {
                    if (entry.mediaId.startsWith("local:")) {
                        dev.endlesssea.app.local.LocalVideos.seriesMeta[entry.mediaId.removePrefix("local:")]?.title
                            ?: dev.endlesssea.app.local.LocalNames.pretty(entry.mediaId.removePrefix("local:"))
                    } else entry.episodeId
                },
                thumbUrl = media?.customCoverUri ?: media?.bannerUrl ?: media?.posterUrl
                    ?: entry.episodeId.takeIf { it.startsWith("content://") },
                progress = fraction.coerceIn(0f, 1f),
                remainingLabel = dev.endlesssea.app.local.LocalVideos.humanDuration(remainingMs) + " restantes",
                updatedLabel = humanSinceShort(entry.updatedAt),
            )
        }
        _uiState.value = _uiState.value.copy(continueWatching = cards)
        publishWidgetSnapshot(cards)
    }

    /**
     * §p6-widgets : instantané borné pour Reprendre / Nouveaux épisodes.
     * Profil avec PIN ou enfant = aucun titre publié (PIN respecté).
     */
    private suspend fun publishWidgetSnapshot(cards: List<ContinueCardUi>) {
        runCatching {
            val profileId = prefs.activeProfileId.value
            val profile = profileRepository.profile(profileId)
            val extras = profileRepository.extras(profileId)
            val protectedProfile =
                profile?.pinHash?.isNotEmpty() == true || extras.child
            val snapshot = dev.endlesssea.app.appwidget.WidgetSnapshot.Snapshot(
                profileId = profileId,
                profileName = profile?.name.orEmpty(),
                protectedProfile = protectedProfile,
                resume = cards.map { card ->
                    dev.endlesssea.app.appwidget.WidgetSnapshot.ResumeItem(
                        mediaId = card.mediaId,
                        title = card.title,
                        detail = card.remainingLabel,
                        progressPercent = (card.progress * 100).toInt().coerceIn(0, 100),
                    )
                },
                newEpisodes = _uiState.value.items
                    .filter { (it.unseenCount ?: 0) > 0 }
                    .sortedByDescending { it.unseenCount ?: 0 }
                    .map { item ->
                        dev.endlesssea.app.appwidget.WidgetSnapshot.NewEpisodeItem(
                            mediaId = item.id,
                            title = item.title,
                            unseenCount = item.unseenCount ?: 0,
                        )
                    },
                updatedAtMs = System.currentTimeMillis(),
            )
            dev.endlesssea.app.appwidget.WidgetSnapshot.publish(context, snapshot)
            dev.endlesssea.app.appwidget.WatchNextPublisher.publish(context, snapshot)
        }
    }

    /** Étiquette courte « il y a 2 h / hier / 3 j ». */
    private fun humanSinceShort(at: Long): String {
        val diff = System.currentTimeMillis() - at
        val min = diff / 60_000
        return when {
            min < 60 -> "il y a ${min.coerceAtLeast(1)} min"
            min < 24 * 60 -> "il y a ${min / 60} h"
            min < 48 * 60 -> "hier"
            else -> "il y a ${min / (24 * 60)} j"
        }
    }

    /**
     * Construit les « séries » de téléchargements (conversation 7) :
     *  · un épisode rattaché à une fiche (mediaId) → rejoint cette série ;
     *  · un épisode isolé → devient une série virtuelle d'un seul épisode,
     *    titrée d'après le dossier de téléchargement (`downloads/<Source>/<Série>/`).
     */
    private suspend fun buildDownloads(tasks: List<dev.endlesssea.data.db.DownloadTaskEntity>) {
        val episodes = tasks.mapNotNull { task ->
            val uri = task.targetUri.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val fileName = task.fileName.removeSuffix(".part")
            // Clé de regroupement : la fiche si connue, sinon le dossier parent
            // (displayPath = « Source/Série/fichier » → « Source/Série »).
            val key = task.mediaId?.takeIf { it.isNotBlank() }
                ?: task.displayPath.substringBeforeLast('/', "").ifBlank { "téléchargements" }
            val ep = task.episodeId?.let { episodeDao.byId(it) }
            DownloadedEpisodeUi(
                groupKey = key,
                uri = uri,
                fileName = fileName,
                displayName = ep?.title?.takeIf { it.isNotBlank() }
                    ?: dev.endlesssea.app.local.LocalVideos.episodeTitleFromFileName(fileName)
                        .ifBlank { dev.endlesssea.app.local.LocalNames.pretty(uri) },
                episodeNumber = dev.endlesssea.app.local.LocalVideos.episodeNumber(fileName),
                sizeBytes = task.totalBytes,
                quality = task.quality,
                mediaId = task.mediaId,
                episodeId = task.episodeId,
                taskId = task.id,
                season = ep?.season ?: dev.endlesssea.app.local.LocalVideos.episodeSeason(fileName),
                exactEpisodeNumber = ep?.number ?: dev.endlesssea.app.local.LocalVideos.episodeNumber(fileName)?.toFloat(),
                durationMs = ep?.durationMs ?: 0L, thumbnailUrl = ep?.thumbnailUrl,
            )
        }
        val groups = episodes.groupBy { it.groupKey }.map { (key, list) ->
            val media = list.firstNotNullOfOrNull { it.mediaId }?.let { mediaDao.byId(it) }
            DownloadedGroupUi(
                key = key, mediaId = media?.id,
                title = media?.customTitle?.takeIf { it.isNotBlank() }
                    ?: media?.title
                    ?: key.substringAfterLast('/').ifBlank { "Téléchargements" },
                posterUrl = media?.customCoverUri ?: media?.posterUrl,
                episodeCount = list.size,
                totalBytes = list.sumOf { it.sizeBytes },
                lastAt = tasks.filter { t -> list.any { it.fileName == t.fileName.removeSuffix(".part") } }
                    .maxOfOrNull { it.updatedAt } ?: 0L,
                // §bibliotheque-sources : « Carte SD » si le fichier final n'est pas
                // sur le volume interne (URI SAF non « primary »).
                storageKind = if (tasks.any {
                        list.any { e -> e.uri == it.targetUri } &&
                            it.targetUri.startsWith("content://") &&
                            !it.targetUri.contains("primary", true)
                    }
                ) LibrarySource.SD else LibrarySource.DOWNLOADS,
                mediaType = dev.endlesssea.app.local.LocalMediaType.normalize(
                    prefs.localFileMeta("downloaded:$key").mediaType ?: media?.type
                        ?: dev.endlesssea.app.local.LocalMediaType.infer(list.map { it.fileName }),
                ),
            )
        }.sortedByDescending { it.lastAt }
        _uiState.value = _uiState.value.copy(
            downloadedEpisodes = episodes,
            downloadedGroups = groups,
        )
    }

    /** One entry point for the new library shell ; the DAOs retain their existing identifiers. */
    fun navigate(destination: String) = updateNavigation(_uiState.value.navigation.select(destination))

    fun openArea(area: LibraryArea) = updateNavigation(_uiState.value.navigation.open(area))

    private fun updateNavigation(next: LibraryNavigation) {
        val previous = _uiState.value.navigation
        savedStateHandle["library.destination"] = next.destination
        savedStateHandle["library.collection"] = next.collection
        savedStateHandle["library.deviceOnly"] = next.deviceOnly
        _uiState.value = _uiState.value.copy(navigation = next)
        category.value = next.collection
        safeLaunch { applyFilter() }
        if (next.area == LibraryArea.FOLDERS && previous.destination != next.destination) scanLocal()
    }

    // ------------------------------------------------ §multi-sources (conversation 6)

    // ------------------------------------------------ §netto-automatique (conversation 10)

    /** Délai de purge des téléchargements terminés (jours, 0 = jamais). */
    val autoCleanDays: StateFlow<Int> = prefs.downloadAutoCleanDays
    fun setAutoCleanDays(days: Int) = prefs.setDownloadAutoCleanDays(days)

    /**
     * §nettoyage : supprime tout de suite les fichiers terminés au-delà du délai.
     * Renvoie un compte rendu lisible (« 3 fichiers · 1.2 Go libérés ») ; sans
     * délai configuré, la vérification reste possible (c'est un bouton, pas une
     * suppression surprise).
     */
    fun cleanNow(onResult: (String) -> Unit) {
        val days = prefs.downloadAutoCleanDays.value
        // §audit-13b CRITIQUE : délai « jamais » (0) supprimait TOUS les
        // téléchargements terminés (cutoff = MAX_VALUE) depuis un bouton
        // libellé « Vérifier / calculer l'espace ». Sans délai : bilan
        // seul, aucune suppression.
        if (days <= 0) {
            viewModelScope.launch {
                val message = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val tasks = downloadsDao.completedOlderThan(Long.MAX_VALUE)
                        val bytes = tasks.sumOf { it.totalBytes }
                        "aucun délai : rien supprimé · ${tasks.size} fichier(s) · " +
                            dev.endlesssea.app.local.LocalVideos.humanSize(bytes)
                    }.getOrDefault("aucun délai : rien supprimé")
                }
                onResult(message)
            }
            return
        }
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        // La suppression touche la base et le ContentResolver : elle ne doit
        // jamais se faire sur le fil principal (un runBlocking figeait l'écran
        // le temps du balayage).
        viewModelScope.launch {
            val message = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val pinned = dev.endlesssea.app.max13d.Max13dStore
                        .readPinnedIds(context)
                    val tasks = downloadsDao.completedOlderThan(cutoff)
                        .filter { it.id !in pinned }
                    var bytes = 0L
                    var freed = 0
                    tasks.forEach { task ->
                        val uris = listOf(task.targetUri) +
                            dev.endlesssea.core.subtitle
                                .decodeSidecars(task.subtitlesJson).map { it.url }
                        var allDeleted = true
                        uris.distinct().forEach { raw ->
                            val uri = android.net.Uri.parse(raw)
                            val ok = runCatching {
                                when (uri.scheme) {
                                    "content" -> context.contentResolver
                                        .delete(uri, null, null) > 0
                                    "file" -> java.io.File(uri.path ?: raw)
                                        .let { !it.exists() || it.delete() }
                                    else -> true
                                }
                            }.getOrDefault(false)
                            if (!ok) allDeleted = false
                        }
                        if (allDeleted) {
                            downloadsDao.delete(task.id)
                            bytes += task.totalBytes
                            freed++
                        }
                    }
                    if (freed == 0) "aucun fichier à supprimer"
                    else "$freed fichier(s) · " + dev.endlesssea.app.local.LocalVideos.humanSize(bytes) + " libérés"
                } catch (e: Exception) {
                    "erreur : ${e.message ?: "inconnue"}"
                }
            }
            onResult(message)
        }
    }

    /**
     * §gestion (conversation 7) : supprime un épisode téléchargé — le fichier
     * (SAF ou file://) ET la ligne en base, pour que l'espace soit réellement
     * récupéré et que la fiche/la bibliothèque se mettent à jour d'elles-mêmes.
     */
    fun deleteDownloadedEpisode(taskId: String, uri: String) {
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                if (uri.startsWith("content://")) {
                    context.contentResolver.delete(android.net.Uri.parse(uri), null, null)
                } else {
                    java.io.File(android.net.Uri.parse(uri).path ?: uri).delete()
                }
            }
            runCatching { downloadsDao.delete(taskId) }
        }
    }

    /** Épisodes d'un groupe (écran « fiche » des téléchargements). */
    fun nextDownloaded(episodes: List<DownloadedEpisodeUi>): DownloadedEpisodeUi? =
        dev.endlesssea.app.ui.downloads.nextDownloadedEpisode(episodes, historyRows)

    fun downloadedEpisodesOf(key: String): List<DownloadedEpisodeUi> =
        _uiState.value.downloadedEpisodes.filter { it.groupKey == key }
            .sortedWith(
                compareBy({ it.season ?: 0 }, { it.exactEpisodeNumber ?: Float.MAX_VALUE }, { it.displayName.lowercase() }),
            )

    /** Save an editable type for a downloaded group, including standalone groups with no source ID. */
    fun saveDownloadedMediaType(key: String, mediaId: String?, mediaType: String) {
        val normalized = dev.endlesssea.app.local.LocalMediaType.normalize(mediaType)
        val preferenceKey = "downloaded:$key"
        val old = prefs.localFileMeta(preferenceKey)
        prefs.setLocalFileMeta(preferenceKey, old.copy(mediaType = normalized))
        _uiState.value = _uiState.value.copy(
            downloadedGroups = _uiState.value.downloadedGroups.map { group ->
                if (group.key == key) group.copy(mediaType = normalized) else group
            },
        )
        if (mediaId != null) safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            mediaDao.byId(mediaId)?.let { saved ->
                val ids = runCatching { org.json.JSONObject(saved.externalIdsJson) }
                    .getOrDefault(org.json.JSONObject())
                    .put("local_media_type", true)
                mediaDao.upsertAll(listOf(saved.copy(type = normalized, externalIdsJson = ids.toString())))
            }
        }
    }

    /** Re-applique le filtre courant sur les éléments bruts. */
    private suspend fun applyFilter() {
        val onDevice = _uiState.value.onDeviceOnly
        var shown = if (onDevice) {
            val ids = downloadsDao.completedMediaIds().toSet()
            rawItems.filter { it.id in ids }
        } else rawItems
        val st = _uiState.value.filterStatus
        if (st != "ALL") shown = shown.filter { (rawStatuses[it.id] ?: "NONE") == st }
        // §multi-sources (conversation 6) : onglets Tout / En cours / Terminé
        when (_uiState.value.watchFilter) {
            "WATCHING" -> shown = shown.filter { item ->
                val stat = rawStats[item.id] ?: return@filter false
                stat.watchedCount < stat.total || stat.watchedCount == 0
            }
            "COMPLETED" -> shown = shown.filter { item ->
                val stat = rawStats[item.id] ?: return@filter false
                stat.total > 0 && stat.watchedCount >= stat.total && stat.watchedCount > 0
            }
        }
        _uiState.value = _uiState.value.copy(
            category = category.value,
            lastWatchedById = historyRows.groupBy { it.mediaId }
                .mapValues { (_, rows) -> rows.maxOf { it.updatedAt } },
            items = shown.map { item ->
                // Non-vus exacts depuis les stats locales déjà chargées :
                // total connu seulement, jamais estimé.
                val stat = rawStats[item.id]
                item.copy(
                    progress = watchProgressFor(item.id),
                    // §tranche15-C : non-vus exacts seulement si le total
                    // d'épisodes est connu. Avant, « total » = lignes
                    // d'historique : un titre commencé affichait ses
                    // épisodes entamés non terminés comme « à voir ».
                    unseenCount = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                        .exactUnseen(item.episodeCount, stat?.watchedCount ?: 0),
                )
            },
        )
    }

    /** Voir [WatchProgress]: logique sortie d'ici pour etre testable. */
    private fun watchProgressFor(mediaId: String): Float? =
        WatchProgress.forMedia(historyRows, mediaId)

    fun setOnDeviceOnly(v: Boolean) = updateNavigation(_uiState.value.navigation.filterDeviceOnly(v))

    fun setFilterStatus(status: String) {
        _uiState.value = _uiState.value.copy(filterStatus = status)
        safeLaunch { applyFilter() }
    }

    /** §multi-sources : Toutes / Mémoire interne / Carte SD / Téléchargements. */
    fun setSourceFilter(id: String) { _uiState.value = _uiState.value.copy(sourceFilter = id) }

    /** §multi-sources : Tout / En cours / Terminé (état réel de visionnage). */
    fun setWatchFilter(id: String) {
        _uiState.value = _uiState.value.copy(watchFilter = id)
        safeLaunch { applyFilter() }
    }

    /** Sources réellement présentes (pour n'afficher que les puces utiles). */
    fun presentSources(): List<String> {
        val found = linkedSetOf<String>()
        if (_uiState.value.localFiles.isNotEmpty()) {
            _uiState.value.localFiles.forEach { found += it.storageKind }
        }
        if (_uiState.value.downloadedEpisodes.isNotEmpty()) found += LibrarySource.DOWNLOADS
        return found.toList()
    }

    /** §bibliothèque-locale : dossiers SAF choisis (pour chips + scan). */
    val dirs = prefs.localVideoDirs

    // ------------------------------------------------- vidéos locales §bibliothèque-locale

    init {
        safeLaunch {
            prefs.localVideoDirs.collect { if (_uiState.value.localMode) scanLocal() }
        }
        safeLaunch {
            prefs.localMetaTick.collect { tic ->
                _uiState.value = _uiState.value.copy(localMetaTick = tic)
            }
        }
    }

    /** Enregistre un nouvel arbre SAF et relance le scan. */
    fun addLocalDir(treeUri: String) {
        val cur = prefs.localVideoDirs.value
        if (treeUri !in cur) prefs.setLocalVideoDirs(cur + treeUri)
        scanLocal()
    }

    fun removeLocalDir(treeUri: String) {
        prefs.setLocalVideoDirs(prefs.localVideoDirs.value - treeUri)
        scanLocal()
    }

    /** Scan file names and metadata first. Durations are fetched only for visible episode rows. */
    private var scanJob: kotlinx.coroutines.Job? = null
    private val durationGate = kotlinx.coroutines.sync.Semaphore(3)
    private val durationPending = mutableSetOf<String>()

    private fun hasNetwork(): Boolean {
        val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** A cloud document provider blocks the scan until a radio connects. Local trees do not. */
    private fun cloudFolder(uri: String): Boolean {
        val auth = android.net.Uri.parse(uri).authority.orEmpty().lowercase()
        return listOf("docs", "drive", "skydrive", "dropbox", "onedrive", "box.com").any { auth.contains(it) }
    }

    fun scanLocal(): kotlinx.coroutines.Job {
        scanJob?.cancel()
        // §chantier-M : un échec de scan ne laisse plus « Analyse en
        // cours… » pour toujours — état libéré, cause dite, liste
        // précédente conservée.
        return safeLaunch(
            kotlinx.coroutines.Dispatchers.IO,
            onError = {
                _uiState.value = _uiState.value.copy(
                    localScanning = false,
                    localScanLabel = "Analyse interrompue : dossiers " +
                        "inaccessibles. Vérifiez les autorisations, puis réessayez.",
                )
            },
        ) {
        // §stockage-public : le dossier de stockage (téléchargements + localanime,
        // arborescence par série) est TOUJOURS scanné, en plus des dossiers ajoutés.
        val dirs = (
            prefs.localVideoDirs.value +
                listOfNotNull(prefs.storageRoot.value) +
                // §emplacement : les dossiers de téléchargement PRÉCÉDENTS restent
                // scannés, sinon changer d'emplacement faisait « disparaître »
                // tout ce qui avait déjà été téléchargé.
                prefs.storageHistory.value
            ).distinct()
        _uiState.value = _uiState.value.copy(
            localScanning = true, localScanLabel = "Analyse en cours…",
        )
        val known = _uiState.value.localFiles.associate { it.uri to it.durationMs }
        val metadataByUri = prefs.localFileMetadataSnapshot()
        val published = dev.endlesssea.app.local.LocalVideos.scanPublishedDownloads(context)
        val online = hasNetwork()
        val localDirs = dirs.filter { online || !cloudFolder(it) }
        if (localDirs.size < dirs.size) {
            _uiState.value = _uiState.value.copy(localScanLabel = "Dossiers en ligne ignorés hors connexion")
        }
        // Un fournisseur cloud peut rester bloqué dans sa requête tant qu'aucune
        // radio n'est connectée : chaque dossier est abandonné après 8 s pour que
        // la liste locale s'affiche quand même. Deux dossiers sont explorés à la
        // fois, et tout s'annule proprement si l'écran se ferme — l'ancien pool
        // de threads survivait à l'annulation du scan.
        val scanGate = kotlinx.coroutines.sync.Semaphore(2)
        val scanned = kotlinx.coroutines.coroutineScope {
            localDirs.map { dir ->
                async {
                    scanGate.withPermit {
                        kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                            runCatching {
                                dev.endlesssea.app.local.LocalVideos.scanAsync(
                                    context, dir, includeHidden = prefs.showHiddenFiles.value,
                                ) { folders, found, current ->
                                    _uiState.value = _uiState.value.copy(
                                        localScanLabel = "$folders dossiers · $found vidéos" +
                                            if (current.isNotBlank()) " · $current" else "",
                                    )
                                }
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                }
            }.awaitAll().flatten()
        }
        val files = (scanned + published)
            .distinctBy { it.uri }
            .sortedBy { it.displayName.lowercase() }
            .map { f ->
                val m = metadataByUri[f.uri] ?: dev.endlesssea.app.di.AppPrefs.LocalFileMeta()
                val seriesPrefs = metadataByUri["folder:${f.parentUri}"]
                    ?: dev.endlesssea.app.di.AppPrefs.LocalFileMeta()
                val series = dev.endlesssea.app.local.LocalVideos.seriesMeta[f.parentUri]
                    ?: dev.endlesssea.app.local.SeriesMeta()
                val effective = dev.endlesssea.app.local.resolveEpisodeSkipMarkers(
                    dev.endlesssea.app.local.SeriesSkipMarkers(m.introStartSec, m.introEndSec, m.outroStartSec),
                    dev.endlesssea.app.local.SeriesSkipMarkers(
                        dev.endlesssea.app.local.seriesMarkerValue(seriesPrefs.introStartSec, series.introStartSec),
                        dev.endlesssea.app.local.seriesMarkerValue(seriesPrefs.introEndSec, series.introEndSec),
                        dev.endlesssea.app.local.seriesMarkerValue(seriesPrefs.outroStartSec, series.outroStartSec),
                    ),
                )
                LocalVideoUi(
                    uri = f.uri,
                    name = dev.endlesssea.app.local.LocalNames.fileName(f.displayName)
                        .ifBlank { dev.endlesssea.app.local.LocalNames.fileName(f.uri) },
                    parentUri = f.parentUri,
                    sizeBytes = f.sizeBytes,
                    durationMs = known[f.uri],
                    customTitle = m.title, customCoverUri = m.coverUri,
                    introStartSec = effective.introStartSec, introEndSec = effective.introEndSec,
                    outroStartSec = effective.outroStartSec,
                    episodeIntroStartSec = m.introStartSec,
                    episodeIntroEndSec = m.introEndSec,
                    episodeOutroStartSec = m.outroStartSec,
                )
            }
        val folderMetadata = files.map { it.parentUri }.distinct().mapNotNull { folder ->
            mediaDao.byId(dev.endlesssea.app.local.LocalMediaIds.series(folder))?.let { saved ->
                fun strings(json: String): List<String> = runCatching {
                    val array = org.json.JSONArray(json)
                    (0 until array.length()).map { array.getString(it) }
                }.getOrDefault(emptyList())
                val series = dev.endlesssea.app.local.LocalVideos.seriesMeta[folder]
                    ?: dev.endlesssea.app.local.SeriesMeta()
                val folderPrefs = metadataByUri["folder:$folder"]
                    ?: dev.endlesssea.app.di.AppPrefs.LocalFileMeta()
                val manualType = runCatching {
                    org.json.JSONObject(saved.externalIdsJson).optBoolean("local_media_type", false)
                }.getOrDefault(false)
                val inferredType = dev.endlesssea.app.local.LocalMediaType.infer(
                    files.filter { it.parentUri == folder }.map { it.name },
                )
                folder to series.copy(
                    title = saved.customTitle ?: saved.title, description = saved.synopsis,
                    author = strings(saved.studiosJson).firstOrNull(), genres = strings(saved.genresJson),
                    coverUri = folderPrefs.coverUri ?: saved.customCoverUri ?: saved.posterUrl ?: series.coverUri,
                    mediaType = dev.endlesssea.app.local.LocalMediaType.normalize(
                        folderPrefs.mediaType ?: saved.type.takeIf { manualType } ?: series.mediaType ?: inferredType,
                    ),
                    introStartSec = dev.endlesssea.app.local.seriesMarkerValue(folderPrefs.introStartSec, series.introStartSec),
                    introEndSec = dev.endlesssea.app.local.seriesMarkerValue(folderPrefs.introEndSec, series.introEndSec),
                    outroStartSec = dev.endlesssea.app.local.seriesMarkerValue(folderPrefs.outroStartSec, series.outroStartSec),
                )
            }
        }.toMap()
        val matched = files.map { it.parentUri }.distinct().flatMap { folder ->
            episodeDao.ofMedia(dev.endlesssea.app.local.LocalMediaIds.series(folder)).first()
        }.associateBy { it.id }
        val enriched = files.map { file ->
            matched[file.uri]?.let { ep -> file.copy(matchedTitle = ep.title, matchedNumber = ep.number, matchedSeason = ep.season) } ?: file
        }
        _uiState.value = _uiState.value.copy(localFiles = enriched, folderMetadata = folderMetadata,
            localScanning = false, localScanLabel = "")
        dev.endlesssea.app.local.LocalLibraryCache.publish(enriched)

        }.also { scanJob = it }
    }

    /** Decode durations only for visible episode rows, never for every file in a 1,000-episode folder. */
    fun loadLocalDuration(uri: String) = safeLaunch {
        val file = (_uiState.value.localFiles + dev.endlesssea.app.local.LocalLibraryCache.files.value)
            .firstOrNull { it.uri == uri } ?: return@safeLaunch
        if (file.durationMs != null || !durationPending.add(uri)) return@safeLaunch
        try {
            val duration = durationGate.withPermit {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    dev.endlesssea.app.local.LocalVideos.durationMs(context, uri)
                }
            } ?: return@safeLaunch
            _uiState.value = _uiState.value.copy(localFiles = _uiState.value.localFiles.map {
                if (it.uri == uri) it.copy(durationMs = duration) else it
            })
            dev.endlesssea.app.local.LocalLibraryCache.publish(dev.endlesssea.app.local.LocalLibraryCache.files.value.map {
                if (it.uri == uri) it.copy(durationMs = duration) else it
            })
        } finally { durationPending.remove(uri) }
    }

    /** Persists only episode-owned markers ; empty marker fields inherit the series defaults. */
    fun saveLocalMeta(
        uri: String, title: String?, coverUri: String?,
        introStartSec: Int? = null, introEndSec: Int? = null, outroStartSec: Int? = null,
    ) {
        val existing = (_uiState.value.localFiles + dev.endlesssea.app.local.LocalLibraryCache.files.value)
            .firstOrNull { it.uri == uri }
        val old = prefs.localFileMeta(uri)
        prefs.setLocalFileMeta(uri, old.copy(
            title = title, coverUri = coverUri,
            introStartSec = introStartSec, introEndSec = introEndSec, outroStartSec = outroStartSec,
        ))
        existing?.parentUri?.takeIf { it.isNotBlank() }?.let {
            dev.endlesssea.app.ui.details.forgetLocalFollow(context, dev.endlesssea.app.local.LocalMediaIds.series(it))
        }
        val series = existing?.parentUri?.takeIf { it.isNotBlank() }?.let(::folderMetadata)
            ?: dev.endlesssea.app.local.SeriesMeta()
        val effective = dev.endlesssea.app.local.resolveEpisodeSkipMarkers(
            dev.endlesssea.app.local.SeriesSkipMarkers(introStartSec, introEndSec, outroStartSec),
            dev.endlesssea.app.local.SeriesSkipMarkers(series.introStartSec, series.introEndSec, series.outroStartSec),
        )
        fun update(file: LocalVideoUi) = file.copy(
            customTitle = title, customCoverUri = coverUri,
            introStartSec = effective.introStartSec, introEndSec = effective.introEndSec,
            outroStartSec = effective.outroStartSec,
            episodeIntroStartSec = introStartSec, episodeIntroEndSec = introEndSec,
            episodeOutroStartSec = outroStartSec,
        )
        _uiState.value = _uiState.value.copy(
            localFiles = _uiState.value.localFiles.map { if (it.uri == uri) update(it) else it },
            localMetaTick = _uiState.value.localMetaTick + 1,
        )
        dev.endlesssea.app.local.LocalLibraryCache.publish(
            dev.endlesssea.app.local.LocalLibraryCache.files.value.map { if (it.uri == uri) update(it) else it },
        )
    }

    fun folderCover(folderUri: String): String? = prefs.localFileMeta("folder:$folderUri").coverUri

    fun importFolderCover(folderUri: String, imageUri: String) = safeLaunch {
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val directory = java.io.File(context.filesDir, "local-covers").apply { mkdirs() }
            val target = java.io.File(directory, java.util.UUID.randomUUID().toString() + ".img")
            try {
                context.contentResolver.openInputStream(android.net.Uri.parse(imageUri))?.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 20L * 1024 * 1024) { "Image trop volumineuse (20 Mo maximum)" }
                            output.write(buffer, 0, count)
                        }
                        require(total > 0) { "Image vide" }
                    }
                } ?: error("Image inaccessible")
                Result.success(target.toURI().toString())
            } catch (error: Exception) { target.delete(); Result.failure<String>(error) }
        }
        result.onSuccess { cover ->
            val oldFolderMeta = prefs.localFileMeta("folder:$folderUri")
            prefs.setLocalFileMeta("folder:$folderUri", oldFolderMeta.copy(coverUri = cover))
            mediaDao.byId(dev.endlesssea.app.local.LocalMediaIds.series(folderUri))?.let { saved ->
                mediaDao.upsertAll(listOf(saved.copy(posterUrl = cover, customCoverUri = cover)))
            }
            _uiState.value = _uiState.value.copy(localMetaTick = _uiState.value.localMetaTick + 1,
                localScanLabel = "Couverture enregistrée dans l'application")
        }.onFailure { error ->
            _uiState.value = _uiState.value.copy(localScanLabel = error.message ?: "Import impossible")
        }
    }

    /** Saves series defaults separately ; explicit episode overrides are never rewritten. */
    fun saveFolderMeta(
        parentUri: String, coverUri: String?,
        introStartSec: Int? = null, introEndSec: Int? = null, outroStartSec: Int? = null,
    ) {
        val old = folderMetadata(parentUri)
        val next = old.copy(
            coverUri = coverUri ?: old.coverUri,
            introStartSec = introStartSec?.coerceAtLeast(0),
            introEndSec = introEndSec?.coerceAtLeast(0),
            outroStartSec = outroStartSec?.coerceAtLeast(0),
        )
        val key = "folder:$parentUri"
        val stored = prefs.localFileMeta(key)
        prefs.setLocalFileMeta(key, stored.copy(
            coverUri = coverUri ?: stored.coverUri,
            introStartSec = next.introStartSec ?: -1,
            introEndSec = next.introEndSec ?: -1,
            outroStartSec = next.outroStartSec ?: -1,
        ))
        dev.endlesssea.app.local.LocalVideos.seriesMeta[parentUri] = next
        val perEpisode = prefs.localFileMetadataSnapshot()
        val defaults = dev.endlesssea.app.local.SeriesSkipMarkers(
            next.introStartSec, next.introEndSec, next.outroStartSec,
        )
        fun inherit(file: LocalVideoUi): LocalVideoUi {
            val own = perEpisode[file.uri] ?: dev.endlesssea.app.di.AppPrefs.LocalFileMeta()
            val effective = dev.endlesssea.app.local.resolveEpisodeSkipMarkers(
                dev.endlesssea.app.local.SeriesSkipMarkers(own.introStartSec, own.introEndSec, own.outroStartSec), defaults,
            )
            return file.copy(
                introStartSec = effective.introStartSec, introEndSec = effective.introEndSec,
                outroStartSec = effective.outroStartSec,
                episodeIntroStartSec = own.introStartSec, episodeIntroEndSec = own.introEndSec,
                episodeOutroStartSec = own.outroStartSec,
            )
        }
        _uiState.value = _uiState.value.copy(
            folderMetadata = _uiState.value.folderMetadata + (parentUri to next),
            localFiles = _uiState.value.localFiles.map { if (it.parentUri == parentUri) inherit(it) else it },
            localMetaTick = _uiState.value.localMetaTick + 1,
            localScanLabel = "Repères de série enregistrés ; les repères propres aux épisodes sont conservés",
        )
        dev.endlesssea.app.local.LocalLibraryCache.publish(
            dev.endlesssea.app.local.LocalLibraryCache.files.value.map { if (it.parentUri == parentUri) inherit(it) else it },
        )
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val exported = dev.endlesssea.app.local.LocalVideos.writeSeriesMeta(
                context, parentUri, next.title, next.description, next.author, next.genres,
                next.introStartSec, next.introEndSec, next.outroStartSec, next.mediaType,
            )
            _uiState.value = _uiState.value.copy(
                localScanLabel = if (exported) "Repères de série enregistrés dans details.json"
                    else "Repères conservés dans l'application ; dossier non modifiable",
            )
        }
    }

    /**
     * §metadonnees-fichier (conversation 5) : écrit `details.json` DANS le dossier
     * de la série (titre, synopsis, auteur, genres). Le
     * scanner relit ce fichier à chaque scan — les métadonnées survivent donc à
     * une réinstallation et restent lisibles par d'autres applications.
     */
    fun folderMetadata(uri: String): dev.endlesssea.app.local.SeriesMeta {
        val base = _uiState.value.folderMetadata[uri]
            ?: dev.endlesssea.app.local.LocalVideos.seriesMeta[uri]
            ?: dev.endlesssea.app.local.SeriesMeta()
        val stored = prefs.localFileMeta("folder:$uri")
        return base.copy(
            coverUri = stored.coverUri ?: base.coverUri,
            mediaType = stored.mediaType?.let { dev.endlesssea.app.local.LocalMediaType.normalize(it) } ?: base.mediaType,
            introStartSec = dev.endlesssea.app.local.seriesMarkerValue(stored.introStartSec, base.introStartSec),
            introEndSec = dev.endlesssea.app.local.seriesMarkerValue(stored.introEndSec, base.introEndSec),
            outroStartSec = dev.endlesssea.app.local.seriesMarkerValue(stored.outroStartSec, base.outroStartSec),
        )
    }

    fun folderCards(files: List<LocalVideoUi> = _uiState.value.localFiles): List<SearchItemUi> {
        val managed = _uiState.value.downloadedEpisodes.map { it.uri }.toSet()
        val covers = prefs.localFileMetadataSnapshot()
        return indexFolders(files, managed, { it.uri }, { it.parentUri }).map { folder ->
            val meta = folderMetadata(folder.uri)
            val rawTitle = meta.title?.takeIf { it.isNotBlank() }
                ?: dev.endlesssea.app.local.LocalTitleGuess.forFolder(
                    folderName = folder.episodes.first().folderName,
                    fileNames = folder.episodes.map { it.name },
                )
            val shared = sharedMediaByKey[dev.endlesssea.core.util.FileNames.normalizedKey(rawTitle)]
            val resolvedPoster = covers["folder:${folder.uri}"]?.coverUri
                ?: meta.coverUri
                ?: shared?.customCoverUri
                ?: shared?.posterUrl
                ?: folder.episodes.firstNotNullOfOrNull { it.customCoverUri }
                ?: folder.episodes.first().uri
            SearchItemUi(
                id = "local-folder:${folder.uri}",
                title = meta.title?.takeIf { it.isNotBlank() } ?: shared?.customTitle ?: shared?.title ?: rawTitle,
                posterUrl = resolvedPoster,
                bannerUrl = shared?.bannerUrl,
                subtitle = when (folder.episodes.size) {
                    1 -> "Fichier local"
                    else -> "${folder.episodes.size} épisodes · Local"
                },
            )
        }.sortedBy { it.title.lowercase(java.util.Locale.ROOT) }
    }

    fun saveSeriesMeta(
        folderUri: String, title: String?, description: String? = null,
        author: String? = null, genres: List<String> = emptyList(),
        markerDefaults: dev.endlesssea.app.local.SeriesSkipMarkers? = null,
        mediaType: String? = null,
    ) = safeLaunch {
        val old = folderMetadata(folderUri)
        val metadata = old.copy(title = title?.trim()?.takeIf { it.isNotBlank() },
            description = description?.trim()?.takeIf { it.isNotBlank() },
            author = author?.trim()?.takeIf { it.isNotBlank() }, genres = genres,
            mediaType = mediaType?.let { dev.endlesssea.app.local.LocalMediaType.normalize(it) } ?: old.mediaType)
        val next = markerDefaults?.let { metadata.copy(
            introStartSec = it.introStartSec?.coerceAtLeast(0),
            introEndSec = it.introEndSec?.coerceAtLeast(0),
            outroStartSec = it.outroStartSec?.coerceAtLeast(0),
        ) } ?: metadata
        if (markerDefaults != null || mediaType != null) {
            val key = "folder:$folderUri"
            val savedMeta = prefs.localFileMeta(key)
            prefs.setLocalFileMeta(key, savedMeta.copy(
                introStartSec = if (markerDefaults != null) next.introStartSec ?: -1 else savedMeta.introStartSec,
                introEndSec = if (markerDefaults != null) next.introEndSec ?: -1 else savedMeta.introEndSec,
                outroStartSec = if (markerDefaults != null) next.outroStartSec ?: -1 else savedMeta.outroStartSec,
                mediaType = mediaType?.let { dev.endlesssea.app.local.LocalMediaType.normalize(it) } ?: savedMeta.mediaType,
            ))
        }
        val id = dev.endlesssea.app.local.LocalMediaIds.series(folderUri)
        val displayTitle = next.title ?: dev.endlesssea.app.local.LocalNames.pretty(folderUri)
        // Room is authoritative for edits even on read-only SAF folders. No episode title is rewritten.
        val previous = mediaDao.byId(id)
        val inferredType = dev.endlesssea.app.local.LocalMediaType.infer(
            (_uiState.value.localFiles + dev.endlesssea.app.local.LocalLibraryCache.folder(folderUri))
                .filter { it.parentUri == folderUri }.map { it.name },
        )
        val normalizedType = dev.endlesssea.app.local.LocalMediaType.normalize(
            mediaType ?: next.mediaType ?: previous?.type ?: inferredType,
        )
        val base = previous ?: dev.endlesssea.data.db.MediaEntity(
            id = id, extensionId = "local", type = normalizedType, title = displayTitle,
            titleKey = dev.endlesssea.core.util.FileNames.normalizedKey(displayTitle))
        val externalIds = runCatching { org.json.JSONObject(base.externalIdsJson) }
            .getOrDefault(org.json.JSONObject())
            .put("local_manual_meta", true)
            .apply { if (mediaType != null) put("local_media_type", true) }
        dev.endlesssea.app.ui.details.forgetLocalFollow(context, id)
        mediaDao.upsertAll(listOf(base.copy(
            type = normalizedType,
            customTitle = next.title, titleKey = dev.endlesssea.core.util.FileNames.normalizedKey(displayTitle),
            synopsis = next.description, posterUrl = folderCover(folderUri) ?: next.coverUri ?: base.posterUrl,
            genresJson = org.json.JSONArray(next.genres).toString(),
            studiosJson = org.json.JSONArray(listOfNotNull(next.author)).toString(),
            externalIdsJson = externalIds.toString(),
        )))
        val exported = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            dev.endlesssea.app.local.LocalVideos.writeSeriesMeta(context, folderUri, next.title,
                next.description, next.author, next.genres,
                next.introStartSec, next.introEndSec, next.outroStartSec, next.mediaType)
        }
        dev.endlesssea.app.local.LocalVideos.seriesMeta[folderUri] = next
        val perEpisode = prefs.localFileMetadataSnapshot()
        val defaults = dev.endlesssea.app.local.SeriesSkipMarkers(
            next.introStartSec, next.introEndSec, next.outroStartSec,
        )
        fun inherit(file: LocalVideoUi): LocalVideoUi {
            val own = perEpisode[file.uri] ?: dev.endlesssea.app.di.AppPrefs.LocalFileMeta()
            val effective = dev.endlesssea.app.local.resolveEpisodeSkipMarkers(
                dev.endlesssea.app.local.SeriesSkipMarkers(own.introStartSec, own.introEndSec, own.outroStartSec), defaults,
            )
            return file.copy(
                introStartSec = effective.introStartSec, introEndSec = effective.introEndSec,
                outroStartSec = effective.outroStartSec,
                episodeIntroStartSec = own.introStartSec, episodeIntroEndSec = own.introEndSec,
                episodeOutroStartSec = own.outroStartSec,
            )
        }
        _uiState.value = _uiState.value.copy(
            folderMetadata = _uiState.value.folderMetadata + (folderUri to next),
            localFiles = _uiState.value.localFiles.map { if (it.parentUri == folderUri) inherit(it) else it },
            localMetaTick = _uiState.value.localMetaTick + 1,
            localScanLabel = if (exported) "Métadonnées enregistrées dans l'app et details.json"
                else "Métadonnées enregistrées dans l'app ; dossier non modifiable",
        )
        dev.endlesssea.app.local.LocalLibraryCache.publish(
            dev.endlesssea.app.local.LocalLibraryCache.files.value.map { if (it.parentUri == folderUri) inherit(it) else it },
        )
    }

    /** §catégories-perso : catégories créées par l'utilisateur. */
    val localDirectories get() = prefs.localVideoDirs
    val customCategories: StateFlow<List<String>> = prefs.customCategories
    val categoryItemsTick: StateFlow<Int> = prefs.categoryItemsTick
    fun addCategory(name: String) = prefs.addCustomCategory(name)
    fun removeCategory(name: String) = prefs.removeCustomCategory(name)
    fun categoryItems(name: String): List<String> = prefs.categoryItems(name)

    /** §stockage : dossier racine  choisi par l'utilisateur. */
    val storageRoot: StateFlow<String?> = prefs.storageRoot
    fun setStorageRoot(uri: String?) { prefs.setStorageRoot(uri); scanLocal() }

    /** §affichage-dossiers : "folders" ou "flat". */
    val localFolderView: StateFlow<String> = prefs.localFolderView
    fun setLocalFolderView(v: String) { prefs.setLocalFolderView(v); }

    /** §fichiers-caches */
    val showHiddenFiles: StateFlow<Boolean> = prefs.showHiddenFiles
    fun setShowHiddenFiles(v: Boolean) { prefs.setShowHiddenFiles(v); scanLocal() }

    /** §bibliotheque-locale-fusion : afficher les vidéos locales dans la grille. */
    val mergeLocal: StateFlow<Boolean> = prefs.mergeLocalLibrary
    fun setMergeLocal(v: Boolean) {
        prefs.setMergeLocalLibrary(v)
        if (v) scanLocal()
    }
    fun setFolderCategory(name: String, folder: String, included: Boolean) {
        val episodes = (_uiState.value.localFiles + dev.endlesssea.app.local.LocalLibraryCache.folder(folder))
            .filter { it.parentUri == folder }.map { it.uri }.toSet()
        val marker = "folder:$folder"
        val rest = prefs.categoryItems(name).filter { it != marker && it !in episodes }
        prefs.setCategoryItems(name, if (included) rest + marker else rest)
    }

    fun toggleCategoryItem(name: String, item: String) = prefs.toggleCategoryItem(name, item)

    /** §métadonnées-éditées : titre/affiche perso sur une source (téléchargée ou non). */
    fun saveCustomMediaMeta(mediaId: String, title: String?, coverUri: String?) {
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            dev.endlesssea.app.ui.details.forgetLocalFollow(context, mediaId)
            mediaDao.setCustomMeta(
                mediaId,
                title?.takeIf { it.isNotBlank() },
                coverUri?.takeIf { it.isNotBlank() },
            )
            rawItems = rawItems.map {
                if (it.id == mediaId) {
                    it.copy(
                        title = title?.takeIf { t -> t.isNotBlank() } ?: it.title,
                        posterUrl = coverUri?.takeIf { c -> c.isNotBlank() } ?: it.posterUrl,
                    )
                } else {
                    it
                }
            }
            applyFilter()
        }
    }

    // ------------------------------------------------ §p6 migration de source

    data class MigrationCandidate(
        val mediaId: String,
        val title: String,
        val sourceLabel: String,
        val planSummary: String,
    )

    /**
     * Candidats de migration : autres fiches locales du même titre
     * normalisé (sources déjà présentes uniquement, aucune recherche
     * réseau, aucune nouvelle source), avec aperçu du plan.
     */
    suspend fun migrationCandidates(mediaId: String): List<MigrationCandidate> {
        val profileId = prefs.activeProfileId.value
        val origin = mediaDao.byId(mediaId) ?: return emptyList()
        val originKey = dev.endlesssea.data.backup.ForeignBackupImport
            .titleKey(origin.customTitle ?: origin.title)
        val fromEpisodes = episodeDao.ofMedia(mediaId).first()
        val fromLibrary = libraryDao.byMediaId(profileId, mediaId)
        val fromLink = trackerDao.link(mediaId)
        val downloads = downloadsDao.completedForMedia(mediaId).size
        // §balayage-I : candidats bornés en SQL (clé de titre indexée +
        // titres personnalisés) ; le filtrage exact ci-dessous est inchangé.
        return mediaDao.migrationCandidatesBounded(origin.titleKey)
            .filter { candidate ->
                candidate.id != mediaId &&
                    dev.endlesssea.data.backup.ForeignBackupImport.titleKey(
                        candidate.customTitle ?: candidate.title,
                    ) == originKey
            }
            .map { candidate ->
                val plan = SourceMigration.plan(
                    fromMediaId = mediaId,
                    toMediaId = candidate.id,
                    profileId = profileId,
                    fromEpisodes = fromEpisodes,
                    toEpisodes = episodeDao.ofMedia(candidate.id).first(),
                    history = historyRows,
                    fromLibrary = fromLibrary,
                    toLibrary = libraryDao.byMediaId(profileId, candidate.id),
                    fromTrackerLink = fromLink,
                    toTrackerLink = trackerDao.link(candidate.id),
                    downloadsCount = downloads,
                )
                MigrationCandidate(
                    mediaId = candidate.id,
                    title = candidate.customTitle ?: candidate.title,
                    sourceLabel = candidate.extensionId,
                    planSummary = plan.summary(),
                )
            }
    }

    /**
     * Exécute la migration choisie : progression copiée (épisodes appariés),
     * bibliothèque et catégories suivent, suivi déplacé si sans conflit,
     * téléchargements signalés non déplacés, ancienne entrée retirée
     * seulement après copie. Rend le compte rendu à afficher.
     */
    fun migrateSource(fromMediaId: String, toMediaId: String, onResult: (String) -> Unit) {
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val message = runCatching {
                val profileId = prefs.activeProfileId.value
                val plan = SourceMigration.plan(
                    fromMediaId = fromMediaId,
                    toMediaId = toMediaId,
                    profileId = profileId,
                    fromEpisodes = episodeDao.ofMedia(fromMediaId).first(),
                    toEpisodes = episodeDao.ofMedia(toMediaId).first(),
                    history = historyDao.all(profileId),
                    fromLibrary = libraryDao.byMediaId(profileId, fromMediaId),
                    toLibrary = libraryDao.byMediaId(profileId, toMediaId),
                    fromTrackerLink = trackerDao.link(fromMediaId),
                    toTrackerLink = trackerDao.link(toMediaId),
                    downloadsCount = downloadsDao.completedForMedia(fromMediaId).size,
                )
                if (plan.historyToCopy.isNotEmpty()) {
                    // Ne jamais écraser une progression cible plus avancée.
                    val existing = historyDao.all(profileId)
                        .filter { it.mediaId == toMediaId }
                        .associateBy { it.episodeId }
                    val toWrite = plan.historyToCopy.filter { row ->
                        val current = existing[row.episodeId]
                        current == null || row.updatedAt > current.updatedAt ||
                            (row.watched && !current.watched)
                    }
                    if (toWrite.isNotEmpty()) historyDao.upsertAll(toWrite)
                }
                plan.libraryEntry?.let { libraryDao.upsert(it) }
                prefs.customCategories.value.forEach { name ->
                    val members = prefs.categoryItems(name)
                    if (fromMediaId in members) {
                        prefs.setCategoryItems(
                            name,
                            SourceMigration.remapCategoryMembers(
                                members, fromMediaId, toMediaId,
                            ),
                        )
                    }
                }
                plan.trackerLinkToMove?.let { moved ->
                    trackerDao.upsertLink(moved)
                    trackerDao.deleteLink(fromMediaId)
                }
                if (plan.libraryEntry != null) {
                    libraryDao.remove(profileId, fromMediaId)
                }
                "Migration terminée : " + plan.summary()
            }.getOrElse { error ->
                "Migration impossible : ${error.message ?: "erreur inconnue"}"
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(message)
            }
        }
    }

    /**
     * §suppression-bibliotheque : retire un titre de la bibliotheque.
     *
     * Seule l'entree de bibliotheque part. L'historique de lecture, les
     * episodes deja telecharges et les fichiers sur l'appareil ne sont pas
     * touches : retirer une fiche d'une etagere ne doit pas effacer ce que
     * l'utilisateur possede.
     */
    /** Liste JSON de chaînes tolérante (genres/langues en base). */
    private fun jsonStrings(json: String): List<String> = runCatching {
        val array = org.json.JSONArray(json)
        (0 until array.length()).mapNotNull { array.optString(it).takeIf { v -> v.isNotBlank() } }
    }.getOrDefault(emptyList())

    /** §tranche15-C : actions en lot sur la sélection bibliothèque. */
    fun bulkSetFavorite(mediaIds: Collection<String>, favorite: Boolean) {
        if (mediaIds.isEmpty()) return
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val profileId = prefs.activeProfileId.value
            mediaIds.forEach { mediaId ->
                libraryDao.byMediaId(profileId, mediaId)?.let { entry ->
                    libraryDao.upsert(entry.copy(favorite = favorite))
                }
            }
            applyFilter()
        }
    }

    fun bulkSetStatus(mediaIds: Collection<String>, status: String) {
        if (mediaIds.isEmpty()) return
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val profileId = prefs.activeProfileId.value
            mediaIds.forEach { mediaId -> libraryDao.setStatus(profileId, mediaId, status) }
            applyFilter()
        }
    }

    fun bulkRemoveFromLibrary(mediaIds: Collection<String>) {
        if (mediaIds.isEmpty()) return
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            val profileId = prefs.activeProfileId.value
            mediaIds.forEach { mediaId -> libraryDao.remove(profileId, mediaId) }
            rawItems = rawItems.filterNot { it.id in mediaIds }
            applyFilter()
        }
    }

    /** Restaure des entrées retirées en lot (annulation). */
    fun bulkRestoreLibrary(entries: List<dev.endlesssea.data.db.LibraryEntity>) {
        if (entries.isEmpty()) return
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            libraryDao.upsertAll(entries)
            applyFilter()
        }
    }

    suspend fun libraryEntriesFor(mediaIds: Collection<String>):
        List<dev.endlesssea.data.db.LibraryEntity> {
        val profileId = prefs.activeProfileId.value
        return mediaIds.mapNotNull { libraryDao.byMediaId(profileId, it) }
    }

    fun removeFromLibrary(mediaId: String) {
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            libraryDao.remove(prefs.activeProfileId.value, mediaId)
            rawItems = rawItems.filterNot { it.id == mediaId }
            applyFilter()
        }
    }
}

/** Libellé de statut watchlist pour les badges/tris (données locales). */
internal fun libraryStatusLabel(status: String): String? = when (status) {
    "WISHLIST" -> "À regarder"
    "WATCHING" -> "En cours"
    "COMPLETED" -> "Terminé"
    "DROPPED" -> "Abandonné"
    else -> null
}
