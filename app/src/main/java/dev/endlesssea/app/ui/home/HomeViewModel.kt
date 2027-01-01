package dev.endlesssea.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.data.db.LibraryDao
import dev.endlesssea.data.db.MediaDao
import dev.endlesssea.data.db.WatchHistoryDao
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.extensions.bySourcePriority
import javax.inject.Inject

/**
 * §carte-historique : une entrée « Reprendre la lecture » dessinée comme une
 * carte d'historique (conversation 9) — vignette 16:9, barre de progression,
 * épisode et temps restant, au lieu d'une affiche de série.
 */
data class ContinueItemUi(
    /** Cible du clic : id de fiche à reprendre, ou « local:<uri> » pour un fichier local. */
    val id: String,
    /** Identité stable de la fiche/dossier pour ouvrir sa page d'affiche. */
    val mediaId: String,
    /** Dernier épisode effectivement lu, utilisé pour reprendre ou supprimer l'entrée. */
    val episodeId: String,
    val title: String,
    val subtitle: String,
    val thumbUrl: String?,
    /** Progression 0f..1f. */
    val progress: Float,
    val remainingLabel: String,
    val watchedLabel: String,
    val isLocal: Boolean = false,
    /** A local file to frame-extract when no user-selected cover exists. */
    val localVideoUri: String? = null,
    val nextEpisodeLabel: String? = null,
    val nextPreloaded: Boolean = false,
)

data class HomeRowUi(
    val title: String,
    val items: List<SearchItemUi>,
    /** §accueil-multi : extension d'origine de la rangée (filtrage + icône). */
    val sourcePkg: String = "",
    val sourceName: String = "",
    val iconUrl: String? = null,
    /** §tout-voir : clé de catégorie à rouvrir en page complète. */
    val category: String = "main",
    /**
     * §accueil — nature déduite de ce que l'extension a réellement renvoyé
     * (animé, film, musique…). Permet de regrouper et de filtrer l'accueil
     * sans liste d'extensions codée en dur. Voir [HomeSectionKind].
     */
    val kind: HomeSectionKind = HomeSectionKind.OTHER,
    /** Horodatage conservé uniquement pour distinguer une rangée restaurée d'une rangée fraîche. */
    val snapshotAtMs: Long = 0L,
)

data class HomeUiState(
    val loading: Boolean = true,
    val continueWatching: List<ContinueItemUi> = emptyList(),
    val recent: List<SearchItemUi> = emptyList(),
    val favorites: List<SearchItemUi> = emptyList(),
    val remoteRows: List<HomeRowUi> = emptyList(),
    val localRows: List<HomeRowUi> = emptyList(),
    val bannerAutoScroll: Boolean = true,
    val extensionCount: Int = 0,
    /** §accueil-multi : sources chargées (pkg, nom, icône) + filtre actif (« ALL » ou « LOCAL »). */
    val sources: List<Triple<String, String, String?>> = emptyList(),
    val sourceFilter: String = "ALL",
    val pinned: List<SearchItemUi> = emptyList(),
    /** Sources encore servies depuis le dernier instantané local. */
    val cachedSourcePkgs: Set<String> = emptySet(),
    val catalogSnapshotAtMs: Long = 0L,
) {
    val featured: List<SearchItemUi> get() {
        val base = sourceFeatured(remoteRows, sourceFilter, recent, localRows)
        val pins = pinned.filter { sourceFilter == "ALL" || it.sourcePkg == sourceFilter || it.id.startsWith("$sourceFilter:") }
        return (pins + base).distinctBy { it.id }.take(8)
    }
}

/**
 * Accueil (spec §10) : bannière « à la une » + rangées.
 * Contenu réel = catalogues des extensions activées (getMainPage) +
 * sections locales (reprise, favoris, cache récent).
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val mediaDao: MediaDao,
    private val libraryDao: LibraryDao,
    private val historyDao: WatchHistoryDao,
    private val registry: ExtensionRegistry,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val extensionSettings: dev.endlesssea.app.data.ExtensionSettingsStore,
    private val downloadsDao: dev.endlesssea.data.db.DownloadsDao,
    private val nextPreloader: dev.endlesssea.app.player.NextEpisodePreloader,
    healthMonitor: dev.endlesssea.app.extensions.SourceHealthMonitor,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val healthReports = healthMonitor.reports

    /** §accueil : preferences par rangee (ordre, masquage, renommage). */
    val sectionPrefs = prefs.homeSectionPrefs

    /** Masque une rangee depuis l'accueil lui-meme. */
    fun hideSection(key: String) = prefs.setHomeSectionEnabled(key, enabled = false)

    /** Réaffiche une rangée depuis l'éditeur de l'accueil. */
    fun showSection(key: String) = prefs.setHomeSectionEnabled(key, enabled = true)

    /** Renomme une rangee ; une chaine vide retablit le titre d'origine. */
    fun renameSection(key: String, title: String) = prefs.setHomeSectionTitle(key, title)

    /** Deplace une rangee parmi les rangees actuellement visibles. */
    fun moveSection(visibleKeys: List<String>, key: String, targetIndex: Int) =
        prefs.moveHomeSection(visibleKeys, key, targetIndex)

    /** Retablit l'accueil d'origine. */
    fun resetSections() = prefs.resetHomeSectionPrefs()

    /**
     * §anti-plantage : une extension tierce qui lève une exception (ou un
     * AbstractMethodError sur un vieux .esx) remontait jusqu'au scope du
     * ViewModel et FERMAIT l'application dès l'ouverture de l'accueil.
     * Tous les lancements passent maintenant par ce garde-fou.
     */
    private val safeHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        android.util.Log.w("HomeViewModel", "erreur ignorée sur l'accueil", e)
        _uiState.value = _uiState.value.copy(loading = false)
    }

    private fun safeLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
        viewModelScope.launch(safeHandler) { runCatching { block() } }

    /** Même garde-fou, mais le bloc peut utiliser `return@safeBody`. */

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState

    init {
        // §telecharge-visible : alimente le registre global des titres hors ligne
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                dev.endlesssea.app.ui.components.DownloadedRegistry
                    .set(downloadsDao.completedMediaIds())
            }
        }
        observeLocal()
        restoreCachedRows()
        _uiState.update { it.copy(pinned = HomeCatalogCache.readPins(context)) }
        loadLocalRows()
        loadRemote()
        publishSources()

        // §filtre-catalogue : masquer une source doit se voir tout de suite.
        // Les rangees deja publiees viennent du cache et survivraient sinon au
        // changement de reglage, donnant l'impression qu'il n'a rien fait.
        // `drop(1)` ignore la valeur courante emise a l'abonnement : sans lui,
        // on relancerait un chargement complet a chaque ouverture de l'accueil.
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(prefs.hiddenSources, prefs.hideNsfwCatalog) { hidden, hideNsfw ->
                hidden to hideNsfw
            }.drop(1).distinctUntilChanged().collect {
                _uiState.update { st ->
                    st.copy(remoteRows = emptyList(), cachedSourcePkgs = emptySet(), catalogSnapshotAtMs = 0L)
                }
                HomeCatalogCache.write(context, emptyList())
                publishSources()
                loadRemote(force = true)
            }
        }
    }

    // ---------- Sources locales (fonctionnent hors-ligne dès le premier usage)
    private fun observeLocal() {
        safeLaunch {
            mediaDao.recent(20).collect { recent ->
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    recent = recent.map { it.toUi() },
                )
            }
        }
        safeLaunch {
            prefs.activeProfileId
                .flatMapLatest { historyDao.observeContinueWatching(it, 12) }
                .collect { history ->
                val items = latestContinueEntries(history).mapNotNull { h ->
                    val progress = if (h.durationMs > 0) {
                        (h.positionMs.toFloat() / h.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val remainingMs = (h.durationMs - h.positionMs).coerceAtLeast(0L)
                    val remaining = when {
                        h.durationMs <= 0 -> ""
                        remainingMs < 60_000 -> "moins d'une minute restante"
                        else -> "${remainingMs / 60_000} min restantes"
                    }
                    val watched = humanSince(h.updatedAt)
                    val media = mediaDao.byId(h.mediaId)
                    val localTarget = localContinueTarget(h.episodeId)
                    val clickTarget = continueClickTarget(h.mediaId, h.episodeId)
                    when {
                        // Les fichiers locaux doivent viser l'URI de l'épisode pour Lire,
                        // jamais l'URI du dossier série — sinon SAF ouvre une collection vide.
                        localTarget != null -> if (prefs.localInHistory.value) {
                            val meta = runCatching { prefs.localFileMeta(h.episodeId) }.getOrNull()
                            val cover = meta?.coverUri?.takeIf { it.isNotBlank() }
                                ?: media?.customCoverUri?.takeIf { it.isNotBlank() }
                                ?: media?.posterUrl?.takeIf { it.isNotBlank() }
                                ?: media?.bannerUrl?.takeIf { it.isNotBlank() }
                            val folder = h.mediaId.removePrefix("local:")
                            ContinueItemUi(
                                id = clickTarget,
                                mediaId = h.mediaId,
                                episodeId = h.episodeId,
                                title = media?.customTitle?.takeIf { it.isNotBlank() }
                                    ?: media?.title?.takeIf { it.isNotBlank() }
                                    ?: dev.endlesssea.app.local.LocalVideos.seriesMeta[folder]?.title
                                    ?: meta?.title?.takeIf { it.isNotBlank() }
                                    ?: prettyLocalName(h.episodeId),
                                subtitle = episodeLabel(h.episodeId),
                                thumbUrl = cover,
                                localVideoUri = h.episodeId.takeIf { cover.isNullOrBlank() },
                                progress = progress,
                                remainingLabel = remaining,
                                watchedLabel = watched,
                                isLocal = true,
                            )
                        } else null
                        media != null -> ContinueItemUi(
                            id = clickTarget,
                            mediaId = media.id,
                            episodeId = h.episodeId,
                            title = media.customTitle?.takeIf { it.isNotBlank() } ?: media.title,
                            subtitle = episodeLabel(h.episodeId),
                            thumbUrl = media.customCoverUri ?: media.posterUrl ?: media.bannerUrl,
                            progress = progress,
                            remainingLabel = remaining,
                            watchedLabel = watched,
                        )
                        else -> null
                    }
                }.distinctBy { it.id }.take(12)
                val enriched = attachPreloadBadges(items)
                _uiState.value = _uiState.value.copy(continueWatching = enriched)
                if (!prefs.batteryOptimization.value && !prefs.dataSaver.value) {
                    viewModelScope.launch(Dispatchers.IO) {
                        items.asSequence()
                            .filter { !it.isLocal }
                            .take(2)
                            .forEach { item ->
                                runCatching { nextPreloader.preloadForResume(item.mediaId, item.episodeId) }
                            }
                    }
                }
            }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                dev.endlesssea.app.player.NextEpisodePreloadCache.preloadedEpisodeIds,
                dev.endlesssea.app.player.NextEpisodePreloadCache.nextMappings,
            ) { ids, mappings -> ids to mappings }.collect {
                _uiState.update { st ->
                    if (st.continueWatching.isEmpty()) st
                    else st.copy(continueWatching = attachPreloadBadges(st.continueWatching))
                }
            }
        }
        safeLaunch {
            // §profils : les favoris affichés suivent le profil actif.
            prefs.activeProfileId
                .flatMapLatest { profileId -> libraryDao.observeFavorites(profileId) }
                .collect { favs ->
                    val items = favs.mapNotNull { f -> mediaDao.byId(f.mediaId)?.toUi() }
                    _uiState.value = _uiState.value.copy(favorites = items)
                }
        }
    }

    private fun attachPreloadBadges(items: List<ContinueItemUi>): List<ContinueItemUi> {
        val mappings = dev.endlesssea.app.player.NextEpisodePreloadCache.nextMappings.value
        val preloaded = dev.endlesssea.app.player.NextEpisodePreloadCache.preloadedEpisodeIds.value
        return items.map { item ->
            val ref = mappings[item.episodeId]
            val ready = ref != null && ref.nextEpisodeId in preloaded
            item.copy(
                nextEpisodeLabel = ref?.nextEpisodeLabel,
                nextPreloaded = ready,
            )
        }
    }

    /**
     * §nom-fichier : une URI SAF finit par « primary%3AMovies%2Ffilm.mp4 » —
     * on en extrait le vrai nom de fichier, sans chemin ni extension.
     */
    private fun isLocalRef(id: String): Boolean = localContinueTarget(id) != null

    private fun prettyLocalName(uri: String): String =
        dev.endlesssea.app.local.LocalNames.pretty(uri)

    /** §carte-historique : « S1:E3 » → « S1 · Épisode 3 » (ids d'extension ou noms de fichiers). */
    private fun episodeLabel(episodeId: String): String {
        Regex("(?i):[Ss](\\d+):[Ee](\\d+)").find(episodeId)?.let {
            return "S${it.groupValues[1].trimStart('0').ifBlank { "0" }} · Épisode ${it.groupValues[2].trimStart('0').ifBlank { "0" }}"
        }
        Regex("(?i)[Ss](\\d{1,2})[ ._-]*[Ee](\\d{1,3})").find(episodeId)?.let {
            return "S${it.groupValues[1].trimStart('0').ifBlank { "0" }} · Épisode ${it.groupValues[2].trimStart('0').ifBlank { "0" }}"
        }
        return if (isLocalRef(episodeId)) "Fichier local" else "Épisode"
    }

    /** §carte-historique : « hier », « il y a 2 h » — comme la page Historique. */
    private fun humanSince(at: Long): String {
        val delta = (System.currentTimeMillis() - at).coerceAtLeast(0L)
        return when {
            delta < 60_000L -> "à l'instant"
            delta < 3_600_000L -> "il y a ${delta / 60_000L} min"
            delta < 86_400_000L -> "il y a ${delta / 3_600_000L} h"
            delta < 2L * 86_400_000L -> "hier"
            else -> "il y a ${delta / 86_400_000L} jours"
        }
    }

    /**
     * Retire de l'historique ce que la carte represente, sans toucher au
     * fichier media.
     *
     * La rangee « Reprendre » affiche **une carte par serie** :
     * latestContinueEntries replie les entrees par mediaId et ne garde que
     * la plus recente. Supprimer le seul episodeId affiche ne retirait donc
     * qu'UNE entree sur N, et la serie **revenait aussitot** avec l'episode
     * precedent. D'ou l'impression que l'historique « s'efface petit a
     * petit » : il fallait confirmer autant de fois qu'il y avait d'episodes
     * vus, sans que rien ne l'explique.
     *
     * On supprime donc le groupe entier quand la carte en represente un.
     * Les entrees sans mediaId (fichiers locaux isolés) n'ont pas de groupe :
     * elles retombent sur la suppression par episode.
     */
    fun deleteHistoryEntry(episodeId: String, mediaId: String? = null) {
        viewModelScope.launch {
            val profileId = prefs.activeProfileId.value
            val group = mediaId?.takeIf { it.isNotBlank() }
            if (group != null) historyDao.deleteMedia(profileId, group)
            else historyDao.deleteEpisode(profileId, episodeId)
        }
    }

    // ---------- Contenu réel des extensions (ce qui donne vie à l'accueil)
    /**
     * Beaucoup d'extensions (AnimeSite compris) font du réseau et du parsing dans
     * le thread appelant. Les lancer toutes en parallèle sur le thread principal
     * fige l'accueil. Ici : file d'attente de 2, délai par source, et publication
     * au fil de l'eau. Au-delà de 6 sources, une seule catégorie pour ne pas
     * noyer le décodeur d'images.
     */
    /**
     * [force] vide la memoire courte des catalogues : le geste « tirer pour
     * rafraichir » doit vraiment aller rechercher, pas resservir le cache.
     */
    fun loadRemote(force: Boolean = false) = safeLaunch {
        if (force) dev.endlesssea.app.ui.explore.CatalogPageCache.invalidate()
        val extensions = runCatching { registry.enabledCatalogExtensions() }.getOrDefault(emptyList())
            .bySourcePriority(prefs.sourcePriority.value)
        val enabledIds = extensions.mapTo(linkedSetOf()) { (_, ext) -> ext.info.id }
        _uiState.update { state ->
            val keptRows = state.remoteRows.filter { it.sourcePkg in enabledIds }
            state.copy(
                extensionCount = extensions.size,
                remoteRows = keptRows,
                cachedSourcePkgs = state.cachedSourcePkgs intersect enabledIds,
                catalogSnapshotAtMs = state.catalogSnapshotAtMs.takeIf { keptRows.isNotEmpty() } ?: 0L,
            )
        }
        if (extensions.isEmpty()) {
            HomeCatalogCache.write(context, emptyList())
            _uiState.update {
                it.copy(loading = false, remoteRows = emptyList(), cachedSourcePkgs = emptySet(), catalogSnapshotAtMs = 0L)
            }
            return@safeLaunch
        }
        val (categories, itemCap) = homeBudget(extensions.size)
        val gate = Semaphore(2)
        coroutineScope {
            extensions.map { (_, ext) ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val rows = runCatching { rowsFor(ext, categories, itemCap) }.getOrDefault(emptyList())
                        publishRemoteRows(rows)
                    }
                }
            }.forEach { runCatching { it.await() } }
        }
        _uiState.update { it.copy(loading = false) }
    }

    private fun homeBudget(extensionCount: Int): Pair<Int, Int> = when {
        extensionCount >= 12 -> 1 to 8
        extensionCount >= 6 -> 1 to 12
        else -> 2 to 16
    }

    private suspend fun rowsFor(
        ext: dev.endlesssea.extensions.api.EsExtension,
        maxCategories: Int,
        itemCap: Int,
    ): List<HomeRowUi> {
        val declared = withTimeoutOrNull(6_000) {
            runCatching { ext.categories() }.getOrDefault(emptyList())
        }.orEmpty().filter { it.key.isNotBlank() }
        val catList = balancedCategories(
            if (declared.isEmpty()) {
                listOf(dev.endlesssea.extensions.api.model.HomeCategory("main", ext.info.name))
            } else declared,
            limit = maxCategories,
        )
        val rows = mutableListOf<HomeRowUi>()
        // §rangées-doublées : beaucoup de sites répondent la même page pour des
        // adresses différentes (« /films », « /series », « /documentaires »…).
        // L'accueil affichait alors la même rangée sous plusieurs titres. Une
        // rangée dont les éléments sont déjà ceux d'une autre rangée de la même
        // source n'est pas ajoutée.
        val signaturesVues = mutableSetOf<String>()
        for (cat in catList) {
            val key = if (declared.isEmpty()) "main" else cat.key
            val page = withTimeoutOrNull(10_000) {
                // §double-chargement : meme memoire courte que l'explorateur.
                dev.endlesssea.app.ui.explore.CatalogPageCache.get(
                    extensionId = ext.info.id,
                    request = MainPageRequest(category = key, page = 1),
                    configurationFingerprint = extensionSettings.cacheFingerprint(ext.info.id, ext.info.version),
                ) {
                    dev.endlesssea.app.withCaptchaRetry {
                        ext.getMainPage(MainPageRequest(category = key, page = 1))
                    }
                }
            } ?: continue
            if (page.items.isEmpty()) continue
            val items = page.items.take(itemCap).map {
                SearchItemUi(
                    id = "${ext.info.id}:${it.url}",
                    title = it.title,
                    posterUrl = it.posterUrl,
                    bannerUrl = it.posterUrl,
                    subtitle = it.year?.toString() ?: it.type.name,
                    rating = it.rating,
                    audioLangs = it.audioLangs.map { lang -> lang.name },
                )
            }
            val signature = items.map { it.id }.sorted().joinToString("|")
            if (!signaturesVues.add(signature)) continue
            val label = cat.title.takeUnless { it.isBlank() || it.equals(ext.info.name, true) } ?: "Catalogue"
            rows += HomeRowUi(
                label, items,
                sourcePkg = ext.info.id,
                sourceName = ext.info.name,
                iconUrl = ext.info.iconUrl,
                category = key,
                // Classé sur la page reçue, pas sur `items` : `itemCap`
                // tronque la liste affichée, et juger la nature d'un
                // catalogue sur un échantillon rogné fausserait le calcul
                // de majorité.
                kind = HomeSectionKind.classify(
                    types = page.items.map { it.type },
                    categoryLabel = cat.title.ifBlank { label },
                    sourceName = ext.info.name,
                ),
            )
        }
        return rows
    }

    private fun publishRemoteRows(incoming: List<HomeRowUi>) {
        if (incoming.isEmpty()) return
        _uiState.update { state ->
            val merged = (state.remoteRows.filterNot { old ->
                incoming.any { it.sourcePkg == old.sourcePkg && it.category == old.category }
            } + incoming).sortedBy { it.title }
            val refreshedSources = incoming.mapTo(hashSetOf()) { it.sourcePkg }
            state.copy(
                loading = false,
                remoteRows = merged,
                cachedSourcePkgs = state.cachedSourcePkgs - refreshedSources,
            )
        }
        HomeCatalogCache.write(context, _uiState.value.remoteRows)
    }

    private fun dev.endlesssea.data.db.MediaEntity.toUi() = SearchItemUi(
        id = id, title = title, posterUrl = posterUrl, bannerUrl = bannerUrl ?: posterUrl,
        subtitle = synopsis?.take(140),
    )

    /** §accueil-multi : publie la liste des sources (extensions + stockage local). */
    fun publishSources() = safeLaunch {
        val exts = runCatching { registry.enabledCatalogExtensions() }.getOrDefault(emptyList())
            .bySourcePriority(prefs.sourcePriority.value)
        _uiState.value = _uiState.value.copy(
            // §catalogue-par-source : les rangées sont indexées par ext.info.id —
            // publier le nom de paquet ici rendait le filtre TOUJOURS vide.
            sources = exts.map { (_, ext) -> Triple(ext.info.id, ext.info.name, ext.info.iconUrl) } +
                listOf(Triple("LOCAL", "Stockage local", null)),
        )
    }

    /** §accueil-multi : ne garder qu'une source sur l'accueil (« ALL » = toutes, « LOCAL » = dossiers locaux). */
    fun setSourceFilter(pkg: String) {
        val id = pkg.ifBlank { "ALL" }
        _uiState.value = _uiState.value.copy(sourceFilter = id)
        when (id) {
            "ALL" -> Unit
            "LOCAL" -> loadLocalRows()
            else -> loadSourceCatalogue(id)
        }
    }

    fun loadLocalRows() = safeLaunch {
        val cached = dev.endlesssea.app.local.LocalLibraryCache.files.value
        if (cached.isNotEmpty()) {
            val quickRows = buildLocalRowsFromPairs(cached.map { it.uri to it.parentUri to it.name })
            if (quickRows.isNotEmpty()) {
                _uiState.update { it.copy(localRows = quickRows) }
            }
        }
        val scannedRows = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val published = runCatching {
                dev.endlesssea.app.local.LocalVideos.scanPublishedDownloads(context)
            }.getOrDefault(emptyList())
            val dirs = (
                prefs.localVideoDirs.value +
                    listOfNotNull(prefs.storageRoot.value) +
                    prefs.storageHistory.value
                ).distinct()
            val scanned = dirs.flatMap { dir ->
                val auth = android.net.Uri.parse(dir).authority.orEmpty().lowercase()
                val isCloud = listOf("docs", "drive", "skydrive", "dropbox", "onedrive", "box.com").any { auth.contains(it) }
                if (isCloud) emptyList()
                else withTimeoutOrNull(6_000) {
                    runCatching {
                        dev.endlesssea.app.local.LocalVideos.scanAsync(
                            context,
                            dir,
                            includeHidden = prefs.showHiddenFiles.value,
                        )
                    }.getOrDefault(emptyList())
                }.orEmpty()
            }
            val merged = (scanned + published).distinctBy { it.uri }
            if (merged.isEmpty() && cached.isNotEmpty()) {
                buildLocalRowsFromPairs(cached.map { it.uri to it.parentUri to it.name })
            } else {
                buildLocalRowsFromPairs(merged.map { (it.uri to it.parentUri) to it.displayName })
            }
        }
        _uiState.update { it.copy(localRows = scannedRows, loading = if (scannedRows.isNotEmpty()) false else it.loading) }
    }

    private suspend fun buildLocalRowsFromPairs(
        files: List<Pair<Pair<String, String>, String>>,
    ): List<HomeRowUi> {
        if (files.isEmpty()) return emptyList()
        val folders = dev.endlesssea.app.ui.library.indexFolders(
            files = files,
            uri = { it.first.first },
            parent = { it.first.second },
        )
        val metaSnapshot = prefs.localFileMetadataSnapshot()
        val categorized = linkedMapOf<String, MutableList<SearchItemUi>>()
        for (folder in folders) {
            val mediaId = dev.endlesssea.app.local.LocalMediaIds.series(folder.uri)
            val saved = mediaDao.byId(mediaId)
            val diskMeta = dev.endlesssea.app.local.LocalVideos.seriesMeta[folder.uri]
            val prefMeta = metaSnapshot["folder:${folder.uri}"]
            val title = saved?.customTitle?.takeIf { it.isNotBlank() }
                ?: saved?.title?.takeIf { it.isNotBlank() }
                ?: diskMeta?.title?.takeIf { it.isNotBlank() }
                ?: dev.endlesssea.app.local.LocalNames.pretty(folder.uri)
            val inferred = dev.endlesssea.app.local.LocalMediaType.infer(folder.episodes.map { it.second })
            val typeCode = dev.endlesssea.app.local.LocalMediaType.normalize(
                prefMeta?.mediaType ?: diskMeta?.mediaType ?: saved?.type ?: inferred,
            )
            val poster = prefMeta?.coverUri?.takeIf { it.isNotBlank() }
                ?: saved?.customCoverUri?.takeIf { it.isNotBlank() }
                ?: saved?.posterUrl?.takeIf { it.isNotBlank() }
                ?: diskMeta?.coverUri?.takeIf { it.isNotBlank() }
            val epCount = folder.episodes.size
            val item = SearchItemUi(
                id = mediaId,
                title = title,
                posterUrl = poster,
                bannerUrl = saved?.bannerUrl ?: poster,
                subtitle = if (epCount > 1) "$epCount épisodes · Local" else "1 vidéo · Local",
                sourcePkg = "LOCAL",
                sourceName = "Stockage local",
                type = when (typeCode) {
                    dev.endlesssea.app.local.LocalMediaType.MOVIE -> dev.endlesssea.extensions.api.model.MediaType.MOVIE
                    dev.endlesssea.app.local.LocalMediaType.SERIES -> dev.endlesssea.extensions.api.model.MediaType.SERIES
                    dev.endlesssea.app.local.LocalMediaType.ANIME -> dev.endlesssea.extensions.api.model.MediaType.ANIME
                    else -> dev.endlesssea.extensions.api.model.MediaType.OTHER
                },
            )
            categorized.getOrPut(typeCode) { mutableListOf() }.add(item)
        }
        val labels = listOf(
            dev.endlesssea.app.local.LocalMediaType.ANIME to ("local_anime" to "Stockage local · Anime"),
            dev.endlesssea.app.local.LocalMediaType.MOVIE to ("local_movie" to "Stockage local · Films"),
            dev.endlesssea.app.local.LocalMediaType.SERIES to ("local_series" to "Stockage local · Séries"),
            dev.endlesssea.app.local.LocalMediaType.OTHER to ("local_other" to "Stockage local · Dossiers"),
        )
        return labels.mapNotNull { (code, pair) ->
            val items = categorized[code].orEmpty().sortedBy { it.title.lowercase() }
            if (items.isEmpty()) null
            else HomeRowUi(
                title = pair.second,
                items = items.take(24),
                sourcePkg = "LOCAL",
                sourceName = "Stockage local",
                category = pair.first,
            )
        }
    }

    /**
     * §catalogue-par-source : quand une seule extension est sélectionnée, on va
     * chercher jusqu'à six de ses catégories (au lieu des deux chargées pour la
     * vue « toutes sources »), sinon l'accueil filtré paraissait vide.
     */
    fun loadSourceCatalogue(id: String) = safeLaunch {
        val entry = runCatching { registry.enabledCatalogExtensions() }.getOrDefault(emptyList())
            .firstOrNull { (_, ext) -> ext.info.id == id } ?: return@safeLaunch
        val ext = entry.second
        _uiState.update { it.copy(loading = true, remoteRows = it.remoteRows.filterNot { row -> row.sourcePkg == id }) }
        val rows = kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching { rowsFor(ext, maxCategories = 6, itemCap = 16) }.getOrDefault(emptyList())
        }
        publishRemoteRows(rows)
        _uiState.update { it.copy(loading = false) }
    }

    val carouselEnabled: StateFlow<Boolean> get() = prefs.carouselEnabled
    val customCategories: StateFlow<List<String>> get() = prefs.customCategories

    fun categoriesOf(mediaId: String): Set<String> =
        prefs.customCategories.value.filterTo(mutableSetOf()) { mediaId in prefs.categoryItems(it) }

    fun createCategory(name: String) = prefs.addCustomCategory(name)

    fun addToCategories(mediaId: String, chosen: Set<String>) = safeLaunch {
        prefs.customCategories.value.forEach { name ->
            val items = prefs.categoryItems(name)
            val want = name in chosen
            if (want && mediaId !in items) prefs.setCategoryItems(name, items + mediaId)
            if (!want && mediaId in items) prefs.setCategoryItems(name, items - mediaId)
        }
        onAddToLibrary(mediaId)
    }

    fun onAddToLibrary(mediaId: String) = safeLaunch {
        val row = _uiState.value.remoteRows.firstOrNull { row -> row.items.any { it.id == mediaId } }
        val item = (row?.items?.firstOrNull { it.id == mediaId } ?: _uiState.value.featured.firstOrNull { it.id == mediaId })
            ?.copy(sourcePkg = row?.sourcePkg.orEmpty().ifBlank { mediaId.substringBefore(':') })
        if (item != null && mediaDao.byId(mediaId) == null) {
            mediaDao.upsertAll(listOf(dev.endlesssea.data.db.MediaEntity(
                id = mediaId,
                extensionId = item.sourcePkg.ifBlank { mediaId.substringBefore(':').ifBlank { "home" } },
                type = item.type?.name ?: "SERIES",
                title = item.title,
                titleKey = dev.endlesssea.core.util.FileNames.normalizedKey(item.title),
                posterUrl = item.posterUrl,
                bannerUrl = item.bannerUrl,
                year = item.year,
                rating = item.rating,
            )))
        }
        libraryDao.upsert(
            dev.endlesssea.data.db.LibraryEntity(
                mediaId = mediaId,
                category = "ANIME",
                profileId = prefs.activeProfileId.value,
            ),
        )
        if (item != null) {
            val next = listOf(item) + _uiState.value.pinned.filterNot { it.id == item.id }
            _uiState.update { it.copy(pinned = next.take(12)) }
            HomeCatalogCache.writePins(context, next)
        }
    }

    private fun restoreCachedRows() {
        val snapshot = HomeCatalogCache.readSnapshot(context)
        if (snapshot.rows.isEmpty()) return
        _uiState.update {
            it.copy(
                loading = false,
                remoteRows = snapshot.rows,
                cachedSourcePkgs = snapshot.rows.mapTo(linkedSetOf()) { row -> row.sourcePkg },
                catalogSnapshotAtMs = snapshot.savedAtMs,
            )
        }
    }
}
