package dev.endlesssea.app.ui.search

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.extensions.SourceHealthMonitor
import dev.endlesssea.app.extensions.SourcePriority
import dev.endlesssea.app.extensions.bySourcePriority
import dev.endlesssea.app.search.KeywordBlacklist
import dev.endlesssea.app.search.SearchLocalPrefs
import dev.endlesssea.app.search.SearchSessionStore
import dev.endlesssea.app.search.SourceAlternatives
import dev.endlesssea.core.identity.CanonicalIdentity
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.SearchHistoryDao
import dev.endlesssea.data.db.SearchHistoryEntity
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Alternative trouvée sur une autre source existante (§es-133). */
data class AlternativeUi(
    val item: SearchItemUi,
    /** Score d'identité canonique 0..1. */
    val score: Double,
    /** Vrai si l'identité est certaine (id externe) ou forte (≥ 0,90). */
    val confident: Boolean,
)

data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<SearchItemUi> = emptyList(),
    /** Échec visible par source, clé = id d'extension. */
    val perExtensionErrors: Map<String, String> = emptyMap(),
    /** §es-070 : pagination/pause par source, clé = id d'extension. */
    val perSource: Map<String, SearchPagination.SourcePageState> = emptyMap(),
    /** §es-072 : suggestions locales anti-rebond. */
    val suggestions: List<SearchSuggestions.Suggestion> = emptyList(),
    /** §es-230 : résultats masqués par la liste noire locale (jamais silencieux). */
    val hiddenByBlacklist: Int = 0,
    /** Types sélectionnés (« ANIME », « MOVIE », « SERIES ») — transmis aux sources. */
    val selTypes: Set<String> = emptySet(),
    /** Langues sélectionnées (« vf », « vostfr », « vo »). */
    val selLangs: Set<String> = emptySet(),
    /** Filtre historique : "ALL" ou source unique. */
    val sourceFilter: String = "ALL",
    /** Sites explicitement sélectionnés ; vide = tous. */
    val selectedSources: Set<String> = emptySet(),
    /** Retour de sauvegarde de recherche : "saved" | "exists" | "full" | null. */
    val savedSearchFeedback: String? = null,
    /** §es-133 : alternatives du titre visé, null si panneau fermé. */
    val alternativesFor: String? = null,
    val alternativesLoading: Boolean = false,
    val alternatives: List<AlternativeUi> = emptyList(),
    val discoveryFilter: dev.endlesssea.app.search.AdvancedDiscoveryFilter = dev.endlesssea.app.search.AdvancedDiscoveryFilter(),
    val discoveryLoading: Boolean = false,
    val discoveryResults: List<dev.endlesssea.app.search.AdvancedDiscoveryHit> = emptyList(),
    /** §audit-13b : échec/vide de découverte dit, pas un panneau qui disparaît. */
    val discoveryMessage: String? = null,
    /** §chantier-M : résultats déjà sur l'appareil (bibliothèque, historique,
     * téléchargements, fichiers locaux) — affichés avant les sources,
     * seuls résultats possibles sans source ni réseau. */
    val localHits: List<dev.endlesssea.app.search.LocalHit> = emptyList(),
    /** §chantier-M : état réseau (état vide honnête, aucun appel imposé). */
    val networkAvailability: dev.endlesssea.core.net.NetworkAvailability =
        dev.endlesssea.core.net.NetworkAvailability.ONLINE,
    /** Nombre de sources interrogées à la dernière recherche (0 = aucune). */
    val searchedSourceCount: Int = -1,
)

/**
 * Agrège les recherches de toutes les extensions activées (spec §12) avec débounce,
 * déduplication par extension et erreurs isolées par extension.
 *
 * §tranche3 : pagination par source (page suivante sans relancer les autres,
 * annulable), sources saines d'abord et sources en pause (circuit ouvert)
 * visibles mais non interrogées avec reprise manuelle, suggestions locales,
 * liste noire de mots-clés locale, création de recherche sauvegardée avec
 * filtres figés, alternatives entre sources existantes.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val registry: ExtensionRegistry,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val searchHistoryDao: SearchHistoryDao,
    private val http: okhttp3.OkHttpClient,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val healthMonitor: SourceHealthMonitor,
    private val searchLocalPrefs: SearchLocalPrefs,
    private val searchSession: SearchSessionStore,
    private val mediaDao: dev.endlesssea.data.db.MediaDao,
    private val libraryDao: dev.endlesssea.data.db.LibraryDao,
    private val historyDao: dev.endlesssea.data.db.WatchHistoryDao,
    private val downloadsDao: dev.endlesssea.data.db.DownloadsDao,
    @dagger.hilt.android.qualifiers.ApplicationContext
    private val context: android.content.Context,
) : ViewModel() {

    // §tranche15-C : mémoire de recherche (fréquence + épinglage) en
    // magasin annexe, sans migration Room. Le classement frecency
    // existant (SearchBrain.rankHistory) est enfin branché.
    private val searchMemoryTick = MutableStateFlow(0)
    val searchMemoryVersion: StateFlow<Int> = searchMemoryTick

    fun searchMemoryEntries(): List<dev.endlesssea.app.max13b.SearchBrain.HistoryEntry> =
        dev.endlesssea.app.ui.surfaces.SurfacesStore
            .searchMemory(context, prefs.activeProfileId.value)

    fun toggleSearchPin(query: String) {
        val pinned = searchMemoryEntries()
            .firstOrNull { it.query.equals(query, ignoreCase = true) }?.pinned == true
        dev.endlesssea.app.ui.surfaces.SurfacesStore
            .setSearchPinned(context, prefs.activeProfileId.value, query, !pinned)
        searchMemoryTick.value += 1
    }

    /**
     * §supprimer : retire le téléchargement ET le fichier local d'un média
     * (menu « maintenir » sur une carte en recherche/accueil/bibliothèque).
     * L'espace est récupéré : ligne en base + fichier sur l'appareil.
     */
    fun removeMedia(mediaId: String) {
        safeLaunch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { downloadsDao.deleteByMediaId(mediaId) }
            if (mediaId.startsWith("local:")) {
                runCatching {
                    dev.endlesssea.app.local.LocalVideos.deleteLocal(context, mediaId)
                }
            }
            searchMemoryTick.value += 1
        }
    }

    // §profils : l'historique suit le profil actif et se recharge à la bascule.
    // Épinglées d'abord, puis fréquence × récence (demi-vie 14 jours).
    val searchHistory: StateFlow<List<String>> = combine(
        prefs.activeProfileId
            .flatMapLatest { profileId -> searchHistoryDao.observeRecent(profileId, 25) },
        searchMemoryTick,
    ) { rows, _ ->
        val memory = searchMemoryEntries().associateBy { it.query.lowercase() }
        val entries = rows.map { row ->
            val known = memory[row.query.lowercase()]
            dev.endlesssea.app.max13b.SearchBrain.HistoryEntry(
                query = row.query,
                count = known?.count ?: 1,
                lastAtMs = maxOf(row.timestamp, known?.lastAtMs ?: 0L),
                pinned = known?.pinned ?: false,
            )
        } + memory.values.filter { entry ->
            entry.pinned && rows.none { it.query.equals(entry.query, ignoreCase = true) }
        }
        dev.endlesssea.app.max13b.SearchBrain
            .rankHistory(entries, System.currentTimeMillis(), limit = 25)
            .map { it.query }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** §recherche-sources : liste des sources activables (id, nom) et exclusions. */
    val searchExcluded: StateFlow<Set<String>> = prefs.searchExcluded
    val resultsOnly: StateFlow<Boolean> = prefs.searchResultsOnly

    /** §es-230 : mots-clés bloqués localement. */
    val blockedKeywords: StateFlow<List<String>> = searchLocalPrefs.blockedKeywords

    data class SearchSourceUi(val id: String, val name: String, val iconUrl: String? = null)
    private val _availableSources = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val availableSources: StateFlow<List<Pair<String, String>>> = _availableSources
    private val _sourceItems = MutableStateFlow<List<SearchSourceUi>>(emptyList())
    val sourceItems: StateFlow<List<SearchSourceUi>> = _sourceItems
    fun toggleSearchSource(id: String) {
        prefs.toggleSearchExcluded(id)
        relaunchCurrent()
    }
    fun setResultsOnly(v: Boolean) = prefs.setSearchResultsOnly(v)

    // §audit-13b : compteur de relance explicite. L'ancien truc
    // (requête + " " puis requête) était avalé par la conflation de
    // StateFlow + distinctUntilChanged : changer de source ne relançait
    // souvent rien, l'écran gardait les résultats de l'ancienne sélection.
    private val relaunchTick = MutableStateFlow(0)
    private fun relaunchCurrent() {
        if (_uiState.value.query.isNotBlank()) {
            _uiState.value = _uiState.value.copy(loading = true)
            relaunchTick.value += 1
        }
    }

    // --- Tendances (modele la référence) ------------------------------------------
    // L'ecran de recherche vide n'offrait que l'historique. AniList fournit les
    // titres en vogue sans compte ni cle ; un echec reste silencieux, la
    // section disparait simplement.
    private val _trending = MutableStateFlow<List<String>>(emptyList())
    val trending: StateFlow<List<String>> = _trending

    private fun loadTrending() {
        // §chantier-M : tendances AniList = appel automatique public,
        // jamais en hors-ligne strict ni sans réseau.
        if (!dev.endlesssea.app.net.MobileData.availability(context)
                .allowsAutomaticPublicCall
        ) {
            return
        }
        viewModelScope.launch {
            val titles = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val query = """
                        query { Page(perPage: 12) { media(sort: TRENDING_DESC, type: ANIME) {
                            title { romaji english }
                        } } }
                    """.trimIndent()
                    val payload = org.json.JSONObject().put("query", query).toString()
                    val request = okhttp3.Request.Builder()
                        .url("https://graphql.anilist.co")
                        .post(payload.toRequestBody("application/json".toMediaType()))
                        .header("Accept", "application/json")
                        .build()
                    val body = http.newCall(request).execute().use { r ->
                        if (!r.isSuccessful) error("AniList indisponible")
                        r.body?.string().orEmpty()
                    }
                    val arr = org.json.JSONObject(body)
                        .optJSONObject("data")?.optJSONObject("Page")?.optJSONArray("media")
                    buildList {
                        for (i in 0 until (arr?.length() ?: 0)) {
                            val t = arr?.optJSONObject(i)?.optJSONObject("title")
                            val label = listOfNotNull(
                                t?.optString("english")?.takeIf { it.isNotBlank() && it != "null" },
                                t?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" },
                            ).firstOrNull()
                            if (label != null) add(label)
                        }
                    }.distinct()
                }.getOrDefault(emptyList())
            }
            _trending.value = titles
        }
    }

    private val queryFlow = MutableStateFlow("")
    /** Filtres actifs (type + langue) — transmis aux extensions via FilterSet. */
    private val filtersFlow = MutableStateFlow(dev.endlesssea.extensions.api.model.FilterSet())
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState

    // --- État interne de la recherche courante (§es-070) ---------------------
    private val stateLock = Any()
    /** Résultats bruts non filtrés par la liste noire, ordre d'arrivée. */
    private var rawResults: List<SearchItemUi> = emptyList()
    /** Génération de recherche : toute réponse d'une génération périmée est jetée. */
    @Volatile private var generation: Int = 0
    @Volatile private var activeQuery: String = ""
    @Volatile private var activeFilters: FilterSet = FilterSet()
    /** Source autorisée à recevoir l'action opaque d'une facette ouverte. */
    @Volatile private var activeEntitySource: String? = null
    private val pageJobs = mutableMapOf<String, Job>()
    private var alternativesJob: Job? = null

    init {
        // §recherche-persistence : restaure la session de recherche (query
        // saisi + source sélectionnée) survolant la navigation (retour de
        // fiche, bascule d'onglet, recreation du ViewModel). Priorite : une
        // valeur explicite passee par la navigation (route args) est appliquee
        // ensuite par le SearchScreen via LaunchedEffect — elle ecrase ici.
        val restoreQuery = searchSession.lastQuery.value
        if (restoreQuery.isNotBlank() && _uiState.value.query.isBlank()) {
            _uiState.value = _uiState.value.copy(query = restoreQuery, loading = true)
            queryFlow.value = restoreQuery
        }
        val restoreSources = searchSession.lastSources.value
        if (restoreSources.isNotEmpty() && sourceFilter == "ALL") {
            sourceFilter = restoreSources.singleOrNull() ?: "ALL"
            _uiState.value = _uiState.value.copy(
                sourceFilter = sourceFilter,
                selectedSources = restoreSources,
            )
        }
        loadTrending()
        safeLaunch {
            val loaded = runCatching {
                val extensions = registry.enabledCatalogExtensions().bySourcePriority(prefs.sourcePriority.value)
                prefs.rememberSources(extensions.map { (_, ext) -> ext.info.id } + extensions.map { (_, ext) -> ext.info.name })
                extensions.map { (_, ext) -> SearchSourceUi(ext.info.id, ext.info.name, ext.info.iconUrl) }
            }.getOrDefault(emptyList())
            _sourceItems.value = loaded
            _availableSources.value = loaded.map { it.id to it.name }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(queryFlow, filtersFlow, relaunchTick) { q, f, tick ->
                    Triple(q, f, tick)
                }
                .debounce(350)
                .distinctUntilChanged()
                .filter { it.first.isNotBlank() }
                .flatMapLatest { (query, filters, _) ->
                    kotlinx.coroutines.flow.flow { runSearch(query, filters); emit(Unit) }
                }
                .collect { }
        }
        // §es-072 : suggestions locales, anti-rebond 120 ms, zéro réseau.
        safeLaunch {
            queryFlow
                .debounce(120)
                .distinctUntilChanged()
                .collect { publishSuggestions(it) }
        }
        // §chantier-M : recherche locale (bibliothèque/historique/
        // téléchargements/fichiers), même anti-rebond, zéro réseau.
        safeLaunch {
            queryFlow
                .debounce(120)
                .distinctUntilChanged()
                .collect { query -> publishLocalHits(query) }
        }
        // §es-230 : un changement de liste noire re-filtre sans relancer les sources.
        safeLaunch {
            searchLocalPrefs.blockedKeywords.collect { publishResults() }
        }
    }

    /**
     * §chantier-M : candidats locaux bornés, profil actif respecté.
     * Aucun scan de fichiers déclenché : seul le dernier scan connu
     * ([dev.endlesssea.app.local.LocalLibraryCache]) est interrogé.
     */
    private suspend fun publishLocalHits(query: String) {
        if (query.isBlank()) {
            _uiState.value = _uiState.value.copy(localHits = emptyList())
            return
        }
        val hits = runCatching {
            val profileId = prefs.activeProfileId.value
            val library = libraryDao.all(profileId).take(500)
            val history = historyDao.all(profileId)
                .distinctBy { it.mediaId }.take(500)
            val downloads = downloadsDao.observeAllOrdered().first()
                .filter { it.status == "COMPLETED" && !it.mediaId.isNullOrBlank() }
                .take(500)
            val mediaIds = (library.map { it.mediaId } + history.map { it.mediaId } +
                downloads.mapNotNull { it.mediaId }).distinct()
            val mediaById = mediaIds.chunked(400)
                .flatMap { chunk -> mediaDao.byIds(chunk) }
                .associateBy { it.id }
            fun titleOf(mediaId: String): String? =
                mediaById[mediaId]?.let { it.customTitle?.takeIf { t -> t.isNotBlank() } ?: it.title }
            fun posterOf(mediaId: String): String? =
                mediaById[mediaId]?.let { it.customCoverUri ?: it.posterUrl }
            val candidates = buildList {
                library.forEach { entry ->
                    titleOf(entry.mediaId)?.let { title ->
                        add(
                            dev.endlesssea.app.search.LocalCandidate(
                                mediaId = entry.mediaId,
                                kind = if (entry.favorite) {
                                    dev.endlesssea.app.search.LocalHitKind.FAVORITE
                                } else {
                                    dev.endlesssea.app.search.LocalHitKind.LIBRARY
                                },
                                title = title,
                                posterUrl = posterOf(entry.mediaId),
                                touchedAtMs = entry.addedAt,
                            ),
                        )
                    }
                }
                history.forEach { entry ->
                    titleOf(entry.mediaId)?.let { title ->
                        add(
                            dev.endlesssea.app.search.LocalCandidate(
                                mediaId = entry.mediaId,
                                kind = dev.endlesssea.app.search.LocalHitKind.HISTORY,
                                title = title,
                                posterUrl = posterOf(entry.mediaId),
                                touchedAtMs = entry.updatedAt,
                            ),
                        )
                    }
                }
                downloads.forEach { task ->
                    val mediaId = task.mediaId ?: return@forEach
                    add(
                        dev.endlesssea.app.search.LocalCandidate(
                            mediaId = mediaId,
                            kind = dev.endlesssea.app.search.LocalHitKind.DOWNLOAD,
                            title = titleOf(mediaId)
                                ?: task.fileName.removeSuffix(".part")
                                    .substringBeforeLast('.'),
                            subtitle = task.fileName.removeSuffix(".part"),
                            posterUrl = posterOf(mediaId),
                            touchedAtMs = task.updatedAt,
                        ),
                    )
                }
                dev.endlesssea.app.local.LocalLibraryCache.files.value
                    .take(1000)
                    .forEach { file ->
                        add(
                            dev.endlesssea.app.search.LocalCandidate(
                                mediaId = "local:" + file.parentUri,
                                kind = dev.endlesssea.app.search.LocalHitKind.LOCAL_FILE,
                                title = file.displayName,
                                subtitle = file.name,
                                posterUrl = file.customCoverUri,
                            ),
                        )
                    }
            }
            dev.endlesssea.app.search.LocalSearch.search(candidates, query)
        }.getOrDefault(emptyList())
        if (_uiState.value.query == query) {
            _uiState.value = _uiState.value.copy(localHits = hits)
        }
    }

    private fun publishSuggestions(query: String) {
        val suggestions = SearchSuggestions.suggest(
            query = query,
            history = searchHistory.value,
            trending = _trending.value,
            resultTitles = synchronized(stateLock) { rawResults.map { it.title } },
        )
        if (_uiState.value.query == query) {
            _uiState.value = _uiState.value.copy(suggestions = suggestions)
        }
    }

    /**
     * Publie les résultats bruts : ordre d'affichage existant, puis liste
     * noire locale (masqués comptés). Ne relance aucune source.
     */
    private fun publishResults() {
        val raw = synchronized(stateLock) { rawResults }
        val order = prefs.sourcePriority.value
        val mode = SearchOrdering.Mode.of(prefs.searchResultOrder.value)
        val ordered = SearchOrdering.apply(
            mode = mode,
            items = raw,
            sourceOf = { it.sourcePkg },
            rankOf = { pkg ->
                val name = raw.firstOrNull { it.sourcePkg == pkg }?.sourceName ?: pkg
                dev.endlesssea.app.extensions.sourceRank(order, pkg, name)
            },
        )
        val (visible, hidden) = KeywordBlacklist.partition(
            ordered, searchLocalPrefs.blockedKeywords.value,
        ) { it.title }
        _uiState.value = _uiState.value.copy(results = visible, hiddenByBlacklist = hidden)
    }

    /**
     * §recherche-source : limite la recherche à UNE extension (id de l'extension),
     * ou "ALL" pour interroger toutes les sources activées.
     */
    fun setSourceFilter(id: String) {
        val requested = id.ifBlank { "ALL" }
        if (activeEntitySource != null && requested != activeEntitySource) {
            // Une action `tag:` ne doit jamais fuiter vers une autre extension.
            activeEntitySource = null
            queryFlow.value = _uiState.value.query
        }
        sourceFilter = requested
        val selected = if (sourceFilter == "ALL") emptySet() else setOf(sourceFilter)
        _uiState.value = _uiState.value.copy(
            sourceFilter = sourceFilter,
            selectedSources = selected,
        )
        relaunchCurrent()
        // §recherche-persistence : persiste la source selectionnee pour
        // restauration au retour de navigation.
        searchSession.saveSources(selected)
    }

    /** Sélection multi-sites : toucher plusieurs sources les combine. */
    fun toggleSourceFilter(id: String) {
        if (activeEntitySource != null) {
            activeEntitySource = null
            queryFlow.value = _uiState.value.query
        }
        if (id == "ALL") {
            setSourceFilter("ALL")
            return
        }
        val selected = _uiState.value.selectedSources.toMutableSet().apply {
            if (!add(id)) remove(id)
        }.toSet()
        sourceFilter = selected.singleOrNull() ?: "ALL"
        _uiState.value = _uiState.value.copy(
            sourceFilter = sourceFilter,
            selectedSources = selected,
        )
        relaunchCurrent()
        searchSession.saveSources(selected)
    }

    @Volatile
    private var sourceFilter: String = "ALL"

    fun onQueryChange(query: String) {
        // Toute saisie utilisateur quitte la navigation opaque de facette.
        activeEntitySource = null
        if (query.isBlank()) {
            // Annulation propre : pages en cours et génération invalidées.
            generation++
            alternativesJob?.cancel()
            discoveryJob?.cancel()
            synchronized(stateLock) {
                pageJobs.values.forEach { it.cancel() }
                pageJobs.clear()
                rawResults = emptyList()
            }
            _uiState.value = _uiState.value.copy(
                query = query, loading = false, results = emptyList(),
                perExtensionErrors = emptyMap(), perSource = emptyMap(),
                suggestions = emptyList(), hiddenByBlacklist = 0,
                localHits = emptyList(), searchedSourceCount = -1,
            )
        } else {
            _uiState.value = _uiState.value.copy(query = query, loading = true)
        }
        queryFlow.value = query
        // §recherche-persistence : persiste le query saisi pour restauration
        // au retour de navigation (fiche/onglet).
        searchSession.saveQuery(query)
    }

    /** Ouvre une facette native du site sans tenter de charger une fiche média. */
    fun openSearchEntity(item: SearchItemUi) {
        val action = item.actionQuery?.trim().orEmpty()
        if (action.isBlank() || item.sourcePkg.isBlank()) return
        // La requête opaque n'est envoyée qu'à l'extension qui l'a produite :
        // un préfixe `tag:` Beeg n'a aucun sens pour les autres sources. Le
        // champ visible conserve le libellé humain et l'action n'entre pas
        // dans l'historique de recherche.
        sourceFilter = item.sourcePkg
        activeEntitySource = item.sourcePkg
        _uiState.value = _uiState.value.copy(
            sourceFilter = item.sourcePkg,
            selectedSources = setOf(item.sourcePkg),
            query = item.title,
            loading = true,
            localHits = emptyList(),
            suggestions = emptyList(),
        )
        queryFlow.value = action
    }

    fun submitQuery(query: String = _uiState.value.query) {
        val clean = query.trim()
        if (clean.length < 2) return
        dev.endlesssea.app.ui.surfaces.SurfacesStore.recordSearch(
            context, prefs.activeProfileId.value, clean, System.currentTimeMillis(),
        )
        searchMemoryTick.value += 1
        safeLaunch {
            searchHistoryDao.upsert(
                SearchHistoryEntity(
                    query = clean,
                    timestamp = System.currentTimeMillis(),
                    profileId = prefs.activeProfileId.value,
                ),
            )
        }
        if (query != _uiState.value.query) {
            onQueryChange(clean)
        }
    }

    fun removeHistoryQuery(query: String) {
        dev.endlesssea.app.ui.surfaces.SurfacesStore
            .forgetSearch(context, prefs.activeProfileId.value, query)
        searchMemoryTick.value += 1
        safeLaunch { searchHistoryDao.deleteQuery(prefs.activeProfileId.value, query) }
    }

    fun clearSearchHistory() {
        dev.endlesssea.app.ui.surfaces.SurfacesStore.saveSearchMemory(
            context, prefs.activeProfileId.value, emptyList(),
        )
        searchMemoryTick.value += 1
        safeLaunch { searchHistoryDao.clearAll(prefs.activeProfileId.value) }
    }

    /** Active/désactive un type de média (ANIME/MOVIE/SERIES) et relance la recherche. */
    fun toggleType(type: String) {
        val cur = _uiState.value.selTypes.toMutableSet().apply { if (!add(type)) remove(type) }
        _uiState.value = _uiState.value.copy(selTypes = cur)
        rebuildFilters()
    }

    /** Active/désactive une langue (« vf » / « vostfr » / « vo ») et relance la recherche. */
    fun toggleLang(lang: String) {
        val cur = _uiState.value.selLangs.toMutableSet().apply { if (!add(lang)) remove(lang) }
        _uiState.value = _uiState.value.copy(selLangs = cur)
        rebuildFilters()
    }

    fun clearLangs() {
        _uiState.value = _uiState.value.copy(selLangs = emptySet())
        rebuildFilters()
    }

    private fun rebuildFilters() {
        val st = _uiState.value
        val discovery = st.discoveryFilter
        val selectedTypes = st.selTypes.mapNotNull {
            runCatching { dev.endlesssea.extensions.api.model.MediaType.valueOf(it) }.getOrNull()
        }.toMutableSet()
        when (discovery.format) {
            "TV" -> selectedTypes += dev.endlesssea.extensions.api.model.MediaType.ANIME
            "MOVIE" -> selectedTypes += dev.endlesssea.extensions.api.model.MediaType.MOVIE
            "OVA" -> selectedTypes += dev.endlesssea.extensions.api.model.MediaType.OVA
            "ONA" -> selectedTypes += dev.endlesssea.extensions.api.model.MediaType.ONA
            "SPECIAL" -> selectedTypes += dev.endlesssea.extensions.api.model.MediaType.SPECIAL
        }
        val mediaStatus = when (discovery.status) {
            "RELEASING" -> dev.endlesssea.extensions.api.model.MediaStatus.ONGOING
            "FINISHED" -> dev.endlesssea.extensions.api.model.MediaStatus.COMPLETED
            "NOT_YET_RELEASED" -> dev.endlesssea.extensions.api.model.MediaStatus.UPCOMING
            else -> null
        }
        filtersFlow.value = FilterSet(
            genres = discovery.includeGenres.sorted(),
            years = discovery.year?.let { it..it },
            types = selectedTypes,
            languages = st.selLangs,
            status = mediaStatus,
            // Les extensions qui savent reproduire les filtres de leur site
            // peuvent lire ces clés ; les autres ignorent proprement `extra`.
            extra = buildMap {
                if (discovery.excludeGenres.isNotEmpty()) {
                    put("exclude_genres", discovery.excludeGenres.sorted().joinToString(","))
                }
                if (discovery.season.isNotBlank()) put("season", discovery.season)
                if (discovery.minScorePercent > 0) {
                    put("min_score_percent", discovery.minScorePercent.toString())
                }
                if (discovery.sort.isNotBlank()) put("sort", discovery.sort)
            },
        )
        if (st.query.isNotBlank()) _uiState.value = st.copy(loading = true)
    }

    // --- Liste noire locale (§es-230) ----------------------------------------
    fun addBlockedKeyword(raw: String): Boolean = searchLocalPrefs.addBlockedKeyword(raw)
    fun removeBlockedKeyword(keyword: String) = searchLocalPrefs.removeBlockedKeyword(keyword)
    fun clearBlockedKeywords() = searchLocalPrefs.clearBlockedKeywords()

    // --- Recherche sauvegardée depuis la recherche (§es-034) -----------------

    /**
     * Épingle la recherche courante (requête + source + filtres type/langue
     * figés) en rangée d'accueil, dans le stockage existant. Retour visible
     * via [SearchUiState.savedSearchFeedback].
     */
    fun saveCurrentSearch() {
        val st = _uiState.value
        val clean = st.query.trim().take(120)
        if (clean.length < 2) return
        val current = prefs.homeSectionPrefs.value
        val existing = dev.endlesssea.app.ui.home.HomeCollections.savedSearches(current)
        val feedback = when {
            existing.any {
                it.query.equals(clean, true) && it.sourcePkg == st.sourceFilter &&
                    it.types == st.selTypes && it.langs == st.selLangs
            } -> "exists"
            existing.size >= dev.endlesssea.app.ui.home.HomeSavedSearch.MAX_SAVED_SEARCHES -> "full"
            else -> {
                var next = dev.endlesssea.app.ui.home.HomeCollections.putSavedSearch(
                    current,
                    dev.endlesssea.app.ui.home.HomeSavedSearch(
                        id = "s" + System.currentTimeMillis().toString(36) +
                            (0..9999).random().toString(36),
                        query = clean,
                        sourcePkg = st.sourceFilter,
                        order = existing.size,
                        types = st.selTypes,
                        langs = st.selLangs,
                    ),
                )
                next = dev.endlesssea.app.ui.home.HomeBlocks.encode(
                    next,
                    dev.endlesssea.app.ui.home.HomeBlocks.withEnabled(
                        dev.endlesssea.app.ui.home.HomeBlocks.resolve(next),
                        dev.endlesssea.app.ui.home.HomeBlockKind.SAVED_SEARCHES,
                        true,
                    ),
                )
                prefs.setHomeSectionPrefs(next)
                "saved"
            }
        }
        _uiState.value = _uiState.value.copy(savedSearchFeedback = feedback)
    }

    fun clearSavedSearchFeedback() {
        _uiState.value = _uiState.value.copy(savedSearchFeedback = null)
    }

    // --- Pagination par source (§es-070) -------------------------------------

    /**
     * Page suivante d'**une seule** source, avec la requête et les filtres
     * figés de la recherche courante. Les autres sources ne sont pas
     * relancées. Annulable par une nouvelle requête (génération).
     */
    fun loadMore(sourcePkg: String) {
        val state = _uiState.value.perSource[sourcePkg] ?: return
        val begun = SearchPagination.beginLoadMore(state) ?: return
        val nextPage = begun.page + 1
        val gen = generation
        val query = activeQuery
        val filters = activeFilters
        if (query.isBlank()) return
        updatePerSource(begun)
        val job = safeLaunch {
            val startedAt = System.currentTimeMillis()
            try {
                val ext = registry.enabledCatalogExtensions()
                    .firstOrNull { (_, e) -> e.info.id == sourcePkg }?.second
                    ?: throw SourceException.SourceUnavailable()
                val page = searchPage(ext, query, nextPage, filters)
                if (gen != generation) return@safeLaunch
                healthMonitor.recordOutcome(
                    sourcePkg, true, System.currentTimeMillis() - startedAt,
                )
                analytics.recordUsage(
                    extensionId = sourcePkg,
                    action = dev.endlesssea.core.analytics.ExtensionUsageAction.SEARCH,
                    success = true,
                    durationMs = System.currentTimeMillis() - startedAt,
                    resultCount = page.items.size,
                )
                val incoming = page.items.toUi(sourcePkg, ext.info.name)
                val freshCount = synchronized(stateLock) {
                    val known = rawResults.mapTo(HashSet()) { it.id }
                    val fresh = incoming.filter { known.add(it.id) }
                    rawResults = SearchPagination.mergePage(rawResults, sourcePkg, incoming)
                    fresh.size
                }
                val current = _uiState.value.perSource[sourcePkg] ?: begun
                updatePerSource(
                    SearchPagination.applyPage(current, page.page, page.hasNextPage, freshCount),
                )
                publishResults()
            } catch (ce: CancellationException) {
                if (gen == generation) {
                    _uiState.value.perSource[sourcePkg]?.let {
                        updatePerSource(SearchPagination.applyCancelled(it))
                    }
                }
                throw ce
            } catch (e: Exception) {
                if (gen != generation) return@safeLaunch
                healthMonitor.recordOutcome(
                    sourcePkg, false, System.currentTimeMillis() - startedAt,
                )
                val current = _uiState.value.perSource[sourcePkg] ?: begun
                updatePerSource(SearchPagination.applyError(current, userMessage(e)))
            }
        }
        synchronized(stateLock) { pageJobs[sourcePkg] = job }
    }

    /**
     * Réessaie **une** source (en pause ou en échec) à la page 1, en forçant
     * malgré le circuit ouvert. Remplace ses résultats, sans toucher aux autres.
     */
    fun retrySource(sourcePkg: String) {
        val gen = generation
        val query = activeQuery.ifBlank { _uiState.value.query.trim() }
        val filters = activeFilters
        if (query.isBlank()) return
        val name = _uiState.value.perSource[sourcePkg]?.sourceName
            ?: _sourceItems.value.firstOrNull { it.id == sourcePkg }?.name
            ?: sourcePkg
        updatePerSource(
            SearchPagination.SourcePageState(
                sourcePkg = sourcePkg, sourceName = name, loadingMore = true,
            ),
        )
        val job = safeLaunch {
            val startedAt = System.currentTimeMillis()
            try {
                val ext = registry.enabledCatalogExtensions()
                    .firstOrNull { (_, e) -> e.info.id == sourcePkg }?.second
                    ?: throw SourceException.SourceUnavailable()
                val page = searchPage(ext, query, 1, filters)
                if (gen != generation) return@safeLaunch
                healthMonitor.recordOutcome(
                    sourcePkg, true, System.currentTimeMillis() - startedAt,
                )
                val incoming = dedupPage(page.items).toUi(sourcePkg, ext.info.name)
                synchronized(stateLock) {
                    rawResults = rawResults.filterNot { it.sourcePkg == sourcePkg } + incoming
                }
                updatePerExtensionError(sourcePkg, null)
                updatePerSource(
                    SearchPagination.afterFirstPage(
                        sourcePkg, ext.info.name, page.hasNextPage, incoming.size,
                    ),
                )
                publishResults()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (gen != generation) return@safeLaunch
                healthMonitor.recordOutcome(
                    sourcePkg, false, System.currentTimeMillis() - startedAt,
                )
                updatePerExtensionError(sourcePkg, userMessage(e))
                updatePerSource(
                    SearchPagination.SourcePageState(
                        sourcePkg = sourcePkg, sourceName = name, error = userMessage(e),
                    ),
                )
            }
        }
        synchronized(stateLock) { pageJobs[sourcePkg] = job }
    }

    private fun updatePerSource(state: SearchPagination.SourcePageState) {
        // Appelé depuis les coroutines IO des sources : lecture-modification
        // sérialisée pour ne perdre aucune entrée.
        synchronized(stateLock) {
            _uiState.value = _uiState.value.copy(
                perSource = _uiState.value.perSource + (state.sourcePkg to state),
            )
        }
    }

    private fun updatePerExtensionError(pkg: String, message: String?) {
        synchronized(stateLock) {
            _uiState.value = _uiState.value.copy(
                perExtensionErrors = if (message == null) {
                    _uiState.value.perExtensionErrors - pkg
                } else {
                    _uiState.value.perExtensionErrors + (pkg to message)
                },
            )
        }
    }

    /** Un appel de recherche borné ; un dépassement de délai est un échec visible. */
    private suspend fun searchPage(
        ext: dev.endlesssea.extensions.api.EsExtension,
        query: String,
        page: Int,
        filters: FilterSet,
    ): dev.endlesssea.extensions.api.model.PagedResult<dev.endlesssea.extensions.api.model.SearchItem> {
        val result = kotlinx.coroutines.withTimeoutOrNull(8_000) {
            dev.endlesssea.app.withCaptchaRetry {
                ext.search(query, page = page, filters = filters)
            }
        }
        if (result == null) {
            if (!currentCoroutineContext().isActive) throw CancellationException()
            throw SourceException.NetworkError(java.io.IOException("Délai dépassé"))
        }
        return result
    }

    // --- Alternatives entre sources existantes (§es-133/203) -----------------

    /**
     * Cherche le même titre sur les **autres** sources existantes (borné :
     * [SourceAlternatives.MAX_SOURCES] sources saines d'abord, 8 s chacune),
     * classé par identité canonique. Aucune bascule automatique.
     */
    fun findAlternatives(item: SearchItemUi) {
        alternativesJob?.cancel()
        _uiState.value = _uiState.value.copy(
            alternativesFor = item.title,
            alternativesLoading = true,
            alternatives = emptyList(),
        )
        alternativesJob = safeLaunch {
            val nowMs = System.currentTimeMillis()
            val extensions = SourcePriority.orderForSearch(
                sources = runCatching { registry.enabledCatalogExtensions() }
                    .getOrDefault(emptyList()),
                manualOrder = prefs.sourcePriority.value,
                idOf = { (_, ext) -> ext.info.id },
                nameOf = { (_, ext) -> ext.info.name },
                statsOf = { healthMonitor.statsFor(it) },
                monitorStatusOf = { healthMonitor.statusFor(it) },
                nowMs = nowMs,
            ).filter { (_, ext) ->
                ext.info.id != item.sourcePkg &&
                    ext.info.id !in prefs.searchExcluded.value &&
                    !healthMonitor.isPaused(ext.info.id, nowMs)
            }.take(SourceAlternatives.MAX_SOURCES)

            val candidates = coroutineScope {
                extensions.map { (_, ext) ->
                    async(kotlinx.coroutines.Dispatchers.IO) {
                        // Certains catalogues indexent uniquement le titre
                        // japonais/anglais. On tente au plus deux variantes
                        // distinctes pour garder la recherche rapide.
                        val queries = (listOf(item.title) + item.altTitles)
                            .filter { it.isNotBlank() }.distinct().take(3)
                        val hits = queries.flatMap { candidateTitle ->
                            runCatching {
                                searchPage(ext, candidateTitle, 1, FilterSet()).items
                            }.getOrDefault(emptyList())
                        }.distinctBy { it.url }
                        hits.map { hit ->
                            SourceAlternatives.Candidate(
                                sourcePkg = ext.info.id,
                                sourceName = ext.info.name,
                                itemId = "${ext.info.id}:${hit.url}",
                                fingerprint = CanonicalIdentity.Fingerprint(
                                    title = hit.title,
                                    altTitles = hit.altTitles,
                                    year = hit.year,
                                    type = hit.type.name,
                                ),
                                sourceHealthy = healthMonitor.statusFor(ext.info.id) !=
                                    dev.endlesssea.app.extensions.SourceHealthStatus.DOWN,
                            ) to hit
                        }
                    }
                }.flatMap { it.await() }
            }
            val byItemId = candidates.associate { (candidate, hit) -> candidate.itemId to hit }
            val ranked = SourceAlternatives.rank(
                target = CanonicalIdentity.Fingerprint(
                    title = item.title, year = item.year, type = item.type?.name,
                ),
                originSourcePkg = item.sourcePkg,
                candidates = candidates.map { it.first },
            )
            if (_uiState.value.alternativesFor != item.title) return@safeLaunch
            _uiState.value = _uiState.value.copy(
                alternativesLoading = false,
                alternatives = ranked.map { entry ->
                    val hit = byItemId[entry.candidate.itemId]
                    AlternativeUi(
                        item = SearchItemUi(
                            id = entry.candidate.itemId,
                            title = hit?.title ?: item.title,
                            posterUrl = hit?.posterUrl,
                            subtitle = hit?.type?.name,
                            rating = hit?.rating,
                            audioLangs = hit?.audioLangs?.map { it.name }.orEmpty(),
                            sourcePkg = entry.candidate.sourcePkg,
                            sourceName = entry.candidate.sourceName,
                            genres = hit?.genres.orEmpty(),
                            year = hit?.year,
                            type = hit?.type,
                        ),
                        score = entry.score,
                        confident = entry.verdict is CanonicalIdentity.Verdict.ExactExternal ||
                            entry.verdict is CanonicalIdentity.Verdict.StrongTitle,
                    )
                },
            )
        }
    }

    fun dismissAlternatives() {
        alternativesJob?.cancel()
        _uiState.value = _uiState.value.copy(
            alternativesFor = null, alternativesLoading = false, alternatives = emptyList(),
        )
    }

    fun updateDiscoveryFilter(transform: (dev.endlesssea.app.search.AdvancedDiscoveryFilter) -> dev.endlesssea.app.search.AdvancedDiscoveryFilter) {
        val next = transform(_uiState.value.discoveryFilter)
        _uiState.value = _uiState.value.copy(discoveryFilter = next)
        // Genre, année, format et statut sont aussi transmis aux extensions :
        // une source peut ainsi appliquer les vrais filtres de son site.
        rebuildFilters()
    }

    fun resetDiscoveryFilter() {
        _uiState.value = _uiState.value.copy(
            discoveryFilter = dev.endlesssea.app.search.AdvancedDiscoveryFilter(),
            discoveryResults = emptyList(),
            discoveryMessage = null,
        )
        rebuildFilters()
    }

    fun discoverCatalog(filter: dev.endlesssea.app.search.AdvancedDiscoveryFilter = _uiState.value.discoveryFilter) {
        val effective = if (filter.query.isBlank() && _uiState.value.query.isNotBlank()) {
            filter.copy(query = _uiState.value.query)
        } else {
            filter
        }
        _uiState.value = _uiState.value.copy(
            discoveryFilter = effective, discoveryLoading = true, discoveryMessage = null,
        )
        discoveryJob?.cancel()
        discoveryJob = safeLaunch {
            val availability = dev.endlesssea.app.net.MobileData.availability(context)
            if (!availability.allowsAutomaticPublicCall) {
                _uiState.value = _uiState.value.copy(
                    discoveryLoading = false, discoveryResults = emptyList(),
                    discoveryMessage = availability.emptyStateMessage(),
                )
                return@safeLaunch
            }
            val hits = runCatching {
                dev.endlesssea.app.search.AdvancedSearchHelper.discoverAniList(http, effective)
            }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                discoveryLoading = false, discoveryResults = hits,
                discoveryMessage = if (hits.isEmpty()) {
                    "Aucun titre AniList pour ces critères (ou service injoignable)."
                } else {
                    null
                },
            )
        }
    }

    private var discoveryJob: Job? = null

    fun clearDiscoveryResults() {
        discoveryJob?.cancel()
        _uiState.value = _uiState.value.copy(
            discoveryFilter = dev.endlesssea.app.search.AdvancedDiscoveryFilter(),
            discoveryResults = emptyList(),
            discoveryLoading = false,
            discoveryMessage = null,
        )
    }

    /**
     * Requête fan-out sur les extensions actives, en parallèle, erreurs isolées.
     * Sources saines d'abord ; source en pause (circuit ouvert) non interrogée
     * mais visible avec reprise manuelle. Publication incrémentale.
     */
    private suspend fun runSearch(query: String, filters: FilterSet) {
        val gen = ++generation
        val trimmed = query.trim()
        activeQuery = trimmed
        activeFilters = filters
        synchronized(stateLock) {
            pageJobs.values.forEach { it.cancel() }
            pageJobs.clear()
            rawResults = emptyList()
        }
        _uiState.value = _uiState.value.copy(
            loading = true,
            perExtensionErrors = emptyMap(),
            perSource = emptyMap(),
        )
        publishResults()
        // §audit-13b : l'historique n'est écrit qu'à la soumission
        // (submitQuery). Avant, chaque requête partielle débouncée
        // (« na », « nar », « naru »…) polluait l'historique du profil.
        // §recherche-par-lien : coller l'adresse d'une page de film ouvre
        // directement sa fiche (voir linkSearch).
        val asLink = linkSearch(trimmed)
        if (asLink != null) {
            if (gen == generation) {
                synchronized(stateLock) { rawResults = asLink }
                publishResults()
                _uiState.value = _uiState.value.copy(loading = false)
            }
            return
        }

        // §chantier-M : sans aucun réseau, les sources ne sont pas
        // interrogées (squelette puis échecs en chaîne, avant) — les
        // résultats locaux ci-dessus restent la réponse. En hors-ligne
        // strict, l'appel part (source domestique possible).
        val availability = dev.endlesssea.app.net.MobileData.availability(context)
        _uiState.value = _uiState.value.copy(networkAvailability = availability)
        if (!availability.allowsCatalogCall) {
            if (gen == generation) {
                _uiState.value = _uiState.value.copy(
                    loading = false, searchedSourceCount = 0,
                )
                publishResults()
            }
            return
        }
        val nowMs = System.currentTimeMillis()
        val extensions = SourcePriority.orderForSearch(
            sources = registry.enabledCatalogExtensions(),
            manualOrder = prefs.sourcePriority.value,
            idOf = { (_, ext) -> ext.info.id },
            nameOf = { (_, ext) -> ext.info.name },
            statsOf = { healthMonitor.statsFor(it) },
            monitorStatusOf = { healthMonitor.statusFor(it) },
            nowMs = nowMs,
        )
            // §recherche-sources : on saute les sources désactivées dans l'écran
            .filter { (_, ext) -> ext.info.id !in prefs.searchExcluded.value }
            .filter { (_, ext) ->
                val selected = _uiState.value.selectedSources
                selected.isEmpty() || ext.info.id in selected
            }
        if (gen == generation) {
            _uiState.value = _uiState.value.copy(searchedSourceCount = extensions.size)
        }

        coroutineScope {
            extensions.map { (_, ext) ->
                async(kotlinx.coroutines.Dispatchers.IO) {
                    val pkg = ext.info.id
                    // §es-076/223 : circuit ouvert = pause visible, pas d'appel.
                    // Une source explicitement choisie seule est toujours essayée.
                    if (sourceFilter == "ALL" && healthMonitor.isPaused(pkg, nowMs)) {
                        if (gen == generation) {
                            updatePerSource(SearchPagination.paused(pkg, ext.info.name))
                        }
                        return@async
                    }
                    val startedAt = System.currentTimeMillis()
                    try {
                        val page = searchPage(ext, query, 1, filters)
                        if (gen != generation) return@async
                        healthMonitor.recordOutcome(
                            pkg, true, System.currentTimeMillis() - startedAt,
                        )
                        analytics.recordUsage(
                            extensionId = pkg,
                            action = dev.endlesssea.core.analytics.ExtensionUsageAction.SEARCH,
                            success = true,
                            durationMs = System.currentTimeMillis() - startedAt,
                            resultCount = page.items.size,
                        )
                        val incoming = dedupPage(page.items).toUi(pkg, ext.info.name)
                        synchronized(stateLock) { rawResults = rawResults + incoming }
                        updatePerSource(
                            SearchPagination.afterFirstPage(
                                pkg, ext.info.name, page.hasNextPage, incoming.size,
                            ),
                        )
                        publishResults()
                        publishSuggestions(_uiState.value.query)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        if (gen != generation) return@async
                        healthMonitor.recordOutcome(
                            pkg, false, System.currentTimeMillis() - startedAt,
                        )
                        analytics.recordUsage(
                            extensionId = pkg,
                            action = dev.endlesssea.core.analytics.ExtensionUsageAction.SEARCH,
                            success = false,
                            rawErrorReason = e.message,
                            throwable = e,
                            durationMs = System.currentTimeMillis() - startedAt,
                        )
                        updatePerExtensionError(pkg, userMessage(e))
                        updatePerSource(
                            SearchPagination.SourcePageState(
                                sourcePkg = pkg,
                                sourceName = ext.info.name,
                                error = userMessage(e),
                            ),
                        )
                    }
                }
            }.forEach { it.await() }
        }
        if (gen == generation) {
            _uiState.value = _uiState.value.copy(loading = false)
            publishResults()
        }
    }

    /** Dédup par extension (titre normalisé + année + type), comme avant. */
    private fun dedupPage(
        items: List<dev.endlesssea.extensions.api.model.SearchItem>,
    ): List<dev.endlesssea.extensions.api.model.SearchItem> =
        items.distinctBy { "${FileNames.normalizedKey(it.title)}#${it.year}#${it.type}" }

    /**
     * Resout une adresse collee dans la recherche en une fiche unique.
     *
     * Rend `null` quand la saisie n'est pas une adresse ou qu'aucune extension
     * active ne couvre ce domaine — l'appelant poursuit alors la recherche
     * texte habituelle.
     */
    private suspend fun linkSearch(raw: String): List<SearchItemUi>? {
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) return null
        val host = runCatching { java.net.URI(raw).host }.getOrNull()
            ?.removePrefix("www.")
            ?.lowercase()
            ?: return null

        val candidates = registry.enabledCatalogExtensions()
            .filter { (_, ext) ->
                val declared = ext.info.sourceUrl
                    ?.let { runCatching { java.net.URI(it).host }.getOrNull() }
                    ?.removePrefix("www.")
                    ?.lowercase()
                // §audit-13b : domaine exact ou sous-domaine seulement.
                // L'égalité d'étiquette (« naruto.evil.com » pour
                // « naruto.com ») envoyait une URL tierce à l'extension.
                declared != null && (
                    host == declared || host.endsWith(".$declared")
                    )
            }
        if (candidates.isEmpty()) return null

        for ((_, ext) in candidates) {
            val details = runCatching {
                kotlinx.coroutines.withTimeoutOrNull(12_000) {
                    dev.endlesssea.app.withCaptchaRetry { ext.load(raw) }
                }
            }.getOrNull() ?: continue

            return listOf(
                SearchItemUi(
                    id = "${ext.info.id}:${details.url.ifBlank { raw }}",
                    title = details.title.ifBlank { host },
                    altTitles = details.altTitles,
                    posterUrl = details.posterUrl,
                    subtitle = details.type.name,
                    rating = null,
                    audioLangs = emptyList(),
                    sourcePkg = ext.info.id,
                    sourceName = ext.info.name,
                ),
            )
        }
        return null
    }

    private fun List<dev.endlesssea.extensions.api.model.SearchItem>.toUi(
        pkg: String,
        srcName: String,
    ): List<SearchItemUi> = map { item ->
        SearchItemUi(
            // id composite « <pkg id>:<url> » — l'écran Détails rappelle cette extension
            id = "$pkg:${item.url}",
            title = item.title,
            altTitles = item.altTitles,
            posterUrl = item.posterUrl,
            subtitle = when (item.resultKind) {
                dev.endlesssea.extensions.api.model.SearchResultKind.MEDIA -> item.type.name
                dev.endlesssea.extensions.api.model.SearchResultKind.CHANNEL -> "Chaîne"
                dev.endlesssea.extensions.api.model.SearchResultKind.GENRE -> "Genre"
                dev.endlesssea.extensions.api.model.SearchResultKind.PERFORMER -> "Interprète"
                dev.endlesssea.extensions.api.model.SearchResultKind.STUDIO -> "Studio"
            } + item.altTitles.firstOrNull()?.let { " · $it" }.orEmpty(),
            rating = item.rating,
            audioLangs = item.audioLangs.map { l -> l.name },
            sourcePkg = pkg,
            sourceName = srcName,
            resultKind = item.resultKind,
            actionQuery = item.actionQuery,
            genres = item.genres,
            year = item.year,
            type = item.type,
        )
    }

    private fun userMessage(e: Exception): String = when (e) {
        is SourceException.SourceUnavailable -> "Source indisponible"
        SourceException.NoResults -> "Aucun résultat"
        is SourceException.CaptchaRequired -> "Vérification requise"
        is SourceException.NetworkError -> "Connexion impossible"
        is SourceException.RateLimited -> "Trop de requêtes"
        else -> "Erreur inconnue"
    }
}
