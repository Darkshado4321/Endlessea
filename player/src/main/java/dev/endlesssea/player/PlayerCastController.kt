package dev.endlesssea.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.cast.CastPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaControlIntent
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CastDeviceUi(
    val id: String,
    val name: String,
    val description: String,
    val isSelected: Boolean = false,
)

/**
 * Integrates Google Cast / Media3 CastPlayer with graceful fallback when
 * Google Play Services or a Cast receiver is unavailable.
 */
@OptIn(UnstableApi::class)
class PlayerCastController(
    context: Context,
) {
    private val appContext = context.applicationContext

    private val _devices = MutableStateFlow<List<CastDeviceUi>>(emptyList())
    val devices: StateFlow<List<CastDeviceUi>> = _devices.asStateFlow()

    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _sdkAvailable = MutableStateFlow(false)
    val sdkAvailable: StateFlow<Boolean> = _sdkAvailable.asStateFlow()

    private val _activeDeviceName = MutableStateFlow<String?>(null)
    val activeDeviceName: StateFlow<String?> = _activeDeviceName.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var castContext: CastContext? = null
    private var castPlayer: CastPlayer? = null
    private var mediaRouter: MediaRouter? = null
    private var discovering = false

    private var pendingUrl: String? = null
    private var pendingTitle: String = ""
    private var pendingPositionMs: Long = 0L
    private var pendingMimeType: String? = null

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            publishRoutes(router)
            _activeDeviceName.value = route.name
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            publishRoutes(router)
            _isCasting.value = false
            _activeDeviceName.value = null
        }
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _statusMessage.value = "Connexion au téléviseur…"
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            _isCasting.value = true
            _activeDeviceName.value = session.castDevice?.friendlyName ?: "Smart TV"
            _statusMessage.value = "Connecté à ${_activeDeviceName.value}"
            val url = pendingUrl
            if (!url.isNullOrBlank()) {
                castMedia(url, pendingTitle, pendingPositionMs, pendingMimeType)
                pendingUrl = null
            }
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _isCasting.value = false
            _statusMessage.value = "Connexion Cast impossible (code $error)"
        }

        override fun onSessionEnding(session: CastSession) = Unit

        override fun onSessionEnded(session: CastSession, error: Int) {
            _isCasting.value = false
            _activeDeviceName.value = null
            _statusMessage.value = "Diffusion arrêtée"
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            _isCasting.value = true
            _activeDeviceName.value = session.castDevice?.friendlyName ?: "Smart TV"
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            _isCasting.value = false
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    init {
        initializeCast()
    }

    private fun initializeCast() {
        runCatching {
            val ctx = CastContext.getSharedInstance(appContext)
            castContext = ctx
            castPlayer = CastPlayer(ctx)
            ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
            mediaRouter = MediaRouter.getInstance(appContext)
            _sdkAvailable.value = true
            val currentSession = ctx.sessionManager.currentCastSession
            if (currentSession != null && currentSession.isConnected) {
                _isCasting.value = true
                _activeDeviceName.value = currentSession.castDevice?.friendlyName
            }
        }.onFailure {
            _sdkAvailable.value = false
            _statusMessage.value = "Google Cast nécessite les services Google Play sur cet appareil."
        }
    }

    fun startDiscovery() {
        val router = mediaRouter ?: run {
            initializeCast()
            mediaRouter
        } ?: return
        val selector = runCatching {
            castContext?.mergedSelector ?: MediaRouteSelector.Builder()
                .addControlCategory(MediaControlIntent.CATEGORY_REMOTE_PLAYBACK)
                .build()
        }.getOrNull() ?: return
        if (!discovering) {
            discovering = true
            runCatching {
                router.addCallback(
                    selector,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN,
                )
            }
        }
        publishRoutes(router)
    }

    fun stopDiscovery() {
        if (!discovering) return
        discovering = false
        runCatching { mediaRouter?.removeCallback(routeCallback) }
    }

    fun connectToRoute(
        routeId: String,
        url: String,
        title: String,
        positionMs: Long,
        mimeType: String? = null,
    ) {
        val router = mediaRouter
        if (router == null || !_sdkAvailable.value) {
            _statusMessage.value = "Google Cast indisponible sur cet appareil."
            return
        }
        pendingUrl = url
        pendingTitle = title
        pendingPositionMs = positionMs.coerceAtLeast(0L)
        pendingMimeType = mimeType
        val route = router.routes.firstOrNull { it.id == routeId }
        if (route == null) {
            _statusMessage.value = "Appareil introuvable sur le réseau."
            return
        }
        _statusMessage.value = "Connexion à ${route.name}…"
        runCatching { router.selectRoute(route) }
            .onSuccess {
                if (castContext?.sessionManager?.currentCastSession?.isConnected == true) {
                    castMedia(url, title, positionMs, mimeType)
                }
            }
            .onFailure {
                _statusMessage.value = "Impossible de joindre ${route.name}"
            }
    }

    fun castMedia(
        url: String,
        title: String,
        positionMs: Long,
        mimeType: String? = null,
    ) {
        val player = castPlayer ?: run {
            _statusMessage.value = "Aucune session Cast active."
            return
        }
        if (url.isBlank()) {
            _statusMessage.value = "Flux incompatible ou vide."
            return
        }
        val resolvedMime = mimeType ?: inferMimeType(url)
        val item = MediaItem.Builder()
            .setUri(url)
            .setMimeType(resolvedMime)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title.ifBlank { "Vidéo" }).build())
            .build()
        runCatching {
            player.setMediaItem(item, positionMs.coerceAtLeast(0L))
            player.prepare()
            player.play()
            _isCasting.value = true
            _statusMessage.value = "Diffusion de ${title.ifBlank { "la vidéo" }}"
        }.onFailure { err ->
            _statusMessage.value = "Échec de diffusion : ${err.message ?: "erreur inconnue"}"
        }
    }

    fun disconnect() {
        pendingUrl = null
        runCatching {
            castContext?.sessionManager?.endCurrentSession(true)
            mediaRouter?.unselect(MediaRouter.UNSELECT_REASON_DISCONNECTED)
        }
        _isCasting.value = false
        _activeDeviceName.value = null
        _statusMessage.value = "Déconnecté"
    }

    fun release() {
        stopDiscovery()
        runCatching {
            castContext?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
            castPlayer?.release()
        }
        castPlayer = null
    }

    private fun publishRoutes(router: MediaRouter) {
        val selectedId = router.selectedRoute.id
        _devices.value = router.routes
            .filter { !it.isDefault && it.isEnabled }
            .map { route ->
                CastDeviceUi(
                    id = route.id,
                    name = route.name.orEmpty().ifBlank { "Appareil Cast" },
                    description = route.description?.toString().orEmpty().ifBlank { "Smart TV / Chromecast" },
                    isSelected = route.id == selectedId,
                )
            }
    }

    private fun inferMimeType(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            clean.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            clean.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            clean.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            else -> MimeTypes.VIDEO_MP4
        }
    }
}
