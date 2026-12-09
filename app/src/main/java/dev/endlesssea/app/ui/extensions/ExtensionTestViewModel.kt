package dev.endlesssea.app.ui.extensions

import dev.endlesssea.app.ui.common.safeLaunch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.endlesssea.data.db.ExtensionDao
import dev.endlesssea.extensions.api.error.SourceException
import dev.endlesssea.extensions.api.model.FilterSet
import dev.endlesssea.extensions.api.model.LinkRequest
import dev.endlesssea.extensions.api.model.MainPageRequest
import dev.endlesssea.extensions.loader.ExtensionRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

data class ExtensionTestHit(
    val id: String,
    val url: String,
    val title: String,
    val meta: String,
)

data class ExtensionTestUi(
    val name: String = "",
    val status: String = "",
    val busy: Boolean = false,
    val results: List<ExtensionTestHit> = emptyList(),
)

@HiltViewModel
class ExtensionTestViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val registry: ExtensionRegistry,
    private val extensionDao: ExtensionDao,
) : ViewModel() {
    private val pkg = savedStateHandle.get<String>("pkg").orEmpty()
    private val _ui = MutableStateFlow(ExtensionTestUi())
    val ui: StateFlow<ExtensionTestUi> = _ui

    init {
        safeLaunch {
            val stored = runCatching { extensionDao.byId(pkg)?.name }.getOrNull().orEmpty()
            _ui.value = _ui.value.copy(name = stored.ifBlank { pkg }, busy = true, status = "Chargement…")
            val started = System.currentTimeMillis()
            val message = runCatching {
                withTimeout(12_000) {
                    val ext = registry.instance(pkg)
                    val categories = runCatching { ext.categories() }.getOrDefault(emptyList())
                    val home = runCatching {
                        ext.getMainPage(MainPageRequest(categories.firstOrNull()?.key ?: "main", 1))
                    }.getOrNull()
                    _ui.value = _ui.value.copy(name = ext.info.name.ifBlank { stored.ifBlank { pkg } })
                    val rows = categories.size
                    val titles = home?.items?.size ?: 0
                    val ms = System.currentTimeMillis() - started
                    "Chargée · $rows rangée(s) · $titles titre(s) · ${ms} ms"
                }
            }.getOrElse { "Échec · ${shortError(it)}" }
            _ui.value = _ui.value.copy(busy = false, status = message)
        }
    }

    fun search(query: String) {
        val text = query.trim()
        if (text.isEmpty() || pkg.isBlank()) return
        safeLaunch {
            _ui.value = _ui.value.copy(busy = true, status = "Recherche…", results = emptyList())
            val started = System.currentTimeMillis()
            val outcome = runCatching {
                withTimeout(12_000) {
                    registry.instance(pkg).search(text, 1, FilterSet()).items.take(30)
                }
            }
            _ui.value = outcome.fold(
                onSuccess = { items ->
                    _ui.value.copy(
                        busy = false,
                        results = items.map { item ->
                            ExtensionTestHit(
                                id = item.id,
                                url = item.url,
                                title = item.title.ifBlank { item.url },
                                meta = listOfNotNull(item.type.name, item.year?.toString()).joinToString(" · "),
                            )
                        },
                        status = if (items.isEmpty()) "Aucun résultat · ${System.currentTimeMillis() - started} ms"
                        else "${items.size} résultat(s) · ${System.currentTimeMillis() - started} ms",
                    )
                },
                onFailure = {
                    _ui.value.copy(busy = false, results = emptyList(), status = "Échec · ${shortError(it)}")
                },
            )
        }
    }

    fun load(hit: ExtensionTestHit) {
        safeLaunch {
            _ui.value = _ui.value.copy(busy = true, status = "Fiche…")
            val started = System.currentTimeMillis()
            val message = runCatching {
                withTimeout(15_000) {
                    val details = registry.instance(pkg).load(hit.url)
                    val episodes = details.seasons.sumOf { it.episodes.size }
                    val seasons = details.seasons.size
                    "Fiche · $seasons saison(s) · $episodes épisode(s) · ${System.currentTimeMillis() - started} ms"
                }
            }.getOrElse { "Échec · ${shortError(it)}" }
            _ui.value = _ui.value.copy(busy = false, status = message)
        }
    }

    fun links(hit: ExtensionTestHit) {
        safeLaunch {
            _ui.value = _ui.value.copy(busy = true, status = "Liens…")
            val started = System.currentTimeMillis()
            val message = runCatching {
                withTimeout(15_000) {
                    val ext = registry.instance(pkg)
                    val details = ext.load(hit.url)
                    val episode = details.seasons.firstNotNullOfOrNull { it.episodes.firstOrNull() }
                        ?: error("Aucun épisode")
                    val count = ext.loadLinks(LinkRequest(episode, mediaId = hit.id.ifBlank { "$pkg:${hit.url}" })).size
                    "$count lien(s) · ${System.currentTimeMillis() - started} ms"
                }
            }.getOrElse { "Échec · ${shortError(it)}" }
            _ui.value = _ui.value.copy(busy = false, status = message)
        }
    }

    private fun shortError(error: Throwable): String {
        val raw = when (error) {
            is SourceException -> error.message
            else -> error.message
        }.orEmpty().lineSequence().firstOrNull().orEmpty()
        return raw.take(120).ifBlank { "source injoignable" }
    }
}
