package dev.endlesssea.app.ui.search

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.core.util.FileNames
import dev.endlesssea.data.db.SearchHistoryDao
import dev.endlesssea.data.db.SearchHistoryEntity
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import dev.endlesssea.app.extensions.bySourcePriority
import javax.inject.Inject

internal fun isCurrentSearch(
    expectedGeneration: Long,
    currentGeneration: Long,
    expectedSource: String,
    currentSource: String,
): Boolean = expectedGeneration == currentGeneration && expectedSource == currentSource

/** Les exclusions concernent l'agrégation globale, jamais une source ouverte explicitement. */
internal fun shouldSearchSource(sourceId: String, selectedSource: String, excluded: Set<String>): Boolean =
    if (selectedSource == "ALL") sourceId !in excluded else sourceId == selectedSource

/** Nettoie l'historique sans modifier le texte réellement envoyé aux extensions. */
internal fun normalizedSubmittedQuery(raw: String): String = raw.trim().replace("\\s+".toRegex(), " ")

data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<SearchItemUi> = emptyList(),
    val perExtensionErrors: Map<String, String> = emptyMap(),
    /** Types sélectionnés (« ANIME », « MOVIE », « SERIES ») — transmis aux sources. */
    val selTypes: Set<String> = emptySet(),
    /** Langues sélectionnées (« vf », « vostfr », « vo »). */
    val selLangs: Set<String> = emptySet(),
    /** §recherche-source : "ALL" ou l'id de l'extension interrogée seule. */
    val sourceFilter: String = "ALL",
    val discoveryFilter: dev.endlesssea.app.search.AdvancedDiscoveryFilter = dev.endlesssea.app.search.AdvancedDiscoveryFilter(),
    val discoveryLoading: Boolean = false,
    val discoveryResults: List<dev.endlesssea.app.search.AdvancedDiscoveryHit> = emptyList(),
)

/**
 * Agrège les recherches de toutes les extensions activées (spec §12) avec débounce,
 * déduplication (titre normalisé + année + type) et erreurs isolées par extension.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val registry: ExtensionRegistry,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val searchHistoryDao: SearchHistoryDao,
    private val http: okhttp3.OkHttpClient,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
) : ViewModel() {

    // §profils : l'historique suit le profil actif et se recharge à la bascule.
    val searchHistory: StateFlow<List<String>> = prefs.activeProfileId
        .flatMapLatest { profileId -> searchHistoryDao.observeRecent(profileId, 25) }
        .map { rows -> rows.map { it.query } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** §recherche-sources : liste des sources activables (id, nom) et exclusions. */
    val searchExcluded: StateFlow<Set<String>> = prefs.searchExcluded
    val resultsOnly: StateFlow<Boolean> = prefs.searchResultsOnly
    data class SearchSourceUi(val id: String, val name: String, val iconUrl: String? = null)
    private val _availableSources = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val availableSources: StateFlow<List<Pair<String, String>>> = _availableSources
    private val _sourceItems = MutableStateFlow<List<SearchSourceUi>>(emptyList())
    val sourceItems: StateFlow<List<SearchSourceUi>> = _sourceItems
    fun toggleSearchSource(id: String) {
        prefs.toggleSearchExcluded(id)
        rerunCurrentQuery()
    }
    fun enableAllSearchSources() {
        prefs.setSearchExcluded(emptySet())
        rerunCurrentQuery()
    }
    fun disableAllSearchSources() {
        prefs.setSearchExcluded(_availableSources.value.mapTo(linkedSetOf()) { it.first })
        rerunCurrentQuery()
    }
    private fun rerunCurrentQuery() {
        if (_uiState.value.query.isNotBlank()) {
            _uiState.value = _uiState.value.copy(loading = true)
            queryFlow.value = _uiState.value.query + " "
            queryFlow.value = _uiState.value.query
        }
    }
    fun setResultsOnly(v: Boolean) = prefs.setSearchResultsOnly(v)

    // --- Tendances (modele AnymeX) ------------------------------------------
    // L'ecran de recherche vide n'offrait que l'historique. AniList fournit les
    // titres en vogue sans compte ni cle ; un echec reste silencieux, la
    // section disparait simplement.
    private val _trending = MutableStateFlow<List<String>>(emptyList())
    val trending: StateFlow<List<String>> = _trending

    private fun loadTrending() {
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
    private val sourceFilterFlow = MutableStateFlow("ALL")
    private val searchGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    /** Filtres actifs (type + langue) — transmis aux extensions via FilterSet. */
    private val filtersFlow = MutableStateFlow(dev.endlesssea.extensions.api.model.FilterSet())
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState

    init {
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
            kotlinx.coroutines.flow.combine(queryFlow, filtersFlow, sourceFilterFlow) { q, f, source ->
                Triple(q, f, source)
            }
                .debounce(350)
                .distinctUntilChanged()
                .filter { it.first.isNotBlank() }
                .flatMapLatest { (query, filters, source) ->
                    val generation = searchGeneration.get()
                    kotlinx.coroutines.flow.flow {
                        val result = runSearch(query, filters, source, generation)
                        if (isCurrentSearch(generation, searchGeneration.get(), source, sourceFilterFlow.value)) emit(result)
                    }
                }
                .collect { (results, errors) ->
                    _uiState.value = _uiState.value.copy(loading = false, results = results, perExtensionErrors = errors)
                }
        }
    }

    /**
     * §recherche-source : limite la recherche à UNE extension (id de l'extension),
     * ou "ALL" pour interroger toutes les sources activées.
     */
    fun setSourceFilter(id: String) {
        searchGeneration.incrementAndGet()
        val sourceFilter = id.ifBlank { "ALL" }
        _uiState.value = _uiState.value.copy(
            sourceFilter = sourceFilter,
            loading = _uiState.value.query.isNotBlank(),
            results = if (_uiState.value.query.isNotBlank()) emptyList() else _uiState.value.results,
            perExtensionErrors = emptyMap(),
        )
        sourceFilterFlow.value = sourceFilter
    }

    fun onQueryChange(query: String) {
        searchGeneration.incrementAndGet()
        _uiState.value = _uiState.value.copy(query = query, loading = query.isNotBlank(), results = emptyList(), perExtensionErrors = emptyMap())
        queryFlow.value = query
    }

    fun submitQuery(query: String = _uiState.value.query) {
        val clean = normalizedSubmittedQuery(query)
        if (clean.length < 2) return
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
        safeLaunch { searchHistoryDao.deleteQuery(prefs.activeProfileId.value, query) }
    }

    fun clearSearchHistory() {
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
        searchGeneration.incrementAndGet()
        val st = _uiState.value
        filtersFlow.value = FilterSet(
            types = st.selTypes.mapNotNull {
                runCatching { dev.endlesssea.extensions.api.model.MediaType.valueOf(it) }.getOrNull()
            }.toSet(),
            languages = st.selLangs,
        )
        if (st.query.isNotBlank()) _uiState.value = st.copy(loading = true)
    }

    fun updateDiscoveryFilter(transform: (dev.endlesssea.app.search.AdvancedDiscoveryFilter) -> dev.endlesssea.app.search.AdvancedDiscoveryFilter) {
        val next = transform(_uiState.value.discoveryFilter)
        _uiState.value = _uiState.value.copy(discoveryFilter = next)
    }

    fun discoverCatalog(filter: dev.endlesssea.app.search.AdvancedDiscoveryFilter = _uiState.value.discoveryFilter) {
        val effective = if (filter.query.isBlank() && _uiState.value.query.isNotBlank()) {
            filter.copy(query = _uiState.value.query)
        } else {
            filter
        }
        _uiState.value = _uiState.value.copy(discoveryFilter = effective, discoveryLoading = true)
        safeLaunch {
            val hits = runCatching {
                dev.endlesssea.app.search.AdvancedSearchHelper.discoverAniList(http, effective)
            }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(discoveryLoading = false, discoveryResults = hits)
        }
    }

    fun clearDiscoveryResults() {
        _uiState.value = _uiState.value.copy(
            discoveryFilter = dev.endlesssea.app.search.AdvancedDiscoveryFilter(),
            discoveryResults = emptyList(),
            discoveryLoading = false,
        )
    }

    /** Requête fan-out sur les extensions actives, en parallèle, erreurs isolées. */
    private suspend fun runSearch(
        query: String,
        filters: FilterSet = filtersFlow.value,
        sourceSnapshot: String = sourceFilterFlow.value,
        generation: Long = searchGeneration.get(),
    ): Pair<List<SearchItemUi>, Map<String, String>> = coroutineScope {
        val trimmed = query.trim()
        val results = mutableListOf<Triple<dev.endlesssea.extensions.api.model.SearchItem, String, String>>()
        val errors = mutableMapOf<String, String>()

        // §recherche-par-lien : coller l'adresse d'une page de film ouvre
        // directement sa fiche. On confie le lien a l'extension qui sert ce
        // domaine (`sourceUrl` du manifeste) plutot que de le passer en mot-cle
        // a toutes les sources, qui ne rendraient rien. Aucune source
        // reconnue ? on retombe sur la recherche normale, le texte pouvant
        // tout de meme contenir le titre.
        val asLink = linkSearch(trimmed)
        if (asLink != null) {
            return@coroutineScope asLink to errors
        }

        registry.enabledCatalogExtensions().bySourcePriority(prefs.sourcePriority.value)
            // Les exclusions règlent uniquement la recherche « Toutes ».
            // Une recherche ouverte depuis la page d'une extension doit rester
            // utilisable même si cette source est masquée de l'agrégation.
            .filter { (_, ext) ->
                shouldSearchSource(ext.info.id, sourceSnapshot, prefs.searchExcluded.value)
            }
            .map { (name, ext) ->
            async(kotlinx.coroutines.Dispatchers.IO) {
                val startedAt = System.currentTimeMillis()
                runCatching {
                    kotlinx.coroutines.withTimeoutOrNull(8_000) {
                        dev.endlesssea.app.withCaptchaRetry {
                            ext.search(query, page = 1, filters = filters)
                        }
                    } ?: dev.endlesssea.extensions.api.model.PagedResult(emptyList(), 1, false)
                }
                    .onSuccess { page ->
                        analytics.recordUsage(
                            extensionId = ext.info.id,
                            action = dev.endlesssea.core.analytics.ExtensionUsageAction.SEARCH,
                            success = true,
                            durationMs = System.currentTimeMillis() - startedAt,
                            resultCount = page.items.size,
                        )
                        // id composite « <pkg id>:<url> » — l'écran Détails rappelle cette extension
                        val remapPrefix = ext.info.id
                        // §recherche-groupée : on NAME la source et on déduplique PAR extension
                        // (un même titre peut exister sur plusieurs sources — c'est voulu).
                        val remapped = page.items
                            .map { it.copy(id = "$remapPrefix:${it.url}") }
                            .distinctBy { "${FileNames.normalizedKey(it.title)}#${it.year}#${it.type}" }
                            .map { Triple(it, remapPrefix, ext.info.name) }
                        val snapshot = synchronized(results) {
                            results += remapped
                            results.toList()
                        }
                        // Le meme ordre s'applique a la publication
                        // incrementale : sans cela, les resultats sauteraient
                        // de place une fois toutes les sources rentrees.
                        val liveOrder = prefs.sourcePriority.value
                        val liveRanks = snapshot.associate { (_, hitPkg, hitName) ->
                            hitPkg to dev.endlesssea.app.extensions.sourceRank(liveOrder, hitPkg, hitName)
                        }
                        val ordered = SearchOrdering.apply(
                            mode = SearchOrdering.Mode.of(prefs.searchResultOrder.value),
                            items = snapshot,
                            sourceOf = { (_, hitPkg, _) -> hitPkg },
                            rankOf = { hitPkg -> liveRanks[hitPkg] ?: Int.MAX_VALUE },
                        )
                        if (isCurrentSearch(generation, searchGeneration.get(), sourceSnapshot, sourceFilterFlow.value)) {
                            _uiState.value = _uiState.value.copy(loading = true, results = ordered.toUi())
                        }
                    }
                    .onFailure { e ->
                        analytics.recordUsage(
                            extensionId = ext.info.id,
                            action = dev.endlesssea.core.analytics.ExtensionUsageAction.SEARCH,
                            success = false,
                            rawErrorReason = e.message,
                            throwable = e,
                            durationMs = System.currentTimeMillis() - startedAt,
                        )
                        val msg = if (e is SourceException) e.toUserMessage() else "Erreur inconnue"
                        synchronized(errors) { errors[name] = msg }
                    }
            }
        }.forEach { it.await() }
        // items triés par arrivée ; la dédup est DÉJÀ faite par extension.
        // §recherche : par defaut, tourniquet entre les sources plutot que
        // bloc par bloc. Une source prolixe ne repousse plus les autres hors
        // de l'ecran, ce qui etait tout l'interet d'une recherche
        // multi-extensions.
        val order = prefs.sourcePriority.value
        val mode = SearchOrdering.Mode.of(prefs.searchResultOrder.value)
        val ranks = results.associate { (_, hitPkg, hitName) ->
            hitPkg to dev.endlesssea.app.extensions.sourceRank(order, hitPkg, hitName)
        }
        SearchOrdering.apply(
            mode = mode,
            items = results.toList(),
            sourceOf = { (_, pkg, _) -> pkg },
            rankOf = { pkg -> ranks[pkg] ?: Int.MAX_VALUE },
        ).toUi() to errors
    }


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
                // On accepte aussi les sous-domaines et les domaines voisins
                // (« .rest », « .mx »...) en comparant l'etiquette principale.
                declared != null && (
                    host == declared ||
                        host.endsWith(".$declared") ||
                        declared.endsWith(".$host") ||
                        host.substringBefore('.') == declared.substringBefore('.')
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

    private fun List<Triple<dev.endlesssea.extensions.api.model.SearchItem, String, String>>.toUi(): List<SearchItemUi> =
        map { (it, pkg, srcName) ->
            SearchItemUi(
                it.id, it.title, it.posterUrl, subtitle = it.type.name,
                rating = it.rating, audioLangs = it.audioLangs.map { l -> l.name },
                sourcePkg = pkg, sourceName = srcName,
            )
        }

    private fun SourceException.toUserMessage(): String = when (this) {
        is SourceException.SourceUnavailable -> "Source indisponible"
        SourceException.NoResults -> "Aucun résultat"
        is SourceException.CaptchaRequired -> "Vérification requise"
        is SourceException.NetworkError -> "Connexion impossible"
        is SourceException.RateLimited -> "Trop de requêtes"
        else -> message ?: "Erreur inconnue"
    }
}
