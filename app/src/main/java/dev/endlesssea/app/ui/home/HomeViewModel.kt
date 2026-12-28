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
    /** §chantier-L : valeurs brutes pour la boussole de reprise (opt-in). */
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAtMs: Long = 0L,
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
    /** Préférences par rangée, nécessaires au calcul de la bannière. */
    val sectionPrefs: Map<String, HomeSectionPref> = emptyMap(),
    /**
     * §restes-t2 : bibliothèque locale du profil actif, pour évaluer les
     * collections vivantes (catégorie/genre/statut) sans réseau.
     */
    val libraryPool: List<LivingCandidate> = emptyList(),
    /** Résumé téléchargements pour le bloc accueil (borné, local). */
    /**
     * §balayage-I : sources dont le catalogue a échoué/expiré au dernier
     * chargement (nom affichable). Avant, un échec total donnait un
     * accueil vide indiscernable d'« aucune extension ».
     */
    val unavailableSources: List<String> = emptyList(),
    /** §chantier-M : état réseau au dernier chargement (état vide honnête). */
    val networkAvailability: dev.endlesssea.core.net.NetworkAvailability =
        dev.endlesssea.core.net.NetworkAvailability.ONLINE,
    val downloadsActive: Int = 0,
    val downloadsCompleted: Int = 0,
    val downloadTitles: List<String> = emptyList(),
    /** §chantier-L : faits d'historique local pour souvenirs/objectif (opt-in). */
    val memoryEvents: List<dev.endlesssea.app.crossapp.WatchMemoryEvent> = emptyList(),
    val weeklyWatchedTitles: Int = 0,
    /** §tranche15-C : « À suivre » distinct de « Reprendre » (voir SurfacesLogic.nextUp). */
    val nextUp: List<dev.endlesssea.app.ui.surfaces.SurfacesLogic.NextUpItem> = emptyList(),
) {
    /**
     * Bannière « à la une » : alimentée par les rangées choisies comme
     * sources hero (ES-031), au plus deux sources distinctes, dans l'ordre
     * de l'utilisateur ; les rangées masquées n'y contribuent plus.
     *
     * Si des rangées existent mais qu'aucune n'est source hero, le choix
     * est respecté : pas de repli silencieux sur une autre source (seuls
     * les titres épinglés explicitement restent). Le repli historique
     * (local/récent) ne sert que lorsqu'aucun catalogue n'est chargé.
     */
    val featured: List<SearchItemUi> get() {
        val candidates = when (sourceFilter) {
            "LOCAL" -> localRows
            "ALL" -> remoteRows
            else -> remoteRows.filter { it.sourcePkg == sourceFilter }
        }
        val base = if (candidates.isEmpty()) {
            sourceFeatured(remoteRows, sourceFilter, recent, localRows)
        } else {
            HomeSectionPrefs.heroRows(candidates, sectionPrefs)
                .flatMap { it.items }
                .distinctBy { it.id }
                .take(6)
        }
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
    private val healthMonitor: dev.endlesssea.app.extensions.SourceHealthMonitor,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val healthReports = healthMonitor.reports

    /** §accueil : preferences par rangee (ordre, masquage, renommage). */
    val sectionPrefs = prefs.homeSectionPrefs
    // §chantier-L : opt-ins F–K consommés par l'accueil.
    val compassEnabled = prefs.compassEnabled
    val memoriesEnabled = prefs.memoriesEnabled
    val weeklyGoalTarget = prefs.weeklyGoalTarget

    /** Masque une rangee depuis l'accueil lui-meme. */
    fun hideSection(key: String) = prefs.setHomeSectionEnabled(key, enabled = false)

    /** Réaffiche une rangée depuis l'éditeur de l'accueil. */
    fun showSection(key: String) = prefs.setHomeSectionEnabled(key, enabled = true)

    /** Renomme une rangee ; une chaine vide retablit le titre d'origine. */
    fun renameSection(key: String, title: String) =
        prefs.setHomeSectionTitle(key, HomeSectionPrefs.sanitizeTitle(title))

    /**
     * Autorise ou non une rangée à alimenter la bannière « à la une ».
     * Persisté dans le même JSON `home_section_prefs` que l'ordre et le
     * renommage, via le mécanisme existant — aucun réglage perdu.
     */
    fun setSectionHeroSource(key: String, enabled: Boolean) =
        prefs.setHomeSectionPrefs(
            HomeSectionPrefs.withHeroSource(prefs.homeSectionPrefs.value, key, enabled),
        )

    /** Deplace une rangee parmi les rangees actuellement visibles. */
    fun moveSection(visibleKeys: List<String>, key: String, targetIndex: Int) =
        prefs.moveHomeSection(visibleKeys, key, targetIndex)

    /**
     * Rétablit les rangées d'origine. Les blocs/collections/recherches
     * tranche 2 sont conservés : réinitialiser l'ordre des rangées ne doit
     * pas effacer les collections de l'utilisateur.
     */
    fun resetSections() = prefs.setHomeSectionPrefs(
        prefs.homeSectionPrefs.value.filterKeys { HomeCollections.isEs2Entry(it) },
    )

    // ---- §tranche2 : blocs ordonnables/masquables -------------------------
    fun moveBlock(kind: HomeBlockKind, delta: Int) {
        val current = prefs.homeSectionPrefs.value
        prefs.setHomeSectionPrefs(
            HomeBlocks.encode(current, HomeBlocks.move(HomeBlocks.resolve(current), kind, delta)),
        )
    }

    /** Déplacement direct (glisser-déposer) d'un bloc à un index cible. */
    fun moveBlockTo(kind: HomeBlockKind, targetIndex: Int) {
        val current = prefs.homeSectionPrefs.value
        prefs.setHomeSectionPrefs(
            HomeBlocks.encode(
                current,
                HomeBlocks.moveTo(HomeBlocks.resolve(current), kind, targetIndex),
            ),
        )
    }

    fun setBlockEnabled(kind: HomeBlockKind, enabled: Boolean) {
        val current = prefs.homeSectionPrefs.value
        prefs.setHomeSectionPrefs(
            HomeBlocks.encode(
                current,
                HomeBlocks.withEnabled(HomeBlocks.resolve(current), kind, enabled),
            ),
        )
    }

    // ---- §tranche2 : collections locales & recherches sauvegardées --------
    private fun newEs2Id(): String =
        System.currentTimeMillis().toString(36) + "-" +
            (0..9999).random().toString(36)

    fun createCollection(name: String, items: List<SearchItemUi>) {
        val clean = name.trim().take(80)
        if (clean.isBlank() || items.isEmpty()) return
        val current = prefs.homeSectionPrefs.value
        if (HomeCollections.collections(current).size >= HomeCollections.MAX_COLLECTIONS) return
        var next = HomeCollections.putCollection(
            current,
            HomeCollection(
                id = newEs2Id(), name = clean,
                items = items.distinctBy { it.id }.take(HomeCollections.MAX_ITEMS),
                order = HomeCollections.collections(current).size,
            ),
        )
        // Créer une collection active son bloc, sinon elle serait invisible.
        next = HomeBlocks.encode(
            next,
            HomeBlocks.withEnabled(HomeBlocks.resolve(next), HomeBlockKind.COLLECTIONS, true),
        )
        prefs.setHomeSectionPrefs(next)
    }

    /**
     * Collection vivante : la règle est stockée, l'instantané courant est
     * conservé comme repli de lecture pour une ancienne version, mais
     * l'affichage réévalue la règle sur la bibliothèque locale.
     */
    fun createLivingCollection(name: String, rule: HomeCollectionRule) {
        val clean = name.trim().take(80)
        if (clean.isBlank() || !rule.isLiving) return
        val current = prefs.homeSectionPrefs.value
        if (HomeCollections.collections(current).size >= HomeCollections.MAX_COLLECTIONS) return
        val snapshot = HomeCollections.evaluate(
            HomeCollection(id = "", name = clean, items = emptyList(), rule = rule),
            _uiState.value.libraryPool,
        )
        var next = HomeCollections.putCollection(
            current,
            HomeCollection(
                id = newEs2Id(), name = clean,
                items = snapshot,
                order = HomeCollections.collections(current).size,
                rule = rule,
            ),
        )
        next = HomeBlocks.encode(
            next,
            HomeBlocks.withEnabled(HomeBlocks.resolve(next), HomeBlockKind.COLLECTIONS, true),
        )
        prefs.setHomeSectionPrefs(next)
    }

    /** §tranche15-C : duplique une collection (nom libre, règle et titres copiés). */
    fun duplicateCollection(id: String) {
        val current = prefs.homeSectionPrefs.value
        val existing = HomeCollections.collections(current)
        val source = existing.firstOrNull { it.id == id } ?: return
        if (existing.size >= HomeCollections.MAX_COLLECTIONS) return
        val copy = source.copy(
            id = newEs2Id(),
            name = dev.endlesssea.app.ui.surfaces.SurfacesLogic.duplicateName(
                source.name, existing.map { it.name },
            ),
            order = existing.size,
        )
        prefs.setHomeSectionPrefs(HomeCollections.putCollection(current, copy))
    }

    fun deleteCollection(id: String) =
        prefs.setHomeSectionPrefs(HomeCollections.removeCollection(prefs.homeSectionPrefs.value, id))

    fun setCollectionEnabled(id: String, enabled: Boolean) = prefs.setHomeSectionPrefs(
        HomeCollections.setCollectionEnabled(prefs.homeSectionPrefs.value, id, enabled),
    )

    fun addSavedSearch(
        query: String,
        sourcePkg: String,
        types: Set<String> = emptySet(),
        langs: Set<String> = emptySet(),
    ) {
        val clean = query.trim().take(120)
        if (clean.length < 2) return
        val current = prefs.homeSectionPrefs.value
        val existing = HomeCollections.savedSearches(current)
        if (existing.size >= HomeSavedSearch.MAX_SAVED_SEARCHES) return
        if (existing.any {
                it.query.equals(clean, true) && it.sourcePkg == sourcePkg &&
                    it.types == types && it.langs == langs
            }
        ) return
        var next = HomeCollections.putSavedSearch(
            current,
            HomeSavedSearch(
                id = newEs2Id(), query = clean,
                sourcePkg = sourcePkg.ifBlank { "ALL" },
                order = existing.size,
                types = types, langs = langs,
            ),
        )
        next = HomeBlocks.encode(
            next,
            HomeBlocks.withEnabled(HomeBlocks.resolve(next), HomeBlockKind.SAVED_SEARCHES, true),
        )
        prefs.setHomeSectionPrefs(next)
        refreshSavedSearches(force = true)
    }

    fun deleteSavedSearch(id: String) =
        prefs.setHomeSectionPrefs(HomeCollections.removeSavedSearch(prefs.homeSectionPrefs.value, id))

    fun setSavedSearchEnabled(id: String, enabled: Boolean) = prefs.setHomeSectionPrefs(
        HomeCollections.setSavedSearchEnabled(prefs.homeSectionPrefs.value, id, enabled),
    )

    @Volatile
    private var refreshingSavedSearches = false

    /**
     * Actualisation bornée des recherches épinglées : séquentielle, au plus
     * [HomeSavedSearch.MAX_SAVED_SEARCHES] requêtes, 6 sources max par
     * requête « toutes sources », 8 s par source, 16 résultats. Sans
     * [force], seulement si périmée (≥ 6 h). Un échec total conserve
     * l'instantané précédent.
     */
    fun refreshSavedSearches(force: Boolean = false) {
        if (refreshingSavedSearches) return
        val now = System.currentTimeMillis()
        val due = HomeCollections.savedSearches(prefs.homeSectionPrefs.value)
            .filter { it.enabled && (force || it.isStale(now)) }
        if (due.isEmpty()) return
        refreshingSavedSearches = true
        safeLaunch {
            try {
                for (search in due) {
                    // §es-034/076 : filtres figés transmis, sources exclues de
                    // la recherche et sources en pause (circuit ouvert)
                    // sautées, saines d'abord. Bornes inchangées.
                    val nowMs = System.currentTimeMillis()
                    val extensions = dev.endlesssea.app.extensions.SourcePriority.orderForSearch(
                        sources = runCatching { registry.enabledCatalogExtensions() }
                            .getOrDefault(emptyList()),
                        manualOrder = prefs.sourcePriority.value,
                        idOf = { (_, ext) -> ext.info.id },
                        nameOf = { (_, ext) -> ext.info.name },
                        statsOf = { healthMonitor.statsFor(it) },
                        monitorStatusOf = { healthMonitor.statusFor(it) },
                        nowMs = nowMs,
                    )
                        .filter { (_, ext) ->
                            (search.sourcePkg == "ALL" || ext.info.id == search.sourcePkg) &&
                                ext.info.id !in prefs.searchExcluded.value &&
                                !healthMonitor.isPaused(ext.info.id, nowMs)
                        }
                        .take(if (search.sourcePkg == "ALL") 6 else 1)
                    val frozenFilters = dev.endlesssea.extensions.api.model.FilterSet(
                        types = search.types.mapNotNull {
                            runCatching {
                                dev.endlesssea.extensions.api.model.MediaType.valueOf(it)
                            }.getOrNull()
                        }.toSet(),
                        languages = search.langs,
                    )
                    val found = mutableListOf<SearchItemUi>()
                    var anySuccess = false
                    for ((_, ext) in extensions) {
                        if (found.size >= HomeSavedSearch.MAX_ITEMS) break
                        val page = withTimeoutOrNull(8_000) {
                            runCatching {
                                dev.endlesssea.app.withCaptchaRetry {
                                    ext.search(
                                        search.query, page = 1,
                                        filters = frozenFilters,
                                    )
                                }
                            }.getOrNull()
                        } ?: continue
                        anySuccess = true
                        found += page.items.map {
                            SearchItemUi(
                                id = "${ext.info.id}:${it.url}",
                                title = it.title,
                                posterUrl = it.posterUrl,
                                bannerUrl = it.bannerUrl?.takeIf { b -> b.isNotBlank() } ?: it.posterUrl,
                                subtitle = it.year?.toString() ?: it.type.name,
                                rating = it.rating,
                                sourcePkg = ext.info.id,
                                sourceName = ext.info.name,
                                year = it.year,
                                type = it.type,
                            )
                        }
                    }
                    if (anySuccess) {
                        val current = prefs.homeSectionPrefs.value
                        // L'entrée a pu être supprimée pendant l'actualisation.
                        if (HomeCollections.savedSearches(current).any { it.id == search.id }) {
                            prefs.setHomeSectionPrefs(
                                HomeCollections.putSavedSearch(
                                    current,
                                    search.copy(
                                        items = found.distinctBy { it.id }
                                            .take(HomeSavedSearch.MAX_ITEMS),
                                        updatedAtMs = System.currentTimeMillis(),
                                    ),
                                ),
                            )
                        }
                    }
                }
            } finally {
                refreshingSavedSearches = false
            }
        }
    }

    /**
     * §anti-plantage : une extension tierce qui lève une exception (ou un
     * AbstractMethodError sur un vieux.esx) remontait jusqu'au scope du
     * ViewModel et FERMAIT l'application dès l'ouverture de l'accueil.
     * Tous les lancements passent maintenant par ce garde-fou.
     */
    private val safeHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
        dev.endlesssea.core.diag.EsLog.w("Home", "HomeViewModel", "erreur ignorée sur l'accueil", e.javaClass.simpleName)
        _uiState.value = _uiState.value.copy(loading = false)
    }

    private fun safeLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
        viewModelScope.launch(safeHandler) {
            // §balayage-I : l'annulation se propage (sinon un chargement
            // annulé publiait encore son état par-dessus le nouveau).
            try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) { safeHandler.handleException(coroutineContext, e) }
        }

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
        // §tranche2 : résumé local des téléchargements pour le bloc accueil.
        safeLaunch {
            downloadsDao.observeAllOrdered().collect { tasks ->
                _uiState.update { state ->
                    state.copy(
                        downloadsActive = tasks.count {
                            it.status in setOf("QUEUED", "PROBING", "DOWNLOADING", "PAUSED")
                        },
                        downloadsCompleted = tasks.count { it.status == "COMPLETED" },
                        downloadTitles = tasks.take(3).map { it.fileName },
                    )
                }
            }
        }
        // Les préférences de rangées pilotent aussi la bannière : l'état les
        // porte pour que `featured` se recalcule dès qu'elles changent.
        safeLaunch {
            prefs.homeSectionPrefs.collect { sectionPrefs ->
                _uiState.update { it.copy(sectionPrefs = sectionPrefs) }
            }
        }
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
                _uiState.update { st -> st.copy(remoteRows = emptyList()) }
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
            // §chantier-L : souvenirs + objectif hebdo, faits locaux seuls.
            prefs.activeProfileId
                .flatMapLatest { historyDao.observeAll(it) }
                .collect { history ->
                    val bounded = history.take(400)
                    val titles = bounded.map { it.mediaId }.distinct().associateWith { id ->
                        mediaDao.byId(id)?.let { it.customTitle?.takeIf { t -> t.isNotBlank() } ?: it.title }
                    }
                    val events = bounded.mapNotNull { h ->
                        val title = titles[h.mediaId] ?: return@mapNotNull null
                        dev.endlesssea.app.crossapp.WatchMemoryEvent(
                            titleId = h.mediaId,
                            title = title,
                            episodeLabel = episodeLabel(h.episodeId),
                            watchedAtMs = h.updatedAt,
                            completed = h.watched,
                        )
                    }
                    val today = java.time.LocalDate.now()
                    val mondayMs = java.time.LocalDate.ofEpochDay(
                        dev.endlesssea.app.refplus.ListesPersonnelles.lundiDe(today.toEpochDay()),
                    ).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    val weekly = bounded
                        .filter { it.updatedAt >= mondayMs }
                        .map { it.mediaId }.distinct().size
                    // §tranche15-C : « À suivre » — dernier épisode terminé,
                    // suite connue, aucun épisode en cours. Totaux connus
                    // seulement (media.episodeCount), jamais estimés.
                    val profileId = prefs.activeProfileId.value
                    val libraryEntries = runCatching { libraryDao.all(profileId) }
                        .getOrDefault(emptyList())
                    val byMedia = history.groupBy { it.mediaId }
                    val nextUpCandidates = libraryEntries.take(500).mapNotNull { entry ->
                        val rows = byMedia[entry.mediaId].orEmpty()
                        if (rows.isEmpty()) return@mapNotNull null
                        val media = mediaDao.byId(entry.mediaId) ?: return@mapNotNull null
                        dev.endlesssea.app.ui.surfaces.SurfacesLogic.NextUpCandidate(
                            mediaId = entry.mediaId,
                            title = media.customTitle?.takeIf { it.isNotBlank() } ?: media.title,
                            posterUrl = media.customCoverUri ?: media.posterUrl,
                            bannerUrl = media.bannerUrl,
                            watchedCount = rows.count { it.watched },
                            episodeCount = media.episodeCount,
                            hasUnfinished = rows.any { !it.watched && it.positionMs > 0L },
                            status = entry.status,
                            favorite = entry.favorite,
                            lastWatchedAtMs = rows.maxOfOrNull { it.updatedAt } ?: 0L,
                            year = media.year,
                            rating = media.rating,
                            typeName = media.type,
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        memoryEvents = events,
                        weeklyWatchedTitles = weekly,
                        nextUp = dev.endlesssea.app.ui.surfaces.SurfacesLogic
                            .nextUp(nextUpCandidates),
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
                                positionMs = h.positionMs,
                                durationMs = h.durationMs,
                                updatedAtMs = h.updatedAt,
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
                            positionMs = h.positionMs,
                            durationMs = h.durationMs,
                            updatedAtMs = h.updatedAt,
                        )
                        else -> null
                    }
                }.distinctBy { it.id }.take(12)
                val enriched = attachPreloadBadges(items)
                _uiState.value = _uiState.value.copy(continueWatching = enriched)
                // §chantier-M : préchargement = appel automatique public.
                if (!prefs.batteryOptimization.value && !prefs.dataSaver.value &&
                    dev.endlesssea.app.net.MobileData.availability(context)
                        .allowsAutomaticPublicCall
                ) {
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
        safeLaunch {
            // §restes-t2 : pool local des collections vivantes. Lecture
            // bornée (500 entrées) de données déjà en base, aucun réseau.
            prefs.activeProfileId
                .flatMapLatest { profileId -> libraryDao.observeAll(profileId) }
                .collect { entries ->
                    val pool = entries.take(500).mapNotNull { entry ->
                        val media = mediaDao.byId(entry.mediaId) ?: return@mapNotNull null
                        LivingCandidate(
                            item = media.toUi(),
                            category = entry.category,
                            status = entry.status,
                            favorite = entry.favorite,
                        )
                    }
                    _uiState.update { it.copy(libraryPool = pool) }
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
     * La rangee « Reprendre » affiche **une carte par serie**:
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
    private var loadRemoteJob: kotlinx.coroutines.Job? = null

    fun loadRemote(force: Boolean = false) {
        // §balayage-I : le dernier chargement gagne ; tirer-pour-rafraîchir
        // pendant un chargement annule l'ancien au lieu de doubler les
        // requêtes et de publier des rangées périmées par-dessus.
        loadRemoteJob?.cancel()
        loadRemoteJob = safeLaunch {
        if (force) dev.endlesssea.app.ui.explore.CatalogPageCache.invalidate()
        val extensions = runCatching { registry.enabledCatalogExtensions() }.getOrDefault(emptyList())
            .bySourcePriority(prefs.sourcePriority.value)
        // §chantier-M : sans aucun réseau, ne pas interroger les sources
        // (squelette pendant des minutes, puis échec) — l'accueil local
        // s'affiche tout de suite et les sources sont dites indisponibles.
        // En hors-ligne strict, l'appel part : un catalogue domestique
        // (LAN) reste possible, les hôtes publics échouent vite.
        val availability = dev.endlesssea.app.net.MobileData.availability(context)
        _uiState.update {
            it.copy(
                loading = true, extensionCount = extensions.size,
                unavailableSources = emptyList(), networkAvailability = availability,
            )
        }
        if (extensions.isEmpty()) {
            _uiState.update { it.copy(loading = false) }
            return@safeLaunch
        }
        if (!availability.allowsCatalogCall) {
            _uiState.update {
                it.copy(
                    loading = false,
                    unavailableSources = extensions.map { (_, ext) -> ext.info.name }
                        .distinct().sorted(),
                )
            }
            return@safeLaunch
        }
        val (categories, itemCap) = homeBudget(extensions.size)
        val gate = Semaphore(2)
        val unavailable = java.util.Collections.synchronizedList(mutableListOf<String>())
        // §chantier-M : échéance globale — avec beaucoup de sources lentes,
        // le squelette pouvait durer des minutes. Au-delà, les rangées déjà
        // publiées restent et les sources restantes sont dites
        // indisponibles (réessai manuel possible).
        val finished = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        withTimeoutOrNull(30_000) {
        coroutineScope {
            extensions.map { (_, ext) ->
                async(Dispatchers.IO) {
                    gate.withPermit {
                        val result = runCatching { rowsFor(ext, categories, itemCap) }
                        if (result.exceptionOrNull() is kotlinx.coroutines.CancellationException) {
                            throw result.exceptionOrNull()!!
                        }
                        val (rows, failed) = result.getOrDefault(emptyList<HomeRowUi>() to true)
                        finished += ext.info.id
                        if (failed && rows.isEmpty()) unavailable += ext.info.name
                        publishRemoteRows(rows)
                    }
                }
            }.forEach { runCatching { it.await() } }
        }
        }
        val timedOut = extensions.filter { (_, ext) -> ext.info.id !in finished }
            .map { (_, ext) -> ext.info.name }
        _uiState.update {
            it.copy(
                loading = false,
                unavailableSources = (unavailable + timedOut).distinct().sorted(),
            )
        }
        }
    }

    private fun homeBudget(extensionCount: Int): Pair<Int, Int> = when {
        extensionCount >= 12 -> 1 to 8
        extensionCount >= 6 -> 1 to 12
        else -> 2 to 16
    }

    /** @return rangées + vrai si au moins une rubrique a échoué/expiré. */
    private suspend fun rowsFor(
        ext: dev.endlesssea.extensions.api.EsExtension,
        maxCategories: Int,
        itemCap: Int,
    ): Pair<List<HomeRowUi>, Boolean> {
        var failed = false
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
            }
            if (page == null) { failed = true; continue }
            if (page.items.isEmpty()) continue
            // §balayage-I : dédup avant plafond (clés Lazy uniques même si
            // la source répète un titre dans la même rubrique).
            val items = page.items.distinctBy { it.url }.take(itemCap).map {
                SearchItemUi(
                    id = "${ext.info.id}:${it.url}",
                    title = it.title,
                    posterUrl = it.posterUrl,
                    bannerUrl = it.bannerUrl?.takeIf { b -> b.isNotBlank() } ?: it.posterUrl,
                    subtitle = it.year?.toString() ?: it.type.name,
                    rating = it.rating,
                    audioLangs = it.audioLangs.map { lang -> lang.name },
                )
            }
            val label = cat.title.takeUnless { it.isBlank() || it.equals(ext.info.name, true) } ?: "Catalogue"
            rows += HomeRowUi(
                label, items,
                sourcePkg = ext.info.id,
                sourceName = ext.info.name,
                iconUrl = ext.info.iconUrl,
                category = key,
                // Classé sur la page reçue, pas sur `items`: `itemCap`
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
        return rows to failed
    }

    private fun publishRemoteRows(incoming: List<HomeRowUi>) {
        if (incoming.isEmpty()) return
        _uiState.update { state ->
            val merged = (state.remoteRows.filterNot { old ->
                incoming.any { it.sourcePkg == old.sourcePkg && it.category == old.category }
            } + incoming).sortedBy { it.title }
            state.copy(loading = false, remoteRows = merged)
        }
        HomeCatalogCache.write(context, _uiState.value.remoteRows)
    }

    private fun dev.endlesssea.data.db.MediaEntity.toUi(): SearchItemUi {
        // Genres déjà stockés localement (collections vivantes, badges,
        // suggestions) : parsing borné, illisible = aucun genre.
        val genres = runCatching {
            val array = org.json.JSONArray(genresJson)
            (0 until minOf(array.length(), 12)).mapNotNull { i ->
                array.optString(i).trim().takeIf { it.isNotEmpty() }
            }
        }.getOrDefault(emptyList())
        return SearchItemUi(
            id = id,
            title = customTitle?.takeIf { it.isNotBlank() } ?: title,
            posterUrl = customCoverUri?.takeIf { it.isNotBlank() } ?: posterUrl,
            bannerUrl = bannerUrl ?: posterUrl,
            subtitle = synopsis?.take(140),
            rating = rating,
            sourcePkg = extensionId,
            genres = genres,
            year = year,
            type = runCatching {
                dev.endlesssea.extensions.api.model.MediaType.valueOf(type)
            }.getOrNull(),
            statusLabel = status,
            episodeCount = episodeCount,
        )
    }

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
        val rows: List<HomeRowUi> = kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching { rowsFor(ext, maxCategories = 6, itemCap = 16).first }
                .getOrDefault(emptyList())
        }
        publishRemoteRows(rows)
        _uiState.update { it.copy(loading = false) }
    }

    fun onAddToLibrary(mediaId: String) = safeLaunch {
        val profileId = prefs.activeProfileId.value
        if (libraryDao.contains(profileId, mediaId)) {
            libraryDao.remove(profileId, mediaId)
            _uiState.update { state ->
                state.copy(pinned = state.pinned.filterNot { it.id == mediaId })
            }
            HomeCatalogCache.writePins(context, _uiState.value.pinned)
            return@safeLaunch
        }

        val state = _uiState.value
        val row = state.remoteRows.firstOrNull { row -> row.items.any { it.id == mediaId } }
        val item = sequenceOf(
            row?.items?.firstOrNull { it.id == mediaId },
            state.featured.firstOrNull { it.id == mediaId },
            state.recent.firstOrNull { it.id == mediaId },
            state.favorites.firstOrNull { it.id == mediaId },
            state.pinned.firstOrNull { it.id == mediaId },
            state.libraryPool.firstOrNull { it.item.id == mediaId }?.item,
        ).filterNotNull().firstOrNull()?.copy(
            sourcePkg = row?.sourcePkg.orEmpty().ifBlank { mediaId.substringBefore(':') },
        ) ?: return@safeLaunch

        if (mediaDao.byId(mediaId) == null) {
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
                category = when (item.type?.name) {
                    "MOVIE" -> "FILMS"
                    "SERIES" -> "SERIES"
                    "ANIME" -> "ANIME"
                    else -> "CUSTOM"
                },
                status = "WISHLIST",
                profileId = profileId,
            ),
        )
        val next = listOf(item) + state.pinned.filterNot { it.id == item.id }
        _uiState.update { it.copy(pinned = next.take(12)) }
        HomeCatalogCache.writePins(context, next)
    }

    private fun restoreCachedRows() {
        val cached = HomeCatalogCache.read(context)
        if (cached.isEmpty()) return
        _uiState.update { it.copy(loading = false, remoteRows = cached) }
    }
}
