package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.app.ui.home.balancedCategories
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import dev.endlesssea.app.extensions.bySourcePriority
import javax.inject.Inject
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.drop

data class ExploreRowUi(
    val title: String,
    val items: List<SearchItemUi>,
    /** Identifiant du paquet d'extension ayant produit la rangée. */
    val pkg: String,
    /** Clé de catalogue (rangée) pour « Tout voir » — « main » si unique. */
    val category: String = "main",
)

data class ExploreExtensionMeta(
    val id: String,
    val name: String,
    val iconUrl: String? = null,
    val types: Set<dev.endlesssea.extensions.api.model.MediaType> = emptySet(),
    val languages: Set<String> = emptySet(),
)

data class ExploreUiState(
    val loading: Boolean = true,
    val rows: List<ExploreRowUi> = emptyList(),
    val errors: Map<String, String> = emptyMap(),
    val extensionCount: Int = 0,
    /** (pkg → nom d'affichage) de toutes les extensions activées, même en erreur. */
    val extensions: List<Pair<String, String>> = emptyList(),
    val extensionMetas: List<ExploreExtensionMeta> = emptyList(),
    /** §chantier-M : état réseau au dernier chargement (état vide honnête). */
    val networkAvailability: dev.endlesssea.core.net.NetworkAvailability =
        dev.endlesssea.core.net.NetworkAvailability.ONLINE,
)

/** Explore (spec §11) : pour chaque extension activée, une rangée de son catalogue principal. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val registry: ExtensionRegistry,
    private val historyDao: dev.endlesssea.data.db.WatchHistoryDao,
    private val mediaDao: dev.endlesssea.data.db.MediaDao,
    private val libraryDao: dev.endlesssea.data.db.LibraryDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    private val extensionSettings: dev.endlesssea.app.data.ExtensionSettingsStore,
    private val analytics: dev.endlesssea.core.analytics.ExtensionAnalyticsTracker,
    private val healthMonitor: dev.endlesssea.app.extensions.SourceHealthMonitor,
    @dagger.hilt.android.qualifiers.ApplicationContext
    private val context: android.content.Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState

    val healthReports = healthMonitor.reports
    val healthChecking = healthMonitor.checking
    fun refreshSourceHealth() = safeLaunch { healthMonitor.checkAllEnabled() }

    private val _suggestions = MutableStateFlow<List<SearchItemUi>>(emptyList())
    val suggestions: StateFlow<List<SearchItemUi>> = _suggestions

    /** §tranche15-C : bibliothèque du profil actif (masquer « déjà chez moi »). */
    data class LibraryKeys(
        val ids: Set<String> = emptySet(),
        val titleYears: Set<Pair<String, Int>> = emptySet(),
    )

    private val _libraryKeys = MutableStateFlow(LibraryKeys())
    val libraryKeys: StateFlow<LibraryKeys> = _libraryKeys
    init {
        refresh()
        safeLaunch {
            prefs.extLanguages
                .drop(1)
                .collect { refresh() }
        }
        safeLaunch {
            prefs.activeProfileId
                .flatMapLatest { libraryDao.observeAll(it) }
                .collect { entries ->
                    val bounded = entries.take(500)
                    val medias = mediaDao.byIds(bounded.map { it.mediaId })
                    _libraryKeys.value = LibraryKeys(
                        ids = bounded.map { it.mediaId }.toSet(),
                        titleYears = medias.mapNotNull { media ->
                            media.year?.let {
                                dev.endlesssea.core.util.FileNames
                                    .normalizedKey(media.title) to it
                            }
                        }.toSet(),
                    )
                }
        }
        safeLaunch {
            kotlinx.coroutines.flow.combine(
                prefs.activeProfileId.flatMapLatest { historyDao.observeAll(it) },
                uiState,
            ) { history, state ->
                history to state
            }.collect { (history, state) ->
                val recent = history.map { it.mediaId }.distinct().take(12)
                // §balayage-I : une requête en lot au lieu de 12 byId.
                val genres = mediaDao.byIds(recent).flatMap { media ->
                    runCatching {
                        val array = org.json.JSONArray(media.genresJson)
                        (0 until array.length()).map { array.getString(it).lowercase() }
                    }.getOrDefault(emptyList())
                }.toSet()
                val candidates = state.rows.filter { row -> genres.any { row.title.lowercase().contains(it) } }
                    .flatMap { it.items }.distinctBy { it.id }.filter { it.id !in recent }.take(20)
                _suggestions.value = candidates
            }
        }
    }

    private companion object {
        /** Plafond de rangées par source sur Explorer (évite un mur avec 14 genres). */
        const val MAX_CATEGORIES_PER_EXT = 6
    }

    /**
     * [force] a vrai vide la memoire courte : c'est ce que fait le bouton
     * « rafraichir », sinon il resservirait exactement la meme page.
     */
    private var refreshJob: kotlinx.coroutines.Job? = null

    fun refresh(force: Boolean = false) {
        // §balayage-I : dernier rafraîchissement gagne (avant : deux
        // refresh concurrents se marchaient sur l'état, le plus lent
        // écrasait le plus récent).
        refreshJob?.cancel()
        refreshJob = safeLaunch {
        if (force) CatalogPageCache.invalidate()
        val selectedLanguages = prefs.extLanguages.value.map { it.lowercase() }.toSet()
        val extensions = registry.enabledCatalogExtensions()
            .bySourcePriority(prefs.sourcePriority.value)
            .filter { (_, ext) ->
                selectedLanguages.isEmpty() || ext.info.languages.isEmpty() ||
                    ext.info.languages.any { it.lowercase() in selectedLanguages }
            }
        val extLabels = extensions.map { (_, ext) -> ext.info.id to ext.info.name }
        val extMetas = extensions.map { (_, ext) ->
            ExploreExtensionMeta(
                id = ext.info.id,
                name = ext.info.name,
                iconUrl = ext.info.iconUrl,
                types = ext.info.types,
                languages = ext.info.languages.toSet(),
            )
        }
        // §chantier-M : sans aucun réseau, aucun appel catalogue (le LAN
        // est aussi injoignable) — état vide clair tout de suite au lieu
        // d'un squelette jusqu'aux timeouts de chaque source. En
        // hors-ligne strict, l'appel part (serveur domestique possible).
        val availability = dev.endlesssea.app.net.MobileData.availability(context)
        _uiState.value = ExploreUiState(
            loading = extensions.isNotEmpty() && availability.allowsCatalogCall,
            extensionCount = extensions.size,
            extensions = extLabels,
            extensionMetas = extMetas,
            networkAvailability = availability,
            errors = if (!availability.allowsCatalogCall) {
                extensions.associate { (_, ext) ->
                    ext.info.name to availability.emptyStateMessage()
                }
            } else {
                emptyMap()
            },
        )
        if (extensions.isEmpty() || !availability.allowsCatalogCall) {
            return@safeLaunch
        }
        val rows = mutableListOf<ExploreRowUi>()
        val errors = mutableMapOf<String, String>()

        // Publication au fil de l'eau : avant, rien ne s'affichait avant
        // la source la plus lente (aucun délai par rubrique : hors ligne,
        // des minutes de squelette).
        fun publish(loading: Boolean) {
            val snapshotRows = synchronized(rows) { rows.sortedBy { it.title } }
            val snapshotErrors = synchronized(errors) { errors.toMap() }
            _uiState.value = ExploreUiState(
                loading = loading,
                rows = snapshotRows,
                errors = snapshotErrors,
                extensionCount = extensions.size,
                extensions = extLabels,
                extensionMetas = extMetas,
                networkAvailability = availability,
            )
        }

        coroutineScope {
            extensions.map { (pkg, ext) ->
                async {
                    // ---- Catalogues par genre : l'extension déclare ses rangées (api≤1 ignoré → « main »)
                    val declared = kotlinx.coroutines.withTimeoutOrNull(6_000) {
                        runCatching { ext.categories() }.getOrDefault(emptyList())
                    }.orEmpty().filter { it.key.isNotBlank() }
                    val catList = if (declared.isEmpty()) {
                        listOf(dev.endlesssea.extensions.api.model.HomeCategory("main", ext.info.name))
                    } else {
                        // Garder visibles les rubriques éditoriales même si une extension
                        // déclare beaucoup de genres avant son planning ou ses actualités.
                        val editorial = listOf(ExploreSpecialKind.PROGRAMS, ExploreSpecialKind.NEWS)
                            .mapNotNull { kind -> declared.firstOrNull { exploreSpecialKind(it.key, it.title) == kind } }
                        val regular = balancedCategories(
                            declared.filter { exploreSpecialKind(it.key, it.title) == null },
                            MAX_CATEGORIES_PER_EXT,
                        )
                        (editorial + regular).distinctBy { it.key }
                    }
                    catList.forEach { cat ->
                        val actualKey = if (declared.isEmpty()) "main" else cat.key
                        val startedAt = System.currentTimeMillis()
                        runCatching {
                            // §double-chargement : passe par la memoire courte
                            // partagee avec l'accueil, qui demande les memes
                            // rubriques aux memes extensions.
                            kotlinx.coroutines.withTimeoutOrNull(12_000) {
                                CatalogPageCache.get(
                                    extensionId = ext.info.id,
                                    request = MainPageRequest(category = actualKey, page = 1),
                                    configurationFingerprint = extensionSettings.cacheFingerprint(ext.info.id, ext.info.version),
                                ) {
                                    dev.endlesssea.app.withCaptchaRetry {
                                        ext.getMainPage(MainPageRequest(category = actualKey, page = 1))
                                    }
                                }
                            } ?: error("catalogue indisponible")
                        }.onSuccess { page ->
                            analytics.recordUsage(
                                extensionId = ext.info.id,
                                action = dev.endlesssea.core.analytics.ExtensionUsageAction.CATALOG,
                                success = true,
                                durationMs = System.currentTimeMillis() - startedAt,
                                resultCount = page.items.size,
                            )
                            if (page.items.isNotEmpty()) {
                                // §balayage-I : métadonnées locales en une
                                // requête par rubrique (avant : 1 par titre).
                                val pageItems = page.items.distinctBy { it.url }.take(20)
                                val cachedById = mediaDao.byIds(
                                    pageItems.map { "${ext.info.id}:${it.url}" },
                                ).associateBy { it.id }
                                val wrapped = ExploreRowUi(
                                    title = cat.title.takeUnless { it.isBlank() || it.equals(ext.info.name, true) } ?: "Catalogue",
                                    pkg = ext.info.id,
                                    category = cat.key,
                                    items = pageItems.map {
                                        val cached = cachedById["${ext.info.id}:${it.url}"]
                                        val genres = runCatching {
                                            val array = org.json.JSONArray(cached?.genresJson ?: "[]")
                                            (0 until array.length()).map { index -> array.getString(index) }
                                        }.getOrDefault(emptyList())
                                        SearchItemUi(
                                            id = "${ext.info.id}:${it.url}", title = it.title,
                                            posterUrl = it.posterUrl,
                                            subtitle = it.year?.toString() ?: it.type.name,
                                            rating = it.rating,
                                            year = it.year ?: cached?.year,
                                            type = it.type,
                                            genres = genres,
                                            audioLangs = it.audioLangs.map { l -> l.name },
                                            sourcePkg = ext.info.id,
                                            sourceName = ext.info.name,
                                        )
                                    },
                                )
                                synchronized(rows) { rows += wrapped }
                                publish(loading = true)
                            }
                        }.onFailure { e ->
                            // §balayage-I : annulation ≠ échec de source
                            // (ne pas fausser santé/analytics).
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            analytics.recordUsage(
                                extensionId = ext.info.id,
                                action = dev.endlesssea.core.analytics.ExtensionUsageAction.CATALOG,
                                success = false,
                                rawErrorReason = e.message,
                                throwable = e,
                                durationMs = System.currentTimeMillis() - startedAt,
                            )
                            // §chantier-M : jamais le message technique brut
                            // (adresse, nom de classe) à l'écran.
                            synchronized(errors) {
                                errors["${ext.info.name} · ${cat.title}"] =
                                    dev.endlesssea.core.net.OfflinePolicy.humanMessage(e)
                            }
                            publish(loading = true)
                        }
                    }
                }
            }.forEach { it.await() }
        }

        publish(loading = false)
        }
    }
}
