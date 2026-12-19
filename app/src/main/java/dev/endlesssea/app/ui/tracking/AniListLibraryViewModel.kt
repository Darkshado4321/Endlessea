package dev.endlesssea.app.ui.tracking

import dev.endlesssea.app.ui.common.safeLaunch

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.tracking.RemoteLibraryEntry
import dev.endlesssea.app.tracking.TrackerRegistry
import dev.endlesssea.app.tracking.TrackerRepository
import dev.endlesssea.app.ui.search.SearchItemUi
import dev.endlesssea.data.db.MediaDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject

internal data class ConnectedListTracker(
    val service: String,
    val label: String,
    val userName: String,
)

internal data class AniListLibraryState(
    val service: String = "ANILIST",
    val account: String? = null,
    val availableServices: List<ConnectedListTracker> = emptyList(),
    val entries: List<RemoteLibraryEntry> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val updatedAt: Long = 0,
    val linked: Map<String, List<String>> = emptyMap(),
    val targets: List<SearchItemUi> = emptyList(),
)

@HiltViewModel
internal class AniListLibraryViewModel @Inject constructor(
    private val repository: TrackerRepository,
    private val mediaDao: MediaDao,
    private val prefs: dev.endlesssea.app.di.AppPrefs,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val listServices = setOf("ANILIST", "MAL", "SIMKL")
    private val _state = MutableStateFlow(AniListLibraryState())
    val state = _state.asStateFlow()
    private var refreshJob: Job? = null

    init {
        safeLaunch {
            repository.accounts
                .map { list ->
                    list.filter { it.enabled && it.service in listServices && it.userName.isNotBlank() }
                        .map { ConnectedListTracker(it.service, TrackerRegistry.LABELS[it.service] ?: it.service, it.userName) }
                }
                .distinctUntilChanged()
                .collectLatest { connected ->
                    val currentService = _state.value.service.takeIf { svc -> connected.any { it.service == svc } }
                        ?: connected.firstOrNull()?.service
                        ?: "ANILIST"
                    val active = connected.firstOrNull { it.service == currentService }
                    _state.value = _state.value.copy(
                        availableServices = connected,
                        service = currentService,
                        account = active?.userName,
                        entries = emptyList(),
                        error = null,
                        updatedAt = 0,
                    )
                    if (active != null) {
                        val cached = withContext(Dispatchers.IO) { readCache(active.service, active.userName) }
                        _state.value = _state.value.copy(entries = cached.first, updatedAt = cached.second)
                        refresh()
                    }
                }
        }
        safeLaunch {
            repository.links.collect { links ->
                val svc = _state.value.service
                _state.value = _state.value.copy(
                    linked = links.filter { it.service == svc }.groupBy({ it.remoteId }, { it.mediaId }),
                )
            }
        }
        safeLaunch {
            mediaDao.observeLibraryMedia(prefs.activeProfileId.value).collect { list ->
                _state.value = _state.value.copy(
                    targets = list.map { SearchItemUi(it.id, it.customTitle ?: it.title, it.customCoverUri ?: it.posterUrl) },
                )
            }
        }
    }

    fun selectService(service: String) {
        val active = _state.value.availableServices.firstOrNull { it.service == service } ?: return
        if (service == _state.value.service && active.userName == _state.value.account) return
        refreshJob?.cancel()
        safeLaunch {
            val cached = withContext(Dispatchers.IO) { readCache(active.service, active.userName) }
            _state.value = _state.value.copy(
                service = active.service,
                account = active.userName,
                entries = cached.first,
                updatedAt = cached.second,
                error = null,
            )
            refresh()
        }
    }

    fun refresh() {
        val service = _state.value.service
        val name = _state.value.account ?: return
        refreshJob?.cancel()
        refreshJob = safeLaunch {
            _state.value = _state.value.copy(busy = true, error = null)
            try {
                val entries = repository.pullLibrary(service)
                val now = System.currentTimeMillis()
                val cacheError = try {
                    withContext(Dispatchers.IO) { writeCache(service, name, entries, now) }
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    "Liste actualisée, mais la copie hors ligne n'a pas pu être enregistrée."
                }
                if (_state.value.service == service && _state.value.account == name) {
                    _state.value = _state.value.copy(entries = entries, busy = false, updatedAt = now, error = cacheError)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.service == service && _state.value.account == name) {
                    _state.value = _state.value.copy(
                        busy = false,
                        error = "${e.message ?: "Service indisponible"}. La dernière liste importée est conservée.",
                    )
                }
            }
        }
    }

    fun match(mediaId: String, entry: RemoteLibraryEntry, done: () -> Unit) = safeLaunch {
        val svc = _state.value.service
        try {
            if (repository.link(mediaId, svc, entry.hit())) done()
            else _state.value = _state.value.copy(error = "Association impossible : vérifiez votre compte.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.message)
        }
    }

    private fun cache(service: String, name: String): android.util.AtomicFile {
        val hash = MessageDigest.getInstance("SHA-256").digest("$service|$name".toByteArray()).joinToString("") { "%02x".format(it) }
        return android.util.AtomicFile(java.io.File(context.filesDir, "tracker-lists/$service-$hash.json").also { it.parentFile?.mkdirs() })
    }

    private fun readCache(service: String, name: String): Pair<List<RemoteLibraryEntry>, Long> = runCatching {
        val data = org.json.JSONObject(cache(service, name).openRead().bufferedReader().use { it.readText() })
        val list = data.getJSONArray("entries")
        (0 until list.length()).map { i ->
            val v = list.getJSONObject(i)
            RemoteLibraryEntry(
                v.getString("id"),
                v.getString("title"),
                v.optString("poster").takeIf { it.isNotBlank() && it != "null" },
                v.getInt("progress"),
                v.optInt("total").takeIf { it > 0 },
                v.getString("status"),
                v.optInt("year").takeIf { it > 0 },
                v.optString("format").takeIf { it.isNotBlank() && it != "null" },
            )
        } to data.getLong("updatedAt")
    }.getOrDefault(emptyList<RemoteLibraryEntry>() to 0L)

    private fun writeCache(service: String, name: String, entries: List<RemoteLibraryEntry>, at: Long) {
        val json = org.json.JSONObject().put("updatedAt", at).put(
            "entries",
            org.json.JSONArray(
                entries.map {
                    org.json.JSONObject()
                        .put("id", it.id).put("title", it.title).put("poster", it.poster).put("progress", it.progress)
                        .put("total", it.total).put("status", it.status).put("year", it.year).put("format", it.format)
                },
            ),
        )
        val file = cache(service, name)
        val output = file.startWrite()
        try {
            output.write(json.toString().toByteArray())
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }
}
