package dev.endlesssea.app.ui.explore

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeeAllUiState(
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val items: List<SearchItemUi> = emptyList(),
    val hasNextPage: Boolean = false,
    val extensionName: String = "",
    val error: String? = null,
)

/**
 * « Tout voir » : pagine le catalogue principal d'une extension (grille infinie).
 */
@HiltViewModel
class SeeAllViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val registry: ExtensionRegistry,
) : ViewModel() {

    val pkg: String = checkNotNull(savedStateHandle["pkg"])

    /** Rangée de catalogue paginée (« main » si l'extension n'en déclare pas). */
    private val category: String = savedStateHandle["category"] ?: "main"

    private val _uiState = MutableStateFlow(SeeAllUiState())
    val uiState: StateFlow<SeeAllUiState> = _uiState

    private var nextPage = 1
    private var loadJob: kotlinx.coroutines.Job? = null

    init { loadNext() }

    fun loadNext() {
        // §balayage-I : un seul chargement à la fois (les appels rapprochés
        // de la pagination automatique ne lancent plus de requêtes jumelles).
        if (loadJob?.isActive == true) return
        loadJob = safeLaunch {
        val st = _uiState.value
        if (!SeeAllPaging.canLoad(st.loading, st.loadingMore, st.hasNextPage, st.error)) {
            return@safeLaunch
        }
        _uiState.value = st.copy(loading = st.items.isEmpty(), loadingMore = true, error = null)
        runCatching {
            val ext = registry.instance(pkg)
            _uiState.value = _uiState.value.copy(extensionName = ext.info.name)
            // §chantier-M : délai borné — hors ligne, la grille ne tourne
            // plus jusqu'aux timeouts OkHttp en chaîne.
            kotlinx.coroutines.withTimeoutOrNull(12_000) {
                dev.endlesssea.app.withCaptchaRetry {
                    ext.getMainPage(MainPageRequest(category = category, page = nextPage))
                }
            } ?: error("catalogue indisponible")
        }.onSuccess { page ->
            val wrapped = page.items.map {
                SearchItemUi(
                    id = "${pkg}:${it.url}", title = it.title,
                    posterUrl = it.posterUrl,
                    subtitle = it.year?.toString() ?: it.type.name,
                    rating = it.rating,
                    audioLangs = it.audioLangs.map { l -> l.name },
                    sourcePkg = pkg,
                    sourceName = _uiState.value.extensionName,
                    genres = it.genres,
                    year = it.year,
                    type = it.type,
                )
            }
            val merged = SeeAllPaging.merge(_uiState.value.items, wrapped)
            _uiState.value = _uiState.value.copy(
                loading = false, loadingMore = false,
                // §balayage-I : dédup entre pages (clés Lazy uniques).
                items = merged,
                // §audit-13b : une page sans aucun titre nouveau coupe la
                // pagination (sinon grille figée, la pagination auto ne
                // se redéclenche pas sur un état inchangé).
                hasNextPage = page.hasNextPage &&
                    merged.size > _uiState.value.items.size,
            )
            nextPage++
        }.onFailure { e ->
            // §balayage-I : une annulation n'est pas une erreur à afficher.
            if (e is kotlinx.coroutines.CancellationException) throw e
            _uiState.value = _uiState.value.copy(
                loading = false, loadingMore = false,
                error = dev.endlesssea.core.net.OfflinePolicy.humanMessage(e),
            )
        }
        }
    }
}
