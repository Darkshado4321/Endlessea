package dev.endlesssea.app.ui.tracking

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.app.di.AppPrefs
import dev.endlesssea.app.tracking.PendingTrackerOAuth
import dev.endlesssea.app.tracking.TrackerOAuthCoordinator
import dev.endlesssea.app.tracking.TrackerRegistry
import dev.endlesssea.app.tracking.TrackerRepository
import dev.endlesssea.data.db.TrackerAccountEntity
import dev.endlesssea.data.db.TrackerLinkEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrackersUiState(
    val accounts: List<TrackerAccountEntity> = emptyList(),
    val links: List<TrackerLinkEntity> = emptyList(),
    val editing: String? = null,
    val notice: String? = null,
    val isErrorNotice: Boolean = false,
    val busy: Boolean = false,
    val verifyingService: String? = null,
    val simklCode: String? = null,
    val simklUrl: String? = null,
    val autoMark: Boolean = true,
    val enrichTmdb: Boolean = true,
    val metadataLanguage: String = "fr-FR",
)

@HiltViewModel
class TrackersViewModel @Inject constructor(
    private val repo: TrackerRepository,
    private val prefs: AppPrefs,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TrackersUiState())
    val uiState: StateFlow<TrackersUiState> = _uiState

    init {
        viewModelScope.launch {
            repo.accounts.collect { list ->
                _uiState.value = _uiState.value.copy(accounts = list)
            }
        }
        viewModelScope.launch {
            repo.links.collect { list -> _uiState.value = _uiState.value.copy(links = list) }
        }
        viewModelScope.launch {
            prefs.autoMarkWatched.collect { v -> _uiState.value = _uiState.value.copy(autoMark = v) }
        }
        viewModelScope.launch {
            prefs.enrichWithTmdb.collect { v -> _uiState.value = _uiState.value.copy(enrichTmdb = v) }
        }
        viewModelScope.launch {
            prefs.metadataLanguage.collect { v -> _uiState.value = _uiState.value.copy(metadataLanguage = v) }
        }
        viewModelScope.launch {
            TrackerOAuthCoordinator.results.collect { ev ->
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    editing = if (!ev.isError) null else _uiState.value.editing,
                    notice = ev.message,
                    isErrorNotice = ev.isError,
                )
            }
        }
        viewModelScope.launch {
            val count = runCatching { repo.syncPending() }.getOrDefault(0)
            if (count > 0) {
                _uiState.value = _uiState.value.copy(
                    notice = "$count mise(s) à jour synchronisée(s) avec vos comptes.",
                    isErrorNotice = false,
                )
            }
        }
    }

    val defaultService get() = repo.defaultService
    fun setDefaultService(service: String) = viewModelScope.launch { repo.setDefaultService(service) }

    val services: List<String> = TrackerRegistry.LABELS.keys.toList()

    fun label(id: String): String = TrackerRegistry.LABELS[id] ?: id
    fun hint(id: String): String = TrackerRegistry.HINTS[id].orEmpty()

    fun account(id: String): TrackerAccountEntity? =
        _uiState.value.accounts.firstOrNull { it.service == id }

    fun linksFor(id: String): List<TrackerLinkEntity> =
        _uiState.value.links.filter { it.service == id }

    fun openForm(id: String) { _uiState.value = _uiState.value.copy(editing = id, notice = null, isErrorNotice = false) }
    fun savedClientId(id: String) = prefs.trackerClientId(id)
    fun rememberClientId(id: String, value: String) = prefs.setTrackerClientId(id, value)
    fun closeForm() { _uiState.value = _uiState.value.copy(editing = null) }

    fun setAutoMark(v: Boolean) = prefs.setAutoMarkWatched(v)
    fun setEnrichTmdb(v: Boolean) = prefs.setEnrichWithTmdb(v)
    fun setMetadataLanguage(v: String) = prefs.setMetadataLanguage(v)
    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null, isErrorNotice = false) }

    private var simklJob: Job? = null

    /** Connexion PIN Simkl : le client ID est public, le secret n'est jamais demandé. */
    fun startSimklPin(clientId: String) {
        val id = clientId.trim()
        if (id.isBlank()) {
            _uiState.value = _uiState.value.copy(notice = "Collez le Client ID Simkl (application AUTH V2).", isErrorNotice = true)
            return
        }
        prefs.setTrackerClientId("SIMKL", id)
        simklJob?.cancel()
        simklJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, notice = "Demande du code Simkl…", isErrorNotice = false)
            val pin = runCatching { repo.beginSimklPin(id) }.getOrElse {
                _uiState.value = _uiState.value.copy(busy = false, notice = it.message ?: "Simkl injoignable", isErrorNotice = true)
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                busy = true,
                simklCode = pin.userCode,
                simklUrl = pin.url,
                notice = "Code ${pin.userCode}. Autorisez l'application dans le navigateur.",
                isErrorNotice = false,
            )
            val deadline = System.currentTimeMillis() + pin.expiresIn * 1000L
            var interval = pin.interval.coerceAtLeast(5)
            while (System.currentTimeMillis() < deadline) {
                delay(interval * 1000L)
                val token = runCatching { repo.pollSimklPin(id, pin.deviceCode) }.getOrElse { error ->
                    if (error.message?.contains("slow_down") == true) {
                        interval += 5
                        return@getOrElse null
                    }
                    _uiState.value = _uiState.value.copy(
                        busy = false,
                        simklUrl = null,
                        notice = error.message ?: "Connexion Simkl interrompue",
                        isErrorNotice = true,
                    )
                    return@launch
                } ?: continue
                val res = repo.connectDetailed(
                    id = "SIMKL",
                    token = token.accessToken,
                    clientId = id,
                    refreshToken = token.refreshToken,
                    expiresAt = token.expiresAt,
                )
                val name = res.getOrNull()
                _uiState.value = _uiState.value.copy(
                    busy = false,
                    editing = if (name == null) "SIMKL" else null,
                    simklCode = null,
                    simklUrl = null,
                    notice = if (name != null) "Simkl connecté en tant que $name." else (res.exceptionOrNull()?.message ?: "Profil Simkl illisible."),
                    isErrorNotice = name == null,
                )
                if (name != null) repo.syncPending()
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                busy = false,
                simklCode = null,
                simklUrl = null,
                notice = "Le code Simkl a expiré. Relancez la connexion.",
                isErrorNotice = true,
            )
        }
    }

    fun savePendingOAuth(
        service: String,
        clientId: String,
        clientSecret: String = "",
        codeVerifier: String = "",
        redirectUri: String = TrackerOAuthCoordinator.redirectUriFor(service),
    ) {
        if (clientId.isNotBlank()) prefs.setTrackerClientId(service, clientId.trim())
        TrackerOAuthCoordinator.savePending(
            context,
            PendingTrackerOAuth(
                service = service,
                clientId = clientId.trim(),
                clientSecret = clientSecret.trim(),
                codeVerifier = codeVerifier,
                redirectUri = redirectUri.trim(),
            ),
        )
    }

    fun connectMalPkce(clientId: String, code: String, codeVerifier: String, redirectUri: String?) {
        viewModelScope.launch {
            prefs.setTrackerClientId("MAL", clientId.trim())
            _uiState.value = _uiState.value.copy(busy = true, notice = "Échange du code MyAnimeList…", isErrorNotice = false)
            val res = repo.exchangeMalCode(clientId, code, codeVerifier, redirectUri)
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = if (name == null) "MAL" else null,
                notice = if (name != null) {
                    "MyAnimeList connecté en tant que $name."
                } else {
                    res.exceptionOrNull()?.message ?: "Échec de l'échange OAuth2 PKCE MyAnimeList."
                },
                isErrorNotice = name == null,
            )
            if (name != null) repo.syncPending()
        }
    }

    fun loginKitsu(username: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, notice = "Connexion à Kitsu…", isErrorNotice = false)
            val res = repo.loginKitsuPassword(username, password)
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = if (name == null) "KITSU" else null,
                notice = if (name != null) {
                    "Kitsu connecté en tant que $name."
                } else {
                    res.exceptionOrNull()?.message ?: "Connexion Kitsu impossible."
                },
                isErrorNotice = name == null,
            )
            if (name != null) repo.syncPending()
        }
    }

    fun connectShikimoriOAuth(clientId: String, clientSecret: String, code: String, redirectUri: String) {
        viewModelScope.launch {
            if (clientId.isNotBlank()) prefs.setTrackerClientId("SHIKIMORI", clientId.trim())
            _uiState.value = _uiState.value.copy(busy = true, notice = "Échange du code Shikimori…", isErrorNotice = false)
            val res = repo.exchangeShikimoriCode(clientId, clientSecret, code, redirectUri)
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = if (name == null) "SHIKIMORI" else null,
                notice = if (name != null) "Shikimori connecté en tant que $name."
                else res.exceptionOrNull()?.message ?: "Connexion Shikimori impossible.",
                isErrorNotice = name == null,
            )
            if (name != null) repo.syncPending()
        }
    }

    fun connectTraktOAuth(clientId: String, clientSecret: String, code: String, redirectUri: String) {
        viewModelScope.launch {
            if (clientId.isNotBlank()) prefs.setTrackerClientId("TRAKT", clientId.trim())
            _uiState.value = _uiState.value.copy(busy = true, notice = "Échange du code Trakt…", isErrorNotice = false)
            val res = repo.exchangeTraktCode(clientId, clientSecret, code, redirectUri)
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = if (name == null) "TRAKT" else null,
                notice = if (name != null) "Trakt connecté en tant que $name."
                else res.exceptionOrNull()?.message ?: "Connexion Trakt impossible.",
                isErrorNotice = name == null,
            )
            if (name != null) repo.syncPending()
        }
    }

    /** Connexion : le jeton (ou la clé TMDB) est vérifié avant d'être conservé. */
    fun connect(id: String, token: String, apiKey: String, clientId: String, refreshToken: String) {
        viewModelScope.launch {
            if (clientId.isNotBlank()) prefs.setTrackerClientId(id, clientId.trim())
            _uiState.value = _uiState.value.copy(busy = true, notice = "Vérification de ${label(id)}…", isErrorNotice = false)
            val res = repo.connectDetailed(
                id = id,
                token = token.ifBlank { null },
                apiKey = apiKey.ifBlank { null },
                clientId = clientId.ifBlank { null },
                refreshToken = refreshToken.ifBlank { null },
            )
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = if (name == null) id else null,
                notice = if (name != null) {
                    "${label(id)} connecté en tant que $name."
                } else {
                    "${label(id)} : ${res.exceptionOrNull()?.message ?: "identifiants refusés"}"
                },
                isErrorNotice = name == null,
            )
            if (name != null) repo.syncPending()
        }
    }

    fun connectLocal() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, notice = null, isErrorNotice = false)
            val res = repo.connectDetailed(id = "LOCAL")
            val name = res.getOrNull()
            _uiState.value = _uiState.value.copy(
                busy = false,
                editing = null,
                notice = if (name != null) {
                    "LocalList activé ($name)."
                } else {
                    res.exceptionOrNull()?.message ?: "Activation LocalList impossible."
                },
                isErrorNotice = name == null,
            )
        }
    }

    fun verifyAccount(id: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(verifyingService = id, notice = null)
            val res = repo.verifyAccount(id)
            _uiState.value = _uiState.value.copy(
                verifyingService = null,
                notice = res.fold(
                    onSuccess = { name -> "${label(id)} opérationnel ($name)." },
                    onFailure = { err -> "${label(id)} : ${err.message ?: "vérification échouée"}" },
                ),
                isErrorNotice = res.isFailure,
            )
        }
    }

    fun disconnect(id: String) {
        viewModelScope.launch {
            repo.disconnect(id)
            _uiState.value = _uiState.value.copy(notice = "${label(id)} déconnecté.", isErrorNotice = false)
        }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { repo.setEnabled(id, enabled) }
    }

    fun unlink(mediaId: String) {
        viewModelScope.launch {
            repo.unlink(mediaId)
            _uiState.value = _uiState.value.copy(notice = "Rattachement supprimé.", isErrorNotice = false)
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, notice = "Synchronisation…", isErrorNotice = false)
            val count = runCatching { repo.syncPending() }.getOrDefault(0)
            _uiState.value = _uiState.value.copy(
                busy = false,
                notice = if (count == 0) "Tous vos suivis sont déjà à jour." else "$count mise(s) à jour envoyée(s).",
                isErrorNotice = false,
            )
        }
    }
}
